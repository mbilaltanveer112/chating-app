package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

/**
 * Strongly typed result of parsing any scanned or pasted PulseChat QR payload.
 */
sealed class PulseQrTarget {
    data class UserProfile(val handle: String) : PulseQrTarget()
    data class GroupInvite(val code: String) : PulseQrTarget()
    data class Invalid(val reason: String) : PulseQrTarget()
}

/**
 * Strict validator & parser for untrusted QR strings and manually entered invite codes.
 * Rejects unexpected schemes, control characters, path traversal, and oversized strings.
 */
object PulseQrPayloadParser {
    private const val MAX_PAYLOAD_LENGTH = 200
    private val VALID_USER_HANDLE = Regex("^[a-zA-Z0-9._\\-]{2,40}$")
    private val VALID_GROUP_CODE = Regex("^[a-zA-Z0-9_\\-]{4,32}$")

    fun parse(rawInput: String?): PulseQrTarget {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isEmpty()) return PulseQrTarget.Invalid("QR code is empty.")
        if (raw.length > MAX_PAYLOAD_LENGTH) return PulseQrTarget.Invalid("QR code payload is too long.")
        if (raw.any { it.code < 0x20 || it.code == 0x7F }) {
            return PulseQrTarget.Invalid("QR code contains unsupported characters.")
        }
        if (raw.contains("..") || raw.contains("?")) {
            return PulseQrTarget.Invalid("QR code format is not recognized.")
        }

        val lower = raw.lowercase()
        return when {
            lower.startsWith("pulsechat://user/") -> {
                val handle = raw.substring("pulsechat://user/".length).trim().trim('/').removePrefix("@")
                if (VALID_USER_HANDLE.matches(handle)) {
                    PulseQrTarget.UserProfile(handle.lowercase())
                } else {
                    PulseQrTarget.Invalid("Invalid contact handle in QR code.")
                }
            }
            lower.startsWith("pulsechat://group/") -> {
                val code = raw.substring("pulsechat://group/".length).trim().trim('/')
                if (VALID_GROUP_CODE.matches(code)) {
                    PulseQrTarget.GroupInvite(code)
                } else {
                    PulseQrTarget.Invalid("Invalid group invite code in QR code.")
                }
            }
            raw.startsWith("@") -> {
                val handle = raw.removePrefix("@").trim()
                if (VALID_USER_HANDLE.matches(handle)) {
                    PulseQrTarget.UserProfile(handle.lowercase())
                } else {
                    PulseQrTarget.Invalid("Invalid PulseChat handle.")
                }
            }
            VALID_GROUP_CODE.matches(raw) && !raw.contains('.') -> {
                // Allow bare group invite codes when pasted manually
                PulseQrTarget.GroupInvite(raw)
            }
            else -> PulseQrTarget.Invalid("Scan a PulseChat contact or group QR code.")
        }
    }
}

/**
 * On-device CameraX + ML Kit QR Scanner sheet for adding contacts and joining groups.
 * All barcode analysis runs strictly on-device with zero network or storage uploads.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerSheet(
    title: String = "Scan PulseChat QR",
    subtitle: String = "Point your camera at a contact or group invite QR code.",
    onTargetDetected: (PulseQrTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var useManualEntry by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var manualInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var handledScan by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
        if (!granted) {
            errorMessage = "Camera permission is required to scan QR codes. You can also enter a link below."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("qr_scanner_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close scanner")
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            if (!useManualEntry && hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    CameraQrPreview(
                        torchEnabled = torchEnabled,
                        onQrValue = { raw ->
                            if (!handledScan) {
                                when (val target = PulseQrPayloadParser.parse(raw)) {
                                    is PulseQrTarget.Invalid -> {
                                        errorMessage = target.reason
                                    }
                                    else -> {
                                        handledScan = true
                                        errorMessage = null
                                        onTargetDetected(target)
                                    }
                                }
                            }
                        },
                        onCameraError = { msg -> errorMessage = msg }
                    )

                    ScannerViewfinderOverlay()

                    // Torch toggle
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        IconButton(
                            onClick = { torchEnabled = !torchEnabled },
                            modifier = Modifier.testTag("qr_scanner_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = if (torchEnabled) "Turn off flashlight" else "Turn on flashlight",
                                tint = Color.White
                            )
                        }
                    }
                }
            } else if (!useManualEntry) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Allow camera access to scan QR codes instantly.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("qr_scanner_request_camera_button")
                        ) {
                            Text("Enable Camera")
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = {
                            manualInput = it
                            errorMessage = null
                        },
                        label = { Text("PulseChat link, @handle, or invite code") },
                        placeholder = { Text("pulsechat://group/... or @alex") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_manual_input")
                    )
                    Button(
                        onClick = {
                            when (val target = PulseQrPayloadParser.parse(manualInput)) {
                                is PulseQrTarget.Invalid -> errorMessage = target.reason
                                else -> onTargetDetected(target)
                            }
                        },
                        enabled = manualInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("qr_manual_submit_button")
                    ) {
                        Text("Open Link")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        errorMessage = null
                        useManualEntry = !useManualEntry
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("qr_toggle_manual_button")
                ) {
                    Icon(
                        imageVector = if (useManualEntry) Icons.Rounded.CameraAlt else Icons.Rounded.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (useManualEntry) "Use Camera" else "Enter Code Manually")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun CameraQrPreview(
    torchEnabled: Boolean,
    onQrValue: (String) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }

    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    LaunchedEffect(torchEnabled) {
        runCatching { cameraController.enableTorch(torchEnabled) }
    }

    DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
        runCatching {
            cameraController.setImageAnalysisAnalyzer(
                executor,
                MlKitAnalyzer(
                    listOf(barcodeScanner),
                    ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    executor
                ) { result ->
                    val codes = result?.getValue(barcodeScanner)
                    val firstValue = codes?.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                    if (!firstValue.isNullOrBlank()) {
                        onQrValue(firstValue)
                    }
                }
            )
            cameraController.bindToLifecycle(lifecycleOwner)
        }.onFailure {
            onCameraError("Unable to start camera preview on this device.")
        }

        onDispose {
            runCatching {
                cameraController.clearImageAnalysisAnalyzer()
                cameraController.unbind()
                barcodeScanner.close()
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                controller = cameraController
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun ScannerViewfinderOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "qr_scan_line")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_progress"
    )
    val frameColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .size(210.dp)
            .border(
                width = 2.dp,
                color = Color.White.copy(alpha = 0.85f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val y = size.height * progress
            drawLine(
                color = frameColor,
                start = Offset(18f, y),
                end = Offset(size.width - 18f, y),
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
        }
    }
}
