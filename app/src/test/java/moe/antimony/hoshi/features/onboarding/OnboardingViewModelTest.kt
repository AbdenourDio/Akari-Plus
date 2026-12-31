package moe.antimony.hoshi.features.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import moe.antimony.hoshi.content.ContentLanguageProfile
import moe.antimony.hoshi.dictionary.DictionaryType
import moe.antimony.hoshi.dictionary.recommendedDictionariesForLanguage
import moe.antimony.hoshi.profiles.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val store = InMemoryStore()

    @Test
    fun welcomesAnEmptyInstallOnce() = runTest {
        val first = model { false }
        assertTrue(first.visible.value)
        first.finish()
        runCurrent()
        assertFalse(first.visible.value)
        assertFalse(model { false }.visible.value)
    }

    @Test
    fun existingContentSkipsTheWelcomeEvenAfterItIsRemoved() = runTest {
        assertFalse(model { true }.visible.value)
        assertFalse(model { false }.visible.value)
    }

    @Test
    fun failedContentCheckNeverBlocksTheApp() = runTest {
        assertFalse(model { throw IOException("disk") }.visible.value)
    }

    @Test
    fun nextStepWaitsForTheLanguageAndStopsWhenItCannotBeSaved() = runTest {
        var fail = true
        var continued = 0
        val model = OnboardingViewModel(store, { false }, { if (fail) throw IOException("disk") }, backgroundScope)
        model.chooseLanguage(ContentLanguageProfile.Korean) { continued++ }
        runCurrent()
        assertEquals(0, continued)
        assertNotNull(model.languageError.value)
        fail = false
        model.chooseLanguage(ContentLanguageProfile.Korean) { continued++ }
        runCurrent()
        assertEquals(1, continued)
        assertNull(model.languageError.value)
    }

    @Test
    fun choosingALanguageReusesItsProfile() = runBlocking {
        val profiles = ProfileRepository(folder.root)
        profiles.useLanguage(ContentLanguageProfile.Japanese, "Japanese")
        assertEquals(1, profiles.state.value.profiles.size)
        profiles.useLanguage(ContentLanguageProfile.Korean, "Korean")
        profiles.useLanguage(ContentLanguageProfile.Japanese, "Japanese")
        profiles.useLanguage(ContentLanguageProfile.Korean, "Korean")
        assertEquals(listOf("Japanese", "Korean"), profiles.state.value.profiles.map { it.name })
        assertEquals("ko", profiles.state.value.effectiveContentLanguageProfile.dictionaryLanguageId)
    }

    @Test
    fun everyLanguageStartsWithDictionariesItReallyOffers() {
        for (language in ContentLanguageProfile.Supported) {
            val id = language.dictionaryLanguageId
            val starters = recommendedDictionariesForLanguage(id).filter { it.id in StarterDictionaryIds.getValue(id) }
            assertEquals(StarterDictionaryIds.getValue(id).size, starters.size)
            assertTrue(starters.any { it.type == DictionaryType.Term })
        }
    }

    private fun TestScope.model(hasContent: suspend () -> Boolean) =
        OnboardingViewModel(store, hasContent, {}, backgroundScope).also { runCurrent() }

    private class InMemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
}
