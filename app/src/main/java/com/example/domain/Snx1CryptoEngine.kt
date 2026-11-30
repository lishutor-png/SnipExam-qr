package com.example.domain

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

data class GeneratedRsaKeyPairPem(
  val keyId: String,
  val publicKeyPem: String,
  val privateKeyPem: String,
)

/**
 * SNX1 encrypted QR payload engine:
 * - AES-256-GCM (fresh random 256-bit key per QR, 12-byte nonce, 128-bit auth tag)
 * - RSA-3072 with OAEP SHA-256 (MGF1 SHA-256)
 * - Base64 URL-safe without padding
 * - Compact envelope: SNX1.<keyId>.<wrappedAesKeyB64u>.<nonceB64u>.<ciphertextWithTagB64u>
 *
 * NOTE: The QR Generator stores ONLY the RSA-3072 public key; no private key is ever persisted
 * in this app.
 */
object Snx1CryptoEngine {

  const val VERSION_PREFIX = "SNX1"
  const val DEFAULT_KEY_ID = "SNIP2026V1"
  const val AES_KEY_BITS = 256
  const val GCM_NONCE_BYTES = 12
  const val GCM_TAG_BITS = 128
  const val GCM_TAG_BYTES = 16
  const val RSA_REQUIRED_BITS = 3072

  private val secureRandom = SecureRandom()

  fun generateRsa3072KeyPairPem(keyId: String = DEFAULT_KEY_ID): GeneratedRsaKeyPairPem {
    val cleanKeyId = validateKeyId(keyId)
    val generator = KeyPairGenerator.getInstance("RSA")
    generator.initialize(RSA_REQUIRED_BITS, secureRandom)
    val keyPair = generator.generateKeyPair()

    val rsaPublic =
      keyPair.public as? RSAPublicKey
        ?: throw IllegalStateException("Gagal menghasilkan RSA Public Key yang valid.")
    require(rsaPublic.modulus.bitLength() == RSA_REQUIRED_BITS) {
      "Kunci RSA yang dihasilkan bukan $RSA_REQUIRED_BITS bit."
    }

    val publicPem = formatPem("PUBLIC KEY", rsaPublic.encoded)
    val privatePem = formatPem("PRIVATE KEY", keyPair.private.encoded)
    return GeneratedRsaKeyPairPem(
      keyId = cleanKeyId,
      publicKeyPem = publicPem,
      privateKeyPem = privatePem,
    )
  }

  fun parseRsa3072PublicKey(pemOrBase64: String): Result<RSAPublicKey> = runCatching {
    val sanitized =
      pemOrBase64
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replace("\\s+".toRegex(), "")
        .trim()

    require(sanitized.isNotEmpty()) { "Public key tidak boleh kosong." }

    val derBytes = decodeBase64Flexible(sanitized)
    val keySpec = X509EncodedKeySpec(derBytes)
    val publicKey =
      KeyFactory.getInstance("RSA").generatePublic(keySpec) as? RSAPublicKey
        ?: throw IllegalArgumentException("Kunci bukan format RSA Public Key X.509 yang valid.")

    val bitLength = publicKey.modulus.bitLength()
    require(bitLength == RSA_REQUIRED_BITS) {
      "Panjang kunci RSA harus $RSA_REQUIRED_BITS bit (terdeteksi $bitLength bit)."
    }

    publicKey
  }

  fun parseRsa3072PrivateKeyPkcs8(pemOrBase64: String): Result<RSAPrivateKey> = runCatching {
    val sanitized =
      pemOrBase64
        .replace("-----BEGIN PRIVATE KEY-----", "")
        .replace("-----END PRIVATE KEY-----", "")
        .replace("\\s+".toRegex(), "")
        .trim()

    require(sanitized.isNotEmpty()) { "Private key tidak boleh kosong." }

    val derBytes = decodeBase64Flexible(sanitized)
    val keySpec = PKCS8EncodedKeySpec(derBytes)
    val privateKey =
      KeyFactory.getInstance("RSA").generatePrivate(keySpec) as? RSAPrivateKey
        ?: throw IllegalArgumentException("Kunci bukan format RSA Private Key PKCS#8 yang valid.")

    val bitLength = privateKey.modulus.bitLength()
    require(bitLength == RSA_REQUIRED_BITS) {
      "Panjang private key RSA harus $RSA_REQUIRED_BITS bit (terdeteksi $bitLength bit)."
    }

    privateKey
  }

  private fun formatPem(typeLabel: String, derBytes: ByteArray): String {
    val base64 = encodeBase64Standard(derBytes)
    return buildString {
      appendLine("-----BEGIN $typeLabel-----")
      var idx = 0
      while (idx < base64.length) {
        val end = minOf(idx + 64, base64.length)
        appendLine(base64.substring(idx, end))
        idx = end
      }
      append("-----END $typeLabel-----")
    }
  }

  fun validateKeyId(keyId: String): String {
    val trimmed = keyId.trim()
    require(trimmed.isNotEmpty()) { "Key ID tidak boleh kosong." }
    require(!trimmed.contains('.') && !trimmed.any { it.isWhitespace() }) {
      "Key ID tidak boleh mengandung titik (.) atau spasi."
    }
    return trimmed
  }

  fun encryptPayload(
    plaintextPayload: String,
    rsaPublicKey: RSAPublicKey,
    keyId: String,
  ): String {
    val cleanKeyId = validateKeyId(keyId)
    require(rsaPublicKey.modulus.bitLength() == RSA_REQUIRED_BITS) {
      "RSA public key harus $RSA_REQUIRED_BITS bit."
    }

    // 1. Fresh random AES-256 key per QR
    val keyGen = KeyGenerator.getInstance("AES")
    keyGen.init(AES_KEY_BITS, secureRandom)
    val aesKey = keyGen.generateKey()

    // 2. Random 12-byte GCM nonce
    val nonce = ByteArray(GCM_NONCE_BYTES)
    secureRandom.nextBytes(nonce)

    // 3. AES-256-GCM with 128-bit authentication tag
    val aesCipher = Cipher.getInstance("AES/GCM/NoPadding")
    aesCipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, nonce))
    val ciphertextWithTag = aesCipher.doFinal(plaintextPayload.toByteArray(Charsets.UTF_8))

    // 4. Wrap AES key with RSA-3072 OAEP SHA-256 (MGF1 SHA-256)
    val rsaCipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
    val oaepParams =
      OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
    rsaCipher.init(Cipher.ENCRYPT_MODE, rsaPublicKey, oaepParams)
    val wrappedKey = rsaCipher.doFinal(aesKey.encoded)

    val wrappedKeyB64u = encodeBase64UrlNoPad(wrappedKey)
    val nonceB64u = encodeBase64UrlNoPad(nonce)
    val cipherB64u = encodeBase64UrlNoPad(ciphertextWithTag)

    return "$VERSION_PREFIX.$cleanKeyId.$wrappedKeyB64u.$nonceB64u.$cipherB64u"
  }

  fun isValidSnx1Envelope(rawPayload: String): Boolean {
    if (!rawPayload.startsWith("$VERSION_PREFIX.")) return false
    val parts = rawPayload.split('.')
    if (parts.size != 5) return false
    if (parts[0] != VERSION_PREFIX) return false
    if (parts[1].isBlank()) return false

    return try {
      val wrappedKey = decodeBase64UrlNoPad(parts[2])
      val nonce = decodeBase64UrlNoPad(parts[3])
      val cipherWithTag = decodeBase64UrlNoPad(parts[4])
      wrappedKey.size == RSA_REQUIRED_BITS / 8 &&
        nonce.size == GCM_NONCE_BYTES &&
        cipherWithTag.size > GCM_TAG_BYTES
    } catch (_: Exception) {
      false
    }
  }

  fun sha256Hex(rawPayload: String): String = sha256Hex(rawPayload.toByteArray(Charsets.UTF_8))

  fun sha256Hex(data: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(data)
    val hex = StringBuilder(digest.size * 2)
    for (b in digest) {
      val v = b.toInt() and 0xFF
      if (v < 0x10) hex.append('0')
      hex.append(v.toString(16))
    }
    return hex.toString()
  }

  // RFC 4648 URL-safe Base64 without padding (works identically on Android API 24+ & JVM tests).
  private const val B64URL_ALPHABET =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
  private const val B64STD_ALPHABET =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

  private fun encodeBase64Standard(data: ByteArray): String {
    val out = StringBuilder(((data.size + 2) / 3) * 4)
    var i = 0
    while (i < data.size) {
      val b0 = data[i++].toInt() and 0xFF
      val hasB1 = i < data.size
      val b1 = if (hasB1) data[i++].toInt() and 0xFF else 0
      val hasB2 = i < data.size
      val b2 = if (hasB2) data[i++].toInt() and 0xFF else 0

      out.append(B64STD_ALPHABET[b0 ushr 2])
      out.append(B64STD_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
      out.append(if (hasB1) B64STD_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
      out.append(if (hasB2) B64STD_ALPHABET[b2 and 0x3F] else '=')
    }
    return out.toString()
  }

  fun encodeBase64UrlNoPad(data: ByteArray): String {
    val out = StringBuilder((data.size * 4 + 2) / 3)
    var i = 0
    while (i < data.size) {
      val b0 = data[i++].toInt() and 0xFF
      val hasB1 = i < data.size
      val b1 = if (hasB1) data[i++].toInt() and 0xFF else 0
      val hasB2 = i < data.size
      val b2 = if (hasB2) data[i++].toInt() and 0xFF else 0

      out.append(B64URL_ALPHABET[b0 ushr 2])
      out.append(B64URL_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
      if (hasB1) {
        out.append(B64URL_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
      }
      if (hasB2) {
        out.append(B64URL_ALPHABET[b2 and 0x3F])
      }
    }
    return out.toString()
  }

  fun decodeBase64UrlNoPad(input: String): ByteArray {
    require(input.isNotEmpty() && !input.contains('=')) { "Invalid Base64URL input." }
    val normalized = input.map { c ->
      when (c) {
        in 'A'..'Z', in 'a'..'z', in '0'..'9', '-', '_' -> c
        else -> throw IllegalArgumentException("Invalid Base64URL character.")
      }
    }
    val len = normalized.size
    require(len % 4 != 1) { "Invalid Base64URL length." }
    val outLen = (len * 3) / 4
    val out = ByteArray(outLen)
    var outIdx = 0
    var i = 0
    while (i < len) {
      val c0 = b64Val(normalized[i++])
      val c1 = b64Val(normalized[i++])
      val hasC2 = i < len
      val c2 = if (hasC2) b64Val(normalized[i++]) else 0
      val hasC3 = i < len
      val c3 = if (hasC3) b64Val(normalized[i++]) else 0

      out[outIdx++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
      if (hasC2) {
        out[outIdx++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
      }
      if (hasC3) {
        out[outIdx++] = (((c2 and 0x03) shl 6) or c3).toByte()
      }
    }
    return out
  }

  private fun decodeBase64Flexible(input: String): ByteArray {
    val clean = input.trimEnd('=')
    val urlSafe = clean.replace('+', '-').replace('/', '_')
    return decodeBase64UrlNoPad(urlSafe)
  }

  private fun b64Val(c: Char): Int =
    when (c) {
      in 'A'..'Z' -> c - 'A'
      in 'a'..'z' -> c - 'a' + 26
      in '0'..'9' -> c - '0' + 52
      '-' -> 62
      '_' -> 63
      else -> throw IllegalArgumentException("Invalid Base64URL character.")
    }
}
