package com.example

import com.example.domain.S1CryptoEngine
import com.example.domain.S1KeyProvider
import com.example.domain.S1WireContract
import com.example.domain.SnipExamPayload
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class S1CryptoAuditTest {

  private val urlDecoder = Base64.getUrlDecoder()
  private val urlEncoderNoPad = Base64.getUrlEncoder().withoutPadding()

  @Test
  fun test1_pinnedPublicKeyA1MatchesExpectedSpkiSha256Fingerprint() {
    val rawPoint = urlDecoder.decode(S1KeyProvider.PUBLIC_KEY_POINT_B64U)
    assertEquals(65, rawPoint.size)
    assertEquals(0x04.toByte(), rawPoint[0])

    val x = BigInteger(1, rawPoint.copyOfRange(1, 33))
    val y = BigInteger(1, rawPoint.copyOfRange(33, 65))
    val ecSpec = S1KeyProvider.ecParameterSpec
    val independentPub =
      KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), ecSpec))
        as ECPublicKey

    val spkiDigest = MessageDigest.getInstance("SHA-256").digest(independentPub.encoded)
    val actualFingerprint = spkiDigest.joinToString("") { "%02x".format(it) }

    assertEquals(
      "7a02f907a5185b7b6f15ec27f78d79227b194f2a83c0c3aa6ddec0a81b0ed23e",
      actualFingerprint,
    )

    val providerPub = S1KeyProvider.loadPinnedPublicKey()
    assertArrayEquals(independentPub.encoded, providerPub.encoded)
    assertEquals(actualFingerprint, S1KeyProvider.computeSpkiSha256Fingerprint(providerPub))
  }

  @Test
  fun test2_payloadHasSixSegmentsNoPaddingAnd65ByteEphemeralKey() {
    val url = "https://docs.google.com/forms/d/e/1FAIpQLSfAuditExample/viewform"
    val exitCode = "007123"

    val payload1 = S1CryptoEngine.encryptPayload(examUrl = url, exitCode = exitCode)
    val payload2 = S1CryptoEngine.encryptPayload(examUrl = url, exitCode = exitCode)

    assertFalse(payload1.contains('='))
    assertFalse(payload1.contains('+'))
    assertFalse(payload1.contains('/'))

    val parts1 = payload1.split('.')
    val parts2 = payload2.split('.')
    assertEquals(6, parts1.size)
    assertEquals(6, parts2.size)
    assertEquals("S1", parts1[0])
    assertEquals("A1", parts1[1])

    // Fresh ephemeral keypair, salt, nonce, and ciphertext for every QR
    assertNotEquals(parts1[2], parts2[2])
    assertNotEquals(parts1[3], parts2[3])
    assertNotEquals(parts1[4], parts2[4])
    assertNotEquals(parts1[5], parts2[5])

    val ephemBytes = urlDecoder.decode(parts1[2])
    val saltBytes = urlDecoder.decode(parts1[3])
    val nonceBytes = urlDecoder.decode(parts1[4])
    val cipherAndTag = urlDecoder.decode(parts1[5])

    assertEquals(65, ephemBytes.size)
    assertEquals(0x04.toByte(), ephemBytes[0])
    assertEquals(16, saltBytes.size)
    assertEquals(12, nonceBytes.size)
    val expectedPlaintextLen =
      "{\"v\":1,\"u\":\"$url\",\"c\":\"$exitCode\"}".toByteArray(Charsets.UTF_8).size
    assertEquals(expectedPlaintextLen + 16, cipherAndTag.size)
  }

  @Test
  fun test3_ecdhSharedSecretMatchesIndependentP256CurveArithmetic() {
    val ecSpec = S1KeyProvider.ecParameterSpec
    val pinnedPubA1 = S1KeyProvider.loadPinnedPublicKey()
    val a1Point = pinnedPubA1.w

    // Test across multiple fresh ephemeral keypairs against pinned Public Key A1
    repeat(5) {
      val kp =
        KeyPairGenerator.getInstance("EC").apply { initialize(ecSpec) }.generateKeyPair()
      val priv = kp.private as ECPrivateKey
      val pub = kp.public as ECPublicKey

      // Sanity check independent curve math: d * G == pub.w
      val recomputedPub = scalarMultiplyP256(priv.s, ecSpec.generator)
      assertEquals(pub.w.affineX, recomputedPub.affineX)
      assertEquals(pub.w.affineY, recomputedPub.affineY)

      // JCA ECDH output
      val jcaAgreement = KeyAgreement.getInstance("ECDH")
      jcaAgreement.init(priv)
      jcaAgreement.doPhase(pinnedPubA1, true)
      val jcaSecret = jcaAgreement.generateSecret()

      // Independent pure-BigInteger scalar multiplication: (d_ephem * Q_A1).x as 32-byte big-endian
      val independentSharedPoint = scalarMultiplyP256(priv.s, a1Point)
      val independentSecret = toFixed32UnsignedBigEndian(independentSharedPoint.affineX)

      assertEquals(32, jcaSecret.size)
      assertArrayEquals(independentSecret, jcaSecret)

      // Ensure raw X-coordinate is NOT pre-hashed with SHA-256
      val shaOfSecret = MessageDigest.getInstance("SHA-256").digest(independentSecret)
      assertFalse(jcaSecret.contentEquals(shaOfSecret))
    }
  }

  @Test
  fun test4_hkdfSha256MatchesIndependentRfc5869AndEnforcesExactS1Parameters() {
    // RFC 5869 Appendix A.1 input vector (L = 42 multi-block)
    val ikmA1 = ByteArray(22) { 0x0b }
    val saltA1 = ByteArray(13) { it.toByte() }
    val infoA1 = ByteArray(10) { (0xf0 + it).toByte() }
    val expectedA1 = independentRfc5869HkdfSha256(ikmA1, saltA1, infoA1, 42)
    val actualA1 = S1CryptoEngine.hkdfSha256(ikmA1, saltA1, infoA1, 42)
    assertArrayEquals(expectedA1, actualA1)

    // RFC 5869 Appendix A.3 input vector (empty salt -> 32 zero bytes)
    val expectedA3 = independentRfc5869HkdfSha256(ikmA1, ByteArray(0), ByteArray(0), 42)
    val actualA3 = S1CryptoEngine.hkdfSha256(ikmA1, ByteArray(0), ByteArray(0), 42)
    assertArrayEquals(expectedA3, actualA3)

    // Exact S1 parameters: 32-byte raw secret, 16-byte raw salt, "SNIPEXAM-S1-AES256GCM|A1" -> 32-byte AES key
    val rawSecret32 = ByteArray(32) { (it + 1).toByte() }
    val rawSalt16 = ByteArray(16) { (0xA0 + it).toByte() }
    val s1Info = S1WireContract.buildHkdfInfo("A1")
    assertArrayEquals("SNIPEXAM-S1-AES256GCM|A1".toByteArray(Charsets.UTF_8), s1Info)

    val s1Key = S1CryptoEngine.hkdfSha256(rawSecret32, rawSalt16, s1Info, 32)
    val independentS1Key = independentRfc5869HkdfSha256(rawSecret32, rawSalt16, s1Info, 32)
    assertEquals(32, s1Key.size)
    assertArrayEquals(independentS1Key, s1Key)

    // Verify old incorrect info (without "|A1") and Base64-string salt produce different keys
    val wrongOldInfoKey =
      S1CryptoEngine.hkdfSha256(rawSecret32, rawSalt16, "SNIPEXAM-S1-AES256GCM".toByteArray(), 32)
    val wrongB64SaltKey =
      S1CryptoEngine.hkdfSha256(
        rawSecret32,
        urlEncoderNoPad.encodeToString(rawSalt16).toByteArray(Charsets.UTF_8),
        s1Info,
        32,
      )
    assertFalse(s1Key.contentEquals(wrongOldInfoKey))
    assertFalse(s1Key.contentEquals(wrongB64SaltKey))
  }

  @Test
  fun test5_aadMatchesFourSegmentStringByteForByteWithoutNonce() {
    val recipientKp =
      KeyPairGenerator.getInstance("EC")
        .apply { initialize(S1KeyProvider.ecParameterSpec) }
        .generateKeyPair()
    val recipientPub = recipientKp.public as ECPublicKey
    val url = "https://docs.google.com/forms/d/e/1FAIpQLSfAadAudit/viewform"
    val exitCode = "007123"

    val envelope =
      S1CryptoEngine.encryptPayload(
        examUrl = url,
        exitCode = exitCode,
        recipientPublicKey = recipientPub,
        keyId = "A1",
      )
    val parts = envelope.split('.')
    assertEquals(6, parts.size)

    val expectedAadStr = "S1.${parts[1]}.${parts[2]}.${parts[3]}"
    val expectedAadBytes = expectedAadStr.toByteArray(Charsets.UTF_8)
    val contractAadBytes = S1WireContract.buildHeaderAad(parts[1], parts[2], parts[3])

    assertArrayEquals(expectedAadBytes, contractAadBytes)
    assertEquals(3, expectedAadStr.count { it == '.' })
    assertFalse(expectedAadStr.contains(parts[4]))

    // Independent decryption using recipient private key + 4-segment AAD + "SNIPEXAM-S1-AES256GCM|A1"
    val ephemPubBytes = urlDecoder.decode(parts[2])
    val ephemPoint =
      ECPoint(
        BigInteger(1, ephemPubBytes.copyOfRange(1, 33)),
        BigInteger(1, ephemPubBytes.copyOfRange(33, 65)),
      )
    val ephemPub =
      KeyFactory.getInstance("EC")
        .generatePublic(ECPublicKeySpec(ephemPoint, S1KeyProvider.ecParameterSpec))
    val salt = urlDecoder.decode(parts[3])
    val nonce = urlDecoder.decode(parts[4])
    val cipherAndTag = urlDecoder.decode(parts[5])

    val ka = KeyAgreement.getInstance("ECDH")
    ka.init(recipientKp.private)
    ka.doPhase(ephemPub, true)
    val sharedSecret = ka.generateSecret()

    val aesKey =
      independentRfc5869HkdfSha256(
        ikm = sharedSecret,
        salt = salt,
        info = "SNIPEXAM-S1-AES256GCM|A1".toByteArray(Charsets.UTF_8),
        outputLength = 32,
      )

    // Succeeds with 4-segment AAD
    val gcm = Cipher.getInstance("AES/GCM/NoPadding")
    gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
    gcm.updateAAD(expectedAadBytes)
    val plaintext = String(gcm.doFinal(cipherAndTag), Charsets.UTF_8)
    assertEquals("{\"v\":1,\"u\":\"$url\",\"c\":\"$exitCode\"}", plaintext)

    // Fails with AEADBadTagException if nonce is wrongly appended to AAD (previous bug)
    val wrongAadWithNonce = "$expectedAadStr.${parts[4]}".toByteArray(Charsets.UTF_8)
    try {
      val badCipher = Cipher.getInstance("AES/GCM/NoPadding")
      badCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
      badCipher.updateAAD(wrongAadWithNonce)
      badCipher.doFinal(cipherAndTag)
      fail("Expected AEADBadTagException when nonce is included in AAD")
    } catch (_: AEADBadTagException) {
      // Expected
    }
  }

  @Test
  fun test6_aesGcmOutputsCiphertextFollowedBy16ByteTag() {
    val recipientKp =
      KeyPairGenerator.getInstance("EC")
        .apply { initialize(S1KeyProvider.ecParameterSpec) }
        .generateKeyPair()
    val url = "https://docs.google.com/forms/d/e/1FAIpQLSfTagOrderTest/viewform"
    val exitCode = "007123"
    val expectedPlaintext = "{\"v\":1,\"u\":\"$url\",\"c\":\"$exitCode\"}"
    val expectedPlaintextBytes = expectedPlaintext.toByteArray(Charsets.UTF_8)

    val envelope =
      S1CryptoEngine.encryptPayload(
        examUrl = url,
        exitCode = exitCode,
        recipientPublicKey = recipientKp.public as ECPublicKey,
        keyId = "A1",
      )
    val parts = envelope.split('.')
    val ephemPubBytes = urlDecoder.decode(parts[2])
    val ephemPub =
      KeyFactory.getInstance("EC").generatePublic(
        ECPublicKeySpec(
          ECPoint(
            BigInteger(1, ephemPubBytes.copyOfRange(1, 33)),
            BigInteger(1, ephemPubBytes.copyOfRange(33, 65)),
          ),
          S1KeyProvider.ecParameterSpec,
        )
      )
    val salt = urlDecoder.decode(parts[3])
    val nonce = urlDecoder.decode(parts[4])
    val cipherAndTag = urlDecoder.decode(parts[5])

    assertEquals(expectedPlaintextBytes.size + 16, cipherAndTag.size)
    val ciphertextOnly = cipherAndTag.copyOfRange(0, cipherAndTag.size - 16)
    val tagOnly = cipherAndTag.copyOfRange(cipherAndTag.size - 16, cipherAndTag.size)

    val ka = KeyAgreement.getInstance("ECDH")
    ka.init(recipientKp.private)
    ka.doPhase(ephemPub, true)
    val aesKey =
      independentRfc5869HkdfSha256(
        ikm = ka.generateSecret(),
        salt = salt,
        info = "SNIPEXAM-S1-AES256GCM|A1".toByteArray(Charsets.UTF_8),
        outputLength = 32,
      )

    // NIST SP 800-38D: GCM encrypts ciphertext using AES-CTR with J0 + 1 = nonce(12) || 0x00000002
    val ctrIv = ByteArray(16)
    System.arraycopy(nonce, 0, ctrIv, 0, 12)
    ctrIv[15] = 0x02.toByte()
    val ctrCipher = Cipher.getInstance("AES/CTR/NoPadding")
    ctrCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(ctrIv))
    val decryptedViaCtr = ctrCipher.doFinal(ciphertextOnly)

    assertArrayEquals(expectedPlaintextBytes, decryptedViaCtr)

    // Swapping tag16 || ciphertext MUST fail GCM authentication
    val reversed = tagOnly + ciphertextOnly
    try {
      val gcm = Cipher.getInstance("AES/GCM/NoPadding")
      gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
      gcm.updateAAD("S1.${parts[1]}.${parts[2]}.${parts[3]}".toByteArray(Charsets.UTF_8))
      gcm.doFinal(reversed)
      fail("Expected AEADBadTagException for reversed tag || ciphertext")
    } catch (_: AEADBadTagException) {
      // Expected
    }
  }

  @Test
  fun test7_generateSampleQrPayloadWithPinnedA1AndGoogleFormsAndLeadingZeroCode() {
    val googleFormsUrl = "https://docs.google.com/forms/d/e/1FAIpQLSfSnipExamAudit2026/viewform"
    val exitCode = "007123"

    val sampleEnvelope =
      S1CryptoEngine.encryptPayload(
        examUrl = googleFormsUrl,
        exitCode = exitCode,
        recipientPublicKey = S1KeyProvider.loadPinnedPublicKey(),
        keyId = S1KeyProvider.KEY_ID,
      )

    assertTrue(S1CryptoEngine.isValidS1Envelope(sampleEnvelope))
    val parts = sampleEnvelope.split('.')
    assertEquals(6, parts.size)
    assertEquals("S1", parts[0])
    assertEquals("A1", parts[1])

    val ephemBytes = urlDecoder.decode(parts[2])
    val saltBytes = urlDecoder.decode(parts[3])
    val nonceBytes = urlDecoder.decode(parts[4])
    val cipherAndTagBytes = urlDecoder.decode(parts[5])
    val plaintextLen =
      "{\"v\":1,\"u\":\"$googleFormsUrl\",\"c\":\"$exitCode\"}".toByteArray(Charsets.UTF_8).size

    assertEquals(65, ephemBytes.size)
    assertEquals(16, saltBytes.size)
    assertEquals(12, nonceBytes.size)
    assertEquals(plaintextLen + 16, cipherAndTagBytes.size)

    println("S1_AUDIT_DIAGNOSTIC:")
    println("  version=${parts[0]}")
    println("  keyId=${parts[1]}")
    println("  pinnedSpkiSha256=${S1KeyProvider.computeSpkiSha256Fingerprint(S1KeyProvider.loadPinnedPublicKey())}")
    println("  ephemeralPubBytes=${ephemBytes.size}")
    println("  saltBytes=${saltBytes.size}")
    println("  nonceBytes=${nonceBytes.size}")
    println("  ciphertextWithTagBytes=${cipherAndTagBytes.size}")
    println("  samplePayload=$sampleEnvelope")
  }

  @Test
  fun test8_decryptedPlaintextJsonHasExactKeysTypesAndPreservesLeadingZeros() {
    val recipientKp =
      KeyPairGenerator.getInstance("EC")
        .apply { initialize(S1KeyProvider.ecParameterSpec) }
        .generateKeyPair()
    val url = "https://docs.google.com/forms/d/e/1FAIpQLSfJsonSchemaAudit/viewform?usp=sf_link"
    val exitCode = "007123"

    val envelope =
      S1CryptoEngine.encryptPayload(
        examUrl = url,
        exitCode = exitCode,
        recipientPublicKey = recipientKp.public as ECPublicKey,
        keyId = "A1",
      )
    val parts = envelope.split('.')
    assertEquals(6, parts.size)

    val ephemBytes = urlDecoder.decode(parts[2])
    val ephemPub =
      KeyFactory.getInstance("EC").generatePublic(
        ECPublicKeySpec(
          ECPoint(
            BigInteger(1, ephemBytes.copyOfRange(1, 33)),
            BigInteger(1, ephemBytes.copyOfRange(33, 65)),
          ),
          S1KeyProvider.ecParameterSpec,
        )
      )
    val salt = urlDecoder.decode(parts[3])
    val nonce = urlDecoder.decode(parts[4])
    val cipherAndTag = urlDecoder.decode(parts[5])

    val ka = KeyAgreement.getInstance("ECDH")
    ka.init(recipientKp.private)
    ka.doPhase(ephemPub, true)
    val aesKey =
      independentRfc5869HkdfSha256(
        ikm = ka.generateSecret(),
        salt = salt,
        info = "SNIPEXAM-S1-AES256GCM|A1".toByteArray(Charsets.UTF_8),
        outputLength = 32,
      )

    val gcm = Cipher.getInstance("AES/GCM/NoPadding")
    gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
    gcm.updateAAD("S1.${parts[1]}.${parts[2]}.${parts[3]}".toByteArray(Charsets.UTF_8))
    val decryptedBytes = gcm.doFinal(cipherAndTag)
    val plaintext = String(decryptedBytes, Charsets.UTF_8)

    // Verify flat JSON object with exact keys ("v", "u", "c") and strict JSON value types
    val parsedFields = parseStrictFlatJsonObject(plaintext)
    assertEquals(setOf("v", "u", "c"), parsedFields.keys)
    assertFalse(parsedFields.containsKey("version"))
    assertFalse(parsedFields.containsKey("url"))
    assertFalse(parsedFields.containsKey("exitCode"))

    val vToken = parsedFields["v"]
    val uToken = parsedFields["u"]
    val cToken = parsedFields["c"]

    assertTrue("Property 'v' must be JSON integer, not string", vToken is JsonValue.IntNumber)
    assertEquals(1, (vToken as JsonValue.IntNumber).value)

    assertTrue("Property 'u' must be JSON string", uToken is JsonValue.Str)
    assertEquals(url, (uToken as JsonValue.Str).value)

    assertTrue(
      "Property 'c' must be JSON string (not integer) to preserve leading zeros",
      cToken is JsonValue.Str,
    )
    assertEquals("007123", (cToken as JsonValue.Str).value)
    assertEquals(6, cToken.value.length)
  }

  private sealed interface JsonValue {
    data class IntNumber(val value: Int) : JsonValue

    data class Str(val value: String) : JsonValue

    data object Other : JsonValue
  }

  private fun parseStrictFlatJsonObject(json: String): Map<String, JsonValue> {
    var i = 0
    fun skipWs() {
      while (i < json.length && json[i].isWhitespace()) i++
    }
    fun readString(): String {
      assertEquals('"', json[i++])
      val sb = StringBuilder()
      while (i < json.length) {
        val ch = json[i++]
        if (ch == '"') return sb.toString()
        if (ch == '\\') {
          val esc = json[i++]
          when (esc) {
            '"', '\\', '/' -> sb.append(esc)
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              val hex = json.substring(i, i + 4)
              i += 4
              sb.append(hex.toInt(16).toChar())
            }
            else -> fail("Invalid JSON escape: \\$esc")
          }
        } else {
          sb.append(ch)
        }
      }
      fail("Unterminated JSON string")
      error("unreachable")
    }
    fun readValue(): JsonValue {
      skipWs()
      val ch = json[i]
      return when {
        ch == '"' -> JsonValue.Str(readString())
        ch == '-' || ch in '0'..'9' -> {
          val start = i
          if (json[i] == '-') i++
          while (i < json.length && json[i] in '0'..'9') i++
          if (i < json.length && (json[i] == '.' || json[i] == 'e' || json[i] == 'E')) {
            fail("Expected integer for JSON field, found non-integer number")
          }
          JsonValue.IntNumber(json.substring(start, i).toInt())
        }
        else -> {
          fail("Unexpected nested object/array/literal at index $i")
          JsonValue.Other
        }
      }
    }

    skipWs()
    assertEquals('{', json[i++])
    val result = linkedMapOf<String, JsonValue>()
    skipWs()
    if (i < json.length && json[i] == '}') {
      i++
      skipWs()
      assertEquals(json.length, i)
      return result
    }
    while (true) {
      skipWs()
      val key = readString()
      assertFalse("Duplicate JSON key: $key", result.containsKey(key))
      skipWs()
      assertEquals(':', json[i++])
      result[key] = readValue()
      skipWs()
      when (json[i++]) {
        ',' -> continue
        '}' -> break
        else -> fail("Expected ',' or '}' in JSON object")
      }
    }
    skipWs()
    assertEquals(json.length, i)
    return result
  }

  private fun independentRfc5869HkdfSha256(
    ikm: ByteArray,
    salt: ByteArray,
    info: ByteArray,
    outputLength: Int,
  ): ByteArray {
    val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
    val prk =
      Mac.getInstance("HmacSHA256")
        .apply { init(SecretKeySpec(actualSalt, "HmacSHA256")) }
        .doFinal(ikm)

    val out = ByteArray(outputLength)
    var t = ByteArray(0)
    var offset = 0
    var counter = 1
    while (offset < outputLength) {
      val mac = Mac.getInstance("HmacSHA256")
      mac.init(SecretKeySpec(prk, "HmacSHA256"))
      mac.update(t)
      mac.update(info)
      mac.update(counter.toByte())
      t = mac.doFinal()
      val copyLen = minOf(t.size, outputLength - offset)
      System.arraycopy(t, 0, out, offset, copyLen)
      offset += copyLen
      counter++
    }
    return out
  }

  private fun scalarMultiplyP256(k: BigInteger, point: ECPoint): ECPoint {
    val curve = S1KeyProvider.ecParameterSpec.curve
    val p = (curve.field as ECFieldFp).p
    val a = curve.a
    var result: ECPoint? = null
    var addend: ECPoint? = point
    val nBits = k.bitLength()
    for (bit in 0 until nBits) {
      if (k.testBit(bit)) {
        result = addP256Points(result, addend, p, a)
      }
      addend = doubleP256Point(addend, p, a)
    }
    return result ?: ECPoint.POINT_INFINITY
  }

  private fun addP256Points(p1: ECPoint?, p2: ECPoint?, p: BigInteger, a: BigInteger): ECPoint? {
    if (p1 == null || p1 == ECPoint.POINT_INFINITY) return p2
    if (p2 == null || p2 == ECPoint.POINT_INFINITY) return p1
    if (p1.affineX == p2.affineX) {
      return if (p1.affineY == p2.affineY) {
        doubleP256Point(p1, p, a)
      } else {
        ECPoint.POINT_INFINITY
      }
    }
    val slope =
      p2.affineY.subtract(p1.affineY).mod(p)
        .multiply(p2.affineX.subtract(p1.affineX).mod(p).modInverse(p))
        .mod(p)
    val rx = slope.multiply(slope).subtract(p1.affineX).subtract(p2.affineX).mod(p)
    val ry = slope.multiply(p1.affineX.subtract(rx)).subtract(p1.affineY).mod(p)
    return ECPoint(rx, ry)
  }

  private fun doubleP256Point(pt: ECPoint?, p: BigInteger, a: BigInteger): ECPoint? {
    if (pt == null || pt == ECPoint.POINT_INFINITY) return pt
    if (pt.affineY == BigInteger.ZERO) return ECPoint.POINT_INFINITY
    val three = BigInteger.valueOf(3)
    val two = BigInteger.valueOf(2)
    val slope =
      three.multiply(pt.affineX.multiply(pt.affineX)).add(a).mod(p)
        .multiply(two.multiply(pt.affineY).mod(p).modInverse(p))
        .mod(p)
    val rx = slope.multiply(slope).subtract(two.multiply(pt.affineX)).mod(p)
    val ry = slope.multiply(pt.affineX.subtract(rx)).subtract(pt.affineY).mod(p)
    return ECPoint(rx, ry)
  }

  private fun toFixed32UnsignedBigEndian(value: BigInteger): ByteArray {
    val out = ByteArray(32)
    val raw = value.toByteArray()
    val srcOffset = if (raw.size > 32 && raw[0] == 0.toByte()) 1 else 0
    val len = minOf(32, raw.size - srcOffset)
    System.arraycopy(raw, srcOffset, out, 32 - len, len)
    return out
  }
}
