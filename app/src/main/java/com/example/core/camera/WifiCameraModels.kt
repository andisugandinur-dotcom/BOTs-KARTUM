package com.example.core.camera

import android.net.Uri
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class CameraProtocolPreset(
    val label: String,
    val defaultPort: Int,
    val sampleHost: String,
    val defaultPath: String,
    val description: String
) {
    AUTO(
        label = "Deteksi Cerdas",
        defaultPort = 80,
        sampleHost = "",
        defaultPath = "/",
        description = "Otomatis mendeteksi GoPro, Canon CCAPI, Sony, Dashcam, atau folder HTTP kamera"
    ),
    GOPRO(
        label = "GoPro Wi-Fi",
        defaultPort = 8080,
        sampleHost = "10.5.5.9",
        defaultPath = "/gopro/media/list",
        description = "GoPro Hero (Wi-Fi AP 10.5.5.9:8080 / OpenGoPro Media API)"
    ),
    CANON_CCAPI(
        label = "Canon CCAPI",
        defaultPort = 8080,
        sampleHost = "192.168.1.2",
        defaultPath = "/ccapi/ver100/contents",
        description = "Kamera Canon EOS / PowerShot dengan Camera Control API aktif"
    ),
    SONY_REMOTE(
        label = "Sony Wi-Fi",
        defaultPort = 8080,
        sampleHost = "192.168.122.1",
        defaultPath = "/sony/avContent",
        description = "Kamera Sony Alpha / Cyber-shot / ActionCam (192.168.122.1)"
    ),
    DASHCAM_HTTP(
        label = "Dashcam / SD Wi-Fi",
        defaultPort = 80,
        sampleHost = "192.168.42.1",
        defaultPath = "/DCIM/",
        description = "Dashcam, Yi Cam, SJCAM, atau Kartu SD Wi-Fi dengan indeks /DCIM/"
    ),
    IP_SNAPSHOT(
        label = "Kamera IP / ESP32",
        defaultPort = 80,
        sampleHost = "192.168.4.1",
        defaultPath = "/capture",
        description = "Kamera IP lokal, ESP32-CAM, atau webcam HTTP dengan endpoint snapshot JPEG"
    )
}

enum class CameraMediaFilter(val label: String) {
    ALL("Semua"),
    PHOTO("Foto"),
    VIDEO("Video"),
    OTHER("Lainnya")
}

data class DiscoveredWifiCamera(
    val id: String,
    val name: String,
    val hostIp: String,
    val port: Int,
    val baseUrl: String,
    val protocolHint: String,
    val sourceLabel: String,
    val preset: CameraProtocolPreset = CameraProtocolPreset.AUTO,
    val snapshotUrl: String? = null,
    val supportsMediaList: Boolean = false
)

data class CameraMediaFile(
    val id: String,
    val name: String,
    val downloadUrl: String,
    val thumbnailUrl: String? = null,
    val sizeBytes: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val folderName: String = "Kamera Wi-Fi",
    val isImage: Boolean = false,
    val isVideo: Boolean = false,
    val isAudio: Boolean = false,
    val isDownloaded: Boolean = false,
    val localSavedUri: Uri? = null,
    val localFilePath: String? = null
)

data class WifiCameraQrPayload(
    val cameraUrl: String = "",
    val cameraName: String = "",
    val preset: CameraProtocolPreset = CameraProtocolPreset.AUTO,
    val wifiSsid: String = "",
    val wifiPassword: String = "",
    val username: String = "",
    val password: String = ""
) {
    fun hasWifiCredentials(): Boolean = wifiSsid.isNotBlank()
    fun hasCameraEndpoint(): Boolean = cameraUrl.isNotBlank()
    fun isValid(): Boolean = hasWifiCredentials() || hasCameraEndpoint()
}

object WifiCameraQrCodec {
    private const val SCHEME = "botsdrop"
    private const val LEGACY_SCHEME = "kilatdrop"
    private const val HOST = "camera"
    private val IPV4_WITH_OPT_PORT = Regex("""^(\d{1,3}\.){3}\d{1,3}(:\d{1,5})?(/.*)?$""")

    fun encode(payload: WifiCameraQrPayload): String {
        val params = buildList {
            add("v=1")
            payload.cameraUrl.trim().takeIf { it.isNotEmpty() }?.let {
                add("url=${encodeParam(it)}")
            }
            payload.cameraName.trim().takeIf { it.isNotEmpty() }?.let {
                add("name=${encodeParam(it)}")
            }
            if (payload.preset != CameraProtocolPreset.AUTO) {
                add("preset=${encodeParam(payload.preset.name)}")
            }
            payload.wifiSsid.trim().takeIf { it.isNotEmpty() }?.let {
                add("ssid=${encodeParam(it)}")
            }
            payload.wifiPassword.takeIf { it.isNotEmpty() }?.let {
                add("wp=${encodeParam(it)}")
            }
            payload.username.trim().takeIf { it.isNotEmpty() }?.let {
                add("user=${encodeParam(it)}")
            }
            payload.password.takeIf { it.isNotEmpty() }?.let {
                add("pass=${encodeParam(it)}")
            }
        }
        return "$SCHEME://$HOST?${params.joinToString("&")}"
    }

    fun decode(rawContent: String): WifiCameraQrPayload? {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("$SCHEME://$HOST", ignoreCase = true) ||
            trimmed.startsWith("$LEGACY_SCHEME://$HOST", ignoreCase = true)
        ) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val query = uri.rawQuery ?: return null
            val params = mutableMapOf<String, String>()
            query.split("&").forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    params[decodeParam(pair.substring(0, eq))] = decodeParam(pair.substring(eq + 1))
                }
            }
            val preset = params["preset"]?.let { rawPreset ->
                CameraProtocolPreset.entries.firstOrNull { it.name.equals(rawPreset, ignoreCase = true) }
            } ?: CameraProtocolPreset.AUTO

            val decoded = WifiCameraQrPayload(
                cameraUrl = params["url"].orEmpty().trim(),
                cameraName = params["name"].orEmpty().trim(),
                preset = preset,
                wifiSsid = params["ssid"].orEmpty().trim(),
                wifiPassword = params["wp"].orEmpty(),
                username = params["user"].orEmpty().trim(),
                password = params["pass"].orEmpty()
            )
            return decoded.takeIf { it.isValid() }
        }

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            if (uri.host.isNullOrBlank()) return null
            return WifiCameraQrPayload(
                cameraUrl = trimmed,
                cameraName = "Kamera (${uri.host})",
                preset = inferPresetFromUrl(trimmed)
            )
        }

        if (IPV4_WITH_OPT_PORT.matches(trimmed)) {
            val withScheme = "http://$trimmed"
            val host = trimmed.substringBefore(':').substringBefore('/')
            return WifiCameraQrPayload(
                cameraUrl = withScheme,
                cameraName = "Kamera ($host)",
                preset = inferPresetFromUrl(withScheme)
            )
        }

        return null
    }

    private fun inferPresetFromUrl(url: String): CameraProtocolPreset {
        return when {
            url.contains("/gopro", ignoreCase = true) || url.contains("10.5.5.9") -> CameraProtocolPreset.GOPRO
            url.contains("/ccapi", ignoreCase = true) -> CameraProtocolPreset.CANON_CCAPI
            url.contains("/sony", ignoreCase = true) || url.contains("192.168.122.1") -> CameraProtocolPreset.SONY_REMOTE
            url.contains("/DCIM", ignoreCase = true) || url.contains("192.168.42.1") -> CameraProtocolPreset.DASHCAM_HTTP
            url.contains("/capture", ignoreCase = true) ||
                url.contains("/shot.jpg", ignoreCase = true) ||
                url.contains("/snapshot", ignoreCase = true) -> CameraProtocolPreset.IP_SNAPSHOT
            else -> CameraProtocolPreset.AUTO
        }
    }

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun decodeParam(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}

sealed interface CameraConnectionState {
    data object Idle : CameraConnectionState
    data class Connecting(val targetUrl: String) : CameraConnectionState
    data class Connected(
        val cameraName: String,
        val baseUrl: String,
        val protocolLabel: String,
        val preset: CameraProtocolPreset,
        val snapshotUrl: String? = null,
        val files: List<CameraMediaFile> = emptyList(),
        val authHeader: String? = null,
        val isLoadingFiles: Boolean = false,
        val isCapturingSnapshot: Boolean = false,
        val statusNotice: String? = null
    ) : CameraConnectionState

    data class Error(val message: String) : CameraConnectionState
}

data class WifiCameraUiState(
    val isScanning: Boolean = false,
    val scanStatusText: String? = null,
    val gatewayIp: String? = null,
    val localIpv4: String? = null,
    val activeWifiSsid: String? = null,
    val wifiBindingMessage: String? = null,
    val discoveredCameras: List<DiscoveredWifiCamera> = emptyList(),
    val connectionState: CameraConnectionState = CameraConnectionState.Idle,
    val downloadingFileIds: Map<String, Int> = emptyMap(),
    val lastSnapshotBytes: ByteArray? = null,
    val lastSnapshotSavedUri: Uri? = null,
    val lastSnapshotFileName: String? = null,
    val lastSnapshotCapturedAtMs: Long? = null
)
