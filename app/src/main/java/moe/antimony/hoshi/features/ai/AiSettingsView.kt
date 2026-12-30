package moe.antimony.hoshi.features.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.antimony.hoshi.R
import moe.antimony.hoshi.features.settings.SettingsDetailScaffold
import moe.antimony.hoshi.features.settings.SettingsEditRow
import moe.antimony.hoshi.features.settings.SettingsGroupSpacing
import moe.antimony.hoshi.features.settings.SettingsMenuRow
import moe.antimony.hoshi.features.settings.SettingsPagePadding
import moe.antimony.hoshi.features.settings.SettingsSection
import moe.antimony.hoshi.features.settings.SettingsSwitchRow
import moe.antimony.hoshi.ui.HoshiAlertDialog as AlertDialog
import moe.antimony.hoshi.ui.asString
import moe.antimony.hoshi.ui.hoshiOutlinedTextFieldColors
import moe.antimony.hoshi.ui.hoshiSingleLineTextFieldLineLimits
import moe.antimony.hoshi.ui.rememberSyncedTextFieldState

private enum class AiTextDialog { ApiKey, Model, Language }

/** "••••••••••••abcd": enough to recognize the saved key without revealing it. */
internal fun maskedApiKey(suffix: String): String = "•".repeat(12) + suffix

@Composable
fun AiSettingsView(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: AiSettingsViewModel = hiltViewModel()
    val state by viewModel.settings.collectAsStateWithLifecycle()
    val keySuffix by viewModel.savedKeySuffix.collectAsStateWithLifecycle()
    val keyCheck by viewModel.keyCheck.collectAsStateWithLifecycle()
    val modelCheck by viewModel.modelCheck.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AiTextDialog?>(null) }
    var draft by remember { mutableStateOf("") }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = viewModel::clearMessage,
            text = { Text(text.asString()) },
            confirmButton = { TextButton(onClick = viewModel::clearMessage) { Text(stringResource(R.string.action_ok)) } },
        )
    }

    // A passing check means the key is saved: close the dialog.
    LaunchedEffect(keyCheck) {
        if (keyCheck == AiCheckState.Succeeded && dialog == AiTextDialog.ApiKey) {
            dialog = null
            draft = ""
            viewModel.resetKeyCheck()
        }
    }

    SettingsDetailScaffold(
        state = state,
        onRetry = viewModel::retry,
        title = stringResource(R.string.ai_settings_title),
        onClose = onClose,
        modifier = modifier,
    ) { innerPadding, settings ->
        when (dialog) {
            AiTextDialog.ApiKey -> AiApiKeyDialog(
                value = draft,
                onValueChange = { draft = it },
                savedKeySuffix = if (settings.hasApiKey) keySuffix.orEmpty() else null,
                check = keyCheck,
                onDismiss = {
                    dialog = null
                    draft = ""
                    viewModel.resetKeyCheck()
                },
                onSaveAndTest = { viewModel.saveAndTestApiKey(draft) },
                onSaveAnyway = { viewModel.saveApiKeyWithoutTest(draft) },
                onRemove = {
                    viewModel.removeApiKey()
                    viewModel.resetKeyCheck()
                    draft = ""
                    dialog = null
                },
            )
            AiTextDialog.Model, AiTextDialog.Language -> AiTextEditDialog(
                isModel = dialog == AiTextDialog.Model,
                value = draft,
                onValueChange = { draft = it },
                onDismiss = { dialog = null },
                onSave = {
                    if (dialog == AiTextDialog.Model) viewModel.setModel(draft) else viewModel.setExplanationLanguage(draft)
                    draft = ""
                    dialog = null
                },
            )
            null -> Unit
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = SettingsPagePadding,
            verticalArrangement = Arrangement.spacedBy(SettingsGroupSpacing),
        ) {
            item(key = "enabled") {
                SettingsSection(footer = stringResource(R.string.ai_privacy_note)) {
                    SettingsSwitchRow(
                        label = stringResource(R.string.ai_enabled),
                        supportingText = stringResource(R.string.ai_enabled_description),
                        checked = settings.enabled,
                        onCheckedChange = viewModel::setEnabled,
                    )
                }
            }
            item(key = "key") {
                SettingsSection(footer = stringResource(R.string.ai_api_key_help)) {
                    SettingsEditRow(
                        label = stringResource(R.string.ai_api_key),
                        value = keySuffix.let { suffix ->
                            when {
                                !settings.hasApiKey -> stringResource(R.string.none)
                                suffix != null -> stringResource(R.string.ai_api_key_saved_masked, maskedApiKey(suffix))
                                else -> stringResource(R.string.ai_api_key_saved)
                            }
                        },
                        onEdit = { draft = ""; dialog = AiTextDialog.ApiKey },
                    )
                }
            }
            item(key = "model") {
                SettingsSection {
                    AiModelRow(
                        model = settings.model,
                        onSelectPreset = viewModel::setModel,
                        onCustom = { draft = settings.model; dialog = AiTextDialog.Model },
                    )
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { AiCheckStatusText(modelCheck) }
            }
            item(key = "language") {
                SettingsSection(footer = stringResource(R.string.ai_language_help)) {
                    SettingsEditRow(
                        label = stringResource(R.string.ai_language),
                        value = settings.explanationLanguage,
                        onEdit = { draft = settings.explanationLanguage; dialog = AiTextDialog.Language },
                    )
                }
            }
        }
    }
}

@Composable
private fun AiCheckStatusText(check: AiCheckState) {
    val text = when (check) {
        AiCheckState.Idle -> return
        AiCheckState.Running -> stringResource(R.string.ai_test_running)
        AiCheckState.Succeeded -> stringResource(R.string.ai_test_succeeded)
        is AiCheckState.Failed -> check.message.asString()
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (check is AiCheckState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun AiModelRow(
    model: String,
    onSelectPreset: (String) -> Unit,
    onCustom: () -> Unit,
) {
    val current = AiModelPreset.forModel(model)
    // The last choice opens the editor for any other model name.
    SettingsMenuRow(
        label = stringResource(R.string.ai_model),
        value = model,
        options = AiModelPreset.entries + null,
        isSelected = { it == current },
        itemLabel = { it?.modelId ?: stringResource(R.string.ai_model_custom) },
        itemSupportingText = { stringResource(it?.descriptionRes ?: R.string.ai_model_custom_description) },
        supportingText = stringResource(current?.descriptionRes ?: R.string.ai_model_custom_description),
        onSelect = { preset -> if (preset == null) onCustom() else onSelectPreset(preset.modelId) },
    )
}

/** Key entry that tests the key with Gemini before storing it. */
@Composable
private fun AiApiKeyDialog(
    value: String,
    onValueChange: (String) -> Unit,
    savedKeySuffix: String?,
    check: AiCheckState,
    onDismiss: () -> Unit,
    onSaveAndTest: () -> Unit,
    onSaveAnyway: () -> Unit,
    onRemove: () -> Unit,
) {
    val running = check == AiCheckState.Running
    val fieldState = rememberSyncedTextFieldState(value = value, onValueChange = onValueChange)
    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.ai_api_key)) },
        text = {
            Column {
                OutlinedSecureTextField(
                    state = fieldState,
                    // Without a label the placeholder is visible unfocused, so a saved key shows as dots
                    // until a new one is pasted. The dialog title already names the field.
                    label = if (savedKeySuffix == null) ({ Text(stringResource(R.string.ai_api_key)) }) else null,
                    placeholder = savedKeySuffix?.let { suffix -> { Text(maskedApiKey(suffix)) } },
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    enabled = !running,
                    isError = check is AiCheckState.Failed,
                    colors = hoshiOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    if (check == AiCheckState.Idle && savedKeySuffix != null) {
                        Text(
                            text = stringResource(R.string.ai_api_key_replace_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AiCheckStatusText(check)
                }
            }
        },
        confirmButton = {
            val failed = check as? AiCheckState.Failed
            if (failed?.canSaveAnyway == true && value.isNotBlank()) {
                TextButton(onClick = onSaveAnyway) { Text(stringResource(R.string.ai_api_key_save_anyway)) }
            }
            TextButton(
                onClick = onSaveAndTest,
                enabled = !running && (value.isNotBlank() || savedKeySuffix != null),
            ) {
                Text(stringResource(R.string.ai_api_key_save_test))
            }
        },
        dismissButton = {
            if (savedKeySuffix != null) {
                TextButton(onClick = onRemove, enabled = !running) { Text(stringResource(R.string.ai_api_key_remove)) }
            }
            TextButton(onClick = onDismiss, enabled = !running) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun AiTextEditDialog(
    isModel: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val fieldState = rememberSyncedTextFieldState(value = value, onValueChange = onValueChange, scrollState = scrollState)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isModel) R.string.ai_model_custom_title else R.string.ai_language)) },
        text = {
            OutlinedTextField(
                state = fieldState,
                label = { Text(stringResource(if (isModel) R.string.ai_model_custom_label else R.string.ai_language)) },
                placeholder = { Text(if (isModel) AiSettings.DefaultModel else AiSettings.DefaultExplanationLanguage) },
                lineLimits = hoshiSingleLineTextFieldLineLimits(),
                scrollState = scrollState,
                colors = hoshiOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = value.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
