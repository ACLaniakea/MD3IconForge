package com.md3iconforge.app.icon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import com.caverock.androidsvg.SVG

object SvgRenderer {

    const val ICON_SIZE_PX = 432

    /**
     * Renders a sanitized SVG string directly onto a 432x432 transparent ARGB_8888 Bitmap,
     * centered inside the Adaptive Icon safe zone scaled by [iconScale] and normalized to pure white.
     */
    fun renderToMonochromeBitmap(
        svgString: String,
        iconScale: Float = 0.46f,
        outputSize: Int = ICON_SIZE_PX
    ): Bitmap {
        val sanitized = SvgSanitizer.sanitize(svgString)
            ?: throw IllegalArgumentException("Invalid SVG content")

        val svg = SVG.getFromString(sanitized)
        val viewBox = svg.documentViewBox
        val docWidth = when {
            viewBox != null && viewBox.width() > 0f -> viewBox.width()
            svg.documentWidth > 0f -> svg.documentWidth
            else -> 24f
        }
        val docHeight = when {
            viewBox != null && viewBox.height() > 0f -> viewBox.height()
            svg.documentHeight > 0f -> svg.documentHeight
            else -> 24f
        }

        val scaleFactor = iconScale.coerceIn(0.30f, 0.68f)
        val targetMaxDim = outputSize * scaleFactor
        val aspect = docWidth / docHeight
        val renderW: Float
        val renderH: Float
        if (aspect >= 1f) {
            renderW = targetMaxDim
            renderH = targetMaxDim / aspect
        } else {
            renderH = targetMaxDim
            renderW = targetMaxDim * aspect
        }

        val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(outBitmap)
        outCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val left = (outputSize - renderW) / 2f
        val top = (outputSize - renderH) / 2f

        svg.setDocumentWidth(renderW)
        svg.setDocumentHeight(renderH)
        if (viewBox == null) {
            svg.setDocumentViewBox(0f, 0f, docWidth, docHeight)
        }

        outCanvas.save()
        outCanvas.translate(left, top)
        svg.renderToCanvas(outCanvas)
        outCanvas.restore()

        val pixels = IntArray(outputSize * outputSize)
        outBitmap.getPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize)
        for (i in pixels.indices) {
            val a = Color.alpha(pixels[i])
            pixels[i] = if (a == 0) Color.TRANSPARENT else Color.argb(a, 255, 255, 255)
        }
        outBitmap.setPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize)

        return outBitmap
    }
}
