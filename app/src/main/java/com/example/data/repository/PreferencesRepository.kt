package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.Snx1CryptoEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.snipExamDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "snipexam_qr_prefs")

data class Snx1KeyConfig(
  val keyId: String = Snx1CryptoEngine.DEFAULT_KEY_ID,
  val publicKeyPem: String = "",
  val isSetupCompleted: Boolean = false,
  val createdAtMillis: Long = 0L,
) {
  val isConfigured: Boolean
    get() = isSetupCompleted && keyId.isNotBlank() && publicKeyPem.isNotBlank()
}

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val MIN_EXIT_CODE_LENGTH_KEY = intPreferencesKey("min_exit_code_length")
    val DEFAULT_RESOLUTION_PX_KEY = intPreferencesKey("default_resolution_px")
    val PREFER_USE_LOGO_KEY = booleanPreferencesKey("prefer_use_logo")
    val LAST_EXPORT_DATE_KEY = stringPreferencesKey("last_export_date")
    val DAILY_EXPORT_SEQ_KEY = intPreferencesKey("daily_export_seq")
    val SNX1_KEY_ID = stringPreferencesKey("snx1_key_id")
    val SNX1_PUBLIC_KEY_PEM = stringPreferencesKey("snx1_public_key_pem")
    val SNX1_SETUP_COMPLETED = booleanPreferencesKey("snx1_setup_completed")
    val SNX1_KEY_CREATED_AT = longPreferencesKey("snx1_key_created_at")
  }

  val minExitCodeLength: Flow<Int> =
    context.snipExamDataStore.data.map { prefs ->
      maxOf(MIN_EXIT_CODE_LENGTH, prefs[Keys.MIN_EXIT_CODE_LENGTH_KEY] ?: MIN_EXIT_CODE_LENGTH)
    }

  val defaultResolutionPx: Flow<Int> =
    context.snipExamDataStore.data.map { prefs ->
      val res = prefs[Keys.DEFAULT_RESOLUTION_PX_KEY] ?: 2048
      if (res in listOf(2048, 3000, 4096)) res else 2048
    }

  val preferUseLogo: Flow<Boolean> =
    context.snipExamDataStore.data.map { prefs -> prefs[Keys.PREFER_USE_LOGO_KEY] ?: true }

  val snx1KeyConfig: Flow<Snx1KeyConfig> =
    context.snipExamDataStore.data.map { prefs ->
      val storedId = prefs[Keys.SNX1_KEY_ID].orEmpty().ifBlank { Snx1CryptoEngine.DEFAULT_KEY_ID }
      val storedPem = prefs[Keys.SNX1_PUBLIC_KEY_PEM].orEmpty()
      val completed = prefs[Keys.SNX1_SETUP_COMPLETED] ?: false
      val createdAt = prefs[Keys.SNX1_KEY_CREATED_AT] ?: 0L
      Snx1KeyConfig(
        keyId = storedId,
        publicKeyPem = storedPem,
        isSetupCompleted = completed,
        createdAtMillis = createdAt,
      )
    }

  suspend fun setMinExitCodeLength(length: Int) {
    val clamped = maxOf(MIN_EXIT_CODE_LENGTH, minOf(12, length))
    context.snipExamDataStore.edit { prefs -> prefs[Keys.MIN_EXIT_CODE_LENGTH_KEY] = clamped }
  }

  suspend fun setDefaultResolutionPx(resolutionPx: Int) {
    val valid = if (resolutionPx in listOf(2048, 3000, 4096)) resolutionPx else 2048
    context.snipExamDataStore.edit { prefs -> prefs[Keys.DEFAULT_RESOLUTION_PX_KEY] = valid }
  }

  suspend fun setPreferUseLogo(useLogo: Boolean) {
    context.snipExamDataStore.edit { prefs -> prefs[Keys.PREFER_USE_LOGO_KEY] = useLogo }
  }

  /**
   * Persists ONLY the Key ID, RSA-3072 X.509 Public Key PEM, and setup completion flag.
   * Private keys are never persisted by PreferencesRepository.
   */
  suspend fun saveGeneratedSnx1Setup(
    keyId: String,
    publicKeyPem: String,
    createdAtMillis: Long,
  ) {
    context.snipExamDataStore.edit { prefs ->
      prefs[Keys.SNX1_KEY_ID] = keyId.trim()
      prefs[Keys.SNX1_PUBLIC_KEY_PEM] = publicKeyPem.trim()
      prefs[Keys.SNX1_SETUP_COMPLETED] = true
      prefs[Keys.SNX1_KEY_CREATED_AT] = createdAtMillis
    }
  }

  suspend fun resetSnx1Setup() {
    context.snipExamDataStore.edit { prefs ->
      prefs.remove(Keys.SNX1_KEY_ID)
      prefs.remove(Keys.SNX1_PUBLIC_KEY_PEM)
      prefs[Keys.SNX1_SETUP_COMPLETED] = false
      prefs.remove(Keys.SNX1_KEY_CREATED_AT)
    }
  }

  suspend fun nextDailySequence(dateStr: String): Int {
    var nextSeq = 1
    context.snipExamDataStore.edit { prefs ->
      val lastDate = prefs[Keys.LAST_EXPORT_DATE_KEY]
      val currentSeq = prefs[Keys.DAILY_EXPORT_SEQ_KEY] ?: 0
      nextSeq = if (lastDate == dateStr) currentSeq + 1 else 1
      prefs[Keys.LAST_EXPORT_DATE_KEY] = dateStr
      prefs[Keys.DAILY_EXPORT_SEQ_KEY] = nextSeq
    }
    return nextSeq
  }
}
