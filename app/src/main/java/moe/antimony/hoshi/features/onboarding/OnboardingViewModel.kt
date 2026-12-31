package moe.antimony.hoshi.features.onboarding

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.antimony.hoshi.R
import moe.antimony.hoshi.content.ContentLanguageProfile
import moe.antimony.hoshi.di.IoDispatcher
import moe.antimony.hoshi.dictionary.DictionaryRepository
import moe.antimony.hoshi.epub.BookRepository
import moe.antimony.hoshi.profiles.ProfileRepository
import moe.antimony.hoshi.ui.UiText
import moe.antimony.hoshi.ui.withErrorDetails

/** Reuses an existing profile for the language, so choosing twice never creates a second one. */
internal suspend fun ProfileRepository.useLanguage(language: ContentLanguageProfile, name: String) {
    val languageId = language.dictionaryLanguageId
    val current = state.value
    if (current.globalActiveProfile.dictionaryLanguageId == languageId) return
    val profileId = current.primaryProfileIdsByLanguage[languageId] ?: createProfile(name, languageId).id
    activateGlobal(profileId)
}

private val Context.onboardingDataStore by preferencesDataStore(name = "onboarding")

/** Shows the welcome once, and only to someone who has nothing in the app yet. */
@HiltViewModel
internal class OnboardingViewModel internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val hasContent: suspend () -> Boolean,
    private val useLanguage: suspend (ContentLanguageProfile) -> Unit,
    private val coroutineScope: CoroutineScope?,
) : ViewModel() {
    @Inject constructor(
        @ApplicationContext context: Context,
        books: BookRepository,
        dictionaries: DictionaryRepository,
        profiles: ProfileRepository,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        dataStore = context.onboardingDataStore,
        hasContent = {
            withContext(ioDispatcher) {
                books.loadAllBooks().isNotEmpty() || dictionaries.loadDictionaries().values.any { it.isNotEmpty() }
            }
        },
        useLanguage = { language -> profiles.useLanguage(language, context.getString(language.displayNameRes)) },
        coroutineScope = null,
    )

    private val scope get() = coroutineScope ?: viewModelScope
    private val _visible = MutableStateFlow(false)
    val visible = _visible.asStateFlow()
    private val _languageError = MutableStateFlow<UiText?>(null)
    val languageError = _languageError.asStateFlow()

    init {
        scope.launch {
            try {
                if (dataStore.data.first()[Done] == true) return@launch
                if (hasContent()) markDone() else _visible.value = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The welcome is optional. Never let a storage problem stand between the user and their books.
            }
        }
    }

    /** Dictionaries install into the active profile, so [then] runs only once the language has one. */
    fun chooseLanguage(language: ContentLanguageProfile, then: () -> Unit) {
        _languageError.value = null
        scope.launch {
            try {
                useLanguage(language)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _languageError.value = UiText.Resource(R.string.display_settings_save_failed).withErrorDetails(error)
                return@launch
            }
            then()
        }
    }

    fun finish() {
        _visible.value = false
        scope.launch {
            try {
                markDone()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // It may show again next time.
            }
        }
    }

    private suspend fun markDone() {
        dataStore.edit { it[Done] = true }
    }

    private companion object {
        val Done = booleanPreferencesKey("done")
    }
}
