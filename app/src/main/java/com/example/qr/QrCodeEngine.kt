package com.example.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.min
import kotlin.math.roundToInt

data class QrRenderResult(
  val bitmap: Bitmap,
  val verified: Boolean,
  val withLogo: Boolean,
  val failureReason: String? = null,
)

object QrCodeEngine {

  private const val QUIET_ZONE_MODULES = 4
  private const val LOGO_CONTAINER_RATIO = 0.19f
  private const val LOGO_INNER_RATIO = 0.145f
  private const val MAX_VERIFY_DIM = 1024

  fun generateAndVerifyQr(
    payload: String,
    sizePx: Int,
    logoBitmap: Bitmap?,
    useLogo: Boolean,
  ): QrRenderResult {
    val matrix = encodeBitMatrix(payload)
    val renderedBitmap = renderMatrixToBitmap(matrix, sizePx)

    val logoApplied = useLogo && logoBitmap != null
    if (useLogo && logoBitmap != null) {
      drawCenterLogo(renderedBitmap, logoBitmap)
    }

    val decoded = verifyBitmap(renderedBitmap)
    val isMatch = decoded == payload
    val failureReason =
      when {
        isMatch -> null
        logoApplied ->
          "QR dengan logo gagal dipindai oleh decoder. Gunakan versi tanpa logo agar siswa dapat memindai dengan lancar."
        else -> "QR gagal diverifikasi oleh decoder internal."
      }

    return QrRenderResult(
      bitmap = renderedBitmap,
      verified = isMatch,
      withLogo = logoApplied,
      failureReason = failureReason,
    )
  }

  private fun encodeBitMatrix(payload: String): BitMatrix {
    val hints =
      mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
        EncodeHintType.MARGIN to QUIET_ZONE_MODULES,
        EncodeHintType.CHARACTER_SET to "UTF-8",
      )
    return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
  }

  private fun renderMatrixToBitmap(matrix: BitMatrix, targetSizePx: Int): Bitmap {
    val matrixWidth = matrix.width
    val matrixHeight = matrix.height
    val maxModules = maxOf(matrixWidth, matrixHeight)

    // Integer module scaling guarantees razor-sharp, unblurred QR edges.
    val modulePx = maxOf(1, targetSizePx / maxModules)
    val qrPixelWidth = matrixWidth * modulePx
    val qrPixelHeight = matrixHeight * modulePx
    val offsetX = (targetSizePx - qrPixelWidth) / 2
    val offsetY = (targetSizePx - qrPixelHeight) / 2

    val bitmap = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val darkPaint =
      Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        isAntiAlias = false
        isFilterBitmap = false
      }

    for (y in 0 until matrixHeight) {
      val top = (offsetY + y * modulePx).toFloat()
      val bottom = top + modulePx
      var runStart = -1
      for (x in 0 until matrixWidth) {
        if (matrix[x, y]) {
          if (runStart < 0) runStart = x
        } else if (runStart >= 0) {
          val left = (offsetX + runStart * modulePx).toFloat()
          val right = (offsetX + x * modulePx).toFloat()
          canvas.drawRect(left, top, right, bottom, darkPaint)
          runStart = -1
        }
      }
      if (runStart >= 0) {
        val left = (offsetX + runStart * modulePx).toFloat()
        val right = (offsetX + matrixWidth * modulePx).toFloat()
        canvas.drawRect(left, top, right, bottom, darkPaint)
      }
    }

    return bitmap
  }

  private fun drawCenterLogo(targetBitmap: Bitmap, logoBitmap: Bitmap) {
    val canvas = Canvas(targetBitmap)
    val size = min(targetBitmap.width, targetBitmap.height).toFloat()
    val centerX = targetBitmap.width / 2f
    val centerY = targetBitmap.height / 2f

    val boxSize = size * LOGO_CONTAINER_RATIO
    val halfBox = boxSize / 2f
    val cornerRadius = size * 0.025f

    val bgRect = RectF(centerX - halfBox, centerY - halfBox, centerX + halfBox, centerY + halfBox)
    val whitePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
      }
    canvas.drawRoundRect(bgRect, cornerRadius, cornerRadius, whitePaint)

    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE2E8F0.toInt()
        style = Paint.Style.STROKE
        strokeWidth = maxOf(2f, size * 0.003f)
      }
    canvas.drawRoundRect(bgRect, cornerRadius, cornerRadius, borderPaint)

    val maxInner = size * LOGO_INNER_RATIO
    val logoW = logoBitmap.width.toFloat().coerceAtLeast(1f)
    val logoH = logoBitmap.height.toFloat().coerceAtLeast(1f)
    val scale = min(maxInner / logoW, maxInner / logoH)
    val drawW = logoW * scale
    val drawH = logoH * scale

    val destRect =
      RectF(
        centerX - drawW / 2f,
        centerY - drawH / 2f,
        centerX + drawW / 2f,
        centerY + drawH / 2f,
      )

    val logoPaint =
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(logoBitmap, null, destRect, logoPaint)
  }

  fun verifyBitmap(bitmap: Bitmap): String? {
    val sampleBitmap =
      if (bitmap.width > MAX_VERIFY_DIM || bitmap.height > MAX_VERIFY_DIM) {
        val ratio = min(MAX_VERIFY_DIM.toFloat() / bitmap.width, MAX_VERIFY_DIM.toFloat() / bitmap.height)
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(bitmap, w, h, false)
      } else {
        bitmap
      }

    return try {
      val width = sampleBitmap.width
      val height = sampleBitmap.height
      val pixels = IntArray(width * height)
      sampleBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

      val source = RGBLuminanceSource(width, height, pixels)
      val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
      val hints =
        mapOf(
          DecodeHintType.TRY_HARDER to true,
          DecodeHintType.CHARACTER_SET to "UTF-8",
        )
      QRCodeReader().decode(binaryBitmap, hints).text
    } catch (_: Exception) {
      null
    } finally {
      if (sampleBitmap !== bitmap) {
        sampleBitmap.recycle()
      }
    }
  }
}
