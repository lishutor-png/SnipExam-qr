package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.window.Dialog
import com.example.data.local.QrHistoryEntity
import com.example.ui.components.SnipExamTopBar
import com.example.ui.components.launchQrImageShareSheet
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.HistoryItemUi
import com.example.ui.viewmodel.HistoryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
  state: HistoryUiState,
  onNavigateBack: () -> Unit,
  onOpenPreview: (QrHistoryEntity) -> Unit,
  onClosePreview: () -> Unit,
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
          "Catatan '${target.fileName}' akan dihapus dari riwayat aplikasi. File gambar di galeri (jika sudah disimpan) tidak akan ikut terhapus."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmDeleteItem,
          modifier = Modifier.testTag("confirm_delete_history_item"),
        ) {
          Text("Hapus", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissDeleteItem) { Text("Batal") }
      },
    )
  }

  if (state.showClearAllDialog) {
    AlertDialog(
      onDismissRequest = onDismissClearAll,
      title = { Text("Hapus Semua Riwayat?") },
      text = {
        Text(
          "Seluruh catatan pembuatan QR di aplikasi ini akan dihapus. File QR yang sudah disimpan ke galeri HP tidak ikut terhapus."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmClearAll,
          modifier = Modifier.testTag("confirm_clear_all_history"),
        ) {
          Text("Hapus Semua", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissClearAll) { Text("Batal") }
      },
    )
  }

  state.previewBitmap?.let { previewBmp ->
    Dialog(onDismissRequest = onClosePreview) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = PureWhite,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = state.previewTitle ?: "Gambar QR Tersimpan",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(14.dp))
          Image(
            bitmap = previewBmp.asImageBitmap(),
            contentDescription = "Pratinjau QR tersimpan",
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
          )
          Spacer(modifier = Modifier.height(16.dp))
          Button(
            onClick = onClosePreview,
            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Tutup")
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
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text =
              "Riwayat hanya mencatat mata pelajaran, kelas, waktu, nama file, platform ujian, dan lokasi gambar tanpa menyimpan link ujian atau kode keluar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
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
                  "Demi privasi, URL ujian dan kode keluar tidak disimpan di riwayat. QR yang sudah disimpan ke galeri dapat dibuka atau dibagikan kembali dari sini.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          items(items = state.items, key = { it.entity.id }) { item ->
            HistoryEntryCard(
              item = item,
              onOpenPreview = { onOpenPreview(item.entity) },
              onShare = { onShareItem(item.entity) },
              onDelete = { onRequestDeleteItem(item.entity) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryEntryCard(
  item: HistoryItemUi,
  onOpenPreview: () -> Unit,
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
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = entity.platformLabel,
            style = MaterialTheme.typography.labelSmall,
            color = RoyalBlue,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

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
        Spacer(modifier = Modifier.height(2.dp))
      }

      Text(
        text = entity.fileName,
        style =
          if (entity.subject.isNotBlank()) MaterialTheme.typography.bodyMedium
          else MaterialTheme.typography.titleMedium,
        fontWeight = if (entity.subject.isNotBlank()) FontWeight.Medium else FontWeight.Bold,
        color =
          if (entity.subject.isNotBlank()) MaterialTheme.colorScheme.onSurfaceVariant
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = formattedTime,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            if (item.isFileAvailable) SuccessGreenContainer else SoftGraySurface,
        ) {
          Text(
            text =
              when {
                item.isFileAvailable -> "Tersimpan di Galeri"
                entity.imageUri != null -> "File galeri tidak ditemukan"
                else -> entity.saveStatus
              },
            style = MaterialTheme.typography.labelSmall,
            color =
              if (item.isFileAvailable) SuccessGreen
              else MaterialTheme.colorScheme.onSurfaceVariant,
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

      if (item.isFileAvailable) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onOpenPreview,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Visibility,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Lihat Gambar")
          }
          OutlinedButton(
            onClick = onShare,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Bagikan")
          }
        }
      } else if (entity.imageUri != null) {
        Spacer(modifier = Modifier.height(8.dp))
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
            text = "Gambar telah dipindahkan atau dihapus dari galeri.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
