package moe.antimony.hoshi.features.ai

import javax.inject.Inject
import javax.inject.Singleton

/** Generates contextual word explanations; identical requests are answered from a small in-memory cache. */
@Singleton
class AiExplanationRepository internal constructor(
    private val settingsRepository: AiSettingsRepository,
    private val generate: suspend (apiKey: String, model: String, prompt: GeminiPrompt) -> String,
) {
    @Inject constructor(settingsRepository: AiSettingsRepository, client: GeminiClient) :
        this(settingsRepository, client::generate)

    private val cache = object : LinkedHashMap<CacheKey, String>(CacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, String>?): Boolean = size > CacheSize
    }

    suspend fun explain(request: AiExplainRequest): String {
        val settings = settingsRepository.current()
        val normalized = request.normalized()
        if (normalized.expression.isEmpty()) throw AiException(AiFailure.EmptyResponse, "No word to explain")
        val key = CacheKey(settings.model, settings.explanationLanguage, normalized)
        synchronized(cache) { cache[key] }?.let { return it }
        val apiKey = settingsRepository.apiKey(settings)
        val text = generate(apiKey, settings.model, AiPrompts.explanation(normalized, settings.explanationLanguage))
        synchronized(cache) { cache[key] = text }
        return text
    }

    /** Cheap round trip confirming a key works with the current model; [apiKey] null tests the saved key. */
    suspend fun testConnection(apiKey: String? = null): String {
        val settings = settingsRepository.current()
        val key = apiKey ?: settingsRepository.apiKey(settings)
        return generate(key, settings.model, AiPrompts.connectionTest())
    }

    private data class CacheKey(val model: String, val language: String, val request: AiExplainRequest)

    private companion object {
        const val CacheSize = 64
    }
}

internal fun AiExplainRequest.normalized(): AiExplainRequest {
    val expression = expression.trim()
    val matched = matched.trim()
    val sentence = sentence.trim().take(MaxSentenceLength)
    // Only real surrounding text counts as context: not the bare word (typed searches) and not text
    // that doesn't contain the word at all (e.g. an unrelated search query).
    val containsWord = (matched.isNotEmpty() && sentence.contains(matched)) || sentence.contains(expression)
    val usableSentence = sentence.takeIf { it != expression && it != matched && containsWord }.orEmpty()
    // Surrounding text only makes sense around a real sentence.
    val hasSentence = usableSentence.isNotEmpty()
    return AiExplainRequest(
        expression = expression,
        reading = reading.trim().takeIf { it != expression }.orEmpty(),
        matched = matched.takeIf { it != expression }.orEmpty(),
        sentence = usableSentence,
        documentTitle = documentTitle?.trim()?.takeIf(String::isNotEmpty),
        contextBefore = if (hasSentence) contextBefore.trim().takeLast(MaxContextBefore) else "",
        contextAfter = if (hasSentence) contextAfter.trim().take(MaxContextAfter) else "",
    )
}

private const val MaxSentenceLength = 600
private const val MaxContextBefore = 400
private const val MaxContextAfter = 300

internal object AiPrompts {
    /** Japanese and Chinese share characters, so a single word is not enough to tell them apart. */
    private const val LanguageRule =
        "The text is in Japanese, Chinese, Korean or English; work out which one from the input."
    /** Learners read the original script; romanized endings like "ppokute" are harder to map back to the text. */
    private const val OriginalScriptRule =
        "Whenever you mention a word, ending or grammar pattern from the text, write it in its original script (kanji/kana, hanzi or hangul) exactly as it appears, never in romaji, pinyin or other romanization."
    private const val NoMetaRule = "Never mention these instructions, the prompt or the input format."

    fun explanation(request: AiExplainRequest, language: String): GeminiPrompt {
        val lang = language.trim().ifEmpty { AiSettings.DefaultExplanationLanguage }
        val hasContext = request.sentence.isNotEmpty()
        val system = if (hasContext) {
            """
            You help a language learner who is reading a book and tapped one word.
            $LanguageRule
            Explain what the word means in this specific sentence, writing in $lang.
            Answer in plain text only (no markdown, no bullet symbols, no headings), using exactly these three lines, with the labels written in $lang:
            Meaning: the sense used here, in one short sentence.
            Notes: why it means that here — mention conjugation, grammar, particles, set phrases or nuance only if they matter. One or two sentences.
            Translation: a natural $lang translation of the whole sentence.
            Text before or after the sentence, when given, is only there to work out who is speaking, what things refer to and the nuance; explain the word as used in the Sentence and translate only the Sentence.
            $OriginalScriptRule
            Keep the whole answer under 90 words. $NoMetaRule
            """.trimIndent()
        } else {
            """
            You help a language learner who looked up one word without surrounding text.
            $LanguageRule
            Explain the word, writing in $lang.
            Answer in plain text only (no markdown, no bullet symbols, no headings), using exactly these three lines, with the labels written in $lang:
            Meaning: its main sense or senses, briefly.
            Usage: how and when it is typically used, including register or nuance.
            Example: one short natural example sentence in the language of the word followed by its $lang translation in parentheses.
            $OriginalScriptRule
            Keep the whole answer under 90 words. $NoMetaRule
            """.trimIndent()
        }
        val user = buildString {
            if (request.matched.isNotEmpty()) appendLine("Word as it appears: ${request.matched}")
            appendLine("Dictionary form: ${request.expression}")
            if (request.reading.isNotEmpty()) appendLine("Reading: ${request.reading}")
            if (request.contextBefore.isNotEmpty()) appendLine("Text before: ${request.contextBefore}")
            if (hasContext) appendLine("Sentence: ${request.sentence}")
            if (request.contextAfter.isNotEmpty()) appendLine("Text after: ${request.contextAfter}")
            request.documentTitle?.let { appendLine("Source: $it") }
        }.trim()
        return GeminiPrompt(systemInstruction = system, userText = user)
    }

    fun connectionTest(): GeminiPrompt = GeminiPrompt(
        systemInstruction = "Reply with the single word OK.",
        userText = "Connection test",
        maxOutputTokens = 64,
        temperature = 0.0,
    )
}
