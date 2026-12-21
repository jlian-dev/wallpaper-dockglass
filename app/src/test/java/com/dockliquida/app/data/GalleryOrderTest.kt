package com.dockliquida.app.data

import com.dockliquida.app.glass.GlassParams
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryOrderTest {
    private fun wall(id: String, name: String = id, addedAt: Long = 0L, favorite: Boolean = false, label: String = "") = Wall(
        id = id, kind = Kind.FIXED, name = name, addedAt = addedAt, albumId = null,
        origW = 100, origH = 200, outMode = OutMode.DEVICE, outW = 100, outH = 200, dock = GlassParams(), favorite = favorite, label = label
    )

    @Test fun searchIgnoresAccentsAndCase() {
        val walls = listOf(wall("1", "MAÇÃ.jpg"), wall("2", "banana.png"), wall("3", "Praia do Forte"))
        assertEquals(listOf("1"), filterWalls(walls, "maca", false).map { it.id })
        assertEquals(listOf("3"), filterWalls(walls, "  FORTE ", false).map { it.id })
        assertEquals(listOf("1", "2", "3"), filterWalls(walls, "", false).map { it.id })       // busca vazia não filtra
        assertEquals(emptyList<String>(), filterWalls(walls, "uva", false).map { it.id })
    }

    @Test fun searchUsesTheNameTheUserGaveOtherwiseTheFileName() {
        val walls = listOf(
            wall("1", name = "IMG_2034.jpg", label = "Carro vermelho"),      // tem nome: a busca olha o nome, não o arquivo
            wall("2", name = "pôr do sol.png"),                              // sem nome: cai no nome do arquivo
            wall("3", name = "foto_carro.jpg", label = "Praia")              // o nome dado vale mais que o do arquivo
        )
        assertEquals(listOf("1"), filterWalls(walls, "carro", false).map { it.id })
        assertEquals(listOf("2"), filterWalls(walls, "por do sol", false).map { it.id })
        assertEquals(listOf("3"), filterWalls(walls, "praia", false).map { it.id })
        assertEquals(emptyList<String>(), filterWalls(walls, "img", false).map { it.id })
    }

    @Test fun favoritesFilterCombinesWithSearch() {
        val walls = listOf(wall("1", "mar", favorite = true), wall("2", "mar azul"), wall("3", "céu", favorite = true))
        assertEquals(listOf("1", "3"), filterWalls(walls, "", true).map { it.id })
        assertEquals(listOf("1"), filterWalls(walls, "mar", true).map { it.id })
    }

    @Test fun sortModes() {
        val walls = listOf(wall("a", "Zebra", addedAt = 2), wall("b", "abelha", addedAt = 3), wall("c", "Árvore", addedAt = 1))
        val library = libraryOrderOf(listOf(walls[2], walls[0], walls[1]))                  // ordem manual: c, a, b
        assertEquals(listOf("b", "a", "c"), sortWalls(walls, GallerySort.RECENT, library).map { it.id })
        assertEquals(listOf("c", "a", "b"), sortWalls(walls, GallerySort.OLDEST, library).map { it.id })
        assertEquals(listOf("b", "c", "a"), sortWalls(walls, GallerySort.NAME, library).map { it.id })   // abelha, Árvore, Zebra
        assertEquals(listOf("c", "a", "b"), sortWalls(walls, GallerySort.MANUAL, library).map { it.id })
    }

    @Test fun unknownSortKeyFallsBackToRecent() {
        assertEquals(GallerySort.RECENT, GallerySort.fromKey("qualquer coisa"))
        assertEquals(GallerySort.RECENT, GallerySort.fromKey(null))
        assertEquals(GallerySort.MANUAL, GallerySort.fromKey("manual"))
    }

    @Test fun reorderOnlyMovesTheGivenWallsAmongThemselves() {
        val all = listOf(wall("a"), wall("b"), wall("c"), wall("d"))
        // c e a trocam de lugar entre si; b e d (que não foram citadas) ficam onde estavam
        assertEquals(listOf("c", "b", "a", "d"), reorderWalls(all, listOf("c", "a")).map { it.id })
    }

    @Test fun reorderIgnoresUnknownAndRepeatedIds() {
        val all = listOf(wall("a"), wall("b"), wall("c"))
        assertEquals(listOf("c", "b", "a"), reorderWalls(all, listOf("c", "apagada", "a", "c")).map { it.id })
        assertEquals(listOf("a", "b", "c"), reorderWalls(all, emptyList()).map { it.id })
    }
}
