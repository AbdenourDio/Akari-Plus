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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import moe.antimony.hoshi.R
import moe.antimony.hoshi.features.settings.SettingsLoadState
import moe.antimony.hoshi.features.settings.settingsLoadStates
import moe.antimony.hoshi.ui.UiText
import moe.antimony.hoshi.ui.withErrorDetails

/** Result of an automatic Gemini check (after saving a key or choosing a model). */
sealed interface AiCheckState {
    data object Idle : AiCheckState
    data object Running : AiCheckState
    data object Succeeded : AiCheckState

    /** [canSaveAnyway] is true when the failure doesn't prove the key is wrong (e.g. offline). */
    data class Failed(val message: UiText, val canSaveAnyway: Boolean = false) : AiCheckState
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

    /** Last 4 characters of the saved key, for a masked "••••abcd" display. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val savedKeySuffix: StateFlow<String?> = settingsRepository.settings
        .map { it.encryptedApiKey }
        .distinctUntilChanged()
        .map { settingsRepository.savedKeySuffix() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _keyCheck = MutableStateFlow<AiCheckState>(AiCheckState.Idle)
    /** State of the key dialog's save-and-test; [AiCheckState.Succeeded] means the key was saved. */
    val keyCheck: StateFlow<AiCheckState> = _keyCheck.asStateFlow()

    private val _modelCheck = MutableStateFlow<AiCheckState>(AiCheckState.Idle)
    val modelCheck: StateFlow<AiCheckState> = _modelCheck.asStateFlow()

    /** Transient feedback for writes that fail outside a dialog. */
    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    private var keyJob: Job? = null
    private var modelJob: Job? = null

    fun retry() { retryKey.value++ }

    fun clearMessage() { _message.value = null }

    fun setEnabled(enabled: Boolean) = write { settingsRepository.update { it.copy(enabled = enabled) } }

    fun setExplanationLanguage(language: String) =
        write { settingsRepository.update { it.copy(explanationLanguage = language) } }

    /** Saves the model, then checks it right away when a key is available. */
    fun setModel(model: String) {
        modelJob?.cancel()
        modelJob = viewModelScope.launch {
            try {
                settingsRepository.update { it.copy(model = model) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _message.value = UiText.Resource(R.string.ai_settings_save_failed).withErrorDetails(error)
                return@launch
            }
            if (!settingsRepository.current().hasApiKey) {
                _modelCheck.value = AiCheckState.Idle
                return@launch
            }
            _modelCheck.value = AiCheckState.Running
            _modelCheck.value = check { explanationRepository.testConnection() }
        }
    }

    /**
     * Tests [draft] against Gemini and stores it only if the check passes. A blank draft re-tests the
     * saved key. Use [saveApiKeyWithoutTest] when the check failed for reasons unrelated to the key.
     */
    fun saveAndTestApiKey(draft: String) {
        if (keyJob?.isActive == true) return
        val trimmed = draft.trim()
        val key = if (trimmed.isEmpty()) null else normalizedAiApiKey(trimmed)
        if (trimmed.isNotEmpty() && key == null) {
            _keyCheck.value = AiCheckState.Failed(UiText.Resource(R.string.ai_api_key_invalid_format))
            return
        }
        _keyCheck.value = AiCheckState.Running
        keyJob = viewModelScope.launch {
            val result = check { explanationRepository.testConnection(key) }
            if (result == AiCheckState.Succeeded && key != null) {
                try {
                    settingsRepository.saveApiKey(key)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    _keyCheck.value = AiCheckState.Failed(
                        UiText.Resource(R.string.ai_settings_save_failed).withErrorDetails(error),
                    )
                    return@launch
                }
            }
            if (result == AiCheckState.Succeeded) _modelCheck.value = AiCheckState.Succeeded
            _keyCheck.value = result
        }
    }

    fun saveApiKeyWithoutTest(draft: String) {
        keyJob?.cancel()
        keyJob = viewModelScope.launch {
            try {
                if (!settingsRepository.saveApiKey(draft)) {
                    _keyCheck.value = AiCheckState.Failed(UiText.Resource(R.string.ai_api_key_invalid_format))
                    return@launch
                }
                _modelCheck.value = AiCheckState.Idle
                _keyCheck.value = AiCheckState.Succeeded
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _keyCheck.value = AiCheckState.Failed(UiText.Resource(R.string.ai_settings_save_failed).withErrorDetails(error))
            }
        }
    }

    fun removeApiKey() {
        keyJob?.cancel()
        write {
            settingsRepository.removeApiKey()
            _modelCheck.value = AiCheckState.Idle
        }
    }

    /** Called when the key dialog closes, so a stale result doesn't reappear next time. */
    fun resetKeyCheck() {
        keyJob?.cancel()
        _keyCheck.value = AiCheckState.Idle
    }

    private suspend fun check(block: suspend () -> Unit): AiCheckState = try {
        block()
        AiCheckState.Succeeded
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        val failure = (error as? AiException)?.failure
        AiCheckState.Failed(
            message = aiFailureText(error),
            canSaveAnyway = failure in setOf(AiFailure.Network, AiFailure.RateLimited, AiFailure.Service, AiFailure.ModelNotFound),
        )
    }

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _message.value = UiText.Resource(R.string.ai_settings_save_failed).withErrorDetails(error)
            }
        }
    }
}
