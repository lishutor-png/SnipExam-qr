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
  fun oneTimeKeySetupGeneratesValidRsa3072X509AndPkcs8PemWithSnip2026V1() {
    val pair = Snx1CryptoEngine.generateRsa3072KeyPairPem()
    assertEquals("SNIP2026V1", pair.keyId)
    assertTrue(pair.publicKeyPem.startsWith("-----BEGIN PUBLIC KEY-----"))
    assertTrue(pair.publicKeyPem.endsWith("-----END PUBLIC KEY-----"))
    assertTrue(pair.privateKeyPem.startsWith("-----BEGIN PRIVATE KEY-----"))
    assertTrue(pair.privateKeyPem.endsWith("-----END PRIVATE KEY-----"))

    val pubKey = Snx1CryptoEngine.parseRsa3072PublicKey(pair.publicKeyPem).getOrThrow()
    val privKey = Snx1CryptoEngine.parseRsa3072PrivateKeyPkcs8(pair.privateKeyPem).getOrThrow()
    assertEquals(3072, pubKey.modulus.bitLength())
    assertEquals(3072, privKey.modulus.bitLength())

    val plaintext = "https://docs.google.com/forms/d/e/1FAIpQLScExample/viewform|EG|004921"
    val envelope1 = Snx1CryptoEngine.encryptPayload(plaintext, pubKey, pair.keyId)
    val envelope2 = Snx1CryptoEngine.encryptPayload(plaintext, pubKey, pair.keyId)

    assertNotEquals(envelope1, envelope2)
    assertTrue(Snx1CryptoEngine.isValidSnx1Envelope(envelope1))

    val parts = envelope1.split('.')
    assertEquals("SNX1", parts[0])
    assertEquals("SNIP2026V1", parts[1])

    val wrappedKey = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[2])
    val nonce = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[3])
    val cipherAndTag = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[4])

    assertEquals(384, wrappedKey.size)
    assertEquals(12, nonce.size)

    val rsaDecrypt = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
    val oaepParams =
      OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
    rsaDecrypt.init(Cipher.DECRYPT_MODE, privKey, oaepParams)
    val aesKeyBytes = rsaDecrypt.doFinal(wrappedKey)
    assertEquals(32, aesKeyBytes.size)

    val gcmDecrypt = Cipher.getInstance("AES/GCM/NoPadding")
    gcmDecrypt.init(
      Cipher.DECRYPT_MODE,
      SecretKeySpec(aesKeyBytes, "AES"),
      GCMParameterSpec(128, nonce),
    )
    val decryptedPlaintext = String(gcmDecrypt.doFinal(cipherAndTag), Charsets.UTF_8)
    assertEquals(plaintext, decryptedPlaintext)
  }

  @Test
  fun snx1KeyParserRequiresRsa3072() {
    val rsa2048 = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val base64 = java.util.Base64.getEncoder().encodeToString((rsa2048.public as RSAPublicKey).encoded)
    val pem2048 = "-----BEGIN PUBLIC KEY-----\n$base64\n-----END PUBLIC KEY-----"

    assertTrue(Snx1CryptoEngine.parseRsa3072PublicKey(pem2048).isFailure)
    assertTrue(Snx1CryptoEngine.parseRsa3072PublicKey("invalid-key-data").isFailure)
    assertTrue(Snx1CryptoEngine.parseRsa3072PrivateKeyPkcs8("invalid-private-key").isFailure)
  }

  @Test
  fun snx1EnvelopeValidationAndSha256Matching() {
    val pair = Snx1CryptoEngine.generateRsa3072KeyPairPem()
    val pubKey = Snx1CryptoEngine.parseRsa3072PublicKey(pair.publicKeyPem).getOrThrow()
    val envelope =
      Snx1CryptoEngine.encryptPayload(
        plaintextPayload = "https://forms.office.com/r/abc123|EG|0192",
        rsaPublicKey = pubKey,
        keyId = Snx1CryptoEngine.DEFAULT_KEY_ID,
      )

    val hash1 = Snx1CryptoEngine.sha256Hex(envelope)
    val hash2 = Snx1CryptoEngine.sha256Hex(envelope)
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)

    val foreignEnvelope =
      Snx1CryptoEngine.encryptPayload(
        plaintextPayload = "https://forms.office.com/r/abc123|EG|0192",
        rsaPublicKey = pubKey,
        keyId = Snx1CryptoEngine.DEFAULT_KEY_ID,
      )
    assertNotEquals(hash1, Snx1CryptoEngine.sha256Hex(foreignEnvelope))

    assertFalse(Snx1CryptoEngine.isValidSnx1Envelope("SNX1.bad"))
    assertFalse(Snx1CryptoEngine.isValidSnx1Envelope("https://forms.google.com/a|EG|1234"))
  }
}
