package com.md3iconforge.app.icon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgSanitizerTest {

    @Test
    fun `extracts svg from markdown code fence and normalizes colors`() {
        val raw = """
            Here is your Material 3 icon:
            ```svg
            <svg width="24" height="24">
              <rect width="24" height="24" fill="none"/>
              <path d="M12 2L2 22h20z" fill="#FF5722" stroke="#000000"/>
            </svg>
            ```
            Hope you like it!
        """.trimIndent()

        val result = SvgSanitizer.sanitize(raw)
        assertNotNull(result)
        val svg = result!!
        assertTrue(svg.startsWith("<svg"))
        assertTrue(svg.endsWith("</svg>"))
        assertTrue(svg.contains("""fill="none""""))
        assertTrue(svg.contains("""fill="#FFFFFF""""))
        assertTrue(svg.contains("""stroke="#FFFFFF""""))
        assertTrue(svg.contains("""viewBox="0 0 24 24""""))
        assertTrue(svg.contains("""xmlns="http://www.w3.org/2000/svg""""))
        assertFalse(svg.contains("#FF5722"))
        assertFalse(svg.contains("#000000"))
    }

    @Test
    fun `preserves existing viewBox and xmlns`() {
        val raw = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><circle cx="54" cy="54" r="30" fill="red"/></svg>"""
        val result = SvgSanitizer.sanitize(raw)!!
        assertTrue(result.contains("""viewBox="0 0 108 108""""))
        assertTrue(result.contains("""fill="#FFFFFF""""))
        // Should not duplicate viewBox
        assertTrue(result.indexOf("viewBox") == result.lastIndexOf("viewBox"))
    }

    @Test
    fun `returns null when no svg tag present`() {
        assertNull(SvgSanitizer.sanitize("Sorry, I cannot generate that."))
    }

    @Test
    fun `strips think block before extracting svg`() {
        val raw = """
            <think>Maybe <svg><rect/></svg> as an example</think>
            <svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9" fill="#123456"/></svg>
        """.trimIndent()
        val result = SvgSanitizer.sanitize(raw)!!
        assertTrue(result.contains("<circle"))
        assertFalse(result.contains("<rect"))
    }
}
