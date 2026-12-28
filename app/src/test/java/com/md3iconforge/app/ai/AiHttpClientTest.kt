package com.md3iconforge.app.ai

import com.md3iconforge.app.data.AiConfig
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

class AiHttpClientTest {
    @get:Rule val server = MockWebServer()
    private val config get() = AiConfig(baseUrl = server.url("/").toString(), apiKey = "local-test")

    private fun cancelInFlight() = runBlocking {
        val job = launch { AiHttpClient.post(config, "{}") }
        withTimeout(4000) {
            while (server.requestCount == 0) delay(10)
        }
        delay(100)
        assertTrue(job.isActive)
        withTimeout(1000) { job.cancelAndJoin() }
        assertTrue(job.isCancelled)
    }

    @Test fun cancellingWhileReadingBodyDoesNotWaitForTimeout() {
        server.enqueue(MockResponse().setBody("incomplete").setBodyDelay(3, TimeUnit.SECONDS))
        cancelInFlight()
        assertEquals(1, server.requestCount)
    }

    @Test fun cancellingDuringBackoffPreventsFurtherRequests() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("unexpected retry"))
        cancelInFlight()
        assertEquals(1, server.requestCount)
    }

    @Test fun rateLimitRetriesAndClientErrorsDoNot() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setBody("ok"))
        server.enqueue(MockResponse().setResponseCode(400))
        server.enqueue(MockResponse().setBody("unexpected retry"))
        assertEquals("ok", AiHttpClient.post(config, "{}"))
        val error = runCatching { AiHttpClient.post(config, "{}") }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(3, server.requestCount)
    }
}
