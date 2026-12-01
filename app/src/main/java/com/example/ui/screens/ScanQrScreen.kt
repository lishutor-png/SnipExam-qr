package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.SnipExamTopBar
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedContainer
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.viewmodel.ScanQrUiState
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

@Composable
fun ScanQrScreen(
  state: ScanQrUiState,
  onNavigateBack: () -> Unit,
  onQrRawDetected: (String) -> Unit,
  onScanGalleryImage: (Uri) -> Unit,
  onScanValidExitCode: () -> Unit,
  onRetryScan: () -> Unit,
  onToggleTorch: () -> Unit,
) {
  val context = LocalContext.current
  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var permissionRequestedOnce by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      hasCameraPermission = granted
      permissionRequestedOnce = true
    }

  val galleryPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      uri?.let(onScanGalleryImage)
    }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  LaunchedEffect(state.scannedExitCode) {
    if (state.scannedExitCode != null) {
      onScanValidExitCode()
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      SnipExamTopBar(
        title = "Scan QR SnipExam",
        onNavigateBack = onNavigateBack,
      )
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (!hasCameraPermission) {
        CameraPermissionPrompt(
          permissionRequestedOnce = permissionRequestedOnce,
          onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
          onPickFromGallery = {
            galleryPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          onOpenSettings = {
            val intent =
              Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
              }
            context.startActivity(intent)
          },
        )
      } else {
        CameraQrScannerContent(
          isPaused = state.isPaused,
          torchEnabled = state.torchEnabled,
          onToggleTorch = onToggleTorch,
          onPickFromGallery = {
            galleryPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          onQrRawDetected = onQrRawDetected,
        )
      }

      // Error overlay when QR is invalid, unrecognized, or not created by this app
      state.scanErrorMessage?.let { errorMsg ->
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.65f))
              .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = PureWhite,
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).testTag("scan_error_dialog"),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = ErrorRedContainer,
                modifier = Modifier.size(56.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = ErrorRed,
                    modifier = Modifier.size(32.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = errorMsg,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "Pastikan QR dibuat oleh aplikasi SnipExam QR Generator di perangkat ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(18.dp))
              Button(
                onClick = onRetryScan,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("retry_scan_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Coba Pindai Lagi", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CameraPermissionPrompt(
  permissionRequestedOnce: Boolean,
  onRequestPermission: () -> Unit,
  onPickFromGallery: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, SoftGrayBorder),
      modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(64.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.CameraAlt,
              contentDescription = null,
              tint = RoyalBlue,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "Izin Kamera Diperlukan",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "Kamera digunakan untuk memindai QR SnipExam secara langsung, atau Anda dapat memilih gambar QR dari galeri.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = onRequestPermission,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("grant_camera_button"),
        ) {
          Text("Izinkan Kamera", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onPickFromGallery,
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("scan_gallery_fallback_button"),
        ) {
          Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Pilih Gambar QR dari Galeri", textAlign = TextAlign.Center)
        }
        if (permissionRequestedOnce) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_settings_button"),
          ) {
            Text("Buka Pengaturan Aplikasi", textAlign = TextAlign.Center)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CameraQrScannerContent(
  isPaused: Boolean,
  torchEnabled: Boolean,
  onToggleTorch: () -> Unit,
  onPickFromGallery: () -> Unit,
  onQrRawDetected: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

  val barcodeScanner =
    remember {
      val options =
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
      BarcodeScanning.getClient(options)
    }

  val cameraController =
    remember {
      LifecycleCameraController(context).apply {
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
      }
    }

  LaunchedEffect(torchEnabled) {
    cameraController.enableTorch(torchEnabled)
  }

  DisposableEffect(lifecycleOwner, isPaused) {
    cameraController.bindToLifecycle(lifecycleOwner)
    if (!isPaused) {
      cameraController.setImageAnalysisAnalyzer(
        mainExecutor,
        MlKitAnalyzer(
          listOf(barcodeScanner),
          ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
          mainExecutor,
        ) { result ->
          val barcodes = result?.getValue(barcodeScanner)
          val raw = barcodes?.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
          if (raw != null) {
            onQrRawDetected(raw)
          }
        },
      )
    } else {
      cameraController.clearImageAnalysisAnalyzer()
    }

    onDispose {
      cameraController.clearImageAnalysisAnalyzer()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      cameraController.unbind()
      barcodeScanner.close()
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    AndroidView(
      factory = { ctx ->
        PreviewView(ctx).apply {
          scaleType = PreviewView.ScaleType.FILL_CENTER
          controller = cameraController
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Translucent viewfinder overlay with crisp Gold corner brackets
    Canvas(
      modifier =
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
      drawRect(color = Color.Black.copy(alpha = 0.54f))
      val boxSize = minOf(size.width, size.height) * 0.66f
      val left = (size.width - boxSize) / 2f
      val top = (size.height - boxSize) / 2f
      val right = left + boxSize
      val bottom = top + boxSize

      drawRoundRect(
        color = Color.Transparent,
        topLeft = Offset(left, top),
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(28f, 28f),
        blendMode = BlendMode.Clear,
      )

      val cornerLen = boxSize * 0.14f
      val bracketPath =
        Path().apply {
          moveTo(left, top + cornerLen)
          lineTo(left, top)
          lineTo(left + cornerLen, top)

          moveTo(right - cornerLen, top)
          lineTo(right, top)
          lineTo(right, top + cornerLen)

          moveTo(right, bottom - cornerLen)
          lineTo(right, bottom)
          lineTo(right - cornerLen, bottom)

          moveTo(left + cornerLen, bottom)
          lineTo(left, bottom)
          lineTo(left, bottom - cornerLen)
        }
      drawPath(
        path = bracketPath,
        color = GoldAccent,
        style = Stroke(width = 10f, cap = StrokeCap.Round),
      )
    }

    // Bottom Thumb-Reach Controls: Flash + Scan from Gallery
    Column(
      modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onToggleTorch,
          shape = RoundedCornerShape(24.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (torchEnabled) GoldAccent else Color.Black.copy(alpha = 0.78f),
              contentColor = if (torchEnabled) Color(0xFF0F172A) else PureWhite,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_torch_button"),
        ) {
          Icon(
            imageVector =
              if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (torchEnabled) "Matikan Flash" else "Flash",
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Button(
          onClick = onPickFromGallery,
          shape = RoundedCornerShape(24.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalBlue,
              contentColor = PureWhite,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("scan_from_gallery_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.PhotoLibrary,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Dari Galeri",
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.72f),
      ) {
        Text(
          text = "Arahkan kamera ke QR Code SnipExam.\nMenampilkan mapel, kelas, link & kode keluar.",
          style = MaterialTheme.typography.bodyMedium,
          color = PureWhite,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
      }
    }
  }
}
