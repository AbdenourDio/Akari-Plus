package moe.antimony.hoshi.features.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import moe.antimony.hoshi.ui.HoshiAlertDialog as AlertDialog
import moe.antimony.hoshi.ui.HoshiDropdownMenu as DropdownMenu
import moe.antimony.hoshi.ui.asString
import moe.antimony.hoshi.ui.hoshiOutlinedTextFieldColors
import moe.antimony.hoshi.ui.hoshiSingleLineTextFieldLineLimits
import moe.antimony.hoshi.ui.rememberSyncedTextFieldState
import moe.antimony.hoshi.ui.theme.hoshiContainerBorder
import moe.antimony.hoshi.ui.theme.hoshiSurfaces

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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            item {
                AiCard {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = hoshiSurfaces.group),
                        headlineContent = { Text(stringResource(R.string.ai_enabled)) },
                        supportingContent = { Text(stringResource(R.string.ai_enabled_description)) },
                        trailingContent = {
                            Switch(checked = settings.enabled, onCheckedChange = viewModel::setEnabled)
                        },
                    )
                }
            }
            item {
                AiCard {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = hoshiSurfaces.group),
                        headlineContent = { Text(stringResource(R.string.ai_api_key)) },
                        supportingContent = {
                            Column {
                                Text(
                                    when {
                                        !settings.hasApiKey -> stringResource(R.string.none)
                                        keySuffix != null -> stringResource(R.string.ai_api_key_saved_masked, maskedApiKey(keySuffix!!))
                                        else -> stringResource(R.string.ai_api_key_saved)
                                    },
                                )
                                Text(
                                    text = stringResource(R.string.ai_api_key_help),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailingContent = {
                            TextButton(onClick = { draft = ""; dialog = AiTextDialog.ApiKey }) {
                                Text(stringResource(R.string.action_edit))
                            }
                        },
                    )
                    HorizontalDivider()
                    AiModelRow(
                        model = settings.model,
                        check = modelCheck,
                        onSelectPreset = viewModel::setModel,
                        onCustom = { draft = settings.model; dialog = AiTextDialog.Model },
                    )
                    HorizontalDivider()
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = hoshiSurfaces.group),
                        headlineContent = { Text(stringResource(R.string.ai_language)) },
                        supportingContent = {
                            Column {
                                Text(settings.explanationLanguage)
                                Text(
                                    text = stringResource(R.string.ai_language_help),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailingContent = {
                            TextButton(onClick = { draft = settings.explanationLanguage; dialog = AiTextDialog.Language }) {
                                Text(stringResource(R.string.action_edit))
                            }
                        },
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.ai_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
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
    check: AiCheckState,
    onSelectPreset: (String) -> Unit,
    onCustom: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val preset = AiModelPreset.forModel(model)
    ListItem(
        colors = ListItemDefaults.colors(containerColor = hoshiSurfaces.group),
        headlineContent = { Text(stringResource(R.string.ai_model)) },
        supportingContent = {
            Column {
                Text(model)
                Text(
                    text = stringResource(preset?.descriptionRes ?: R.string.ai_model_custom_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AiCheckStatusText(check)
            }
        },
        trailingContent = {
            TextButton(onClick = { expanded = true }) { Text(stringResource(R.string.action_choose)) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                AiModelPreset.entries.forEach { item ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(item.modelId)
                                Text(
                                    stringResource(item.descriptionRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelectPreset(item.modelId)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ai_model_custom)) },
                    onClick = {
                        expanded = false
                        onCustom()
                    },
                )
            }
        },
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

@Composable
private fun AiCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = hoshiSurfaces.group,
        tonalElevation = 0.dp,
        border = hoshiContainerBorder(),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column { content() }
    }
}
