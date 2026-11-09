package moe.antimony.hoshi.features.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import moe.antimony.hoshi.R
import moe.antimony.hoshi.features.settings.SettingsLoadState
import moe.antimony.hoshi.features.settings.settingsLoadStates
import moe.antimony.hoshi.ui.UiText
import moe.antimony.hoshi.ui.withErrorDetails

sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Running : AiConnectionTestState
    data object Succeeded : AiConnectionTestState
    data class Failed(val message: UiText) : AiConnectionTestState
}

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    private val settingsRepository: AiSettingsRepository,
    private val explanationRepository: AiExplanationRepository,
) : ViewModel() {
    private val retryKey = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: StateFlow<SettingsLoadState<AiSettings>> = retryKey
        .flatMapLatest { settingsRepository.settings.settingsLoadStates() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsLoadState.Loading)

    private val _testState = MutableStateFlow<AiConnectionTestState>(AiConnectionTestState.Idle)
    val testState: StateFlow<AiConnectionTestState> = _testState.asStateFlow()

    /** Transient feedback for writes (invalid key, storage failure). */
    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    private var testJob: Job? = null

    fun retry() { retryKey.value++ }

    fun clearMessage() { _message.value = null }

    fun setEnabled(enabled: Boolean) = write { settingsRepository.update { it.copy(enabled = enabled) } }

    fun setModel(model: String) = write(resetTest = true) { settingsRepository.update { it.copy(model = model) } }

    fun setExplanationLanguage(language: String) =
        write { settingsRepository.update { it.copy(explanationLanguage = language) } }

    fun saveApiKey(draft: String) = write(resetTest = true) {
        if (!settingsRepository.saveApiKey(draft)) _message.value = UiText.Resource(R.string.ai_api_key_invalid_format)
    }

    fun removeApiKey() = write(resetTest = true) { settingsRepository.removeApiKey() }

    fun testConnection() {
        if (testJob?.isActive == true) return
        _testState.value = AiConnectionTestState.Running
        testJob = viewModelScope.launch {
            _testState.value = try {
                explanationRepository.testConnection()
                AiConnectionTestState.Succeeded
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AiConnectionTestState.Failed(aiFailureText(error))
            }
        }
    }

    private fun write(resetTest: Boolean = false, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (resetTest) {
                    testJob?.cancel()
                    _testState.value = AiConnectionTestState.Idle
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _message.value = UiText.Resource(R.string.ai_settings_save_failed).withErrorDetails(error)
            }
        }
    }
}
