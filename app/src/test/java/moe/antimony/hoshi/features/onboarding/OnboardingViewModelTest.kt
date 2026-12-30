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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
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

    private fun TestScope.model(hasContent: suspend () -> Boolean) =
        OnboardingViewModel(store, hasContent, backgroundScope).also { runCurrent() }

    private class InMemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
}
