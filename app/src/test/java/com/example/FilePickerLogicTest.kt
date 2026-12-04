package com.example

import com.example.core.transfer.FormatUtils
import com.example.ui.components.FileCategory
import com.example.ui.components.QueueFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePickerLogicTest {

    @Test
    fun `file category classifies documents images videos archives accurately`() {
        assertEquals(FileCategory.DOCUMENT, FileCategory.fromMimeType("application/pdf", "kontrak.pdf"))
        assertEquals(FileCategory.IMAGE, FileCategory.fromMimeType("image/jpeg", "foto.jpg"))
        assertEquals(FileCategory.VIDEO, FileCategory.fromMimeType("video/mp4", "rekaman.mp4"))
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromMimeType("application/zip", "berkas.zip"))
        assertEquals(FileCategory.AUDIO, FileCategory.fromMimeType("audio/mpeg", "musik.mp3"))
    }

    @Test
    fun `queue filter matches expected mime categories`() {
        assertTrue(QueueFilter.ALL.matchesMetadata("application/pdf", "laporan.pdf"))
        assertTrue(QueueFilter.ALL.matchesMetadata("image/png", "gambar.png"))
        assertTrue(QueueFilter.ALL.matchesMetadata("video/mp4", "klip.mp4"))

        assertTrue(QueueFilter.DOCUMENT.matchesMetadata("application/pdf", "laporan.pdf"))
        assertFalse(QueueFilter.DOCUMENT.matchesMetadata("image/png", "gambar.png"))

        assertTrue(QueueFilter.IMAGE.matchesMetadata("image/png", "gambar.png"))
        assertFalse(QueueFilter.IMAGE.matchesMetadata("video/mp4", "klip.mp4"))

        assertTrue(QueueFilter.VIDEO.matchesMetadata("video/mp4", "klip.mp4"))
        assertFalse(QueueFilter.VIDEO.matchesMetadata("application/pdf", "laporan.pdf"))
    }

    @Test
    fun `formatBytes formats sizes cleanly`() {
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("1.50 MB", FormatUtils.formatBytes(1_572_864L))
    }
}
