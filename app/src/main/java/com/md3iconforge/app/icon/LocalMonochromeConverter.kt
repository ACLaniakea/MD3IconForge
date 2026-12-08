package com.md3iconforge.app.icon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.abs
import kotlin.math.roundToInt

object LocalMonochromeConverter {

    private const val SAMPLE_SIZE = 256

    /**
     * Converts any app Drawable into a 432x432 white-on-transparent monochrome Bitmap
     * suitable for the MD3 AdaptiveIconDrawable monochrome layer.
     */
    fun convert(
        drawable: Drawable,
        iconScale: Float = 0.46f,
        outputSize: Int = SvgRenderer.ICON_SIZE_PX
    ): Bitmap {
        val sourceBitmap = extractForegroundOrRaster(drawable, SAMPLE_SIZE)
        val hasUniformBg = drawable !is AdaptiveIconDrawable

        val width = sourceBitmap.width
        val height = sourceBitmap.height
        val pixels = IntArray(width * height)
        sourceBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val bgMask = if (hasUniformBg) {
            detectBackgroundMask(pixels, width, height)
        } else {
            BooleanArray(width * height) { false }
        }

        val monoPixels = IntArray(width * height)
        for (i in pixels.indices) {
            if (bgMask[i]) {
                monoPixels[i] = Color.TRANSPARENT
                continue
            }
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < 24) {
                monoPixels[i] = Color.TRANSPARENT
            } else {
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val alphaOut = if (hasUniformBg) {
                    a
                } else {
                    // For adaptive foregrounds, boost contrast while preserving anti-aliasing
                    (a * (0.35f + 0.65f * lum)).roundToInt().coerceIn(0, 255)
                }
                monoPixels[i] = Color.argb(alphaOut, 255, 255, 255)
            }
        }

        val monoBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        monoBitmap.setPixels(monoPixels, 0, width, 0, 0, width, height)
        sourceBitmap.recycle()

        // Trim transparent bounds so icon sits cleanly in the safe zone
        val cropped = trimTransparentBounds(monoBitmap)
        if (cropped !== monoBitmap) {
            monoBitmap.recycle()
        }

        val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(outBitmap)
        outCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val targetMax = outputSize * iconScale.coerceIn(0.30f, 0.68f)
        val aspect = cropped.width.toFloat() / cropped.height.toFloat().coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (aspect >= 1f) {
            drawW = targetMax
            drawH = targetMax / aspect
        } else {
            drawH = targetMax
            drawW = targetMax * aspect
        }
        val left = (outputSize - drawW) / 2f
        val top = (outputSize - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        outCanvas.drawBitmap(cropped, null, RectF(left, top, left + drawW, top + drawH), paint)
        cropped.recycle()

        return outBitmap
    }

    /**
     * Converts a monochrome-style icon pack drawable (already transparent background)
     * into a standardized white-on-transparent 192x192 Bitmap.
     */
    fun normalizePackDrawable(
        drawable: Drawable,
        iconScale: Float = 0.46f,
        outputSize: Int = SvgRenderer.ICON_SIZE_PX
    ): Bitmap {
        val raw = Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(raw)
        drawable.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
        drawable.draw(canvas)

        val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
        raw.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
        for (i in pixels.indices) {
            val a = Color.alpha(pixels[i])
            pixels[i] = if (a < 16) Color.TRANSPARENT else Color.argb(a, 255, 255, 255)
        }
        raw.setPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)

        val cropped = trimTransparentBounds(raw)
        if (cropped !== raw) raw.recycle()

        val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(outBitmap)
        val targetMax = outputSize * iconScale.coerceIn(0.30f, 0.68f)
        val aspect = cropped.width.toFloat() / cropped.height.toFloat().coerceAtLeast(1f)
        val drawW = if (aspect >= 1f) targetMax else targetMax * aspect
        val drawH = if (aspect >= 1f) targetMax / aspect else targetMax
        val left = (outputSize - drawW) / 2f
        val top = (outputSize - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        outCanvas.drawBitmap(cropped, null, RectF(left, top, left + drawW, top + drawH), paint)
        cropped.recycle()
        return outBitmap
    }

    private fun extractForegroundOrRaster(drawable: Drawable, size: Int): Bitmap {
        val target: Drawable = if (drawable is AdaptiveIconDrawable && drawable.foreground != null) {
            drawable.foreground
        } else {
            drawable
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        target.setBounds(0, 0, size, size)
        target.draw(canvas)
        return bmp
    }

    private fun detectBackgroundMask(pixels: IntArray, width: Int, height: Int): BooleanArray {
        val mask = BooleanArray(width * height)
        val corner = pixels[0]
        if (Color.alpha(corner) < 32) return mask

        // Check if corners share a similar opaque color
        val corners = listOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )
        val avgR = corners.map { Color.red(it) }.average()
        val avgG = corners.map { Color.green(it) }.average()
        val avgB = corners.map { Color.blue(it) }.average()

        val allCornersUniform = corners.all {
            colorDist(it, avgR, avgG, avgB) < 42.0
        }
        if (!allCornersUniform) return mask

        // Flood fill from edges
        val queue = ArrayDeque<Int>()
        fun tryEnqueue(x: Int, y: Int) {
            val idx = y * width + x
            if (!mask[idx] && colorDist(pixels[idx], avgR, avgG, avgB) < 48.0) {
                mask[idx] = true
                queue.addLast(idx)
            }
        }

        for (x in 0 until width) {
            tryEnqueue(x, 0)
            tryEnqueue(x, height - 1)
        }
        for (y in 0 until height) {
            tryEnqueue(0, y)
            tryEnqueue(width - 1, y)
        }

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % width
            val y = idx / width
            if (x > 0) tryEnqueue(x - 1, y)
            if (x < width - 1) tryEnqueue(x + 1, y)
            if (y > 0) tryEnqueue(x, y - 1)
            if (y < height - 1) tryEnqueue(x, y + 1)
        }
        return mask
    }

    private fun colorDist(c: Int, r: Double, g: Double, b: Double): Double {
        return abs(Color.red(c) - r) + abs(Color.green(c) - g) + abs(Color.blue(c) - b)
    }

    private fun trimTransparentBounds(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            for (x in 0 until w) {
                if (Color.alpha(pixels[y * w + x]) >= 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) return bitmap
        return Bitmap.createBitmap(bitmap, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}
