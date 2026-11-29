package com.example

import com.example.domain.ExamPlatform
import com.example.domain.ExitCodeValidationResult
import com.example.domain.QrScanParseResult
import com.example.domain.SnipExamPayload
import com.example.domain.UrlValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun payloadPreservesFormatAndLeadingZeros() {
    val url = "https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform"
    val exitCode = "004921"

    val urlResult = SnipExamPayload.validateExamUrl(url)
    val codeResult = SnipExamPayload.validateExitCode(exitCode, 4)

    assertTrue(urlResult is UrlValidationResult.Valid)
    assertEquals(ExamPlatform.GOOGLE_FORMS, (urlResult as UrlValidationResult.Valid).platform)
    assertTrue(codeResult is ExitCodeValidationResult.Valid)

    val payload = SnipExamPayload.buildPayload(urlResult.normalizedUrl, (codeResult as ExitCodeValidationResult.Valid).code)
    assertEquals("https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform|EG|004921", payload)

    val parsed = SnipExamPayload.parseScannedPayload(payload)
    assertTrue(parsed is QrScanParseResult.Valid)
    assertEquals("004921", (parsed as QrScanParseResult.Valid).exitCode)
  }

  @Test
  fun rejectsNonHttpsAndInvalidQr() {
    assertTrue(SnipExamPayload.validateExamUrl("http://forms.office.com/r/abc") is UrlValidationResult.Invalid)
    assertTrue(SnipExamPayload.validateExitCode("123", 4) is ExitCodeValidationResult.Invalid)
    assertTrue(SnipExamPayload.parseScannedPayload("https://example.com") is QrScanParseResult.NotSnipExamQr)
  }
}
