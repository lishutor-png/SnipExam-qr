package com.example.domain

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

/**
 * Pinned S1 public key configuration matching the student SnipExam app (Key ID: A1).
 * No private key is ever stored in the QR Generator project.
 */
object S1KeyProvider {

  const val KEY_ID = "A1"

  // Raw 65-byte uncompressed P-256 EC point (0x04 || X(32) || Y(32)), Base64 URL-safe no padding.
  const val PUBLIC_KEY_POINT_B64U =
    "BLOJcJ4MAoSf5oz-EtHbOgrGXmJK6pJ8CiMEmot_R_MNrxQq4M-M_zChcpRftg4T31EPxp-QVUlz8w2hzexagKU"

  private const val UNCOMPRESSED_POINT_BYTES = 65
  private const val COORDINATE_BYTES = 32
  private const val UNCOMPRESSED_PREFIX: Byte = 0x04

  val ecParameterSpec: ECParameterSpec by lazy {
    val params = AlgorithmParameters.getInstance("EC")
    params.init(ECGenParameterSpec("secp256r1"))
    params.getParameterSpec(ECParameterSpec::class.java)
  }

  fun loadPinnedPublicKey(): ECPublicKey = decodeUncompressedP256Point(PUBLIC_KEY_POINT_B64U)

  fun decodeUncompressedP256Point(base64UrlNoPad: String): ECPublicKey {
    val rawPoint = Snx1CryptoEngine.decodeBase64UrlNoPad(base64UrlNoPad)
    require(rawPoint.size == UNCOMPRESSED_POINT_BYTES) {
      "Public key ECDH P-256 harus 65 byte (ditemukan ${rawPoint.size} byte)."
    }
    require(rawPoint[0] == UNCOMPRESSED_PREFIX) {
      "Format point ECDH P-256 harus uncompressed (awalan 0x04)."
    }

    val xBytes = rawPoint.copyOfRange(1, 1 + COORDINATE_BYTES)
    val yBytes = rawPoint.copyOfRange(1 + COORDINATE_BYTES, UNCOMPRESSED_POINT_BYTES)
    val point = ECPoint(BigInteger(1, xBytes), BigInteger(1, yBytes))
    val keySpec = ECPublicKeySpec(point, ecParameterSpec)
    return KeyFactory.getInstance("EC").generatePublic(keySpec) as ECPublicKey
  }

  fun encodeUncompressedP256Point(publicKey: ECPublicKey): String {
    val point = publicKey.w
    val out = ByteArray(UNCOMPRESSED_POINT_BYTES)
    out[0] = UNCOMPRESSED_PREFIX
    copyUnsignedFixed32(point.affineX, out, 1)
    copyUnsignedFixed32(point.affineY, out, 1 + COORDINATE_BYTES)
    return Snx1CryptoEngine.encodeBase64UrlNoPad(out)
  }

  private fun copyUnsignedFixed32(value: BigInteger, dest: ByteArray, destOffset: Int) {
    val raw = value.toByteArray()
    val srcOffset = if (raw.size > COORDINATE_BYTES && raw[0] == 0.toByte()) 1 else 0
    val len = minOf(COORDINATE_BYTES, raw.size - srcOffset)
    val padding = COORDINATE_BYTES - len
    System.arraycopy(raw, srcOffset, dest, destOffset + padding, len)
  }
}
