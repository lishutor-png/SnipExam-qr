package com.example.ui.screens

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.SavedLogoInfo
import com.example.domain.ExitCodeValidationResult
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.TextFieldValidationResult
import com.example.domain.UrlValidationResult
import com.example.ui.components.SnipExamTopBar
import com.example.ui.theme.ErrorRed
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
  onSubjectChanged: (String) -> Unit,
  onClassChanged: (String) -> Unit,
  onUrlChanged: (String) -> Unit,
  onExitCodeChanged: (String) -> Unit,
  onToggleExitCodeVisibility: () -> Unit,
  onMinExitCodeLengthChanged: (Int) -> Unit,
  onToggleUseLogo: (Boolean) -> Unit,
  onFormatModeChanged: (QrFormatMode) -> Unit,
  onOpenManageLogo: () -> Unit,
  onGenerateClick: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  val logoThumbnail =
    remember(savedLogoInfo?.filePath, savedLogoInfo?.updatedAtMillis) {
      savedLogoInfo?.let { BitmapFactory.decodeFile(it.filePath)?.asImageBitmap() }
    }

  val subjectValidation = state.subjectValidation
  val classValidation = state.classValidation
  val urlValidation = state.urlValidation
  val exitCodeValidation = state.exitCodeValidation

  val showSubjectError =
    state.subjectTouched && subjectValidation is TextFieldValidationResult.Invalid
  val showClassError =
    state.classTouched && classValidation is TextFieldValidationResult.Invalid
  val showUrlError = state.urlTouched && urlValidation is UrlValidationResult.Invalid
  val showCodeError =
    state.exitCodeTouched && exitCodeValidation is ExitCodeValidationResult.Invalid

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
              Text(
                text =
                  "Lengkapi Mata Pelajaran, Kelas, link HTTPS, dan kode keluar minimal ${state.minExitCodeLength} digit.",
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
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("generate_qr_button"),
            ) {
              if (state.isGenerating) {
                CircularProgressIndicator(
                  color = PureWhite,
                  strokeWidth = 2.5.dp,
                  modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = "MEMBUAT & MEMVERIFIKASI...",
                  textAlign = TextAlign.Center,
                  fontWeight = FontWeight.Bold,
                )
              } else {
                Icon(imageVector = Icons.Filled.QrCode2, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text =
                    if (state.qrFormatMode == QrFormatMode.S1_ECDH) "GENERATE QR S1"
                    else "GENERATE QR CODE",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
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
        state.generationError?.let { err ->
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

        // Format Keamanan QR Card (Otomatis S1 ECDH Key ID A1)
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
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
                selected = state.qrFormatMode == QrFormatMode.S1_ECDH,
                onClick = { onFormatModeChanged(QrFormatMode.S1_ECDH) },
                label = { Text("S1 ECDH (Key ID: ${state.s1KeyId})") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = RoyalBlue,
                  ),
                modifier = Modifier.testTag("format_s1_chip"),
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

            if (state.qrFormatMode == QrFormatMode.S1_ECDH) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (state.s1ContractVerified) SuccessGreenContainer
                  else WarningAmberContainer,
                border =
                  if (state.s1ContractVerified) null
                  else BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (state.s1ContractVerified) Icons.Filled.CheckCircle
                      else Icons.Filled.Info,
                    contentDescription = null,
                    tint = if (state.s1ContractVerified) SuccessGreen else OnGoldContainer,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text =
                      if (state.s1ContractVerified) {
                        "ECDH P-256 + HKDF-SHA256 + AES-256-GCM aktif otomatis (Key ID: ${state.s1KeyId})."
                      } else {
                        "Public Key A1 (ECDH P-256 + HKDF-SHA256 + AES-256-GCM) aktif otomatis. Parameter S1 (info SNIPEXAM-S1-AES256GCM|A1 & AAD 4 segmen tanpa nonce) sudah diselaraskan; pastikan uji pindai langsung di SnipExam siswa."
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.s1ContractVerified) SuccessGreen else OnGoldContainer,
                  )
                }
              }
            }
          }
        }

        // Identitas Ujian: 1. Mata Pelajaran & 2. Kelas
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Filled.Book, contentDescription = null, tint = RoyalBlue)
              Text(
                text = "1. Mata Pelajaran & 2. Kelas",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            OutlinedTextField(
              value = state.subjectInput,
              onValueChange = onSubjectChanged,
              label = { Text("Mata Pelajaran") },
              placeholder = { Text("Contoh: Matematika Wajib") },
              singleLine = true,
              isError = showSubjectError,
              keyboardOptions =
                KeyboardOptions(
                  capitalization = KeyboardCapitalization.Words,
                  imeAction = ImeAction.Next,
                ),
              trailingIcon = {
                if (state.subjectInput.isNotEmpty()) {
                  IconButton(
                    onClick = { onSubjectChanged("") },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Hapus mata pelajaran")
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("subject_input"),
            )

            if (showSubjectError && subjectValidation is TextFieldValidationResult.Invalid) {
              Text(
                text = subjectValidation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }

            OutlinedTextField(
              value = state.classInput,
              onValueChange = onClassChanged,
              label = { Text("Kelas") },
              placeholder = { Text("Contoh: XI IPA 2") },
              leadingIcon = {
                Icon(Icons.Filled.Groups, contentDescription = null)
              },
              singleLine = true,
              isError = showClassError,
              keyboardOptions =
                KeyboardOptions(
                  capitalization = KeyboardCapitalization.Characters,
                  imeAction = ImeAction.Next,
                ),
              trailingIcon = {
                if (state.classInput.isNotEmpty()) {
                  IconButton(
                    onClick = { onClassChanged("") },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Hapus kelas")
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("class_input"),
            )

            if (showClassError && classValidation is TextFieldValidationResult.Invalid) {
              Text(
                text = classValidation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }

        // 3. URL Ujian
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
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Link,
                  contentDescription = null,
                  tint = RoyalBlue,
                )
                Text(
                  text = "3. URL Ujian (HTTPS)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }

              Spacer(modifier = Modifier.width(8.dp))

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
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("paste_url_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Tempel", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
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

            if (showUrlError && urlValidation is UrlValidationResult.Invalid) {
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

        // 4. Kode Keluar Ujian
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
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Pin,
                  contentDescription = null,
                  tint = RoyalBlue,
                )
                Text(
                  text = "4. Kode Keluar Ujian",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }

              Spacer(modifier = Modifier.width(8.dp))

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

            if (showCodeError && exitCodeValidation is ExitCodeValidationResult.Invalid) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = exitCodeValidation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("exit_code_error_text"),
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(4, 6, 8).forEach { preset ->
                FilterChip(
                  selected = state.minExitCodeLength == preset,
                  onClick = { onMinExitCodeLengthChanged(preset) },
                  label = { Text("Min $preset digit") },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = RoyalBlue,
                    ),
                  modifier = Modifier.testTag("min_length_chip_$preset"),
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Atur minimal digit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
              )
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
                  modifier = Modifier.padding(horizontal = 6.dp),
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

        // Logo di Tengah QR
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("shortcut_manage_logo"),
              ) {
                Text("Tambah", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }
    }
  }
}
