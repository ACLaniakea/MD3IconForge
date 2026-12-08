package com.md3iconforge.app.oem

object GenericAospAdapter : OemAdapter {
    override val id: String = "generic"
    override val displayName: String = "通用 Android / AOSP"
    override val recommendedLauncherPackages: List<String> = listOf(
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "app.lawnchair"
    )
    override val bundledWhitelistAsset: String? = null

    override fun isCurrentRom(): Boolean = true

    override fun buildRefreshLauncherCommand(launcherPkg: String): String {
        return "am force-stop $launcherPkg; rm -f /data/user_de/0/$launcherPkg/databases/app_icons.db* /data/data/$launcherPkg/databases/app_icons.db*"
    }
}
