package com.example

import com.example.core.vault.RemoteVaultFile
import com.example.core.vault.RemoteVaultState
import com.example.core.vault.VaultFileItem
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SharedVaultManagerTest {

    @Test
    fun testVaultFileItem_mediaTypeDetection() {
        val photo = VaultFileItem(
            id = "v_1",
            name = "liburan_bali.jpg",
            sizeBytes = 2_500_000L,
            mimeType = "image/jpeg",
            localFilePath = "/data/data/com.example/files/shared_vault/v_1_liburan_bali.jpg"
        )
        assertTrue("photo should be recognized as image", photo.isImage)
        assertFalse("photo should not be video", photo.isVideo)
        assertFalse("photo should not be audio", photo.isAudio)

        val video = VaultFileItem(
            id = "v_2",
            name = "rekaman_pantai.mp4",
            sizeBytes = 15_000_000L,
            mimeType = "video/mp4",
            localFilePath = "/data/data/com.example/files/shared_vault/v_2_rekaman_pantai.mp4"
        )
        assertTrue("video should be recognized as video", video.isVideo)
        assertFalse("video should not be image", video.isImage)

        val music = VaultFileItem(
            id = "v_3",
            name = "lagu_favorit.mp3",
            sizeBytes = 4_200_000L,
            mimeType = "audio/mpeg",
            localFilePath = "/data/data/com.example/files/shared_vault/v_3_lagu_favorit.mp3"
        )
        assertTrue("music should be recognized as audio", music.isAudio)

        val doc = VaultFileItem(
            id = "v_4",
            name = "laporan_keuangan.pdf",
            sizeBytes = 850_000L,
            mimeType = "application/pdf",
            localFilePath = "/data/data/com.example/files/shared_vault/v_4_laporan_keuangan.pdf"
        )
        assertTrue("document should be recognized as document", doc.isDocument)
    }

    @Test
    fun testRemoteVaultJsonParsing() {
        val jsonString = """
            {
              "hostDeviceName": "Galaxy S23 Ultra",
              "fileCount": 2,
              "totalBytes": 17500000,
              "files": [
                {
                  "id": "v_abc1",
                  "name": "pemandangan.jpg",
                  "sizeBytes": 2500000,
                  "mimeType": "image/jpeg",
                  "previewUrl": "/vault/raw/v_abc1",
                  "rawUrl": "/vault/raw/v_abc1",
                  "downloadUrl": "/vault/dl/v_abc1",
                  "isImage": true,
                  "isVideo": false,
                  "isAudio": false,
                  "isDocument": false
                },
                {
                  "id": "v_abc2",
                  "name": "tutorial.mp4",
                  "sizeBytes": 15000000,
                  "mimeType": "video/mp4",
                  "previewUrl": "/vault/raw/v_abc2",
                  "rawUrl": "/vault/raw/v_abc2",
                  "downloadUrl": "/vault/dl/v_abc2",
                  "isImage": false,
                  "isVideo": true,
                  "isAudio": false,
                  "isDocument": false
                }
              ]
            }
        """.trimIndent()

        val json = JSONObject(jsonString)
        val hostName = json.getString("hostDeviceName")
        assertEquals("Galaxy S23 Ultra", hostName)

        val array = json.getJSONArray("files")
        assertEquals(2, array.length())

        val target = "http://192.168.49.1:8080"
        val remoteFiles = mutableListOf<RemoteVaultFile>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val id = obj.getString("id")
            remoteFiles.add(
                RemoteVaultFile(
                    id = id,
                    name = obj.getString("name"),
                    sizeBytes = obj.getLong("sizeBytes"),
                    mimeType = obj.getString("mimeType"),
                    previewUrl = "$target/vault/raw/$id",
                    rawUrl = "$target/vault/raw/$id",
                    downloadUrl = "$target/vault/dl/$id",
                    isImage = obj.getBoolean("isImage"),
                    isVideo = obj.getBoolean("isVideo"),
                    isAudio = obj.getBoolean("isAudio"),
                    isDocument = obj.getBoolean("isDocument")
                )
            )
        }

        assertEquals(2, remoteFiles.size)
        val first = remoteFiles[0]
        assertEquals("pemandangan.jpg", first.name)
        assertTrue(first.isImage)
        assertEquals("http://192.168.49.1:8080/vault/raw/v_abc1", first.previewUrl)

        val second = remoteFiles[1]
        assertEquals("tutorial.mp4", second.name)
        assertTrue(second.isVideo)
        assertEquals("http://192.168.49.1:8080/vault/dl/v_abc2", second.downloadUrl)
    }

    @Test
    fun testRemoteVaultState_transitions() {
        val idle: RemoteVaultState = RemoteVaultState.Idle
        assertEquals(RemoteVaultState.Idle, idle)

        val connecting = RemoteVaultState.Connecting("http://192.168.49.1:8080")
        assertEquals("http://192.168.49.1:8080", connecting.targetUrl)

        val connected = RemoteVaultState.Connected(
            hostDeviceName = "Redmi Note",
            hostBaseUrl = "http://192.168.49.1:8080",
            files = listOf(
                RemoteVaultFile(
                    id = "v_99",
                    name = "dokumen.pdf",
                    sizeBytes = 12000L,
                    mimeType = "application/pdf",
                    previewUrl = "http://192.168.49.1:8080/vault/raw/v_99",
                    rawUrl = "http://192.168.49.1:8080/vault/raw/v_99",
                    downloadUrl = "http://192.168.49.1:8080/vault/dl/v_99",
                    isImage = false,
                    isVideo = false,
                    isAudio = false,
                    isDocument = true
                )
            )
        )
        assertEquals("Redmi Note", connected.hostDeviceName)
        assertEquals(1, connected.files.size)
        assertTrue(connected.files[0].isDocument)
    }

    @Test
    fun testVaultFolderCategories_determination() {
        val catPhoto = com.example.core.vault.VaultFolderCategories.determineCategory("foto.jpg", "image/jpeg")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_PHOTOS, catPhoto)

        val catVideo = com.example.core.vault.VaultFolderCategories.determineCategory("movie.mp4", "video/mp4")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_VIDEOS, catVideo)

        val catAudio = com.example.core.vault.VaultFolderCategories.determineCategory("lagu.mp3", "audio/mpeg")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_AUDIO, catAudio)

        val catDoc = com.example.core.vault.VaultFolderCategories.determineCategory("dokumen.pdf", "application/pdf")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_DOCUMENTS, catDoc)

        val catZip = com.example.core.vault.VaultFolderCategories.determineCategory("arsip.zip", "application/zip")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_ARCHIVES, catZip)

        val catOther = com.example.core.vault.VaultFolderCategories.determineCategory("unknown.xyz", "application/octet-stream")
        assertEquals(com.example.core.vault.VaultFolderCategories.FOLDER_OTHERS, catOther)
    }

    @Test
    fun testVaultFolderCategories_computeFolderGroups() {
        val files = listOf(
            VaultFileItem("v_1", "img1.png", 1000L, "image/png", "/path/1", folderCategory = com.example.core.vault.VaultFolderCategories.FOLDER_PHOTOS),
            VaultFileItem("v_2", "img2.png", 2000L, "image/png", "/path/2", folderCategory = com.example.core.vault.VaultFolderCategories.FOLDER_PHOTOS),
            VaultFileItem("v_3", "doc.pdf", 5000L, "application/pdf", "/path/3", folderCategory = com.example.core.vault.VaultFolderCategories.FOLDER_DOCUMENTS),
            VaultFileItem("v_4", "custom.dat", 4000L, "application/octet-stream", "/path/4", folderCategory = "Proyek Kampus")
        )
        val customFolders = listOf("Proyek Kampus", "Folder Kosong")
        val groups = com.example.core.vault.VaultFolderCategories.computeFolderGroups(files, customFolders)

        val photosGroup = groups.firstOrNull { it.folderName == com.example.core.vault.VaultFolderCategories.FOLDER_PHOTOS }
        assertNotNull(photosGroup)
        assertEquals(2, photosGroup?.fileCount)
        assertEquals(3000L, photosGroup?.totalSizeBytes)

        val docGroup = groups.firstOrNull { it.folderName == com.example.core.vault.VaultFolderCategories.FOLDER_DOCUMENTS }
        assertNotNull(docGroup)
        assertEquals(1, docGroup?.fileCount)
        assertEquals(5000L, docGroup?.totalSizeBytes)

        val projectGroup = groups.firstOrNull { it.folderName == "Proyek Kampus" }
        assertNotNull(projectGroup)
        assertEquals(1, projectGroup?.fileCount)
        assertEquals(4000L, projectGroup?.totalSizeBytes)

        val emptyGroup = groups.firstOrNull { it.folderName == "Folder Kosong" }
        assertNotNull(emptyGroup)
        assertEquals(0, emptyGroup?.fileCount)
        assertEquals(0L, emptyGroup?.totalSizeBytes)
    }

    @Test
    fun testInternalAndExternalStorage_uploadAndCopyBetweenStorages() {
        kotlinx.coroutines.runBlocking {
            val context = org.robolectric.RuntimeEnvironment.getApplication()
            val manager = com.example.core.vault.SharedVaultManager(context)
            try {
                // Create temp source file to upload to Internal storage
                val srcInternal = java.io.File(context.cacheDir, "internal_note.txt").apply {
                    writeText("Data rahasia internal BOTsDrop")
                }
                val addedInternal = manager.saveUrisToVault(
                    listOf(android.net.Uri.fromFile(srcInternal)),
                    targetFolder = "Dokumen Penting"
                )
                assertEquals(1, addedInternal.size)
                assertEquals(com.example.core.vault.VaultStorageType.INTERNAL, addedInternal[0].storageType)
                assertEquals("Dokumen Penting", addedInternal[0].folderCategory)
                assertEquals(1, manager.vaultState.value.files.size)

                // Copy Internal file -> External storage
                val copiedToExternal = manager.transferFileBetweenStorages(
                    fileId = addedInternal[0].id,
                    targetStorage = com.example.core.vault.VaultStorageType.EXTERNAL
                )
                assertNotNull(copiedToExternal)
                assertEquals(com.example.core.vault.VaultStorageType.EXTERNAL, copiedToExternal?.storageType)
                assertEquals("internal_note.txt", copiedToExternal?.name)
                assertEquals(1, manager.vaultState.value.externalFiles.size)
                assertEquals(2, manager.vaultState.value.allHostFiles.size)

                // Upload directly to External storage & test external custom folder
                manager.createExternalCustomFolder("Backup SD")
                assertTrue(manager.vaultState.value.externalCustomFolders.contains("Backup SD"))

                val srcExternal = java.io.File(context.cacheDir, "sd_photo.jpg").apply {
                    writeBytes(ByteArray(1024) { 1 })
                }
                val addedExternal = manager.saveUrisToExternalStorage(
                    listOf(android.net.Uri.fromFile(srcExternal)),
                    targetFolder = "Backup SD"
                )
                assertEquals(1, addedExternal.size)
                assertEquals(com.example.core.vault.VaultStorageType.EXTERNAL, addedExternal[0].storageType)
                assertEquals(2, manager.vaultState.value.externalFiles.size)

                // Copy External file -> Internal storage
                val copiedToInternal = manager.transferFileBetweenStorages(
                    fileId = addedExternal[0].id,
                    targetStorage = com.example.core.vault.VaultStorageType.INTERNAL
                )
                assertNotNull(copiedToInternal)
                assertEquals(com.example.core.vault.VaultStorageType.INTERNAL, copiedToInternal?.storageType)
                assertEquals(2, manager.vaultState.value.files.size)
                assertEquals(4, manager.vaultState.value.allHostFiles.size)
            } finally {
                manager.clearVault()
                manager.clearExternalAppVault()
                manager.shutdown()
            }
        }
    }
}
