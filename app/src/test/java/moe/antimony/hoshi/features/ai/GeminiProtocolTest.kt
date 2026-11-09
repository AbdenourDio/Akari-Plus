package moe.antimony.hoshi.features.ai

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiProtocolTest {
    private val prompt = GeminiPrompt(systemInstruction = "system", userText = "user", maxOutputTokens = 123)

    @Test
    fun requestCarriesSystemInstructionUserTextAndLimits() {
        val body = GeminiProtocol.requestBody("gemini-3.5-flash-lite", prompt)

        assertEquals("system", body["systemInstruction"]!!.jsonObject["parts"].toString().let { Regex(""""text":"(.*?)"""").find(it)!!.groupValues[1] })
        assertTrue(body["contents"].toString().contains(""""role":"user""""))
        assertTrue(body["contents"].toString().contains(""""text":"user""""))
        val config = body["generationConfig"]!!.jsonObject
        assertEquals("123", config["maxOutputTokens"]!!.jsonPrimitive.content)
        assertEquals("MINIMAL", config["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)
    }

    @Test
    fun thinkingLevelIsOnlySentToGemini3AndLater() {
        assertTrue(GeminiProtocol.supportsThinkingLevel("gemini-3.5-flash-lite"))
        assertTrue(GeminiProtocol.supportsThinkingLevel("models/gemini-3.8-flash"))
        assertTrue(GeminiProtocol.supportsThinkingLevel("gemini-10-pro"))
        assertFalse(GeminiProtocol.supportsThinkingLevel("gemini-2.5-flash"))
        assertFalse(GeminiProtocol.supportsThinkingLevel("gemma-3-27b-it"))
        assertNull(GeminiProtocol.requestBody("gemini-2.5-flash", prompt)["generationConfig"]!!.jsonObject["thinkingConfig"])
    }

    @Test
    fun responseTextJoinsVisiblePartsAndSkipsThoughts() {
        val body = """
            {"candidates":[{"content":{"role":"model","parts":[
              {"text":"internal reasoning","thought":true},
              {"text":"Meaning: to read\n"},
              {"text":"Notes: plain form"}
            ]},"finishReason":"STOP"}]}
        """.trimIndent()

        assertEquals("Meaning: to read\nNotes: plain form", GeminiProtocol.responseText(body))
    }

    @Test
    fun blockedPromptAndSafetyStopAreReportedAsBlocked() {
        assertFailure(AiFailure.Blocked) { GeminiProtocol.responseText("""{"promptFeedback":{"blockReason":"SAFETY"}}""") }
        assertFailure(AiFailure.Blocked) {
            GeminiProtocol.responseText("""{"candidates":[{"content":{"parts":[]},"finishReason":"SAFETY"}]}""")
        }
    }

    @Test
    fun emptyOrMalformedResponsesAreTyped() {
        assertFailure(AiFailure.EmptyResponse) { GeminiProtocol.responseText("""{"candidates":[]}""") }
        assertFailure(AiFailure.EmptyResponse) {
            GeminiProtocol.responseText("""{"candidates":[{"content":{"parts":[{"text":"  "}]},"finishReason":"MAX_TOKENS"}]}""")
        }
        assertFailure(AiFailure.Service) { GeminiProtocol.responseText("not json") }
    }

    @Test
    fun httpErrorsMapToActionableFailures() {
        val invalidKey = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT",
            "details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"API_KEY_INVALID"}]}}"""
        assertEquals(AiFailure.InvalidApiKey, GeminiProtocol.httpFailure(400, invalidKey).failure)
        assertEquals(AiFailure.InvalidApiKey, GeminiProtocol.httpFailure(403, "").failure)
        assertEquals(AiFailure.ModelNotFound, GeminiProtocol.httpFailure(404, """{"error":{"code":404,"status":"NOT_FOUND"}}""").failure)
        assertEquals(AiFailure.RateLimited, GeminiProtocol.httpFailure(429, """{"error":{"status":"RESOURCE_EXHAUSTED"}}""").failure)
        assertEquals(AiFailure.Network, GeminiProtocol.httpFailure(503, "").failure)
        val other = GeminiProtocol.httpFailure(400, """{"error":{"code":400,"message":"Bad field","status":"INVALID_ARGUMENT"}}""")
        assertEquals(AiFailure.Service, other.failure)
        assertEquals("HTTP 400 INVALID_ARGUMENT Bad field", other.message)
    }

    private fun assertFailure(expected: AiFailure, block: () -> Unit) {
        try {
            block()
            fail("Expected $expected")
        } catch (error: AiException) {
            assertEquals(expected, error.failure)
        }
    }
}
