package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.UpdateState
import de.luma.gallery.Updater
import kotlin.concurrent.thread

@Composable
internal fun UpdateControls() {
    val strings = appStrings()
    val context = LocalContext.current.applicationContext
    val state = Updater.state
    var automatic by remember { mutableStateOf(Updater.automatic(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(when (state) {
            UpdateState.Idle -> strings.getString(R.string.update_idle)
            UpdateState.Checking -> strings.getString(R.string.update_checking)
            UpdateState.UpToDate -> strings.getString(R.string.update_current)
            is UpdateState.Available -> strings.getString(R.string.update_available, state.info.version)
            is UpdateState.Downloading -> strings.getString(R.string.update_downloading, (state.progress * 100).toInt())
            is UpdateState.Installing -> strings.getString(R.string.update_installing)
            is UpdateState.Failed -> strings.getString(state.messageRes)
        }, style = MaterialTheme.typography.bodyMedium)
        Updater.infoOf(state)?.notes?.takeIf { it.isNotEmpty() }?.let { notes ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
        if (state is UpdateState.Downloading) LinearProgressIndicator(progress = { state.progress }, Modifier.fillMaxWidth())
        val info = Updater.infoOf(state)
        val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
        Button(onClick = { thread { if (info != null) Updater.install(context) else Updater.check(context) } }, enabled = !busy) {
            Text(strings.getString(if (info != null) R.string.update_install else R.string.update_check))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings.getString(R.string.update_automatic), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(automatic, { automatic = it; Updater.automatic(context, it) })
        }
        Text(strings.getString(R.string.update_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
