package moe.antimony.hoshi.features.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiExplanationRepositoryTest {

    /** Reversible stand-in for the Keystore cipher. */
    private class FakeCredentials : AiCredentialStore {
        override suspend fun encrypt(value: String) = "enc:" + value.reversed()
        override suspend fun decrypt(value: String) = value.removePrefix("enc:").reversed()
    }

    /** In-memory store: file-backed DataStore cannot replace its file on Windows test hosts. */
    private class InMemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(state.value).also { state.value = it } }
    }

    private fun settingsRepository() = AiSettingsRepository(InMemoryPreferences(), FakeCredentials())

    @Test
    fun defaultsAreReadyOnlyAfterAKeyIsSaved() = runBlocking {
        val settings = settingsRepository()
        val initial = settings.settings.first()
        assertEquals(AiSettings.DefaultModel, initial.model)
        assertEquals("English", initial.explanationLanguage)
        assertFalse(initial.isReady)

        assertFalse(settings.saveApiKey("  has space  inside "))
        assertTrue(settings.saveApiKey("  AIzaKey  "))
        val saved = settings.settings.first()
        assertTrue(saved.isReady)
        assertFalse(saved.encryptedApiKey.contains("AIzaKey"))
        assertEquals("AIzaKey", settings.apiKey(saved))

        settings.removeApiKey()
        assertFalse(settings.settings.first().hasApiKey)
    }

    @Test
    fun explanationSendsSentenceContextAndCachesRepeats() = runBlocking {
        val settings = settingsRepository()
        settings.saveApiKey("AIzaKey")
        settings.update { it.copy(explanationLanguage = "French", model = "gemini-3.8-flash") }
        val calls = mutableListOf<Triple<String, String, GeminiPrompt>>()
        val repository = AiExplanationRepository(settings) { key, model, prompt ->
            calls += Triple(key, model, prompt)
            "Meaning: lire"
        }
        val request = AiExplainRequest(
            expression = "読む",
            reading = "よむ",
            matched = "読んだ",
            sentence = "昨日、本を読んだ。",
            documentTitle = "Book",
        )

        assertEquals("Meaning: lire", repository.explain(request))
        assertEquals("Meaning: lire", repository.explain(request))

        assertEquals(1, calls.size)
        val (key, model, prompt) = calls.single()
        assertEquals("AIzaKey", key)
        assertEquals("gemini-3.8-flash", model)
        assertTrue(prompt.systemInstruction.contains("French"))
        assertTrue(prompt.systemInstruction.contains("in this specific sentence"))
        assertTrue(prompt.userText.contains("Word as it appears: 読んだ"))
        assertTrue(prompt.userText.contains("Dictionary form: 読む"))
        assertTrue(prompt.userText.contains("Sentence: 昨日、本を読んだ。"))
        assertTrue(prompt.userText.contains("Source: Book"))
    }

    @Test
    fun typedSearchWithoutSentenceAsksForGeneralExplanation() = runBlocking {
        val settings = settingsRepository()
        settings.saveApiKey("AIzaKey")
        var captured: GeminiPrompt? = null
        val repository = AiExplanationRepository(settings) { _, _, prompt -> captured = prompt; "ok" }

        repository.explain(AiExplainRequest(expression = "読む", reading = "よむ", matched = "読む", sentence = "読む"))

        val prompt = captured!!
        assertTrue(prompt.systemInstruction.contains("without surrounding text"))
        assertFalse(prompt.userText.contains("Sentence:"))
        assertFalse(prompt.userText.contains("Word as it appears"))
    }

    @Test
    fun textThatDoesNotContainTheWordIsNotTreatedAsContext() {
        val unrelated = AiExplainRequest(expression = "O", matched = "O", sentence = "ozomu").normalized()
        assertEquals("", unrelated.sentence)
        val pasted = AiExplainRequest(expression = "読む", matched = "読んだ", sentence = "本を読んだ。").normalized()
        assertEquals("本を読んだ。", pasted.sentence)
    }

    @Test
    fun connectionTestCanCheckAnUnsavedKeyAndSuffixMasksTheSavedOne() = runBlocking {
        val settings = settingsRepository()
        val keys = mutableListOf<String>()
        val repository = AiExplanationRepository(settings) { key, _, _ -> keys += key; "OK" }

        repository.testConnection("AIzaDraftKey")
        assertEquals(listOf("AIzaDraftKey"), keys)
        assertEquals(null, settings.savedKeySuffix())

        settings.saveApiKey("AIzaSavedKey1234")
        repository.testConnection()
        assertEquals("AIzaSavedKey1234", keys.last())
        assertEquals("1234", settings.savedKeySuffix())
        assertEquals("••••••••••••1234", maskedApiKey("1234"))
    }

    @Test
    fun surroundingTextIsSentAroundTheSentenceAndBounded() {
        val request = AiExplainRequest(
            expression = "ジャンプ",
            matched = "ジャンプ",
            sentence = "ジャンプっぽくていいじゃないか。",
            contextBefore = "x".repeat(1000) + "私はこういう展開が大好きなんだ。",
            contextAfter = "そう言って彼は笑った。" + "y".repeat(1000),
        ).normalized()
        assertEquals(400, request.contextBefore.length)
        assertTrue(request.contextBefore.endsWith("私はこういう展開が大好きなんだ。"))
        assertEquals(300, request.contextAfter.length)
        assertTrue(request.contextAfter.startsWith("そう言って彼は笑った。"))

        val prompt = AiPrompts.explanation(request, "English")
        val lines = prompt.userText.lines()
        val before = lines.indexOfFirst { it.startsWith("Text before: ") }
        val sentence = lines.indexOfFirst { it.startsWith("Sentence: ") }
        val after = lines.indexOfFirst { it.startsWith("Text after: ") }
        assertTrue(before in 0 until sentence && sentence < after)
        assertTrue(prompt.systemInstruction.contains("translate only the Sentence"))
    }

    @Test
    fun surroundingTextIsDroppedWithoutARealSentence() {
        val request = AiExplainRequest(expression = "読む", sentence = "読む", contextBefore = "前。", contextAfter = "後。").normalized()
        assertEquals("", request.contextBefore)
        assertEquals("", request.contextAfter)
        assertFalse(AiPrompts.explanation(request, "English").userText.contains("Text before"))
    }

    @Test
    fun promptsCoverEveryContentLanguageInItsOriginalScript() {
        listOf(
            AiPrompts.explanation(AiExplainRequest("読む", sentence = "本を読む人。"), "English"),
            AiPrompts.explanation(AiExplainRequest("読む"), "English"),
        ).forEach { prompt ->
            for (language in listOf("Japanese", "Chinese", "Korean", "English")) assertTrue(prompt.systemInstruction.contains(language))
            assertTrue(prompt.systemInstruction.contains("original script"))
            assertTrue(prompt.systemInstruction.contains("never in romaji"))
            assertFalse(prompt.systemInstruction.contains("Japanese text"))
        }
    }

    @Test
    fun missingKeyFailsBeforeAnyRequest() = runBlocking {
        var called = false
        val repository = AiExplanationRepository(settingsRepository()) { _, _, _ -> called = true; "" }
        try {
            repository.explain(AiExplainRequest(expression = "読む"))
            fail("Expected failure")
        } catch (error: AiException) {
            assertEquals(AiFailure.MissingApiKey, error.failure)
        }
        assertFalse(called)
    }
}
