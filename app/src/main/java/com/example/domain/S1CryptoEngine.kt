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
 * Parameter kontrak wire-format S1 yang WAJIB dicocokkan 1:1 dengan implementasi di proyek
 * SnipExam siswa (`S1Crypto.kt`, `S1KeyProvider.kt`, dan `QrExamParser.kt`) sebelum dinyatakan
 * kompatibel.
 *
 * TODO(S1-SYNC): Ketiga file referensi SnipExam siswa belum tersedia di repositori Generator ini.
 * Verifikasi dan sesuaikan konstanta di bawah ini dengan kode SnipExam siswa sebelum produksi!
 */
object S1WireContract {
  // TODO(S1-SYNC): Cocokkan prefix, pemisah, dan urutan field payload pada QrExamParser.kt siswa.
  const val VERSION_PREFIX = "S1"
  const val FIELD_SEPARATOR = "."

  // TODO(S1-SYNC): Cocokkan panjang salt HKDF pada S1Crypto.kt siswa (mis. 16 atau 32 byte).
  const val HKDF_SALT_BYTES = 16

  // TODO(S1-SYNC): Cocokkan panjang nonce AES-GCM pada S1Crypto.kt siswa (umumnya 12 byte).
  const val GCM_NONCE_BYTES = 12
  const val GCM_TAG_BITS = 128

  // TODO(S1-SYNC): Cocokkan nilai info HKDF-SHA256 persis byte-per-byte dengan S1Crypto.kt siswa.
  const val HKDF_INFO_STRING = "SNIPEXAM-S1-AES256GCM"

  // TODO(S1-SYNC): Cocokkan format AAD AES-GCM (header terautentikasi) dengan S1Crypto.kt siswa.
  fun buildHeaderAad(keyId: String, ephemeralPubB64u: String, saltB64u: String, nonceB64u: String): ByteArray =
    "$VERSION_PREFIX$FIELD_SEPARATOR$keyId$FIELD_SEPARATOR$ephemeralPubB64u$FIELD_SEPARATOR$saltB64u$FIELD_SEPARATOR$nonceB64u"
      .toByteArray(Charsets.UTF_8)

  // TODO(S1-SYNC): Cocokkan serialisasi plaintext di dalam AES-GCM dengan QrExamParser.kt siswa.
  fun serializePlaintext(examUrl: String, exitCode: String): String =
    SnipExamPayload.buildPayload(examUrl, exitCode)

  const val IS_STUDENT_CONTRACT_VERIFIED = false
}

/**
 * S1 encryption engine using ECDH P-256 + HKDF-SHA256 + AES-256-GCM.
 * Generates a fresh ephemeral P-256 keypair, random salt, and random nonce for every QR.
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
    // 1. Fresh ephemeral ECDH P-256 keypair per QR
    val keyPairGen = KeyPairGenerator.getInstance("EC")
    keyPairGen.initialize(S1KeyProvider.ecParameterSpec, secureRandom)
    val ephemeralKeyPair = keyPairGen.generateKeyPair()
    val ephemeralPublic = ephemeralKeyPair.public as ECPublicKey
    val ephemeralPubB64u = S1KeyProvider.encodeUncompressedP256Point(ephemeralPublic)

    // 2. ECDH shared secret
    val keyAgreement = KeyAgreement.getInstance("ECDH")
    keyAgreement.init(ephemeralKeyPair.private)
    keyAgreement.doPhase(recipientPublicKey, true)
    val sharedSecret = keyAgreement.generateSecret()

    // 3. Random salt & HKDF-SHA256 -> 32-byte AES-256 key
    val salt = ByteArray(S1WireContract.HKDF_SALT_BYTES)
    secureRandom.nextBytes(salt)
    val aesKeyBytes =
      hkdfSha256(
        ikm = sharedSecret,
        salt = salt,
        info = S1WireContract.HKDF_INFO_STRING.toByteArray(Charsets.UTF_8),
        outputLength = AES_KEY_BYTES,
      )

    // 4. Random GCM nonce + AES-256-GCM with authenticated header AAD
    val nonce = ByteArray(S1WireContract.GCM_NONCE_BYTES)
    secureRandom.nextBytes(nonce)

    val saltB64u = Snx1CryptoEngine.encodeBase64UrlNoPad(salt)
    val nonceB64u = Snx1CryptoEngine.encodeBase64UrlNoPad(nonce)
    val aad = S1WireContract.buildHeaderAad(keyId, ephemeralPubB64u, saltB64u, nonceB64u)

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

    // TODO(S1-SYNC): Pastikan urutan field ini sama persis dengan S1Crypto.kt & QrExamParser.kt siswa.
    return listOf(
      S1WireContract.VERSION_PREFIX,
      keyId,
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
        cipherWithTag.size > S1WireContract.GCM_TAG_BITS / 8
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
    return okm
  }
}
