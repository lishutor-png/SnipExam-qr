package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.QrHistoryEntity
import com.example.data.local.SnxScanRecord
import com.example.data.repository.KeyExportRepository
import com.example.data.repository.LogoStorageRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.QrExportRepository
import com.example.data.repository.QrHistoryRepository
import com.example.data.repository.SavedLogoInfo
import com.example.data.security.ExitCodeKeystoreCipher
import com.example.domain.ExitCodeValidationResult
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.QrScanParseResult
import com.example.domain.SnipExamPayload
import com.example.domain.Snx1CryptoEngine
import com.example.domain.UrlValidationResult
import com.example.qr.QrCodeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.interfaces.RSAPublicKey

enum class QrFormatMode {
  SNX1_ENCRYPTED,
  STANDARD_EG,
}

data class Snx1SetupUiState(
  val isLoaded: Boolean = false,
  val isSetupCompleted: Boolean = false,
  val hasPublicKey: Boolean = false,
  val isMissingKeyRecovery: Boolean = false,
  val keyId: String = Snx1CryptoEngine.DEFAULT_KEY_ID,
  val isGeneratingKeys: Boolean = false,
  val isExportingKey: Boolean = false,
  val pendingPrivateKeyPem: String? = null,
  val hasExportedPrivateKey: Boolean = false,
  val exportedFileLocation: String? = null,
  val setupError: String? = null,
  val showResetConfirmDialog: Boolean = false,
  val snackbarMessage: String? = null,
) {
  val requiresSetupFlow: Boolean
    get() = isLoaded && (!isSetupCompleted || !hasPublicKey || pendingPrivateKeyPem != null)
}

data class CreateQrUiState(
  val urlInput: String = "",
  val exitCodeInput: String = "",
  val showExitCode: Boolean = false,
  val minExitCodeLength: Int = MIN_EXIT_CODE_LENGTH,
  val useLogoWhenAvailable: Boolean = true,
  val qrFormatMode: QrFormatMode = QrFormatMode.SNX1_ENCRYPTED,
  val snx1KeyId: String = Snx1CryptoEngine.DEFAULT_KEY_ID,
  val snx1PublicKeyValid: Boolean = false,
  val snx1KeyError: String? = null,
  val showResetConfirmDialog: Boolean = false,
  val urlTouched: Boolean = false,
  val exitCodeTouched: Boolean = false,
  val isGenerating: Boolean = false,
) {
  val urlValidation: UrlValidationResult = SnipExamPayload.validateExamUrl(urlInput)
  val exitCodeValidation: ExitCodeValidationResult =
    SnipExamPayload.validateExitCode(exitCodeInput, minExitCodeLength)
  val isFormatReady: Boolean =
    qrFormatMode == QrFormatMode.STANDARD_EG || (snx1PublicKeyValid && snx1KeyId.isNotBlank())
  val canGenerate: Boolean =
    !isGenerating &&
      isFormatReady &&
      urlValidation is UrlValidationResult.Valid &&
      exitCodeValidation is ExitCodeValidationResult.Valid
}

data class QrResultUiState(
  val hasActiveQr: Boolean = false,
  val previewBitmap: Bitmap? = null,
  val isVerified: Boolean = false,
  val usedLogo: Boolean = false,
  val hasSavedLogo: Boolean = false,
  val verificationFailureMessage: String? = null,
  val platformLabel: String = "",
  val formatLabel: String = "",
  val selectedResolutionPx: Int = 2048,
  val savedFileName: String? = null,
  val savedToGallery: Boolean = false,
  val isBusy: Boolean = false,
  val shareUriEvent: Uri? = null,
  val snackbarMessage: String? = null,
)

data class ManageLogoUiState(
  val savedLogo: SavedLogoInfo? = null,
  val savedLogoBitmap: Bitmap? = null,
  val pendingPreviewBitmap: Bitmap? = null,
  val isBusy: Boolean = false,
  val showDeleteConfirmDialog: Boolean = false,
  val snackbarMessage: String? = null,
)

data class ScanQrUiState(
  val scannedExitCode: String? = null,
  val scanStatusLabel: String = "",
  val scanErrorMessage: String? = null,
  val isPaused: Boolean = false,
  val torchEnabled: Boolean = false,
  val isDecodingGalleryImage: Boolean = false,
)

data class HistoryItemUi(
  val entity: QrHistoryEntity,
  val isFileAvailable: Boolean,
)

data class HistoryUiState(
  val items: List<HistoryItemUi> = emptyList(),
  val pendingDeleteItem: QrHistoryEntity? = null,
  val showClearAllDialog: Boolean = false,
  val previewBitmap: Bitmap? = null,
  val previewTitle: String? = null,
  val shareUriEvent: Uri? = null,
  val snackbarMessage: String? = null,
)

class SnipExamViewModel(application: Application) : AndroidViewModel(application) {

  private val preferencesRepository = PreferencesRepository(application)
  private val logoRepository = LogoStorageRepository(application)
  private val exportRepository = QrExportRepository(application, preferencesRepository)
  private val keyExportRepository = KeyExportRepository(application)
  private val historyRepository = QrHistoryRepository(AppDatabase.getInstance(application))

  val savedLogoInfo: StateFlow<SavedLogoInfo?> = logoRepository.logoInfo

  val historyCount: StateFlow<Int> =
    historyRepository.historyCount.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0,
    )

  private val _snx1SetupState = MutableStateFlow(Snx1SetupUiState())
  val snx1SetupState: StateFlow<Snx1SetupUiState> = _snx1SetupState.asStateFlow()

  private val _createState = MutableStateFlow(CreateQrUiState())
  val createState: StateFlow<CreateQrUiState> = _createState.asStateFlow()

  private val _resultState = MutableStateFlow(QrResultUiState())
  val resultState: StateFlow<QrResultUiState> = _resultState.asStateFlow()

  private val _logoState = MutableStateFlow(ManageLogoUiState())
  val logoState: StateFlow<ManageLogoUiState> = _logoState.asStateFlow()

  private val _scanState = MutableStateFlow(ScanQrUiState())
  val scanState: StateFlow<ScanQrUiState> = _scanState.asStateFlow()

  private val _historyState = MutableStateFlow(HistoryUiState())
  val historyState: StateFlow<HistoryUiState> = _historyState.asStateFlow()

  // Volatile session fields; never logged or written to History UI.
  private var activePayload: String? = null
  private var activeHistoryId: Long? = null
  private var activeFileName: String? = null
  private var activeSnx1PublicKey: RSAPublicKey? = null

  val canDirectSavePrivateKeyToDownloads: Boolean
    get() = keyExportRepository.canDirectSaveToDownloadsWithoutPermission()

  init {
    viewModelScope.launch {
      logoRepository.refreshLogoState()
      historyRepository.refresh()
      val minLen = preferencesRepository.minExitCodeLength.first()
      val defaultRes = preferencesRepository.defaultResolutionPx.first()
      val preferLogo = preferencesRepository.preferUseLogo.first()
      _createState.update {
        it.copy(minExitCodeLength = minLen, useLogoWhenAvailable = preferLogo)
      }
      _resultState.update { it.copy(selectedResolutionPx = defaultRes) }
    }

    viewModelScope.launch {
      preferencesRepository.snx1KeyConfig.collect { cfg ->
        if (cfg.publicKeyPem.isNotBlank()) {
          val keyRes = Snx1CryptoEngine.parseRsa3072PublicKey(cfg.publicKeyPem)
          keyRes
            .onSuccess { pubKey ->
              activeSnx1PublicKey = pubKey
              _createState.update {
                it.copy(
                  snx1KeyId = cfg.keyId,
                  snx1PublicKeyValid = true,
                  snx1KeyError = null,
                )
              }
              _snx1SetupState.update {
                it.copy(
                  isLoaded = true,
                  isSetupCompleted = cfg.isSetupCompleted,
                  hasPublicKey = true,
                  isMissingKeyRecovery = false,
                  keyId = cfg.keyId,
                  setupError = null,
                )
              }
            }
            .onFailure { err ->
              // Do NOT regenerate silently; enter missing/invalid key recovery with warning.
              activeSnx1PublicKey = null
              _createState.update {
                it.copy(
                  snx1KeyId = cfg.keyId,
                  snx1PublicKeyValid = false,
                  snx1KeyError = err.localizedMessage,
                )
              }
              _snx1SetupState.update {
                it.copy(
                  isLoaded = true,
                  isSetupCompleted = cfg.isSetupCompleted,
                  hasPublicKey = false,
                  isMissingKeyRecovery = cfg.isSetupCompleted,
                  keyId = cfg.keyId,
                  setupError = err.localizedMessage,
                )
              }
            }
        } else {
          activeSnx1PublicKey = null
          _createState.update {
            it.copy(
              snx1KeyId = cfg.keyId,
              snx1PublicKeyValid = false,
              snx1KeyError = null,
            )
          }
          _snx1SetupState.update {
            it.copy(
              isLoaded = true,
              isSetupCompleted = cfg.isSetupCompleted,
              hasPublicKey = false,
              isMissingKeyRecovery = cfg.isSetupCompleted,
              keyId = cfg.keyId,
            )
          }
        }
      }
    }

    viewModelScope.launch {
      logoRepository.logoInfo.collect { info ->
        val bmp = if (info != null) logoRepository.loadSavedLogoBitmap() else null
        _logoState.update { it.copy(savedLogo = info, savedLogoBitmap = bmp) }
        _resultState.update { it.copy(hasSavedLogo = info != null) }
      }
    }

    viewModelScope.launch {
      combine(historyRepository.allHistory, _historyState) { entities, currentUi ->
        entities to currentUi
      }.collect { (entities, _) ->
        val mapped =
          entities.map { entity ->
            val available = exportRepository.isUriAccessible(entity.imageUri)
            HistoryItemUi(entity = entity, isFileAvailable = available)
          }
        _historyState.update { it.copy(items = mapped) }
      }
    }
  }

  // --- CREATE QR & SNX1 KEY CONFIG ACTIONS ---

  fun updateUrlInput(newUrl: String) {
    _createState.update { it.copy(urlInput = newUrl, urlTouched = true) }
  }

  fun updateExitCodeInput(newInput: String) {
    val digitsOnly = newInput.filter { it in '0'..'9' }
    _createState.update { it.copy(exitCodeInput = digitsOnly, exitCodeTouched = true) }
  }

  fun toggleExitCodeVisibility() {
    _createState.update { it.copy(showExitCode = !it.showExitCode) }
  }

  fun setMinExitCodeLength(length: Int) {
    val clamped = maxOf(MIN_EXIT_CODE_LENGTH, minOf(12, length))
    _createState.update { it.copy(minExitCodeLength = clamped) }
    viewModelScope.launch { preferencesRepository.setMinExitCodeLength(clamped) }
  }

  fun setPreferUseLogo(useLogo: Boolean) {
    _createState.update { it.copy(useLogoWhenAvailable = useLogo) }
    viewModelScope.launch { preferencesRepository.setPreferUseLogo(useLogo) }
  }

  fun setQrFormatMode(mode: QrFormatMode) {
    _createState.update { it.copy(qrFormatMode = mode) }
  }

  fun generateOneTimeSnx1KeyPair() {
    val current = _snx1SetupState.value
    if (current.isGeneratingKeys) return
    // Guard against silently overwriting an existing public key.
    if (current.hasPublicKey && current.isSetupCompleted) return

    _snx1SetupState.update {
      it.copy(
        isGeneratingKeys = true,
        setupError = null,
        exportedFileLocation = null,
        hasExportedPrivateKey = false,
      )
    }

    viewModelScope.launch {
      try {
        val pair =
          withContext(Dispatchers.Default) {
            Snx1CryptoEngine.generateRsa3072KeyPairPem(Snx1CryptoEngine.DEFAULT_KEY_ID)
          }
        val parsedPublic =
          Snx1CryptoEngine.parseRsa3072PublicKey(pair.publicKeyPem).getOrThrow()
        activeSnx1PublicKey = parsedPublic

        // Persist ONLY Key ID + X.509 Public Key PEM; never persist privateKeyPem.
        preferencesRepository.saveGeneratedSnx1Setup(
          keyId = pair.keyId,
          publicKeyPem = pair.publicKeyPem,
          createdAtMillis = System.currentTimeMillis(),
        )

        _snx1SetupState.update {
          it.copy(
            isGeneratingKeys = false,
            isSetupCompleted = true,
            hasPublicKey = true,
            isMissingKeyRecovery = false,
            keyId = pair.keyId,
            pendingPrivateKeyPem = pair.privateKeyPem,
            setupError = null,
          )
        }
      } catch (e: Exception) {
        _snx1SetupState.update {
          it.copy(
            isGeneratingKeys = false,
            setupError = e.localizedMessage ?: "Gagal membuat pasangan kunci RSA-3072.",
          )
        }
      }
    }
  }

  fun exportPrivateKeyToDownloads() {
    val pem = _snx1SetupState.value.pendingPrivateKeyPem ?: return
    if (_snx1SetupState.value.isExportingKey) return
    _snx1SetupState.update { it.copy(isExportingKey = true, setupError = null) }

    viewModelScope.launch {
      keyExportRepository
        .exportPrivateKeyToDownloads(pem)
        .onSuccess { info ->
          _snx1SetupState.update {
            it.copy(
              isExportingKey = false,
              hasExportedPrivateKey = true,
              exportedFileLocation = info.displayLocation,
              snackbarMessage = "Private Key berhasil disimpan di ${info.displayLocation}",
            )
          }
        }
        .onFailure { err ->
          _snx1SetupState.update {
            it.copy(
              isExportingKey = false,
              setupError = err.localizedMessage ?: "Gagal mengekspor Private Key.",
            )
          }
        }
    }
  }

  fun exportPrivateKeyToUri(uri: Uri) {
    val pem = _snx1SetupState.value.pendingPrivateKeyPem ?: return
    if (_snx1SetupState.value.isExportingKey) return
    _snx1SetupState.update { it.copy(isExportingKey = true, setupError = null) }

    viewModelScope.launch {
      keyExportRepository
        .exportPrivateKeyToUri(uri, pem)
        .onSuccess { info ->
          _snx1SetupState.update {
            it.copy(
              isExportingKey = false,
              hasExportedPrivateKey = true,
              exportedFileLocation = info.displayLocation,
              snackbarMessage = "Private Key berhasil disimpan (${info.fileName})",
            )
          }
        }
        .onFailure { err ->
          _snx1SetupState.update {
            it.copy(
              isExportingKey = false,
              setupError = err.localizedMessage ?: "Gagal menyimpan Private Key ke lokasi tersebut.",
            )
          }
        }
    }
  }

  fun completeSnx1Setup() {
    _snx1SetupState.update {
      it.copy(
        pendingPrivateKeyPem = null,
        hasExportedPrivateKey = false,
        exportedFileLocation = null,
        setupError = null,
      )
    }
  }

  fun requestResetSnx1KeysInSetup() {
    _snx1SetupState.update { it.copy(showResetConfirmDialog = true) }
  }

  fun dismissResetSnx1DialogInSetup() {
    _snx1SetupState.update { it.copy(showResetConfirmDialog = false) }
  }

  fun confirmResetAndRegenerateInSetup() {
    _snx1SetupState.update { it.copy(showResetConfirmDialog = false) }
    viewModelScope.launch {
      preferencesRepository.resetSnx1Setup()
      generateOneTimeSnx1KeyPair()
    }
  }

  fun requestResetSnx1KeysFromCreate() {
    _createState.update { it.copy(showResetConfirmDialog = true) }
  }

  fun dismissResetSnx1DialogFromCreate() {
    _createState.update { it.copy(showResetConfirmDialog = false) }
  }

  fun confirmResetSnx1KeysFromCreate() {
    _createState.update { it.copy(showResetConfirmDialog = false) }
    viewModelScope.launch {
      activeSnx1PublicKey = null
      preferencesRepository.resetSnx1Setup()
      _snx1SetupState.update {
        it.copy(
          isSetupCompleted = false,
          hasPublicKey = false,
          isMissingKeyRecovery = false,
          pendingPrivateKeyPem = null,
          hasExportedPrivateKey = false,
          exportedFileLocation = null,
          setupError = null,
        )
      }
    }
  }

  fun consumeSetupSnackbar() {
    _snx1SetupState.update { it.copy(snackbarMessage = null) }
  }

  fun generateQrCode(onGenerated: () -> Unit) {
    val current = _createState.value
    val urlRes = current.urlValidation
    val codeRes = current.exitCodeValidation
    if (urlRes !is UrlValidationResult.Valid || codeRes !is ExitCodeValidationResult.Valid) {
      _createState.update { it.copy(urlTouched = true, exitCodeTouched = true) }
      return
    }
    if (current.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED && activeSnx1PublicKey == null) {
      _snx1SetupState.update { it.copy(isMissingKeyRecovery = true, setupError = null) }
      return
    }

    _createState.update { it.copy(isGenerating = true) }

    viewModelScope.launch {
      val plainPayload = SnipExamPayload.buildPayload(urlRes.normalizedUrl, codeRes.code)
      val isSnx1 = current.qrFormatMode == QrFormatMode.SNX1_ENCRYPTED

      val finalPayload =
        if (isSnx1) {
          val pubKey = activeSnx1PublicKey!!
          withContext(Dispatchers.Default) {
            Snx1CryptoEngine.encryptPayload(
              plaintextPayload = plainPayload,
              rsaPublicKey = pubKey,
              keyId = current.snx1KeyId,
            )
          }
        } else {
          plainPayload
        }

      val savedLogo = logoRepository.loadSavedLogoBitmap()
      val wantLogo = current.useLogoWhenAvailable && savedLogo != null

      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyQr(
            payload = finalPayload,
            sizePx = 1024,
            logoBitmap = savedLogo,
            useLogo = wantLogo,
          )
        }

      val now = System.currentTimeMillis()
      val draftName = exportRepository.buildNextFileName(now)
      val formatLabel = if (isSnx1) "SNX1 Terenkripsi" else "Standar"

      if (isSnx1) {
        val payloadHash = Snx1CryptoEngine.sha256Hex(finalPayload)
        val protected =
          withContext(Dispatchers.IO) { ExitCodeKeystoreCipher.encrypt(codeRes.code) }
        historyRepository.saveSnxScanRecord(
          SnxScanRecord(
            payloadHash = payloadHash,
            encryptedExitCode = protected.ciphertextBase64,
            exitCodeIv = protected.ivBase64,
            createdAtMillis = now,
            fileName = draftName,
          )
        )
      }

      // Persist ONLY non-sensitive metadata to local history.
      val historyId =
        historyRepository.insert(
          QrHistoryEntity(
            createdAtMillis = now,
            fileName = draftName,
            platformLabel = "${urlRes.platform.label} • $formatLabel",
            saveStatus = "Dibuat (Belum disimpan)",
            imageUri = null,
            resolutionPx = _resultState.value.selectedResolutionPx,
            usedLogo = renderResult.withLogo && renderResult.verified,
          )
        )

      activePayload = finalPayload
      activeHistoryId = historyId
      activeFileName = draftName

      _resultState.update {
        it.copy(
          hasActiveQr = true,
          previewBitmap = renderResult.bitmap,
          isVerified = renderResult.verified,
          usedLogo = renderResult.withLogo,
          hasSavedLogo = savedLogo != null,
          verificationFailureMessage = renderResult.failureReason,
          platformLabel = urlRes.platform.label,
          formatLabel = formatLabel,
          savedFileName = null,
          savedToGallery = false,
          isBusy = false,
          snackbarMessage = null,
        )
      }

      _createState.update { it.copy(isGenerating = false) }
      onGenerated()
    }
  }

  // --- QR RESULT ACTIONS ---

  fun toggleResultLogoUsage(useLogo: Boolean) {
    val payload = activePayload ?: return
    _resultState.update { it.copy(isBusy = true) }

    viewModelScope.launch {
      val savedLogo = logoRepository.loadSavedLogoBitmap()
      val wantLogo = useLogo && savedLogo != null
      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyQr(
            payload = payload,
            sizePx = 1024,
            logoBitmap = savedLogo,
            useLogo = wantLogo,
          )
        }

      _resultState.update {
        it.copy(
          previewBitmap = renderResult.bitmap,
          isVerified = renderResult.verified,
          usedLogo = renderResult.withLogo,
          hasSavedLogo = savedLogo != null,
          verificationFailureMessage = renderResult.failureReason,
          savedToGallery = false,
          isBusy = false,
        )
      }
      preferencesRepository.setPreferUseLogo(useLogo)
      _createState.update { it.copy(useLogoWhenAvailable = useLogo) }
    }
  }

  fun selectExportResolution(resolutionPx: Int) {
    val valid = if (resolutionPx in listOf(2048, 3000, 4096)) resolutionPx else 2048
    _resultState.update { it.copy(selectedResolutionPx = valid) }
    viewModelScope.launch { preferencesRepository.setDefaultResolutionPx(valid) }
  }

  fun saveQrToGallery() {
    val payload = activePayload ?: return
    val current = _resultState.value
    if (current.isBusy) return

    _resultState.update { it.copy(isBusy = true) }

    viewModelScope.launch {
      val savedLogo = if (current.usedLogo) logoRepository.loadSavedLogoBitmap() else null
      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyQr(
            payload = payload,
            sizePx = current.selectedResolutionPx,
            logoBitmap = savedLogo,
            useLogo = current.usedLogo && savedLogo != null,
          )
        }

      if (!renderResult.verified) {
        renderResult.bitmap.recycle()
        _resultState.update {
          it.copy(
            isBusy = false,
            isVerified = false,
            verificationFailureMessage = renderResult.failureReason,
            snackbarMessage =
              "QR gagal diverifikasi pada resolusi tinggi. Gunakan versi tanpa logo terlebih dahulu.",
          )
        }
        return@launch
      }

      val fileName = activeFileName ?: exportRepository.buildNextFileName()
      activeFileName = fileName

      val saveResult = exportRepository.saveQrPngToGallery(renderResult.bitmap, fileName)
      renderResult.bitmap.recycle()

      saveResult
        .onSuccess { uri ->
          activeHistoryId?.let { id ->
            historyRepository.updateEntry(
              id = id,
              fileName = fileName,
              saveStatus = "Tersimpan di Galeri",
              imageUri = uri.toString(),
              resolutionPx = current.selectedResolutionPx,
              usedLogo = current.usedLogo && savedLogo != null,
            )
          }
          _resultState.update {
            it.copy(
              isBusy = false,
              savedFileName = fileName,
              savedToGallery = true,
              snackbarMessage = "QR berhasil disimpan ke Pictures/SnipExam QR ($fileName)",
            )
          }
        }
        .onFailure { error ->
          _resultState.update {
            it.copy(
              isBusy = false,
              snackbarMessage =
                "Gagal menyimpan QR ke galeri: ${error.localizedMessage ?: "Terjadi kesalahan"}",
            )
          }
        }
    }
  }

  fun prepareShareQr() {
    val payload = activePayload ?: return
    val current = _resultState.value
    if (current.isBusy) return

    _resultState.update { it.copy(isBusy = true) }

    viewModelScope.launch {
      val savedLogo = if (current.usedLogo) logoRepository.loadSavedLogoBitmap() else null
      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyQr(
            payload = payload,
            sizePx = current.selectedResolutionPx,
            logoBitmap = savedLogo,
            useLogo = current.usedLogo && savedLogo != null,
          )
        }

      if (!renderResult.verified) {
        renderResult.bitmap.recycle()
        _resultState.update {
          it.copy(
            isBusy = false,
            isVerified = false,
            verificationFailureMessage = renderResult.failureReason,
            snackbarMessage =
              "QR gagal diverifikasi. Nonaktifkan logo sebelum membagikan QR.",
          )
        }
        return@launch
      }

      val fileName = activeFileName ?: exportRepository.buildNextFileName()
      activeFileName = fileName

      val shareResult = exportRepository.createShareableQrUri(renderResult.bitmap, fileName)
      renderResult.bitmap.recycle()

      shareResult
        .onSuccess { uri ->
          if (!current.savedToGallery) {
            activeHistoryId?.let { id ->
              historyRepository.updateEntry(
                id = id,
                fileName = fileName,
                saveStatus = "Dibagikan",
                imageUri = null,
                resolutionPx = current.selectedResolutionPx,
                usedLogo = current.usedLogo && savedLogo != null,
              )
            }
          }
          _resultState.update { it.copy(isBusy = false, shareUriEvent = uri) }
        }
        .onFailure { error ->
          _resultState.update {
            it.copy(
              isBusy = false,
              snackbarMessage =
                "Gagal menyiapkan QR untuk dibagikan: ${error.localizedMessage ?: "Terjadi kesalahan"}",
            )
          }
        }
    }
  }

  fun consumeShareEvent() {
    _resultState.update { it.copy(shareUriEvent = null) }
  }

  fun consumeResultSnackbar() {
    _resultState.update { it.copy(snackbarMessage = null) }
  }

  fun startNewQrSession() {
    activePayload = null
    activeHistoryId = null
    activeFileName = null
    _createState.update {
      it.copy(
        urlInput = "",
        exitCodeInput = "",
        showExitCode = false,
        urlTouched = false,
        exitCodeTouched = false,
        isGenerating = false,
      )
    }
    _resultState.update {
      QrResultUiState(
        selectedResolutionPx = it.selectedResolutionPx,
        hasSavedLogo = it.hasSavedLogo,
      )
    }
  }

  // --- MANAGE LOGO ACTIONS ---

  fun onLogoPickedFromPicker(uri: Uri) {
    _logoState.update { it.copy(isBusy = true, snackbarMessage = null) }
    viewModelScope.launch {
      logoRepository
        .decodeImageForPreview(uri)
        .onSuccess { bitmap ->
          _logoState.update { it.copy(pendingPreviewBitmap = bitmap, isBusy = false) }
        }
        .onFailure { error ->
          _logoState.update {
            it.copy(
              isBusy = false,
              snackbarMessage = error.localizedMessage ?: "Gagal memuat pratinjau logo.",
            )
          }
        }
    }
  }

  fun savePendingLogo() {
    val pending = _logoState.value.pendingPreviewBitmap ?: return
    _logoState.update { it.copy(isBusy = true) }
    viewModelScope.launch {
      logoRepository
        .saveLogoBitmap(pending)
        .onSuccess {
          _logoState.update {
            it.copy(
              pendingPreviewBitmap = null,
              isBusy = false,
              snackbarMessage = "Logo berhasil disimpan dan siap digunakan pada QR.",
            )
          }
        }
        .onFailure { error ->
          _logoState.update {
            it.copy(
              isBusy = false,
              snackbarMessage = error.localizedMessage ?: "Gagal menyimpan logo.",
            )
          }
        }
    }
  }

  fun cancelPendingLogoPreview() {
    _logoState.update { it.copy(pendingPreviewBitmap = null) }
  }

  fun requestDeleteLogo() {
    _logoState.update { it.copy(showDeleteConfirmDialog = true) }
  }

  fun dismissDeleteLogoDialog() {
    _logoState.update { it.copy(showDeleteConfirmDialog = false) }
  }

  fun confirmDeleteLogo() {
    viewModelScope.launch {
      logoRepository.deleteLogo()
      _logoState.update {
        it.copy(
          showDeleteConfirmDialog = false,
          pendingPreviewBitmap = null,
          snackbarMessage = "Logo berhasil dihapus dari penyimpanan aplikasi.",
        )
      }
    }
  }

  fun consumeLogoSnackbar() {
    _logoState.update { it.copy(snackbarMessage = null) }
  }

  // --- SCANNER ACTIONS (Supports SNX1 local SHA-256 lookup + Legacy |EG| fallback) ---

  fun onQrScannedRaw(rawText: String) {
    if (_scanState.value.isPaused) return
    _scanState.update { it.copy(isPaused = true) }

    if (Snx1CryptoEngine.isValidSnx1Envelope(rawText)) {
      viewModelScope.launch {
        val hash = Snx1CryptoEngine.sha256Hex(rawText)
        val match = historyRepository.findSnxScanRecordByHash(hash)
        val decryptedCode =
          match?.let { ExitCodeKeystoreCipher.decrypt(it.exitCodeIv, it.encryptedExitCode) }

        if (!decryptedCode.isNullOrBlank()) {
          _scanState.update {
            it.copy(
              scannedExitCode = decryptedCode,
              scanStatusLabel = "QR SNX1 Terverifikasi (Dibuat di perangkat ini)",
              scanErrorMessage = null,
              isPaused = true,
            )
          }
        } else {
          _scanState.update {
            it.copy(
              scannedExitCode = null,
              scanStatusLabel = "",
              scanErrorMessage =
                "QR SNX1 tidak dikenali atau tidak dibuat oleh aplikasi pada perangkat ini.",
              isPaused = true,
            )
          }
        }
      }
      return
    }

    when (val parsed = SnipExamPayload.parseScannedPayload(rawText)) {
      is QrScanParseResult.Valid -> {
        _scanState.update {
          it.copy(
            scannedExitCode = parsed.exitCode,
            scanStatusLabel = "QR SnipExam Standar Valid",
            scanErrorMessage = null,
            isPaused = true,
          )
        }
      }
      is QrScanParseResult.NotSnipExamQr -> {
        _scanState.update {
          it.copy(
            scannedExitCode = null,
            scanStatusLabel = "",
            scanErrorMessage = parsed.message,
            isPaused = true,
          )
        }
      }
      is QrScanParseResult.IncompleteOrInvalid -> {
        _scanState.update {
          it.copy(
            scannedExitCode = null,
            scanStatusLabel = "",
            scanErrorMessage = parsed.message,
            isPaused = true,
          )
        }
      }
    }
  }

  fun onScanImageFromGallery(uri: Uri) {
    _scanState.update { it.copy(isDecodingGalleryImage = true, isPaused = true) }
    viewModelScope.launch {
      val decodedText =
        withContext(Dispatchers.IO) {
          try {
            val resolver = getApplication<Application>().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val sample = if (maxDim > 1024) maxOf(1, maxDim / 1024) else 1
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp =
              resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext null
            try {
              QrCodeEngine.verifyBitmap(bmp)
            } finally {
              bmp.recycle()
            }
          } catch (_: Exception) {
            null
          }
        }

      _scanState.update { it.copy(isDecodingGalleryImage = false) }
      if (!decodedText.isNullOrBlank()) {
        // Temporarily unpause so onQrScannedRaw processes it cleanly.
        _scanState.update { it.copy(isPaused = false) }
        onQrScannedRaw(decodedText)
      } else {
        _scanState.update {
          it.copy(
            scannedExitCode = null,
            scanErrorMessage = "Gambar yang dipilih tidak mengandung QR Code yang dapat dibaca.",
            isPaused = true,
          )
        }
      }
    }
  }

  fun retryScanning() {
    _scanState.update {
      it.copy(
        scannedExitCode = null,
        scanStatusLabel = "",
        scanErrorMessage = null,
        isPaused = false,
      )
    }
  }

  fun toggleTorch() {
    _scanState.update { it.copy(torchEnabled = !it.torchEnabled) }
  }

  fun clearScannedSession() {
    _scanState.update {
      it.copy(
        scannedExitCode = null,
        scanStatusLabel = "",
        scanErrorMessage = null,
        isPaused = false,
        torchEnabled = false,
        isDecodingGalleryImage = false,
      )
    }
  }

  // --- HISTORY ACTIONS ---

  fun openHistoryImagePreview(entity: QrHistoryEntity) {
    val uriStr = entity.imageUri ?: return
    viewModelScope.launch {
      val bitmap =
        withContext(Dispatchers.IO) {
          try {
            val uri = Uri.parse(uriStr)
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
              val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
              BitmapFactory.decodeStream(stream, null, opts)
            }
          } catch (_: Exception) {
            null
          }
        }
      if (bitmap != null) {
        _historyState.update {
          it.copy(previewBitmap = bitmap, previewTitle = entity.fileName)
        }
      } else {
        _historyState.update {
          it.copy(snackbarMessage = "File gambar tidak lagi ditemukan di galeri.")
        }
      }
    }
  }

  fun closeHistoryImagePreview() {
    _historyState.update { it.copy(previewBitmap = null, previewTitle = null) }
  }

  fun shareHistoryImage(entity: QrHistoryEntity) {
    val uriStr = entity.imageUri ?: return
    viewModelScope.launch {
      val accessible = exportRepository.isUriAccessible(uriStr)
      if (accessible) {
        _historyState.update { it.copy(shareUriEvent = Uri.parse(uriStr)) }
      } else {
        _historyState.update {
          it.copy(snackbarMessage = "File gambar tidak lagi tersedia di galeri.")
        }
      }
    }
  }

  fun consumeHistoryShareEvent() {
    _historyState.update { it.copy(shareUriEvent = null) }
  }

  fun requestDeleteHistoryItem(item: QrHistoryEntity) {
    _historyState.update { it.copy(pendingDeleteItem = item) }
  }

  fun dismissDeleteHistoryItem() {
    _historyState.update { it.copy(pendingDeleteItem = null) }
  }

  fun confirmDeleteHistoryItem() {
    val target = _historyState.value.pendingDeleteItem ?: return
    viewModelScope.launch {
      historyRepository.deleteById(target.id)
      _historyState.update {
        it.copy(pendingDeleteItem = null, snackbarMessage = "Riwayat dihapus.")
      }
    }
  }

  fun requestClearAllHistory() {
    _historyState.update { it.copy(showClearAllDialog = true) }
  }

  fun dismissClearAllHistory() {
    _historyState.update { it.copy(showClearAllDialog = false) }
  }

  fun confirmClearAllHistory() {
    viewModelScope.launch {
      historyRepository.clearAll()
      _historyState.update {
        it.copy(showClearAllDialog = false, snackbarMessage = "Semua riwayat telah dibersihkan.")
      }
    }
  }

  fun consumeHistorySnackbar() {
    _historyState.update { it.copy(snackbarMessage = null) }
  }
}
