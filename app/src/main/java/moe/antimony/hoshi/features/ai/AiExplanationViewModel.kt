package moe.antimony.hoshi.features.ai

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import moe.antimony.hoshi.R
import moe.antimony.hoshi.features.anki.AnkiMiningContext
import moe.antimony.hoshi.features.reader.ReaderLookupPopupBridgeMessage
import moe.antimony.hoshi.features.reader.ReaderSelectionData
import moe.antimony.hoshi.ui.ErrorDiagnosticEvents
import moe.antimony.hoshi.ui.UiText
import moe.antimony.hoshi.ui.resolve

sealed interface AiExplainOutcome {
    data class Success(val text: String) : AiExplainOutcome
    data class Failure(val message: UiText) : AiExplainOutcome
}

/** Shared by Reader, Dictionary and Process Text popup hosts. */
@HiltViewModel
class AiExplanationViewModel @Inject constructor(
    settingsRepository: AiSettingsRepository,
    private val repository: AiExplanationRepository,
) : ViewModel() {
    val ready: StateFlow<Boolean> = settingsRepository.settings
        .map { it.isReady }
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun explainAsync(request: AiExplainRequest, onResult: (AiExplainOutcome) -> Unit) {
        viewModelScope.launch {
            val outcome = try {
                AiExplainOutcome.Success(repository.explain(request))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AiExplainOutcome.Failure(aiFailureText(error))
            }
            onResult(outcome)
        }
    }
}

/** Localized, credential-free failure text; operational failures also enter runtime diagnostics. */
internal fun aiFailureText(error: Exception): UiText {
    val ai = error as? AiException
    val failure = ai?.failure ?: AiFailure.Service
    if (failure != AiFailure.MissingApiKey) {
        ErrorDiagnosticEvents.buffer.record(UiText.Resource(R.string.ai_operation_explain), error)
    }
    val base = UiText.Resource(failure.messageRes)
    val detail = ai?.message?.takeIf { failure == AiFailure.Service && it != failure.name }
    return if (detail != null) UiText.Joined(listOf(base, UiText.Literal(detail))) else base
}

/**
 * The popup sends the entry; the host's popup state supplies the sentence and book title, and the
 * originating [selection] (when there is one) the surrounding text.
 */
internal fun ReaderLookupPopupBridgeMessage.AiExplain.toAiExplainRequest(
    context: AnkiMiningContext,
    selection: ReaderSelectionData? = null,
) = AiExplainRequest(
    expression = expression,
    reading = reading,
    matched = matched,
    sentence = context.sentence,
    documentTitle = context.documentTitle,
    contextBefore = selection?.contextBefore.orEmpty(),
    contextAfter = selection?.contextAfter.orEmpty(),
)

/** JSON body resolved by `popup.js` for an `aiExplain` request. */
internal fun AiExplainOutcome.popupReplyJson(context: Context): String = buildJsonObject {
    when (this@popupReplyJson) {
        is AiExplainOutcome.Success -> {
            put("ok", true)
            put("text", text)
        }
        is AiExplainOutcome.Failure -> {
            put("ok", false)
            put("error", message.resolve(context))
        }
    }
}.toString()
