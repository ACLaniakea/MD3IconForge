package com.md3iconforge.app.icon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF

object StrokeBitmapRenderer {

    fun renderStrokes(
        strokes: List<DrawStroke>,
        baseBitmap: Bitmap? = null,
        outputSize: Int = SvgRenderer.ICON_SIZE_PX
    ): Bitmap {
        val out = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        if (baseBitmap != null) {
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                baseBitmap,
                null,
                RectF(0f, 0f, outputSize.toFloat(), outputSize.toFloat()),
                basePaint
            )
        }

        val scale = outputSize / StrokeSvgBuilder.VIEWBOX_SIZE
        val brushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val paint = if (stroke.isEraser) eraserPaint else brushPaint
            paint.strokeWidth = stroke.strokeWidth * scale

            val path = Path()
            val first = stroke.points.first()
            path.moveTo(first.x * scale, first.y * scale)
            if (stroke.points.size == 1) {
                path.lineTo(first.x * scale + 0.1f, first.y * scale)
            } else {
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    path.lineTo(p.x * scale, p.y * scale)
                }
            }
            canvas.drawPath(path, paint)
        }

        return out
    }
}
