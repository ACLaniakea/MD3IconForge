package com.md3iconforge.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import com.md3iconforge.app.data.AppEntry
import com.md3iconforge.app.data.IconRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppScanner(
    private val context: Context,
    private val repository: IconRepository
) {
    suspend fun scanLaunchableApps(
        whitelistedPackages: Set<String> = emptySet(),
        perAppScales: Map<String, Float> = emptyMap()
    ): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = runCatching {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())
        val sources = repository.getAllSources()
        val seen = linkedMapOf<String, AppEntry>()

        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || seen.containsKey(pkg)) continue

            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val drawable = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            val hasNativeMono = runCatching {
                (drawable as? AdaptiveIconDrawable)?.monochrome != null
            }.getOrDefault(false)
            val hasCustom = repository.hasCustomIcon(pkg)
            val preview = if (hasCustom) runCatching { repository.loadPreviewBitmap(pkg) }.getOrNull() else null

            seen[pkg] = AppEntry(
                packageName = pkg,
                label = label,
                originalDrawable = drawable,
                hasNativeMonochrome = hasNativeMono,
                hasCustomIcon = hasCustom,
                customSource = sources[pkg],
                customPreviewBitmap = preview,
                isWhitelisted = whitelistedPackages.contains(pkg),
                customScale = perAppScales[pkg]
            )
        }

        seen.values.sortedWith(
            compareBy<AppEntry> { it.hasNativeMonochrome }
                .thenByDescending { it.hasCustomIcon }
                .thenBy { it.label.lowercase() }
        )
    }
}
