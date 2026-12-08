package com.md3iconforge.app.oem

interface OemAdapter {
    val id: String
    val displayName: String
    val recommendedLauncherPackages: List<String>
    val bundledWhitelistAsset: String?

    fun isCurrentRom(): Boolean

    fun loadLiveRomWhitelist(): Set<String> = emptySet()

    fun buildRefreshLauncherCommand(launcherPkg: String): String =
        "am force-stop $launcherPkg"
}

internal object SystemPropReader {
    fun get(key: String): String {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java, String::class.java)
            method.invoke(null, key, "") as? String ?: ""
        } catch (_: Throwable) {
            ""
        }
    }
}
