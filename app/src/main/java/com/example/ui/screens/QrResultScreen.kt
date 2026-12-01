package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.SnipExamTopBar
import com.example.ui.components.launchQrImageShareSheet
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.QrResultUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrResultScreen(
  state: QrResultUiState,
  onNavigateBack: () -> Unit,
  onToggleLogo: (Boolean) -> Unit,
  onSelectResolution: (Int) -> Unit,
  onSaveToGallery: () -> Unit,
  onShareQr: () -> Unit,
  onCreateNewQr: () -> Unit,
  onConsumeShareEvent: () -> Unit,
  onConsumeSnackbar: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  BackHandler { onNavigateBack() }

  val legacyWritePermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      if (granted) {
        onSaveToGallery()
      }
    }

  LaunchedEffect(state.shareUriEvent) {
    state.shareUriEvent?.let { uri ->
      launchQrImageShareSheet(context, uri)
      onConsumeShareEvent()
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onConsumeSnackbar()
    }
  }

  val formattedDate =
    remember(state.createdAtMillis) {
      if (state.createdAtMillis > 0L) {
        SimpleDateFormat("dd MMMM yyyy • HH:mm", Locale.forLanguageTag("id-ID"))
          .format(Date(state.createdAtMillis))
      } else {
        ""
      }
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SnipExamTopBar(title = "Hasil QR Ujian", onNavigateBack = onNavigateBack)
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (state.isVerified) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = SuccessGreenContainer,
            modifier = Modifier.fillMaxWidth().testTag("qr_status_verified"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
              )
              val labelDetails =
                listOf(state.platformLabel, state.formatLabel)
                  .filter { it.isNotBlank() }
                  .joinToString(" • ")
              Text(
                text =
                  if (labelDetails.isNotBlank()) {
                    "QR terverifikasi • $labelDetails"
                  } else {
                    "QR berhasil dibuat & terverifikasi"
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = SuccessGreen,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        } else if (state.hasActiveQr) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = WarningAmberContainer,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().testTag("qr_status_warning"),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Warning,
                  contentDescription = null,
                  tint = WarningAmber,
                )
                Text(
                  text = "QR dengan logo gagal dipindai",
                  style = MaterialTheme.typography.titleMedium,
                  color = WarningAmber,
                  fontWeight = FontWeight.Bold,
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  state.verificationFailureMessage
                    ?: "Logo terlalu menutupi pola QR. Gunakan versi tanpa logo agar mudah dipindai.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnGoldContainer,
              )
              if (state.usedLogo) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                  onClick = { onToggleLogo(false) },
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("fallback_no_logo_button"),
                ) {
                  Text("Gunakan Versi Tanpa Logo", fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }

        // Printable-Style QR Preview Card: QR + Subject + Class + Date (NEVER URL or Exit Code)
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            val bitmap = state.previewBitmap
            if (bitmap != null) {
              Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Pratinjau QR Code SnipExam",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier =
                  Modifier.fillMaxWidth()
                    .widthIn(max = 270.dp)
                    .aspectRatio(1f)
                    .testTag("qr_preview_image"),
              )
            } else {
              CircularProgressIndicator(modifier = Modifier.padding(48.dp))
            }

            if (state.subject.isNotBlank() || state.className.isNotBlank()) {
              Spacer(modifier = Modifier.height(12.dp))
              HorizontalDivider(color = SoftGrayBorder)
              Spacer(modifier = Modifier.height(12.dp))
              if (state.subject.isNotBlank()) {
                Text(
                  text = state.subject,
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("result_subject_text"),
                )
              }
              if (state.className.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = state.className,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = RoyalBlue,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("result_class_text"),
                )
              }
              if (formattedDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = formattedDate,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }

        // Primary Actions: Save & Share
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val granted =
                  ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                  ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                  onSaveToGallery()
                } else {
                  legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
              } else {
                onSaveToGallery()
              }
            },
            enabled = state.isVerified && !state.isBusy,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("save_gallery_button"),
          ) {
            if (state.isBusy) {
              CircularProgressIndicator(
                color = PureWhite,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Memproses...",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            } else {
              Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (state.savedToGallery) "Simpan Ulang" else "Simpan QR",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          OutlinedButton(
            onClick = onShareQr,
            enabled = state.isVerified && !state.isBusy,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, RoyalBlue),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("share_qr_button"),
          ) {
            Icon(Icons.Filled.Share, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Bagikan QR",
              style = MaterialTheme.typography.labelLarge,
              color = RoyalBlue,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        state.savedFileName?.let { savedName ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = SoftGraySurface,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Tersimpan di Pictures/SnipExam QR/$savedName (termasuk label Mata Pelajaran & Kelas)",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        // Export & Logo Options Card
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (state.hasSavedLogo) {
              Column {
                Text(
                  text = "Logo di Tengah QR",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FilterChip(
                    selected = state.usedLogo,
                    onClick = { if (!state.usedLogo) onToggleLogo(true) },
                    label = { Text("Gunakan Logo") },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = RoyalBlue,
                      ),
                    modifier = Modifier.testTag("result_with_logo_chip"),
                  )
                  FilterChip(
                    selected = !state.usedLogo,
                    onClick = { if (state.usedLogo) onToggleLogo(false) },
                    label = { Text("Tanpa Logo") },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = RoyalBlue,
                      ),
                    modifier = Modifier.testTag("result_without_logo_chip"),
                  )
                }
              }
            }

            Column {
              Text(
                text = "Resolusi PNG Cetak (Minimal 2048 px)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2048, 3000, 4096).forEach { resPx ->
                  FilterChip(
                    selected = state.selectedResolutionPx == resPx,
                    onClick = { onSelectResolution(resPx) },
                    label = {
                      Text(if (resPx == 2048) "2048 px (Default)" else "$resPx px")
                    },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldContainer,
                        selectedLabelColor = OnGoldContainer,
                      ),
                    modifier = Modifier.testTag("resolution_chip_$resPx"),
                  )
                }
              }
            }
          }
        }

        TextButton(
          onClick = onCreateNewQr,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("create_new_qr_button"),
        ) {
          Icon(Icons.Filled.AddCircleOutline, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Buat QR Baru",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}
