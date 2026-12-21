package com.dockliquida.app.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dockliquida.app.data.DN_MODE_THEME
import com.dockliquida.app.data.Prefs
import com.dockliquida.app.data.Store
import com.dockliquida.app.data.nextDayNightBoundary
import java.util.TimeZone

/*
 * RotationAlarm.kt
 * --------------------------------------------------------------------------
 * POR QUE ISSO EXISTE: a troca automática dependia só de uma tarefa periódica do WorkManager. Essa tarefa é a primeira
 * coisa que o Android (e principalmente Xiaomi, Samsung, Oppo, Vivo…) adia ou cancela quando o app está fechado, e por
 * isso a troca só "acontecia" quando você abria o app. Agora há um SEGUNDO gatilho, independente: um despertador do
 * sistema (AlarmManager) marcado para a hora em que a troca é devida. Ao tocar, ele pede ao WorkManager para conferir
 * e trocar na hora. Se os dois dispararem juntos, a regra "já está na hora?" (isRotationDue) impede a troca dupla.
 *
 * O despertador é "inexato" (setAndAllowWhileIdle): não pede permissão especial e o Android pode atrasar alguns
 * minutos para poupar bateria. Ele é apagado no reinício e na atualização do app, por isso o receiver abaixo o recria.
 */

internal const val ROTATION_TICK_ACTION = "com.dockliquida.app.ROTATION_TICK"
private const val HOUR_MS = 3_600_000L
private const val THEME_CHECK_MS = 15 * 60_000L        // Dia e noite pelo tema: não há aviso quando o tema muda, então confere de tempos em tempos
private const val BOUNDARY_SLACK_MS = 5_000L           // acorda 5 s DEPOIS da virada, para o relógio já marcar o novo período

/**
 * Já está na hora da próxima troca agendada? Função pura (fácil de testar).
 * Aceita 90% do intervalo: o Android nunca dispara exatamente na hora, e sem essa folga uma troca "adiantada" por
 * alguns minutos seria ignorada e só aconteceria um ciclo inteiro depois.
 */
internal fun isRotationDue(nowMs: Long, lastRotationAt: Long, intervalHours: Int): Boolean {
    if (lastRotationAt <= 0L) return true                                   // nunca trocou sozinho: está na hora
    return nowMs - lastRotationAt >= (intervalHours.coerceAtLeast(1) * HOUR_MS * 0.9).toLong()
}

/**
 * Quando o despertador deve tocar? null = não precisa de despertador (troca automática desligada). Função pura.
 *  • Dia e noite pelo horário: na próxima virada (06:00/18:00, por exemplo).
 *  • Dia e noite pelo tema: de 15 em 15 min (o Android não avisa quando o tema muda).
 *  • Troca por intervalo: última troca + intervalo. Se já passou (atrasou), toca em `overdueDelayMs`.
 */
internal fun nextRotationTrigger(
    nowMs: Long, rotOn: Boolean, dayNightActive: Boolean, dayNightByTheme: Boolean,
    dayStartMin: Int, nightStartMin: Int, intervalHours: Int,
    lastRotationAt: Long, armedBase: Long, overdueDelayMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long? {
    if (!rotOn) return null
    if (dayNightActive) {
        return if (dayNightByTheme) nowMs + THEME_CHECK_MS
        else nextDayNightBoundary(nowMs, dayStartMin, nightStartMin, zone) + BOUNDARY_SLACK_MS
    }
    // A contagem parte do que for MAIS RECENTE: a última troca ou o "recomeço" (ligar a troca, mudar o intervalo, desligar o
    // Dia e noite). Sem isso, ao desligar o Dia e noite a "última troca" antiga fazia o wallpaper trocar quase na hora.
    val base = maxOf(lastRotationAt, armedBase)
    val due = base + intervalHours.coerceAtLeast(1) * HOUR_MS
    return if (due > nowMs) due else nowMs + overdueDelayMs
}

object RotationAlarm {
    private const val TAG = "DockRotationAlarm"
    private const val REQUEST_CODE = 4417
    private const val SP = "dockrotation_alarm"
    private const val KEY_BASE = "base"                 // "início da contagem" enquanto ainda não houve nenhuma troca automática
    private const val KEY_NEXT_AT = "nextAt"           // quando o despertador atual está marcado para tocar (0 = nenhum)
    const val RETRY_MS = 15 * 60_000L                   // se a troca era devida e não deu certo, tenta de novo em 15 min

    private fun pendingIntent(app: Context): PendingIntent = PendingIntent.getBroadcast(
        app, REQUEST_CODE,
        Intent(app, RotationAlarmReceiver::class.java).setAction(ROTATION_TICK_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Recomeça a contagem do intervalo a partir de agora (usado quando a troca automática é ligada ou o intervalo muda). */
    fun resetBase(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putLong(KEY_BASE, System.currentTimeMillis()).apply()
    }

    private fun armedBase(app: Context): Long {
        val sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE)
        val saved = sp.getLong(KEY_BASE, 0L)
        if (saved > 0L) return saved
        val now = System.currentTimeMillis()
        sp.edit().putLong(KEY_BASE, now).apply()           // instalação que já tinha a troca ligada: conta a partir de agora
        return now
    }

    /** (Re)marca o próximo despertador conforme as preferências atuais; cancela se a troca automática estiver desligada. */
    fun schedule(ctx: Context, overdueDelayMs: Long = RETRY_MS) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = Prefs.get(app)
        val dayNight = Store.get(app).activeDayNight() != null
        val at = nextRotationTrigger(
            nowMs = System.currentTimeMillis(), rotOn = prefs.rotOn.value, dayNightActive = dayNight,
            dayNightByTheme = prefs.dnMode.value == DN_MODE_THEME,
            dayStartMin = prefs.dnDayStart.value, nightStartMin = prefs.dnNightStart.value, intervalHours = prefs.rotHours.value,
            lastRotationAt = RotationWorker.lastScheduledRotationAt(app), armedBase = if (prefs.rotOn.value) armedBase(app) else 0L,
            overdueDelayMs = overdueDelayMs
        )
        val pi = pendingIntent(app)
        val sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE)
        if (at == null) { am.cancel(pi); sp.edit().putLong(KEY_NEXT_AT, 0L).apply(); return }
        try {
            // Mesmo com o celular em modo Soneca (Doze), o Android acorda o app perto deste horário.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            sp.edit().putLong(KEY_NEXT_AT, at).apply()          // anota o horário: é como saber se o despertador ainda existe
            Log.i(TAG, "Próximo despertador da troca em ${(at - System.currentTimeMillis()) / 60_000} min")
        } catch (e: SecurityException) {
            Log.w(TAG, "O sistema recusou o despertador; a troca fica só com o WorkManager", e)
        }
    }

    /**
     * Garante que EXISTE um despertador marcado, sem mexer no que já está marcado. É o que roda quando o app abre:
     * abrir o app NÃO adianta nem dispara nenhuma troca. Só recria o despertador se ele sumiu (o horário anotado já
     * passou e ninguém o remarcou, por exemplo depois de o sistema encerrar o app à força).
     */
    fun ensureArmed(ctx: Context) {
        val app = ctx.applicationContext
        val nextAt = app.getSharedPreferences(SP, Context.MODE_PRIVATE).getLong(KEY_NEXT_AT, 0L)
        if (nextAt > System.currentTimeMillis()) return
        schedule(app)
    }

    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent(app))
        app.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putLong(KEY_NEXT_AT, 0L).apply()
    }
}

/**
 * Recebe o despertador e os avisos do sistema que o apagam ou desregulam (reinício, atualização do app, mudança de
 * fuso horário ou de hora). Faz sempre duas coisas: remarca o próximo despertador e pede uma conferência da troca.
 */
class RotationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // goAsync: um receiver só pode trabalhar por poucos segundos na thread principal. Assim ele continua vivo numa thread
        // separada até terminar (ler a biblioteca de imagens do disco pode demorar um pouco).
        val pending = goAsync()
        Thread {
            try {
                RotationAlarm.schedule(app)                                   // 1) próximo despertador
                if (Prefs.get(app).rotOn.value) RotationWorker.enqueueTick(app)  // 2) confere/troca agora, no WorkManager
            } catch (e: Exception) {
                Log.w("DockRotationAlarm", "Falha ao tratar ${intent.action}", e)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
