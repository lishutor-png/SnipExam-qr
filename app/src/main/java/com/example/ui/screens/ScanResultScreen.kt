package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.SnipExamTopBar
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ScanResultScreen(
  subject: String,
  className: String,
  examUrl: String?,
  exitCode: String,
  statusLabel: String,
  onNavigateHome: () -> Unit,
  onScanAnother: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var copiedCodeRecently by remember { mutableStateOf(false) }
  var copiedUrlRecently by remember { mutableStateOf(false) }

  BackHandler { onScanAnother() }

  LaunchedEffect(copiedCodeRecently) {
    if (copiedCodeRecently) {
      delay(2000)
      copiedCodeRecently = false
    }
  }

  LaunchedEffect(copiedUrlRecently) {
    if (copiedUrlRecently) {
      delay(2000)
      copiedUrlRecently = false
    }
  }

  val codeFontSize =
    when {
      exitCode.length <= 6 -> 40.sp
      exitCode.length <= 8 -> 32.sp
      exitCode.length <= 10 -> 26.sp
      else -> 21.sp
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SnipExamTopBar(title = "Informasi Ujian", onNavigateBack = onNavigateHome)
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
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SuccessGreenContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = SuccessGreen,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = statusLabel.ifBlank { "QR SnipExam Valid" },
              style = MaterialTheme.typography.titleMedium,
              color = SuccessGreen,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
            )
          }
        }

        // Identitas Ujian: Mata Pelajaran & Kelas
        if (subject.isNotBlank() || className.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Book, contentDescription = null, tint = RoyalBlue)
                Text(
                  text = "Identitas Ujian",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
              HorizontalDivider(color = SoftGrayBorder)
              if (subject.isNotBlank()) {
                Column {
                  Text(
                    text = "Mata Pelajaran",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = subject,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("scanned_subject_text"),
                  )
                }
              }
              if (className.isNotBlank()) {
                Column {
                  Text(
                    text = "Kelas",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = className,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = RoyalBlue,
                    modifier = Modifier.testTag("scanned_class_text"),
                  )
                }
              }
            }
          }
        }

        // Link Ujian (Hanya baca + Salin Link, TIDAK pernah otomatis dibuka)
        if (!examUrl.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, SoftGrayBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = RoyalBlue)
                Text(
                  text = "Link Ujian (Mode Darurat)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = SoftGraySurface,
                border = BorderStroke(1.dp, SoftGrayBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = examUrl,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.padding(12.dp).testTag("scanned_url_text"),
                )
              }

              OutlinedButton(
                onClick = {
                  clipboardManager.setText(AnnotatedString(examUrl))
                  copiedUrlRecently = true
                  scope.launch { snackbarHostState.showSnackbar("Link ujian disalin ke clipboard") }
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, if (copiedUrlRecently) SuccessGreen else RoyalBlue),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("copy_exam_url_button"),
              ) {
                Icon(
                  imageVector = if (copiedUrlRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                  contentDescription = null,
                  tint = if (copiedUrlRecently) SuccessGreen else RoyalBlue,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (copiedUrlRecently) "Link Tersalin" else "Salin Link",
                  color = if (copiedUrlRecently) SuccessGreen else RoyalBlue,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        // Kode Keluar Ujian + Tombol Salin Kode
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = PureWhite,
          border = BorderStroke(2.dp, RoyalBlue.copy(alpha = 0.25f)),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = GoldContainer,
            ) {
              Text(
                text = "KODE KELUAR UJIAN",
                style = MaterialTheme.typography.labelLarge,
                color = OnGoldContainer,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = SoftGraySurface,
              border = BorderStroke(1.dp, SoftGrayBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = exitCode,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = codeFontSize,
                lineHeight = codeFontSize * 1.25f,
                letterSpacing = if (exitCode.length <= 6) 4.sp else 2.sp,
                color = RoyalBlue,
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 20.dp)
                    .testTag("scanned_exit_code_text"),
              )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
              onClick = {
                clipboardManager.setText(AnnotatedString(exitCode))
                copiedCodeRecently = true
                scope.launch { snackbarHostState.showSnackbar("Kode keluar disalin ke clipboard") }
              },
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (copiedCodeRecently) SuccessGreen else RoyalBlue,
                  contentColor = PureWhite,
                ),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("copy_exit_code_button"),
            ) {
              Icon(
                imageVector = if (copiedCodeRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                contentDescription = null,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = if (copiedCodeRecently) "Kode Tersalin" else "Salin Kode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        OutlinedButton(
          onClick = onScanAnother,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.5.dp, RoyalBlue),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("scan_another_qr_button"),
        ) {
          Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = RoyalBlue)
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Scan QR Lain",
            style = MaterialTheme.typography.titleMedium,
            color = RoyalBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SoftGraySurface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "Informasi ujian diambil dari pencocokan SHA-256 lokal terenkripsi Android Keystore dan tidak membuka tautan secara otomatis.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    }
  }
}
