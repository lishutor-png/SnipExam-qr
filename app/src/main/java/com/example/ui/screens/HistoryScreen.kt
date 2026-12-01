package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.local.QrHistoryEntity
import com.example.ui.components.SnipExamTopBar
import com.example.ui.components.launchQrImageShareSheet
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.HistoryItemUi
import com.example.ui.viewmodel.HistoryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
  state: HistoryUiState,
  onNavigateBack: () -> Unit,
  onOpenPreview: (QrHistoryEntity) -> Unit,
  onClosePreview: () -> Unit,
  onDownloadItem: (QrHistoryEntity) -> Unit,
  onShareItem: (QrHistoryEntity) -> Unit,
  onRequestDeleteItem: (QrHistoryEntity) -> Unit,
  onDismissDeleteItem: () -> Unit,
  onConfirmDeleteItem: () -> Unit,
  onRequestClearAll: () -> Unit,
  onDismissClearAll: () -> Unit,
  onConfirmClearAll: () -> Unit,
  onConsumeShareEvent: () -> Unit,
  onConsumeSnackbar: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  var pendingDownloadAfterPermission by remember { mutableStateOf<QrHistoryEntity?>(null) }

  val legacyWritePermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      val target = pendingDownloadAfterPermission
      pendingDownloadAfterPermission = null
      if (granted && target != null) {
        onDownloadItem(target)
      }
    }

  fun triggerDownload(entity: QrHistoryEntity) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      val granted =
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
      if (granted) {
        onDownloadItem(entity)
      } else {
        pendingDownloadAfterPermission = entity
        legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
      }
    } else {
      onDownloadItem(entity)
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

  state.pendingDeleteItem?.let { target ->
    AlertDialog(
      onDismissRequest = onDismissDeleteItem,
      title = { Text("Hapus Catatan Riwayat?") },
      text = {
        Text(
          "Catatan '${target.fileName}' dan arsip QR di aplikasi akan dihapus. File gambar yang sudah diunduh ke galeri HP tidak ikut terhapus."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmDeleteItem,
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_history_item"),
        ) {
          Text("Hapus", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissDeleteItem, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Batal")
        }
      },
    )
  }

  if (state.showClearAllDialog) {
    AlertDialog(
      onDismissRequest = onDismissClearAll,
      title = { Text("Hapus Semua Riwayat?") },
      text = {
        Text(
          "Seluruh daftar dan arsip QR di aplikasi ini akan dihapus. File QR yang sudah diunduh ke galeri HP tidak ikut terhapus."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmClearAll,
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_clear_all_history"),
        ) {
          Text("Hapus Semua", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissClearAll, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Batal")
        }
      },
    )
  }

  state.previewBitmap?.let { previewBmp ->
    val previewEntity = state.previewEntity
    Dialog(onDismissRequest = onClosePreview) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = PureWhite,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = state.previewTitle ?: "Gambar QR SnipExam",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (previewEntity != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = previewEntity.fileName,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Image(
              bitmap = previewBmp.asImageBitmap(),
              contentDescription = "Pratinjau QR tersimpan",
              contentScale = ContentScale.Fit,
              filterQuality = FilterQuality.None,
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 200.dp, max = 340.dp)
                  .padding(8.dp),
            )
          }
          if (previewEntity != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = { triggerDownload(previewEntity) },
                enabled = !state.isBusy,
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Unduh",
                  maxLines = 1,
                  softWrap = false,
                  fontWeight = FontWeight.Bold,
                )
              }
              OutlinedButton(
                onClick = { onShareItem(previewEntity) },
                enabled = !state.isBusy,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, RoyalBlue),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Icon(
                  Icons.Filled.Share,
                  contentDescription = null,
                  tint = RoyalBlue,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Bagikan",
                  color = RoyalBlue,
                  maxLines = 1,
                  softWrap = false,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          TextButton(
            onClick = onClosePreview,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Text("Tutup", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SnipExamTopBar(
        title = "Riwayat QR Dibuat",
        onNavigateBack = onNavigateBack,
        actions = {
          if (state.items.isNotEmpty()) {
            IconButton(
              onClick = onRequestClearAll,
              modifier = Modifier.size(48.dp).testTag("clear_all_history_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteSweep,
                contentDescription = "Hapus semua riwayat",
                tint = ErrorRed,
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (state.items.isEmpty()) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .widthIn(max = 460.dp)
              .padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = SoftGraySurface,
            modifier = Modifier.size(80.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(40.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = "Belum Ada Riwayat QR",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text =
              "QR yang Anda buat akan muncul di sini lengkap dengan gambar QR-nya agar bisa diperbesar, diunduh ke galeri, atau dibagikan ulang—tanpa menampilkan link ujian atau kode keluar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SoftGraySurface,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text =
                  "Ketuk gambar QR untuk memperbesar, atau gunakan tombol Unduh dan Bagikan. URL ujian dan kode keluar tetap dirahasiakan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          items(items = state.items, key = { it.entity.id }) { item ->
            HistoryEntryCard(
              item = item,
              isBusy = state.isBusy,
              onOpenPreview = { onOpenPreview(item.entity) },
              onDownload = { triggerDownload(item.entity) },
              onShare = { onShareItem(item.entity) },
              onDelete = { onRequestDeleteItem(item.entity) },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryEntryCard(
  item: HistoryItemUi,
  isBusy: Boolean,
  onOpenPreview: () -> Unit,
  onDownload: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val entity = item.entity
  val formattedTime =
    remember(entity.createdAtMillis) {
      SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag("id-ID"))
        .format(Date(entity.createdAtMillis))
    }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, SoftGrayBorder),
    modifier = Modifier.fillMaxWidth().testTag("history_item_${entity.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = RoyalBlueContainer,
          modifier = Modifier.weight(1f, fill = false),
        ) {
          Text(
            text = entity.platformLabel,
            style = MaterialTheme.typography.labelSmall,
            color = RoyalBlue,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        Spacer(modifier = Modifier.width(8.dp))

        IconButton(
          onClick = onDelete,
          modifier = Modifier.size(48.dp).testTag("delete_history_${entity.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Hapus riwayat",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
      ) {
        // Left: Crisp QR Code Thumbnail + Zoom cue
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.width(96.dp),
        ) {
          val thumb = item.thumbnailBitmap
          if (thumb != null && item.canViewOrExport) {
            Surface(
              onClick = onOpenPreview,
              shape = RoundedCornerShape(12.dp),
              color = PureWhite,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.size(96.dp).testTag("history_qr_thumb_${entity.id}"),
            ) {
              Box(modifier = Modifier.fillMaxSize()) {
                Image(
                  bitmap = thumb.asImageBitmap(),
                  contentDescription = "QR ${entity.subject.ifBlank { entity.fileName }}",
                  contentScale = ContentScale.Fit,
                  filterQuality = FilterQuality.None,
                  modifier = Modifier.fillMaxSize().padding(4.dp),
                )
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.ZoomIn,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "Perbesar",
                style = MaterialTheme.typography.labelSmall,
                color = RoyalBlue,
                fontWeight = FontWeight.SemiBold,
              )
            }
          } else {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SoftGraySurface,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.size(96.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.QrCode2,
                  contentDescription = "Gambar QR tidak tersedia",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(40.dp),
                )
              }
            }
          }
        }

        // Right: Safe Exam Metadata
        Column(modifier = Modifier.weight(1f)) {
          if (entity.subject.isNotBlank() || entity.className.isNotBlank()) {
            val headerLine =
              listOf(entity.subject, entity.className).filter { it.isNotBlank() }.joinToString(" • ")
            Text(
              text = headerLine,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
          }

          Text(
            text = entity.fileName,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = formattedTime,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color =
                when {
                  item.isFileAvailable -> SuccessGreenContainer
                  item.isArchiveAvailable -> RoyalBlueContainer
                  else -> SoftGraySurface
                },
            ) {
              Text(
                text =
                  when {
                    item.isFileAvailable -> "Tersimpan di Galeri"
                    item.isArchiveAvailable -> "Siap Diunduh"
                    entity.imageUri != null -> "File galeri dipindahkan"
                    else -> entity.saveStatus
                  },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color =
                  when {
                    item.isFileAvailable -> SuccessGreen
                    item.isArchiveAvailable -> RoyalBlue
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }

            Surface(
              shape = RoundedCornerShape(8.dp),
              color = SoftGraySurface,
            ) {
              Text(
                text = "${entity.resolutionPx} px" + if (entity.usedLogo) " • Logo" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      if (item.canViewOrExport) {
        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (item.isFileAvailable) {
            OutlinedButton(
              onClick = onDownload,
              enabled = !isBusy,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, RoyalBlue),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("download_history_${entity.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Unduh Ulang",
                color = RoyalBlue,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.Bold,
              )
            }
          } else {
            Button(
              onClick = onDownload,
              enabled = !isBusy,
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("download_history_${entity.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Unduh",
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          OutlinedButton(
            onClick = onShare,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, RoyalBlue),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("share_history_${entity.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = null,
              tint = RoyalBlue,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Bagikan",
              color = RoyalBlue,
              maxLines = 1,
              softWrap = false,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      } else {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Gambar QR dari riwayat lama ini tidak ditemukan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
