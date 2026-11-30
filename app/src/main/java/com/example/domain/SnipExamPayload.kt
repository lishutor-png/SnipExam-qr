package com.example.domain

import java.net.URI
import java.util.Locale

const val PAYLOAD_SEPARATOR = "|EG|"
const val MIN_EXIT_CODE_LENGTH = 4

enum class ExamPlatform(val label: String) {
  GOOGLE_FORMS("Google Forms"),
  MICROSOFT_FORMS("Microsoft Forms"),
  OTHER_HTTPS("Tautan HTTPS"),
}

sealed interface UrlValidationResult {
  data class Valid(val normalizedUrl: String, val platform: ExamPlatform) : UrlValidationResult

  data class Invalid(val message: String) : UrlValidationResult
}

sealed interface ExitCodeValidationResult {
  data class Valid(val code: String) : ExitCodeValidationResult

  data class Invalid(val message: String) : ExitCodeValidationResult
}

sealed interface QrScanParseResult {
  data class Valid(val exitCode: String) : QrScanParseResult

  data class NotSnipExamQr(val message: String) : QrScanParseResult

  data class IncompleteOrInvalid(val message: String) : QrScanParseResult
}

sealed interface TextFieldValidationResult {
  data class Valid(val value: String) : TextFieldValidationResult

  data class Invalid(val message: String) : TextFieldValidationResult
}

object SnipExamPayload {

  fun validateSubject(rawInput: String): TextFieldValidationResult {
    val trimmed = rawInput.trim()
    return if (trimmed.isEmpty()) {
      TextFieldValidationResult.Invalid("Mata pelajaran wajib diisi.")
    } else {
      TextFieldValidationResult.Valid(trimmed)
    }
  }

  fun validateClassName(rawInput: String): TextFieldValidationResult {
    val trimmed = rawInput.trim()
    return if (trimmed.isEmpty()) {
      TextFieldValidationResult.Invalid("Kelas wajib diisi.")
    } else {
      TextFieldValidationResult.Valid(trimmed)
    }
  }

  fun validateExamUrl(rawInput: String): UrlValidationResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return UrlValidationResult.Invalid("Link ujian tidak boleh kosong.")
    }
    if (trimmed.any { it.isWhitespace() }) {
      return UrlValidationResult.Invalid("Link ujian tidak boleh mengandung spasi.")
    }
    if (trimmed.contains(PAYLOAD_SEPARATOR)) {
      return UrlValidationResult.Invalid("Link ujian tidak boleh mengandung teks '|EG|'.")
    }

    val lower = trimmed.lowercase(Locale.ROOT)
    if (lower.startsWith("http://")) {
      return UrlValidationResult.Invalid("Link ujian harus menggunakan protokol HTTPS (https://).")
    }
    if (!lower.startsWith("https://")) {
      return UrlValidationResult.Invalid("Link ujian harus diawali dengan https://")
    }

    val uri =
      try {
        URI(trimmed)
      } catch (_: Exception) {
        return UrlValidationResult.Invalid("Format URL tidak valid.")
      }

    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    val host = uri.host?.lowercase(Locale.ROOT)
    if (scheme != "https" || host.isNullOrBlank()) {
      return UrlValidationResult.Invalid("Format URL HTTPS tidak valid.")
    }
    if (!host.contains('.') || host.startsWith('.') || host.endsWith('.') || host.contains("..")) {
      return UrlValidationResult.Invalid("Nama domain pada URL tidak valid.")
    }

    val platform = detectPlatform(host, uri.rawPath.orEmpty().lowercase(Locale.ROOT))
    return UrlValidationResult.Valid(normalizedUrl = trimmed, platform = platform)
  }

  fun detectPlatform(host: String, pathLower: String): ExamPlatform {
    return when {
      host == "forms.gle" ||
        (host == "docs.google.com" && pathLower.contains("/forms")) ||
        host.endsWith(".forms.gle") -> ExamPlatform.GOOGLE_FORMS
      host == "forms.office.com" ||
        host == "forms.microsoft.com" ||
        host == "forms.cloud.microsoft" ||
        host.endsWith(".forms.office.com") -> ExamPlatform.MICROSOFT_FORMS
      else -> ExamPlatform.OTHER_HTTPS
    }
  }

  fun validateExitCode(rawInput: String, requiredMinLength: Int = MIN_EXIT_CODE_LENGTH): ExitCodeValidationResult {
    val minLen = maxOf(MIN_EXIT_CODE_LENGTH, requiredMinLength)
    if (rawInput.isEmpty()) {
      return ExitCodeValidationResult.Invalid("Kode keluar tidak boleh kosong.")
    }
    if (!rawInput.all { it in '0'..'9' }) {
      return ExitCodeValidationResult.Invalid("Kode keluar hanya boleh berisi angka (0-9).")
    }
    if (rawInput.length < minLen) {
      return ExitCodeValidationResult.Invalid("Kode keluar minimal $minLen digit angka.")
    }
    // Leading zeros are preserved strictly because we keep the original String.
    return ExitCodeValidationResult.Valid(rawInput)
  }

  fun buildPayload(validHttpsUrl: String, exitCode: String): String {
    return "$validHttpsUrl$PAYLOAD_SEPARATOR$exitCode"
  }

  fun parseScannedPayload(rawContent: String): QrScanParseResult {
    val separatorIndex = rawContent.indexOf(PAYLOAD_SEPARATOR)
    if (separatorIndex < 0) {
      return QrScanParseResult.NotSnipExamQr("QR bukan QR SnipExam yang valid")
    }

    val urlPart = rawContent.substring(0, separatorIndex)
    val exitCodePart = rawContent.substring(separatorIndex + PAYLOAD_SEPARATOR.length)

    if (urlPart.isBlank() || exitCodePart.isBlank()) {
      return QrScanParseResult.IncompleteOrInvalid("Format QR SnipExam tidak lengkap.")
    }

    val urlCheck = validateExamUrl(urlPart)
    val codeCheck = validateExitCode(exitCodePart, MIN_EXIT_CODE_LENGTH)

    return if (urlCheck is UrlValidationResult.Valid && codeCheck is ExitCodeValidationResult.Valid) {
      // Return ONLY exit code; never expose URL or raw payload.
      QrScanParseResult.Valid(exitCode = codeCheck.code)
    } else {
      QrScanParseResult.IncompleteOrInvalid("Format QR SnipExam tidak lengkap atau tidak valid.")
    }
  }
}
