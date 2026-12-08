package com.md3iconforge.app.ai

import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AiProviderType
import com.md3iconforge.app.data.TokenUsage
import org.json.JSONArray
import org.json.JSONObject

data class AiResponseResult(
    val text: String,
    val usage: TokenUsage?
)

object AiPayloadHelper {

    fun buildEndpointUrl(config: AiConfig): String {
        val base = config.baseUrl.trim().trimEnd('/')
        return when (config.providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
            }
            AiProviderType.GEMINI -> {
                val cleanBase = base.removeSuffix("/v1beta")
                val model = config.model.trim().removePrefix("models/")
                "$cleanBase/v1beta/models/$model:generateContent?key=${config.apiKey.trim()}"
            }
            AiProviderType.ANTHROPIC -> {
                when {
                    base.endsWith("/messages") -> base
                    base.endsWith("/v1") -> "$base/messages"
                    else -> "$base/v1/messages"
                }
            }
        }
    }

    fun buildModelsEndpointUrl(config: AiConfig): String {
        val base = config.baseUrl.trim().trimEnd('/')
        return when (config.providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                val clean = base.removeSuffix("/chat/completions")
                "$clean/models"
            }
            AiProviderType.GEMINI -> {
                val cleanBase = base.removeSuffix("/v1beta")
                "$cleanBase/v1beta/models?key=${config.apiKey.trim()}"
            }
            AiProviderType.ANTHROPIC -> {
                when {
                    base.endsWith("/messages") -> base.removeSuffix("/messages") + "/models"
                    base.endsWith("/v1") -> "$base/models"
                    else -> "$base/v1/models"
                }
            }
        }
    }

    fun parseModelListResponse(providerType: AiProviderType, responseBody: String): List<String> {
        val root = JSONObject(responseBody)
        return when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE,
            AiProviderType.ANTHROPIC -> {
                val data = root.optJSONArray("data") ?: return emptyList()
                buildList {
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val id = item.optString("id", "").trim()
                        if (id.isNotEmpty()) add(id)
                    }
                }.distinct().sorted()
            }
            AiProviderType.GEMINI -> {
                val models = root.optJSONArray("models") ?: return emptyList()
                buildList {
                    for (i in 0 until models.length()) {
                        val item = models.optJSONObject(i) ?: continue
                        val methods = item.optJSONArray("supportedGenerationMethods")
                        if (methods != null) {
                            var supportsGenerate = false
                            for (j in 0 until methods.length()) {
                                if (methods.optString(j) == "generateContent") {
                                    supportsGenerate = true
                                    break
                                }
                            }
                            if (!supportsGenerate) continue
                        }
                        val name = item.optString("name", "").removePrefix("models/").trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }.distinct().sorted()
            }
        }
    }

    fun buildRequestJson(
        config: AiConfig,
        appLabel: String,
        packageName: String,
        iconPngBase64: String?
    ): String {
        val userText = buildString {
            append(config.customPrompt.ifBlank { AiConfig.DEFAULT_AI_PROMPT })
            append("\nApp name: ").append(appLabel)
            append("\nPackage: ").append(packageName)
        }

        return when (config.providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                val contentArray = JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", userText)
                    })
                    if (!iconPngBase64.isNullOrBlank()) {
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/png;base64,$iconPngBase64")
                            })
                        })
                    }
                }
                val modelName = config.model.trim()
                val isReasoningModel = isOpenAiReasoningModel(modelName)
                JSONObject().apply {
                    put("model", modelName)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", contentArray)
                        })
                    })
                    if (!isReasoningModel) {
                        put("temperature", 0.2)
                        put("max_tokens", 4096)
                    }
                }.toString()
            }

            AiProviderType.GEMINI -> {
                val parts = JSONArray().apply {
                    put(JSONObject().apply {
                        put("text", userText)
                    })
                    if (!iconPngBase64.isNullOrBlank()) {
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "image/png")
                                put("data", iconPngBase64)
                            })
                        })
                    }
                }
                JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", parts)
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.2)
                        put("maxOutputTokens", 4096)
                    })
                }.toString()
            }

            AiProviderType.ANTHROPIC -> {
                val contentArray = JSONArray().apply {
                    if (!iconPngBase64.isNullOrBlank()) {
                        put(JSONObject().apply {
                            put("type", "image")
                            put("source", JSONObject().apply {
                                put("type", "base64")
                                put("media_type", "image/png")
                                put("data", iconPngBase64)
                            })
                        })
                    }
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", userText)
                    })
                }
                JSONObject().apply {
                    put("model", config.model.trim())
                    put("max_tokens", 4096)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", contentArray)
                        })
                    })
                }.toString()
            }
        }
    }

    fun extractTextFromResponse(providerType: AiProviderType, responseBody: String): String {
        return extractResultFromResponse(providerType, responseBody).text
    }

    fun extractResultFromResponse(providerType: AiProviderType, responseBody: String): AiResponseResult {
        val root = JSONObject(responseBody)
        val text = when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                val choices = root.optJSONArray("choices")
                    ?: throw IllegalStateException("Missing 'choices' in OpenAI response")
                if (choices.length() == 0) {
                    throw IllegalStateException("Empty 'choices' in OpenAI response")
                }
                val message = choices.getJSONObject(0).getJSONObject("message")
                val contentObj = message.get("content")
                when (contentObj) {
                    is String -> contentObj
                    is JSONArray -> {
                        val sb = StringBuilder()
                        for (i in 0 until contentObj.length()) {
                            val item = contentObj.optJSONObject(i) ?: continue
                            if (item.optString("type") == "text" && item.has("text")) {
                                sb.append(item.getString("text"))
                            }
                        }
                        sb.toString()
                    }
                    else -> contentObj.toString()
                }
            }

            AiProviderType.GEMINI -> {
                val candidates = root.optJSONArray("candidates")
                    ?: throw IllegalStateException("Missing 'candidates' in Gemini response")
                if (candidates.length() == 0) {
                    throw IllegalStateException("Empty 'candidates' in Gemini response")
                }
                val content = candidates.getJSONObject(0).getJSONObject("content")
                val parts = content.getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (part.has("text")) {
                        sb.append(part.getString("text"))
                    }
                }
                sb.toString()
            }

            AiProviderType.ANTHROPIC -> {
                val content = root.optJSONArray("content")
                    ?: throw IllegalStateException("Missing 'content' in Anthropic response")
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val block = content.optJSONObject(i) ?: continue
                    if (block.optString("type") == "text" && block.has("text")) {
                        sb.append(block.getString("text"))
                    }
                }
                sb.toString()
            }
        }
        val usage = parseTokenUsage(providerType, root)
        return AiResponseResult(text = text, usage = usage)
    }

    private fun parseTokenUsage(providerType: AiProviderType, root: JSONObject): TokenUsage? {
        return when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                val u = root.optJSONObject("usage") ?: return null
                val prompt = u.optInt("prompt_tokens", 0)
                val completion = u.optInt("completion_tokens", 0)
                val total = u.optInt("total_tokens", prompt + completion)
                TokenUsage(prompt, completion, total)
            }
            AiProviderType.GEMINI -> {
                val u = root.optJSONObject("usageMetadata") ?: return null
                val prompt = u.optInt("promptTokenCount", 0)
                val completion = u.optInt("candidatesTokenCount", 0)
                val total = u.optInt("totalTokenCount", prompt + completion)
                TokenUsage(prompt, completion, total)
            }
            AiProviderType.ANTHROPIC -> {
                val u = root.optJSONObject("usage") ?: return null
                val prompt = u.optInt("input_tokens", 0)
                val completion = u.optInt("output_tokens", 0)
                TokenUsage(prompt, completion, prompt + completion)
            }
        }
    }

    private fun isOpenAiReasoningModel(model: String): Boolean {
        val lower = model.lowercase()
        return lower.startsWith("o1") || lower.startsWith("o3") || lower.startsWith("o4")
    }
}
