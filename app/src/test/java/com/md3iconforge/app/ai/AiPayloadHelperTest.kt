package com.md3iconforge.app.ai

import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AiProviderType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPayloadHelperTest {

    @Test
    fun `builds openai endpoint and payload`() {
        val config = AiConfig(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.example.com/v1/",
            apiKey = "sk-test",
            model = "gpt-4o"
        )
        assertEquals("https://api.example.com/v1/chat/completions", AiPayloadHelper.buildEndpointUrl(config))

        val json = JSONObject(
            AiPayloadHelper.buildRequestJson(config, "WeChat", "com.tencent.mm", "AABBCC")
        )
        assertEquals("gpt-4o", json.getString("model"))
        assertTrue(json.has("temperature"))
        val content = json.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals(2, content.length())
        assertEquals("image_url", content.getJSONObject(1).getString("type"))
    }

    @Test
    fun `omits temperature for openai reasoning models and parses array content`() {
        val config = AiConfig(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test",
            model = "o3"
        )
        val json = JSONObject(
            AiPayloadHelper.buildRequestJson(config, "Test", "com.example.test", null)
        )
        assertFalse(json.has("temperature"))

        val arrayResponse = """
            {
              "choices": [
                {
                  "message": {
                    "content": [
                      { "type": "text", "text": "<svg viewBox=\"0 0 24 24\">" },
                      { "type": "text", "text": "<circle cx=\"12\" cy=\"12\" r=\"6\"/></svg>" }
                    ]
                  }
                }
              ],
              "usage": {
                "prompt_tokens": 120,
                "completion_tokens": 45,
                "total_tokens": 165
              }
            }
        """.trimIndent()
        val res = AiPayloadHelper.extractResultFromResponse(AiProviderType.OPENAI_COMPATIBLE, arrayResponse)
        assertEquals("<svg viewBox=\"0 0 24 24\"><circle cx=\"12\" cy=\"12\" r=\"6\"/></svg>", res.text)
        assertEquals(120, res.usage?.promptTokens)
        assertEquals(45, res.usage?.completionTokens)
        assertEquals(165, res.usage?.totalTokens)
    }

    @Test
    fun `builds gemini endpoint and parses response`() {
        val config = AiConfig(
            providerType = AiProviderType.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "AIzaTest",
            model = "gemini-2.5-flash"
        )
        val url = AiPayloadHelper.buildEndpointUrl(config)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=AIzaTest",
            url
        )

        val fakeResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "<svg viewBox=\"0 0 24 24\"><circle cx=\"12\" cy=\"12\" r=\"8\"/></svg>" }
                    ]
                  }
                }
              ],
              "usageMetadata": {
                "promptTokenCount": 200,
                "candidatesTokenCount": 60,
                "totalTokenCount": 260
              }
            }
        """.trimIndent()
        val res = AiPayloadHelper.extractResultFromResponse(AiProviderType.GEMINI, fakeResponse)
        assertTrue(res.text.contains("<svg"))
        assertEquals(260, res.usage?.totalTokens)
    }

    @Test
    fun `builds anthropic endpoint payload and parses response`() {
        val config = AiConfig(
            providerType = AiProviderType.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "sk-ant-test",
            model = "claude-sonnet-4-20250514"
        )
        assertEquals("https://api.anthropic.com/v1/messages", AiPayloadHelper.buildEndpointUrl(config))

        val json = JSONObject(
            AiPayloadHelper.buildRequestJson(config, "Alipay", "com.eg.android.AlipayGphone", "BASE64PNG")
        )
        assertEquals("claude-sonnet-4-20250514", json.getString("model"))
        val content = json.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("image", content.getJSONObject(0).getString("type"))
        assertEquals("text", content.getJSONObject(1).getString("type"))

        val fakeResponse = """
            {
              "content": [
                { "type": "text", "text": "<svg viewBox=\"0 0 24 24\"><path d=\"M0 0\"/></svg>" }
              ],
              "usage": {
                "input_tokens": 150,
                "output_tokens": 50
              }
            }
        """.trimIndent()
        val res = AiPayloadHelper.extractResultFromResponse(AiProviderType.ANTHROPIC, fakeResponse)
        assertTrue(res.text.contains("<svg"))
        assertEquals(150, res.usage?.promptTokens)
        assertEquals(50, res.usage?.completionTokens)
        assertEquals(200, res.usage?.totalTokens)
    }

    @Test
    fun `builds model list urls and parses responses`() {
        val openaiCfg = AiConfig(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.example.com/v1/chat/completions",
            apiKey = "sk-1"
        )
        assertEquals("https://api.example.com/v1/models", AiPayloadHelper.buildModelsEndpointUrl(openaiCfg))
        val openaiModels = AiPayloadHelper.parseModelListResponse(
            AiProviderType.OPENAI_COMPATIBLE,
            """{"data":[{"id":"gpt-4o"},{"id":"gpt-4o-mini"},{"id":"gpt-4o"}]}"""
        )
        assertEquals(listOf("gpt-4o", "gpt-4o-mini"), openaiModels)

        val geminiCfg = AiConfig(
            providerType = AiProviderType.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com",
            apiKey = "AIzaKey"
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models?key=AIzaKey",
            AiPayloadHelper.buildModelsEndpointUrl(geminiCfg)
        )
        val geminiModels = AiPayloadHelper.parseModelListResponse(
            AiProviderType.GEMINI,
            """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/embedding-001","supportedGenerationMethods":["embedContent"]}]}"""
        )
        assertEquals(listOf("gemini-2.5-flash"), geminiModels)

        val anthropicCfg = AiConfig(
            providerType = AiProviderType.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "sk-ant"
        )
        assertEquals("https://api.anthropic.com/v1/models", AiPayloadHelper.buildModelsEndpointUrl(anthropicCfg))
        val anthropicModels = AiPayloadHelper.parseModelListResponse(
            AiProviderType.ANTHROPIC,
            """{"data":[{"id":"claude-sonnet-4-20250514"}]}"""
        )
        assertEquals(listOf("claude-sonnet-4-20250514"), anthropicModels)
    }
}
