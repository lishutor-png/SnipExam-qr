package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.domain.Snx1CryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportedKeyFileInfo(
  val fileName: String,
  val displayLocation: String,
)

/**
 * Exports the generated PKCS#8 Private Key PEM file strictly on teacher request for transfer to
 * the student SnipExam project. Never logs or persists key material internally.
 */
class KeyExportRepository(private val context: Context) {

  companion object {
    const val DEFAULT_PRIVATE_KEY_FILE_NAME =
      "SnipExam_${Snx1CryptoEngine.DEFAULT_KEY_ID}_private_key.pem"
    private const val DOWNLOAD_SUBFOLDER = "SnipExam"
  }

  fun canDirectSaveToDownloadsWithoutPermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

  suspend fun exportPrivateKeyToDownloads(privateKeyPem: String): Result<ExportedKeyFileInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
          throw IllegalStateException("Gunakan pemilih folder untuk menyimpan file pada Android versi ini.")
        }
        val resolver = context.contentResolver
        val fileName = DEFAULT_PRIVATE_KEY_FILE_NAME
        val values =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/x-pem-file")
            put(
              MediaStore.Downloads.RELATIVE_PATH,
              "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBFOLDER",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
          }

        val uri =
          resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Gagal membuat file ekspor di folder Download.")

        try {
          resolver.openOutputStream(uri)?.use { out ->
            out.write(privateKeyPem.toByteArray(Charsets.UTF_8))
            out.flush()
          } ?: throw IllegalStateException("Tidak dapat menulis file Private Key.")

          val publishValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
          resolver.update(uri, publishValues, null, null)

          val resolvedName = queryDisplayName(uri) ?: fileName
          ExportedKeyFileInfo(
            fileName = resolvedName,
            displayLocation = "Download/$DOWNLOAD_SUBFOLDER/$resolvedName",
          )
        } catch (e: Exception) {
          resolver.delete(uri, null, null)
          throw e
        }
      }
    }

  suspend fun exportPrivateKeyToUri(
    uri: Uri,
    privateKeyPem: String,
  ): Result<ExportedKeyFileInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(privateKeyPem.toByteArray(Charsets.UTF_8))
          out.flush()
        } ?: throw IllegalStateException("Tidak dapat membuka lokasi tujuan untuk menulis file.")

        val resolvedName = queryDisplayName(uri) ?: DEFAULT_PRIVATE_KEY_FILE_NAME
        ExportedKeyFileInfo(
          fileName = resolvedName,
          displayLocation = "Lokasi pilihan pengguna ($resolvedName)",
        )
      }
    }

  private fun queryDisplayName(uri: Uri): String? {
    return try {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else {
            null
          }
        }
    } catch (_: Exception) {
      null
    }
  }
}
