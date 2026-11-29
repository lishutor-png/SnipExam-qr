package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.QrHistoryEntity
import com.example.data.repository.LogoStorageRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.QrExportRepository
import com.example.data.repository.QrHistoryRepository
import com.example.data.repository.SavedLogoInfo
import com.example.domain.ExitCodeValidationResult
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.QrScanParseResult
import com.example.domain.SnipExamPayload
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

data class CreateQrUiState(
  val urlInput: String = "",
  val exitCodeInput: String = "",
  val showExitCode: Boolean = false,
  val minExitCodeLength: Int = MIN_EXIT_CODE_LENGTH,
  val useLogoWhenAvailable: Boolean = true,
  val urlTouched: Boolean = false,
  val exitCodeTouched: Boolean = false,
  val isGenerating: Boolean = false,
) {
  val urlValidation: UrlValidationResult = SnipExamPayload.validateExamUrl(urlInput)
  val exitCodeValidation: ExitCodeValidationResult =
    SnipExamPayload.validateExitCode(exitCodeInput, minExitCodeLength)
  val canGenerate: Boolean =
    !isGenerating &&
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
  val scanErrorMessage: String? = null,
  val isPaused: Boolean = false,
  val torchEnabled: Boolean = false,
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
  private val historyRepository =
    QrHistoryRepository(AppDatabase.getInstance(application))

  val savedLogoInfo: StateFlow<SavedLogoInfo?> = logoRepository.logoInfo

  val historyCount: StateFlow<Int> =
    historyRepository.historyCount.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0,
    )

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

  // Sensitive payload kept strictly in volatile memory during active session only; never logged or persisted.
  private var activePayload: String? = null
  private var activeHistoryId: Long? = null
  private var activeFileName: String? = null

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

  // --- CREATE QR ACTIONS ---

  fun updateUrlInput(newUrl: String) {
    _createState.update { it.copy(urlInput = newUrl, urlTouched = true) }
  }

  fun updateExitCodeInput(newInput: String) {
    // Only allow ASCII digits; preserve leading zeros strictly as String.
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

  fun generateQrCode(onGenerated: () -> Unit) {
    val current = _createState.value
    val urlRes = current.urlValidation
    val codeRes = current.exitCodeValidation
    if (urlRes !is UrlValidationResult.Valid || codeRes !is ExitCodeValidationResult.Valid) {
      _createState.update { it.copy(urlTouched = true, exitCodeTouched = true) }
      return
    }

    _createState.update { it.copy(isGenerating = true) }

    viewModelScope.launch {
      val payload = SnipExamPayload.buildPayload(urlRes.normalizedUrl, codeRes.code)
      val savedLogo = logoRepository.loadSavedLogoBitmap()
      val wantLogo = current.useLogoWhenAvailable && savedLogo != null

      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyQr(
            payload = payload,
            sizePx = 1024,
            logoBitmap = savedLogo,
            useLogo = wantLogo,
          )
        }

      val now = System.currentTimeMillis()
      val draftName = exportRepository.buildNextFileName(now)

      // Persist ONLY non-sensitive metadata to local Room history.
      val historyId =
        historyRepository.insert(
          QrHistoryEntity(
            createdAtMillis = now,
            fileName = draftName,
            platformLabel = urlRes.platform.label,
            saveStatus = "Dibuat (Belum disimpan)",
            imageUri = null,
            resolutionPx = _resultState.value.selectedResolutionPx,
            usedLogo = renderResult.withLogo && renderResult.verified,
          )
        )

      activePayload = payload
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
          _resultState.update {
            it.copy(isBusy = false, shareUriEvent = uri)
          }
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

  // --- SCANNER ACTIONS ---

  fun onQrScannedRaw(rawText: String) {
    if (_scanState.value.isPaused) return

    when (val parsed = SnipExamPayload.parseScannedPayload(rawText)) {
      is QrScanParseResult.Valid -> {
        _scanState.update {
          it.copy(
            scannedExitCode = parsed.exitCode,
            scanErrorMessage = null,
            isPaused = true,
          )
        }
      }
      is QrScanParseResult.NotSnipExamQr -> {
        _scanState.update {
          it.copy(
            scannedExitCode = null,
            scanErrorMessage = parsed.message,
            isPaused = true,
          )
        }
      }
      is QrScanParseResult.IncompleteOrInvalid -> {
        _scanState.update {
          it.copy(
            scannedExitCode = null,
            scanErrorMessage = parsed.message,
            isPaused = true,
          )
        }
      }
    }
  }

  fun retryScanning() {
    _scanState.update {
      it.copy(scannedExitCode = null, scanErrorMessage = null, isPaused = false)
    }
  }

  fun toggleTorch() {
    _scanState.update { it.copy(torchEnabled = !it.torchEnabled) }
  }

  fun clearScannedSession() {
    _scanState.update {
      it.copy(
        scannedExitCode = null,
        scanErrorMessage = null,
        isPaused = false,
        torchEnabled = false,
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
