package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SavedLogoInfo(
  val filePath: String,
  val width: Int,
  val height: Int,
  val updatedAtMillis: Long,
)

class LogoStorageRepository(private val context: Context) {

  companion object {
    private const val LOGO_DIR_NAME = "logos"
    private const val LOGO_FILE_NAME = "institution_logo.png"
    private const val MAX_LOGO_DIMENSION_PX = 1024
    private val SUPPORTED_MIME_TYPES =
      setOf("image/png", "image/jpeg", "image/jpg", "image/webp")
  }

  private val logoDir: File
    get() = File(context.filesDir, LOGO_DIR_NAME).apply { mkdirs() }

  private val logoFile: File
    get() = File(logoDir, LOGO_FILE_NAME)

  private val _logoInfo = MutableStateFlow<SavedLogoInfo?>(readLogoInfoSync())
  val logoInfo: StateFlow<SavedLogoInfo?> = _logoInfo.asStateFlow()

  private fun readLogoInfoSync(): SavedLogoInfo? {
    val file = logoFile
    if (!file.exists() || file.length() <= 0L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    return SavedLogoInfo(
      filePath = file.absolutePath,
      width = bounds.outWidth,
      height = bounds.outHeight,
      updatedAtMillis = file.lastModified(),
    )
  }

  suspend fun refreshLogoState() {
    withContext(Dispatchers.IO) { _logoInfo.value = readLogoInfoSync() }
  }

  suspend fun loadSavedLogoBitmap(): Bitmap? =
    withContext(Dispatchers.IO) {
      val file = logoFile
      if (!file.exists() || file.length() <= 0L) return@withContext null
      BitmapFactory.decodeFile(file.absolutePath)
    }

  suspend fun decodeImageForPreview(uri: Uri): Result<Bitmap> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val reportedMime = resolver.getType(uri)?.lowercase()
        if (reportedMime != null && reportedMime !in SUPPORTED_MIME_TYPES) {
          throw IllegalArgumentException(
            "Format gambar tidak didukung. Gunakan JPG, JPEG, PNG, atau WebP."
          )
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IllegalStateException("Tidak dapat membuka gambar yang dipilih.")

        val detectedMime = bounds.outMimeType?.lowercase()
        if (detectedMime != null && detectedMime !in SUPPORTED_MIME_TYPES) {
          throw IllegalArgumentException(
            "Format gambar tidak didukung. Gunakan JPG, JPEG, PNG, atau WebP."
          )
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
          throw IllegalArgumentException("Berkas gambar tidak valid atau rusak.")
        }

        val decoded =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
              decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
              val maxDim = max(info.size.width, info.size.height)
              if (maxDim > MAX_LOGO_DIMENSION_PX) {
                val scale = MAX_LOGO_DIMENSION_PX.toFloat() / maxDim.toFloat()
                decoder.setTargetSize(
                  (info.size.width * scale).roundToInt().coerceAtLeast(1),
                  (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
              }
            }
          } else {
            val sampleSize =
              calculateInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                MAX_LOGO_DIMENSION_PX,
                MAX_LOGO_DIMENSION_PX,
              )
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val raw =
              resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
              } ?: throw IllegalStateException("Gagal membaca gambar.")
            scaleDownIfNeeded(raw, MAX_LOGO_DIMENSION_PX)
          }

        decoded
      }
    }

  suspend fun saveLogoBitmap(bitmap: Bitmap): Result<SavedLogoInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        val prepared = scaleDownIfNeeded(bitmap, MAX_LOGO_DIMENSION_PX)
        val tempFile = File(logoDir, "temp_logo.png")
        FileOutputStream(tempFile).use { out ->
          if (!prepared.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IllegalStateException("Gagal menyimpan file logo PNG.")
          }
          out.flush()
        }
        val target = logoFile
        if (target.exists()) {
          target.delete()
        }
        if (!tempFile.renameTo(target)) {
          tempFile.copyTo(target, overwrite = true)
          tempFile.delete()
        }
        val info =
          readLogoInfoSync()
            ?: throw IllegalStateException("Gagal memverifikasi logo yang disimpan.")
        _logoInfo.value = info
        info
      }
    }

  suspend fun deleteLogo(): Boolean =
    withContext(Dispatchers.IO) {
      val file = logoFile
      val deleted = if (file.exists()) file.delete() else true
      _logoInfo.value = null
      deleted
    }

  private fun calculateInSampleSize(
    width: Int,
    height: Int,
    reqWidth: Int,
    reqHeight: Int,
  ): Int {
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
      val halfHeight = height / 2
      val halfWidth = width / 2
      while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
        inSampleSize *= 2
      }
    }
    return inSampleSize
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= maxDim && h <= maxDim) return bitmap
    val scale = min(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
    val targetH = (h * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
  }
}
