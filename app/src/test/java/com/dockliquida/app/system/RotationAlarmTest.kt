package com.dockliquida.app.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RotationAlarmTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val hour = 3_600_000L
    private fun at(h: Int, m: Int = 0, day: Int = 19): Long =
        Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    private fun trigger(
        now: Long, rotOn: Boolean = true, dayNight: Boolean = false, byTheme: Boolean = false,
        hours: Int = 24, last: Long = 0L, base: Long = 0L, overdue: Long = 5_000L
    ) = nextRotationTrigger(
        nowMs = now, rotOn = rotOn, dayNightActive = dayNight, dayNightByTheme = byTheme,
        dayStartMin = 6 * 60, nightStartMin = 18 * 60, intervalHours = hours,
        lastRotationAt = last, armedBase = base, overdueDelayMs = overdue, zone = utc
    )

    @Test fun neverRotatedIsDue() = assertTrue(isRotationDue(at(10), 0L, 24))

    @Test fun notDueRightAfterARotation() = assertFalse(isRotationDue(at(10, 30), at(10), 24))

    @Test fun dueAfterNinetyPercentOfTheInterval() {
        val last = at(0)                                                   // 90% de 24 h = 21 h 36 min
        assertFalse(isRotationDue(at(21, 35), last, 24))
        assertTrue(isRotationDue(at(21, 36), last, 24))
    }

    @Test fun noAlarmWhenAutoSwapIsOff() = assertNull(trigger(at(10), rotOn = false))

    @Test fun intervalAlarmIsLastSwapPlusInterval() =
        assertEquals(at(16), trigger(at(12), hours = 6, last = at(10)))

    @Test fun overdueSwapRingsSoon() =
        assertEquals(at(12) + 5_000L, trigger(at(12), hours = 6, last = at(0)))

    @Test fun beforeTheFirstSwapTheArmedBaseCounts() =
        assertEquals(at(9) + 24 * hour, trigger(at(10), hours = 24, last = 0L, base = at(9)))

    @Test fun aMoreRecentRestartOfTheCountWinsOverAnOldSwap() =
        assertEquals(at(10) + 6 * hour, trigger(at(10, 5), hours = 6, last = at(0), base = at(10)))

    @Test fun dayNightByClockRingsAtTheNextBoundary() =
        assertEquals(at(18) + 5_000L, trigger(at(10), dayNight = true))

    @Test fun dayNightByThemePollsEveryFifteenMinutes() =
        assertEquals(at(10) + 15 * 60_000L, trigger(at(10), dayNight = true, byTheme = true))
}
