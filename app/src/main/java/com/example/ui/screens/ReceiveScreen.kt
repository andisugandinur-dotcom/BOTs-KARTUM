package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.network.DeviceIpInfo
import com.example.core.p2p.WifiDirectState
import com.example.core.transfer.TransferPhase
import com.example.ui.components.DeviceIpCard
import com.example.ui.components.PairingQrCard
import com.example.ui.components.PermissionBanner
import com.example.ui.components.SecuritySasDialog
import com.example.ui.components.TransferProgressCard
import com.example.ui.components.WifiRadarGraphic

@Composable
fun ReceiveScreen(
    wifiState: WifiDirectState,
    transferPhase: TransferPhase,
    receiveModeActive: Boolean,
    hasP2pPermission: Boolean,
    deviceAlias: String,
    requireSasVerification: Boolean,
    onPermissionsUpdated: () -> Unit,
    onStartReceiveMode: () -> Unit,
    onStopReceiveMode: () -> Unit,
    onApproveSas: () -> Unit,
    onRejectSas: () -> Unit,
    onCancelTransfer: () -> Unit,
    onResumeNow: () -> Unit = {},
    onDismissResult: () -> Unit,
    onOpenSavedFile: (android.net.Uri, String?) -> Unit,
    deviceIpInfo: DeviceIpInfo = DeviceIpInfo(),
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshDeviceIp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (transferPhase is TransferPhase.AwaitingSasConfirmation) {
        SecuritySasDialog(
            state = transferPhase,
            onApprove = onApproveSas,
            onReject = onRejectSas
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!hasP2pPermission) {
                item {
                    PermissionBanner(onPermissionsUpdated = onPermissionsUpdated)
                }
            }

            // Receiver Status Hero Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (receiveModeActive) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        if (receiveModeActive) {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        },
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (receiveModeActive) {
                            WifiRadarGraphic(
                                isActive = true,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(136.dp)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_transfer),
                                contentDescription = "Ilustrasi transfer Wi-Fi Direct terenkripsi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                        }

                        Text(
                            text = if (receiveModeActive) {
                                "Siap Menerima File"
                            } else {
                                "Mode Terima Nonaktif"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = if (receiveModeActive) {
                                buildString {
                                    append("Perangkat \"$deviceAlias\" kini dapat ditemukan oleh pengirim via Wi-Fi Direct.")
                                    wifiState.groupNetworkName?.let { append(" Grup: $it.") }
                                    wifiState.groupOwnerAddress?.let { append(" IP Host: $it.") }
                                    if (wifiState.connectedPeerNames.isNotEmpty()) {
                                        append(" Terhubung dengan: ${wifiState.connectedPeerNames.joinToString(", ")}.")
                                    }
                                }
                            } else {
                                "Aktifkan Mode Terima untuk membuka grup Wi-Fi Direct terenkripsi AES-256-GCM agar perangkat pengirim bisa langsung terhubung."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (receiveModeActive) {
                            OutlinedButton(
                                onClick = onStopReceiveMode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_receive_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Matikan Mode Terima", modifier = Modifier.padding(start = 8.dp))
                            }
                        } else {
                            Button(
                                onClick = onStartReceiveMode,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_receive_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Aktifkan Mode Terima", modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }

            // Device IP Card for viewing & sharing IP directly
            item {
                DeviceIpCard(
                    ipInfo = deviceIpInfo,
                    deviceAlias = deviceAlias,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl,
                    onRefreshIp = onRefreshDeviceIp
                )
            }

            // QR Code for instant Wi-Fi Direct Pairing
            if (receiveModeActive && (transferPhase is TransferPhase.Idle || transferPhase is TransferPhase.WaitingForPeer)) {
                item {
                    PairingQrCard(
                        deviceAlias = deviceAlias,
                        deviceAddress = wifiState.localDeviceAddress,
                        networkName = wifiState.groupNetworkName,
                        passphrase = wifiState.groupPassphrase
                    )
                }
            }

            if (transferPhase !is TransferPhase.Idle && transferPhase !is TransferPhase.AwaitingSasConfirmation) {
                item {
                    val completed = transferPhase as? TransferPhase.Completed
                    TransferProgressCard(
                        phase = transferPhase,
                        onCancel = onCancelTransfer,
                        onDismiss = onDismissResult,
                        onResumeNow = onResumeNow,
                        onOpenSavedFile = completed?.lastSavedUri?.let { uri ->
                            { onOpenSavedFile(uri, completed.lastSavedFileName) }
                        }
                    )
                }
            }

            // Security Protocol Explanation Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Cara Kerja Penerimaan Aman",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        ReceiveStepRow(
                            number = "1",
                            text = "Nyalakan Mode Terima agar perangkat membuka titik koneksi Wi-Fi Direct privat tanpa kuota internet."
                        )
                        ReceiveStepRow(
                            number = "2",
                            text = if (requireSasVerification) {
                                "Ketika pengirim terhubung, cocokkan kode PIN 6-digit ECDH untuk mencegah intersepsi pihak ketiga."
                            } else {
                                "Pertukaran kunci ECDH P-256 berlangsung otomatis dan mengenkripsi seluruh stream dengan AES-256-GCM."
                            }
                        )
                        ReceiveStepRow(
                            number = "3",
                            text = "Setiap file diverifikasi hash SHA-256 sebelum disimpan ke folder Download/BOTsDrop."
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ReceiveStepRow(
    number: String,
    text: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
