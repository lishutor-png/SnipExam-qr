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
import com.example.data.repository.LogoStorageRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.QrExportRepository
import com.example.data.repository.QrHistoryRepository
import com.example.data.repository.SavedLogoInfo
import com.example.data.security.DecryptedLocalExamRecord
import com.example.data.security.ExitCodeKeystoreCipher
import com.example.domain.ExitCodeValidationResult
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.QrScanParseResult
import com.example.domain.S1CryptoEngine
import com.example.domain.S1KeyProvider
import com.example.domain.S1WireContract
import com.example.domain.SnipExamPayload
import com.example.domain.Snx1CryptoEngine
import com.example.domain.TextFieldValidationResult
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class QrFormatMode {
  S1_ECDH,
  STANDARD_EG,
}

data class CreateQrUiState(
  val subjectInput: String = "",
  val classInput: String = "",
  val urlInput: String = "",
  val exitCodeInput: String = "",
  val showExitCode: Boolean = false,
  val minExitCodeLength: Int = MIN_EXIT_CODE_LENGTH,
  val useLogoWhenAvailable: Boolean = true,
  val qrFormatMode: QrFormatMode = QrFormatMode.S1_ECDH,
  val s1KeyId: String = S1KeyProvider.KEY_ID,
  val s1ContractVerified: Boolean = S1WireContract.IS_STUDENT_CONTRACT_VERIFIED,
  val subjectTouched: Boolean = false,
  val classTouched: Boolean = false,
  val urlTouched: Boolean = false,
  val exitCodeTouched: Boolean = false,
  val isGenerating: Boolean = false,
  val generationError: String? = null,
) {
  val subjectValidation: TextFieldValidationResult = SnipExamPayload.validateSubject(subjectInput)
  val classValidation: TextFieldValidationResult = SnipExamPayload.validateClassName(classInput)
  val urlValidation: UrlValidationResult = SnipExamPayload.validateExamUrl(urlInput)
  val exitCodeValidation: ExitCodeValidationResult =
    SnipExamPayload.validateExitCode(exitCodeInput, minExitCodeLength)

  val canGenerate: Boolean =
    !isGenerating &&
      subjectValidation is TextFieldValidationResult.Valid &&
      classValidation is TextFieldValidationResult.Valid &&
      urlValidation is UrlValidationResult.Valid &&
      exitCodeValidation is ExitCodeValidationResult.Valid
}

/**
 * Holds ONLY display-safe QR metadata for the Result screen.
 * Never holds or displays the exam URL or exit code.
 */
data class QrResultUiState(
  val hasActiveQr: Boolean = false,
  val previewBitmap: Bitmap? = null,
  val isVerified: Boolean = false,
  val usedLogo: Boolean = false,
  val hasSavedLogo: Boolean = false,
  val verificationFailureMessage: String? = null,
  val subject: String = "",
  val className: String = "",
  val createdAtMillis: Long = 0L,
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
  val scannedSubject: String = "",
  val scannedClassName: String = "",
  val scannedUrl: String? = null,
  val scannedExitCode: String? = null,
  val scanStatusLabel: String = "",
  val scanErrorMessage: String? = null,
  val isPaused: Boolean = false,
  val torchEnabled: Boolean = false,
  val isDecodingGalleryImage: Boolean = false,
)

data class HistoryItemUi(
  val entity: QrHistoryEntity,
  val thumbnailBitmap: Bitmap? = null,
  val isFileAvailable: Boolean = false,
  val isArchiveAvailable: Boolean = false,
) {
  val canViewOrExport: Boolean
    get() = isFileAvailable || isArchiveAvailable
}

data class HistoryUiState(
  val items: List<HistoryItemUi> = emptyList(),
  val pendingDeleteItem: QrHistoryEntity? = null,
  val showClearAllDialog: Boolean = false,
  val previewBitmap: Bitmap? = null,
  val previewEntity: QrHistoryEntity? = null,
  val previewTitle: String? = null,
  val isBusy: Boolean = false,
  val shareUriEvent: Uri? = null,
  val snackbarMessage: String? = null,
)

class SnipExamViewModel(application: Application) : AndroidViewModel(application) {

  private val preferencesRepository = PreferencesRepository(application)
  private val logoRepository = LogoStorageRepository(application)
  private val exportRepository = QrExportRepository(application, preferencesRepository)
  private val historyRepository = QrHistoryRepository(AppDatabase.getInstance(application))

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

  // Volatile session fields; never logged or written in plaintext to History UI.
  private var activePayload: String? = null
  private var activeHistoryId: Long? = null
  private var activeFileName: String? = null
  private val historyThumbnailCache = mutableMapOf<String, Bitmap>()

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
      historyRepository.allHistory.collect { entities ->
        val validKeys = mutableSetOf<String>()
        val mapped =
          entities.map { entity ->
            val galleryOk = exportRepository.isUriAccessible(entity.imageUri)
            val archiveOk = exportRepository.isArchiveAccessible(entity.localArchivePath)
            val cacheKey =
              "${entity.id}:${entity.localArchivePath.orEmpty()}:${entity.imageUri.orEmpty()}:${entity.usedLogo}:${entity.resolutionPx}"
            validKeys.add(cacheKey)
            val thumb =
              if (galleryOk || archiveOk) {
                historyThumbnailCache[cacheKey]
                  ?: exportRepository
                    .decodeSampledBitmap(
                      archivePath = entity.localArchivePath,
                      uriString = entity.imageUri,
                      maxDimPx = 280,
                    )
                    ?.also { decoded -> historyThumbnailCache[cacheKey] = decoded }
              } else {
                null
              }
            HistoryItemUi(
              entity = entity,
              thumbnailBitmap = thumb,
              isFileAvailable = galleryOk,
              isArchiveAvailable = archiveOk,
            )
          }
        historyThumbnailCache.keys.retainAll(validKeys)
        _historyState.update { it.copy(items = mapped) }
      }
    }
  }

  // --- CREATE QR ACTIONS ---

  fun updateSubjectInput(newSubject: String) {
    _createState.update { it.copy(subjectInput = newSubject, subjectTouched = true, generationError = null) }
  }

  fun updateClassInput(newClass: String) {
    _createState.update { it.copy(classInput = newClass, classTouched = true, generationError = null) }
  }

  fun updateUrlInput(newUrl: String) {
    _createState.update { it.copy(urlInput = newUrl, urlTouched = true, generationError = null) }
  }

  fun updateExitCodeInput(newInput: String) {
    val digitsOnly = newInput.filter { it in '0'..'9' }
    _createState.update { it.copy(exitCodeInput = digitsOnly, exitCodeTouched = true, generationError = null) }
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
    _createState.update { it.copy(qrFormatMode = mode, generationError = null) }
  }

  fun generateQrCode(onGenerated: () -> Unit) {
    val current = _createState.value
    val subjRes = current.subjectValidation
    val classRes = current.classValidation
    val urlRes = current.urlValidation
    val codeRes = current.exitCodeValidation

    if (
      subjRes !is TextFieldValidationResult.Valid ||
      classRes !is TextFieldValidationResult.Valid ||
      urlRes !is UrlValidationResult.Valid ||
      codeRes !is ExitCodeValidationResult.Valid
    ) {
      _createState.update {
        it.copy(
          subjectTouched = true,
          classTouched = true,
          urlTouched = true,
          exitCodeTouched = true,
        )
      }
      return
    }

    _createState.update { it.copy(isGenerating = true, generationError = null) }

    viewModelScope.launch {
      try {
        val isS1 = current.qrFormatMode == QrFormatMode.S1_ECDH
        val finalPayload =
          withContext(Dispatchers.Default) {
            if (isS1) {
              S1CryptoEngine.encryptPayload(
                examUrl = urlRes.normalizedUrl,
                exitCode = codeRes.code,
                recipientPublicKey = S1KeyProvider.loadPinnedPublicKey(),
                keyId = S1KeyProvider.KEY_ID,
              )
            } else {
              SnipExamPayload.buildPayload(urlRes.normalizedUrl, codeRes.code)
            }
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
        val draftName = exportRepository.buildNextFileName(subjRes.value, classRes.value, now)
        val formatLabel = if (isS1) "S1 (ECDH • ${S1KeyProvider.KEY_ID})" else "Standar (|EG|)"

        // Store SHA-256 hash -> Keystore-encrypted (subject, className, examUrl, exitCode)
        val payloadHash = Snx1CryptoEngine.sha256Hex(finalPayload)
        val encryptedBundle =
          withContext(Dispatchers.IO) {
            ExitCodeKeystoreCipher.encryptExamRecord(
              DecryptedLocalExamRecord(
                subject = subjRes.value,
                className = classRes.value,
                examUrl = urlRes.normalizedUrl,
                exitCode = codeRes.code,
              )
            )
          }
        historyRepository.saveSnxScanRecord(
          SnxScanRecord(
            payloadHash = payloadHash,
            encryptedExitCode = encryptedBundle.ciphertextBase64,
            exitCodeIv = encryptedBundle.ivBase64,
            createdAtMillis = now,
            fileName = draftName,
          )
        )

        // Persist ONLY non-sensitive metadata to History (NO URL, NO exit code, NO payload).
        val targetResolution = _resultState.value.selectedResolutionPx
        val initialUsedLogo = renderResult.withLogo && renderResult.verified
        val historyId =
          historyRepository.insert(
            QrHistoryEntity(
              createdAtMillis = now,
              fileName = draftName,
              subject = subjRes.value,
              className = classRes.value,
              platformLabel = "${urlRes.platform.label} • $formatLabel",
              saveStatus = if (renderResult.verified) "Siap Diunduh" else "Perlu Verifikasi",
              imageUri = null,
              localArchivePath = null,
              resolutionPx = targetResolution,
              usedLogo = initialUsedLogo,
            )
          )

        if (renderResult.verified) {
          val archivePath =
            archivePrintableQrForHistory(
              historyId = historyId,
              payload = finalPayload,
              logoBitmap = savedLogo,
              useLogo = initialUsedLogo,
              resolutionPx = targetResolution,
              subject = subjRes.value,
              className = classRes.value,
              createdAtMillis = now,
            )
          if (archivePath != null) {
            historyRepository.updateEntry(
              id = historyId,
              fileName = draftName,
              saveStatus = "Siap Diunduh",
              imageUri = null,
              resolutionPx = targetResolution,
              usedLogo = initialUsedLogo,
              localArchivePath = archivePath,
              updateArchivePath = true,
            )
          }
        }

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
            subject = subjRes.value,
            className = classRes.value,
            createdAtMillis = now,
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
      } catch (e: Exception) {
        _createState.update {
          it.copy(
            isGenerating = false,
            generationError = e.localizedMessage ?: "Gagal membuat QR Code terenkripsi.",
          )
        }
      }
    }
  }

  private suspend fun archivePrintableQrForHistory(
    historyId: Long,
    payload: String,
    logoBitmap: Bitmap?,
    useLogo: Boolean,
    resolutionPx: Int,
    subject: String,
    className: String,
    createdAtMillis: Long,
  ): String? {
    val dateLabel = formatDateLabel(createdAtMillis)
    val printableResult =
      withContext(Dispatchers.Default) {
        QrCodeEngine.generateAndVerifyPrintableQr(
          payload = payload,
          qrSizePx = resolutionPx,
          logoBitmap = logoBitmap,
          useLogo = useLogo && logoBitmap != null,
          subject = subject,
          className = className,
          dateLabel = dateLabel,
        )
      }
    return try {
      if (printableResult.verified) {
        exportRepository.saveInternalArchiveQrPng(printableResult.bitmap, historyId).getOrNull()
      } else {
        null
      }
    } finally {
      printableResult.bitmap.recycle()
    }
  }

  // --- QR RESULT & PRINTABLE EXPORT ACTIONS ---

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

      val currentRes = _resultState.value
      val historyId = activeHistoryId
      val fileName = activeFileName
      if (renderResult.verified && historyId != null && fileName != null) {
        val archivePath =
          archivePrintableQrForHistory(
            historyId = historyId,
            payload = payload,
            logoBitmap = savedLogo,
            useLogo = renderResult.withLogo,
            resolutionPx = currentRes.selectedResolutionPx,
            subject = currentRes.subject,
            className = currentRes.className,
            createdAtMillis = currentRes.createdAtMillis,
          )
        if (archivePath != null) {
          historyRepository.updateEntry(
            id = historyId,
            fileName = fileName,
            saveStatus = "Siap Diunduh",
            imageUri = null,
            resolutionPx = currentRes.selectedResolutionPx,
            usedLogo = renderResult.withLogo,
            localArchivePath = archivePath,
            updateArchivePath = true,
          )
        }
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
    viewModelScope.launch {
      preferencesRepository.setDefaultResolutionPx(valid)
      val payload = activePayload
      val historyId = activeHistoryId
      val fileName = activeFileName
      val currentRes = _resultState.value
      if (payload != null && historyId != null && fileName != null && currentRes.isVerified) {
        val savedLogo = if (currentRes.usedLogo) logoRepository.loadSavedLogoBitmap() else null
        val archivePath =
          archivePrintableQrForHistory(
            historyId = historyId,
            payload = payload,
            logoBitmap = savedLogo,
            useLogo = currentRes.usedLogo && savedLogo != null,
            resolutionPx = valid,
            subject = currentRes.subject,
            className = currentRes.className,
            createdAtMillis = currentRes.createdAtMillis,
          )
        if (archivePath != null) {
          historyRepository.updateEntry(
            id = historyId,
            fileName = fileName,
            saveStatus = if (currentRes.savedToGallery) "Tersimpan di Galeri" else "Siap Diunduh",
            imageUri = null,
            resolutionPx = valid,
            usedLogo = currentRes.usedLogo && savedLogo != null,
            localArchivePath = archivePath,
            updateArchivePath = true,
          )
        }
      }
    }
  }

  fun saveQrToGallery() {
    val payload = activePayload ?: return
    val current = _resultState.value
    if (current.isBusy) return

    _resultState.update { it.copy(isBusy = true) }

    viewModelScope.launch {
      val savedLogo = if (current.usedLogo) logoRepository.loadSavedLogoBitmap() else null
      val dateLabel = formatDateLabel(current.createdAtMillis)
      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyPrintableQr(
            payload = payload,
            qrSizePx = current.selectedResolutionPx,
            logoBitmap = savedLogo,
            useLogo = current.usedLogo && savedLogo != null,
            subject = current.subject,
            className = current.className,
            dateLabel = dateLabel,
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

      val fileName =
        activeFileName ?: exportRepository.buildNextFileName(current.subject, current.className)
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
      val dateLabel = formatDateLabel(current.createdAtMillis)
      val renderResult =
        withContext(Dispatchers.Default) {
          QrCodeEngine.generateAndVerifyPrintableQr(
            payload = payload,
            qrSizePx = current.selectedResolutionPx,
            logoBitmap = savedLogo,
            useLogo = current.usedLogo && savedLogo != null,
            subject = current.subject,
            className = current.className,
            dateLabel = dateLabel,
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

      val fileName =
        activeFileName ?: exportRepository.buildNextFileName(current.subject, current.className)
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
        subjectInput = "",
        classInput = "",
        urlInput = "",
        exitCodeInput = "",
        showExitCode = false,
        subjectTouched = false,
        classTouched = false,
        urlTouched = false,
        exitCodeTouched = false,
        isGenerating = false,
        generationError = null,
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

  // --- SCANNER ACTIONS (Local SHA-256 + Keystore match, plus legacy |EG| fallback) ---

  fun onQrScannedRaw(rawText: String) {
    if (_scanState.value.isPaused) return
    _scanState.update { it.copy(isPaused = true) }

    viewModelScope.launch {
      val hash = Snx1CryptoEngine.sha256Hex(rawText)
      val match = historyRepository.findSnxScanRecordByHash(hash)
      val decryptedRecord =
        match?.let { ExitCodeKeystoreCipher.decryptExamRecord(it.exitCodeIv, it.encryptedExitCode) }

      if (decryptedRecord != null) {
        val statusText =
          when {
            S1CryptoEngine.isValidS1Envelope(rawText) ->
              "QR S1 Terverifikasi (Dibuat di perangkat ini)"
            Snx1CryptoEngine.isValidSnx1Envelope(rawText) ->
              "QR SNX1 Terverifikasi (Dibuat di perangkat ini)"
            else -> "QR Ujian Terverifikasi (Dibuat di perangkat ini)"
          }
        _scanState.update {
          it.copy(
            scannedSubject = decryptedRecord.subject,
            scannedClassName = decryptedRecord.className,
            scannedUrl = decryptedRecord.examUrl.ifBlank { null },
            scannedExitCode = decryptedRecord.exitCode,
            scanStatusLabel = statusText,
            scanErrorMessage = null,
            isPaused = true,
          )
        }
        return@launch
      }

      if (S1CryptoEngine.isValidS1Envelope(rawText) || Snx1CryptoEngine.isValidSnx1Envelope(rawText)) {
        _scanState.update {
          it.copy(
            scannedSubject = "",
            scannedClassName = "",
            scannedUrl = null,
            scannedExitCode = null,
            scanStatusLabel = "",
            scanErrorMessage =
              "QR tidak dikenali oleh riwayat lokal aplikasi ini. QR dari perangkat lain tidak dapat dibaca informasinya.",
            isPaused = true,
          )
        }
        return@launch
      }

      when (val parsed = SnipExamPayload.parseScannedPayload(rawText)) {
        is QrScanParseResult.Valid -> {
          val urlPart = rawText.substringBefore("|EG|").trim()
          _scanState.update {
            it.copy(
              scannedSubject = "",
              scannedClassName = "",
              scannedUrl = urlPart.ifBlank { null },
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
              scannedSubject = "",
              scannedClassName = "",
              scannedUrl = null,
              scannedExitCode = null,
              scanStatusLabel = "",
              scanErrorMessage = "QR tidak dikenali oleh riwayat lokal aplikasi ini.",
              isPaused = true,
            )
          }
        }
        is QrScanParseResult.IncompleteOrInvalid -> {
          _scanState.update {
            it.copy(
              scannedSubject = "",
              scannedClassName = "",
              scannedUrl = null,
              scannedExitCode = null,
              scanStatusLabel = "",
              scanErrorMessage = parsed.message,
              isPaused = true,
            )
          }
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
        _scanState.update { it.copy(isPaused = false) }
        onQrScannedRaw(decodedText)
      } else {
        _scanState.update {
          it.copy(
            scannedSubject = "",
            scannedClassName = "",
            scannedUrl = null,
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
        scannedSubject = "",
        scannedClassName = "",
        scannedUrl = null,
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
        scannedSubject = "",
        scannedClassName = "",
        scannedUrl = null,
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
    viewModelScope.launch {
      val bitmap =
        exportRepository.decodeSampledBitmap(
          archivePath = entity.localArchivePath,
          uriString = entity.imageUri,
          maxDimPx = 1024,
        )
      if (bitmap != null) {
        val title =
          listOf(entity.subject, entity.className)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { entity.fileName }
        _historyState.update {
          it.copy(previewBitmap = bitmap, previewEntity = entity, previewTitle = title)
        }
      } else {
        _historyState.update {
          it.copy(snackbarMessage = "Gambar QR tidak tersedia di penyimpanan maupun galeri.")
        }
      }
    }
  }

  fun closeHistoryImagePreview() {
    _historyState.update {
      it.copy(previewBitmap = null, previewEntity = null, previewTitle = null)
    }
  }

  fun downloadHistoryImage(entity: QrHistoryEntity) {
    if (_historyState.value.isBusy) return
    _historyState.update { it.copy(isBusy = true) }
    viewModelScope.launch {
      val result =
        exportRepository.saveArchiveOrUriToGallery(
          archivePath = entity.localArchivePath,
          existingGalleryUri = entity.imageUri,
          fileName = entity.fileName,
        )
      result
        .onSuccess { uri ->
          historyRepository.updateEntry(
            id = entity.id,
            fileName = entity.fileName,
            saveStatus = "Tersimpan di Galeri",
            imageUri = uri.toString(),
            resolutionPx = entity.resolutionPx,
            usedLogo = entity.usedLogo,
          )
          _historyState.update { state ->
            val updatedPreview =
              if (state.previewEntity?.id == entity.id) {
                state.previewEntity.copy(
                  saveStatus = "Tersimpan di Galeri",
                  imageUri = uri.toString(),
                )
              } else {
                state.previewEntity
              }
            state.copy(
              isBusy = false,
              previewEntity = updatedPreview,
              snackbarMessage = "QR berhasil diunduh ke Pictures/SnipExam QR (${entity.fileName})",
            )
          }
        }
        .onFailure { error ->
          _historyState.update {
            it.copy(
              isBusy = false,
              snackbarMessage =
                "Gagal mengunduh QR: ${error.localizedMessage ?: "Gambar tidak ditemukan"}",
            )
          }
        }
    }
  }

  fun shareHistoryImage(entity: QrHistoryEntity) {
    if (_historyState.value.isBusy) return
    _historyState.update { it.copy(isBusy = true) }
    viewModelScope.launch {
      val shareResult =
        exportRepository.createShareableQrUriFromArchiveOrUri(
          archivePath = entity.localArchivePath,
          existingGalleryUri = entity.imageUri,
          fileName = entity.fileName,
        )
      shareResult
        .onSuccess { uri ->
          _historyState.update { it.copy(isBusy = false, shareUriEvent = uri) }
        }
        .onFailure { error ->
          _historyState.update {
            it.copy(
              isBusy = false,
              snackbarMessage =
                "Gagal membagikan QR: ${error.localizedMessage ?: "File gambar tidak tersedia"}",
            )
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
      exportRepository.deleteArchiveFile(target.localArchivePath)
      historyRepository.deleteById(target.id)
      _historyState.update { state ->
        val closePreview = state.previewEntity?.id == target.id
        state.copy(
          pendingDeleteItem = null,
          previewBitmap = if (closePreview) null else state.previewBitmap,
          previewEntity = if (closePreview) null else state.previewEntity,
          previewTitle = if (closePreview) null else state.previewTitle,
          snackbarMessage = "Riwayat dihapus.",
        )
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
      exportRepository.clearAllArchives()
      historyThumbnailCache.clear()
      historyRepository.clearAll()
      _historyState.update {
        it.copy(
          showClearAllDialog = false,
          previewBitmap = null,
          previewEntity = null,
          previewTitle = null,
          snackbarMessage = "Semua riwayat telah dibersihkan.",
        )
      }
    }
  }

  fun consumeHistorySnackbar() {
    _historyState.update { it.copy(snackbarMessage = null) }
  }

  private fun formatDateLabel(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(millis))
}
