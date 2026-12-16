package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.p2p.QrPairingCodec
import com.example.core.p2p.QrPairingPayload
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerDialog(
    onQrScanned: (QrPairingPayload) -> Unit,
    onDismiss: () -> Unit,
    scannerTitle: String = "Pindai QR Wi-Fi Direct",
    scannerHint: String = "Arahkan kamera ke kode QR di tab Terima perangkat tujuan atau QR Kamera Wi-Fi untuk terhubung otomatis."
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var detectedPayload by remember { mutableStateOf<QrPairingPayload?>(null) }
    var feedbackHint by remember { mutableStateOf<String?>(null) }
    var isInvalidQrHint by remember { mutableStateOf(false) }

    val barcodeScanner = remember {
        runCatching {
            val options = BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
            BarcodeScanning.getClient(options)
        }.getOrNull()
    }

    DisposableEffect(barcodeScanner) {
        onDispose {
            runCatching { barcodeScanner?.close() }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val qrImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanQrFromGalleryUri(
                context = context,
                uri = uri,
                barcodeScanner = barcodeScanner,
                onSuccess = { payload ->
                    isInvalidQrHint = false
                    feedbackHint = null
                    detectedPayload = payload
                },
                onNotFound = { invalidKilatQr ->
                    isInvalidQrHint = true
                    feedbackHint = if (invalidKilatQr) {
                        "Gambar berisi QR non-BOTsDrop. Pilih screenshot QR dari tab Terima perangkat tujuan."
                    } else {
                        "Kode QR tidak ditemukan pada gambar tersebut. Coba gambar yang lebih jelas."
                    }
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("qr_scanner_dialog"),
            color = Color(0xFF050811)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!hasCameraPermission) {
                    CameraPermissionFallback(
                        feedbackHint = feedbackHint,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        onPickFromGallery = {
                            qrImagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onDismiss = onDismiss
                    )
                } else {
                    CameraQrScannerContent(
                        barcodeScanner = barcodeScanner,
                        isPaused = detectedPayload != null,
                        feedbackHint = feedbackHint,
                        isInvalidQrHint = isInvalidQrHint,
                        scannerTitle = scannerTitle,
                        scannerHint = scannerHint,
                        onPayloadDetected = { payload ->
                            isInvalidQrHint = false
                            feedbackHint = null
                            detectedPayload = payload
                        },
                        onInvalidQrDetected = {
                            isInvalidQrHint = true
                            feedbackHint = "Kode QR tidak dikenali. Arahkan ke QR BOTsDrop, QR Wi-Fi Kamera, atau URL kamera lokal."
                        },
                        onPickFromGallery = {
                            qrImagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onDismiss = onDismiss
                    )
                }

                AnimatedVisibility(
                    visible = detectedPayload != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    detectedPayload?.let { payload ->
                        QrDetectedConfirmationCard(
                            payload = payload,
                            onRescan = {
                                detectedPayload = null
                                isInvalidQrHint = false
                                feedbackHint = null
                            },
                            onConfirmPair = { onQrScanned(payload) }
                        )
                    }
                }
            }
        }
    }
}

private fun scanQrFromGalleryUri(
    context: Context,
    uri: Uri,
    barcodeScanner: BarcodeScanner?,
    onSuccess: (QrPairingPayload) -> Unit,
    onNotFound: (Boolean) -> Unit
) {
    if (barcodeScanner == null) {
        onNotFound(false)
        return
    }
    runCatching { InputImage.fromFilePath(context, uri) }
        .onSuccess { image ->
            barcodeScanner.process(image)
                .addOnSuccessListener { barcodes ->
                    var sawBarcode = false
                    for (barcode in barcodes) {
                        val raw = barcode.rawValue ?: continue
                        sawBarcode = true
                        val payload = QrPairingCodec.decode(raw)
                        if (payload != null) {
                            onSuccess(payload)
                            return@addOnSuccessListener
                        }
                    }
                    onNotFound(sawBarcode)
                }
                .addOnFailureListener {
                    onNotFound(false)
                }
        }
        .onFailure {
            onNotFound(false)
        }
}

@Composable
private fun CameraPermissionFallback(
    feedbackHint: String?,
    onRequestPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 420.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Izin Kamera Diperlukan",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = feedbackHint
                        ?: "BOTsDrop membutuhkan akses kamera untuk memindai kode QR Wi-Fi Direct, atau Anda dapat memilih gambar QR dari galeri.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (feedbackHint != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )
                FilledTonalButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pick_qr_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Pilih Gambar QR dari Galeri", modifier = Modifier.padding(start = 8.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("close_qr_scanner_button")
                    ) {
                        Text("Tutup")
                    }
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("grant_camera_permission_button")
                    ) {
                        Text("Izinkan Kamera")
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraQrScannerContent(
    barcodeScanner: BarcodeScanner?,
    isPaused: Boolean,
    feedbackHint: String?,
    isInvalidQrHint: Boolean,
    scannerTitle: String,
    scannerHint: String,
    onPayloadDetected: (QrPairingPayload) -> Unit,
    onInvalidQrDetected: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var torchEnabled by remember { mutableStateOf(false) }
    var cameraBindFailed by remember { mutableStateOf(false) }
    val scanLock = remember { AtomicBoolean(false) }

    LaunchedEffect(isPaused) {
        if (!isPaused) {
            scanLock.set(false)
        }
    }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
        if (barcodeScanner == null) {
            cameraBindFailed = true
            return@DisposableEffect onDispose { }
        }
        val analyzer = MlKitAnalyzer(
            listOf(barcodeScanner),
            ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
            mainExecutor
        ) { result ->
            if (isPaused || scanLock.get()) return@MlKitAnalyzer
            val barcodes = result?.getValue(barcodeScanner).orEmpty()
            for (barcode in barcodes) {
                val raw = barcode.rawValue ?: continue
                val payload = QrPairingCodec.decode(raw)
                if (payload != null) {
                    if (scanLock.compareAndSet(false, true)) {
                        onPayloadDetected(payload)
                    }
                    return@MlKitAnalyzer
                } else {
                    onInvalidQrDetected()
                }
            }
        }

        val bindOutcome = runCatching {
            cameraController.setImageAnalysisAnalyzer(mainExecutor, analyzer)
            cameraController.bindToLifecycle(lifecycleOwner)
        }
        cameraBindFailed = bindOutcome.isFailure

        onDispose {
            runCatching { cameraController.clearImageAnalysisAnalyzer() }
            runCatching { cameraController.unbind() }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "qr_laser_transition")
    val laserProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_laser_y"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (!cameraBindFailed) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        controller = cameraController
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Viewfinder Scrim + Corner Brackets + Laser Sweep
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                val boxSize = (size.minDimension * 0.66f).coerceIn(220.dp.toPx(), 320.dp.toPx())
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                val cornerRadius = 24.dp.toPx()

                drawRect(color = Color.Black.copy(alpha = 0.62f))
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                    blendMode = BlendMode.Clear
                )

                val stroke = 4.dp.toPx()
                val bracketLen = 34.dp.toPx()
                val right = left + boxSize
                val bottom = top + boxSize

                // Top-Left
                drawLine(primaryColor, Offset(left, top + bracketLen), Offset(left, top + cornerRadius / 2f), stroke, StrokeCap.Round)
                drawLine(primaryColor, Offset(left + cornerRadius / 2f, top), Offset(left + bracketLen, top), stroke, StrokeCap.Round)
                // Top-Right
                drawLine(primaryColor, Offset(right - bracketLen, top), Offset(right - cornerRadius / 2f, top), stroke, StrokeCap.Round)
                drawLine(primaryColor, Offset(right, top + cornerRadius / 2f), Offset(right, top + bracketLen), stroke, StrokeCap.Round)
                // Bottom-Left
                drawLine(primaryColor, Offset(left, bottom - bracketLen), Offset(left, bottom - cornerRadius / 2f), stroke, StrokeCap.Round)
                drawLine(primaryColor, Offset(left + cornerRadius / 2f, bottom), Offset(left + bracketLen, bottom), stroke, StrokeCap.Round)
                // Bottom-Right
                drawLine(primaryColor, Offset(right - bracketLen, bottom), Offset(right - cornerRadius / 2f, bottom), stroke, StrokeCap.Round)
                drawLine(primaryColor, Offset(right, bottom - cornerRadius / 2f), Offset(right, bottom - bracketLen), stroke, StrokeCap.Round)

                if (!isPaused) {
                    val pad = 14.dp.toPx()
                    val laserY = top + pad + (boxSize - pad * 2f) * laserProgress
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, primaryColor, Color.Transparent),
                            startX = left + pad,
                            endX = right - pad
                        ),
                        start = Offset(left + pad, laserY),
                        end = Offset(right - pad, laserY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 400.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Kamera Tidak Tersedia",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Perangkat ini tidak dapat membuka pratinjau kamera. Gunakan tombol di bawah untuk memindai gambar QR dari galeri.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Top Overlay Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0xAA0F172A),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("close_qr_scanner_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup pemindai QR"
                )
            }

            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = Color(0xAA0F172A)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = scannerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
            }

            FilledTonalIconButton(
                onClick = {
                    val hasFlash = runCatching {
                        cameraController.cameraInfo?.hasFlashUnit() ?: true
                    }.getOrDefault(false)
                    if (hasFlash && !cameraBindFailed) {
                        val next = !torchEnabled
                        torchEnabled = next
                        runCatching { cameraController.enableTorch(next) }
                    }
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (torchEnabled) primaryColor else Color(0xAA0F172A),
                    contentColor = if (torchEnabled) Color(0xFF002029) else Color.White
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_torch_button")
            ) {
                Icon(
                    imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    contentDescription = if (torchEnabled) "Matikan senter" else "Nyalakan senter"
                )
            }
        }

        // Bottom Controls & Instruction Pill (hidden when confirmation sheet is active)
        if (!isPaused) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickFromGallery,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xDD1E293B),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_qr_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Pilih Gambar QR dari Galeri", modifier = Modifier.padding(start = 8.dp))
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isInvalidQrHint) Color(0xDD7C2D12) else Color(0xCC0F172A)
                ) {
                    Text(
                        text = feedbackHint ?: scannerHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QrDetectedConfirmationCard(
    payload: QrPairingPayload,
    onRescan: () -> Unit,
    onConfirmPair: () -> Unit
) {
    Surface(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .testTag("qr_detected_confirmation_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Perangkat Siap Dipasangkan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = payload.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    payload.networkName?.let { ssid ->
                        Text(
                            text = if (payload.rawText.contains("://camera", ignoreCase = true) ||
                                payload.rawText.startsWith("WIFI:", ignoreCase = true)
                            ) {
                                "Jaringan Wi-Fi: $ssid"
                            } else {
                                "Grup Wi-Fi Direct: $ssid"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    payload.deviceAddress?.takeIf { it != QrPairingPayload.PLACEHOLDER_MAC }?.let { mac ->
                        Text(
                            text = "Alamat Perangkat: $mac",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRescan,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("rescan_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Pindai Ulang", modifier = Modifier.padding(start = 6.dp))
                }
                Button(
                    onClick = onConfirmPair,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_qr_pair_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Hubungkan", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
