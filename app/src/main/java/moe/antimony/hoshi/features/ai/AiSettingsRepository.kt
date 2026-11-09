package moe.antimony.hoshi.features.ai

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiSettingsDataStore by preferencesDataStore(name = AiSettingsRepository.DataStoreName)

@Singleton
class AiSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val credentials: AiCredentialStore,
) {
    @Inject constructor(@ApplicationContext context: Context, cipher: AiCredentialCipher) :
        this(context.aiSettingsDataStore, cipher)

    val settings: Flow<AiSettings> = dataStore.data.map { it.toAiSettings() }.distinctUntilChanged()

    /** Applies [transform] to the latest stored state; the API key can only change through [saveApiKey]. */
    suspend fun update(transform: (AiSettings) -> AiSettings) {
        dataStore.edit { preferences ->
            val current = preferences.toAiSettings()
            val next = transform(current)
            preferences[KEY_ENABLED] = next.enabled
            preferences[KEY_MODEL] = next.model.trim().ifEmpty { AiSettings.DefaultModel }
            preferences[KEY_LANGUAGE] = next.explanationLanguage.trim().ifEmpty { AiSettings.DefaultExplanationLanguage }
        }
    }

    /** Returns false when the draft is not a plausible key; nothing is stored in that case. */
    suspend fun saveApiKey(draft: String): Boolean {
        val key = normalizedAiApiKey(draft) ?: return false
        val encrypted = credentials.encrypt(key)
        dataStore.edit { it[KEY_API_KEY] = encrypted }
        return true
    }

    suspend fun removeApiKey() {
        dataStore.edit { it.remove(KEY_API_KEY) }
    }

    /** Plain key for one request; never cache or log it. */
    internal suspend fun apiKey(settings: AiSettings): String {
        if (!settings.hasApiKey) throw AiException(AiFailure.MissingApiKey)
        return credentials.decrypt(settings.encryptedApiKey)
    }

    internal suspend fun current(): AiSettings = settings.first()

    /** Last four characters of the saved key, so the UI can show "••••abcd" without exposing it. */
    suspend fun savedKeySuffix(): String? {
        val settings = current()
        if (!settings.hasApiKey) return null
        return runCatching { credentials.decrypt(settings.encryptedApiKey).takeLast(4) }.getOrNull()
    }

    private fun Preferences.toAiSettings() = AiSettings(
        enabled = this[KEY_ENABLED] ?: true,
        model = this[KEY_MODEL]?.takeIf(String::isNotBlank) ?: AiSettings.DefaultModel,
        explanationLanguage = this[KEY_LANGUAGE]?.takeIf(String::isNotBlank) ?: AiSettings.DefaultExplanationLanguage,
        encryptedApiKey = this[KEY_API_KEY].orEmpty(),
    )

    companion object {
        const val DataStoreName = "ai-settings"
        private val KEY_ENABLED = booleanPreferencesKey("enabled")
        private val KEY_MODEL = stringPreferencesKey("model")
        private val KEY_LANGUAGE = stringPreferencesKey("explanationLanguage")
        private val KEY_API_KEY = stringPreferencesKey("geminiApiKeyCiphertext")
    }
}
