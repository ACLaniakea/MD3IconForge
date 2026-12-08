package com.md3iconforge.app.oem

import android.os.Build

object OneUiAdapter : OemAdapter {
    override val id: String = "oneui"
    override val displayName: String = "Samsung (One UI)"
    override val recommendedLauncherPackages: List<String> = listOf(
        "com.sec.android.app.launcher"
    )
    override val bundledWhitelistAsset: String? = null

    override fun isCurrentRom(): Boolean {
        val mfg = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        if (mfg == "samsung" || brand == "samsung") {
            return true
        }
        return SystemPropReader.get("ro.build.version.oneui").isNotEmpty()
    }
}
