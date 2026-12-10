package com.dockliquida.app.data

internal data class RotationOrder(
    val enabled: Boolean = false,
    val ids: List<String> = emptyList(),
    val revision: String = ""
) {
    /** A fila recebida já foi filtrada pelo slideshow e ordenada da mais antiga para a mais recente. */
    fun customQueue(eligible: List<Wall>): List<Wall>? {
        if (!enabled || ids.isEmpty() || eligible.isEmpty()) return null
        val remaining = eligible.associateByTo(LinkedHashMap<String, Wall>()) { it.id }
        val first = ids.mapNotNull { remaining.remove(it) }
        return if (first.isEmpty()) null else first + remaining.values
    }

    /** Uma sequência nova começa no nº 1. Se a última foto sumiu, procura a próxima por ID. */
    fun startIndex(queue: List<Wall>, savedRevision: String?, lastId: String?, nextId: String?): Int {
        if (queue.isEmpty() || revision != savedRevision) return 0
        val last = queue.indexOfFirst { it.id == lastId }
        if (last >= 0) return (last + 1) % queue.size
        return queue.indexOfFirst { it.id == nextId }.coerceAtLeast(0)
    }
}
