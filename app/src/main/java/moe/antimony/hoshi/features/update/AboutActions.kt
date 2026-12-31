package moe.antimony.hoshi.features.update

import androidx.core.net.toUri
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.antimony.hoshi.R
import moe.antimony.hoshi.ui.ErrorDetailsText
import moe.antimony.hoshi.ui.HoshiAlertDialog
import moe.antimony.hoshi.ui.asString

@Composable
internal fun rememberAboutLinkOpener(model: AboutActionsViewModel): (String) -> Unit {
    val context = LocalContext.current
    return remember(context, model) {
        { url ->
            try { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            catch (error: Exception) { model.reportError(R.string.about_open_link_failed, error) }
        }
    }
}

@Composable
internal fun AboutActionErrors(model: AboutActionsViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    state.error?.let { error ->
        AboutErrorDialog(error.asString(), model::dismissError)
    }
}

@Composable
internal fun AboutErrorDialog(message: String, onDismiss: () -> Unit) {
    HoshiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_error_title)) },
        text = { ErrorDetailsText(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}
