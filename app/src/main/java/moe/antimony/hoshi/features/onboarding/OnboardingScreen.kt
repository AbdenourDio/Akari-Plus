package moe.antimony.hoshi.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.antimony.hoshi.R
import moe.antimony.hoshi.content.ContentLanguageProfile
import moe.antimony.hoshi.dictionary.RecommendedDictionary
import moe.antimony.hoshi.dictionary.recommendedDictionariesForLanguage
import moe.antimony.hoshi.features.dictionary.DictionaryViewModel
import moe.antimony.hoshi.features.dictionary.displayNameRes
import moe.antimony.hoshi.ui.ErrorDetailsText
import moe.antimony.hoshi.ui.HoshiLinearProgressIndicator
import moe.antimony.hoshi.ui.HoshiSettleEasing
import moe.antimony.hoshi.ui.HoshiStarSky
import moe.antimony.hoshi.ui.HoshiWordmark
import moe.antimony.hoshi.ui.asString
import moe.antimony.hoshi.ui.hoshiMotionEnabled
import moe.antimony.hoshi.ui.theme.hoshiAccent
import moe.antimony.hoshi.ui.theme.hoshiCardBorder
import moe.antimony.hoshi.ui.theme.hoshiSurfaces

/** One dictionary for meanings and one for how common a word is. */
internal val StarterDictionaryIds = setOf("jitendex", "jiten")

@Composable
internal fun OnboardingHost(
    onOpenSync: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val visible by viewModel.visible.collectAsStateWithLifecycle()
    val motion = hoshiMotionEnabled()
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = if (motion) fadeOut(tween(260)) else ExitTransition.None,
    ) {
        OnboardingScreen(
            onDone = viewModel::finish,
            onOpenSync = {
                viewModel.finish()
                onOpenSync()
            },
        )
    }
}

@Composable
private fun OnboardingScreen(onDone: () -> Unit, onOpenSync: () -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val motion = hoshiMotionEnabled()
    BackHandler(enabled = choosing) { choosing = false }
    Surface(Modifier.fillMaxSize(), color = hoshiSurfaces.page, contentColor = hoshiSurfaces.content) {
        AnimatedContent(
            targetState = choosing,
            transitionSpec = {
                if (!motion) EnterTransition.None togetherWith ExitTransition.None
                else (fadeIn(tween(320, delayMillis = 90)) + slideInVertically(tween(480, easing = HoshiSettleEasing)) { it / 16 })
                    .togetherWith(fadeOut(tween(120)))
            },
            label = "onboarding",
        ) { dictionaries ->
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(24.dp)) {
                    if (dictionaries) DictionariesPage(onDone)
                    else WelcomePage(onStart = { choosing = true }, onOpenSync = onOpenSync)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.WelcomePage(onStart: () -> Unit, onOpenSync: () -> Unit) {
    HoshiStarSky(Modifier.fillMaxWidth().weight(1f).heightIn(min = 80.dp))
    HoshiWordmark()
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.onboarding_welcome), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(32.dp))
    GoldButton(stringResource(R.string.onboarding_start), onStart)
    TextButton(onClick = onOpenSync, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.onboarding_have_library))
    }
}

@Composable
private fun ColumnScope.DictionariesPage(onDone: () -> Unit) {
    val dictionaryViewModel: DictionaryViewModel = hiltViewModel()
    val state by dictionaryViewModel.uiState.collectAsStateWithLifecycle()
    val choices = recommendedDictionariesForLanguage(ContentLanguageProfile.JapaneseLanguageId)
    var selected by rememberSaveable { mutableStateOf(StarterDictionaryIds.toList()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val finished = requested && !state.isImporting && !state.isMutationInProgress && state.errorMessage == null

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.onboarding_dictionaries_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.onboarding_dictionaries_message),
            style = MaterialTheme.typography.bodyLarge,
            color = hoshiSurfaces.muted,
        )
        Spacer(Modifier.height(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            choices.forEach { dictionary ->
                DictionaryChoice(dictionary, dictionary.id in selected, enabled = !state.isImporting && !finished) { checked ->
                    selected = if (checked) selected + dictionary.id else selected - dictionary.id
                }
            }
        }
        state.errorMessage?.let { error ->
            Spacer(Modifier.height(16.dp))
            ErrorDetailsText(error.asString())
        }
    }
    if (state.isImporting) {
        Text(
            state.currentImportMessage?.asString() ?: stringResource(R.string.loading),
            style = MaterialTheme.typography.bodyMedium,
            color = hoshiSurfaces.muted,
        )
        Spacer(Modifier.height(8.dp))
        HoshiLinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(16.dp))
    if (finished) {
        GoldButton(stringResource(R.string.onboarding_done), onDone)
    } else {
        GoldButton(
            stringResource(R.string.action_download),
            enabled = !state.isImporting && selected.isNotEmpty(),
            onClick = {
                requested = true
                dictionaryViewModel.importRecommendedDictionaries(choices.filter { it.id in selected })
            },
        )
        // A slow download carries on in the background.
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (state.isImporting) R.string.onboarding_continue_background else R.string.onboarding_skip))
        }
    }
}

@Composable
private fun DictionaryChoice(
    dictionary: RecommendedDictionary,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = hoshiSurfaces.group,
        contentColor = hoshiSurfaces.content,
        border = hoshiCardBorder(),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(dictionary.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(dictionary.type.displayNameRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = hoshiSurfaces.muted,
                )
            }
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
internal fun GoldButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.buttonColors(containerColor = hoshiAccent.fill, contentColor = hoshiAccent.onFill),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}
