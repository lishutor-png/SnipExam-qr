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
    private const val MAX_INPUT_FILE_BYTES = 25L * 1024L * 1024L // 25 MB safety limit
    private val SUPPORTED_MIME_TYPES =
      setOf(
        "image/png",
        "image/x-png",
        "image/jpeg",
        "image/jpg",
        "image/pjpeg",
        "image/webp",
      )
  }

  private val logoDir: File
    get() = File(context.filesDir, LOGO_DIR_NAME).apply { mkdirs() }

  private val logoFile: File
    get() = File(logoDir, LOGO_FILE_NAME)

  private val _logoInfo = MutableStateFlow<SavedLogoInfo?>(null)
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
      val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
      BitmapFactory.decodeFile(file.absolutePath, opts)
    }

  suspend fun decodeImageForPreview(uri: Uri): Result<Bitmap> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val reportedMime =
          resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
        if (
          reportedMime != null &&
          reportedMime != "application/octet-stream" &&
          reportedMime !in SUPPORTED_MIME_TYPES
        ) {
          throw IllegalArgumentException(
            "Format gambar tidak didukung ($reportedMime). Gunakan JPG, JPEG, PNG, atau WebP."
          )
        }

        // Copy picked content URI stream once to a temp cache file via ContentResolver
        // so single-read cloud/gallery URIs and bounds checks work reliably without path guessing.
        val tempFile = File.createTempFile("logo_pick_", ".tmp", context.cacheDir)
        try {
          val copiedBytes =
            resolver.openInputStream(uri)?.use { input ->
              FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                  val read = input.read(buffer)
                  if (read < 0) break
                  total += read
                  if (total > MAX_INPUT_FILE_BYTES) {
                    throw IllegalArgumentException(
                      "Ukuran file gambar terlalu besar (maksimal 25 MB)."
                    )
                  }
                  output.write(buffer, 0, read)
                }
                output.flush()
                total
              }
            } ?: throw IllegalStateException("Tidak dapat membuka aliran file gambar dari galeri.")

          if (copiedBytes <= 0L || tempFile.length() <= 0L) {
            throw IllegalArgumentException("File gambar kosong dan tidak dapat digunakan.")
          }

          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeFile(tempFile.absolutePath, bounds)

          val detectedMime = bounds.outMimeType?.lowercase()
          if (detectedMime != null && detectedMime !in SUPPORTED_MIME_TYPES) {
            throw IllegalArgumentException(
              "Format gambar tidak didukung. Pilih file JPG, JPEG, PNG, atau WebP."
            )
          }
          if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException(
              "File gambar rusak atau bukan gambar JPG/PNG/WebP yang valid."
            )
          }

          val decoded =
            try {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(tempFile)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                  decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                  decoder.isMutableRequired = false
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
                val opts =
                  BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                  }
                val raw =
                  BitmapFactory.decodeFile(tempFile.absolutePath, opts)
                    ?: throw IllegalStateException("Gagal mendekode file gambar.")
                scaleDownIfNeeded(raw, MAX_LOGO_DIMENSION_PX)
              }
            } catch (oom: OutOfMemoryError) {
              throw IllegalArgumentException(
                "Resolusi gambar terlalu besar untuk dimuat. Gunakan gambar berukuran lebih kecil.",
                oom,
              )
            }

          // Guarantee software ARGB_8888 config so Canvas.drawBitmap in QrCodeEngine never throws.
          ensureSoftwareArgb8888(decoded)
        } finally {
          tempFile.delete()
        }
      }
    }

  suspend fun saveLogoBitmap(bitmap: Bitmap): Result<SavedLogoInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        val softwareBitmap = ensureSoftwareArgb8888(bitmap)
        val prepared = scaleDownIfNeeded(softwareBitmap, MAX_LOGO_DIMENSION_PX)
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

  private fun ensureSoftwareArgb8888(bitmap: Bitmap): Bitmap {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      bitmap.config == Bitmap.Config.HARDWARE
    ) {
      return bitmap.copy(Bitmap.Config.ARGB_8888, false)
    }
    return if (bitmap.config == null) {
      bitmap.copy(Bitmap.Config.ARGB_8888, false)
    } else {
      bitmap
    }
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
