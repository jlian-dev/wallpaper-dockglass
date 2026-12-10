package com.dockliquida.app.data

import com.dockliquida.app.glass.GlassParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailDockTest {
    private val dock = GlassParams(w = 40, h = 20, y = 160)
    private val photo = Wall(
        id = "foto", kind = Kind.FIXED, name = "foto", addedAt = 0L, albumId = null,
        origW = 100, origH = 200, outMode = OutMode.DEVICE, outW = 100, outH = 200, dock = dock
    )

    @Test fun dockNeedsPositiveDimensionsAndSomeOverlap() {
        assertTrue(dock.isDockVisibleIn(100, 200))
        assertFalse(GlassParams().isDockVisibleIn(100, 200))
        assertFalse(dock.copy(h = 0).isDockVisibleIn(100, 200))
        assertFalse(dock.isDockVisibleIn(0, 200))
        assertTrue(dock.copy(x = -69, y = -19).isDockVisibleIn(100, 200))
        assertFalse(dock.copy(x = -70).isDockVisibleIn(100, 200))
        assertFalse(dock.copy(x = 70).isDockVisibleIn(100, 200))
        assertFalse(dock.copy(y = -20).isDockVisibleIn(100, 200))
        assertFalse(dock.copy(y = 200).isDockVisibleIn(100, 200))
    }

    @Test fun thumbnailUsesTheDockSelectedByTheHomeScreenSettings() {
        val wall = photo.copy(dock = dock.copy(h = 0, zoom = 145, panX = 10))
        val shared = SavedDock(GlassParams(w = 80, h = 40, y = 320), width = 200, height = 400)
        val effective = wall.homeDock(shared)
        assertFalse(wall.homeDock(null).isDockVisibleIn(wall.outW, wall.outH))
        assertTrue(effective.isDockVisibleIn(wall.outW, wall.outH))
        assertEquals(160, effective.y)
        assertEquals(40, effective.w)
        assertEquals(145, effective.zoom)
        assertEquals(10, effective.panX)
        assertFalse(photo.homeDock(shared.copy(params = GlassParams())).isDockVisibleIn(photo.outW, photo.outH))
    }

    @Test fun disablingOneDockPreservesItsPresetAndLockEdition() {
        val configured = photo.copy(lock = LockWallpaper(params = GlassParams(zoom = 180)))
        val hidden = configured.copy(dockEnabled = false)
        val shared = SavedDock(dock.copy(y = 80), width = 100, height = 200)
        assertFalse(hidden.showsHomeDock(null))
        assertFalse(hidden.showsHomeDock(shared))
        assertEquals(configured.dock, hidden.homeDock(shared))
        assertEquals(configured.lock, hidden.lock)
        assertTrue(photo.showsHomeDock(shared))
        val restored = hidden.copy(dockEnabled = true)
        assertTrue(restored.showsHomeDock(null))
        assertEquals(configured.homeDock(shared), restored.homeDock(shared))
    }
}
