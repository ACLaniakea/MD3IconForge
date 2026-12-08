package com.md3iconforge.app.oem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OemRegistryTest {

    @Test
    fun `finds adapters by id and lists whitelist presets`() {
        val colorOs = OemRegistry.findById("coloros")
        assertNotNull(colorOs)
        assertEquals("coloros_whitelist.json", colorOs?.bundledWhitelistAsset)

        val presets = OemRegistry.adaptersWithWhitelistPreset()
        assertTrue(presets.any { it.id == "coloros" })
    }

    @Test
    fun `coloros refresh command force-stops before clearing db`() {
        val cmd = ColorOsAdapter.buildRefreshLauncherCommand("com.android.launcher")
        val stopIdx = cmd.indexOf("am force-stop com.android.launcher")
        val rmIdx = cmd.indexOf("rm -f")
        assertTrue(stopIdx >= 0)
        assertTrue(rmIdx > stopIdx)
    }
}
