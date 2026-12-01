package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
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
    private const val ARCHIVE_DIR = "qr_history"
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

  suspend fun saveInternalArchiveQrPng(bitmap: Bitmap, historyId: Long): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val archiveDir = File(context.filesDir, ARCHIVE_DIR).apply { mkdirs() }
        val targetFile = File(archiveDir, "qr_$historyId.png")
        val tmpFile = File(archiveDir, "qr_${historyId}.png.tmp")
        FileOutputStream(tmpFile).use { out ->
          if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IllegalStateException("Gagal menyimpan arsip PNG QR.")
          }
          out.flush()
        }
        if (targetFile.exists()) {
          targetFile.delete()
        }
        if (!tmpFile.renameTo(targetFile)) {
          tmpFile.copyTo(targetFile, overwrite = true)
          tmpFile.delete()
        }
        targetFile.absolutePath
      }
    }

  suspend fun deleteArchiveFile(archivePath: String?) =
    withContext(Dispatchers.IO) {
      if (!archivePath.isNullOrBlank()) {
        runCatching { File(archivePath).delete() }
      }
    }

  suspend fun clearAllArchives() =
    withContext(Dispatchers.IO) {
      runCatching {
        File(context.filesDir, ARCHIVE_DIR).listFiles()?.forEach { it.delete() }
      }
    }

  suspend fun isArchiveAccessible(archivePath: String?): Boolean =
    withContext(Dispatchers.IO) {
      if (archivePath.isNullOrBlank()) return@withContext false
      val file = File(archivePath)
      file.exists() && file.isFile && file.length() > 0L
    }

  suspend fun saveQrPngToGallery(bitmap: Bitmap, fileName: String): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        writePngToGallery(fileName) { out ->
          if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IllegalStateException("Gagal menulis gambar PNG QR.")
          }
        }
      }
    }

  suspend fun saveArchiveOrUriToGallery(
    archivePath: String?,
    existingGalleryUri: String?,
    fileName: String,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        openSourceInputStream(archivePath, existingGalleryUri)?.use { input ->
          writePngToGallery(fileName) { out -> input.copyTo(out) }
        } ?: throw IllegalStateException("Gambar QR tidak ditemukan untuk diunduh.")
      }
    }

  private fun writePngToGallery(fileName: String, writer: (java.io.OutputStream) -> Unit): Uri {
    val resolver = context.contentResolver
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
          writer(out)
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
        writer(out)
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

  suspend fun createShareableQrUriFromArchiveOrUri(
    archivePath: String?,
    existingGalleryUri: String?,
    fileName: String,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!existingGalleryUri.isNullOrBlank() && isUriAccessibleSync(existingGalleryUri)) {
          return@runCatching Uri.parse(existingGalleryUri)
        }
        val input =
          openSourceInputStream(archivePath, existingGalleryUri)
            ?: throw IllegalStateException("File gambar QR tidak tersedia untuk dibagikan.")
        val shareDir = File(context.cacheDir, SHARED_CACHE_DIR).apply { mkdirs() }
        shareDir.listFiles()?.forEach { oldFile ->
          if (oldFile.name != fileName) {
            oldFile.delete()
          }
        }
        val outFile = File(shareDir, fileName)
        input.use { src ->
          FileOutputStream(outFile).use { dst ->
            src.copyTo(dst)
            dst.flush()
          }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      }
    }

  suspend fun decodeSampledBitmap(
    archivePath: String?,
    uriString: String?,
    maxDimPx: Int,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openSourceInputStream(archivePath, uriString)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return@withContext null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sampleSize = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / (sampleSize * 2) >= maxDimPx) {
          sampleSize *= 2
        }

        val decodeOpts =
          BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
          }
        openSourceInputStream(archivePath, uriString)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
      } catch (_: Exception) {
        null
      }
    }

  private fun openSourceInputStream(archivePath: String?, uriString: String?): InputStream? {
    if (!archivePath.isNullOrBlank()) {
      val file = File(archivePath)
      if (file.exists() && file.isFile && file.length() > 0L) {
        return FileInputStream(file)
      }
    }
    if (!uriString.isNullOrBlank()) {
      return try {
        context.contentResolver.openInputStream(Uri.parse(uriString))
      } catch (_: Exception) {
        null
      }
    }
    return null
  }

  suspend fun isUriAccessible(uriString: String?): Boolean =
    withContext(Dispatchers.IO) { isUriAccessibleSync(uriString) }

  private fun isUriAccessibleSync(uriString: String?): Boolean {
    if (uriString.isNullOrBlank()) return false
    return try {
      val uri = Uri.parse(uriString)
      context.contentResolver.openInputStream(uri)?.use { true } ?: false
    } catch (_: Exception) {
      false
    }
  }
}
