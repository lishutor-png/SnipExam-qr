package com.example

import com.example.domain.ExamPlatform
import com.example.domain.ExitCodeValidationResult
import com.example.domain.QrScanParseResult
import com.example.domain.SnipExamPayload
import com.example.domain.Snx1CryptoEngine
import com.example.domain.UrlValidationResult
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
  fun snx1KeyParserRequiresRsa3072AndAcceptsPem() {
    val rsa3072 = generateTestRsaKeyPair(3072)
    val pem = encodePublicKeyPem(rsa3072.public as RSAPublicKey)

    val parsed = Snx1CryptoEngine.parseRsa3072PublicKey(pem)
    assertTrue(parsed.isSuccess)
    assertEquals(3072, parsed.getOrThrow().modulus.bitLength())

    val rsa2048 = generateTestRsaKeyPair(2048)
    val pem2048 = encodePublicKeyPem(rsa2048.public as RSAPublicKey)
    assertTrue(Snx1CryptoEngine.parseRsa3072PublicKey(pem2048).isFailure)
    assertTrue(Snx1CryptoEngine.parseRsa3072PublicKey("invalid-key-data").isFailure)
  }

  @Test
  fun snx1EncryptsWithFreshAesKeyNonceOaepSha256AndRoundTrips() {
    val keyPair = generateTestRsaKeyPair(3072)
    val rsaPublicKey = keyPair.public as RSAPublicKey
    val plaintext = "https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform|EG|004921"
    val keyId = "snx-student-k1"

    val envelope1 = Snx1CryptoEngine.encryptPayload(plaintext, rsaPublicKey, keyId)
    val envelope2 = Snx1CryptoEngine.encryptPayload(plaintext, rsaPublicKey, keyId)

    // Fresh random AES-256 key and 12-byte nonce per QR -> distinct ciphertexts
    assertNotEquals(envelope1, envelope2)
    assertTrue(Snx1CryptoEngine.isValidSnx1Envelope(envelope1))
    assertTrue(Snx1CryptoEngine.isValidSnx1Envelope(envelope2))
    assertFalse(envelope1.contains('='))
    assertFalse(envelope1.contains('+'))
    assertFalse(envelope1.contains('/'))

    val parts = envelope1.split('.')
    assertEquals(5, parts.size)
    assertEquals("SNX1", parts[0])
    assertEquals(keyId, parts[1])

    val wrappedKey = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[2])
    val nonce = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[3])
    val cipherAndTag = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[4])

    assertEquals(384, wrappedKey.size) // 3072-bit RSA wrapped key
    assertEquals(12, nonce.size) // 12-byte GCM nonce

    // Simulate separate student app decrypting with its RSA-3072 private key (OAEP SHA-256)
    val rsaDecrypt = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
    val oaepParams =
      OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
    rsaDecrypt.init(Cipher.DECRYPT_MODE, keyPair.private, oaepParams)
    val aesKeyBytes = rsaDecrypt.doFinal(wrappedKey)
    assertEquals(32, aesKeyBytes.size) // 256-bit AES key

    val gcmDecrypt = Cipher.getInstance("AES/GCM/NoPadding")
    gcmDecrypt.init(
      Cipher.DECRYPT_MODE,
      SecretKeySpec(aesKeyBytes, "AES"),
      GCMParameterSpec(128, nonce),
    )
    val decryptedPlaintext = String(gcmDecrypt.doFinal(cipherAndTag), Charsets.UTF_8)
    assertEquals(plaintext, decryptedPlaintext)

    val parsed = SnipExamPayload.parseScannedPayload(decryptedPlaintext)
    assertTrue(parsed is QrScanParseResult.Valid)
    assertEquals("004921", (parsed as QrScanParseResult.Valid).exitCode)
  }

  @Test
  fun snx1EnvelopeValidationAndSha256Matching() {
    val keyPair = generateTestRsaKeyPair(3072)
    val pubKey = keyPair.public as RSAPublicKey
    val envelope =
      Snx1CryptoEngine.encryptPayload(
        plaintextPayload = "https://forms.office.com/r/abc123|EG|0192",
        rsaPublicKey = pubKey,
        keyId = "k1",
      )

    val hash1 = Snx1CryptoEngine.sha256Hex(envelope)
    val hash2 = Snx1CryptoEngine.sha256Hex(envelope)
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)

    // Foreign / modified payload gets a different SHA-256 and won't match local record
    val foreignEnvelope =
      Snx1CryptoEngine.encryptPayload(
        plaintextPayload = "https://forms.office.com/r/abc123|EG|0192",
        rsaPublicKey = pubKey,
        keyId = "k1",
      )
    assertNotEquals(hash1, Snx1CryptoEngine.sha256Hex(foreignEnvelope))

    assertFalse(Snx1CryptoEngine.isValidSnx1Envelope("SNX1.bad"))
    assertFalse(Snx1CryptoEngine.isValidSnx1Envelope("https://forms.google.com/a|EG|1234"))
  }

  private fun generateTestRsaKeyPair(bits: Int) =
    KeyPairGenerator.getInstance("RSA").apply { initialize(bits) }.generateKeyPair()

  private fun encodePublicKeyPem(publicKey: RSAPublicKey): String {
    val base64 = java.util.Base64.getEncoder().encodeToString(publicKey.encoded)
    return buildString {
      appendLine("-----BEGIN PUBLIC KEY-----")
      base64.chunked(64).forEach { appendLine(it) }
      append("-----END PUBLIC KEY-----")
    }
  }
}
