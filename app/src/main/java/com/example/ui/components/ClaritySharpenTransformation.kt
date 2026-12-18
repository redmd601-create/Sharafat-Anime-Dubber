package com.example.ui.components

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight, anime-friendly Coil transformation that smoothly upscales low-resolution images
 * up to the target display slot and applies a thresholded Gaussian [1, 2, 1] unsharp mask with
 * gentle contrast and vibrance lift.
 *
 * Runs once on Coil's background decode thread and is cached in memory so scrolling stays smooth.
 * The noise threshold preserves smooth skin/sky gradients without amplifying JPEG block artifacts.
 */
class ClaritySharpenTransformation(
    private val targetWidth: Int,
    private val targetHeight: Int,
) : Transformation {

  override val cacheKey: String = "clarity_sharpen_v1_${targetWidth}x${targetHeight}"

  override suspend fun transform(input: Bitmap, size: Size): Bitmap {
    val srcW = input.width
    val srcH = input.height
    if (srcW < 4 || srcH < 4) return input

    val maxW = targetWidth.coerceAtMost(960)
    val maxH = targetHeight.coerceAtMost(600)
    val isLowRes = srcW < (maxW * 0.85f) || srcH < (maxH * 0.85f)

    // Smoothly upscale low-res thumbnails (capped at 2x and target bounds) before sharpening edges.
    val working: Bitmap
    var scaled = false
    if (isLowRes) {
      val ratio = minOf(2.0f, minOf(maxW.toFloat() / srcW, maxH.toFloat() / srcH))
      if (ratio > 1.08f) {
        val outW = (srcW * ratio).roundToInt().coerceIn(srcW, maxW)
        val outH = (srcH * ratio).roundToInt().coerceIn(srcH, maxH)
        working = Bitmap.createScaledBitmap(input, outW, outH, true)
        scaled = working !== input
      } else {
        working = input
      }
    } else {
      working = input
    }

    val safe =
        if (working.config == Bitmap.Config.ARGB_8888) {
          working
        } else {
          val copy = working.copy(Bitmap.Config.ARGB_8888, false)
          if (scaled) working.recycle()
          if (copy == null) return input
          scaled = true
          copy
        }

    val w = safe.width
    val h = safe.height
    val count = w * h
    if (count > 960 * 640) {
      return if (scaled) safe else input
    }

    val pixels = IntArray(count)
    safe.getPixels(pixels, 0, w, 0, 0, w, h)
    if (scaled) safe.recycle()

    // Stronger sharpening for heavily downscaled uploads, gentle crispness for high-res artwork.
    val amountFixed: Int
    val threshold: Int
    val contrastFixed: Int
    val satFixed: Int
    when {
      srcW < 260 -> {
        amountFixed = 175 // ~0.68
        threshold = 6
        contrastFixed = 270 // ~1.055
        satFixed = 274 // ~1.07
      }
      isLowRes -> {
        amountFixed = 138 // ~0.54
        threshold = 7
        contrastFixed = 266 // ~1.04
        satFixed = 270 // ~1.055
      }
      else -> {
        amountFixed = 64 // ~0.25
        threshold = 9
        contrastFixed = 261 // ~1.02
        satFixed = 264 // ~1.03
      }
    }

    // Separable [1, 2, 1] / 4 Gaussian blur using packed RGB channels in integer math.
    val blurR = IntArray(count)
    val blurG = IntArray(count)
    val blurB = IntArray(count)
    val tmpR = IntArray(count)
    val tmpG = IntArray(count)
    val tmpB = IntArray(count)

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val xl = if (x > 0) x - 1 else 0
        val xr = if (x + 1 < w) x + 1 else w - 1
        val pl = pixels[row + xl]
        val pc = pixels[row + x]
        val pr = pixels[row + xr]
        val idx = row + x
        tmpR[idx] = (((pl shr 16) and 0xFF) + (((pc shr 16) and 0xFF) shl 1) + ((pr shr 16) and 0xFF)) shr 2
        tmpG[idx] = (((pl shr 8) and 0xFF) + (((pc shr 8) and 0xFF) shl 1) + ((pr shr 8) and 0xFF)) shr 2
        tmpB[idx] = ((pl and 0xFF) + ((pc and 0xFF) shl 1) + (pr and 0xFF)) shr 2
      }
    }

    for (y in 0 until h) {
      val yt = (if (y > 0) y - 1 else 0) * w
      val yc = y * w
      val yb = (if (y + 1 < h) y + 1 else h - 1) * w
      for (x in 0 until w) {
        val idx = yc + x
        blurR[idx] = (tmpR[yt + x] + (tmpR[idx] shl 1) + tmpR[yb + x]) shr 2
        blurG[idx] = (tmpG[yt + x] + (tmpG[idx] shl 1) + tmpG[yb + x]) shr 2
        blurB[idx] = (tmpB[yt + x] + (tmpB[idx] shl 1) + tmpB[yb + x]) shr 2
      }
    }

    for (i in 0 until count) {
      val p = pixels[i]
      val a = p and 0xFF000000.toInt()
      var r = (p shr 16) and 0xFF
      var g = (p shr 8) and 0xFF
      var b = p and 0xFF

      val dr = r - blurR[i]
      val dg = g - blurG[i]
      val db = b - blurB[i]
      val edge = maxOf(abs(dr), abs(dg), abs(db))
      if (edge > threshold) {
        r += (dr * amountFixed) shr 8
        g += (dg * amountFixed) shr 8
        b += (db * amountFixed) shr 8
      }

      // Subtle micro-contrast around mid-gray (128).
      r = 128 + (((r - 128) * contrastFixed) shr 8)
      g = 128 + (((g - 128) * contrastFixed) shr 8)
      b = 128 + (((b - 128) * contrastFixed) shr 8)

      // Subtle saturation/vibrance lift so compressed anime colors don't look washed out.
      val luma = (r * 77 + g * 150 + b * 29) shr 8
      r = luma + (((r - luma) * satFixed) shr 8)
      g = luma + (((g - luma) * satFixed) shr 8)
      b = luma + (((b - luma) * satFixed) shr 8)

      r = r.coerceIn(0, 255)
      g = g.coerceIn(0, 255)
      b = b.coerceIn(0, 255)
      pixels[i] = a or (r shl 16) or (g shl 8) or b
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(pixels, 0, w, 0, 0, w, h)
    }
  }

  override fun equals(other: Any?): Boolean =
      other is ClaritySharpenTransformation &&
          other.targetWidth == targetWidth &&
          other.targetHeight == targetHeight

  override fun hashCode(): Int = 31 * targetWidth + targetHeight
}
