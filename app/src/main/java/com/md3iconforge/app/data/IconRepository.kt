package com.md3iconforge.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.md3iconforge.app.icon.SvgRenderer
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class IconRepository(
    private val context: Context,
    private val prefsStore: PrefsStore
) {
    private val iconsDir: File by lazy {
        File(context.filesDir, "icons").apply { mkdirs() }
    }

    private val metaFile: File by lazy {
        File(iconsDir, "meta.json")
    }

    fun isValidPackageName(packageName: String): Boolean {
        return PACKAGE_NAME_REGEX.matches(packageName)
    }

    fun getPngFile(packageName: String): File? {
        if (!isValidPackageName(packageName)) return null
        return File(iconsDir, "$packageName.png")
    }

    fun getSvgFile(packageName: String): File? {
        if (!isValidPackageName(packageName)) return null
        return File(iconsDir, "$packageName.svg")
    }

    fun hasCustomIcon(packageName: String): Boolean {
        val file = getPngFile(packageName) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun loadPreviewBitmap(packageName: String): Bitmap? {
        val file = getPngFile(packageName) ?: return null
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    fun loadSvg(packageName: String): String? {
        val file = getSvgFile(packageName) ?: return null
        if (!file.exists()) return null
        return file.readText(Charsets.UTF_8)
    }

    @Synchronized
    fun saveIcon(
        packageName: String,
        bitmap: Bitmap,
        source: IconSource,
        svgContent: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        if (!isValidPackageName(packageName)) {
            throw IllegalArgumentException("Invalid package name: $packageName")
        }
        val pngFile = File(iconsDir, "$packageName.png")
        FileOutputStream(pngFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val svgFile = File(iconsDir, "$packageName.svg")
        if (!svgContent.isNullOrBlank()) {
            svgFile.writeText(svgContent, Charsets.UTF_8)
        } else if (svgFile.exists()) {
            svgFile.delete()
        }

        val meta = readMetaJson()
        val entry = JSONObject().apply {
            put("source", source.id)
            put("updatedAt", updatedAt)
        }
        meta.put(packageName, entry)
        writeMetaJson(meta)

        val current = prefsStore.getOverriddenPackages().toMutableSet()
        current.add(packageName)
        prefsStore.setOverriddenPackages(current)
        val b64 = Base64.encodeToString(pngFile.readBytes(), Base64.NO_WRAP)
        prefsStore.saveIconBase64(packageName, b64)
    }

    @Synchronized
    fun deleteIcon(packageName: String) {
        if (!isValidPackageName(packageName)) return
        File(iconsDir, "$packageName.png").delete()
        File(iconsDir, "$packageName.svg").delete()

        val meta = readMetaJson()
        meta.remove(packageName)
        writeMetaJson(meta)

        val current = prefsStore.getOverriddenPackages().toMutableSet()
        current.remove(packageName)
        prefsStore.setOverriddenPackages(current)
        prefsStore.removeIconBase64(packageName)
    }

    @Synchronized
    fun syncExistingIconsToPrefs(
        iconScale: Float = 0.46f,
        forceRerenderSvg: Boolean = false,
        perAppScales: Map<String, Float> = emptyMap()
    ): Int {
        val saved = listSavedPackages()
        var rerendered = 0
        for (pkg in saved) {
            val effectiveScale = perAppScales[pkg] ?: iconScale
            val pngFile = getPngFile(pkg)
            val svgFile = getSvgFile(pkg)
            val needsRerender = svgFile != null && svgFile.exists() && (
                forceRerenderSvg || (pngFile != null && pngFile.exists() && readBitmapWidth(pngFile) < SvgRenderer.ICON_SIZE_PX)
                )
            if (needsRerender && svgFile != null && pngFile != null) {
                runCatching {
                    val svg = svgFile.readText(Charsets.UTF_8)
                    val bmp = SvgRenderer.renderToMonochromeBitmap(svg, effectiveScale)
                    FileOutputStream(pngFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    bmp.recycle()
                    val b64 = Base64.encodeToString(pngFile.readBytes(), Base64.NO_WRAP)
                    prefsStore.saveIconBase64(pkg, b64)
                    rerendered++
                }
            } else if (prefsStore.getIconBase64(pkg) == null && pngFile != null && pngFile.exists()) {
                val b64 = Base64.encodeToString(pngFile.readBytes(), Base64.NO_WRAP)
                prefsStore.saveIconBase64(pkg, b64)
            }
        }
        val currentOverridden = prefsStore.getOverriddenPackages()
        if (saved.isNotEmpty() && !currentOverridden.containsAll(saved)) {
            prefsStore.setOverriddenPackages((currentOverridden + saved).toSet())
        }
        return rerendered
    }

    private fun readBitmapWidth(file: File): Int {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth
    }

    @Synchronized
    fun getIconSource(packageName: String): IconSource? {
        val meta = readMetaJson()
        val obj = meta.optJSONObject(packageName) ?: return null
        return IconSource.fromId(obj.optString("source"))
    }

    @Synchronized
    fun getAllSources(): Map<String, IconSource> {
        return getAllMeta().mapValues { it.value.source }
    }

    @Synchronized
    fun getAllMeta(): Map<String, IconMeta> {
        val meta = readMetaJson()
        val result = mutableMapOf<String, IconMeta>()
        val keys = meta.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            val obj = meta.optJSONObject(pkg) ?: continue
            val src = IconSource.fromId(obj.optString("source")) ?: continue
            val updatedAt = obj.optLong("updatedAt", 0L)
            result[pkg] = IconMeta(source = src, updatedAt = updatedAt)
        }
        return result
    }

    fun listAiDrawnPackages(): List<String> {
        val meta = getAllMeta()
        return listSavedPackages().filter { pkg ->
            val src = meta[pkg]?.source
            src == IconSource.AI_SVG || src == IconSource.MANUAL_DRAW ||
                (getSvgFile(pkg)?.exists() == true)
        }
    }

    fun listSavedPackages(): List<String> {
        return iconsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".png") }
            ?.map { it.name.removeSuffix(".png") }
            ?.filter { isValidPackageName(it) }
            ?.sorted()
            ?: emptyList()
    }

    private fun readMetaJson(): JSONObject {
        if (!metaFile.exists()) return JSONObject()
        return try {
            JSONObject(metaFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun writeMetaJson(json: JSONObject) {
        metaFile.writeText(json.toString(2), Charsets.UTF_8)
    }

    companion object {
        val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9._]+$")
    }
}
