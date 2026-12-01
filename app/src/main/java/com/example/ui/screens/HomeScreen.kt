package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.SavedLogoInfo
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueDark
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.SoftGrayBorder
import com.example.ui.theme.SoftGraySurface

@Composable
fun HomeScreen(
  savedLogoInfo: SavedLogoInfo?,
  historyCount: Int,
  onNavigateToCreateQr: () -> Unit,
  onNavigateToScanQr: () -> Unit,
  onNavigateToManageLogo: () -> Unit,
  onNavigateToHistory: () -> Unit,
) {
  val logoThumbnail =
    remember(savedLogoInfo?.filePath, savedLogoInfo?.updatedAtMillis) {
      savedLogoInfo?.let { BitmapFactory.decodeFile(it.filePath)?.asImageBitmap() }
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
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
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Compact Brand Header
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = PureWhite,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = RoyalBlueDark,
              modifier = Modifier.size(56.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_app_icon_foreground),
                contentDescription = "Logo SnipExam QR Generator",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.labelLarge,
                color = RoyalBlue,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = GoldContainer,
              ) {
                Text(
                  text = stringResource(R.string.app_slogan),
                  style = MaterialTheme.typography.labelSmall,
                  color = OnGoldContainer,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }
        }

        // 1. Primary Featured Action: Buat QR Ujian
        Card(
          onClick = onNavigateToCreateQr,
          shape = RoundedCornerShape(22.dp),
          colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
          modifier = Modifier.fillMaxWidth().testTag("menu_create_qr"),
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .background(
                  brush = Brush.linearGradient(colors = listOf(RoyalBlue, RoyalBlueDeep))
                )
                .padding(20.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = PureWhite.copy(alpha = 0.16f),
                modifier = Modifier.size(56.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = PureWhite,
                    modifier = Modifier.size(32.dp),
                  )
                }
              }

              Column(modifier = Modifier.weight(1f)) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = GoldAccent,
                ) {
                  Text(
                    text = "MENU UTAMA",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF1E293B),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = stringResource(R.string.menu_create_qr),
                  style = MaterialTheme.typography.titleLarge,
                  color = PureWhite,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "Input mapel, kelas, link & kode keluar",
                  style = MaterialTheme.typography.bodyMedium,
                  color = PureWhite.copy(alpha = 0.9f),
                )
              }

              Surface(
                shape = CircleShape,
                color = PureWhite.copy(alpha = 0.22f),
                modifier = Modifier.size(42.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Buka Buat QR Ujian",
                    tint = PureWhite,
                  )
                }
              }
            }
          }
        }

        // 2. Quick Classroom Action: Scan QR & Lihat Kode Keluar
        Card(
          onClick = onNavigateToScanQr,
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(1.5.dp, RoyalBlue.copy(alpha = 0.35f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth().testTag("menu_scan_qr"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = RoyalBlueContainer.copy(alpha = 0.75f),
              modifier = Modifier.size(52.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.QrCodeScanner,
                  contentDescription = null,
                  tint = RoyalBlue,
                  modifier = Modifier.size(28.dp),
                )
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.menu_scan_qr),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "Pindai QR untuk melihat info & kode keluar",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = null,
              tint = RoyalBlue,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        // 3 & 4. Compact 2-Column Utility Row: Kelola Logo & Riwayat QR
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CompactUtilityCard(
            title = stringResource(R.string.menu_manage_logo),
            subtitle = "Logo di tengah QR",
            icon = Icons.Filled.AddPhotoAlternate,
            badgeText = if (savedLogoInfo != null) "Tersimpan" else "Belum ada",
            badgeHighlighted = savedLogoInfo != null,
            thumbnail = logoThumbnail,
            testTag = "menu_manage_logo",
            onClick = onNavigateToManageLogo,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )

          CompactUtilityCard(
            title = "Riwayat QR",
            subtitle = "Lihat, unduh & bagikan QR",
            icon = Icons.Filled.History,
            badgeText = "$historyCount tercatat",
            badgeHighlighted = historyCount > 0,
            thumbnail = null,
            testTag = "menu_history",
            onClick = onNavigateToHistory,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }

        // Privacy Footer
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SoftGraySurface,
          border = BorderStroke(1.dp, SoftGrayBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = RoyalBlue,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "100% lokal di perangkat • Tanpa akun • Tanpa server",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CompactUtilityCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  badgeText: String,
  badgeHighlighted: Boolean,
  thumbnail: ImageBitmap?,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, SoftGrayBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(16.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = RoyalBlueContainer.copy(alpha = 0.65f),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (thumbnail != null) {
              Image(
                bitmap = thumbnail,
                contentDescription = "Logo tersimpan",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(6.dp)),
              )
            } else {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (badgeHighlighted) GoldContainer else SoftGraySurface,
          modifier = Modifier.weight(1f, fill = false),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color =
              if (badgeHighlighted) OnGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
