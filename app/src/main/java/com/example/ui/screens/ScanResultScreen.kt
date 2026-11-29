package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
  exitCode: String,
  statusLabel: String,
  onNavigateHome: () -> Unit,
  onScanAnother: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var copiedRecently by remember { mutableStateOf(false) }

  BackHandler { onScanAnother() }

  LaunchedEffect(copiedRecently) {
    if (copiedRecently) {
      delay(2000)
      copiedRecently = false
    }
  }

  val codeFontSize =
    when {
      exitCode.length <= 6 -> 44.sp
      exitCode.length <= 8 -> 34.sp
      else -> 28.sp
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SnipExamTopBar(title = "Hasil Pemindaian", onNavigateBack = onNavigateHome)
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SuccessGreenContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier = Modifier.padding(12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = statusLabel.ifBlank { "QR SnipExam Valid" },
              style = MaterialTheme.typography.titleMedium,
              color = SuccessGreen,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
            )
          }
        }

        // Strict Exit-Code-Only Display Card (NO URL, NO full payload)
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = PureWhite,
          border = BorderStroke(2.dp, RoyalBlue.copy(alpha = 0.25f)),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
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

            Spacer(modifier = Modifier.height(18.dp))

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
                lineHeight = codeFontSize * 1.2f,
                letterSpacing = if (exitCode.length <= 6) 4.sp else 2.sp,
                color = RoyalBlue,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 22.dp)
                    .testTag("scanned_exit_code_text"),
              )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = SuccessGreen,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Button(
          onClick = {
            clipboardManager.setText(AnnotatedString(exitCode))
            copiedRecently = true
            scope.launch { snackbarHostState.showSnackbar("Kode keluar disalin ke clipboard") }
          },
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (copiedRecently) SuccessGreen else RoyalBlue,
              contentColor = PureWhite,
            ),
          modifier = Modifier.fillMaxWidth().height(58.dp).testTag("copy_exit_code_button"),
        ) {
          Icon(
            imageVector = if (copiedRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
            contentDescription = null,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = if (copiedRecently) "Kode Tersalin" else "Salin Kode",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        OutlinedButton(
          onClick = onScanAnother,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.5.dp, RoyalBlue),
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag("scan_another_qr_button"),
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
                "Link ujian disembunyikan dan kode keluar hasil pemindaian tidak disimpan ke riwayat.",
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
