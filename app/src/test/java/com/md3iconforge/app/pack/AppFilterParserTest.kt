package com.md3iconforge.app.pack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppFilterParserTest {

    @Test
    fun `parses appfilter xml and keeps first drawable per package`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <item component="ComponentInfo{com.tencent.mm/com.tencent.mm.ui.LauncherUI}" drawable="wechat" />
                <item component="ComponentInfo{com.tencent.mm/com.tencent.mm.ui.OtherActivity}" drawable="wechat_alt" />
                <item component="ComponentInfo{com.eg.android.AlipayGphone/com.eg.android.AlipayGphone.AlipayLogin}" drawable="alipay" />
                <item component="InvalidComponent" drawable="ignored" />
            </resources>
        """.trimIndent()

        val map = AppFilterParser.parse(xml.byteInputStream())
        assertEquals(2, map.size)
        assertEquals("wechat", map["com.tencent.mm"])
        assertEquals("alipay", map["com.eg.android.AlipayGphone"])
        assertNull(AppFilterParser.extractPackageName("InvalidComponent"))
    }
}
