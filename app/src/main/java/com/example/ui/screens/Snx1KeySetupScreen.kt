package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.KeyExportRepository
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.Snx1SetupUiState

@Composable
fun Snx1KeySetupScreen(
  state: Snx1SetupUiState,
  canDirectSaveDownloads: Boolean,
  onGenerateKeys: () -> Unit,
  onExportPrivateKeyToDownloads: () -> Unit,
  onExportPrivateKeyToUri: (Uri) -> Unit,
  onCompleteSetup: () -> Unit,
  onRequestResetKeys: () -> Unit,
  onDismissResetDialog: () -> Unit,
  onConfirmResetAndRegenerate: () -> Unit,
  onConsumeSnackbar: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  var showUnexportedWarningDialog by remember { mutableStateOf(false) }

  val createPemLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/x-pem-file")
    ) { uri ->
      uri?.let(onExportPrivateKeyToUri)
    }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onConsumeSnackbar()
    }
  }

  if (state.showResetConfirmDialog) {
    AlertDialog(
      onDismissRequest = onDismissResetDialog,
      title = { Text("Buat Pasangan Kunci Baru?") },
      text = {
        Text(
          "Kunci SNX1 sebelumnya tidak ditemukan atau akan diganti. Jika Anda membuat pasangan kunci RSA-3072 baru, seluruh QR SNX1 lama tidak dapat didekripsi oleh pasangan kunci baru ini dan file Private Key baru harus dipindahkan lagi ke proyek SnipExam siswa."
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmResetAndRegenerate,
          modifier = Modifier.testTag("confirm_reset_snx1_keys"),
        ) {
          Text("Buat Pasangan Baru", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissResetDialog) { Text("Batal") }
      },
    )
  }

  if (showUnexportedWarningDialog) {
    AlertDialog(
      onDismissRequest = { showUnexportedWarningDialog = false },
      title = { Text("Private Key Belum Diekspor") },
      text = {
        Text(
          "Aplikasi SnipExam siswa membutuhkan file Private Key (.pem) ini untuk membaca QR SNX1. Setelah Anda melanjutkan, Private Key tidak disimpan permanen di aplikasi QR Generator. Yakin ingin melanjutkan tanpa ekspor?"
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showUnexportedWarningDialog = false
            onCompleteSetup()
          },
          modifier = Modifier.testTag("confirm_skip_export_button"),
        ) {
          Text("Lanjutkan", color = ErrorRed, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showUnexportedWarningDialog = false }) { Text("Kembali & Ekspor") }
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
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
            .widthIn(max = 600.dp)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Hero Header Card
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = Color.Transparent,
          shadowElevation = 4.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(RoyalBlue, RoyalBlueDeep)))
                .padding(22.dp)
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = PureWhite.copy(alpha = 0.16f),
                  modifier = Modifier.size(52.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Filled.Security,
                      contentDescription = null,
                      tint = GoldAccent,
                      modifier = Modifier.size(30.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = GoldAccent,
                  ) {
                    Text(
                      text = "PENGATURAN SATU KALI",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF0F172A),
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Pengaturan Kunci SNX1",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              Text(
                text =
                  "Cukup dilakukan satu kali agar QR ujian terenkripsi otomatis tanpa perlu mengisi kunci secara manual.",
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite.copy(alpha = 0.92f),
              )

              Surface(
                shape = RoundedCornerShape(10.dp),
                color = PureWhite.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.25f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Key ID Tetap:",
                    style = MaterialTheme.typography.labelLarge,
                    color = PureWhite.copy(alpha = 0.9f),
                  )
                  Text(
                    text = state.keyId,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = GoldAccent,
                    modifier = Modifier.testTag("setup_key_id_text"),
                  )
                }
              }
            }
          }
        }

        state.setupError?.let { err ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = WarningAmberContainer,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = err,
              style = MaterialTheme.typography.bodyMedium,
              color = ErrorRed,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        if (state.isMissingKeyRecovery && state.pendingPrivateKeyPem == null) {
          // Missing Key Recovery Warning (never silently auto-generates)
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = WarningAmberContainer,
            border = BorderStroke(1.5.dp, WarningAmber.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("missing_key_warning_card"),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Warning,
                  contentDescription = null,
                  tint = WarningAmber,
                )
                Text(
                  text = "Public Key SNX1 Tidak Ditemukan",
                  style = MaterialTheme.typography.titleMedium,
                  color = OnGoldContainer,
                  fontWeight = FontWeight.Bold,
                )
              }
              Text(
                text =
                  "Kunci publik SNX1 sebelumnya hilang atau tidak valid. Demi menjaga kecocokan dengan aplikasi SnipExam siswa, aplikasi tidak membuat kunci baru secara diam-diam. Membuat pasangan kunci baru akan membuat QR SNX1 lama tidak dapat didekripsi oleh pasangan kunci baru.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnGoldContainer,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Button(
                onClick = onRequestResetKeys,
                enabled = !state.isGeneratingKeys,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("recover_snx1_key_button"),
              ) {
                if (state.isGeneratingKeys) {
                  CircularProgressIndicator(
                    color = PureWhite,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Text("Membuat RSA-3072...")
                } else {
                  Icon(Icons.Filled.Refresh, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Siapkan Pasangan Kunci Baru", fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        } else if (!state.hasPublicKey || state.pendingPrivateKeyPem == null) {
          // Step 1: Initial One-Time Setup Card
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Langkah Pengaturan Awal",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              SetupBulletItem("1", "Membuat satu pasangan kunci RSA-3072 asli secara lokal di perangkat ini.")
              SetupBulletItem("2", "Menyimpan Public Key (X.509 PEM) untuk generator QR secara otomatis.")
              SetupBulletItem(
                "3",
                "Mengekspor Private Key (PKCS#8 PEM) satu kali agar dapat dipindahkan ke proyek SnipExam siswa.",
              )

              Spacer(modifier = Modifier.height(4.dp))

              Button(
                onClick = onGenerateKeys,
                enabled = !state.isGeneratingKeys,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth().height(58.dp).testTag("setup_snx1_button"),
              ) {
                if (state.isGeneratingKeys) {
                  CircularProgressIndicator(
                    color = PureWhite,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Text(
                    text = "MEMBUAT KUNCI RSA-3072...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                } else {
                  Icon(imageVector = Icons.Filled.Key, contentDescription = null)
                  Spacer(modifier = Modifier.width(10.dp))
                  Text(
                    text = "Siapkan Kunci SNX1",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        } else {
          // Step 2: KeyPair Generated -> Export Private Key (.pem) -> Finish Setup
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = SuccessGreenContainer,
            modifier = Modifier.fillMaxWidth().testTag("snx1_keys_generated_banner"),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(28.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Pasangan Kunci RSA-3072 Berhasil Dibuat",
                  style = MaterialTheme.typography.titleMedium,
                  color = SuccessGreen,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "Public Key (X.509 PEM) untuk Key ID ${state.keyId} telah tersimpan otomatis.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = SuccessGreen,
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = WarningAmberContainer,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Lock,
                  contentDescription = null,
                  tint = OnGoldContainer,
                )
                Text(
                  text = "Simpan File Private Key Secara Aman",
                  style = MaterialTheme.typography.titleMedium,
                  color = OnGoldContainer,
                  fontWeight = FontWeight.Bold,
                )
              }
              Text(
                text =
                  "Ekspor file Private Key (PKCS#8 PEM) di bawah ini untuk dipindahkan ke proyek SnipExam siswa. Simpan file tersebut di lokasi aman dan jangan bagikan ke siswa. Private Key hanya disiapkan untuk proses pemindahan ini dan tidak disimpan permanen oleh QR Generator.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnGoldContainer,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Ekspor Private Key (PKCS#8 PEM)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )

              if (canDirectSaveDownloads) {
                Button(
                  onClick = onExportPrivateKeyToDownloads,
                  enabled = !state.isExportingKey,
                  shape = RoundedCornerShape(16.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
                  modifier =
                    Modifier.fillMaxWidth().height(54.dp).testTag("export_private_key_downloads_button"),
                ) {
                  Icon(Icons.Filled.Download, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text =
                      if (state.hasExportedPrivateKey) "Ekspor Ulang ke Download"
                      else "Ekspor Private Key (.pem)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                }

                OutlinedButton(
                  onClick = {
                    createPemLauncher.launch(KeyExportRepository.DEFAULT_PRIVATE_KEY_FILE_NAME)
                  },
                  enabled = !state.isExportingKey,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.5.dp, RoyalBlue),
                  modifier =
                    Modifier.fillMaxWidth().height(50.dp).testTag("export_private_key_pick_folder_button"),
                ) {
                  Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = RoyalBlue)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "Pilih Lokasi Folder Lain (.pem)",
                    color = RoyalBlue,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              } else {
                Button(
                  onClick = {
                    createPemLauncher.launch(KeyExportRepository.DEFAULT_PRIVATE_KEY_FILE_NAME)
                  },
                  enabled = !state.isExportingKey,
                  shape = RoundedCornerShape(16.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
                  modifier =
                    Modifier.fillMaxWidth().height(54.dp).testTag("export_private_key_pick_folder_button"),
                ) {
                  Icon(Icons.Filled.Download, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text =
                      if (state.hasExportedPrivateKey) "Ekspor Ulang Private Key (.pem)"
                      else "Ekspor Private Key (.pem)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              state.exportedFileLocation?.let { loc ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = SuccessGreenContainer,
                  modifier = Modifier.fillMaxWidth().testTag("exported_key_location_card"),
                ) {
                  Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                      text = "Private Key berhasil diekspor",
                      style = MaterialTheme.typography.labelLarge,
                      color = SuccessGreen,
                      fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = "Lokasi file: $loc",
                      style = MaterialTheme.typography.bodyMedium,
                      color = SuccessGreen,
                    )
                  }
                }
              }
            }
          }

          Button(
            onClick = {
              if (state.hasExportedPrivateKey) {
                onCompleteSetup()
              } else {
                showUnexportedWarningDialog = true
              }
            },
            shape = RoundedCornerShape(16.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (state.hasExportedPrivateKey) SuccessGreen else GoldContainer,
                contentColor = if (state.hasExportedPrivateKey) PureWhite else OnGoldContainer,
              ),
            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("finish_snx1_setup_button"),
          ) {
            Text(
              text = "Selesai & Mulai Gunakan Aplikasi",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SoftGraySurface,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              "Seluruh proses kriptografi RSA-3072 berjalan 100% lokal di perangkat tanpa mengirim kunci ke server atau mencatatnya di log maupun riwayat.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SetupBulletItem(step: String, text: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      modifier = Modifier.size(26.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = step,
          style = MaterialTheme.typography.labelLarge,
          color = RoyalBlue,
          fontWeight = FontWeight.Bold,
        )
      }
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
  }
}
