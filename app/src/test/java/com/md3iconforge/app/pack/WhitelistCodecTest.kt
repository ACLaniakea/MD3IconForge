package com.md3iconforge.app.pack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhitelistCodecTest {

    @Test
    fun `encodes and parses json whitelist`() {
        val input = listOf("com.tencent.mm", "com.eg.android.AlipayGphone", "com.tencent.mm")
        val json = WhitelistCodec.encodeJson(input, "Test")
        val parsed = WhitelistCodec.parseAny(json)
        assertEquals(setOf("com.eg.android.AlipayGphone", "com.tencent.mm"), parsed)
    }

    @Test
    fun `parses coloros morph_icons_whitelist xml`() {
        val xml = """
            <filter-conf>
                <package_name>com.coloros.gallery3d<morph>1</morph><shortcut>1</shortcut></package_name>
                <package_name>tv.danmaku.bili<morph>1</morph></package_name>
            </filter-conf>
        """.trimIndent()
        val parsed = WhitelistCodec.parseAny(xml)
        assertEquals(setOf("com.coloros.gallery3d", "tv.danmaku.bili"), parsed)
    }

    @Test
    fun `parses plain text lines and ignores invalid tokens`() {
        val text = """
            com.tencent.mm
            invalid_no_dot
            com.taobao.taobao, com.jingdong.app.mall
        """.trimIndent()
        val parsed = WhitelistCodec.parseAny(text)
        assertEquals(setOf("com.tencent.mm", "com.taobao.taobao", "com.jingdong.app.mall"), parsed)
        assertTrue(WhitelistCodec.parseAny("").isEmpty())
    }
}
