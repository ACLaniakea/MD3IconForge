package com.md3iconforge.app.oem

import android.os.Build

object HyperOsAdapter : OemAdapter {
    override val id: String = "hyperos"
    override val displayName: String = "Xiaomi / Redmi (HyperOS / MIUI)"
    override val recommendedLauncherPackages: List<String> = listOf(
        "com.miui.home",
        "com.mi.android.globallauncher"
    )
    override val bundledWhitelistAsset: String? = null

    override fun isCurrentRom(): Boolean {
        val mfg = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        if (mfg == "xiaomi" || brand in setOf("xiaomi", "redmi", "poco")) {
            return true
        }
        return SystemPropReader.get("ro.miui.ui.version.name").isNotEmpty()
    }

    override fun buildRefreshLauncherCommand(launcherPkg: String): String {
        return "am force-stop $launcherPkg; rm -f /data/data/$launcherPkg/databases/app_icons.db*"
    }
}
