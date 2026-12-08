package com.md3iconforge.app.pack

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.md3iconforge.app.data.AppColorStyle
import com.md3iconforge.app.data.AppThemeMode
import com.md3iconforge.app.data.HookMode
import com.md3iconforge.app.data.IconMeta
import com.md3iconforge.app.data.IconRepository
import com.md3iconforge.app.data.IconSource
import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.data.SyncMergePolicy
import com.md3iconforge.app.data.SyncedSettings
import com.md3iconforge.app.icon.SvgRenderer
import com.md3iconforge.app.icon.SvgSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ZipIconPackManager(
    private val repository: IconRepository
) {
    data class ImportResult(
        val importedCount: Int,
        val skippedCount: Int,
        val whitelistMerged: Int = 0,
        val promptsMerged: Int = 0,
        val settingsApplied: Boolean = false
    )

    suspend fun exportPack(
        outputStream: OutputStream,
        filterPackages: Set<String>? = null,
        onlyAiDrawn: Boolean = false,
        whitelist: Set<String>? = null,
        customPrompts: List<PromptPreset>? = null,
        syncedSettings: SyncedSettings? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val basePackages = if (onlyAiDrawn) {
                repository.listAiDrawnPackages()
            } else {
                repository.listSavedPackages()
            }
            val packages = if (filterPackages != null) {
                basePackages.filter { filterPackages.contains(it) }
            } else {
                basePackages
            }
            val allMeta = repository.getAllMeta()
            val metaJson = JSONObject()
            for (pkg in packages) {
                val m = allMeta[pkg]
                if (m != null) {
                    metaJson.put(
                        pkg,
                        JSONObject().apply {
                            put("source", m.source.id)
                            put("updatedAt", m.updatedAt)
                        }
                    )
                }
            }
            val manifest = JSONObject().apply {
                put("format", "md3iconforge-pack-v2")
                put("exportedAt", System.currentTimeMillis())
                put("packages", JSONArray(packages))
                put("meta", metaJson)
            }

            ZipOutputStream(outputStream).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                for (pkg in packages) {
                    val pngFile = repository.getPngFile(pkg)
                    if (pngFile != null && pngFile.exists()) {
                        zos.putNextEntry(ZipEntry("icons/$pkg.png"))
                        pngFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                    val svgFile = repository.getSvgFile(pkg)
                    if (svgFile != null && svgFile.exists()) {
                        zos.putNextEntry(ZipEntry("icons/$pkg.svg"))
                        svgFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }

                if (whitelist != null) {
                    zos.putNextEntry(ZipEntry("whitelist.json"))
                    val wlJson = JSONObject().apply {
                        put("packages", JSONArray(whitelist.sorted()))
                    }
                    zos.write(wlJson.toString(2).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }

                if (!customPrompts.isNullOrEmpty()) {
                    zos.putNextEntry(ZipEntry("prompts.json"))
                    val arr = JSONArray()
                    for (p in customPrompts) {
                        if (p.isBuiltIn) continue
                        arr.put(
                            JSONObject().apply {
                                put("id", p.id)
                                put("name", p.name)
                                put("description", p.description)
                                put("prompt", p.prompt)
                            }
                        )
                    }
                    zos.write(arr.toString(2).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }

                if (syncedSettings != null) {
                    zos.putNextEntry(ZipEntry("settings.json"))
                    val settingsObj = JSONObject().apply {
                        syncedSettings.hookEnabled?.let { put("hookEnabled", it) }
                        syncedSettings.hookMode?.let { put("hookMode", it.id) }
                        syncedSettings.iconScale?.let { put("iconScale", it.toDouble()) }
                        syncedSettings.themeMode?.let { put("themeMode", it.id) }
                        syncedSettings.colorStyle?.let { put("colorStyle", it.id) }
                        syncedSettings.activePromptPresetId?.let { put("activePromptPresetId", it) }
                        syncedSettings.currentCustomPrompt?.let { put("currentCustomPrompt", it) }
                    }
                    zos.write(settingsObj.toString(2).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            packages.size
        }
    }

    suspend fun importPack(
        inputStream: InputStream,
        iconScale: Float,
        mergePolicy: SyncMergePolicy = SyncMergePolicy.OVERWRITE,
        allowedPackages: Set<String>? = null,
        onWhitelistLoaded: ((Set<String>) -> Int)? = null,
        onPromptsLoaded: ((List<PromptPreset>) -> Int)? = null,
        onSettingsLoaded: ((SyncedSettings) -> Boolean)? = null
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val pngBytesMap = mutableMapOf<String, ByteArray>()
            val svgTextMap = mutableMapOf<String, String>()
            var manifestText: String? = null
            var whitelistText: String? = null
            var promptsText: String? = null
            var settingsText: String? = null

            ZipInputStream(inputStream).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.substringAfterLast('/')
                        when {
                            name == "manifest.json" -> {
                                manifestText = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            name == "whitelist.json" -> {
                                whitelistText = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            name == "prompts.json" -> {
                                promptsText = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            name == "settings.json" -> {
                                settingsText = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            name.endsWith(".png", ignoreCase = true) -> {
                                val pkg = name.removeSuffix(".png")
                                if (repository.isValidPackageName(pkg)) {
                                    pngBytesMap[pkg] = zis.readBytes()
                                }
                            }
                            name.endsWith(".svg", ignoreCase = true) -> {
                                val pkg = name.removeSuffix(".svg")
                                if (repository.isValidPackageName(pkg)) {
                                    svgTextMap[pkg] = zis.readBytes().toString(Charsets.UTF_8)
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val incomingMeta = parseManifestMeta(manifestText)
            val localMeta = repository.getAllMeta()
            val allPkgs = (pngBytesMap.keys + svgTextMap.keys).distinct()
            var imported = 0
            var skipped = 0

            for (pkg in allPkgs) {
                if (allowedPackages != null && !allowedPackages.contains(pkg)) {
                    skipped++
                    continue
                }
                val existing = localMeta[pkg]
                val incoming = incomingMeta[pkg]
                val shouldImport = when (mergePolicy) {
                    SyncMergePolicy.OVERWRITE -> true
                    SyncMergePolicy.SKIP_EXISTING -> existing == null && !repository.hasCustomIcon(pkg)
                    SyncMergePolicy.KEEP_NEWER -> {
                        if (existing == null && !repository.hasCustomIcon(pkg)) {
                            true
                        } else if (incoming != null && existing != null) {
                            incoming.updatedAt > existing.updatedAt
                        } else {
                            false
                        }
                    }
                }
                if (!shouldImport) {
                    skipped++
                    continue
                }

                val svgRaw = svgTextMap[pkg]
                val sanitizedSvg = svgRaw?.let { SvgSanitizer.sanitize(it) }
                val pngBytes = pngBytesMap[pkg]
                val bitmap: Bitmap? = when {
                    sanitizedSvg != null -> runCatching {
                        SvgRenderer.renderToMonochromeBitmap(sanitizedSvg, iconScale)
                    }.getOrNull()
                    pngBytes != null -> BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
                    else -> null
                }

                if (bitmap != null) {
                    val source = incoming?.source ?: IconSource.ZIP_PACK
                    val updatedAt = incoming?.updatedAt?.takeIf { it > 0L } ?: System.currentTimeMillis()
                    repository.saveIcon(
                        packageName = pkg,
                        bitmap = bitmap,
                        source = source,
                        svgContent = sanitizedSvg,
                        updatedAt = updatedAt
                    )
                    bitmap.recycle()
                    imported++
                } else {
                    skipped++
                }
            }

            val whitelistMerged = if (onWhitelistLoaded != null && !whitelistText.isNullOrBlank()) {
                val parsedWl = WhitelistCodec.parseAny(whitelistText!!)
                if (parsedWl.isNotEmpty()) onWhitelistLoaded(parsedWl) else 0
            } else 0

            val promptsMerged = if (onPromptsLoaded != null && !promptsText.isNullOrBlank()) {
                val parsedPrompts = parsePromptsJson(promptsText!!)
                if (parsedPrompts.isNotEmpty()) onPromptsLoaded(parsedPrompts) else 0
            } else 0

            val settingsApplied = if (onSettingsLoaded != null && !settingsText.isNullOrBlank()) {
                val parsedSettings = parseSettingsJson(settingsText!!)
                if (parsedSettings != null) onSettingsLoaded(parsedSettings) else false
            } else false

            ImportResult(
                importedCount = imported,
                skippedCount = skipped,
                whitelistMerged = whitelistMerged,
                promptsMerged = promptsMerged,
                settingsApplied = settingsApplied
            )
        }
    }

    private fun parseManifestMeta(raw: String?): Map<String, IconMeta> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val metaObj = root.optJSONObject("meta") ?: return@runCatching emptyMap()
            val result = mutableMapOf<String, IconMeta>()
            val keys = metaObj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val item = metaObj.optJSONObject(pkg) ?: continue
                val src = IconSource.fromId(item.optString("source")) ?: IconSource.ZIP_PACK
                val updatedAt = item.optLong("updatedAt", 0L)
                result[pkg] = IconMeta(source = src, updatedAt = updatedAt)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun parsePromptsJson(raw: String): List<PromptPreset> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val prompt = obj.optString("prompt")
                    if (id.isNotBlank() && prompt.isNotBlank()) {
                        add(
                            PromptPreset(
                                id = id,
                                name = obj.optString("name", "同步预设"),
                                description = obj.optString("description", ""),
                                prompt = prompt,
                                isBuiltIn = false
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSettingsJson(raw: String): SyncedSettings? {
        return runCatching {
            val obj = JSONObject(raw)
            SyncedSettings(
                hookEnabled = if (obj.has("hookEnabled")) obj.optBoolean("hookEnabled") else null,
                hookMode = obj.optString("hookMode", "").takeIf { it.isNotEmpty() }?.let { HookMode.fromId(it) },
                iconScale = if (obj.has("iconScale")) obj.optDouble("iconScale").toFloat() else null,
                themeMode = obj.optString("themeMode", "").takeIf { it.isNotEmpty() }?.let { AppThemeMode.fromId(it) },
                colorStyle = obj.optString("colorStyle", "").takeIf { it.isNotEmpty() }?.let { AppColorStyle.fromId(it) },
                activePromptPresetId = obj.optString("activePromptPresetId", "").takeIf { it.isNotBlank() },
                currentCustomPrompt = obj.optString("currentCustomPrompt", "").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }
}
