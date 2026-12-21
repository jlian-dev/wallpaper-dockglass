package com.dockliquida.app.data

import java.text.Normalizer

/*
 * GalleryOrder.kt
 * --------------------------------------------------------------------------
 * Regras PURAS (sem Android, sem disco) de busca, favoritas e ordem da galeria. Ficam num arquivo próprio para
 * poderem ser testadas sem abrir o app (veja GalleryOrderTest).
 */

/** Como a galeria ordena as fotos. `key` é o texto guardado nas preferências. */
enum class GallerySort(val key: String, val label: String) {
    RECENT("recent", "Recentes"),          // a última foto adicionada aparece primeiro
    OLDEST("oldest", "Antigas"),           // a primeira foto adicionada aparece primeiro
    NAME("name", "Nome"),                  // A → Z
    MANUAL("manual", "Minha ordem");       // a ordem que você montou arrastando as fotos

    companion object {
        /** Valor desconhecido (preferência antiga/estragada) vira "Recentes", que é o comportamento de sempre. */
        fun fromKey(key: String?): GallerySort = values().firstOrNull { it.key == key } ?: RECENT
    }
}

/** Texto "sem enfeites" para comparar na busca: sem acentos, tudo minúsculo ("Maçã" e "maca" ficam iguais). */
internal fun foldText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

/**
 * Aplica a busca e o filtro "só favoritas". Busca vazia não filtra nada.
 * A busca procura no NOME que o usuário deu à foto; se ela ainda não tem nome, usa o nome do arquivo.
 */
internal fun filterWalls(walls: List<Wall>, query: String, onlyFavorites: Boolean): List<Wall> {
    val wanted = foldText(query)
    return walls.filter { wall ->
        (!onlyFavorites || wall.favorite) && (wanted.isEmpty() || foldText(wall.label.ifBlank { wall.name }).contains(wanted))
    }
}

/** Posição de cada foto na biblioteca inteira (é nela que a "Minha ordem" fica gravada). */
internal fun libraryOrderOf(walls: List<Wall>): Map<String, Int> =
    walls.withIndex().associate { (index, wall) -> wall.id to index }

/** Ordena a lista conforme o modo escolhido. Empates desempatam por data, então o resultado é sempre estável. */
internal fun sortWalls(walls: List<Wall>, sort: GallerySort, libraryOrder: Map<String, Int>): List<Wall> = when (sort) {
    GallerySort.RECENT -> walls.sortedByDescending { it.addedAt }
    GallerySort.OLDEST -> walls.sortedBy { it.addedAt }
    GallerySort.NAME -> walls.sortedWith(compareBy<Wall>({ foldText(it.name) }, { it.addedAt }))
    GallerySort.MANUAL -> walls.sortedBy { libraryOrder[it.id] ?: Int.MAX_VALUE }
}

/**
 * Grava a nova ordem na biblioteca. Só as fotos de `orderedIds` mudam de lugar, e elas trocam de lugar ENTRE SI:
 * ocupam as mesmas posições de antes, só que na ordem nova. As outras fotos (de outro álbum, da outra galeria)
 * não se mexem, então reordenar um álbum não bagunça o resto.
 */
internal fun reorderWalls(list: List<Wall>, orderedIds: List<String>): List<Wall> {
    val byId = list.associateBy { it.id }
    val ids = orderedIds.distinct().filter { it in byId }              // ignora ids que não existem mais
    val inNewOrder = ids.map { byId.getValue(it) }.iterator()
    val affected = ids.toHashSet()
    return list.map { wall -> if (wall.id in affected) inNewOrder.next() else wall }
}
