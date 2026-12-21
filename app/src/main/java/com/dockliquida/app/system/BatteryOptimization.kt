package com.dockliquida.app.system

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/*
 * BatteryOptimization.kt
 * --------------------------------------------------------------------------
 * O Android economiza bateria adiando tarefas de apps que ficam fechados (modo Soneca/Doze e "buckets" de uso).
 * A troca automática é uma dessas tarefas, então ela pode atrasar horas. Um app pode ser colocado na lista de
 * exceções ("sem otimização de bateria"); só o USUÁRIO pode aceitar isso, num diálogo do próprio Android.
 */
object BatteryOptimization {
    /** true se o app já está livre da economia de bateria. */
    fun isIgnoring(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    /** Diálogo do Android: "Permitir que o app seja executado sempre em segundo plano?" (Permitir / Negar). */
    fun requestIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))

    /** "Informações do app" do Android: de lá se chega a Bateria ("Sem restrições") e, em alguns aparelhos, a Inicialização automática. */
    fun appDetailsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    /**
     * Xiaomi/Redmi/POCO (MIUI e HyperOS): tela "Inicialização automática", onde o app precisa estar ligado para poder
     * acordar sozinho. Em outros aparelhos devolve null. É uma tela interna do fabricante: se não abrir, use [appDetailsIntent].
     */
    fun autostartIntent(): Intent? =
        if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco"))
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        else null

    fun isSamsung(): Boolean = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    /**
     * Samsung (One UI): abre "Cuidados com o dispositivo › Bateria", onde ficam os "Limites de uso em segundo plano".
     * É uma tela interna do fabricante: se não abrir, use [appDetailsIntent]. Em outras marcas devolve null.
     */
    fun samsungBatteryIntent(): Intent? =
        if (isSamsung()) Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"))
        else null

    /**
     * Prioridade ("balde de uso") que o Android dá a este app agora: 10 ativo, 20 em uso, 30 frequente, 40 raro, 45 restrito.
     * -1 = não foi possível saber. Não pede permissão: o app só consulta a própria situação.
     * ATENÇÃO: com o app aberto na tela o valor é sempre "ativo". Por isso o RotationWorker guarda este número QUANDO RODA
     * em segundo plano, e os Ajustes mostram o que foi guardado, que é o que realmente importa.
     */
    fun currentBucket(ctx: Context): Int {
        if (Build.VERSION.SDK_INT < 28) return -1
        return try {
            (ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager).appStandbyBucket
        } catch (e: Exception) { -1 }
    }

    /**
     * Diagnóstico: o Android está LIMITANDO este app em segundo plano? Devolve um aviso em português, ou null se está tudo certo.
     *  • "Restrito": o app não roda nada em segundo plano (Informações do app › Bateria › Restrito). Consulta na hora.
     *  • Prioridade "rara" na ÚLTIMA troca em segundo plano (`lastBackgroundBucket`): o Android considera o app pouco
     *    usado e deixa as tarefas e despertadores dele acontecerem só de vez em quando (cerca de uma vez por dia).
     */
    fun limitWarning(ctx: Context, lastBackgroundBucket: Int): String? {
        if (Build.VERSION.SDK_INT < 28) return null
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            when {
                am.isBackgroundRestricted ->
                    "O Android deixou o Dock Líquida como \"Restrito\" em segundo plano. Nesse estado nenhuma troca automática acontece. Mude para \"Sem restrições\"."
                lastBackgroundBucket >= UsageStatsManager.STANDBY_BUCKET_RARE ->
                    "Na última troca em segundo plano, o Android tratava o Dock Líquida como app pouco usado, o que limita as trocas com o app fechado (cerca de uma por dia). Libere a bateria do app e abra-o de vez em quando."
                else -> null
            }
        } catch (e: Exception) {
            null    // aparelho que não deixa consultar: sem aviso é melhor que um aviso errado
        }
    }

    /** Lista de apps da economia de bateria: é por onde se DESLIGA a exceção (o app não consegue desfazê-la sozinho). */
    fun listIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
