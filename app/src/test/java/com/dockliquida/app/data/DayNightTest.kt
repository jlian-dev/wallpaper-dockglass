package com.dockliquida.app.data

import com.dockliquida.app.glass.GlassParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DayNightTest {
    private fun min(h: Int, m: Int = 0) = h * 60 + m

    @Test fun normalDayAndNight() {
        val day = min(6); val night = min(18)
        assertTrue(isNightByClock(min(0), day, night))
        assertTrue(isNightByClock(min(5, 59), day, night))
        assertFalse(isNightByClock(min(6), day, night))          // o dia começa EXATAMENTE às 06:00
        assertFalse(isNightByClock(min(17, 59), day, night))
        assertTrue(isNightByClock(min(18), day, night))          // a noite começa EXATAMENTE às 18:00
        assertTrue(isNightByClock(min(23, 59), day, night))
    }

    @Test fun dayThatStartsAfterNightWrapsAround() {
        val day = min(20); val night = min(8)                    // quem trabalha à noite: "dia" às 20:00, "noite" às 08:00
        assertFalse(isNightByClock(min(21), day, night))
        assertFalse(isNightByClock(min(3), day, night))
        assertTrue(isNightByClock(min(8), day, night))
        assertTrue(isNightByClock(min(19, 59), day, night))
    }

    @Test fun equalTimesAreAlwaysDay() {
        assertFalse(isNightByClock(min(3), min(6), min(6)))
        assertFalse(isNightByClock(min(12), min(6), min(6)))
    }

    @Test fun formatsMinutes() {
        assertEquals("00:00", formatMinutes(0))
        assertEquals("06:05", formatMinutes(min(6, 5)))
        assertEquals("18:30", formatMinutes(min(18, 30)))
    }

    private fun wall(id: String, albumId: String?, addedAt: Long) = Wall(
        id = id, kind = Kind.ROTATION, name = id, addedAt = addedAt, albumId = albumId,
        origW = 100, origH = 200, outMode = OutMode.DEVICE, outW = 100, outH = 200, dock = GlassParams()
    )
    private fun album(day: String? = null, night: String? = null) =
        Album("al", "Dia e noite", Kind.ROTATION, dayNight = true, dayId = day, nightId = night)

    @Test fun slotsFillFromTheAlbumPhotosOldestFirst() {
        val walls = listOf(wall("w2", "al", 2), wall("w1", "al", 1), wall("fora", null, 0))
        val fixed = normalizeDayNight(walls, listOf(album())).single()
        assertEquals("w1", fixed.dayId)
        assertEquals("w2", fixed.nightId)
    }

    @Test fun slotsKeepTheUsersChoice() {
        val walls = listOf(wall("w1", "al", 1), wall("w2", "al", 2))
        val fixed = normalizeDayNight(walls, listOf(album(day = "w2", night = "w1"))).single()
        assertEquals("w2", fixed.dayId)
        assertEquals("w1", fixed.nightId)
    }

    @Test fun aRemovedPhotoLeavesItsSlotEmpty() {
        val walls = listOf(wall("w2", "al", 2))                  // w1 saiu do álbum
        val fixed = normalizeDayNight(walls, listOf(album(day = "w1", night = "w2"))).single()
        assertNull(fixed.dayId)
        assertEquals("w2", fixed.nightId)
    }

    @Test fun theSamePhotoNeverTakesBothSlots() {
        val walls = listOf(wall("w1", "al", 1), wall("w2", "al", 2))
        val fixed = normalizeDayNight(walls, listOf(album(day = "w2", night = "w2"))).single()
        assertEquals("w2", fixed.dayId)
        assertEquals("w1", fixed.nightId)
    }

    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(h: Int, m: Int = 0, day: Int = 19): Long =
        Calendar.getInstance(utc).apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    @Test fun nextBoundaryIsTodayWhenItIsStillAhead() =
        assertEquals(at(18), nextDayNightBoundary(at(10), min(6), min(18), utc))

    @Test fun nextBoundaryRollsToTomorrowAfterTheLastOne() =
        assertEquals(at(6, 0, day = 20), nextDayNightBoundary(at(19), min(6), min(18), utc))

    @Test fun nextBoundaryIsStrictlyInTheFuture() =
        assertEquals(at(6, 0, day = 20), nextDayNightBoundary(at(18), min(6), min(18), utc))

    @Test fun regularAlbumsAreUntouched() {
        val regular = Album("x", "Comum", Kind.ROTATION)
        assertSame(regular, normalizeDayNight(listOf(wall("w1", "x", 1)), listOf(regular)).single())
    }
}
