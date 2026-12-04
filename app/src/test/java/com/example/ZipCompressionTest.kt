package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.transfer.BatchQueueManager
import com.example.core.transfer.QueuedFile
import com.example.core.transfer.ZipCompressionHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ZipCompressionTest {

    private lateinit var context: Context
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        tempFiles.forEach { it.delete() }
    }

    private fun createSampleFile(name: String, content: String): QueuedFile {
        val file = File(context.cacheDir, name)
        file.writeText(content)
        tempFiles.add(file)
        return QueuedFile(
            uri = Uri.fromFile(file),
            name = name,
            sizeBytes = file.length(),
            mimeType = "text/plain"
        )
    }

    @Test
    fun `zip compression helper compresses multiple files into single valid zip archive`() {
        val file1 = createSampleFile("catatan.txt", "Isi dokumen catatan penting.")
        val file2 = createSampleFile("data.csv", "id,nama\n1,Andi\n2,Budi")
        val batch = listOf(file1, file2)

        val zipped = ZipCompressionHelper.compressFilesToZip(context, batch, "arsip_uji")
        assertNotNull(zipped)
        assertEquals("arsip_uji.zip", zipped!!.name)
        assertEquals("application/zip", zipped.mimeType)
        assertTrue(zipped.sizeBytes > 0L)

        val zipFile = File(context.cacheDir, "kilatdrop_zip/arsip_uji.zip")
        assertTrue(zipFile.exists())

        ZipFile(zipFile).use { zf ->
            val entries = zf.entries().toList()
            assertEquals(2, entries.size)
            assertTrue(entries.any { it.name == "catatan.txt" })
            assertTrue(entries.any { it.name == "data.csv" })
        }
    }

    @Test
    fun `batch queue manager handles multi selection and summary correctly`() {
        val f1 = createSampleFile("a.txt", "111")
        val f2 = createSampleFile("b.txt", "2222")
        val f3 = createSampleFile("c.txt", "33333")
        val list = listOf(f1, f2, f3)

        val selected = setOf(BatchQueueManager.keyOf(f1), BatchQueueManager.keyOf(f3))
        val summary = BatchQueueManager.computeSummary(list, selected)
        assertEquals(3, summary.totalCount)
        assertEquals(2, summary.selectedCount)
        assertEquals(8L, summary.selectedBytes)
        assertEquals(12L, summary.totalBytes)
        assertFalse(summary.allSelected)

        val filtered = BatchQueueManager.filterSelectedFiles(list, selected)
        assertEquals(2, filtered.size)
        assertEquals("a.txt", filtered[0].name)
        assertEquals("c.txt", filtered[1].name)
    }
}
