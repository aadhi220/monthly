package app.monthly.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.update.Updater

/** Shows the update check result: up to date, a newer release with notes, download progress or an error. */
@Composable
fun UpdateDialog(model: UpdateModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = state
    if (s == UpdateState.Idle) return
    AlertDialog(
        onDismissRequest = { if (s !is UpdateState.Downloading) model.dismiss() },
        title = {
            Text(
                when (s) {
                    UpdateState.Checking -> "Checking for updates"
                    UpdateState.UpToDate -> "You're up to date"
                    is UpdateState.Available -> "Version ${s.release.tag.removePrefix("v")} is available"
                    is UpdateState.Downloading -> "Downloading ${s.release.tag}"
                    is UpdateState.Failed -> "Update"
                    UpdateState.Idle -> ""
                },
            )
        },
        text = {
            when (s) {
                UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                UpdateState.UpToDate -> Text("Monthly ${Updater.currentVersion} is the latest version.")
                is UpdateState.Available -> Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text("You have ${Updater.currentVersion}.", style = MaterialTheme.typography.bodySmall)
                    if (s.release.notes.isNotBlank()) Text(s.release.notes, style = MaterialTheme.typography.bodyMedium)
                }
                is UpdateState.Downloading -> LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                is UpdateState.Failed -> Text(s.message)
                UpdateState.Idle -> {}
            }
        },
        confirmButton = {
            when (s) {
                is UpdateState.Available -> TextButton(onClick = { model.update(context, s.release) }) { Text("Update") }
                is UpdateState.Downloading, UpdateState.Checking -> {}
                else -> TextButton(onClick = { model.dismiss() }) { Text("OK") }
            }
        },
        dismissButton = {
            if (s is UpdateState.Available) TextButton(onClick = { model.dismiss() }) { Text("Later") }
        },
    )
}
