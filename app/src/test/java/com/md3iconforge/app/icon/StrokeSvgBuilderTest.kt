package com.md3iconforge.app.icon

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeSvgBuilderTest {

    @Test
    fun `builds valid svg from brush strokes`() {
        val strokes = listOf(
            DrawStroke(
                points = listOf(DrawPoint(20f, 30f), DrawPoint(54f, 70f), DrawPoint(88f, 30f)),
                strokeWidth = 6f
            ),
            DrawStroke(
                points = listOf(DrawPoint(54f, 54f)),
                strokeWidth = 8f
            )
        )
        val svg = StrokeSvgBuilder.buildSvg(strokes)
        assertNotNull(svg)
        assertTrue(svg!!.contains("""viewBox="0 0 108 108""""))
        assertTrue(svg.contains("""stroke="#FFFFFF""""))
        assertTrue(svg.contains("M20.00,30.00 L54.00,70.00 L88.00,30.00"))
        assertTrue(svg.contains("M54.00,54.00 L54.01,54.00"))
    }

    @Test
    fun `returns null when empty or contains eraser`() {
        assertNull(StrokeSvgBuilder.buildSvg(emptyList()))
        assertNull(
            StrokeSvgBuilder.buildSvg(
                listOf(
                    DrawStroke(listOf(DrawPoint(10f, 10f)), 5f, isEraser = false),
                    DrawStroke(listOf(DrawPoint(12f, 12f)), 5f, isEraser = true)
                )
            )
        )
    }
}
