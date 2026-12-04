package com.example.core.transfer

data class BatchQueueSummary(
    val totalCount: Int,
    val selectedCount: Int,
    val selectedBytes: Long,
    val totalBytes: Long,
    val allSelected: Boolean
)

object BatchQueueManager {

    fun keyOf(file: QueuedFile): String = file.uri.toString()

    fun <T> mergeUniqueByKey(
        existing: List<T>,
        incoming: List<T>,
        keySelector: (T) -> String
    ): List<T> {
        if (incoming.isEmpty()) return existing
        val existingKeys = existing.mapTo(HashSet(existing.size)) { keySelector(it) }
        val additions = incoming.filter { existingKeys.add(keySelector(it)) }
        return existing + additions
    }

    fun mergeUniqueFiles(
        existing: List<QueuedFile>,
        incoming: List<QueuedFile>
    ): List<QueuedFile> = mergeUniqueByKey(existing, incoming, ::keyOf)

    fun toggleSelection(selectedKeys: Set<String>, key: String): Set<String> {
        return if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun <T> selectAllByKey(items: List<T>, keySelector: (T) -> String): Set<String> {
        return items.mapTo(LinkedHashSet(items.size)) { keySelector(it) }
    }

    fun selectAll(items: List<QueuedFile>): Set<String> = selectAllByKey(items, ::keyOf)

    fun <T> retainValidSelectionsByKey(
        items: List<T>,
        selectedKeys: Set<String>,
        keySelector: (T) -> String
    ): Set<String> {
        val validKeys = items.mapTo(HashSet(items.size)) { keySelector(it) }
        return selectedKeys.filterTo(LinkedHashSet()) { it in validKeys }
    }

    fun <T> filterSelectedByKey(
        items: List<T>,
        selectedKeys: Set<String>,
        keySelector: (T) -> String
    ): List<T> {
        if (items.isEmpty() || selectedKeys.isEmpty()) return emptyList()
        return items.filter { keySelector(it) in selectedKeys }
    }

    fun filterSelectedFiles(
        items: List<QueuedFile>,
        selectedKeys: Set<String>
    ): List<QueuedFile> = filterSelectedByKey(items, selectedKeys, ::keyOf)

    fun <T> computeSummaryByKey(
        items: List<T>,
        selectedKeys: Set<String>,
        keySelector: (T) -> String,
        sizeSelector: (T) -> Long
    ): BatchQueueSummary {
        var selectedCount = 0
        var selectedBytes = 0L
        var totalBytes = 0L
        items.forEach { item ->
            val safeSize = sizeSelector(item).coerceAtLeast(0L)
            totalBytes += safeSize
            if (keySelector(item) in selectedKeys) {
                selectedCount++
                selectedBytes += safeSize
            }
        }
        return BatchQueueSummary(
            totalCount = items.size,
            selectedCount = selectedCount,
            selectedBytes = selectedBytes,
            totalBytes = totalBytes,
            allSelected = items.isNotEmpty() && selectedCount == items.size
        )
    }

    fun computeSummary(
        items: List<QueuedFile>,
        selectedKeys: Set<String>
    ): BatchQueueSummary = computeSummaryByKey(items, selectedKeys, ::keyOf) { it.sizeBytes }
}
