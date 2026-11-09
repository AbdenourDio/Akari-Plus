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

@Composable
fun AiSettingsView(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: AiSettingsViewModel = hiltViewModel()
    val state by viewModel.settings.collectAsStateWithLifecycle()
    val testState by viewModel.testState.collectAsStateWithLifecycle()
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

    SettingsDetailScaffold(
        state = state,
        onRetry = viewModel::retry,
        title = stringResource(R.string.ai_settings_title),
        onClose = onClose,
        modifier = modifier,
    ) { innerPadding, settings ->
        dialog?.let { kind ->
            AiTextEditDialog(
                kind = kind,
                value = draft,
                onValueChange = { draft = it },
                hasSavedKey = settings.hasApiKey,
                onDismiss = { dialog = null },
                onSave = {
                    when (kind) {
                        AiTextDialog.ApiKey -> viewModel.saveApiKey(draft)
                        AiTextDialog.Model -> viewModel.setModel(draft)
                        AiTextDialog.Language -> viewModel.setExplanationLanguage(draft)
                    }
                    draft = ""
                    dialog = null
                },
                onRemoveKey = {
                    viewModel.removeApiKey()
                    draft = ""
                    dialog = null
                },
            )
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
                                    stringResource(
                                        if (settings.hasApiKey) R.string.ai_api_key_saved else R.string.none,
                                    ),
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
                    HorizontalDivider()
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = hoshiSurfaces.group),
                        headlineContent = { Text(stringResource(R.string.tts_test_connection)) },
                        supportingContent = {
                            Text(
                                when (val test = testState) {
                                    AiConnectionTestState.Idle -> stringResource(R.string.ai_test_idle)
                                    AiConnectionTestState.Running -> stringResource(R.string.ai_test_running)
                                    AiConnectionTestState.Succeeded -> stringResource(R.string.ai_test_succeeded)
                                    is AiConnectionTestState.Failed -> test.message.asString()
                                },
                                color = if (testState is AiConnectionTestState.Failed) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        trailingContent = {
                            TextButton(
                                onClick = viewModel::testConnection,
                                enabled = settings.hasApiKey && testState != AiConnectionTestState.Running,
                            ) {
                                Text(stringResource(R.string.ai_test_action))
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
private fun AiModelRow(
    model: String,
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

@Composable
private fun AiTextEditDialog(
    kind: AiTextDialog,
    value: String,
    onValueChange: (String) -> Unit,
    hasSavedKey: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onRemoveKey: () -> Unit,
) {
    val title = stringResource(
        when (kind) {
            AiTextDialog.ApiKey -> R.string.ai_api_key
            AiTextDialog.Model -> R.string.ai_model_custom_title
            AiTextDialog.Language -> R.string.ai_language
        },
    )
    val scrollState = rememberScrollState()
    val fieldState = rememberSyncedTextFieldState(value = value, onValueChange = onValueChange, scrollState = scrollState)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (kind == AiTextDialog.ApiKey) {
                OutlinedSecureTextField(
                    state = fieldState,
                    label = { Text(stringResource(R.string.ai_api_key)) },
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    colors = hoshiOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    state = fieldState,
                    label = {
                        Text(
                            stringResource(
                                if (kind == AiTextDialog.Model) R.string.ai_model_custom_label else R.string.ai_language,
                            ),
                        )
                    },
                    placeholder = {
                        Text(if (kind == AiTextDialog.Model) AiSettings.DefaultModel else AiSettings.DefaultExplanationLanguage)
                    },
                    lineLimits = hoshiSingleLineTextFieldLineLimits(),
                    scrollState = scrollState,
                    colors = hoshiOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = value.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            if (kind == AiTextDialog.ApiKey && hasSavedKey) {
                TextButton(onClick = onRemoveKey) { Text(stringResource(R.string.ai_api_key_remove)) }
            }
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
