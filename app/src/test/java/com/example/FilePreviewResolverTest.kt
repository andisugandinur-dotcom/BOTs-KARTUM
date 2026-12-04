package com.example

import com.example.ui.components.DocumentVisualType
import com.example.ui.components.FilePreviewResolver
import com.example.ui.components.PreviewMode
import org.junit.Assert.assertEquals
import org.junit.Test

class FilePreviewResolverTest {

    @Test
    fun resolve_usesCoilThumbnail_forImageMimeAndImageExtensions() {
        val jpegSpec = FilePreviewResolver.resolve("image/jpeg", "liburan.jpg")
        assertEquals(PreviewMode.COIL_IMAGE_THUMBNAIL, jpegSpec.mode)
        assertEquals(DocumentVisualType.IMAGE, jpegSpec.visualType)
        assertEquals("JPG", jpegSpec.badgeText)

        // Even when Android returns generic octet-stream, image extensions still trigger Coil thumbnail
        val heicFallback = FilePreviewResolver.resolve("application/octet-stream", "foto_kamera.heic")
        assertEquals(PreviewMode.COIL_IMAGE_THUMBNAIL, heicFallback.mode)
        assertEquals("HEIC", heicFallback.badgeText)
    }

    @Test
    fun resolve_selectsSpecificDocumentIconsAndBadges() {
        val pdf = FilePreviewResolver.resolve("application/pdf", "kontrak.pdf")
        assertEquals(PreviewMode.DOCUMENT_ICON, pdf.mode)
        assertEquals(DocumentVisualType.PDF, pdf.visualType)
        assertEquals("PDF", pdf.badgeText)

        val docx = FilePreviewResolver.resolve(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "proposal.docx"
        )
        assertEquals(DocumentVisualType.WORD, docx.visualType)
        assertEquals("DOCX", docx.badgeText)

        val xlsx = FilePreviewResolver.resolve("application/octet-stream", "anggaran_2026.xlsx")
        assertEquals(DocumentVisualType.SPREADSHEET, xlsx.visualType)
        assertEquals("XLSX", xlsx.badgeText)

        val pptx = FilePreviewResolver.resolve("application/octet-stream", "materi.pptx")
        assertEquals(DocumentVisualType.PRESENTATION, pptx.visualType)
        assertEquals("PPTX", pptx.badgeText)

        val zip = FilePreviewResolver.resolve("application/zip", "arsip_proyek.zip")
        assertEquals(DocumentVisualType.ARCHIVE, zip.visualType)
        assertEquals("ZIP", zip.badgeText)

        val apk = FilePreviewResolver.resolve("application/vnd.android.package-archive", "app-release.apk")
        assertEquals(DocumentVisualType.APK, apk.visualType)
        assertEquals("APK", apk.badgeText)
    }

    @Test
    fun resolve_handlesExtensionlessUnknownFilesGracefully() {
        val unknown = FilePreviewResolver.resolve("application/octet-stream", "README")
        assertEquals(PreviewMode.DOCUMENT_ICON, unknown.mode)
        assertEquals(DocumentVisualType.GENERIC, unknown.visualType)
        assertEquals("FILE", unknown.badgeText)
    }
}
