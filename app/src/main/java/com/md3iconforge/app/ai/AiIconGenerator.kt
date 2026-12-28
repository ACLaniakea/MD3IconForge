package com.md3iconforge.app.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.Base64
import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.IconRepository
import com.md3iconforge.app.data.IconSource
import com.md3iconforge.app.data.TokenUsage
import com.md3iconforge.app.icon.SvgRenderer
import com.md3iconforge.app.icon.SvgSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class AiGenerateResult(
    val bitmap: Bitmap,
    val usage: TokenUsage?,
    val svgContent: String? = null
)

data class AiTestResult(
    val message: String,
    val usage: TokenUsage?
)

class AiIconGenerator(
    private val repository: IconRepository
) {
    suspend fun generatePreview(
        packageName: String,
        appLabel: String,
        originalDrawable: Drawable?,
        aiConfig: AiConfig,
        iconScale: Float,
        extraInstruction: String = ""
    ): Result<AiGenerateResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(aiConfig.apiKey.isNotBlank()) { "请先在设置中填写 API Key" }
            require(aiConfig.baseUrl.isNotBlank()) { "请先在设置中填写 Base URL" }
            require(aiConfig.model.isNotBlank()) { "请先在设置中填写模型名称" }

            val effectiveConfig = if (extraInstruction.isNotBlank()) {
                aiConfig.copy(
                    customPrompt = "${aiConfig.customPrompt}\nAdditional user instruction: ${extraInstruction.trim()}"
                )
            } else {
                aiConfig
            }

            val base64Icon = originalDrawable?.let { encodeDrawableToBase64(it) }
            val payload = AiPayloadHelper.buildRequestJson(
                config = effectiveConfig,
                appLabel = appLabel,
                packageName = packageName,
                iconPngBase64 = base64Icon
            )
            val responseText = AiHttpClient.post(aiConfig, payload)
            val parsed = AiPayloadHelper.extractResultFromResponse(
                aiConfig.providerType,
                responseText
            )
            val sanitizedSvg = SvgSanitizer.sanitize(parsed.text)
                ?: throw IllegalStateException("AI 未返回有效的 <svg>...</svg> 内容")

            val bitmap = SvgRenderer.renderToMonochromeBitmap(sanitizedSvg, iconScale)
            AiGenerateResult(bitmap = bitmap, usage = parsed.usage, svgContent = sanitizedSvg)
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun generateAndSave(
        packageName: String,
        appLabel: String,
        originalDrawable: Drawable?,
        aiConfig: AiConfig,
        iconScale: Float,
        extraInstruction: String = ""
    ): Result<AiGenerateResult> = withContext(Dispatchers.IO) {
        generatePreview(
            packageName = packageName,
            appLabel = appLabel,
            originalDrawable = originalDrawable,
            aiConfig = aiConfig,
            iconScale = iconScale,
            extraInstruction = extraInstruction
        ).onSuccess { res ->
            repository.saveIcon(
                packageName = packageName,
                bitmap = res.bitmap,
                source = IconSource.AI_SVG,
                svgContent = res.svgContent
            )
        }
    }

    suspend fun testConnection(aiConfig: AiConfig): Result<AiTestResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(aiConfig.apiKey.isNotBlank()) { "API Key 不能为空" }
            require(aiConfig.baseUrl.isNotBlank()) { "Base URL 不能为空" }
            require(aiConfig.model.isNotBlank()) { "模型名称不能为空" }

            val testConfig = aiConfig.copy(
                customPrompt = "Reply with a simple minimal <svg viewBox=\"0 0 24 24\"><circle cx=\"12\" cy=\"12\" r=\"8\" fill=\"#FFFFFF\"/></svg> only."
            )
            val payload = AiPayloadHelper.buildRequestJson(
                config = testConfig,
                appLabel = "Test",
                packageName = "com.example.test",
                iconPngBase64 = null
            )
            val responseText = AiHttpClient.post(testConfig, payload)
            val parsed = AiPayloadHelper.extractResultFromResponse(
                testConfig.providerType,
                responseText
            )
            val tokenNote = parsed.usage?.let { "（消耗 ${it.totalTokens} tokens）" }.orEmpty()
            val svg = SvgSanitizer.sanitize(parsed.text)
            val msg = if (svg != null) {
                "连接成功，模型返回了有效 SVG$tokenNote"
            } else {
                "连接成功$tokenNote，但模型返回内容未包含 SVG：${parsed.text.take(80)}"
            }
            AiTestResult(message = msg, usage = parsed.usage)
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun fetchModels(aiConfig: AiConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(aiConfig.baseUrl.isNotBlank()) { "请先填写 Base URL" }
            require(aiConfig.apiKey.isNotBlank()) { "请先填写 API Key" }

            val body = AiHttpClient.fetchModels(aiConfig)
            val models = AiPayloadHelper.parseModelListResponse(aiConfig.providerType, body)
            if (models.isEmpty()) {
                throw IllegalStateException("接口未返回可用模型列表")
            }
            models
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun encodeDrawableToBase64(drawable: Drawable): String {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        bmp.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
