package com.example

import com.example.core.transfer.BatchQueueManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class FakeQueueEntry(
    val id: String,
    val name: String,
    val sizeBytes: Long
)

class BatchQueueManagerTest {

    @Test
    fun mergeUniqueByKey_appendsNewFilesWithoutDuplicates() {
        val batch1 = listOf(
            FakeQueueEntry("uri://1", "foto.jpg", 1_000_000L),
            FakeQueueEntry("uri://2", "laporan.pdf", 500_000L)
        )
        val batch2 = listOf(
            FakeQueueEntry("uri://2", "laporan.pdf", 500_000L),
            FakeQueueEntry("uri://3", "klip.mp4", 12_000_000L)
        )

        val merged = BatchQueueManager.mergeUniqueByKey(batch1, batch2) { it.id }
        assertEquals(3, merged.size)
        assertEquals(listOf("uri://1", "uri://2", "uri://3"), merged.map { it.id })
    }

    @Test
    fun selectionAndSummary_trackSelectedCountAndBytesAccurately() {
        val items = listOf(
            FakeQueueEntry("uri://1", "foto.jpg", 1_000_000L),
            FakeQueueEntry("uri://2", "laporan.pdf", 500_000L),
            FakeQueueEntry("uri://3", "klip.mp4", 4_500_000L)
        )

        val allSelected = BatchQueueManager.selectAllByKey(items) { it.id }
        val fullSummary = BatchQueueManager.computeSummaryByKey(
            items = items,
            selectedKeys = allSelected,
            keySelector = { it.id },
            sizeSelector = { it.sizeBytes }
        )
        assertEquals(3, fullSummary.totalCount)
        assertEquals(3, fullSummary.selectedCount)
        assertEquals(6_000_000L, fullSummary.selectedBytes)
        assertTrue(fullSummary.allSelected)

        val toggled = BatchQueueManager.toggleSelection(allSelected, "uri://2")
        val partialSummary = BatchQueueManager.computeSummaryByKey(
            items = items,
            selectedKeys = toggled,
            keySelector = { it.id },
            sizeSelector = { it.sizeBytes }
        )
        assertEquals(2, partialSummary.selectedCount)
        assertEquals(5_500_000L, partialSummary.selectedBytes)
        assertFalse(partialSummary.allSelected)

        val filtered = BatchQueueManager.filterSelectedByKey(items, toggled) { it.id }
        assertEquals(listOf("foto.jpg", "klip.mp4"), filtered.map { it.name })
    }
}
