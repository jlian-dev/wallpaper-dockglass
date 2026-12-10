package com.dockliquida.app.data

import com.dockliquida.app.glass.GlassParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RotationOrderTest {
    private fun wall(n: Int) = Wall(n.toString(), Kind.ROTATION, "Foto $n", n.toLong(), null,
        100, 200, OutMode.DEVICE, 100, 200, GlassParams())

    private val photos = (1..4).map(::wall)
    private val order = RotationOrder(true, listOf("3", "1"), "primeira")

    @Test fun disabledOrEmptySelectionUsesTheOriginalCursorAndQueue() {
        assertNull(order.copy(enabled = false).customQueue(photos))
        assertNull(order.copy(ids = emptyList()).customQueue(photos))
        assertNull(order.copy(ids = listOf("apagada")).customQueue(photos))
        assertNull(order.customQueue(emptyList()))
    }

    @Test fun ranksOnlyEligiblePhotosAndLeavesTheRestInDateOrder() {
        val selected = order.copy(ids = listOf("4", "3", "4", "apagada", "1"))
        val eligible = listOf(photos[0], photos[1], photos[3], wall(5))
        assertEquals(listOf("4", "1", "2", "5"), selected.customQueue(eligible)!!.map { it.id })
    }

    @Test fun startsAtOneAfterAnEditAndRemembersProgressBetweenRuns() {
        val queue = order.customQueue(photos)!!
        assertEquals(0, order.startIndex(queue, "anterior", "3", "1"))
        assertEquals(1, order.startIndex(queue, order.revision, "3", "1"))
        assertEquals(0, order.startIndex(queue, order.revision, "4", "3"))
        val afterDelete = queue.filter { it.id != "1" }
        assertEquals("2", afterDelete[order.startIndex(afterDelete, order.revision, "1", "2")].id)
    }

    @Test fun aLargeGalleryCompletesAWholeCycle() {
        val all = (1..800).map(::wall)
        val sequence = order.copy(ids = listOf("800", "430", "1"))
        val queue = sequence.customQueue(all)!!
        val visited = mutableListOf<String>()
        var index = sequence.startIndex(queue, null, null, null)
        repeat(all.size) {
            val current = queue[index].id
            visited += current
            index = sequence.startIndex(queue, sequence.revision, current, null)
        }
        assertEquals(listOf("800", "430", "1", "2"), visited.take(4))
        assertEquals(all.size, visited.distinct().size)
        assertEquals(0, index)
    }
}
