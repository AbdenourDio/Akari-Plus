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
import moe.antimony.hoshi.di.IoDispatcher
import moe.antimony.hoshi.dictionary.DictionaryRepository
import moe.antimony.hoshi.epub.BookRepository

private val Context.onboardingDataStore by preferencesDataStore(name = "onboarding")

/** Shows the welcome once, and only to someone who has nothing in the app yet. */
@HiltViewModel
internal class OnboardingViewModel internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val hasContent: suspend () -> Boolean,
    private val coroutineScope: CoroutineScope?,
) : ViewModel() {
    @Inject constructor(
        @ApplicationContext context: Context,
        books: BookRepository,
        dictionaries: DictionaryRepository,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        dataStore = context.onboardingDataStore,
        hasContent = {
            withContext(ioDispatcher) {
                books.loadAllBooks().isNotEmpty() || dictionaries.loadDictionaries().values.any { it.isNotEmpty() }
            }
        },
        coroutineScope = null,
    )

    private val scope get() = coroutineScope ?: viewModelScope
    private val _visible = MutableStateFlow(false)
    val visible = _visible.asStateFlow()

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
