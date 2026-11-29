package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.MIN_EXIT_CODE_LENGTH
import com.example.domain.Snx1CryptoEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.snipExamDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "snipexam_qr_prefs")

data class Snx1KeyConfig(
  val keyId: String,
  val publicKeyPem: String,
) {
  val isConfigured: Boolean
    get() = keyId.isNotBlank() && publicKeyPem.isNotBlank()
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
      val storedId = prefs[Keys.SNX1_KEY_ID].orEmpty()
      val storedPem = prefs[Keys.SNX1_PUBLIC_KEY_PEM].orEmpty()
      if (storedId.isNotBlank() && storedPem.isNotBlank()) {
        Snx1KeyConfig(storedId, storedPem)
      } else {
        Snx1KeyConfig(
          Snx1CryptoEngine.BUNDLED_STUDENT_KEY_ID,
          Snx1CryptoEngine.BUNDLED_STUDENT_PUBLIC_KEY_PEM,
        )
      }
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

  suspend fun saveSnx1KeyConfig(keyId: String, publicKeyPem: String) {
    context.snipExamDataStore.edit { prefs ->
      prefs[Keys.SNX1_KEY_ID] = keyId.trim()
      prefs[Keys.SNX1_PUBLIC_KEY_PEM] = publicKeyPem.trim()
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
