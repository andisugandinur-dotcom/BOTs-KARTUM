package com.example.core.vault

import android.net.Uri

object VaultFolderCategories {
    const val FOLDER_PHOTOS = "Foto & Gambar"
    const val FOLDER_VIDEOS = "Video"
    const val FOLDER_AUDIO = "Musik & Audio"
    const val FOLDER_DOCUMENTS = "Dokumen & PDF"
    const val FOLDER_ARCHIVES = "Arsip & ZIP"
    const val FOLDER_OTHERS = "Lainnya"

    val DEFAULT_CATEGORIES = listOf(
        FOLDER_PHOTOS,
        FOLDER_VIDEOS,
        FOLDER_AUDIO,
        FOLDER_DOCUMENTS,
        FOLDER_ARCHIVES,
        FOLDER_OTHERS
    )

    fun determineCategory(name: String, mimeType: String): String {
        val lower = name.lowercase()
        return when {
            mimeType.startsWith("image/") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".svg") -> FOLDER_PHOTOS
            mimeType.startsWith("video/") || lower.endsWith(".mp4") || lower.endsWith(".mkv") ||
                lower.endsWith(".webm") || lower.endsWith(".avi") || lower.endsWith(".mov") -> FOLDER_VIDEOS
            mimeType.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") ||
                lower.endsWith(".m4a") || lower.endsWith(".flac") || lower.endsWith(".aac") -> FOLDER_AUDIO
            mimeType.startsWith("text/") || mimeType.contains("pdf") || lower.endsWith(".pdf") ||
                lower.endsWith(".txt") || lower.endsWith(".doc") || lower.endsWith(".docx") ||
                lower.endsWith(".xls") || lower.endsWith(".xlsx") || lower.endsWith(".ppt") || lower.endsWith(".pptx") -> FOLDER_DOCUMENTS
            mimeType.contains("zip") || lower.endsWith(".zip") || lower.endsWith(".rar") ||
                lower.endsWith(".tar") || lower.endsWith(".gz") || lower.endsWith(".7z") -> FOLDER_ARCHIVES
            else -> FOLDER_OTHERS
        }
    }

    fun iconTypeForCategory(category: String): String {
        return when (category) {
            FOLDER_PHOTOS -> "PHOTOS"
            FOLDER_VIDEOS -> "VIDEOS"
            FOLDER_AUDIO -> "AUDIO"
            FOLDER_DOCUMENTS -> "DOCUMENTS"
            FOLDER_ARCHIVES -> "ARCHIVES"
            FOLDER_OTHERS -> "OTHERS"
            else -> "CUSTOM"
        }
    }

    fun computeFolderGroups(files: List<VaultFileItem>, customFolders: List<String>): List<VaultFolderGroup> {
        val groupsMap = mutableMapOf<String, Pair<Int, Long>>()

        // Initialize with default categories that exist in files
        files.forEach { file ->
            val cat = file.folderCategory.ifBlank { FOLDER_OTHERS }
            val current = groupsMap.getOrDefault(cat, 0 to 0L)
            groupsMap[cat] = (current.first + 1) to (current.second + file.sizeBytes.coerceAtLeast(0L))
        }

        // Add custom folders if not already present
        customFolders.forEach { custom ->
            if (!groupsMap.containsKey(custom)) {
                groupsMap[custom] = 0 to 0L
            }
        }

        return groupsMap.map { (name, stats) ->
            VaultFolderGroup(
                folderName = name,
                fileCount = stats.first,
                totalSizeBytes = stats.second,
                iconType = iconTypeForCategory(name)
            )
        }.sortedWith(
            compareByDescending<VaultFolderGroup> { it.fileCount > 0 }
                .thenBy { it.folderName }
        )
    }
}

enum class VaultStorageType(val label: String) {
    INTERNAL("Penyimpanan Internal"),
    EXTERNAL("Penyimpanan Eksternal")
}

data class VaultFolderGroup(
    val folderName: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val iconType: String = "CUSTOM"
)

data class VaultFileItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val localFilePath: String,
    val addedTimestamp: Long = System.currentTimeMillis(),
    val folderCategory: String = VaultFolderCategories.determineCategory(name, mimeType),
    val storageType: VaultStorageType = VaultStorageType.INTERNAL,
    val contentUriString: String? = null
) {
    val isSafDocument: Boolean
        get() = !contentUriString.isNullOrBlank()

    val isImage: Boolean
        get() = mimeType.startsWith("image/") || name.endsWith(".jpg", true) ||
            name.endsWith(".jpeg", true) || name.endsWith(".png", true) ||
            name.endsWith(".webp", true) || name.endsWith(".gif", true)

    val isVideo: Boolean
        get() = mimeType.startsWith("video/") || name.endsWith(".mp4", true) ||
            name.endsWith(".mkv", true) || name.endsWith(".webm", true)

    val isAudio: Boolean
        get() = mimeType.startsWith("audio/") || name.endsWith(".mp3", true) ||
            name.endsWith(".m4a", true) || name.endsWith(".wav", true) ||
            name.endsWith(".flac", true) || name.endsWith(".aac", true)

    val isDocument: Boolean
        get() = mimeType.startsWith("text/") || mimeType.contains("pdf") ||
            name.endsWith(".pdf", true) || name.endsWith(".txt", true) ||
            name.endsWith(".doc", true) || name.endsWith(".docx", true) ||
            name.endsWith(".xls", true) || name.endsWith(".xlsx", true) ||
            name.endsWith(".ppt", true) || name.endsWith(".pptx", true)

    val isZip: Boolean
        get() = mimeType.contains("zip") || name.endsWith(".zip", true)
}

data class VaultStorageInfo(
    val totalVaultBytes: Long = 0L,
    val fileCount: Int = 0,
    val freeSpaceBytes: Long = 0L,
    val totalStorageBytes: Long = 0L
)

data class ExternalStorageInfo(
    val totalVaultBytes: Long = 0L,
    val fileCount: Int = 0,
    val freeSpaceBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val hasRemovableSdCard: Boolean = false,
    val sdCardFreeBytes: Long = 0L,
    val sdCardTotalBytes: Long = 0L,
    val mountedFolderUri: String? = null,
    val mountedFolderName: String? = null
)

data class SharedVaultState(
    val files: List<VaultFileItem> = emptyList(),
    val customFolders: List<String> = emptyList(),
    val activeFolderFilter: String? = null,
    val storageInfo: VaultStorageInfo = VaultStorageInfo(),
    val externalFiles: List<VaultFileItem> = emptyList(),
    val externalCustomFolders: List<String> = emptyList(),
    val activeExternalFolderFilter: String? = null,
    val externalStorageInfo: ExternalStorageInfo = ExternalStorageInfo(),
    val isHosting: Boolean = false,
    val hostUrl: String = "",
    val hostPort: Int = 8080,
    val hostIp: String = "127.0.0.1",
    val activeClientViews: Int = 0,
    val totalDownloadsCount: Int = 0,
    val errorMessage: String? = null
) {
    val folderGroups: List<VaultFolderGroup>
        get() = VaultFolderCategories.computeFolderGroups(files, customFolders)

    val externalFolderGroups: List<VaultFolderGroup>
        get() = VaultFolderCategories.computeFolderGroups(externalFiles, externalCustomFolders)

    val allHostFiles: List<VaultFileItem>
        get() = files + externalFiles
}

data class RemoteVaultFile(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val previewUrl: String,
    val rawUrl: String,
    val downloadUrl: String,
    val isImage: Boolean,
    val isVideo: Boolean,
    val isAudio: Boolean,
    val isDocument: Boolean,
    val folderCategory: String = VaultFolderCategories.determineCategory(name, mimeType),
    val storageLabel: String = VaultStorageType.INTERNAL.label
)

sealed interface RemoteVaultState {
    data object Idle : RemoteVaultState
    data class Connecting(val targetUrl: String) : RemoteVaultState
    data class Connected(
        val hostDeviceName: String,
        val hostBaseUrl: String,
        val files: List<RemoteVaultFile>,
        val lastRefreshedMs: Long = System.currentTimeMillis()
    ) : RemoteVaultState {
        val folderGroups: List<VaultFolderGroup>
            get() {
                val groups = mutableMapOf<String, Pair<Int, Long>>()
                files.forEach { file ->
                    val cat = file.folderCategory.ifBlank { VaultFolderCategories.FOLDER_OTHERS }
                    val current = groups.getOrDefault(cat, 0 to 0L)
                    groups[cat] = (current.first + 1) to (current.second + file.sizeBytes.coerceAtLeast(0L))
                }
                return groups.map { (name, stats) ->
                    VaultFolderGroup(
                        folderName = name,
                        fileCount = stats.first,
                        totalSizeBytes = stats.second,
                        iconType = VaultFolderCategories.iconTypeForCategory(name)
                    )
                }.sortedWith(
                    compareByDescending<VaultFolderGroup> { it.fileCount > 0 }
                        .thenBy { it.folderName }
                )
            }
    }
    data class Error(val message: String, val targetUrl: String) : RemoteVaultState
}
