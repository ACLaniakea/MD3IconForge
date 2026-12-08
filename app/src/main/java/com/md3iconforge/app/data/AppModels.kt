package com.md3iconforge.app.data

import android.graphics.Bitmap
import android.graphics.drawable.Drawable

enum class IconSource(val id: String, val displayName: String) {
    AI_SVG("ai_svg", "AI 生成"),
    APK_PACK("apk_pack", "图标包导入"),
    ZIP_PACK("zip_pack", "ZIP 导入"),
    LOCAL_CONVERT("local_convert", "本地转换"),
    MANUAL_DRAW("manual_draw", "手绘图标");

    companion object {
        fun fromId(id: String?): IconSource? = entries.firstOrNull { it.id == id }
    }
}

enum class AiProviderType(val id: String, val displayName: String) {
    OPENAI_COMPATIBLE("openai", "OpenAI 兼容"),
    GEMINI("gemini", "Google Gemini"),
    ANTHROPIC("anthropic", "Anthropic Claude");

    companion object {
        fun fromId(id: String?): AiProviderType =
            entries.firstOrNull { it.id == id } ?: OPENAI_COMPATIBLE
    }
}

data class AiPreset(
    val name: String,
    val providerType: AiProviderType,
    val baseUrl: String,
    val model: String
) {
    companion object {
        val PRESETS = listOf(
            AiPreset("OpenAI", AiProviderType.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "gpt-4o"),
            AiPreset("Gemini", AiProviderType.GEMINI, "https://generativelanguage.googleapis.com", "gemini-2.5-flash"),
            AiPreset("Claude", AiProviderType.ANTHROPIC, "https://api.anthropic.com", "claude-sonnet-4-20250514"),
            AiPreset("OpenRouter", AiProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
            AiPreset("通义千问", AiProviderType.OPENAI_COMPATIBLE, "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-vl-max"),
            AiPreset("硅基流动", AiProviderType.OPENAI_COMPATIBLE, "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-VL-72B-Instruct"),
            AiPreset("DeepSeek", AiProviderType.OPENAI_COMPATIBLE, "https://api.deepseek.com/v1", "deepseek-chat")
        )
    }
}

enum class HookMode(val id: String, val displayName: String, val description: String) {
    MONOCHROME_LAYER(
        "monochrome_layer",
        "原生单色层",
        "注入单色层，跟随系统主题"
    ),
    FORCE_MONET(
        "force_monet",
        "强制 Monet 取色",
        "动态取色重绘前景与背景"
    );

    companion object {
        fun fromId(id: String?): HookMode =
            entries.firstOrNull { it.id == id } ?: MONOCHROME_LAYER
    }
}

data class AiConfig(
    val providerType: AiProviderType = AiProviderType.OPENAI_COMPATIBLE,
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o",
    val customPrompt: String = DEFAULT_AI_PROMPT,
    val concurrency: Int = 2
) {
    companion object {
        const val DEFAULT_AI_PROMPT =
            "Convert this app icon into a clean, minimalist Material Design 3 (Material You) monochrome icon SVG. " +
                "Rules: 1) Output ONLY valid <svg>...</svg> code with viewBox=\"0 0 24 24\" or \"0 0 108 108\". " +
                "2) Use ONLY pure white (#FFFFFF) for foreground shapes/paths and transparent background (no background rectangle). " +
                "3) Keep geometry bold, clean, recognizable at small sizes, avoiding tiny details or gradients."
    }
}

data class HookConfig(
    val enabled: Boolean = true,
    val mode: HookMode = HookMode.MONOCHROME_LAYER,
    val iconScale: Float = 0.46f,
    val versionStamp: Long = 1L
)

data class AppEntry(
    val packageName: String,
    val label: String,
    val originalDrawable: Drawable?,
    val hasNativeMonochrome: Boolean,
    val hasCustomIcon: Boolean,
    val customSource: IconSource? = null,
    val customPreviewBitmap: Bitmap? = null,
    val isWhitelisted: Boolean = false,
    val customScale: Float? = null
)

data class InstalledIconPack(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

data class TokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens
)

data class TokenStats(
    val totalCalls: Int = 0,
    val totalPromptTokens: Long = 0L,
    val totalCompletionTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val lastPromptTokens: Int = 0,
    val lastCompletionTokens: Int = 0,
    val lastTotalTokens: Int = 0
)

data class TokenLogEntry(
    val timestamp: Long,
    val appLabel: String,
    val packageName: String,
    val model: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int
)

data class SavedAiProvider(
    val id: String,
    val name: String,
    val providerType: AiProviderType,
    val baseUrl: String,
    val apiKey: String,
    val model: String
)

data class PromptPreset(
    val id: String,
    val name: String,
    val description: String,
    val prompt: String,
    val isBuiltIn: Boolean = false
) {
    companion object {
        val BUILT_IN_PRESETS = listOf(
            PromptPreset(
                id = "builtin_md3_solid",
                name = "MD3 极简实心",
                description = "经典 Material You 实心单色轮廓",
                prompt = AiConfig.DEFAULT_AI_PROMPT,
                isBuiltIn = true
            ),
            PromptPreset(
                id = "builtin_md3_outline",
                name = "MD3 极简线条",
                description = "统一粗细的纯白线性描边风格",
                prompt = "Convert this app icon into a clean, minimalist Material Design 3 monochrome LINE-ART SVG. " +
                    "Rules: 1) Output ONLY valid <svg>...</svg> code with viewBox=\"0 0 24 24\". " +
                    "2) Use ONLY stroke=\"#FFFFFF\" with fill=\"none\", stroke-width=\"2\", stroke-linecap=\"round\", stroke-linejoin=\"round\", and transparent background. " +
                    "3) Keep paths crisp, uncluttered, and legible at small launcher sizes.",
                isBuiltIn = true
            ),
            PromptPreset(
                id = "builtin_geometric",
                name = "几何扁平剪影",
                description = "高度抽象的纯几何块面，无文字杂项",
                prompt = "Redesign this app icon as an ultra-clean geometric Material You monochrome silhouette SVG. " +
                    "Rules: 1) Output ONLY valid <svg>...</svg> code with viewBox=\"0 0 24 24\". " +
                    "2) Use ONLY pure white (#FFFFFF) filled geometric primitives/paths and transparent background. " +
                    "3) Distill the core symbol into 1-3 bold geometric shapes; remove all text, letters, and fine noise.",
                isBuiltIn = true
            ),
            PromptPreset(
                id = "builtin_rounded",
                name = "圆润柔和风格",
                description = "大圆角与柔和曲线，适配圆形蒙版",
                prompt = "Convert this app icon into a soft, rounded Material Design 3 monochrome icon SVG. " +
                    "Rules: 1) Output ONLY valid <svg>...</svg> code with viewBox=\"0 0 24 24\". " +
                    "2) Use ONLY pure white (#FFFFFF) shapes/strokes with generous rounded corners and smooth curves on a transparent background. " +
                    "3) Balance proportions cleanly for a circular adaptive icon mask.",
                isBuiltIn = true
            ),
            PromptPreset(
                id = "builtin_badge",
                name = "高辨识徽章",
                description = "保留核心字母或标志特征，适合游戏与工具",
                prompt = "Transform this app icon into a high-contrast Material You monochrome emblem/badge SVG. " +
                    "Rules: 1) Output ONLY valid <svg>...</svg> code with viewBox=\"0 0 24 24\". " +
                    "2) Use ONLY pure white (#FFFFFF) with transparent background (use negative-space cutouts where helpful). " +
                    "3) Preserve the app's signature emblem or bold monogram silhouette so it remains instantly recognizable.",
                isBuiltIn = true
            )
        )
    }
}

enum class SyncMergePolicy(
    val id: String,
    val displayName: String,
    val description: String
) {
    KEEP_NEWER("keep_newer", "保留最新", "按修改时间保留较新的图标"),
    OVERWRITE("overwrite", "覆盖本地", "使用导入/云端图标覆盖本地已有图标"),
    SKIP_EXISTING("skip_existing", "仅补全缺失", "保留本地已有图标，仅导入缺失的应用");

    companion object {
        fun fromId(id: String?): SyncMergePolicy =
            entries.firstOrNull { it.id == id } ?: KEEP_NEWER
    }
}

data class WebDavConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remotePath: String = "MD3IconForge/icons_sync.zip",
    val syncWhitelist: Boolean = true,
    val syncPrompts: Boolean = true,
    val syncSettings: Boolean = true,
    val mergePolicy: SyncMergePolicy = SyncMergePolicy.KEEP_NEWER,
    val lastSyncTime: Long = 0L,
    val lastSyncSummary: String = ""
)

data class IconMeta(
    val source: IconSource,
    val updatedAt: Long
)

enum class AppThemeMode(val id: String, val displayName: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色模式"),
    DARK("dark", "深色模式");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class AppColorStyle(val id: String, val displayName: String) {
    DYNAMIC("dynamic", "系统取色"),
    BLUE("blue", "蔚蓝"),
    GREEN("green", "森绿"),
    PURPLE("purple", "藤紫"),
    ORANGE("orange", "琥珀"),
    MONOCHROME("monochrome", "极简黑白");

    companion object {
        fun fromId(id: String?): AppColorStyle =
            entries.firstOrNull { it.id == id } ?: DYNAMIC
    }
}

data class AppThemeConfig(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorStyle: AppColorStyle = AppColorStyle.DYNAMIC
)

data class SyncedSettings(
    val hookEnabled: Boolean? = null,
    val hookMode: HookMode? = null,
    val iconScale: Float? = null,
    val themeMode: AppThemeMode? = null,
    val colorStyle: AppColorStyle? = null,
    val activePromptPresetId: String? = null,
    val currentCustomPrompt: String? = null
)

data class PendingIconResult(
    val packageName: String,
    val appLabel: String,
    val originalDrawable: Drawable?,
    val bitmap: Bitmap,
    val svgContent: String?,
    val source: IconSource,
    val existingPreviewBitmap: Bitmap? = null,
    val isRetrying: Boolean = false,
    val selected: Boolean = true
)
