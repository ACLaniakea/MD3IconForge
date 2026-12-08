package com.md3iconforge.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.md3iconforge.app.sync.WebDavSyncManager
import org.json.JSONArray
import org.json.JSONObject

class PrefsStore(context: Context) {

    private val prefs: SharedPreferences = openWorldReadableOrPrivate(context)

    @SuppressLint("WorldReadableFiles")
    private fun openWorldReadableOrPrivate(context: Context): SharedPreferences {
        return try {
            @Suppress("DEPRECATION")
            context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: Throwable) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun getHookConfig(): HookConfig {
        var scale = prefs.getFloat(KEY_ICON_SCALE, 0.46f)
        if (!prefs.getBoolean(KEY_SCALE_MIGRATED_V2, false)) {
            if (scale > 0.56f) {
                scale = 0.46f
                prefs.edit()
                    .putFloat(KEY_ICON_SCALE, scale)
                    .putBoolean(KEY_SCALE_MIGRATED_V2, true)
                    .commit()
            } else {
                prefs.edit().putBoolean(KEY_SCALE_MIGRATED_V2, true).commit()
            }
        }
        return HookConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            mode = HookMode.fromId(prefs.getString(KEY_HOOK_MODE, HookMode.MONOCHROME_LAYER.id)),
            iconScale = scale.coerceIn(0.30f, 0.68f),
            versionStamp = prefs.getLong(KEY_VERSION_STAMP, 1L)
        )
    }

    fun saveHookConfig(config: HookConfig) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_HOOK_MODE, config.mode.id)
            .putFloat(KEY_ICON_SCALE, config.iconScale.coerceIn(0.30f, 0.68f))
            .putBoolean(KEY_SCALE_MIGRATED_V2, true)
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun getAiConfig(): AiConfig {
        return AiConfig(
            providerType = AiProviderType.fromId(
                prefs.getString(KEY_AI_PROVIDER, AiProviderType.OPENAI_COMPATIBLE.id)
            ),
            baseUrl = prefs.getString(KEY_AI_BASE_URL, "https://api.openai.com/v1")
                ?: "https://api.openai.com/v1",
            apiKey = prefs.getString(KEY_AI_API_KEY, "") ?: "",
            model = prefs.getString(KEY_AI_MODEL, "gpt-4o") ?: "gpt-4o",
            customPrompt = prefs.getString(KEY_AI_PROMPT, AiConfig.DEFAULT_AI_PROMPT)
                ?: AiConfig.DEFAULT_AI_PROMPT,
            concurrency = prefs.getInt(KEY_AI_CONCURRENCY, 2).coerceIn(1, 4)
        )
    }

    fun saveAiConfig(config: AiConfig) {
        prefs.edit()
            .putString(KEY_AI_PROVIDER, config.providerType.id)
            .putString(KEY_AI_BASE_URL, config.baseUrl.trim())
            .putString(KEY_AI_API_KEY, config.apiKey.trim())
            .putString(KEY_AI_MODEL, config.model.trim())
            .putString(KEY_AI_PROMPT, config.customPrompt.trim())
            .putInt(KEY_AI_CONCURRENCY, config.concurrency.coerceIn(1, 4))
            .apply()
    }

    fun getOverriddenPackages(): Set<String> {
        return prefs.getStringSet(KEY_OVERRIDDEN_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    fun setOverriddenPackages(packages: Set<String>) {
        prefs.edit()
            .putStringSet(KEY_OVERRIDDEN_PACKAGES, packages.toSet())
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun bumpVersionStamp() {
        prefs.edit()
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun getIconBase64(packageName: String): String? =
        prefs.getString("$KEY_ICON_B64_PREFIX$packageName", null)

    fun saveIconBase64(packageName: String, base64Png: String) {
        prefs.edit()
            .putString("$KEY_ICON_B64_PREFIX$packageName", base64Png)
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun removeIconBase64(packageName: String) {
        prefs.edit()
            .remove("$KEY_ICON_B64_PREFIX$packageName")
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun getWhitelistedPackages(): Set<String> {
        return prefs.getStringSet(KEY_WHITELISTED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    @Synchronized
    fun setWhitelisted(packageName: String, whitelisted: Boolean) {
        val current = getWhitelistedPackages().toMutableSet()
        if (whitelisted) {
            current.add(packageName)
        } else {
            current.remove(packageName)
        }
        prefs.edit()
            .putStringSet(KEY_WHITELISTED_PACKAGES, current)
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    @Synchronized
    fun addWhitelistedPackages(packages: Collection<String>) {
        mergeWhitelist(packages)
    }

    @Synchronized
    fun mergeWhitelist(packages: Collection<String>): Int {
        if (packages.isEmpty()) return 0
        val current = getWhitelistedPackages().toMutableSet()
        val before = current.size
        current.addAll(packages)
        val added = current.size - before
        if (added > 0) {
            prefs.edit()
                .putStringSet(KEY_WHITELISTED_PACKAGES, current)
                .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
                .commit()
        }
        return added
    }

    @Synchronized
    fun clearWhitelist() {
        prefs.edit()
            .remove(KEY_WHITELISTED_PACKAGES)
            .putLong(KEY_VERSION_STAMP, System.currentTimeMillis())
            .commit()
    }

    fun getTokenStats(): TokenStats {
        return TokenStats(
            totalCalls = prefs.getInt(KEY_TOKEN_CALLS, 0),
            totalPromptTokens = prefs.getLong(KEY_TOKEN_PROMPT_TOTAL, 0L),
            totalCompletionTokens = prefs.getLong(KEY_TOKEN_COMPLETION_TOTAL, 0L),
            totalTokens = prefs.getLong(KEY_TOKEN_TOTAL, 0L),
            lastPromptTokens = prefs.getInt(KEY_TOKEN_LAST_PROMPT, 0),
            lastCompletionTokens = prefs.getInt(KEY_TOKEN_LAST_COMPLETION, 0),
            lastTotalTokens = prefs.getInt(KEY_TOKEN_LAST_TOTAL, 0)
        )
    }

    @Synchronized
    fun recordTokenUsage(usage: TokenUsage) {
        val current = getTokenStats()
        prefs.edit()
            .putInt(KEY_TOKEN_CALLS, current.totalCalls + 1)
            .putLong(KEY_TOKEN_PROMPT_TOTAL, current.totalPromptTokens + usage.promptTokens)
            .putLong(KEY_TOKEN_COMPLETION_TOTAL, current.totalCompletionTokens + usage.completionTokens)
            .putLong(KEY_TOKEN_TOTAL, current.totalTokens + usage.totalTokens)
            .putInt(KEY_TOKEN_LAST_PROMPT, usage.promptTokens)
            .putInt(KEY_TOKEN_LAST_COMPLETION, usage.completionTokens)
            .putInt(KEY_TOKEN_LAST_TOTAL, usage.totalTokens)
            .apply()
    }

    @Synchronized
    fun resetTokenStats() {
        prefs.edit()
            .remove(KEY_TOKEN_CALLS)
            .remove(KEY_TOKEN_PROMPT_TOTAL)
            .remove(KEY_TOKEN_COMPLETION_TOTAL)
            .remove(KEY_TOKEN_TOTAL)
            .remove(KEY_TOKEN_LAST_PROMPT)
            .remove(KEY_TOKEN_LAST_COMPLETION)
            .remove(KEY_TOKEN_LAST_TOTAL)
            .remove(KEY_TOKEN_HISTORY_JSON)
            .apply()
    }

    @Synchronized
    fun getTokenHistory(): List<TokenLogEntry> {
        val raw = prefs.getString(KEY_TOKEN_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        TokenLogEntry(
                            timestamp = obj.optLong("ts", 0L),
                            appLabel = obj.optString("label", ""),
                            packageName = obj.optString("pkg", ""),
                            model = obj.optString("model", ""),
                            promptTokens = obj.optInt("prompt", 0),
                            completionTokens = obj.optInt("completion", 0),
                            totalTokens = obj.optInt("total", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun appendTokenLog(entry: TokenLogEntry) {
        val updated = listOf(entry) + getTokenHistory()
        val trimmed = updated.take(100)
        val arr = JSONArray()
        for (item in trimmed) {
            arr.put(
                JSONObject().apply {
                    put("ts", item.timestamp)
                    put("label", item.appLabel)
                    put("pkg", item.packageName)
                    put("model", item.model)
                    put("prompt", item.promptTokens)
                    put("completion", item.completionTokens)
                    put("total", item.totalTokens)
                }
            )
        }
        prefs.edit().putString(KEY_TOKEN_HISTORY_JSON, arr.toString()).apply()
    }

    @Synchronized
    fun clearTokenHistory() {
        resetTokenStats()
    }

    @Synchronized
    fun getSavedProviders(): List<SavedAiProvider> {
        val raw = prefs.getString(KEY_SAVED_PROVIDERS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        SavedAiProvider(
                            id = id,
                            name = obj.optString("name", "未命名"),
                            providerType = AiProviderType.fromId(obj.optString("providerType")),
                            baseUrl = obj.optString("baseUrl", ""),
                            apiKey = obj.optString("apiKey", ""),
                            model = obj.optString("model", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getActiveProviderId(): String? = prefs.getString(KEY_ACTIVE_PROVIDER_ID, null)

    @Synchronized
    fun upsertSavedProvider(provider: SavedAiProvider) {
        val list = getSavedProviders().toMutableList()
        val idx = list.indexOfFirst { it.id == provider.id }
        if (idx >= 0) {
            list[idx] = provider
        } else {
            list.add(provider)
        }
        writeSavedProviders(list, provider.id)
        val currentPrompt = getAiConfig().customPrompt
        saveAiConfig(
            AiConfig(
                providerType = provider.providerType,
                baseUrl = provider.baseUrl,
                apiKey = provider.apiKey,
                model = provider.model,
                customPrompt = currentPrompt
            )
        )
    }

    @Synchronized
    fun selectSavedProvider(id: String): SavedAiProvider? {
        val list = getSavedProviders()
        val target = list.firstOrNull { it.id == id } ?: return null
        prefs.edit().putString(KEY_ACTIVE_PROVIDER_ID, id).apply()
        val currentPrompt = getAiConfig().customPrompt
        saveAiConfig(
            AiConfig(
                providerType = target.providerType,
                baseUrl = target.baseUrl,
                apiKey = target.apiKey,
                model = target.model,
                customPrompt = currentPrompt
            )
        )
        return target
    }

    @Synchronized
    fun deleteSavedProvider(id: String) {
        val list = getSavedProviders().filterNot { it.id == id }
        val currentActive = getActiveProviderId()
        val nextActive = if (currentActive == id) list.firstOrNull()?.id else currentActive
        writeSavedProviders(list, nextActive)
    }

    private fun writeSavedProviders(list: List<SavedAiProvider>, activeId: String?) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("providerType", p.providerType.id)
                    put("baseUrl", p.baseUrl)
                    put("apiKey", p.apiKey)
                    put("model", p.model)
                }
            )
        }
        val editor = prefs.edit().putString(KEY_SAVED_PROVIDERS_JSON, arr.toString())
        if (activeId != null) {
            editor.putString(KEY_ACTIVE_PROVIDER_ID, activeId)
        } else {
            editor.remove(KEY_ACTIVE_PROVIDER_ID)
        }
        editor.apply()
    }

    fun getSavedPromptPresets(): List<PromptPreset> {
        val raw = prefs.getString(KEY_SAVED_PROMPT_PRESETS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val prompt = obj.optString("prompt")
                    if (id.isEmpty() || prompt.isBlank()) continue
                    add(
                        PromptPreset(
                            id = id,
                            name = obj.optString("name", "自定义风格"),
                            description = obj.optString("description", ""),
                            prompt = prompt,
                            isBuiltIn = false
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getActivePromptPresetId(): String? = prefs.getString(KEY_ACTIVE_PROMPT_PRESET_ID, null)

    fun setActivePromptPresetId(id: String?) {
        val editor = prefs.edit()
        if (id != null) {
            editor.putString(KEY_ACTIVE_PROMPT_PRESET_ID, id)
        } else {
            editor.remove(KEY_ACTIVE_PROMPT_PRESET_ID)
        }
        editor.apply()
    }

    @Synchronized
    fun upsertSavedPromptPreset(preset: PromptPreset) {
        val clean = preset.copy(isBuiltIn = false)
        val list = getSavedPromptPresets().toMutableList()
        val idx = list.indexOfFirst { it.id == clean.id }
        if (idx >= 0) {
            list[idx] = clean
        } else {
            list.add(clean)
        }
        writeSavedPromptPresets(list, clean.id)
    }

    @Synchronized
    fun deleteSavedPromptPreset(id: String) {
        val list = getSavedPromptPresets().filterNot { it.id == id }
        val active = if (getActivePromptPresetId() == id) null else getActivePromptPresetId()
        writeSavedPromptPresets(list, active)
    }

    @Synchronized
    fun mergePromptPresets(incoming: List<PromptPreset>): Int {
        if (incoming.isEmpty()) return 0
        val existing = getSavedPromptPresets().toMutableList()
        val existingIds = existing.mapTo(mutableSetOf()) { it.id }
        var added = 0
        for (p in incoming) {
            if (!p.isBuiltIn && p.id.isNotBlank() && p.prompt.isNotBlank() && existingIds.add(p.id)) {
                existing.add(p.copy(isBuiltIn = false))
                added++
            }
        }
        if (added > 0) {
            writeSavedPromptPresets(existing, getActivePromptPresetId())
        }
        return added
    }

    private fun writeSavedPromptPresets(list: List<PromptPreset>, activeId: String?) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("prompt", p.prompt)
                }
            )
        }
        val editor = prefs.edit().putString(KEY_SAVED_PROMPT_PRESETS_JSON, arr.toString())
        if (activeId != null) {
            editor.putString(KEY_ACTIVE_PROMPT_PRESET_ID, activeId)
        } else {
            editor.remove(KEY_ACTIVE_PROMPT_PRESET_ID)
        }
        editor.apply()
    }

    fun getWebDavConfig(): WebDavConfig {
        val rawUrl = prefs.getString(KEY_WEBDAV_URL, "") ?: ""
        val rawUser = prefs.getString(KEY_WEBDAV_USER, "") ?: ""
        val rawPass = prefs.getString(KEY_WEBDAV_PASS, "") ?: ""
        val rawPath = prefs.getString(KEY_WEBDAV_PATH, "MD3IconForge/icons_sync.zip")
            ?: "MD3IconForge/icons_sync.zip"
        return WebDavConfig(
            serverUrl = WebDavSyncManager.sanitizeSingleLine(rawUrl),
            username = WebDavSyncManager.sanitizeSingleLine(rawUser),
            password = WebDavSyncManager.sanitizePassword(rawPass),
            remotePath = WebDavSyncManager.sanitizeSingleLine(rawPath)
                .ifEmpty { "MD3IconForge/icons_sync.zip" },
            syncWhitelist = prefs.getBoolean(KEY_WEBDAV_SYNC_WHITELIST, true),
            syncPrompts = prefs.getBoolean(KEY_WEBDAV_SYNC_PROMPTS, true),
            syncSettings = prefs.getBoolean(KEY_WEBDAV_SYNC_SETTINGS, true),
            mergePolicy = SyncMergePolicy.fromId(prefs.getString(KEY_WEBDAV_POLICY, SyncMergePolicy.KEEP_NEWER.id)),
            lastSyncTime = prefs.getLong(KEY_WEBDAV_LAST_TIME, 0L),
            lastSyncSummary = prefs.getString(KEY_WEBDAV_LAST_SUMMARY, "") ?: ""
        )
    }

    fun saveWebDavConfig(config: WebDavConfig) {
        prefs.edit()
            .putString(KEY_WEBDAV_URL, WebDavSyncManager.sanitizeSingleLine(config.serverUrl))
            .putString(KEY_WEBDAV_USER, WebDavSyncManager.sanitizeSingleLine(config.username))
            .putString(KEY_WEBDAV_PASS, WebDavSyncManager.sanitizePassword(config.password))
            .putString(
                KEY_WEBDAV_PATH,
                WebDavSyncManager.sanitizeSingleLine(config.remotePath).ifEmpty { "MD3IconForge/icons_sync.zip" }
            )
            .putBoolean(KEY_WEBDAV_SYNC_WHITELIST, config.syncWhitelist)
            .putBoolean(KEY_WEBDAV_SYNC_PROMPTS, config.syncPrompts)
            .putBoolean(KEY_WEBDAV_SYNC_SETTINGS, config.syncSettings)
            .putString(KEY_WEBDAV_POLICY, config.mergePolicy.id)
            .putLong(KEY_WEBDAV_LAST_TIME, config.lastSyncTime)
            .putString(KEY_WEBDAV_LAST_SUMMARY, config.lastSyncSummary)
            .apply()
    }

    fun getThemeConfig(): AppThemeConfig {
        return AppThemeConfig(
            themeMode = AppThemeMode.fromId(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.id)),
            colorStyle = AppColorStyle.fromId(prefs.getString(KEY_COLOR_STYLE, AppColorStyle.DYNAMIC.id))
        )
    }

    fun saveThemeConfig(config: AppThemeConfig) {
        prefs.edit()
            .putString(KEY_THEME_MODE, config.themeMode.id)
            .putString(KEY_COLOR_STYLE, config.colorStyle.id)
            .apply()
    }

    fun isFirstRunEnvCheckDone(): Boolean = prefs.getBoolean(KEY_FIRST_RUN_ENV_CHECK_DONE, false)

    fun markFirstRunEnvCheckDone() {
        prefs.edit().putBoolean(KEY_FIRST_RUN_ENV_CHECK_DONE, true).apply()
    }

    @Synchronized
    fun getAllPerAppScales(): Map<String, Float> {
        val raw = prefs.getString(KEY_PER_APP_SCALES_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Float>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val v = obj.optDouble(pkg, -1.0).toFloat()
                if (v in 0.30f..0.68f) {
                    result[pkg] = v
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun getPerAppScale(packageName: String): Float? = getAllPerAppScales()[packageName]

    @Synchronized
    fun setPerAppScale(packageName: String, scale: Float?) {
        val raw = prefs.getString(KEY_PER_APP_SCALES_JSON, null)
        val obj = try {
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        } catch (_: Exception) {
            JSONObject()
        }
        if (scale == null) {
            obj.remove(packageName)
        } else {
            obj.put(packageName, scale.coerceIn(0.30f, 0.68f).toDouble())
        }
        prefs.edit().putString(KEY_PER_APP_SCALES_JSON, obj.toString()).apply()
    }

    fun exportSyncedSettings(): SyncedSettings {
        val hook = getHookConfig()
        val theme = getThemeConfig()
        val ai = getAiConfig()
        return SyncedSettings(
            hookEnabled = hook.enabled,
            hookMode = hook.mode,
            iconScale = hook.iconScale,
            themeMode = theme.themeMode,
            colorStyle = theme.colorStyle,
            activePromptPresetId = getActivePromptPresetId(),
            currentCustomPrompt = ai.customPrompt
        )
    }

    @Synchronized
    fun applySyncedSettings(settings: SyncedSettings): Boolean {
        var changed = false
        val currentHook = getHookConfig()
        val nextHook = currentHook.copy(
            enabled = settings.hookEnabled ?: currentHook.enabled,
            mode = settings.hookMode ?: currentHook.mode,
            iconScale = (settings.iconScale ?: currentHook.iconScale).coerceIn(0.30f, 0.68f)
        )
        if (nextHook.enabled != currentHook.enabled ||
            nextHook.mode != currentHook.mode ||
            nextHook.iconScale != currentHook.iconScale
        ) {
            saveHookConfig(nextHook)
            changed = true
        }

        val currentTheme = getThemeConfig()
        val nextTheme = currentTheme.copy(
            themeMode = settings.themeMode ?: currentTheme.themeMode,
            colorStyle = settings.colorStyle ?: currentTheme.colorStyle
        )
        if (nextTheme != currentTheme) {
            saveThemeConfig(nextTheme)
            changed = true
        }

        val incomingPrompt = settings.currentCustomPrompt?.trim()
        if (!incomingPrompt.isNullOrEmpty()) {
            val currentAi = getAiConfig()
            if (currentAi.customPrompt != incomingPrompt) {
                saveAiConfig(currentAi.copy(customPrompt = incomingPrompt))
                changed = true
            }
        }
        val incomingPresetId = settings.activePromptPresetId?.trim()
        if (!incomingPresetId.isNullOrEmpty() && incomingPresetId != getActivePromptPresetId()) {
            setActivePromptPresetId(incomingPresetId)
            changed = true
        }
        return changed
    }

    companion object {
        const val PREFS_NAME = "md3_icon_forge_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_HOOK_MODE = "hook_mode"
        const val KEY_ICON_SCALE = "icon_scale"
        const val KEY_SCALE_MIGRATED_V2 = "scale_migrated_v2"
        const val KEY_VERSION_STAMP = "version_stamp"
        const val KEY_OVERRIDDEN_PACKAGES = "overridden_packages"
        const val KEY_WHITELISTED_PACKAGES = "whitelisted_packages"
        const val KEY_ICON_B64_PREFIX = "icon_b64_"

        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_AI_BASE_URL = "ai_base_url"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_PROMPT = "ai_prompt"
        private const val KEY_AI_CONCURRENCY = "ai_concurrency"
        private const val KEY_PER_APP_SCALES_JSON = "per_app_scales_json"

        private const val KEY_TOKEN_CALLS = "token_calls"
        private const val KEY_TOKEN_PROMPT_TOTAL = "token_prompt_total"
        private const val KEY_TOKEN_COMPLETION_TOTAL = "token_completion_total"
        private const val KEY_TOKEN_TOTAL = "token_total"
        private const val KEY_TOKEN_LAST_PROMPT = "token_last_prompt"
        private const val KEY_TOKEN_LAST_COMPLETION = "token_last_completion"
        private const val KEY_TOKEN_LAST_TOTAL = "token_last_total"
        private const val KEY_TOKEN_HISTORY_JSON = "token_history_json"
        private const val KEY_SAVED_PROVIDERS_JSON = "saved_ai_providers_json"
        private const val KEY_ACTIVE_PROVIDER_ID = "active_ai_provider_id"
        private const val KEY_SAVED_PROMPT_PRESETS_JSON = "saved_prompt_presets_json"
        private const val KEY_ACTIVE_PROMPT_PRESET_ID = "active_prompt_preset_id"
        private const val KEY_WEBDAV_URL = "webdav_url"
        private const val KEY_WEBDAV_USER = "webdav_user"
        private const val KEY_WEBDAV_PASS = "webdav_pass"
        private const val KEY_WEBDAV_PATH = "webdav_path"
        private const val KEY_WEBDAV_SYNC_WHITELIST = "webdav_sync_whitelist"
        private const val KEY_WEBDAV_SYNC_PROMPTS = "webdav_sync_prompts"
        private const val KEY_WEBDAV_SYNC_SETTINGS = "webdav_sync_settings"
        private const val KEY_WEBDAV_POLICY = "webdav_policy"
        private const val KEY_WEBDAV_LAST_TIME = "webdav_last_time"
        private const val KEY_WEBDAV_LAST_SUMMARY = "webdav_last_summary"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_COLOR_STYLE = "app_color_style"
        private const val KEY_FIRST_RUN_ENV_CHECK_DONE = "first_run_env_check_done"
    }
}
