package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.SnipExamTopBar
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.ManageLogoUiState

@Composable
fun ManageLogoScreen(
  state: ManageLogoUiState,
  onNavigateBack: () -> Unit,
  onLogoUriPicked: (android.net.Uri) -> Unit,
  onConfirmSaveLogo: () -> Unit,
  onCancelPendingLogo: () -> Unit,
  onRequestDeleteLogo: () -> Unit,
  onDismissDeleteDialog: () -> Unit,
  onConfirmDeleteLogo: () -> Unit,
  onConsumeSnackbar: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      uri?.let { onLogoUriPicked(it) }
    }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onConsumeSnackbar()
    }
  }

  if (state.showDeleteConfirmDialog) {
    AlertDialog(
      onDismissRequest = onDismissDeleteDialog,
      title = { Text("Hapus Logo Tersimpan?") },
      text = {
        Text(
          "Logo akan dihapus dari penyimpanan lokal aplikasi. Anda tetap dapat membuat QR tanpa logo atau menambahkan logo baru kapan saja."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmDeleteLogo,
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_logo_button"),
        ) {
          Text("Hapus", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissDeleteDialog, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Batal")
        }
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SnipExamTopBar(title = "Kelola Logo", onNavigateBack = onNavigateBack)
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
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        when {
          // State 2: Pending preview before saving
          state.pendingPreviewBitmap != null -> {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = PureWhite,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "Pratinjau Logo Baru",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "Pastikan logo terlihat jelas sebelum disimpan ke aplikasi.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(18.dp))
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = PureWhite,
                  border = BorderStroke(1.dp, SoftGrayBorder),
                  modifier = Modifier.size(180.dp),
                ) {
                  Image(
                    bitmap = state.pendingPreviewBitmap.asImageBitmap(),
                    contentDescription = "Pratinjau logo sebelum disimpan",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                  )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                  onClick = onConfirmSaveLogo,
                  enabled = !state.isBusy,
                  shape = RoundedCornerShape(14.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("save_logo_button"),
                ) {
                  if (state.isBusy) {
                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp))
                  } else {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan Logo", fontWeight = FontWeight.Bold)
                  }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                  onClick = onCancelPendingLogo,
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cancel_logo_preview_button"),
                ) {
                  Icon(Icons.Filled.Close, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Batal")
                }
              }
            }
          }

          // State 3: Logo already saved locally
          state.savedLogo != null && state.savedLogoBitmap != null -> {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = SuccessGreenContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = SuccessGreen)
                Text(
                  text = "Logo tersimpan secara lokal dan otomatis siap digunakan saat membuat QR baru.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = SuccessGreen,
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(20.dp),
              color = PureWhite,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = SoftGraySurface,
                  border = BorderStroke(1.dp, SoftGrayBorder),
                  modifier = Modifier.size(190.dp),
                ) {
                  Image(
                    bitmap = state.savedLogoBitmap.asImageBitmap(),
                    contentDescription = "Logo sekolah yang tersimpan",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(18.dp),
                  )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                  text = "Resolusi tersimpan: ${state.savedLogo.width} × ${state.savedLogo.height} px",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                  onClick = {
                    photoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  enabled = !state.isBusy,
                  shape = RoundedCornerShape(14.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("replace_logo_button"),
                ) {
                  Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Ganti Logo", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                  onClick = onRequestDeleteLogo,
                  enabled = !state.isBusy,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("delete_logo_button"),
                ) {
                  Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Hapus Logo")
                }
              }
            }
          }

          // State 1: No logo saved yet -> simple illustration + Tambah Logo
          else -> {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = PureWhite,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Image(
                  painter = painterResource(id = R.drawable.img_empty_logo),
                  contentDescription = "Ilustrasi belum ada logo sekolah",
                  contentScale = ContentScale.Fit,
                  modifier =
                    Modifier.fillMaxWidth()
                      .widthIn(max = 260.dp)
                      .aspectRatio(4f / 3f)
                      .clip(RoundedCornerShape(14.dp)),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                  text = "Belum Ada Logo Tersimpan",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text =
                    "Tambahkan logo sekolah atau instansi (JPG, JPEG, PNG, atau WebP). Salinan logo akan disimpan aman di aplikasi agar tidak hilang meski file galeri dipindahkan.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(22.dp))
                Button(
                  onClick = {
                    photoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  enabled = !state.isBusy,
                  shape = RoundedCornerShape(16.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("add_logo_button"),
                ) {
                  if (state.isBusy) {
                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp))
                  } else {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                      text = "Tambah Logo",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
