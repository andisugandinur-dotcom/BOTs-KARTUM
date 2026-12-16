package com.example.core.vault

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.DeviceIpResolver
import com.example.core.network.DeviceTelemetryManager
import com.example.core.network.LiveFleetSnapshot
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.OnlineTransferEngine
import com.example.core.transfer.TransferRateTracker
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.TransferHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class SharedVaultManager(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository? = null,
    private val deviceTelemetryManager: DeviceTelemetryManager? = null
) {
    companion object {
        const val DEFAULT_VAULT_PORT = 8080
        private const val CHUNK_SIZE = 64 * 1024
        private const val SOCKET_TIMEOUT_MS = 25_000
        private const val MAX_HEARTBEAT_BODY_BYTES = 64 * 1024
    }

    @Volatile
    var isTelemetryShareEnabled: Boolean = true
    @Volatile
    var isTelemetryLocationEnabled: Boolean = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val vaultDir = File(context.filesDir, "shared_vault").apply { mkdirs() }
    private val indexFile = File(vaultDir, "vault_index.json")

    private val externalVaultDir: File
        get() = (context.getExternalFilesDir("external_vault")
            ?: File(context.filesDir, "external_vault")).apply { mkdirs() }
    private val externalIndexFile: File
        get() = File(externalVaultDir, "external_vault_index.json")
    private val externalConfigFile = File(context.filesDir, "external_vault_config.json")

    private val _vaultState = MutableStateFlow(SharedVaultState())
    val vaultState: StateFlow<SharedVaultState> = _vaultState.asStateFlow()

    private val _remoteVaultState = MutableStateFlow<RemoteVaultState>(RemoteVaultState.Idle)
    val remoteVaultState: StateFlow<RemoteVaultState> = _remoteVaultState.asStateFlow()

    private var serverJob: Job? = null
    @Volatile
    private var serverSocket: ServerSocket? = null
    private val viewCounter = AtomicInteger(0)
    private val downloadCounter = AtomicInteger(0)

    init {
        loadVaultFromStorage()
    }

    fun refreshStorage() {
        loadVaultFromStorage()
    }

    private fun loadVaultFromStorage() {
        val loaded = mutableListOf<VaultFileItem>()
        val customFoldersList = mutableListOf<String>()
        if (indexFile.exists()) {
            runCatching {
                val jsonStr = indexFile.readText(Charsets.UTF_8).trim()
                val jsonArray = if (jsonStr.startsWith("{")) {
                    val root = JSONObject(jsonStr)
                    val cf = root.optJSONArray("customFolders")
                    if (cf != null) {
                        for (c in 0 until cf.length()) {
                            val fName = cf.getString(c).trim()
                            if (fName.isNotEmpty() && !customFoldersList.contains(fName)) {
                                customFoldersList.add(fName)
                            }
                        }
                    }
                    root.optJSONArray("files") ?: JSONArray()
                } else {
                    JSONArray(jsonStr)
                }
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val path = obj.optString("localFilePath")
                    val file = File(path)
                    if (file.exists() && file.isFile) {
                        val name = obj.optString("name")
                        val mime = obj.optString("mimeType", "application/octet-stream")
                        val cat = obj.optString("folderCategory").ifBlank {
                            VaultFolderCategories.determineCategory(name, mime)
                        }
                        loaded.add(
                            VaultFileItem(
                                id = obj.optString("id"),
                                name = name,
                                sizeBytes = if (obj.has("sizeBytes")) obj.optLong("sizeBytes") else file.length(),
                                mimeType = mime,
                                localFilePath = file.absolutePath,
                                addedTimestamp = obj.optLong("addedTimestamp", file.lastModified()),
                                folderCategory = cat,
                                storageType = VaultStorageType.INTERNAL
                            )
                        )
                    }
                }
            }
        }

        // Also check if any loose files in vaultDir are not in the index
        val existingPaths = loaded.map { it.localFilePath }.toSet()
        vaultDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != "vault_index.json" && !existingPaths.contains(file.absolutePath)) {
                val originalName = file.name.substringAfter('_')
                val id = file.name.substringBefore('_').ifBlank { "v_" + UUID.randomUUID().toString().take(6) }
                val mime = resolveMimeType(originalName)
                loaded.add(
                    VaultFileItem(
                        id = id,
                        name = originalName,
                        sizeBytes = file.length(),
                        mimeType = mime,
                        localFilePath = file.absolutePath,
                        addedTimestamp = file.lastModified(),
                        folderCategory = VaultFolderCategories.determineCategory(originalName, mime),
                        storageType = VaultStorageType.INTERNAL
                    )
                )
            }
        }

        saveIndex(loaded, customFoldersList)
        val storageInfo = calculateStorageInfo(loaded)
        val externalSnapshot = loadExternalStorageSnapshot()
        _vaultState.update {
            it.copy(
                files = loaded.sortedByDescending { f -> f.addedTimestamp },
                customFolders = customFoldersList,
                storageInfo = storageInfo,
                externalFiles = externalSnapshot.files,
                externalCustomFolders = externalSnapshot.customFolders,
                externalStorageInfo = externalSnapshot.storageInfo
            )
        }
    }

    private data class ExternalConfigData(
        val mountedFolderUri: String? = null,
        val mountedFolderName: String? = null,
        val customFolders: MutableList<String> = mutableListOf(),
        val safFolderOverrides: MutableMap<String, String> = mutableMapOf()
    )

    private data class ExternalSnapshot(
        val files: List<VaultFileItem>,
        val customFolders: List<String>,
        val storageInfo: ExternalStorageInfo
    )

    private fun readExternalConfig(): ExternalConfigData {
        val data = ExternalConfigData()
        if (!externalConfigFile.exists()) return data
        runCatching {
            val root = JSONObject(externalConfigFile.readText(Charsets.UTF_8))
            val uriStr = root.optString("mountedFolderUri").takeIf { it.isNotBlank() }
            val nameStr = root.optString("mountedFolderName").takeIf { it.isNotBlank() }
            val cf = root.optJSONArray("externalCustomFolders")
            if (cf != null) {
                for (i in 0 until cf.length()) {
                    val fName = cf.getString(i).trim()
                    if (fName.isNotEmpty() && !data.customFolders.contains(fName)) {
                        data.customFolders.add(fName)
                    }
                }
            }
            val overridesObj = root.optJSONObject("safFolderOverrides")
            if (overridesObj != null) {
                val keys = overridesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = overridesObj.optString(key)
                    if (value.isNotBlank()) {
                        data.safFolderOverrides[key] = value
                    }
                }
            }
            return ExternalConfigData(
                mountedFolderUri = uriStr,
                mountedFolderName = nameStr,
                customFolders = data.customFolders,
                safFolderOverrides = data.safFolderOverrides
            )
        }
        return data
    }

    private fun writeExternalConfig(config: ExternalConfigData) {
        runCatching {
            val root = JSONObject().apply {
                put("mountedFolderUri", config.mountedFolderUri ?: "")
                put("mountedFolderName", config.mountedFolderName ?: "")
                put("externalCustomFolders", JSONArray().apply {
                    config.customFolders.forEach { put(it) }
                })
                put("safFolderOverrides", JSONObject().apply {
                    config.safFolderOverrides.forEach { (k, v) -> put(k, v) }
                })
            }
            externalConfigFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    private fun loadExternalStorageSnapshot(): ExternalSnapshot {
        val config = readExternalConfig()
        val extDir = externalVaultDir
        val appExternalFiles = mutableListOf<VaultFileItem>()

        if (externalIndexFile.exists()) {
            runCatching {
                val jsonStr = externalIndexFile.readText(Charsets.UTF_8).trim()
                val jsonArray = if (jsonStr.startsWith("{")) {
                    JSONObject(jsonStr).optJSONArray("files") ?: JSONArray()
                } else {
                    JSONArray(jsonStr)
                }
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val path = obj.optString("localFilePath")
                    val file = File(path)
                    if (file.exists() && file.isFile) {
                        val name = obj.optString("name")
                        val mime = obj.optString("mimeType", "application/octet-stream")
                        val cat = obj.optString("folderCategory").ifBlank {
                            VaultFolderCategories.determineCategory(name, mime)
                        }
                        appExternalFiles.add(
                            VaultFileItem(
                                id = obj.optString("id"),
                                name = name,
                                sizeBytes = if (obj.has("sizeBytes")) obj.optLong("sizeBytes") else file.length(),
                                mimeType = mime,
                                localFilePath = file.absolutePath,
                                addedTimestamp = obj.optLong("addedTimestamp", file.lastModified()),
                                folderCategory = cat,
                                storageType = VaultStorageType.EXTERNAL
                            )
                        )
                    }
                }
            }
        }

        val existingPaths = appExternalFiles.map { it.localFilePath }.toSet()
        extDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != "external_vault_index.json" && !existingPaths.contains(file.absolutePath)) {
                val originalName = file.name.substringAfter('_', file.name)
                val id = file.name.substringBefore('_').ifBlank { "ext_" + UUID.randomUUID().toString().take(6) }
                val mime = resolveMimeType(originalName)
                appExternalFiles.add(
                    VaultFileItem(
                        id = id,
                        name = originalName,
                        sizeBytes = file.length(),
                        mimeType = mime,
                        localFilePath = file.absolutePath,
                        addedTimestamp = file.lastModified(),
                        folderCategory = VaultFolderCategories.determineCategory(originalName, mime),
                        storageType = VaultStorageType.EXTERNAL
                    )
                )
            }
        }
        saveExternalAppIndex(appExternalFiles)

        val safFiles = if (!config.mountedFolderUri.isNullOrBlank()) {
            scanSafTreeFiles(
                treeUri = Uri.parse(config.mountedFolderUri),
                folderOverrides = config.safFolderOverrides
            )
        } else {
            emptyList()
        }

        val combined = (safFiles + appExternalFiles)
            .distinctBy { it.id }
            .sortedByDescending { it.addedTimestamp }
        val info = calculateExternalStorageInfo(combined, config.mountedFolderUri, config.mountedFolderName)
        return ExternalSnapshot(
            files = combined,
            customFolders = config.customFolders,
            storageInfo = info
        )
    }

    private fun saveExternalAppIndex(appFiles: List<VaultFileItem>) {
        runCatching {
            val root = JSONObject()
            val jsonArray = JSONArray()
            appFiles.filter { !it.isSafDocument }.forEach { file ->
                val obj = JSONObject().apply {
                    put("id", file.id)
                    put("name", file.name)
                    put("sizeBytes", file.sizeBytes)
                    put("mimeType", file.mimeType)
                    put("localFilePath", file.localFilePath)
                    put("addedTimestamp", file.addedTimestamp)
                    put("folderCategory", file.folderCategory)
                }
                jsonArray.put(obj)
            }
            root.put("files", jsonArray)
            externalIndexFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    private fun scanSafTreeFiles(
        treeUri: Uri,
        folderOverrides: Map<String, String>
    ): List<VaultFileItem> {
        val results = mutableListOf<VaultFileItem>()
        runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            scanSafDirectory(
                treeUri = treeUri,
                docId = rootDocId,
                subfolderCategory = null,
                folderOverrides = folderOverrides,
                depth = 0,
                out = results
            )
        }
        return results
    }

    private fun scanSafDirectory(
        treeUri: Uri,
        docId: String,
        subfolderCategory: String?,
        folderOverrides: Map<String, String>,
        depth: Int,
        out: MutableList<VaultFileItem>
    ) {
        if (out.size >= 300) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext() && out.size < 300) {
                val childDocId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                if (childDocId.isEmpty()) continue
                val displayName = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                    ?.takeIf { it.isNotBlank() } ?: childDocId.substringAfterLast('/')
                val rawMime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""

                if (rawMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth == 0 && !displayName.startsWith(".")) {
                        scanSafDirectory(
                            treeUri = treeUri,
                            docId = childDocId,
                            subfolderCategory = displayName,
                            folderOverrides = folderOverrides,
                            depth = depth + 1,
                            out = out
                        )
                    }
                } else {
                    val mime = rawMime.ifBlank { resolveMimeType(displayName) }
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else System.currentTimeMillis()
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                    val docUriStr = docUri.toString()
                    val stableId = "saf_" + UUID.nameUUIDFromBytes(docUriStr.toByteArray(Charsets.UTF_8))
                        .toString()
                        .replace("-", "")
                        .take(12)
                    val category = folderOverrides[docUriStr]
                        ?: subfolderCategory
                        ?: VaultFolderCategories.determineCategory(displayName, mime)

                    out.add(
                        VaultFileItem(
                            id = stableId,
                            name = displayName,
                            sizeBytes = size.coerceAtLeast(0L),
                            mimeType = mime,
                            localFilePath = "",
                            addedTimestamp = modified,
                            folderCategory = category,
                            storageType = VaultStorageType.EXTERNAL,
                            contentUriString = docUriStr
                        )
                    )
                }
            }
        }
    }

    private fun saveIndex(
        files: List<VaultFileItem>,
        customFolders: List<String> = _vaultState.value.customFolders
    ) {
        runCatching {
            val root = JSONObject()
            val cfArray = JSONArray()
            customFolders.forEach { cfArray.put(it) }
            root.put("customFolders", cfArray)

            val jsonArray = JSONArray()
            files.forEach { file ->
                val obj = JSONObject().apply {
                    put("id", file.id)
                    put("name", file.name)
                    put("sizeBytes", file.sizeBytes)
                    put("mimeType", file.mimeType)
                    put("localFilePath", file.localFilePath)
                    put("addedTimestamp", file.addedTimestamp)
                    put("folderCategory", file.folderCategory)
                }
                jsonArray.put(obj)
            }
            root.put("files", jsonArray)
            indexFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    private fun calculateStorageInfo(files: List<VaultFileItem>): VaultStorageInfo {
        val totalVault = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val stat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L
        return VaultStorageInfo(
            totalVaultBytes = totalVault,
            fileCount = files.size,
            freeSpaceBytes = freeBytes,
            totalStorageBytes = totalBytes
        )
    }

    private fun calculateExternalStorageInfo(
        externalFiles: List<VaultFileItem>,
        mountedFolderUri: String?,
        mountedFolderName: String?
    ): ExternalStorageInfo {
        val totalVault = externalFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val stat = runCatching { StatFs(externalVaultDir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L

        val secondaryDir = runCatching {
            context.getExternalFilesDirs(null).drop(1).firstOrNull { it != null }
        }.getOrNull()
        val sdStat = secondaryDir?.let { runCatching { StatFs(it.absolutePath) }.getOrNull() }

        return ExternalStorageInfo(
            totalVaultBytes = totalVault,
            fileCount = externalFiles.size,
            freeSpaceBytes = freeBytes,
            totalStorageBytes = totalBytes,
            hasRemovableSdCard = secondaryDir != null,
            sdCardFreeBytes = sdStat?.availableBytes ?: 0L,
            sdCardTotalBytes = sdStat?.totalBytes ?: 0L,
            mountedFolderUri = mountedFolderUri,
            mountedFolderName = mountedFolderName
        )
    }

    suspend fun saveUrisToVault(
        uris: List<Uri>,
        targetFolder: String? = null
    ): List<VaultFileItem> = withContext(Dispatchers.IO) {
        val addedItems = mutableListOf<VaultFileItem>()
        val currentFiles = _vaultState.value.files.toMutableList()

        for (uri in uris) {
            val originalName = resolveFileName(uri)
            val mime = context.contentResolver.getType(uri) ?: resolveMimeType(originalName)
            val cleanName = originalName.replace(Regex("[\\r\\n\"<>|:*?/\\\\]"), "_")
            val id = "v_" + UUID.randomUUID().toString().take(8)
            val destFile = File(vaultDir, "${id}_$cleanName")

            var totalCopied = 0L
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { inStream ->
                    FileOutputStream(destFile).use { outStream ->
                        val buffer = ByteArray(CHUNK_SIZE)
                        while (true) {
                            val read = inStream.read(buffer)
                            if (read <= 0) break
                            outStream.write(buffer, 0, read)
                            totalCopied += read
                        }
                        outStream.flush()
                    }
                }
            }

            if (destFile.exists() && destFile.length() > 0L) {
                val category = if (!targetFolder.isNullOrBlank()) {
                    targetFolder.trim()
                } else {
                    VaultFolderCategories.determineCategory(cleanName, mime)
                }
                val item = VaultFileItem(
                    id = id,
                    name = cleanName,
                    sizeBytes = destFile.length(),
                    mimeType = mime,
                    localFilePath = destFile.absolutePath,
                    addedTimestamp = System.currentTimeMillis(),
                    folderCategory = category
                )
                addedItems.add(item)
                currentFiles.add(0, item)
            }
        }

        saveIndex(currentFiles)
        val info = calculateStorageInfo(currentFiles)
        _vaultState.update {
            it.copy(
                files = currentFiles,
                storageInfo = info
            )
        }
        addedItems
    }

    fun mountExternalFolderTree(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        val folderName = resolveTreeDisplayName(treeUri)
        val config = readExternalConfig().copy(
            mountedFolderUri = treeUri.toString(),
            mountedFolderName = folderName
        )
        writeExternalConfig(config)
        val snapshot = loadExternalStorageSnapshot()
        _vaultState.update {
            it.copy(
                externalFiles = snapshot.files,
                externalCustomFolders = snapshot.customFolders,
                externalStorageInfo = snapshot.storageInfo,
                activeExternalFolderFilter = null
            )
        }
    }

    fun unmountExternalFolderTree() {
        val config = readExternalConfig()
        val oldUri = config.mountedFolderUri
        if (!oldUri.isNullOrBlank()) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(oldUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        writeExternalConfig(
            config.copy(
                mountedFolderUri = null,
                mountedFolderName = null
            )
        )
        val snapshot = loadExternalStorageSnapshot()
        _vaultState.update {
            it.copy(
                externalFiles = snapshot.files,
                externalCustomFolders = snapshot.customFolders,
                externalStorageInfo = snapshot.storageInfo,
                activeExternalFolderFilter = null
            )
        }
    }

    private fun resolveTreeDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        if (docId.isNotEmpty()) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
            val parsed = docId.substringAfterLast(':').substringAfterLast('/')
            if (parsed.isNotBlank()) return parsed
        }
        return treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Folder Eksternal" }
            ?: "Folder Eksternal"
    }

    suspend fun saveUrisToExternalStorage(
        uris: List<Uri>,
        targetFolder: String? = null
    ): List<VaultFileItem> = withContext(Dispatchers.IO) {
        val addedItems = mutableListOf<VaultFileItem>()
        val config = readExternalConfig()
        val mountedTreeUri = config.mountedFolderUri?.let { Uri.parse(it) }

        for (uri in uris) {
            val originalName = resolveFileName(uri)
            val mime = context.contentResolver.getType(uri) ?: resolveMimeType(originalName)
            val cleanName = originalName.replace(Regex("[\\r\\n\"<>|:*?/\\\\]"), "_")
            val category = if (!targetFolder.isNullOrBlank()) {
                targetFolder.trim()
            } else {
                VaultFolderCategories.determineCategory(cleanName, mime)
            }

            var createdSafItem: VaultFileItem? = null
            if (mountedTreeUri != null) {
                runCatching {
                    val parentDocId = DocumentsContract.getTreeDocumentId(mountedTreeUri)
                    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(mountedTreeUri, parentDocId)
                    val createdUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        parentDocUri,
                        mime,
                        cleanName
                    )
                    if (createdUri != null) {
                        var copiedBytes = 0L
                        context.contentResolver.openInputStream(uri)?.use { inStream ->
                            context.contentResolver.openOutputStream(createdUri)?.use { outStream ->
                                val buffer = ByteArray(CHUNK_SIZE)
                                while (true) {
                                    val read = inStream.read(buffer)
                                    if (read <= 0) break
                                    outStream.write(buffer, 0, read)
                                    copiedBytes += read
                                }
                                outStream.flush()
                            }
                        }
                        if (copiedBytes > 0L) {
                            val createdUriStr = createdUri.toString()
                            if (!targetFolder.isNullOrBlank()) {
                                config.safFolderOverrides[createdUriStr] = category
                                writeExternalConfig(config)
                            }
                            val stableId = "saf_" + UUID.nameUUIDFromBytes(createdUriStr.toByteArray(Charsets.UTF_8))
                                .toString()
                                .replace("-", "")
                                .take(12)
                            createdSafItem = VaultFileItem(
                                id = stableId,
                                name = cleanName,
                                sizeBytes = copiedBytes,
                                mimeType = mime,
                                localFilePath = "",
                                addedTimestamp = System.currentTimeMillis(),
                                folderCategory = category,
                                storageType = VaultStorageType.EXTERNAL,
                                contentUriString = createdUriStr
                            )
                        }
                    }
                }
            }

            if (createdSafItem != null) {
                addedItems.add(createdSafItem)
            } else {
                val id = "ext_" + UUID.randomUUID().toString().take(8)
                val destFile = File(externalVaultDir, "${id}_$cleanName")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inStream ->
                        FileOutputStream(destFile).use { outStream ->
                            val buffer = ByteArray(CHUNK_SIZE)
                            while (true) {
                                val read = inStream.read(buffer)
                                if (read <= 0) break
                                outStream.write(buffer, 0, read)
                            }
                            outStream.flush()
                        }
                    }
                }
                if (destFile.exists() && destFile.length() > 0L) {
                    val item = VaultFileItem(
                        id = id,
                        name = cleanName,
                        sizeBytes = destFile.length(),
                        mimeType = mime,
                        localFilePath = destFile.absolutePath,
                        addedTimestamp = System.currentTimeMillis(),
                        folderCategory = category,
                        storageType = VaultStorageType.EXTERNAL
                    )
                    addedItems.add(item)
                    val existingApp = _vaultState.value.externalFiles.filter { !it.isSafDocument }.toMutableList()
                    existingApp.add(0, item)
                    saveExternalAppIndex(existingApp)
                }
            }
        }

        val snapshot = loadExternalStorageSnapshot()
        _vaultState.update {
            it.copy(
                externalFiles = snapshot.files,
                externalCustomFolders = snapshot.customFolders,
                externalStorageInfo = snapshot.storageInfo
            )
        }
        addedItems
    }

    suspend fun transferFileBetweenStorages(
        fileId: String,
        targetStorage: VaultStorageType
    ): VaultFileItem? = withContext(Dispatchers.IO) {
        val source = _vaultState.value.allHostFiles.firstOrNull { it.id == fileId } ?: return@withContext null
        if (source.storageType == targetStorage) return@withContext null

        val cleanName = source.name.replace(Regex("[\\r\\n\"<>|:*?/\\\\]"), "_")
        val mime = source.mimeType.ifBlank { resolveMimeType(cleanName) }

        val inputStream = if (source.isSafDocument) {
            context.contentResolver.openInputStream(Uri.parse(source.contentUriString))
        } else {
            val file = File(source.localFilePath)
            if (file.exists() && file.isFile) FileInputStream(file) else null
        } ?: return@withContext null

        var createdItem: VaultFileItem? = null
        inputStream.use { inStream ->
            if (targetStorage == VaultStorageType.EXTERNAL) {
                val id = "ext_" + UUID.randomUUID().toString().take(8)
                val destFile = File(externalVaultDir, "${id}_$cleanName")
                FileOutputStream(destFile).use { outStream ->
                    val buffer = ByteArray(CHUNK_SIZE)
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read <= 0) break
                        outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
                if (destFile.exists() && destFile.length() > 0L) {
                    val item = VaultFileItem(
                        id = id,
                        name = cleanName,
                        sizeBytes = destFile.length(),
                        mimeType = mime,
                        localFilePath = destFile.absolutePath,
                        addedTimestamp = System.currentTimeMillis(),
                        folderCategory = source.folderCategory,
                        storageType = VaultStorageType.EXTERNAL
                    )
                    val existingApp = _vaultState.value.externalFiles.filter { !it.isSafDocument }.toMutableList()
                    existingApp.add(0, item)
                    saveExternalAppIndex(existingApp)
                    val snapshot = loadExternalStorageSnapshot()
                    _vaultState.update {
                        it.copy(
                            externalFiles = snapshot.files,
                            externalCustomFolders = snapshot.customFolders,
                            externalStorageInfo = snapshot.storageInfo
                        )
                    }
                    createdItem = item
                }
            } else {
                val id = "v_" + UUID.randomUUID().toString().take(8)
                val destFile = File(vaultDir, "${id}_$cleanName")
                FileOutputStream(destFile).use { outStream ->
                    val buffer = ByteArray(CHUNK_SIZE)
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read <= 0) break
                        outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
                if (destFile.exists() && destFile.length() > 0L) {
                    val item = VaultFileItem(
                        id = id,
                        name = cleanName,
                        sizeBytes = destFile.length(),
                        mimeType = mime,
                        localFilePath = destFile.absolutePath,
                        addedTimestamp = System.currentTimeMillis(),
                        folderCategory = source.folderCategory,
                        storageType = VaultStorageType.INTERNAL
                    )
                    val currentFiles = _vaultState.value.files.toMutableList()
                    currentFiles.add(0, item)
                    saveIndex(currentFiles)
                    val info = calculateStorageInfo(currentFiles)
                    _vaultState.update {
                        it.copy(files = currentFiles, storageInfo = info)
                    }
                    createdItem = item
                }
            }
        }
        createdItem
    }

    fun moveExternalFileToFolder(fileId: String, newFolder: String) {
        val targetCategory = newFolder.trim().ifBlank { VaultFolderCategories.FOLDER_OTHERS }
        val config = readExternalConfig()
        val target = _vaultState.value.externalFiles.firstOrNull { it.id == fileId } ?: return
        if (target.isSafDocument && !target.contentUriString.isNullOrBlank()) {
            config.safFolderOverrides[target.contentUriString] = targetCategory
        }
        if (!VaultFolderCategories.DEFAULT_CATEGORIES.contains(targetCategory) &&
            !config.customFolders.contains(targetCategory)
        ) {
            config.customFolders.add(targetCategory)
        }
        writeExternalConfig(config)

        val updated = _vaultState.value.externalFiles.map { f ->
            if (f.id == fileId) f.copy(folderCategory = targetCategory) else f
        }
        saveExternalAppIndex(updated)
        _vaultState.update {
            it.copy(
                externalFiles = updated,
                externalCustomFolders = config.customFolders.toList()
            )
        }
    }

    fun createExternalCustomFolder(folderName: String) {
        val trimmed = folderName.trim()
        if (trimmed.isEmpty()) return
        val config = readExternalConfig()
        if (!config.customFolders.contains(trimmed)) {
            config.customFolders.add(trimmed)
            writeExternalConfig(config)
            _vaultState.update { it.copy(externalCustomFolders = config.customFolders.toList()) }
        }
    }

    fun deleteExternalCustomFolder(folderName: String, deleteFiles: Boolean = false) {
        val config = readExternalConfig()
        config.customFolders.remove(folderName)
        val iterator = config.safFolderOverrides.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value == folderName) {
                entry.setValue(VaultFolderCategories.FOLDER_OTHERS)
            }
        }
        writeExternalConfig(config)

        val files = _vaultState.value.externalFiles.toMutableList()
        if (deleteFiles) {
            val toRemove = files.filter { it.folderCategory == folderName && !it.isSafDocument }
            toRemove.forEach { runCatching { File(it.localFilePath).delete() } }
            files.removeAll(toRemove)
        }
        val reassigned = files.map { f ->
            if (f.folderCategory == folderName) f.copy(folderCategory = VaultFolderCategories.FOLDER_OTHERS) else f
        }
        saveExternalAppIndex(reassigned)
        val info = calculateExternalStorageInfo(
            reassigned,
            config.mountedFolderUri,
            config.mountedFolderName
        )
        _vaultState.update {
            it.copy(
                externalFiles = reassigned,
                externalCustomFolders = config.customFolders.toList(),
                externalStorageInfo = info,
                activeExternalFolderFilter = if (it.activeExternalFolderFilter == folderName) null else it.activeExternalFolderFilter
            )
        }
    }

    fun setActiveExternalFolderFilter(folderName: String?) {
        _vaultState.update { it.copy(activeExternalFolderFilter = folderName) }
    }

    fun deleteExternalFile(id: String) {
        val current = _vaultState.value.externalFiles.toMutableList()
        val target = current.firstOrNull { it.id == id } ?: return
        val deleted = if (target.isSafDocument && !target.contentUriString.isNullOrBlank()) {
            runCatching {
                DocumentsContract.deleteDocument(
                    context.contentResolver,
                    Uri.parse(target.contentUriString)
                )
            }.getOrDefault(false)
        } else {
            runCatching { File(target.localFilePath).delete() }.getOrDefault(true)
        }
        if (deleted || !target.isSafDocument) {
            current.remove(target)
            saveExternalAppIndex(current)
            val config = readExternalConfig()
            val info = calculateExternalStorageInfo(
                current,
                config.mountedFolderUri,
                config.mountedFolderName
            )
            _vaultState.update {
                it.copy(externalFiles = current, externalStorageInfo = info)
            }
        }
    }

    fun clearExternalAppVault() {
        _vaultState.value.externalFiles.filter { !it.isSafDocument }.forEach {
            runCatching { File(it.localFilePath).delete() }
        }
        runCatching { externalIndexFile.delete() }
        val snapshot = loadExternalStorageSnapshot()
        _vaultState.update {
            it.copy(
                externalFiles = snapshot.files,
                externalStorageInfo = snapshot.storageInfo
            )
        }
    }

    fun moveFileToFolder(fileId: String, newFolder: String) {
        val targetCategory = newFolder.trim().ifBlank { VaultFolderCategories.FOLDER_OTHERS }
        val updated = _vaultState.value.files.map { f ->
            if (f.id == fileId) f.copy(folderCategory = targetCategory) else f
        }
        val customFolders = _vaultState.value.customFolders.toMutableList()
        if (!VaultFolderCategories.DEFAULT_CATEGORIES.contains(targetCategory) && !customFolders.contains(targetCategory)) {
            customFolders.add(targetCategory)
        }
        saveIndex(updated, customFolders)
        _vaultState.update {
            it.copy(files = updated, customFolders = customFolders)
        }
    }

    fun createCustomFolder(folderName: String) {
        val trimmed = folderName.trim()
        if (trimmed.isEmpty()) return
        val current = _vaultState.value.customFolders.toMutableList()
        if (!current.contains(trimmed)) {
            current.add(trimmed)
            saveIndex(_vaultState.value.files, current)
            _vaultState.update { it.copy(customFolders = current) }
        }
    }

    fun deleteCustomFolder(folderName: String, deleteFiles: Boolean = false) {
        val custom = _vaultState.value.customFolders.toMutableList()
        custom.remove(folderName)
        val files = _vaultState.value.files.toMutableList()
        if (deleteFiles) {
            val toRemove = files.filter { it.folderCategory == folderName }
            toRemove.forEach { runCatching { File(it.localFilePath).delete() } }
            files.removeAll(toRemove)
        } else {
            val reassigned = files.map { f ->
                if (f.folderCategory == folderName) f.copy(folderCategory = VaultFolderCategories.FOLDER_OTHERS) else f
            }
            files.clear()
            files.addAll(reassigned)
        }
        saveIndex(files, custom)
        val info = calculateStorageInfo(files)
        _vaultState.update {
            it.copy(
                files = files,
                customFolders = custom,
                storageInfo = info,
                activeFolderFilter = if (it.activeFolderFilter == folderName) null else it.activeFolderFilter
            )
        }
    }

    fun setActiveFolderFilter(folderName: String?) {
        _vaultState.update { it.copy(activeFolderFilter = folderName) }
    }

    fun deleteFile(id: String) {
        val current = _vaultState.value.files.toMutableList()
        val target = current.firstOrNull { it.id == id } ?: return
        current.remove(target)
        runCatching { File(target.localFilePath).delete() }
        saveIndex(current)
        val info = calculateStorageInfo(current)
        _vaultState.update {
            it.copy(files = current, storageInfo = info)
        }
    }

    fun clearVault() {
        _vaultState.value.files.forEach {
            runCatching { File(it.localFilePath).delete() }
        }
        runCatching { indexFile.delete() }
        val info = calculateStorageInfo(emptyList())
        _vaultState.update {
            it.copy(files = emptyList(), storageInfo = info)
        }
    }

    fun startTelemetryMonitorServer(
        deviceAlias: String,
        preferredPort: Int = DEFAULT_VAULT_PORT
    ): SharedVaultState {
        val current = _vaultState.value
        if (current.isHosting && serverSocket?.isClosed == false) {
            return current
        }
        return startHosting(
            deviceAlias = deviceAlias,
            preferredPort = preferredPort,
            allowEmpty = true
        )
    }

    fun startHosting(
        deviceAlias: String,
        preferredPort: Int = DEFAULT_VAULT_PORT,
        allowEmpty: Boolean = false
    ): SharedVaultState {
        stopHosting()
        val files = _vaultState.value.allHostFiles
        if (!allowEmpty && files.isEmpty()) {
            val state = _vaultState.value.copy(
                errorMessage = "Pilih atau unggah file ke Penyimpanan Internal atau Eksternal terlebih dahulu sebelum mengaktifkan berbagi."
            )
            _vaultState.value = state
            return state
        }

        val socket = runCatching { ServerSocket(preferredPort) }
            .getOrElse { runCatching { ServerSocket(0) }.getOrNull() }

        if (socket == null) {
            val state = _vaultState.value.copy(
                errorMessage = "Tidak dapat memulai server berbagi penyimpanan perangkat."
            )
            _vaultState.value = state
            return state
        }

        serverSocket = socket
        viewCounter.set(0)
        downloadCounter.set(0)
        val ip = OnlineTransferEngine.resolveLocalIpv4Address()
        val port = socket.localPort
        val hostUrl = "http://$ip:$port"

        val updatedState = _vaultState.value.copy(
            isHosting = true,
            hostUrl = hostUrl,
            hostPort = port,
            hostIp = ip,
            activeClientViews = 0,
            totalDownloadsCount = 0,
            errorMessage = null
        )
        _vaultState.value = updatedState

        serverJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch {
                    handleVaultClient(client, deviceAlias)
                }
            }
        }
        return updatedState
    }

    fun stopHosting() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _vaultState.update {
            it.copy(
                isHosting = false,
                hostUrl = "",
                errorMessage = null
            )
        }
    }

    fun dismissError() {
        _vaultState.update { it.copy(errorMessage = null) }
    }

    private suspend fun handleVaultClient(socket: Socket, deviceAlias: String) {
        socket.use { client ->
            runCatching {
                client.soTimeout = SOCKET_TIMEOUT_MS
                val inStream = BufferedInputStream(client.getInputStream(), CHUNK_SIZE)
                val requestLine = readHttpLine(inStream)?.trim() ?: return@runCatching
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readHttpLine(inStream) ?: break
                    if (line.isEmpty()) break
                    val separator = line.indexOf(':')
                    if (separator > 0) {
                        headers[line.substring(0, separator).trim().lowercase(Locale.US)] =
                            line.substring(separator + 1).trim()
                    }
                }

                val parts = requestLine.split(' ')
                if (parts.size < 2) return@runCatching
                val method = parts[0].uppercase(Locale.US)
                val rawPath = parts[1].substringBefore('?')
                val out = BufferedOutputStream(client.getOutputStream(), CHUNK_SIZE)

                when {
                    method == "OPTIONS" -> {
                        val corsHeaders = (
                            "HTTP/1.1 204 No Content\r\n" +
                                "Access-Control-Allow-Origin: *\r\n" +
                                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                                "Access-Control-Allow-Headers: *\r\n" +
                                "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                        out.write(corsHeaders)
                        out.flush()
                    }

                    rawPath == "/" || rawPath == "/vault" || rawPath == "/vault/" -> {
                        viewCounter.incrementAndGet()
                        _vaultState.update { it.copy(activeClientViews = viewCounter.get()) }
                        val files = _vaultState.value.allHostFiles
                        val html = buildVaultWebPortalHtml(files, deviceAlias)
                        writeHttpTextResponse(out, 200, "OK", "text/html; charset=utf-8", html)
                    }

                    rawPath == "/api/vault/files" || rawPath == "/vault/json" -> {
                        val json = buildVaultJsonPayload(deviceAlias)
                        writeHttpTextResponse(out, 200, "OK", "application/json; charset=utf-8", json)
                    }

                    rawPath == "/api/device/telemetry" && method == "GET" -> {
                        if (!isTelemetryShareEnabled) {
                            val err = JSONObject()
                                .put("shareEnabled", false)
                                .put("error", "Berbagi telemetri perangkat dinonaktifkan oleh pengguna")
                                .toString()
                            writeHttpTextResponse(out, 403, "Forbidden", "application/json; charset=utf-8", err)
                            return@runCatching
                        }
                        val payload = buildLocalTelemetryPayload(deviceAlias)
                        writeHttpTextResponse(
                            out,
                            200,
                            "OK",
                            "application/json; charset=utf-8",
                            payload.toJsonObject().toString()
                        )
                    }

                    rawPath == "/api/devices/live" && method == "GET" -> {
                        val snapshot = buildFleetLiveSnapshot(deviceAlias)
                        writeHttpTextResponse(
                            out,
                            200,
                            "OK",
                            "application/json; charset=utf-8",
                            snapshot.toJsonObject().toString()
                        )
                    }

                    rawPath == "/api/devices/heartbeat" && method == "POST" -> {
                        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                        if (contentLen <= 0 || contentLen > MAX_HEARTBEAT_BODY_BYTES) {
                            val err = JSONObject()
                                .put("ok", false)
                                .put("error", "Content-Length tidak valid (1..$MAX_HEARTBEAT_BODY_BYTES byte)")
                                .toString()
                            writeHttpTextResponse(out, 400, "Bad Request", "application/json; charset=utf-8", err)
                            return@runCatching
                        }
                        val bodyBytes = readExactBytes(inStream, contentLen)
                        val bodyJson = JSONObject(String(bodyBytes, Charsets.UTF_8))
                        val parsedPeer = BotsDropDeviceTelemetry.fromJsonObject(bodyJson, isLocalDevice = false)
                        if (parsedPeer == null) {
                            val err = JSONObject()
                                .put("ok", false)
                                .put("error", "deviceId wajib disertakan")
                                .toString()
                            writeHttpTextResponse(out, 400, "Bad Request", "application/json; charset=utf-8", err)
                            return@runCatching
                        }
                        val updatedFleet = deviceTelemetryManager?.registerOrUpdatePeer(parsedPeer)
                            ?: buildFleetLiveSnapshot(deviceAlias)
                        val ack = JSONObject()
                            .put("ok", true)
                            .put("registeredDeviceId", parsedPeer.deviceId)
                            .put("totalDevices", updatedFleet.totalDevices)
                            .put("onlineDevices", updatedFleet.onlineDevices)
                            .put("totalUsers", updatedFleet.totalUsers)
                            .toString()
                        writeHttpTextResponse(out, 200, "OK", "application/json; charset=utf-8", ack)
                    }

                    rawPath.startsWith("/vault/raw/") -> {
                        val fileId = rawPath.removePrefix("/vault/raw/").substringBefore('/')
                        val file = _vaultState.value.allHostFiles.firstOrNull { it.id == fileId }
                        if (file == null) {
                            writeHttpTextResponse(out, 404, "Not Found", "text/plain", "File tidak ditemukan")
                            return@runCatching
                        }
                        serveFileStream(out, file, headers["range"], isAttachment = false)
                    }

                    rawPath.startsWith("/vault/dl/") -> {
                        val fileId = rawPath.removePrefix("/vault/dl/").substringBefore('/')
                        val file = _vaultState.value.allHostFiles.firstOrNull { it.id == fileId }
                        if (file == null) {
                            writeHttpTextResponse(out, 404, "Not Found", "text/plain", "File tidak ditemukan")
                            return@runCatching
                        }
                        downloadCounter.incrementAndGet()
                        _vaultState.update { it.copy(totalDownloadsCount = downloadCounter.get()) }
                        serveFileStream(out, file, headers["range"], isAttachment = true)
                    }

                    else -> {
                        writeHttpTextResponse(out, 404, "Not Found", "text/plain", "Halaman tidak ditemukan")
                    }
                }
            }
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val out = java.io.ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                out.write(b)
            }
            b = input.read()
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == length) buffer else buffer.copyOf(offset)
    }

    private fun buildLocalTelemetryPayload(deviceAlias: String): BotsDropDeviceTelemetry {
        val vState = _vaultState.value
        val existing = deviceTelemetryManager?.getLocalTelemetrySnapshot(
            shareTelemetryEnabled = isTelemetryShareEnabled,
            locationSharingEnabled = isTelemetryLocationEnabled
        )
        if (existing != null) {
            val resolvedVaultUrl = vState.hostUrl.ifBlank { existing.vaultUrl }
            return existing.copy(
                deviceAlias = deviceAlias.ifBlank { existing.deviceAlias },
                isVaultHosting = vState.isHosting,
                vaultUrl = resolvedVaultUrl,
                vaultFileCount = vState.allHostFiles.size,
                online = true,
                lastSeenMs = System.currentTimeMillis()
            )
        }
        val ipInfo = DeviceIpResolver.resolve(context = context)
        val fallbackUrl = vState.hostUrl.ifBlank {
            if (ipInfo.hasValidIp) "http://${ipInfo.primaryIpv4}:${vState.hostPort}" else ""
        }
        return BotsDropDeviceTelemetry(
            deviceId = "local_${deviceAlias.hashCode()}",
            userName = deviceAlias,
            deviceAlias = deviceAlias,
            deviceModel = Build.MODEL ?: "Android",
            androidVersion = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}",
            appVersion = "1.0",
            localIpv4 = ipInfo.primaryIpv4,
            wifiDirectIp = ipInfo.wifiDirectGroupIp.orEmpty(),
            ipv6Address = ipInfo.ipv6Address.orEmpty(),
            networkType = ipInfo.networkTypeLabel,
            interfaces = ipInfo.interfaces,
            locationSource = if (isTelemetryLocationEnabled) "Menunggu pembaruan GPS" else "Privasi lokasi nonaktif",
            vaultUrl = fallbackUrl,
            isVaultHosting = vState.isHosting,
            vaultFileCount = vState.allHostFiles.size,
            online = true,
            lastSeenMs = System.currentTimeMillis(),
            isLocalDevice = true
        )
    }

    private fun buildFleetLiveSnapshot(deviceAlias: String): LiveFleetSnapshot {
        val local = if (isTelemetryShareEnabled) buildLocalTelemetryPayload(deviceAlias) else null
        val peers = deviceTelemetryManager?.fleetSnapshot?.value?.devices
            ?.filter { !it.isLocalDevice && it.deviceId != local?.deviceId }
            .orEmpty()
        val combined = buildList {
            if (local != null) add(local)
            addAll(peers)
        }
        return LiveFleetSnapshot.fromDevices(
            serverDeviceId = local?.deviceId.orEmpty(),
            hostDeviceName = deviceAlias,
            rawDevices = combined
        )
    }

    private fun serveFileStream(
        out: OutputStream,
        vaultFile: VaultFileItem,
        rangeHeader: String?,
        isAttachment: Boolean
    ) {
        val mime = vaultFile.mimeType.ifBlank { "application/octet-stream" }
        val disposition = if (isAttachment) {
            "attachment; filename=\"${vaultFile.name}\""
        } else {
            "inline; filename=\"${vaultFile.name}\""
        }

        if (vaultFile.isSafDocument && !vaultFile.contentUriString.isNullOrBlank()) {
            val uri = Uri.parse(vaultFile.contentUriString)
            val afd = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
            val totalLength = when {
                afd != null && afd.length >= 0L -> afd.length
                vaultFile.sizeBytes > 0L -> vaultFile.sizeBytes
                else -> 0L
            }
            val inStream = afd?.createInputStream() ?: context.contentResolver.openInputStream(uri)
            if (inStream == null) {
                runCatching { afd?.close() }
                writeHttpTextResponse(out, 404, "Not Found", "text/plain", "File eksternal tidak dapat diakses")
                return
            }

            inStream.use { stream ->
                if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLength > 0L) {
                    val range = rangeHeader.removePrefix("bytes=").trim()
                    val dashIndex = range.indexOf('-')
                    var start = 0L
                    var end = totalLength - 1
                    if (dashIndex != -1) {
                        val startStr = range.substring(0, dashIndex).trim()
                        val endStr = range.substring(dashIndex + 1).trim()
                        if (startStr.isNotEmpty()) start = startStr.toLongOrNull() ?: 0L
                        if (endStr.isNotEmpty()) end = endStr.toLongOrNull() ?: (totalLength - 1)
                    }
                    if (start > end || start >= totalLength) {
                        val head = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$totalLength\r\n\r\n"
                        out.write(head.toByteArray(Charsets.UTF_8))
                        out.flush()
                        return
                    }
                    end = end.coerceAtMost(totalLength - 1)
                    val contentLength = end - start + 1

                    val headers = buildString {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Type: ").append(mime).append("\r\n")
                        append("Content-Length: ").append(contentLength).append("\r\n")
                        append("Content-Range: bytes ").append(start).append("-").append(end).append("/").append(totalLength).append("\r\n")
                        append("Content-Disposition: ").append(disposition).append("\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("Access-Control-Allow-Methods: GET, OPTIONS\r\n")
                        append("Access-Control-Expose-Headers: Content-Disposition, Content-Length, Content-Range\r\n")
                        append("Connection: keep-alive\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.UTF_8))

                    var toSkip = start
                    val skipBuf = ByteArray(CHUNK_SIZE)
                    while (toSkip > 0L) {
                        val skipped = stream.skip(toSkip)
                        if (skipped > 0L) {
                            toSkip -= skipped
                        } else {
                            val r = stream.read(skipBuf, 0, minOf(skipBuf.size.toLong(), toSkip).toInt())
                            if (r <= 0) break
                            toSkip -= r
                        }
                    }

                    val buffer = ByteArray(CHUNK_SIZE)
                    var bytesRemaining = contentLength
                    while (bytesRemaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), bytesRemaining).toInt()
                        val read = stream.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        bytesRemaining -= read
                    }
                    out.flush()
                } else {
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: ").append(mime).append("\r\n")
                        if (totalLength > 0L) {
                            append("Content-Length: ").append(totalLength).append("\r\n")
                        }
                        append("Content-Disposition: ").append(disposition).append("\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("Access-Control-Allow-Methods: GET, OPTIONS\r\n")
                        append("Access-Control-Expose-Headers: Content-Disposition, Content-Length\r\n")
                        append("Connection: keep-alive\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.UTF_8))

                    val buffer = ByteArray(CHUNK_SIZE)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
            return
        }

        val file = File(vaultFile.localFilePath)
        if (!file.exists() || !file.isFile) {
            writeHttpTextResponse(out, 404, "Not Found", "text/plain", "File fisik tidak ada")
            return
        }

        val totalLength = file.length()
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val range = rangeHeader.removePrefix("bytes=").trim()
            val dashIndex = range.indexOf('-')
            var start = 0L
            var end = totalLength - 1
            if (dashIndex != -1) {
                val startStr = range.substring(0, dashIndex).trim()
                val endStr = range.substring(dashIndex + 1).trim()
                if (startStr.isNotEmpty()) start = startStr.toLongOrNull() ?: 0L
                if (endStr.isNotEmpty()) end = endStr.toLongOrNull() ?: (totalLength - 1)
            }
            if (start > end || start >= totalLength) {
                val head = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$totalLength\r\n\r\n"
                out.write(head.toByteArray(Charsets.UTF_8))
                out.flush()
                return
            }
            end = end.coerceAtMost(totalLength - 1)
            val contentLength = end - start + 1

            val headers = buildString {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Type: ").append(mime).append("\r\n")
                append("Content-Length: ").append(contentLength).append("\r\n")
                append("Content-Range: bytes ").append(start).append("-").append(end).append("/").append(totalLength).append("\r\n")
                append("Content-Disposition: ").append(disposition).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, OPTIONS\r\n")
                append("Access-Control-Expose-Headers: Content-Disposition, Content-Length, Content-Range\r\n")
                append("Connection: keep-alive\r\n\r\n")
            }
            out.write(headers.toByteArray(Charsets.UTF_8))

            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(CHUNK_SIZE)
                var bytesRemaining = contentLength
                while (bytesRemaining > 0) {
                    val toRead = minOf(buffer.size.toLong(), bytesRemaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    bytesRemaining -= read
                }
            }
            out.flush()
        } else {
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ").append(mime).append("\r\n")
                append("Content-Length: ").append(totalLength).append("\r\n")
                append("Content-Disposition: ").append(disposition).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, OPTIONS\r\n")
                append("Access-Control-Expose-Headers: Content-Disposition, Content-Length\r\n")
                append("Connection: keep-alive\r\n\r\n")
            }
            out.write(headers.toByteArray(Charsets.UTF_8))

            FileInputStream(file).use { input ->
                val buffer = ByteArray(CHUNK_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
            out.flush()
        }
    }

    private fun writeHttpTextResponse(
        out: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: String
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val headers = (
            "HTTP/1.1 $statusCode $statusText\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: *\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        out.write(headers)
        out.write(bodyBytes)
        out.flush()
    }

    private fun buildVaultJsonPayload(deviceAlias: String): String {
        val hostFiles = _vaultState.value.allHostFiles
        val root = JSONObject()
        root.put("hostDeviceName", deviceAlias)
        root.put("fileCount", hostFiles.size)
        root.put("totalBytes", hostFiles.sumOf { it.sizeBytes })
        val array = JSONArray()
        hostFiles.forEach { f ->
            val obj = JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("sizeBytes", f.sizeBytes)
                put("mimeType", f.mimeType)
                put("folderCategory", f.folderCategory)
                put("storageLabel", f.storageType.label)
                put("previewUrl", "/vault/raw/${f.id}")
                put("rawUrl", "/vault/raw/${f.id}")
                put("downloadUrl", "/vault/dl/${f.id}")
                put("isImage", f.isImage)
                put("isVideo", f.isVideo)
                put("isAudio", f.isAudio)
                put("isDocument", f.isDocument)
            }
            array.put(obj)
        }
        root.put("files", array)
        return root.toString()
    }

    private fun buildVaultWebPortalHtml(files: List<VaultFileItem>, deviceAlias: String): String {
        val distinctFolders = files.map { it.folderCategory }.distinct().sorted()
        val folderTabsHtml = buildString {
            append("""<button class="folder-tab active" onclick="filterFolder(this, 'ALL')">Semua (${files.size})</button>""")
            distinctFolders.forEach { folder ->
                val count = files.count { it.folderCategory == folder }
                val escapedFolder = folder.replace("'", "\\'")
                append("""<button class="folder-tab" onclick="filterFolder(this, '$escapedFolder')">📁 $folder ($count)</button>""")
            }
        }

        val itemsHtml = files.mapIndexed { idx, file ->
            val escapedName = file.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val escapedCategory = file.folderCategory.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val sizeStr = FormatUtils.formatBytes(file.sizeBytes)

            val previewTag = when {
                file.isImage -> """
                    <div style="margin-top:10px;text-align:center;">
                        <img src="/vault/raw/${file.id}" alt="$escapedName" style="max-height:220px;max-width:100%;border-radius:8px;object-fit:cover;cursor:pointer;" onclick="openImageModal('/vault/raw/${file.id}', '$escapedName')" loading="lazy"/>
                    </div>
                """.trimIndent()
                file.isVideo -> """
                    <div style="margin-top:10px;">
                        <video controls preload="metadata" style="width:100%;max-height:240px;border-radius:8px;background:#000;">
                            <source src="/vault/raw/${file.id}" type="${file.mimeType}">
                            Browser tidak mendukung pemutar video.
                        </video>
                    </div>
                """.trimIndent()
                file.isAudio -> """
                    <div style="margin-top:10px;">
                        <audio controls preload="none" style="width:100%;">
                            <source src="/vault/raw/${file.id}" type="${file.mimeType}">
                            Browser tidak mendukung audio.
                        </audio>
                    </div>
                """.trimIndent()
                else -> ""
            }

            val storageTag = if (file.storageType == VaultStorageType.EXTERNAL) "Eksternal" else "Internal"
            val storageBg = if (file.storageType == VaultStorageType.EXTERNAL) "rgba(37,99,235,0.2)" else "rgba(56,189,248,0.15)"
            val storageColor = if (file.storageType == VaultStorageType.EXTERNAL) "#60a5fa" else "#38bdf8"
            val mediaType = when {
                file.isImage -> "image"
                file.isVideo -> "video"
                file.isAudio -> "audio"
                else -> "doc"
            }

            """
            <div class="file-card" data-folder="${file.folderCategory}" data-name="$escapedName" data-type="$mediaType" data-dl="/vault/dl/${file.id}">
                <div class="file-card-inner">
                    <div style="flex:1;overflow:hidden;">
                        <div style="display:flex;flex-wrap:wrap;gap:6px;margin-bottom:6px;">
                            <div style="display:inline-flex;align-items:center;gap:4px;background:rgba(56,189,248,0.15);color:#38bdf8;font-size:11px;font-weight:700;padding:2px 8px;border-radius:6px;">
                                <span>📁</span><span>$escapedCategory</span>
                            </div>
                            <div style="display:inline-flex;align-items:center;gap:4px;background:$storageBg;color:$storageColor;font-size:11px;font-weight:700;padding:2px 8px;border-radius:6px;">
                                <span>💾</span><span>$storageTag</span>
                            </div>
                        </div>
                        <div style="font-weight:600;font-size:15px;color:#f8fafc;word-break:break-all;">$escapedName</div>
                        <div style="font-size:12px;color:#94a3b8;margin-top:4px;">Ukuran: $sizeStr</div>
                    </div>
                    <div style="display:flex;gap:6px;align-items:flex-start;">
                        <a href="/vault/raw/${file.id}" target="_blank" style="background:#1e293b;border:1px solid rgba(255,255,255,0.15);color:#f8fafc;text-decoration:none;font-size:13px;font-weight:600;padding:8px 12px;border-radius:8px;">Lihat</a>
                        <a href="/vault/dl/${file.id}" style="background:#2563eb;color:#ffffff;text-decoration:none;font-size:13px;font-weight:700;padding:8px 14px;border-radius:8px;">Unduh</a>
                    </div>
                </div>
                $previewTag
            </div>
            """.trimIndent()
        }.joinToString("\n")

        val totalBytesStr = FormatUtils.formatBytes(files.sumOf { it.sizeBytes })

        return """
        <!doctype html>
        <html lang="id">
        <head>
          <meta charset="utf-8"/>
          <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"/>
          <title>BOTsDrop • Penyimpanan $deviceAlias</title>
          <style>
            :root {
              --bg-color: #040814;
              --surface-color: #0b1222;
              --surface-high: #172340;
              --primary: #2563eb;
              --cyan: #38bdf8;
              --border: rgba(255, 255, 255, 0.12);
            }
            * { box-sizing: border-box; }
            body {
              margin: 0;
              padding: 16px;
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
              background: var(--bg-color);
              color: #e2e8f0;
              min-height: 100vh;
            }
            .container { max-width: 820px; margin: 0 auto; }
            .header-card {
              background: linear-gradient(135deg, #1e3a8a 0%, #040814 100%);
              border: 1px solid var(--border);
              border-radius: 18px;
              padding: 22px;
              color: white;
              margin-bottom: 16px;
              box-shadow: 0 10px 25px -5px rgba(0,0,0,0.5);
            }
            .view-toolbar {
              display: flex;
              flex-wrap: wrap;
              gap: 10px;
              justify-content: space-between;
              align-items: center;
              margin-bottom: 14px;
            }
            .search-box {
              flex: 1;
              min-width: 220px;
              background: #090f1e;
              border: 1px solid var(--border);
              border-radius: 10px;
              padding: 10px 14px;
              color: white;
              font-size: 14px;
              outline: none;
            }
            .search-box:focus { border-color: var(--cyan); }
            .btn-action {
              background: var(--primary);
              color: white;
              border: none;
              border-radius: 10px;
              padding: 10px 16px;
              font-weight: 700;
              font-size: 13px;
              cursor: pointer;
              display: inline-flex;
              align-items: center;
              gap: 6px;
              text-decoration: none;
            }
            .btn-action:hover { background: #1d4ed8; }
            .folder-nav {
              display: flex;
              gap: 8px;
              overflow-x: auto;
              padding-bottom: 10px;
              margin-bottom: 14px;
              scrollbar-width: thin;
            }
            .folder-tab {
              background: var(--surface-color);
              color: #94a3b8;
              border: 1px solid var(--border);
              padding: 8px 14px;
              border-radius: 20px;
              font-size: 13px;
              font-weight: 600;
              cursor: pointer;
              white-space: nowrap;
              transition: all 0.2s;
            }
            .folder-tab.active {
              background: var(--primary);
              color: #ffffff;
              border-color: var(--cyan);
            }
            .mode-switch {
              display: flex;
              background: var(--surface-color);
              border: 1px solid var(--border);
              border-radius: 10px;
              padding: 3px;
              gap: 3px;
            }
            .mode-btn {
              background: transparent;
              border: none;
              color: #94a3b8;
              padding: 6px 12px;
              font-size: 12px;
              font-weight: 700;
              border-radius: 7px;
              cursor: pointer;
            }
            .mode-btn.active {
              background: var(--primary);
              color: white;
            }
            .file-card {
              background: var(--surface-color);
              border: 1px solid var(--border);
              border-radius: 14px;
              padding: 16px;
              margin-bottom: 12px;
              box-shadow: 0 4px 6px -1px rgba(0,0,0,0.3);
            }
            .file-card-inner {
              display: flex;
              justify-content: space-between;
              align-items: flex-start;
              gap: 12px;
            }
            /* Grid View Mode */
            .files-grid {
              display: grid;
              grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
              gap: 14px;
            }
            .files-grid .file-card {
              margin-bottom: 0;
              display: flex;
              flex-direction: column;
              justify-content: space-between;
            }
            .files-grid .file-card-inner {
              flex-direction: column;
              align-items: stretch;
            }
            .modal {
              display: none;
              position: fixed;
              z-index: 999;
              left: 0; top: 0;
              width: 100%; height: 100%;
              background: rgba(0,0,0,0.92);
              justify-content: center;
              align-items: center;
              padding: 20px;
            }
            .modal img { max-width: 95%; max-height: 85vh; border-radius: 10px; }
            .telemetry-panel {
              background: var(--surface-color);
              border: 1px solid rgba(56, 189, 248, 0.35);
              border-radius: 16px;
              padding: 16px;
              margin-bottom: 16px;
            }
            .telemetry-kpis {
              display: grid;
              grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
              gap: 10px;
              margin-bottom: 12px;
            }
            .telemetry-kpi {
              background: #090f1e;
              border: 1px solid var(--border);
              border-radius: 12px;
              padding: 10px 12px;
            }
            .telemetry-kpi-label { font-size: 11px; color: #94a3b8; font-weight: 700; text-transform: uppercase; }
            .telemetry-kpi-val { font-size: 18px; color: #38bdf8; font-weight: 800; margin-top: 2px; }
            .telemetry-fleet-grid {
              display: grid;
              grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
              gap: 10px;
            }
            .telemetry-dev-card {
              background: #090f1e;
              border: 1px solid var(--border);
              border-radius: 12px;
              padding: 10px 12px;
              font-size: 12px;
            }
            .telemetry-ip-mono {
              font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
              color: #38bdf8;
              font-weight: 700;
            }
          </style>
        </head>
        <body>
          <div class="container">
            <div class="header-card">
              <div style="display:flex;justify-content:space-between;align-items:flex-start;flex-wrap:wrap;gap:12px;">
                <div>
                  <h1 style="margin:0 0 4px 0;font-size:22px;">BOTsDrop • Galeri &amp; Penyimpanan</h1>
                  <p style="margin:0;opacity:0.9;font-size:14px;">Ponsel: <b>$deviceAlias</b> • Jaringan Berkas Langsung</p>
                </div>
                <button class="btn-action" onclick="downloadAllFiles()">⬇️ Unduh Semua Berkas (${files.size})</button>
              </div>
              <div style="margin-top:14px;display:flex;flex-wrap:wrap;gap:8px;font-size:13px;font-weight:600;">
                <span style="background:rgba(37,99,235,0.25);border:1px solid rgba(56,189,248,0.3);color:#38bdf8;padding:4px 12px;border-radius:20px;">${files.size} File Tersedia</span>
                <span style="background:rgba(37,99,235,0.25);border:1px solid rgba(56,189,248,0.3);color:#60a5fa;padding:4px 12px;border-radius:20px;">Total: $totalBytesStr</span>
              </div>
            </div>

            <div class="telemetry-panel" id="liveTelemetryPanel">
              <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;margin-bottom:10px;">
                <div style="font-size:14px;font-weight:800;color:#38bdf8;">📡 Monitor IP HP, Pengguna &amp; Lokasi Live (Tanpa Izin)</div>
                <span id="livePollStamp" style="font-size:11px;color:#94a3b8;">Memuat data live...</span>
              </div>
              <div class="telemetry-kpis">
                <div class="telemetry-kpi">
                  <div class="telemetry-kpi-label">Total Pengguna</div>
                  <div class="telemetry-kpi-val" id="liveTotalUsers">0</div>
                </div>
                <div class="telemetry-kpi">
                  <div class="telemetry-kpi-label">Perangkat Online</div>
                  <div class="telemetry-kpi-val" id="liveOnlineDevices">0 / 0</div>
                </div>
                <div class="telemetry-kpi">
                  <div class="telemetry-kpi-label">Sebaran Wilayah</div>
                  <div class="telemetry-kpi-val" id="liveLocationsCount">0</div>
                </div>
              </div>
              <div id="liveFleetCards" class="telemetry-fleet-grid"></div>
            </div>

            <div class="view-toolbar">
              <input type="text" id="searchInput" class="search-box" placeholder="Cari nama berkas atau kategori..." oninput="applyFilters()"/>
              <div class="mode-switch">
                <button id="btnListMode" class="mode-btn active" onclick="setViewMode('list')">📋 Daftar</button>
                <button id="btnGridMode" class="mode-btn" onclick="setViewMode('grid')">🖼️ Galeri Visual</button>
              </div>
            </div>

            <div style="margin-bottom:8px;color:#94a3b8;font-size:13px;font-weight:700;">
              KATEGORI FOLDER:
            </div>
            <div class="folder-nav">
              $folderTabsHtml
            </div>

            <div id="fileContainer" class="files-list">
              $itemsHtml
            </div>
          </div>

          <div id="imgModal" class="modal" onclick="closeImageModal()">
            <img id="modalImg" src="" alt="Pratinjau Galeri"/>
          </div>

          <script>
            var currentFolder = 'ALL';
            function filterFolder(btn, folder) {
              var tabs = document.querySelectorAll('.folder-tab');
              tabs.forEach(function(t) { t.classList.remove('active'); });
              btn.classList.add('active');
              currentFolder = folder;
              applyFilters();
            }

            function applyFilters() {
              var query = (document.getElementById('searchInput').value || '').toLowerCase();
              var cards = document.querySelectorAll('.file-card');
              cards.forEach(function(c) {
                var folder = c.getAttribute('data-folder');
                var name = (c.getAttribute('data-name') || '').toLowerCase();
                var matchFolder = (currentFolder === 'ALL' || folder === currentFolder);
                var matchQuery = (!query || name.indexOf(query) !== -1 || (folder && folder.toLowerCase().indexOf(query) !== -1));
                if (matchFolder && matchQuery) {
                  c.style.display = '';
                } else {
                  c.style.display = 'none';
                }
              });
            }

            function setViewMode(mode) {
              var container = document.getElementById('fileContainer');
              var btnList = document.getElementById('btnListMode');
              var btnGrid = document.getElementById('btnGridMode');
              if (mode === 'grid') {
                container.className = 'files-grid';
                btnGrid.classList.add('active');
                btnList.classList.remove('active');
              } else {
                container.className = 'files-list';
                btnList.classList.add('active');
                btnGrid.classList.remove('active');
              }
            }

            function openImageModal(src, name) {
              var modal = document.getElementById('imgModal');
              var img = document.getElementById('modalImg');
              img.src = src;
              modal.style.display = 'flex';
            }

            function closeImageModal() {
              document.getElementById('imgModal').style.display = 'none';
            }

            function downloadAllFiles() {
              var cards = document.querySelectorAll('.file-card');
              var dlList = [];
              cards.forEach(function(c) {
                if (c.style.display !== 'none') {
                  var dl = c.getAttribute('data-dl');
                  if (dl) dlList.push(dl);
                }
              });
              if (dlList.length === 0) {
                alert('Tidak ada berkas yang dipilih untuk diunduh.');
                return;
              }
              alert('Memulai pengunduhan ' + dlList.length + ' berkas perangkat secara bergantian...');
              dlList.forEach(function(url, idx) {
                setTimeout(function() {
                  var a = document.createElement('a');
                  a.href = url;
                  a.setAttribute('download', '');
                  document.body.appendChild(a);
                  a.click();
                  document.body.removeChild(a);
                }, idx * 400);
              });
            }

            function refreshLiveTelemetryBanner() {
              fetch('/api/devices/live', { cache: 'no-store' })
                .then(function(res) { return res.ok ? res.json() : null; })
                .then(function(data) {
                  if (!data) return;
                  document.getElementById('liveTotalUsers').innerText = String(data.totalUsers || 0);
                  document.getElementById('liveOnlineDevices').innerText = (data.onlineDevices || 0) + ' / ' + (data.totalDevices || 0);
                  document.getElementById('liveLocationsCount').innerText = (data.locationsCount || 0) + ' Wilayah';
                  document.getElementById('livePollStamp').innerText = 'Live • ' + new Date().toLocaleTimeString();
                  var list = Array.isArray(data.devices) ? data.devices : [];
                  var cardsEl = document.getElementById('liveFleetCards');
                  if (list.length === 0) {
                    cardsEl.innerHTML = '<div style="color:#94a3b8;font-size:12px;">Menunggu perangkat terdeteksi...</div>';
                    return;
                  }
                  cardsEl.innerHTML = list.map(function(d) {
                    var loc = [d.city, d.country].filter(Boolean).join(', ') || 'Lokasi jaringan';
                    var userLbl = d.userName || d.deviceAlias || 'Pengguna BOTsDrop';
                    return '<div class="telemetry-dev-card">' +
                      '<div style="font-weight:700;color:#fff;margin-bottom:3px;">📱 ' + (d.deviceAlias || d.deviceId) + (d.online ? ' <span style="color:#38bdf8;font-size:11px;">● Online</span>' : '') + '</div>' +
                      '<div style="color:#94a3b8;margin-bottom:4px;">👤 ' + userLbl + ' • 📍 ' + loc + '</div>' +
                      '<div class="telemetry-ip-mono">IP Lokal: ' + (d.localIpv4 || '-') + '</div>' +
                      (d.publicIp ? '<div style="font-family:monospace;color:#60a5fa;">IP Publik: ' + d.publicIp + '</div>' : '') +
                      (d.wifiDirectIp ? '<div style="font-family:monospace;color:#93c5fd;">IP P2P: ' + d.wifiDirectIp + '</div>' : '') +
                    '</div>';
                  }).join('');
                })
                .catch(function() {});
            }
            refreshLiveTelemetryBanner();
            setInterval(refreshLiveTelemetryBanner, 5000);
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    // Remote Peer Client (browsing files stored on other users' phone memory)
    suspend fun connectToRemoteVault(rawTargetUrl: String): RemoteVaultState = withContext(Dispatchers.IO) {
        val target = formatBaseUrl(rawTargetUrl)
        _remoteVaultState.value = RemoteVaultState.Connecting(target)
        try {
            val url = URL("$target/api/vault/files")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }

            val code = conn.responseCode
            if (code != 200) {
                val state = RemoteVaultState.Error("Server merespons kode: $code", target)
                _remoteVaultState.value = state
                return@withContext state
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val hostName = json.optString("hostDeviceName", "Ponsel Pengguna")
            val jsonArray = json.optJSONArray("files") ?: JSONArray()
            val remoteFiles = mutableListOf<RemoteVaultFile>()

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.optString("id")
                val name = obj.optString("name")
                val size = obj.optLong("sizeBytes")
                val mime = obj.optString("mimeType", "application/octet-stream")
                val folderCat = obj.optString("folderCategory").ifBlank {
                    VaultFolderCategories.determineCategory(name, mime)
                }
                val storageLabel = obj.optString("storageLabel").ifBlank {
                    VaultStorageType.INTERNAL.label
                }
                val isImg = obj.optBoolean("isImage")
                val isVid = obj.optBoolean("isVideo")
                val isAud = obj.optBoolean("isAudio")
                val isDoc = obj.optBoolean("isDocument")

                val preview = "$target/vault/raw/$id"
                val raw = "$target/vault/raw/$id"
                val dl = "$target/vault/dl/$id"

                remoteFiles.add(
                    RemoteVaultFile(
                        id = id,
                        name = name,
                        sizeBytes = size,
                        mimeType = mime,
                        previewUrl = preview,
                        rawUrl = raw,
                        downloadUrl = dl,
                        isImage = isImg,
                        isVideo = isVid,
                        isAudio = isAud,
                        isDocument = isDoc,
                        folderCategory = folderCat,
                        storageLabel = storageLabel
                    )
                )
            }

            val state = RemoteVaultState.Connected(
                hostDeviceName = hostName,
                hostBaseUrl = target,
                files = remoteFiles
            )
            _remoteVaultState.value = state
            // Best-effort live telemetry discovery from connected peer
            runCatching {
                deviceTelemetryManager?.fetchTelemetryFromPeer(target)
                val local = deviceTelemetryManager?.getLocalTelemetrySnapshot(
                    shareTelemetryEnabled = isTelemetryShareEnabled,
                    locationSharingEnabled = isTelemetryLocationEnabled
                )
                if (local != null) {
                    deviceTelemetryManager.pushHeartbeatToServer(target, local)
                }
            }
            state
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Tidak dapat terhubung ke perangkat lain."
            val state = RemoteVaultState.Error(msg, target)
            _remoteVaultState.value = state
            state
        }
    }

    fun disconnectRemoteVault() {
        _remoteVaultState.value = RemoteVaultState.Idle
    }

    suspend fun downloadRemoteVaultFile(
        file: RemoteVaultFile,
        saveToDownloads: Boolean = true,
        onProgress: ((progressPercent: Int, speedBps: Long) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL(file.downloadUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 30000
                requestMethod = "GET"
            }

            val code = conn.responseCode
            if (code != 200) {
                conn.disconnect()
                return@withContext false
            }

            val contentLength = conn.contentLengthLong.let { if (it > 0) it else file.sizeBytes }
            val rateTracker = TransferRateTracker()

            var outStream: OutputStream? = null
            var savedUri: Uri? = null

            if (saveToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, file.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BOTsDrop")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    savedUri = uri
                    outStream = context.contentResolver.openOutputStream(uri)
                }
            }

            if (outStream == null) {
                val targetDir = File(context.filesDir, "BOTsDrop").apply { mkdirs() }
                val targetFile = File(targetDir, file.name)
                savedUri = Uri.fromFile(targetFile)
                outStream = FileOutputStream(targetFile)
            }

            var downloadedBytes = 0L
            val buffer = ByteArray(CHUNK_SIZE)
            val startTime = System.currentTimeMillis()

            outStream.use { out ->
                conn.inputStream.use { inStream ->
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        downloadedBytes += read
                        val speed = rateTracker.recordBytes(read.toLong())
                        if (contentLength > 0) {
                            val pct = ((downloadedBytes * 100L) / contentLength).toInt().coerceIn(0, 100)
                            onProgress?.invoke(pct, speed)
                        }
                    }
                    out.flush()
                }
            }
            conn.disconnect()

            val elapsedMs = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
            val avgSpeed = (downloadedBytes * 1000L) / elapsedMs

            historyRepository?.insert(
                TransferRecordEntity(
                    fileName = file.name,
                    fileSizeBytes = downloadedBytes,
                    mimeType = file.mimeType,
                    direction = "RECEIVED",
                    peerDeviceName = (_remoteVaultState.value as? RemoteVaultState.Connected)?.hostDeviceName ?: "Ponsel Pengguna",
                    status = TransferStatus.COMPLETED.name,
                    encryptionCipher = "HTTP Vault Direct",
                    averageSpeedBytesPerSec = avgSpeed,
                    localUri = savedUri?.toString()
                )
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun formatBaseUrl(raw: String): String {
        var trimmed = raw.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://$trimmed"
        }
        return trimmed.removeSuffix("/")
    }

    private fun resolveFileName(uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }
                    }
                }
            }
        }
        if (name.isNullOrBlank() && uri.scheme == "file") {
            name = uri.lastPathSegment?.takeIf { it.isNotBlank() }
        }
        return name ?: "file_${System.currentTimeMillis()}"
    }

    private fun resolveMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    fun shutdown() {
        stopHosting()
        scope.cancel()
    }
}
