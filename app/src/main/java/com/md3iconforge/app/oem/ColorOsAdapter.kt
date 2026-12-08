package com.md3iconforge.app.oem

import android.os.Build
import com.md3iconforge.app.pack.WhitelistCodec
import java.io.File

object ColorOsAdapter : OemAdapter {
    override val id: String = "coloros"
    override val displayName: String = "OPPO / OnePlus (ColorOS)"
    override val recommendedLauncherPackages: List<String> = listOf(
        "com.android.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher"
    )
    override val bundledWhitelistAsset: String = "coloros_whitelist.json"

    private const val LIVE_MORPH_XML = "/my_stock/media/theme/uxicons/morph_icons_whitelist.xml"
    private const val LIVE_UXICONS_DIR = "/my_product/media/theme/uxicons/hdpi"

    override fun isCurrentRom(): Boolean {
        val mfg = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        if (mfg in setOf("oppo", "oneplus", "realme") || brand in setOf("oppo", "oneplus", "realme")) {
            return true
        }
        return SystemPropReader.get("ro.build.version.oplusrom").isNotEmpty() ||
            SystemPropReader.get("ro.build.version.opporom").isNotEmpty()
    }

    override fun loadLiveRomWhitelist(): Set<String> {
        val result = linkedSetOf<String>()
        runCatching {
            val xmlFile = File(LIVE_MORPH_XML)
            if (xmlFile.exists() && xmlFile.canRead()) {
                result.addAll(WhitelistCodec.parseAny(xmlFile.readText(Charsets.UTF_8)))
            }
        }
        runCatching {
            val dir = File(LIVE_UXICONS_DIR)
            if (dir.isDirectory && dir.canRead()) {
                dir.listFiles()?.forEach { child ->
                    val name = child.name
                    if (child.isDirectory && !name.startsWith("icons-") && name.contains('.')) {
                        result.add(name)
                    }
                }
            }
        }
        return result
    }

    override fun buildRefreshLauncherCommand(launcherPkg: String): String {
        // Force-stop first so launcher cannot flush stale icons back to app_icons.db, then clear cache
        return "am force-stop $launcherPkg; sleep 0.3; rm -f /data/user_de/0/$launcherPkg/databases/app_icons.db* /data/user/0/$launcherPkg/databases/app_icons.db* /data/data/$launcherPkg/databases/app_icons.db*"
    }
}
