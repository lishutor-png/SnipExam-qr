package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.SavedLogoInfo
import com.example.domain.ExitCodeValidationResult
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.UrlValidationResult
import com.example.ui.components.SnipExamTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.CreateQrUiState
import com.example.ui.viewmodel.QrFormatMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateQrScreen(
  state: CreateQrUiState,
  savedLogoInfo: SavedLogoInfo?,
  onNavigateBack: () -> Unit,
  onUrlChanged: (String) -> Unit,
  onExitCodeChanged: (String) -> Unit,
  onToggleExitCodeVisibility: () -> Unit,
  onMinExitCodeLengthChanged: (Int) -> Unit,
  onToggleUseLogo: (Boolean) -> Unit,
  onFormatModeChanged: (QrFormatMode) -> Unit,
  onOpenSnx1KeyDialog: () -> Unit,
  onDismissSnx1KeyDialog: () -> Unit,
  onSaveSnx1Key: (keyId: String, pem: String) -> Unit,
  onOpenManageLogo: () -> Unit,
  onGenerateClick: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  val logoThumbnail =
    remember(savedLogoInfo?.filePath, savedLogoInfo?.updatedAtMillis) {
      savedLogoInfo?.let { BitmapFactory.decodeFile(it.filePath)?.asImageBitmap() }
    }

  val urlValidation = state.urlValidation
  val exitCodeValidation = state.exitCodeValidation
  val showUrlError = state.urlTouched && urlValidation is UrlValidationResult.Invalid
  val showCodeError =
    state.exitCodeTouched && exitCodeValidation is ExitCodeValidationResult.Invalid

  if (state.showSnx1KeyDialog) {
    Snx1PublicKeyDialog(
      initialKeyId = state.snx1KeyId,
      errorMessage = state.snx1KeyError,
      onDismiss = onDismissSnx1KeyDialog,
      onSave = onSaveSnx1Key,
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      SnipExamTopBar(title = "Buat QR Ujian", onNavigateBack = onNavigateBack)
    },
    bottomBar = {
      Surface(
        color = PureWhite,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, SoftGrayBorder),
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .imePadding()
              .padding(horizontal = 20.dp, vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (!state.canGenerate && !state.isGenerating) {
              val hint =
                if (state.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED && !state.snx1PublicKeyValid) {
                  "Atur Public Key RSA-3072 SnipExam Siswa terlebih dahulu untuk mode SNX1."
                } else {
                  "Isi link HTTPS dan kode keluar minimal ${state.minExitCodeLength} digit."
                }
              Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              onClick = onGenerateClick,
              enabled = state.canGenerate,
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = RoyalBlue,
                  contentColor = PureWhite,
                ),
              modifier = Modifier.fillMaxWidth().height(56.dp).testTag("generate_qr_button"),
            ) {
              if (state.isGenerating) {
                CircularProgressIndicator(
                  color = PureWhite,
                  strokeWidth = 2.5.dp,
                  modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("MEMBUAT & MEMVERIFIKASI...")
              } else {
                Icon(imageVector = Icons.Filled.QrCode2, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text =
                    if (state.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED) "GENERATE QR SNX1"
                    else "GENERATE QR CODE",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Format QR Card (SNX1 Encrypted vs Standard |EG|)
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Filled.Lock, contentDescription = null, tint = RoyalBlue)
              Text(
                text = "Format Keamanan QR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = state.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED,
                onClick = { onFormatModeChanged(QrFormatMode.SNX1_ENCRYPTED) },
                label = { Text("SNX1 Terenkripsi") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = RoyalBlue,
                  ),
                modifier = Modifier.testTag("format_snx1_chip"),
              )
              FilterChip(
                selected = state.qrFormatMode == QrFormatMode.STANDARD_EG,
                onClick = { onFormatModeChanged(QrFormatMode.STANDARD_EG) },
                label = { Text("Standar (|EG|)") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = RoyalBlue,
                  ),
                modifier = Modifier.testTag("format_standard_chip"),
              )
            }

            if (state.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED) {
              if (state.snx1PublicKeyValid) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = SuccessGreenContainer,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = "RSA-3072 Aktif • Key ID: ${state.snx1KeyId}",
                        style = MaterialTheme.typography.labelLarge,
                        color = SuccessGreen,
                      )
                    }
                    TextButton(
                      onClick = onOpenSnx1KeyDialog,
                      modifier = Modifier.testTag("edit_snx1_key_button"),
                    ) {
                      Text("Ubah")
                    }
                  }
                }
              } else {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = WarningAmberContainer,
                  border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = WarningAmber,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = "Public Key RSA-3072 SnipExam Siswa belum diatur",
                        style = MaterialTheme.typography.labelLarge,
                        color = OnGoldContainer,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                    Text(
                      text =
                        "Tempel Public Key RSA-3072 dan Key ID milik aplikasi SnipExam siswa agar QR terenkripsi SNX1 dapat dibaca oleh perangkat siswa.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = OnGoldContainer,
                    )
                    Button(
                      onClick = onOpenSnx1KeyDialog,
                      colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.testTag("configure_snx1_key_button"),
                    ) {
                      Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Atur Public Key SNX1")
                    }
                  }
                }
              }
            }
          }
        }

        // Section A: Link Ujian
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Link,
                  contentDescription = null,
                  tint = RoyalBlue,
                )
                Text(
                  text = "A. Link Ujian (HTTPS)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }

              if (urlValidation is UrlValidationResult.Valid) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = SuccessGreenContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.CheckCircle,
                      contentDescription = null,
                      tint = SuccessGreen,
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text = urlValidation.platform.label,
                      style = MaterialTheme.typography.labelSmall,
                      color = SuccessGreen,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              } else {
                TextButton(
                  onClick = {
                    clipboardManager.getText()?.text?.let { pasted ->
                      onUrlChanged(pasted.trim())
                    }
                  },
                  modifier = Modifier.testTag("paste_url_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Tempel")
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
              value = state.urlInput,
              onValueChange = onUrlChanged,
              label = { Text("URL Google Forms / Microsoft Forms") },
              placeholder = { Text("https://docs.google.com/forms/...") },
              singleLine = false,
              maxLines = 3,
              isError = showUrlError,
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = KeyboardType.Uri,
                  imeAction = ImeAction.Next,
                ),
              trailingIcon = {
                if (state.urlInput.isNotEmpty()) {
                  IconButton(
                    onClick = { onUrlChanged("") },
                    modifier = Modifier.size(48.dp).testTag("clear_url_button"),
                  ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Hapus link")
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("exam_url_input"),
            )

            if (state.urlTouched && urlValidation is UrlValidationResult.Invalid) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = urlValidation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("url_error_text"),
              )
            }
          }
        }

        // Section B: Kode Keluar Ujian
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Pin,
                  contentDescription = null,
                  tint = RoyalBlue,
                )
                Text(
                  text = "B. Kode Keluar Ujian",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }

              Surface(
                shape = RoundedCornerShape(8.dp),
                color =
                  if (exitCodeValidation is ExitCodeValidationResult.Valid) SuccessGreenContainer
                  else SoftGraySurface,
              ) {
                Text(
                  text = "${state.exitCodeInput.length} / min ${state.minExitCodeLength}",
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (exitCodeValidation is ExitCodeValidationResult.Valid) SuccessGreen
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
              value = state.exitCodeInput,
              onValueChange = onExitCodeChanged,
              label = { Text("Kode Keluar (Angka)") },
              placeholder = { Text("Contoh: 073925") },
              singleLine = true,
              isError = showCodeError,
              textStyle =
                if (state.showExitCode) {
                  LocalTextStyle.current.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 18.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold,
                  )
                } else {
                  LocalTextStyle.current
                },
              visualTransformation =
                if (state.showExitCode) VisualTransformation.None
                else PasswordVisualTransformation(),
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = KeyboardType.NumberPassword,
                  imeAction = ImeAction.Done,
                ),
              trailingIcon = {
                IconButton(
                  onClick = onToggleExitCodeVisibility,
                  modifier = Modifier.size(48.dp).testTag("toggle_exit_code_visibility"),
                ) {
                  Icon(
                    imageVector =
                      if (state.showExitCode) Icons.Filled.VisibilityOff
                      else Icons.Filled.Visibility,
                    contentDescription =
                      if (state.showExitCode) "Sembunyikan kode keluar"
                      else "Tampilkan kode keluar",
                  )
                }
              },
              supportingText = {
                Text("Angka nol di awal tetap dipertahankan (contoh: 0421).")
              },
              modifier = Modifier.fillMaxWidth().testTag("exit_code_input"),
            )

            if (state.exitCodeTouched && exitCodeValidation is ExitCodeValidationResult.Invalid) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = exitCodeValidation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("exit_code_error_text"),
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4, 6, 8).forEach { preset ->
                  FilterChip(
                    selected = state.minExitCodeLength == preset,
                    onClick = { onMinExitCodeLengthChanged(preset) },
                    label = { Text("Min $preset") },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = RoyalBlue,
                      ),
                    modifier = Modifier.testTag("min_length_chip_$preset"),
                  )
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    if (state.minExitCodeLength > MIN_EXIT_CODE_LENGTH) {
                      onMinExitCodeLengthChanged(state.minExitCodeLength - 1)
                    }
                  },
                  enabled = state.minExitCodeLength > MIN_EXIT_CODE_LENGTH,
                  modifier = Modifier.size(48.dp).testTag("decrease_min_length"),
                ) {
                  Icon(Icons.Filled.Remove, contentDescription = "Kurangi minimal digit")
                }
                Text(
                  text = "${state.minExitCodeLength}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                IconButton(
                  onClick = {
                    if (state.minExitCodeLength < 12) {
                      onMinExitCodeLengthChanged(state.minExitCodeLength + 1)
                    }
                  },
                  enabled = state.minExitCodeLength < 12,
                  modifier = Modifier.size(48.dp).testTag("increase_min_length"),
                ) {
                  Icon(Icons.Filled.Add, contentDescription = "Tambah minimal digit")
                }
              }
            }
          }
        }

        // Section C: Logo di Tengah QR
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SoftGraySurface,
              modifier = Modifier.size(46.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (logoThumbnail != null) {
                  Image(
                    bitmap = logoThumbnail,
                    contentDescription = "Logo tersimpan",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(6.dp)),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Filled.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Logo di Tengah QR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (savedLogoInfo != null) {
                    if (state.useLogoWhenAvailable) "Logo aktif di tengah QR"
                    else "QR polos tanpa logo"
                  } else {
                    "Belum ada logo tersimpan"
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (savedLogoInfo != null) {
              Switch(
                checked = state.useLogoWhenAvailable,
                onCheckedChange = onToggleUseLogo,
                modifier = Modifier.testTag("create_use_logo_switch"),
              )
            } else {
              OutlinedButton(
                onClick = onOpenManageLogo,
                modifier = Modifier.testTag("shortcut_manage_logo"),
              ) {
                Text("Tambah")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Snx1PublicKeyDialog(
  initialKeyId: String,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onSave: (keyId: String, pem: String) -> Unit,
) {
  var keyId by remember(initialKeyId) { mutableStateOf(initialKeyId) }
  var pemText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Konfigurasi Public Key SNX1") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            "Masukkan Key ID dan Public Key RSA-3072 (PEM) yang sama dengan aplikasi SnipExam siswa. Private key tidak pernah disimpan di aplikasi ini.",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
          value = keyId,
          onValueChange = { keyId = it },
          label = { Text("Key ID (contoh: snx-2026-k1)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("snx1_key_id_input"),
        )
        OutlinedTextField(
          value = pemText,
          onValueChange = { pemText = it },
          label = { Text("RSA-3072 Public Key (PEM / Base64)") },
          placeholder = { Text("-----BEGIN PUBLIC KEY-----\n...\n-----END PUBLIC KEY-----") },
          minLines = 4,
          maxLines = 6,
          modifier = Modifier.fillMaxWidth().testTag("snx1_pem_input"),
        )
        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(keyId, pemText) },
        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
        modifier = Modifier.testTag("save_snx1_key_button"),
      ) {
        Text("Simpan Kunci")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Batal") }
    },
  )
}
