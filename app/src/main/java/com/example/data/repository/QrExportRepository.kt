package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QrExportRepository(
  private val context: Context,
  private val preferencesRepository: PreferencesRepository,
) {

  companion object {
    private const val GALLERY_FOLDER = "SnipExam QR"
    private const val SHARED_CACHE_DIR = "shared_qr"
  }

  suspend fun buildNextFileName(
    subject: String = "",
    className: String = "",
    timestampMillis: Long = System.currentTimeMillis(),
  ): String {
    val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
    val seq = preferencesRepository.nextDailySequence(dateStr)
    val seqPadded = seq.toString().padStart(2, '0')
    val cleanSubject = sanitizeFileToken(subject, 24)
    val cleanClass = sanitizeFileToken(className, 16)
    val labelSegment =
      listOf(cleanSubject, cleanClass).filter { it.isNotEmpty() }.joinToString("_")
    return if (labelSegment.isNotEmpty()) {
      "SnipExam_${labelSegment}_${dateStr}_$seqPadded.png"
    } else {
      "SnipExam_QR_${dateStr}_$seqPadded.png"
    }
  }

  private fun sanitizeFileToken(raw: String, maxLen: Int): String {
    val cleaned =
      raw
        .trim()
        .replace(Regex("[^A-Za-z0-9\\-_]+"), "-")
        .trim('-', '_')
    return if (cleaned.length > maxLen) cleaned.take(maxLen).trimEnd('-', '_') else cleaned
  }

  suspend fun saveQrPngToGallery(bitmap: Bitmap, fileName: String): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values =
            ContentValues().apply {
              put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
              put(MediaStore.Images.Media.MIME_TYPE, "image/png")
              put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER",
              )
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
          val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Gagal membuat entri MediaStore di galeri.")

          try {
            resolver.openOutputStream(uri)?.use { out ->
              if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IllegalStateException("Gagal menulis gambar PNG QR.")
              }
              out.flush()
            } ?: throw IllegalStateException("Tidak dapat membuka aliran penyimpanan galeri.")

            val publishValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, publishValues, null, null)
            uri
          } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
          }
        } else {
          @Suppress("DEPRECATION")
          val picturesDir =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
          val targetDir = File(picturesDir, GALLERY_FOLDER).apply { mkdirs() }
          val outFile = File(targetDir, fileName)
          FileOutputStream(outFile).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
              throw IllegalStateException("Gagal menulis gambar PNG QR.")
            }
            out.flush()
          }
          MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf("image/png"),
            null,
          )
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
      }
    }

  suspend fun createShareableQrUri(bitmap: Bitmap, fileName: String): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val shareDir = File(context.cacheDir, SHARED_CACHE_DIR).apply { mkdirs() }
        shareDir.listFiles()?.forEach { oldFile ->
          if (oldFile.name != fileName) {
            oldFile.delete()
          }
        }
        val outFile = File(shareDir, fileName)
        FileOutputStream(outFile).use { out ->
          if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IllegalStateException("Gagal menyiapkan PNG untuk dibagikan.")
          }
          out.flush()
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      }
    }

  suspend fun isUriAccessible(uriString: String?): Boolean =
    withContext(Dispatchers.IO) {
      if (uriString.isNullOrBlank()) return@withContext false
      try {
        val uri = Uri.parse(uriString)
        context.contentResolver.openInputStream(uri)?.use { true } ?: false
      } catch (_: Exception) {
        false
      }
    }
}
