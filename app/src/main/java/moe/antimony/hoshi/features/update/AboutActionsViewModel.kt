package moe.antimony.hoshi.features.update

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import moe.antimony.hoshi.ui.UiText
import moe.antimony.hoshi.ui.withErrorDetails

internal data class AboutActionsState(val error: UiText? = null)

@HiltViewModel
internal class AboutActionsViewModel @Inject constructor() : ViewModel() {
    private val mutableState = MutableStateFlow(AboutActionsState())
    val state = mutableState.asStateFlow()

    fun reportError(resource: Int, error: Throwable) {
        if (error is CancellationException) throw error
        mutableState.update { it.copy(error = UiText.Resource(resource).withErrorDetails(error)) }
    }
    fun dismissError() { mutableState.update { it.copy(error = null) } }
}
