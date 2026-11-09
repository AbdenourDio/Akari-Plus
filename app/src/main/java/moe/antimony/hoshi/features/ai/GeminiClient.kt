package moe.antimony.hoshi.features.ai

import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import moe.antimony.hoshi.ui.diagnosticMessage
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal data class GeminiPrompt(
    val systemInstruction: String,
    val userText: String,
    val maxOutputTokens: Int = 700,
    val temperature: Double = 0.3,
)

/** Minimal Gemini `generateContent` transport. The API key travels only in the `x-goog-api-key` header. */
@Singleton
class GeminiClient internal constructor(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) {
    @Inject constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build(),
        DefaultBaseUrl.toHttpUrl(),
    )

    internal suspend fun generate(apiKey: String, model: String, prompt: GeminiPrompt): String {
        val modelId = model.trim().removePrefix("models/")
        val url = baseUrl.newBuilder()
            .addPathSegments("v1beta/models")
            .addPathSegment("$modelId:generateContent")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(GeminiProtocol.requestBody(modelId, prompt).toString().toRequestBody(JsonMediaType))
            .build()
        val body = execute(request, apiKey)
        return GeminiProtocol.responseText(body)
    }

    private suspend fun execute(request: Request, apiKey: String): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(transportFailure(e, apiKey))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val text = response.use { readBody(it, apiKey) }
                    continuation.resume(text)
                } catch (error: Exception) {
                    continuation.resumeWithException(error as? AiException ?: transportFailure(error, apiKey))
                }
            }
        })
    }

    private fun readBody(response: Response, apiKey: String): String {
        val body = response.body ?: throw AiException(AiFailure.EmptyResponse, statusCode = response.code)
        if (body.contentLength() > MaxResponseBytes) throw AiException(AiFailure.Service, "Response too large", statusCode = response.code)
        val text = body.source().use { source ->
            source.request(MaxResponseBytes + 1)
            if (source.buffer.size > MaxResponseBytes) throw AiException(AiFailure.Service, "Response too large", statusCode = response.code)
            source.buffer.readUtf8()
        }
        if (!response.isSuccessful) throw GeminiProtocol.httpFailure(response.code, redact(text, apiKey))
        return text
    }

    private fun transportFailure(error: Throwable, apiKey: String): AiException {
        val safe = redact(error.diagnosticMessage(), apiKey)
        val cause = if (safe == error.diagnosticMessage()) error else IOException(safe).apply { stackTrace = error.stackTrace }
        val message = if (error is InterruptedIOException) "Timed out" else null
        return AiException(AiFailure.Network, message, cause)
    }

    companion object {
        const val DefaultBaseUrl = "https://generativelanguage.googleapis.com/"
        private const val MaxResponseBytes = 2L * 1024 * 1024
        private val JsonMediaType = "application/json; charset=utf-8".toMediaType()

        internal fun redact(text: String, apiKey: String): String =
            if (apiKey.isEmpty()) text else text.replace(apiKey, "***")
    }
}

/** Pure request/response mapping, kept separate from the transport for unit tests. */
internal object GeminiProtocol {
    private val json = Json { ignoreUnknownKeys = true }

    fun requestBody(model: String, prompt: GeminiPrompt): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") { add(buildJsonObject { put("text", prompt.systemInstruction) }) }
        }
        putJsonArray("contents") {
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("parts") { add(buildJsonObject { put("text", prompt.userText) }) }
            })
        }
        putJsonObject("generationConfig") {
            put("maxOutputTokens", prompt.maxOutputTokens)
            put("temperature", prompt.temperature)
            // thinkingLevel is rejected by pre-Gemini-3 models.
            if (supportsThinkingLevel(model)) {
                putJsonObject("thinkingConfig") { put("thinkingLevel", "MINIMAL") }
            }
        }
    }

    fun supportsThinkingLevel(model: String): Boolean {
        val major = Regex("""^gemini-(\d+)""").find(model.trim().removePrefix("models/"))
            ?.groupValues?.get(1)?.toIntOrNull() ?: return false
        return major >= 3
    }

    /** Joins visible text parts of the first candidate; thought summaries are skipped. */
    fun responseText(body: String): String {
        val root = parse(body) ?: throw AiException(AiFailure.Service, "Malformed response")
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (candidate == null) {
            val blockReason = root.objectOrNull("promptFeedback")?.stringOrNull("blockReason")
            if (blockReason != null) throw AiException(AiFailure.Blocked, blockReason)
            throw AiException(AiFailure.EmptyResponse)
        }
        val text = candidate.objectOrNull("content")
            ?.let { it["parts"] as? JsonArray }
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { (it["thought"] as? JsonPrimitive)?.booleanOrNull != true }
            .mapNotNull { it.stringOrNull("text") }
            .joinToString("")
            .trim()
        if (text.isNotEmpty()) return text
        val finishReason = candidate.stringOrNull("finishReason")
        if (finishReason in BlockedFinishReasons) throw AiException(AiFailure.Blocked, finishReason)
        throw AiException(AiFailure.EmptyResponse, finishReason)
    }

    /** Google error envelope: {"error": {"code", "message", "status", "details": [{"reason"}]}}. */
    fun httpFailure(code: Int, body: String): AiException {
        val error = parse(body)?.objectOrNull("error")
        val message = error?.stringOrNull("message")?.takeIf(String::isNotBlank)
        val status = error?.stringOrNull("status")
        val reasons = (error?.get("details") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.stringOrNull("reason") }
        val failure = when {
            "API_KEY_INVALID" in reasons || code == 401 || code == 403 -> AiFailure.InvalidApiKey
            code == 400 && message?.contains("API key", ignoreCase = true) == true -> AiFailure.InvalidApiKey
            code == 404 || status == "NOT_FOUND" -> AiFailure.ModelNotFound
            code == 429 || status == "RESOURCE_EXHAUSTED" -> AiFailure.RateLimited
            code in 500..599 -> AiFailure.Network
            else -> AiFailure.Service
        }
        val detail = listOfNotNull("HTTP $code", status, message).joinToString(" ")
        return AiException(failure, detail, statusCode = code)
    }

    private fun parse(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()

    private fun JsonObject.objectOrNull(name: String): JsonObject? = this[name] as? JsonObject

    private fun JsonObject.stringOrNull(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private val BlockedFinishReasons = setOf("SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "RECITATION")
}
