package com.md3iconforge.app.ai

import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AiProviderType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

internal object AiHttpClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()
    private val modelsClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val backoffs = longArrayOf(1500L, 3000L)

    private fun request(config: AiConfig, url: String) = Request.Builder().url(url).apply {
        val key = config.apiKey.trim()
        when (config.providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> header("Authorization", "Bearer $key")
            AiProviderType.ANTHROPIC -> {
                header("x-api-key", key)
                header("anthropic-version", "2023-06-01")
            }
            AiProviderType.GEMINI -> header("x-goog-api-key", key)
        }
    }

    suspend fun fetchModels(config: AiConfig): String {
        val request = request(config, AiPayloadHelper.buildModelsEndpointUrl(config)).build()
        return modelsClient.newCall(request).awaitBody()
    }

    suspend fun post(config: AiConfig, jsonBody: String): String {
        val request = request(config, AiPayloadHelper.buildEndpointUrl(config))
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            try {
                return client.newCall(request).awaitBody()
            } catch (e: IOException) {
                if (attempt >= backoffs.size) throw e
                delay(backoffs[attempt++])
            }
        }
    }

    // Keep cancellation wired to the call until the response body has been read and closed.
    private suspend fun Call.awaitBody(): String = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resumeWith(runCatching {
                    response.use {
                        val text = it.body?.string().orEmpty()
                        if (!it.isSuccessful) {
                            val message = "HTTP ${it.code}: ${text.take(300)}"
                            if (it.code == 429 || it.code >= 500) throw IOException(message)
                            throw IllegalStateException(message)
                        }
                        text
                    }
                })
            }
        })
    }
}
