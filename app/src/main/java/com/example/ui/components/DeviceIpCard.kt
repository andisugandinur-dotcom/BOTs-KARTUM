package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.network.DeviceIpInfo
import com.example.core.network.DeviceIpResolver
import com.example.ui.theme.LightPrimary
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun DeviceIpCard(
    ipInfo: DeviceIpInfo,
    deviceAlias: String,
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showInterfaces by rememberSaveable { mutableStateOf(false) }
    var showQrDialog by rememberSaveable { mutableStateOf(false) }

    val canShareIp = ipInfo.hasValidIp || !ipInfo.wifiDirectGroupIp.isNullOrBlank()

    fun copyIp(value: String, label: String = "Alamat IP disalin: $value") {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }

    fun shareIpDirect() {
        val shareText = DeviceIpResolver.buildShareableIpText(
            deviceAlias = deviceAlias,
            ipInfo = ipInfo,
            activeVaultUrl = activeVaultUrl,
            activeHttpShareUrl = activeHttpShareUrl
        )
        launchShareSheet(context, shareText)
    }

    if (showQrDialog) {
        DeviceIpQrDialog(
            ipInfo = ipInfo,
            deviceAlias = deviceAlias,
            activeVaultUrl = activeVaultUrl,
            activeHttpShareUrl = activeHttpShareUrl,
            onCopyInfo = {
                val shareText = DeviceIpResolver.buildShareableIpText(
                    deviceAlias = deviceAlias,
                    ipInfo = ipInfo,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl
                )
                copyIp(shareText, "Info IP perangkat disalin")
            },
            onShareDirect = { shareIpDirect() },
            onDismiss = { showQrDialog = false }
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (canShareIp) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("device_ip_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        FrostedIconBadge(
                            icon = Icons.Rounded.Hub,
                            tint = LightPrimary,
                            shape = RoundedCornerShape(12.dp),
                            containerSize = 42.dp,
                            iconSize = 22.dp
                        )

                        Column {
                            Text(
                                text = "Alamat IP Perangkat",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canShareIp) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            }
                                        )
                                )
                                Text(
                                    text = ipInfo.networkTypeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            onRefreshIp()
                            Toast.makeText(context, "Memperbarui info IP...", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_device_ip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Perbarui IP perangkat",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Main IP Display Surface
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "IPv4 LOKAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ipInfo.displayIp,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (canShareIp) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("device_ip_value_text")
                        )

                        if (!ipInfo.wifiDirectGroupIp.isNullOrBlank() &&
                            ipInfo.wifiDirectGroupIp != ipInfo.displayIp
                        ) {
                            Text(
                                text = "IP Grup Wi-Fi Direct: ${ipInfo.wifiDirectGroupIp}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        if (!ipInfo.ipv6Address.isNullOrBlank()) {
                            Text(
                                text = "IPv6: ${ipInfo.ipv6Address}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val activeUrl = activeVaultUrl?.takeIf { it.isNotBlank() }
                            ?: activeHttpShareUrl?.takeIf { it.isNotBlank() }
                        if (activeUrl != null) {
                            Text(
                                text = "Tautan Aktif: $activeUrl",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Expandable Network Interfaces
                if (ipInfo.interfaces.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { showInterfaces = !showInterfaces }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Detail Antarmuka (${ipInfo.interfaces.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showInterfaces) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(visible = showInterfaces) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ipInfo.interfaces.forEach { iface ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { copyIp(iface.ipAddress) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = iface.displayLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = iface.ipAddress,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Salin ${iface.ipAddress}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Direct Copy, QR & Share Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { copyIp(ipInfo.displayIp) },
                        enabled = canShareIp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("copy_device_ip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Salin",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = { showQrDialog = true },
                        enabled = canShareIp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("show_device_ip_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "QR IP",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }

                    Button(
                        onClick = { shareIpDirect() },
                        enabled = canShareIp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .minimumInteractiveComponentSize()
                            .testTag("share_device_ip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Bagikan",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactDeviceIpBanner(
    ipInfo: DeviceIpInfo,
    deviceAlias: String,
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showQrDialog by rememberSaveable { mutableStateOf(false) }
    val canShareIp = ipInfo.hasValidIp || !ipInfo.wifiDirectGroupIp.isNullOrBlank()

    fun shareIpDirect() {
        val shareText = DeviceIpResolver.buildShareableIpText(
            deviceAlias = deviceAlias,
            ipInfo = ipInfo,
            activeVaultUrl = activeVaultUrl,
            activeHttpShareUrl = activeHttpShareUrl
        )
        launchShareSheet(context, shareText)
    }

    if (showQrDialog) {
        DeviceIpQrDialog(
            ipInfo = ipInfo,
            deviceAlias = deviceAlias,
            activeVaultUrl = activeVaultUrl,
            activeHttpShareUrl = activeHttpShareUrl,
            onCopyInfo = {
                val shareText = DeviceIpResolver.buildShareableIpText(
                    deviceAlias = deviceAlias,
                    ipInfo = ipInfo,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl
                )
                clipboard.setText(AnnotatedString(shareText))
                Toast.makeText(context, "Info IP perangkat disalin", Toast.LENGTH_SHORT).show()
            },
            onShareDirect = { shareIpDirect() },
            onDismiss = { showQrDialog = false }
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_device_ip_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Hub,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "IP Perangkat • ${ipInfo.networkTypeLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ipInfo.displayIp,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (canShareIp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRefreshIp,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Perbarui IP",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(ipInfo.displayIp))
                    Toast.makeText(context, "IP disalin: ${ipInfo.displayIp}", Toast.LENGTH_SHORT).show()
                },
                enabled = canShareIp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("compact_copy_ip_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Salin IP perangkat",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = { showQrDialog = true },
                enabled = canShareIp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("compact_qr_ip_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = "Tampilkan QR IP perangkat",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = { shareIpDirect() },
                enabled = canShareIp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("compact_share_ip_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Bagikan IP perangkat langsung",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun DeviceIpQrDialog(
    ipInfo: DeviceIpInfo,
    deviceAlias: String,
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onCopyInfo: () -> Unit,
    onShareDirect: () -> Unit,
    onDismiss: () -> Unit
) {
    val qrContent = remember(ipInfo, activeVaultUrl, activeHttpShareUrl) {
        DeviceIpResolver.buildQrContent(
            ipInfo = ipInfo,
            activeVaultUrl = activeVaultUrl,
            activeHttpShareUrl = activeHttpShareUrl
        )
    }
    val qrBitmap = remember(qrContent) {
        generateIpQrBitmap(qrContent, 420)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "QR & Info IP Perangkat",
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 2.dp
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "QR Code alamat IP $deviceAlias",
                            modifier = Modifier
                                .size(184.dp)
                                .padding(10.dp)
                        )
                    }
                }
                Text(
                    text = ipInfo.displayIp,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$deviceAlias • ${ipInfo.networkTypeLabel}\n$qrContent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onShareDirect,
                modifier = Modifier.testTag("dialog_share_ip_button")
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                Text("Bagikan", modifier = Modifier.padding(start = 6.dp))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCopyInfo) {
                    Text("Salin Info")
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
            }
        }
    )
}

private fun launchShareSheet(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Alamat IP Perangkat BOTsDrop")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Bagikan Alamat IP Perangkat"))
    }.onFailure {
        Toast.makeText(context, "Tidak dapat membuka menu berbagi", Toast.LENGTH_SHORT).show()
    }
}

private fun generateIpQrBitmap(content: String, sizePx: Int): ImageBitmap? {
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) 0xFF0A0F1A.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }.asImageBitmap()
    }.getOrNull()
}
