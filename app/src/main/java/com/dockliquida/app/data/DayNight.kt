package com.dockliquida.app.data

import java.util.Calendar
import java.util.TimeZone

/*
 * DayNight.kt
 * --------------------------------------------------------------------------
 * Regras PURAS do álbum "Dia e noite": uma pasta com 2 fotos (uma para o dia, outra para a noite) em que a troca
 * automática alterna só entre elas. Testadas em DayNightTest.
 */

const val DN_MODE_TIME = "time"            // troca pelo relógio (horários escolhidos por você)
const val DN_MODE_THEME = "theme"          // troca pelo tema claro/escuro do celular
const val DN_DEFAULT_DAY_START = 6 * 60    // 06:00, em minutos desde a meia-noite
const val DN_DEFAULT_NIGHT_START = 18 * 60 // 18:00
const val DAY_NIGHT_SLOTS = 2              // o álbum comporta exatamente 2 fotos

/**
 * É noite pelo relógio? Tudo em minutos desde a meia-noite.
 * Normal: o dia vai de `dayStart` até `nightStart` (ex.: 06:00 → 18:00) e o resto é noite.
 * Se o "dia" começar DEPOIS da "noite" (ex.: quem trabalha à noite: dia às 20:00, noite às 08:00), a conta vira ao contrário.
 * Horários iguais não têm como separar dia de noite: fica sempre dia.
 */
internal fun isNightByClock(nowMinutes: Int, dayStart: Int, nightStart: Int): Boolean {
    if (dayStart == nightStart) return false
    return if (dayStart < nightStart) nowMinutes < dayStart || nowMinutes >= nightStart
    else nowMinutes in nightStart until dayStart
}

/** "06:00" a partir de minutos desde a meia-noite. */
internal fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/**
 * Mantém os "espaços" do álbum Dia e noite coerentes com as fotos que realmente estão nele:
 *  • um espaço que aponta para foto que saiu do álbum (ou foi apagada) fica vazio;
 *  • espaço vazio é preenchido com a foto do álbum que ainda não tem papel (a mais antiga primeiro);
 *  • a mesma foto nunca ocupa os dois espaços.
 * Álbuns comuns passam sem mudança.
 */
internal fun normalizeDayNight(walls: List<Wall>, albums: List<Album>): List<Album> = albums.map { album ->
    if (!album.dayNight) album
    else {
        val members = walls.filter { it.albumId == album.id }.sortedBy { it.addedAt }.map { it.id }
        var day = album.dayId?.takeIf { it in members }
        var night = album.nightId?.takeIf { it in members && it != day }
        if (day == null) day = members.firstOrNull { it != night }
        if (night == null) night = members.firstOrNull { it != day }
        if (day == album.dayId && night == album.nightId) album else album.copy(dayId = day, nightId = night)
    }
}

/**
 * Próximo instante (em milissegundos) em que o dia vira noite ou a noite vira dia, depois de `nowMs`.
 * Considera hoje e amanhã, então sempre devolve um horário no futuro. É o que o despertador usa para acordar o app
 * na hora certa em vez de esperar o Android lembrar sozinho.
 */
internal fun nextDayNightBoundary(nowMs: Long, dayStartMin: Int, nightStartMin: Int, zone: TimeZone = TimeZone.getDefault()): Long {
    fun at(minuteOfDay: Int, plusDays: Int): Long {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = nowMs
        c.add(Calendar.DAY_OF_YEAR, plusDays)
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        c.set(Calendar.MINUTE, minuteOfDay % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
    return listOf(dayStartMin, nightStartMin).flatMap { listOf(at(it, 0), at(it, 1)) }
        .filter { it > nowMs }.minOrNull() ?: (nowMs + 15 * 60_000L)
}
