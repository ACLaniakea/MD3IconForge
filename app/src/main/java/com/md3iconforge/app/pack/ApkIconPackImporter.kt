package com.md3iconforge.app.pack

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import com.md3iconforge.app.data.IconRepository
import com.md3iconforge.app.data.IconSource
import com.md3iconforge.app.data.InstalledIconPack
import com.md3iconforge.app.icon.LocalMonochromeConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

class ApkIconPackImporter(
    private val context: Context,
    private val repository: IconRepository
) {
    private val pm: PackageManager = context.packageManager

    suspend fun discoverIconPacks(): List<InstalledIconPack> = withContext(Dispatchers.IO) {
        val seen = linkedMapOf<String, InstalledIconPack>()
        for (action in ICON_PACK_ACTIONS) {
            val intent = Intent(action)
            val resolved = runCatching {
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || seen.containsKey(pkg)) continue
                val label = runCatching { info.loadLabel(pm)?.toString() }.getOrNull() ?: pkg
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                seen[pkg] = InstalledIconPack(pkg, label, icon)
            }
        }
        seen.values.sortedBy { it.label.lowercase() }
    }

    suspend fun importFromPack(
        packPackageName: String,
        targetPackages: List<String>,
        iconScale: Float
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val packRes = pm.getResourcesForApplication(packPackageName)
            val mapping = loadAppFilter(packPackageName, packRes)
            if (mapping.isEmpty()) {
                throw IllegalStateException("无法在该图标包中找到 appfilter.xml 映射")
            }

            var importedCount = 0
            for (targetPkg in targetPackages) {
                val drawableName = mapping[targetPkg] ?: continue
                val drawable = loadPackDrawable(packPackageName, packRes, drawableName) ?: continue
                val monoBitmap = LocalMonochromeConverter.normalizePackDrawable(drawable, iconScale)
                repository.saveIcon(
                    packageName = targetPkg,
                    bitmap = monoBitmap,
                    source = IconSource.APK_PACK
                )
                monoBitmap.recycle()
                importedCount++
            }
            importedCount
        }
    }

    private fun loadAppFilter(packPkg: String, res: Resources): Map<String, String> {
        // 1. Try res/xml/appfilter.xml
        val xmlId = res.getIdentifier("appfilter", "xml", packPkg)
        if (xmlId != 0) {
            val map = linkedMapOf<String, String>()
            res.getXml(xmlId).use { parser ->
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val component = parser.getAttributeValue(null, "component").orEmpty()
                        val drawable = parser.getAttributeValue(null, "drawable").orEmpty().trim()
                        val pkg = AppFilterParser.extractPackageName(component)
                        if (pkg != null && drawable.isNotBlank() && !map.containsKey(pkg)) {
                            map[pkg] = drawable
                        }
                    }
                    event = parser.next()
                }
            }
            if (map.isNotEmpty()) return map
        }

        // 2. Fallback to assets/appfilter.xml
        return runCatching {
            res.assets.open("appfilter.xml").use { input ->
                AppFilterParser.parse(input)
            }
        }.getOrDefault(emptyMap())
    }

    @Suppress("DEPRECATION")
    private fun loadPackDrawable(packPkg: String, res: Resources, drawableName: String): Drawable? {
        val cleanName = drawableName.substringBeforeLast('.')
        val resId = res.getIdentifier(cleanName, "drawable", packPkg)
        if (resId == 0) return null
        return runCatching { res.getDrawable(resId, null) }.getOrNull()
    }

    companion object {
        private val ICON_PACK_ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "app.lawnchair.icons.THEMED_ICON",
            "com.gau.go.launcherex.theme",
            "com.anddoes.launcher.THEME"
        )
    }
}
