package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.camera.CameraProtocolPreset
import com.example.core.camera.WifiCameraQrCodec
import com.example.core.camera.WifiCameraQrPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class CameraQrFormatMode(val label: String) {
    BOTSDROP_FULL("QR BOTsDrop"),
    STANDARD_WIFI("QR Wi-Fi Standar")
}

@Composable
fun WifiCameraQrDialog(
    initialCameraUrl: String,
    initialCameraName: String,
    initialPreset: CameraProtocolPreset,
    initialWifiSsid: String,
    initialUsername: String = "",
    initialPassword: String = "",
    gatewayIp: String? = null,
    onCopyPayload: (String) -> Unit,
    onShareInfo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var cameraUrl by remember(initialCameraUrl) { mutableStateOf(initialCameraUrl) }
    var cameraName by remember(initialCameraName) { mutableStateOf(initialCameraName) }
    var wifiSsid by remember(initialWifiSsid) { mutableStateOf(initialWifiSsid) }
    var wifiPassword by remember { mutableStateOf("") }
    var formatMode by remember { mutableStateOf(CameraQrFormatMode.BOTSDROP_FULL) }

    val qrContent = remember(cameraUrl, cameraName, initialPreset, wifiSsid, wifiPassword, formatMode) {
        when (formatMode) {
            CameraQrFormatMode.BOTSDROP_FULL -> {
                val payload = WifiCameraQrPayload(
                    cameraUrl = cameraUrl.trim(),
                    cameraName = cameraName.trim(),
                    preset = initialPreset,
                    wifiSsid = wifiSsid.trim(),
                    wifiPassword = wifiPassword,
                    username = initialUsername.trim(),
                    password = initialPassword
                )
                if (payload.isValid()) WifiCameraQrCodec.encode(payload) else ""
            }
            CameraQrFormatMode.STANDARD_WIFI -> {
                val ssid = wifiSsid.trim()
                if (ssid.isBlank()) ""
                else if (wifiPassword.isBlank()) "WIFI:T:nopass;S:${escapeWifiQr(ssid)};;"
                else "WIFI:T:WPA;S:${escapeWifiQr(ssid)};P:${escapeWifiQr(wifiPassword)};;"
            }
        }
    }

    val qrBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = qrContent) {
        value = if (qrContent.isNotBlank()) {
            withContext(Dispatchers.Default) {
                generateQrImageBitmap(qrContent, sizePx = 560)
            }
        } else {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("wifi_camera_qr_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Kode QR Koneksi Kamera Wi-Fi",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraQrFormatMode.entries.forEach { mode ->
                        FilterChip(
                            selected = formatMode == mode,
                            onClick = { formatMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_qr_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap!!,
                            contentDescription = "Kode QR untuk menghubungkan kamera Wi-Fi",
                            modifier = Modifier
                                .size(184.dp)
                                .testTag("wifi_camera_qr_bitmap")
                        )
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (formatMode == CameraQrFormatMode.STANDARD_WIFI) {
                                "Isi Nama Wi-Fi (SSID) kamera di bawah untuk membuat QR Wi-Fi standar."
                            } else {
                                "Isi URL / IP kamera atau Nama Wi-Fi (SSID) kamera di bawah untuk membuat kode QR."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (formatMode == CameraQrFormatMode.BOTSDROP_FULL) {
                    OutlinedTextField(
                        value = cameraUrl,
                        onValueChange = { cameraUrl = it },
                        label = { Text("URL / IP Kamera") },
                        placeholder = { Text(gatewayIp?.let { "http://$it" } ?: "http://10.5.5.9:8080") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_qr_url_input")
                    )
                    OutlinedTextField(
                        value = cameraName,
                        onValueChange = { cameraName = it },
                        label = { Text("Nama Kamera (Opsional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_qr_name_input")
                    )
                }

                OutlinedTextField(
                    value = wifiSsid,
                    onValueChange = { wifiSsid = it },
                    label = { Text("SSID Wi-Fi Kamera (Opsional)") },
                    placeholder = { Text("Contoh: GOPRO_HERO / ESP32_CAM") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_qr_ssid_input")
                )

                OutlinedTextField(
                    value = wifiPassword,
                    onValueChange = { wifiPassword = it },
                    label = { Text("Sandi Wi-Fi Kamera (Opsional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_qr_wifi_password_input")
                )

                if (qrContent.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCopyPayload(qrContent) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("copy_camera_qr_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Salin", modifier = Modifier.padding(start = 6.dp))
                        }
                        Button(
                            onClick = {
                                val summary = buildString {
                                    appendLine("Koneksi Kamera Wi-Fi BOTsDrop")
                                    if (cameraName.isNotBlank()) appendLine("Kamera: $cameraName")
                                    if (wifiSsid.isNotBlank()) appendLine("Wi-Fi SSID: $wifiSsid")
                                    if (cameraUrl.isNotBlank()) appendLine("Alamat Kamera: $cameraUrl")
                                    append("Kode QR: $qrContent")
                                }
                                onShareInfo(summary)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("share_camera_qr_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Bagikan", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_camera_qr_dialog_button")
            ) {
                Text("Tutup")
            }
        }
    )
}

private fun escapeWifiQr(value: String): String {
    return value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(":", "\\:")
        .replace(",", "\\,")
}
