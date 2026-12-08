package com.md3iconforge.app.icon

import java.util.Locale

data class DrawPoint(val x: Float, val y: Float)

data class DrawStroke(
    val points: List<DrawPoint>,
    val strokeWidth: Float,
    val isEraser: Boolean = false
)

object StrokeSvgBuilder {

    const val VIEWBOX_SIZE = 108f

    /**
     * Converts non-eraser brush strokes (in 0..108 viewBox coordinates) into a clean
     * white-on-transparent MD3 monochrome SVG. Returns null if there are no brush strokes
     * or if eraser strokes are present (requiring rasterization).
     */
    fun buildSvg(strokes: List<DrawStroke>): String? {
        if (strokes.isEmpty() || strokes.any { it.isEraser }) return null
        val brushStrokes = strokes.filter { it.points.isNotEmpty() }
        if (brushStrokes.isEmpty()) return null

        val sb = StringBuilder()
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">""")
        for (stroke in brushStrokes) {
            val pts = stroke.points
            val d = buildString {
                append(String.format(Locale.US, "M%.2f,%.2f", pts.first().x, pts.first().y))
                if (pts.size == 1) {
                    // Single tap dot rendered as zero-length round-cap line
                    append(String.format(Locale.US, " L%.2f,%.2f", pts.first().x + 0.01f, pts.first().y))
                } else {
                    for (i in 1 until pts.size) {
                        append(String.format(Locale.US, " L%.2f,%.2f", pts[i].x, pts[i].y))
                    }
                }
            }
            val sw = String.format(Locale.US, "%.2f", stroke.strokeWidth.coerceIn(1f, 30f))
            sb.append(
                """<path d="$d" fill="none" stroke="#FFFFFF" stroke-width="$sw" stroke-linecap="round" stroke-linejoin="round"/>"""
            )
        }
        sb.append("</svg>")
        return sb.toString()
    }
}
