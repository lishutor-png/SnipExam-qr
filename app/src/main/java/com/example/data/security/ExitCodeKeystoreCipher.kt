package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ProtectedExitCode(
  val ivBase64: String,
  val ciphertextBase64: String,
)

/**
 * Protects locally cached exit codes using an Android Keystore AES-256-GCM key.
 */
object ExitCodeKeystoreCipher {

  private const val ANDROID_KEYSTORE = "AndroidKeyStore"
  private const val KEY_ALIAS = "snipexam_local_exit_code_aes_key"
  private const val AES_GCM_NO_PADDING = "AES/GCM/NoPadding"
  private const val GCM_TAG_BITS = 128

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGen =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()
    keyGen.init(spec)
    return keyGen.generateKey()
  }

  fun encrypt(exitCode: String): ProtectedExitCode {
    val secretKey = getOrCreateKey()
    val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey)
    val iv = cipher.iv
    val encrypted = cipher.doFinal(exitCode.toByteArray(Charsets.UTF_8))
    return ProtectedExitCode(
      ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
      ciphertextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
    )
  }

  fun decrypt(ivBase64: String, ciphertextBase64: String): String? {
    return try {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      val secretKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey ?: return null
      val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
      val cipherBytes = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
      val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
      cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plainBytes = cipher.doFinal(cipherBytes)
      String(plainBytes, Charsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }
}
