package com.example.domain

import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Parameter kontrak wire-format S1 hasil audit SnipExam siswa (Key ID: A1):
 * - ECDH P-256 (secp256r1): raw 32-byte big-endian X-coordinate shared secret (tanpa SHA-256 / prefix / suffix)
 * - HKDF-SHA256 (RFC 5869): IKM = 32-byte raw shared secret, Salt = 16-byte raw salt, Info = "SNIPEXAM-S1-AES256GCM|A1", Output = 32 byte
 * - AES-256-GCM: 12-byte raw nonce, 128-bit tag, ciphertext || tag16
 * - AAD: UTF-8 dari "S1.<KEY_ID>.<EPHEMERAL_PUBLIC_KEY>.<SALT>" (4 segmen, TANPA nonce)
 * - Envelope: "S1.<KEY_ID>.<EPHEMERAL_PUBLIC_KEY>.<SALT>.<NONCE>.<CIPHERTEXT>" (Base64URL tanpa padding)
 */
object S1WireContract {
  const val VERSION_PREFIX = "S1"
  const val FIELD_SEPARATOR = "."

  const val ECDH_SHARED_SECRET_BYTES = 32
  const val HKDF_SALT_BYTES = 16
  const val GCM_NONCE_BYTES = 12
  const val GCM_TAG_BITS = 128
  const val GCM_TAG_BYTES = 16

  const val HKDF_INFO_PREFIX = "SNIPEXAM-S1-AES256GCM"
  const val HKDF_INFO_A1 = "SNIPEXAM-S1-AES256GCM|A1"

  fun buildHkdfInfo(keyId: String = S1KeyProvider.KEY_ID): ByteArray =
    "$HKDF_INFO_PREFIX|$keyId".toByteArray(Charsets.UTF_8)

  fun buildHeaderAad(keyId: String, ephemeralPubB64u: String, saltB64u: String): ByteArray =
    "$VERSION_PREFIX$FIELD_SEPARATOR$keyId$FIELD_SEPARATOR$ephemeralPubB64u$FIELD_SEPARATOR$saltB64u"
      .toByteArray(Charsets.UTF_8)

  const val PLAINTEXT_JSON_VERSION = 1

  /**
   * Format plaintext wajib S1:
   * {"v":1,"u":"<URL_UJIAN>","c":"<KODE_KELUAR>"}
   * - `v`: integer 1
   * - `u`: String URL HTTPS tervalidasi
   * - `c`: String kode keluar (angka nol di depan dipertahankan)
   */
  fun serializePlaintext(examUrl: String, exitCode: String): String {
    val urlCheck = SnipExamPayload.validateExamUrl(examUrl)
    require(urlCheck is UrlValidationResult.Valid) {
      (urlCheck as? UrlValidationResult.Invalid)?.message ?: "URL ujian tidak valid."
    }
    val codeCheck = SnipExamPayload.validateExitCode(exitCode, MIN_EXIT_CODE_LENGTH)
    require(codeCheck is ExitCodeValidationResult.Valid) {
      (codeCheck as? ExitCodeValidationResult.Invalid)?.message ?: "Kode keluar tidak valid."
    }
    return buildString {
      append("{\"v\":")
      append(PLAINTEXT_JSON_VERSION)
      append(",\"u\":\"")
      appendJsonEscaped(urlCheck.normalizedUrl, this)
      append("\",\"c\":\"")
      appendJsonEscaped(codeCheck.code, this)
      append("\"}")
    }
  }

  private fun appendJsonEscaped(value: String, out: StringBuilder) {
    for (ch in value) {
      when (ch) {
        '"' -> out.append("\\\"")
        '\\' -> out.append("\\\\")
        '\b' -> out.append("\\b")
        '\u000C' -> out.append("\\f")
        '\n' -> out.append("\\n")
        '\r' -> out.append("\\r")
        '\t' -> out.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            out.append("\\u")
            out.append(ch.code.toString(16).padStart(4, '0'))
          } else {
            out.append(ch)
          }
        }
      }
    }
  }

  // Tetap false sampai QR hasil generator terkonfirmasi lolos dekripsi langsung oleh proyek SnipExam siswa.
  const val IS_STUDENT_CONTRACT_VERIFIED = false
}

/**
 * S1 encryption engine using ECDH P-256 + HKDF-SHA256 + AES-256-GCM.
 * Generates a fresh ephemeral P-256 keypair, random 16-byte salt, and random 12-byte nonce per QR.
 */
object S1CryptoEngine {

  private const val AES_KEY_BYTES = 32
  private const val HMAC_SHA256 = "HmacSHA256"
  private val secureRandom = SecureRandom()

  fun encryptPayload(
    examUrl: String,
    exitCode: String,
    recipientPublicKey: ECPublicKey = S1KeyProvider.loadPinnedPublicKey(),
    keyId: String = S1KeyProvider.KEY_ID,
  ): String {
    val cleanKeyId = Snx1CryptoEngine.validateKeyId(keyId)

    // 1. Fresh ephemeral ECDH P-256 (secp256r1) keypair per QR
    val keyPairGen = KeyPairGenerator.getInstance("EC")
    keyPairGen.initialize(S1KeyProvider.ecParameterSpec, secureRandom)
    val ephemeralKeyPair = keyPairGen.generateKeyPair()
    val ephemeralPublic = ephemeralKeyPair.public as ECPublicKey
    val ephemeralPubB64u = S1KeyProvider.encodeUncompressedP256Point(ephemeralPublic)

    // 2. ECDH shared secret: raw 32-byte big-endian X coordinate (no SHA-256, no prefix/suffix)
    val keyAgreement = KeyAgreement.getInstance("ECDH")
    keyAgreement.init(ephemeralKeyPair.private)
    keyAgreement.doPhase(recipientPublicKey, true)
    val sharedSecret = keyAgreement.generateSecret()
    require(sharedSecret.size == S1WireContract.ECDH_SHARED_SECRET_BYTES) {
      "ECDH shared secret harus 32 byte (ditemukan ${sharedSecret.size} byte)."
    }

    // 3. Random 16-byte raw salt & HKDF-SHA256 -> 32-byte AES-256 key
    val salt = ByteArray(S1WireContract.HKDF_SALT_BYTES)
    secureRandom.nextBytes(salt)
    val aesKeyBytes =
      hkdfSha256(
        ikm = sharedSecret,
        salt = salt,
        info = S1WireContract.buildHkdfInfo(cleanKeyId),
        outputLength = AES_KEY_BYTES,
      )

    // 4. Random 12-byte raw nonce + AES-256-GCM (128-bit tag, ciphertext || tag16)
    // AAD = UTF-8("S1.<KEY_ID>.<EPHEMERAL_PUBLIC_KEY>.<SALT>"), without nonce
    val nonce = ByteArray(S1WireContract.GCM_NONCE_BYTES)
    secureRandom.nextBytes(nonce)

    val saltB64u = Snx1CryptoEngine.encodeBase64UrlNoPad(salt)
    val nonceB64u = Snx1CryptoEngine.encodeBase64UrlNoPad(nonce)
    val aad = S1WireContract.buildHeaderAad(cleanKeyId, ephemeralPubB64u, saltB64u)

    val plaintext = S1WireContract.serializePlaintext(examUrl, exitCode)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
      Cipher.ENCRYPT_MODE,
      SecretKeySpec(aesKeyBytes, "AES"),
      GCMParameterSpec(S1WireContract.GCM_TAG_BITS, nonce),
    )
    cipher.updateAAD(aad)
    val ciphertextWithTag = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    val cipherB64u = Snx1CryptoEngine.encodeBase64UrlNoPad(ciphertextWithTag)

    // Clear ephemeral arrays locally
    sharedSecret.fill(0)
    aesKeyBytes.fill(0)

    return listOf(
      S1WireContract.VERSION_PREFIX,
      cleanKeyId,
      ephemeralPubB64u,
      saltB64u,
      nonceB64u,
      cipherB64u,
    ).joinToString(S1WireContract.FIELD_SEPARATOR)
  }

  fun isValidS1Envelope(rawPayload: String): Boolean {
    val parts = rawPayload.split(S1WireContract.FIELD_SEPARATOR)
    if (parts.size != 6) return false
    if (parts[0] != S1WireContract.VERSION_PREFIX) return false
    if (parts[1].isBlank()) return false

    return try {
      val ephemPub = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[2])
      val salt = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[3])
      val nonce = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[4])
      val cipherWithTag = Snx1CryptoEngine.decodeBase64UrlNoPad(parts[5])
      ephemPub.size == 65 &&
        ephemPub[0] == 0x04.toByte() &&
        salt.size == S1WireContract.HKDF_SALT_BYTES &&
        nonce.size == S1WireContract.GCM_NONCE_BYTES &&
        cipherWithTag.size > S1WireContract.GCM_TAG_BYTES
    } catch (_: Exception) {
      false
    }
  }

  fun hkdfSha256(
    ikm: ByteArray,
    salt: ByteArray,
    info: ByteArray,
    outputLength: Int,
  ): ByteArray {
    // RFC 5869 Extract: PRK = HMAC-SHA256(salt, IKM)
    val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
    val extractMac = Mac.getInstance(HMAC_SHA256)
    extractMac.init(SecretKeySpec(effectiveSalt, HMAC_SHA256))
    val prk = extractMac.doFinal(ikm)

    // RFC 5869 Expand
    val hashLen = 32
    val blocks = (outputLength + hashLen - 1) / hashLen
    val okm = ByteArray(outputLength)
    var previousT = ByteArray(0)
    var offset = 0

    try {
      for (counter in 1..blocks) {
        val expandMac = Mac.getInstance(HMAC_SHA256)
        expandMac.init(SecretKeySpec(prk, HMAC_SHA256))
        expandMac.update(previousT)
        expandMac.update(info)
        expandMac.update(counter.toByte())
        previousT = expandMac.doFinal()
        val copyLen = minOf(hashLen, outputLength - offset)
        System.arraycopy(previousT, 0, okm, offset, copyLen)
        offset += copyLen
      }
    } finally {
      prk.fill(0)
      previousT.fill(0)
    }
    return okm
  }
}
