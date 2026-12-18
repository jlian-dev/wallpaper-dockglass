package com.dockliquida.app.system

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.dockliquida.app.data.Album
import com.dockliquida.app.data.DN_MODE_THEME
import com.dockliquida.app.data.Prefs
import com.dockliquida.app.data.Store
import com.dockliquida.app.data.Wall
import com.dockliquida.app.data.isNightByClock
import java.util.Calendar
import java.util.concurrent.TimeUnit

/*
 * RotationWorker.kt
 * Troca automática: renderiza a imagem e sua Dock quando o WorkManager executa a tarefa.
 * O horário é aproximado: o Android pode adiar tarefas periódicas para economizar bateria.
 *
 * Regras que este arquivo garante:
 *  1) Só UMA troca roda por vez (applyLock): "Trocar agora", o agendamento e a restauração de backup não se atropelam.
 *  2) Uma imagem ruim (arquivo sumido, corrompido, estouro de memória) é PULADA, em vez de travar a fila para sempre.
 *  3) A posição na fila é guardada pelo ID da última imagem aplicada (e não só por um número), então adicionar,
 *     remover ou reordenar imagens não faz a fila repetir ou pular fotos.
 *  4) Se o Android recusar o wallpaper, a fila NÃO avança e o WorkManager tenta de novo (poucas vezes).
 *  5) Se o trabalho for cancelado/desligado no meio da renderização, o wallpaper não é aplicado.
 */
/** Resultado de uma tentativa de troca de wallpaper. */
enum class RotationOutcome { APPLIED, NO_IMAGES, FAILED, CANCELLED }

/**
 * Decide em que posição da fila a próxima troca começa. Função pura (não mexe em disco), por isso é fácil de testar.
 *  1) Achou a última imagem aplicada na fila (pelo ID)? Continua logo depois dela.
 *  2) Ela sumiu (foi apagada ou mudou de álbum)? Continua na primeira imagem que NÃO é mais antiga que ela — assim a
 *     próxima da fila não é pulada nem repetida. Se não sobrou nenhuma mais nova, volta ao começo.
 *  3) Instalação antiga (só tem o índice salvo)? Usa o índice, como a versão anterior fazia.
 * `queue` precisa estar ordenada por addedAt (o Store.rotationQueue() já entrega assim).
 */
internal fun pickRotationStart(queue: List<Wall>, lastId: String?, lastAddedAt: Long, legacyNext: Int): Int {
    if (queue.isEmpty()) return 0
    if (lastId != null) {
        val pos = queue.indexOfFirst { it.id == lastId }
        if (pos >= 0) return (pos + 1) % queue.size
        if (lastAddedAt > 0L) {
            val newer = queue.indexOfFirst { it.addedAt >= lastAddedAt }
            return if (newer >= 0) newer else 0
        }
    }
    return Math.floorMod(legacyNext, queue.size)
}

class RotationWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val prefs = Prefs.get(applicationContext)
        if (!prefs.rotOn.value) return Result.success() // trabalho antigo pendente após desligar (o ensureScheduled() limpa na próxima abertura)

        // "shouldContinue" é consultado ANTES de aplicar: isStopped vira true se o WorkManager cancelou este
        // trabalho (restrição deixou de valer, tempo esgotado, usuário desligou) — sem isso a thread seguiria
        // renderizando e aplicaria o wallpaper mesmo depois de cancelada.
        val outcome = applyNextInternal(applicationContext) { !isStopped && prefs.rotOn.value }

        return when (outcome) {
            RotationOutcome.APPLIED, RotationOutcome.NO_IMAGES, RotationOutcome.CANCELLED -> Result.success()
            // Falha do sistema (ex.: o Android recusou o wallpaper). Tenta de novo, mas só algumas vezes por ciclo:
            // retry infinito gasta bateria e nunca resolveria um problema permanente.
            RotationOutcome.FAILED -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "DockRotation"
        private const val WORK_NAME = "dock_rotation"
        private const val SP = "dockrotation"
        private const val KEY_NEXT = "next"        // posição (índice) usada só como plano B quando o ID guardado não existe mais
        private const val KEY_LAST_ID = "lastId"   // ID da última imagem aplicada com sucesso
        private const val KEY_BATTERY_FREE = "batteryFree" // última situação vista da isenção de bateria (ver ensureScheduled)
        private const val KEY_LAST_ADDED = "lastAddedAt" // data de inclusão dessa imagem (referência se ela for apagada depois)
        private const val KEY_ORDER_REVISION = "orderRevision"
        private const val KEY_ORDER_LAST = "orderLastId"
        private const val KEY_ORDER_NEXT = "orderNextId"
        private const val KEY_DN_LAST_ID = "dnLastId"     // Dia e noite: foto aplicada por último (evita renderizar de novo à toa)
        private const val KEY_DN_LAST_REV = "dnLastRev"   // ...e a "revisão" dela (muda quando a foto é trocada no editor)
        private const val DAY_NIGHT_CHECK_MINUTES = 15L   // menor intervalo que o WorkManager aceita
        private const val MAX_RETRIES = 3          // tentativas extras por ciclo quando o sistema recusa o wallpaper
        private const val MAX_CANDIDATES = 5       // quantas imagens ruins seguidas pulamos antes de desistir deste ciclo

        /**
         * Trava única da troca. Quem quiser mexer nos arquivos/biblioteca (ex.: restaurar backup) enquanto nenhuma
         * troca está renderizando usa `synchronized(RotationWorker.applyLock) { ... }`.
         */
        internal val applyLock = Any()

        /** Cria/atualiza o agendamento no WorkManager. `policy` decide o que fazer se já existir um. */
        private fun enqueue(ctx: Context, hours: Int, policy: ExistingPeriodicWorkPolicy) {
            // Com um álbum Dia e noite ligado, o "intervalo" vira só a frequência de CONFERIR se já passou da hora de
            // trocar (a cada 15 min). A foto só é renderizada de verdade quando muda de dia para noite (ou o contrário).
            val dayNight = Store.get(ctx).activeDayNight() != null
            val period = if (dayNight) DAY_NIGHT_CHECK_MINUTES else hours.coerceAtLeast(1).toLong()
            val unit = if (dayNight) TimeUnit.MINUTES else TimeUnit.HOURS
            val req = PeriodicWorkRequestBuilder<RotationWorker>(period, unit)
                // A primeira troca automática acontece depois de UM intervalo. Sem isso, ligar o interruptor (ou
                // abrir o app após restaurar dados) trocava o wallpaper na hora; para isso existe "Trocar agora".
                .setInitialDelay(period, unit)
                // Renderizar em alta resolução gasta bastante: com bateria baixa o Android adia para depois. Se o usuário
                // liberou o app da economia de bateria (Ajustes → Troca automática), essa espera também é dispensada.
                .setConstraints(
                    Constraints.Builder().apply {
                        if (!BatteryOptimization.isIgnoring(ctx)) setRequiresBatteryNotLow(true)
                    }.build()
                )
                // Se falhar, espera 15 min (linear) entre as tentativas, em vez do padrão de 30 s que martelava o sistema.
                .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(WORK_NAME, policy, req)
        }

        /** Liga (ou atualiza) a troca a cada `hours` horas. UPDATE mantém a contagem de tempo do trabalho já existente. */
        fun schedule(ctx: Context, hours: Int) = enqueue(ctx, hours, ExistingPeriodicWorkPolicy.UPDATE)

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(WORK_NAME)
        }

        /** Faz o agendamento refletir as preferências atuais (usado depois de restaurar um backup). */
        fun reschedule(ctx: Context) {
            val prefs = Prefs.get(ctx.applicationContext)
            if (prefs.rotOn.value) schedule(ctx, prefs.rotHours.value) else cancel(ctx)
        }

        /**
         * Chamado ao abrir o app. As preferências dizem "ligado", mas o agendamento do WorkManager pode ter se perdido
         * (backup automático do Android restaura as preferências e NÃO restaura o banco do WorkManager; limpeza de dados;
         * atualização que falhou…). KEEP não mexe num agendamento que já existe, então não reinicia a contagem do tempo.
         * Se estiver desligado, remove qualquer trabalho órfão.
         */
        fun ensureScheduled(ctx: Context) {
            val app = ctx.applicationContext
            val prefs = Prefs.get(app)
            if (!prefs.rotOn.value) { cancel(ctx); return }
            // As restrições do agendamento dependem de o app estar livre da economia de bateria. Se isso mudou FORA do app
            // (nas configurações do Android), o trabalho já agendado ficou com a restrição antiga: UPDATE aplica a nova
            // sem zerar a contagem do tempo. Na primeira vez não há valor guardado, então só mantém (KEEP).
            val sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE)
            val free = BatteryOptimization.isIgnoring(app)
            val changed = sp.contains(KEY_BATTERY_FREE) && sp.getBoolean(KEY_BATTERY_FREE, free) != free
            enqueue(ctx, prefs.rotHours.value, if (changed) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP)
            sp.edit().putBoolean(KEY_BATTERY_FREE, free).apply()
        }

        /** Troca manual ("Trocar agora"): funciona mesmo com o agendamento desativado. */
        fun applyNext(ctx: Context): Boolean = applyNextInternal(ctx, force = true) == RotationOutcome.APPLIED

        /** Igual a [applyNext], mas diz o motivo quando não troca (para a tela mostrar a mensagem certa). */
        fun applyNextResult(ctx: Context): RotationOutcome = applyNextInternal(ctx, force = true)

        /**
         * Dia e noite: confere agora se a foto certa para ESTE momento já está aplicada e, se não, aplica.
         * Devolve null quando não há álbum Dia e noite ligado (então não mexe em nada: a fila normal não avança).
         */
        fun syncDayNight(ctx: Context): RotationOutcome? {
            if (Store.get(ctx.applicationContext).activeDayNight() == null) return null
            if (!Prefs.get(ctx.applicationContext).rotOn.value) return null        // troca automática desligada nos Ajustes
            return applyNextInternal(ctx, force = false)
        }

        /** `force`: troca manual ("Trocar agora") sempre renderiza; o agendamento do Dia e noite só renderiza se a foto mudou. */
        private fun applyNextInternal(ctx: Context, force: Boolean = false, shouldContinue: () -> Boolean = { true }): RotationOutcome =
            // synchronized = fila de espera: se já há uma troca renderizando, esta espera a outra terminar.
            synchronized(applyLock) {
                try {
                    applyLocked(ctx.applicationContext, force, shouldContinue)
                } catch (e: OutOfMemoryError) {
                    Log.e(TAG, "Sem memória ao trocar o wallpaper", e)   // Error não é Exception: sem este catch ele escapava
                    RotationOutcome.FAILED
                } catch (e: Exception) {
                    Log.e(TAG, "Falha na troca do wallpaper; será tentado novamente se agendado", e)
                    RotationOutcome.FAILED
                }
            }

        /** Corpo da troca. Só chamar com o applyLock já adquirido. */
        private fun applyLocked(app: Context, force: Boolean, shouldContinue: () -> Boolean): RotationOutcome {
            val store = Store.get(app)
            val prefs = Prefs.get(app)
            // Álbum Dia e noite ligado: ele manda. A troca alterna só entre as duas fotos dele, sem usar a fila normal.
            store.activeDayNight()?.let { return applyDayNight(app, store, prefs, it, force, shouldContinue) }
            val eligible = store.rotationQueue()
            val order = prefs.rotationOrder.value
            val manual = order.customQueue(eligible)
            val queue = manual ?: eligible
            if (queue.isEmpty()) {
                Log.i(TAG, "Sem imagens na galeria automática; nenhuma troca realizada")
                return RotationOutcome.NO_IMAGES
            }

            val sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE)
            val start = if (manual == null) startIndex(sp, queue) else order.startIndex(
                queue, sp.getString(KEY_ORDER_REVISION, null), sp.getString(KEY_ORDER_LAST, null),
                sp.getString(KEY_ORDER_NEXT, null)
            )
            val target = WallTarget.fromKey(prefs.rotTarget.value)

            // Tenta a imagem da vez; se ela estiver ruim, passa para a seguinte (no máximo MAX_CANDIDATES).
            for (step in 0 until minOf(queue.size, MAX_CANDIDATES)) {
                if (!shouldContinue()) return RotationOutcome.CANCELLED
                val index = (start + step) % queue.size
                val wall = queue[index]

                try {
                    if (!Actions.applyWall(app, store, wall, prefs.dockFor(wall), target, shouldContinue))
                        return RotationOutcome.CANCELLED
                } catch (e: WallpaperRenderException) {
                    Log.w(TAG, "Imagem inválida: ${wall.id}", e)
                    continue // mantém a proteção de até cinco candidatas por tentativa
                }

                // Só avança a fila quando o Android aceita aplicar o wallpaper. commit() (síncrono) em vez de apply():
                // este código roda em thread de fundo e o processo pode ser encerrado logo em seguida.
                val next = (index + 1) % queue.size
                val progress = sp.edit()
                if (manual == null) {
                    progress.putString(KEY_LAST_ID, wall.id).putLong(KEY_LAST_ADDED, wall.addedAt).putInt(KEY_NEXT, next)
                } else {
                    progress.putString(KEY_ORDER_REVISION, order.revision)
                        .putString(KEY_ORDER_LAST, wall.id).putString(KEY_ORDER_NEXT, queue[next].id)
                }
                progress.commit()
                Log.i(TAG, "Wallpaper aplicado: ${wall.id} (${index + 1}/${queue.size})")
                return RotationOutcome.APPLIED
            }
            Log.e(TAG, "Nenhuma das próximas imagens pôde ser renderizada")
            return RotationOutcome.FAILED
        }

        /** É noite agora? Pelo tema do celular ou pelo relógio, conforme o modo escolhido. */
        private fun isNightNow(prefs: Prefs): Boolean =
            if (prefs.dnMode.value == DN_MODE_THEME) {
                // Resources.getSystem(): o modo escuro do ANDROID, mesmo que o app esteja com outro tema escolhido.
                (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            } else {
                val now = Calendar.getInstance()
                isNightByClock(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE), prefs.dnDayStart.value, prefs.dnNightStart.value)
            }

        /** Aplica a foto do dia ou da noite, conforme o momento. Só chamar com o applyLock já adquirido. */
        private fun applyDayNight(app: Context, store: Store, prefs: Prefs, album: Album, force: Boolean, shouldContinue: () -> Boolean): RotationOutcome {
            val night = isNightNow(prefs)
            // Se só uma das duas fotos existe, usa ela a qualquer hora (melhor que não trocar nada).
            val wall = store.wall(if (night) album.nightId else album.dayId) ?: store.wall(if (night) album.dayId else album.nightId)
                ?: return RotationOutcome.NO_IMAGES
            val sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE)
            // Já está aplicada? Então não gasta bateria renderizando de novo (a conferência roda a cada 15 min).
            if (!force && sp.getString(KEY_DN_LAST_ID, null) == wall.id && sp.getInt(KEY_DN_LAST_REV, -1) == wall.rev) return RotationOutcome.APPLIED
            if (!shouldContinue()) return RotationOutcome.CANCELLED
            val target = WallTarget.fromKey(prefs.rotTarget.value)
            try {
                if (!Actions.applyWall(app, store, wall, prefs.dockFor(wall), target, shouldContinue)) return RotationOutcome.CANCELLED
            } catch (e: WallpaperRenderException) {
                Log.w(TAG, "Imagem inválida no Dia e noite: ${wall.id}", e)
                return RotationOutcome.FAILED
            }
            sp.edit().putString(KEY_DN_LAST_ID, wall.id).putInt(KEY_DN_LAST_REV, wall.rev).commit()   // commit: ver nota em applyLocked
            Log.i(TAG, "Dia e noite: aplicada a foto de ${if (night) "noite" else "dia"} (${wall.id})")
            return RotationOutcome.APPLIED
        }

        /** Lê do SharedPreferences o que a troca anterior guardou e deixa [pickRotationStart] decidir. */
        private fun startIndex(sp: SharedPreferences, queue: List<Wall>): Int =
            pickRotationStart(queue, sp.getString(KEY_LAST_ID, null), sp.getLong(KEY_LAST_ADDED, 0L), sp.getInt(KEY_NEXT, 0))

    }
}
