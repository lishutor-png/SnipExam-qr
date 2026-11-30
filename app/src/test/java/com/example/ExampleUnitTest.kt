package com.example

import com.example.domain.ExamPlatform
import com.example.domain.ExitCodeValidationResult
import com.example.domain.QrScanParseResult
import com.example.domain.S1CryptoEngine
import com.example.domain.S1KeyProvider
import com.example.domain.S1WireContract
import com.example.domain.SnipExamPayload
import com.example.domain.Snx1CryptoEngine
import com.example.domain.TextFieldValidationResult
import com.example.domain.UrlValidationResult
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun payloadAndFormValidationPreservesLeadingZeros() {
    assertTrue(SnipExamPayload.validateSubject(" ") is TextFieldValidationResult.Invalid)
    assertTrue(SnipExamPayload.validateSubject("Matematika") is TextFieldValidationResult.Valid)
    assertTrue(SnipExamPayload.validateClassName("") is TextFieldValidationResult.Invalid)
    assertTrue(SnipExamPayload.validateClassName("XI IPA 1") is TextFieldValidationResult.Valid)

    val url = "https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform"
    val exitCode = "004921"

    val urlResult = SnipExamPayload.validateExamUrl(url)
    val codeResult = SnipExamPayload.validateExitCode(exitCode, 4)

    assertTrue(urlResult is UrlValidationResult.Valid)
    assertEquals(ExamPlatform.GOOGLE_FORMS, (urlResult as UrlValidationResult.Valid).platform)
    assertTrue(codeResult is ExitCodeValidationResult.Valid)

    val payload =
      SnipExamPayload.buildPayload(
        urlResult.normalizedUrl,
        (codeResult as ExitCodeValidationResult.Valid).code,
      )
    assertEquals("https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform|EG|004921", payload)

    val parsed = SnipExamPayload.parseScannedPayload(payload)
    assertTrue(parsed is QrScanParseResult.Valid)
    assertEquals("004921", (parsed as QrScanParseResult.Valid).exitCode)
  }

  @Test
  fun rejectsNonHttpsAndInvalidQr() {
    assertTrue(
      SnipExamPayload.validateExamUrl("http://forms.office.com/r/abc")
        is UrlValidationResult.Invalid
    )
    assertTrue(SnipExamPayload.validateExitCode("123", 4) is ExitCodeValidationResult.Invalid)
    assertTrue(
      SnipExamPayload.parseScannedPayload("https://example.com") is QrScanParseResult.NotSnipExamQr
    )
  }

  @Test
  fun pinnedA1PublicKeyDecodesAsValid65ByteUncompressedP256Point() {
    val rawBytes = Snx1CryptoEngine.decodeBase64UrlNoPad(S1KeyProvider.PUBLIC_KEY_POINT_B64U)
    assertEquals(65, rawBytes.size)
    assertEquals(0x04.toByte(), rawBytes[0])

    val ecPub = S1KeyProvider.loadPinnedPublicKey()
    assertEquals(S1KeyProvider.PUBLIC_KEY_POINT_B64U, S1KeyProvider.encodeUncompressedP256Point(ecPub))
  }

  @Test
  fun s1EcdhHkdfAesGcmProducesFreshPayloadsAndRoundTripsWithRecipientPrivateKey() {
    val recipientPair =
      KeyPairGenerator.getInstance("EC").apply { initialize(S1KeyProvider.ecParameterSpec) }.generateKeyPair()
    val recipientPub = recipientPair.public as ECPublicKey
    val url = "https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform"
    val exitCode = "004921"

    val payload1 =
      S1CryptoEngine.encryptPayload(
        examUrl = url,
        exitCode = exitCode,
        recipientPublicKey = recipientPub,
        keyId = S1KeyProvider.KEY_ID,
      )
    val payload2 =
      S1CryptoEngine.encryptPayload(
        examUrl = url,
        exitCode = exitCode,
        recipientPublicKey = recipientPub,
        keyId = S1KeyProvider.KEY_ID,
      )

    // Fresh ephemeral ECDH keypair, salt, and nonce per QR
    assertNotEquals(payload1, payload2)
    assertTrue(S1CryptoEngine.isValidS1Envelope(payload1))
    assertTrue(S1CryptoEngine.isValidS1Envelope(payload2))

    val parts = payload1.split(S1WireContract.FIELD_SEPARATOR)
    assertEquals(6, parts.size)
    assertEquals("S1", parts[0])
    assertEquals("A1", parts[1])

    val ephemPub = S1KeyProvider.decodeUncompressedP256Point(parts[2])
    val salt = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[3])
    val nonce = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[4])
    val cipherAndTag = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[5])

    val keyAgreement = KeyAgreement.getInstance("ECDH")
    keyAgreement.init(recipientPair.private)
    keyAgreement.doPhase(ephemPub, true)
    val sharedSecret = keyAgreement.generateSecret()

    val aesKeyBytes =
      S1CryptoEngine.hkdfSha256(
        ikm = sharedSecret,
        salt = salt,
        info = S1WireContract.HKDF_INFO_STRING.toByteArray(Charsets.UTF_8),
        outputLength = 32,
      )

    val aad = S1WireContract.buildHeaderAad(parts[1], parts[2], parts[3], parts[4])
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
      Cipher.DECRYPT_MODE,
      SecretKeySpec(aesKeyBytes, "AES"),
      GCMParameterSpec(S1WireContract.GCM_TAG_BITS, nonce),
    )
    cipher.updateAAD(aad)
    val plaintext = String(cipher.doFinal(cipherAndTag), Charsets.UTF_8)

    assertEquals("$url|EG|$exitCode", plaintext)
    val parsed = SnipExamPayload.parseScannedPayload(plaintext)
    assertTrue(parsed is QrScanParseResult.Valid)
    assertEquals("004921", (parsed as QrScanParseResult.Valid).exitCode)
  }

  @Test
  fun sha256PayloadLookupRejectsModifiedOrForeignPayloads() {
    val envelope =
      S1CryptoEngine.encryptPayload(
        examUrl = "https://forms.office.com/r/abc123",
        exitCode = "0192",
      )
    val hash1 = Snx1CryptoEngine.sha256Hex(envelope)
    val hash2 = Snx1CryptoEngine.sha256Hex(envelope)
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)

    val otherEnvelope =
      S1CryptoEngine.encryptPayload(
        examUrl = "https://forms.office.com/r/abc123",
        exitCode = "0192",
      )
    assertNotEquals(hash1, Snx1CryptoEngine.sha256Hex(otherEnvelope))
    assertFalse(S1CryptoEngine.isValidS1Envelope("S1.A1.invalid"))
  }
}
