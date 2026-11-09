package moe.antimony.hoshi.features.ai

import androidx.annotation.StringRes
import moe.antimony.hoshi.R

/** Global (profile-independent) settings for contextual AI explanations in lookup popups. */
data class AiSettings(
    val enabled: Boolean = true,
    val model: String = DefaultModel,
    val explanationLanguage: String = DefaultExplanationLanguage,
    /** Keystore ciphertext; never the plain key. */
    val encryptedApiKey: String = "",
) {
    val hasApiKey: Boolean get() = encryptedApiKey.isNotEmpty()

    /** The popup only offers the AI button when a request could actually be sent. */
    val isReady: Boolean get() = enabled && hasApiKey && model.isNotBlank()

    companion object {
        const val DefaultModel = "gemini-3.5-flash-lite"
        const val DefaultExplanationLanguage = "English"
    }
}

/** Preset model choices shown in settings; any other model ID can still be entered. */
internal enum class AiModelPreset(val modelId: String, @param:StringRes val descriptionRes: Int) {
    FlashLite("gemini-3.5-flash-lite", R.string.ai_model_flash_lite_description),
    Flash("gemini-3.8-flash", R.string.ai_model_flash_description),
    ;

    companion object {
        fun forModel(model: String): AiModelPreset? = entries.firstOrNull { it.modelId == model.trim() }
    }
}

/** What the reader looked up and where. Sentence may be empty (e.g. typed Dictionary searches). */
data class AiExplainRequest(
    val expression: String,
    val reading: String = "",
    val matched: String = "",
    val sentence: String = "",
    val documentTitle: String? = null,
    /** Surrounding text, used only to resolve references and nuance in [sentence]. */
    val contextBefore: String = "",
    val contextAfter: String = "",
)

enum class AiFailure(@param:StringRes val messageRes: Int) {
    MissingApiKey(R.string.ai_error_missing_key),
    UnreadableApiKey(R.string.ai_error_unreadable_key),
    InvalidApiKey(R.string.ai_error_invalid_key),
    ModelNotFound(R.string.ai_error_model_not_found),
    RateLimited(R.string.ai_error_rate_limited),
    Network(R.string.ai_error_network),
    Blocked(R.string.ai_error_blocked),
    EmptyResponse(R.string.ai_error_empty),
    Service(R.string.ai_error_service),
}

class AiException(
    val failure: AiFailure,
    message: String? = null,
    cause: Throwable? = null,
    val statusCode: Int? = null,
) : Exception(message ?: failure.name, cause)
