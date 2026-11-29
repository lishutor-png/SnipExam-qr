package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.CreateQrScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ManageLogoScreen
import com.example.ui.screens.QrResultScreen
import com.example.ui.screens.ScanQrScreen
import com.example.ui.screens.ScanResultScreen
import com.example.ui.screens.Snx1KeySetupScreen
import com.example.ui.viewmodel.SnipExamViewModel

object SnipExamRoutes {
  const val HOME = "home"
  const val CREATE_QR = "create_qr"
  const val QR_RESULT = "qr_result"
  const val SCAN_QR = "scan_qr"
  const val SCAN_RESULT = "scan_result"
  const val MANAGE_LOGO = "manage_logo"
  const val HISTORY = "history"
}

@Composable
fun SnipExamNavGraph(viewModel: SnipExamViewModel = viewModel()) {
  val setupState by viewModel.snx1SetupState.collectAsStateWithLifecycle()

  if (!setupState.isLoaded) {
    Box(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
    return
  }

  if (setupState.requiresSetupFlow) {
    Snx1KeySetupScreen(
      state = setupState,
      canDirectSaveDownloads = viewModel.canDirectSavePrivateKeyToDownloads,
      onGenerateKeys = viewModel::generateOneTimeSnx1KeyPair,
      onExportPrivateKeyToDownloads = viewModel::exportPrivateKeyToDownloads,
      onExportPrivateKeyToUri = viewModel::exportPrivateKeyToUri,
      onCompleteSetup = viewModel::completeSnx1Setup,
      onRequestResetKeys = viewModel::requestResetSnx1KeysInSetup,
      onDismissResetDialog = viewModel::dismissResetSnx1DialogInSetup,
      onConfirmResetAndRegenerate = viewModel::confirmResetAndRegenerateInSetup,
      onConsumeSnackbar = viewModel::consumeSetupSnackbar,
    )
    return
  }

  val navController = rememberNavController()

  val savedLogoInfo by viewModel.savedLogoInfo.collectAsStateWithLifecycle()
  val historyCount by viewModel.historyCount.collectAsStateWithLifecycle()
  val createState by viewModel.createState.collectAsStateWithLifecycle()
  val resultState by viewModel.resultState.collectAsStateWithLifecycle()
  val logoState by viewModel.logoState.collectAsStateWithLifecycle()
  val scanState by viewModel.scanState.collectAsStateWithLifecycle()
  val historyState by viewModel.historyState.collectAsStateWithLifecycle()

  NavHost(navController = navController, startDestination = SnipExamRoutes.HOME) {
    composable(SnipExamRoutes.HOME) {
      HomeScreen(
        savedLogoInfo = savedLogoInfo,
        historyCount = historyCount,
        onNavigateToCreateQr = { navController.navigate(SnipExamRoutes.CREATE_QR) },
        onNavigateToScanQr = {
          viewModel.clearScannedSession()
          navController.navigate(SnipExamRoutes.SCAN_QR)
        },
        onNavigateToManageLogo = { navController.navigate(SnipExamRoutes.MANAGE_LOGO) },
        onNavigateToHistory = { navController.navigate(SnipExamRoutes.HISTORY) },
      )
    }

    composable(SnipExamRoutes.CREATE_QR) {
      CreateQrScreen(
        state = createState,
        savedLogoInfo = savedLogoInfo,
        onNavigateBack = { navController.popBackStack() },
        onUrlChanged = viewModel::updateUrlInput,
        onExitCodeChanged = viewModel::updateExitCodeInput,
        onToggleExitCodeVisibility = viewModel::toggleExitCodeVisibility,
        onMinExitCodeLengthChanged = viewModel::setMinExitCodeLength,
        onToggleUseLogo = viewModel::setPreferUseLogo,
        onFormatModeChanged = viewModel::setQrFormatMode,
        onRequestResetSnx1Key = viewModel::requestResetSnx1KeysFromCreate,
        onDismissResetSnx1Dialog = viewModel::dismissResetSnx1DialogFromCreate,
        onConfirmResetSnx1Key = viewModel::confirmResetSnx1KeysFromCreate,
        onOpenManageLogo = { navController.navigate(SnipExamRoutes.MANAGE_LOGO) },
        onGenerateClick = {
          viewModel.generateQrCode(
            onGenerated = { navController.navigate(SnipExamRoutes.QR_RESULT) }
          )
        },
      )
    }

    composable(SnipExamRoutes.QR_RESULT) {
      QrResultScreen(
        state = resultState,
        onNavigateBack = { navController.popBackStack() },
        onToggleLogo = viewModel::toggleResultLogoUsage,
        onSelectResolution = viewModel::selectExportResolution,
        onSaveToGallery = viewModel::saveQrToGallery,
        onShareQr = viewModel::prepareShareQr,
        onCreateNewQr = {
          viewModel.startNewQrSession()
          navController.popBackStack(SnipExamRoutes.CREATE_QR, inclusive = false)
        },
        onConsumeShareEvent = viewModel::consumeShareEvent,
        onConsumeSnackbar = viewModel::consumeResultSnackbar,
      )
    }

    composable(SnipExamRoutes.MANAGE_LOGO) {
      ManageLogoScreen(
        state = logoState,
        onNavigateBack = { navController.popBackStack() },
        onLogoUriPicked = viewModel::onLogoPickedFromPicker,
        onConfirmSaveLogo = viewModel::savePendingLogo,
        onCancelPendingLogo = viewModel::cancelPendingLogoPreview,
        onRequestDeleteLogo = viewModel::requestDeleteLogo,
        onDismissDeleteDialog = viewModel::dismissDeleteLogoDialog,
        onConfirmDeleteLogo = viewModel::confirmDeleteLogo,
        onConsumeSnackbar = viewModel::consumeLogoSnackbar,
      )
    }

    composable(SnipExamRoutes.SCAN_QR) {
      ScanQrScreen(
        state = scanState,
        onNavigateBack = {
          viewModel.clearScannedSession()
          navController.popBackStack()
        },
        onQrRawDetected = viewModel::onQrScannedRaw,
        onScanGalleryImage = viewModel::onScanImageFromGallery,
        onScanValidExitCode = {
          navController.navigate(SnipExamRoutes.SCAN_RESULT)
        },
        onRetryScan = viewModel::retryScanning,
        onToggleTorch = viewModel::toggleTorch,
      )
    }

    composable(SnipExamRoutes.SCAN_RESULT) {
      val code = scanState.scannedExitCode.orEmpty()
      ScanResultScreen(
        exitCode = code,
        statusLabel = scanState.scanStatusLabel,
        onNavigateHome = {
          viewModel.clearScannedSession()
          navController.popBackStack(SnipExamRoutes.HOME, inclusive = false)
        },
        onScanAnother = {
          viewModel.retryScanning()
          navController.popBackStack(SnipExamRoutes.SCAN_QR, inclusive = false)
        },
      )
    }

    composable(SnipExamRoutes.HISTORY) {
      HistoryScreen(
        state = historyState,
        onNavigateBack = { navController.popBackStack() },
        onOpenPreview = viewModel::openHistoryImagePreview,
        onClosePreview = viewModel::closeHistoryImagePreview,
        onShareItem = viewModel::shareHistoryImage,
        onRequestDeleteItem = viewModel::requestDeleteHistoryItem,
        onDismissDeleteItem = viewModel::dismissDeleteHistoryItem,
        onConfirmDeleteItem = viewModel::confirmDeleteHistoryItem,
        onRequestClearAll = viewModel::requestClearAllHistory,
        onDismissClearAll = viewModel::dismissClearAllHistory,
        onConfirmClearAll = viewModel::confirmClearAllHistory,
        onConsumeShareEvent = viewModel::consumeHistoryShareEvent,
        onConsumeSnackbar = viewModel::consumeHistorySnackbar,
      )
    }
  }
}
