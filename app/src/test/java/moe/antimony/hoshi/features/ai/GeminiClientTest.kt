package moe.antimony.hoshi.features.ai

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiClientTest {
    private val apiKey = "AIzaTestKey_123"

    @Test
    fun postsToModelEndpointWithKeyOnlyInHeader() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"OK"}]}}]}"""))
            val client = GeminiClient(OkHttpClient(), server.url("/"))

            val text = client.generate(apiKey, "gemini-3.5-flash-lite", GeminiPrompt("system", "user"))

            assertEquals("OK", text)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1beta/models/gemini-3.5-flash-lite:generateContent", request.path)
            assertEquals(apiKey, request.getHeader("x-goog-api-key"))
            assertFalse(request.path!!.contains(apiKey))
            assertFalse(request.body.readUtf8().contains(apiKey))
        }
    }

    @Test
    fun serviceErrorsAreTypedAndNeverEchoTheKey() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(400).setBody(
                    """{"error":{"code":400,"message":"API key not valid: $apiKey","status":"INVALID_ARGUMENT",
                    "details":[{"reason":"API_KEY_INVALID"}]}}""",
                ),
            )
            val client = GeminiClient(OkHttpClient(), server.url("/"))

            try {
                client.generate(apiKey, "gemini-3.5-flash-lite", GeminiPrompt("system", "user"))
                fail("Expected failure")
            } catch (error: AiException) {
                assertEquals(AiFailure.InvalidApiKey, error.failure)
                assertEquals(400, error.statusCode)
                assertFalse(error.message!!.contains(apiKey))
                assertTrue(error.message!!.contains("***"))
            }
        }
    }

    @Test
    fun unreachableServerIsANetworkFailure() = runBlocking {
        val server = MockWebServer().apply { start() }
        val url = server.url("/")
        server.shutdown()
        try {
            GeminiClient(OkHttpClient(), url).generate(apiKey, "gemini-3.5-flash-lite", GeminiPrompt("s", "u"))
            fail("Expected failure")
        } catch (error: AiException) {
            assertEquals(AiFailure.Network, error.failure)
        }
    }
}
