package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.luma.gallery.BuildConfig
import de.luma.gallery.Changelog
import de.luma.gallery.R
import de.luma.gallery.UpdateState
import de.luma.gallery.Updater
import kotlin.concurrent.thread

// Aufbau wie im Gimbo Kalender: Versionskarte mit Status, darunter „Was ist neu“ aus dem Changelog
@Composable
internal fun UpdateControls() {
    val strings = appStrings()
    val context = LocalContext.current.applicationContext
    val state = Updater.state
    val info = Updater.infoOf(state)
    val locale = strings.configuration.locales[0]
    val changelog = remember(locale.language) { Changelog.load(context, locale.language == "de") }
    var automatic by remember { mutableStateOf(Updater.automatic(context)) }
    var older by remember { mutableStateOf(false) }
    var fixesOpen by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${strings.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    val (badge, color) = when {
                        info != null -> strings.getString(R.string.update_badge_available, info.version) to MaterialTheme.colorScheme.tertiary
                        state is UpdateState.UpToDate -> strings.getString(R.string.update_badge_current) to MaterialTheme.colorScheme.primary
                        state is UpdateState.Failed -> strings.getString(R.string.update_badge_failed) to MaterialTheme.colorScheme.error
                        else -> null to Color.Transparent
                    }
                    if (badge != null) Text(badge, Modifier.background(color.copy(alpha = .15f), RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = color)
                }
                Text(when (state) {
                    UpdateState.Idle -> strings.getString(R.string.update_idle)
                    UpdateState.Checking -> strings.getString(R.string.update_checking)
                    UpdateState.UpToDate -> strings.getString(R.string.update_current)
                    is UpdateState.Available -> strings.getString(R.string.update_available, state.info.version)
                    is UpdateState.Downloading -> strings.getString(R.string.update_downloading, (state.progress * 100).toInt())
                    is UpdateState.Installing -> strings.getString(R.string.update_installing)
                    is UpdateState.Failed -> strings.getString(state.messageRes)
                }, style = MaterialTheme.typography.bodyMedium, color = if (state is UpdateState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                val checked = Updater.lastChecked(context)
                if (checked > 0) Text(strings.getString(R.string.update_last_checked,
                    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, locale).format(java.util.Date(checked))),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (state) {
                    is UpdateState.Downloading -> LinearProgressIndicator(progress = { state.progress }, Modifier.fillMaxWidth())
                    UpdateState.Checking, is UpdateState.Installing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> Unit
                }
                info?.notes?.takeIf { it.isNotEmpty() }?.let { notes ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            notes.forEach { Text("✓  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                        }
                    }
                }
                val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
                if (info != null) Button(onClick = { thread { Updater.install(context) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.update_install)) }
                else OutlinedButton(onClick = { thread { Updater.check(context) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.update_check)) }
                SettingSwitch(strings.getString(R.string.update_automatic), null, automatic, true) { automatic = it; Updater.automatic(context, it) }
            }
        }
        if (changelog.isNotEmpty()) {
            Text(strings.getString(R.string.whats_new), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
            changelog.take(if (older) 5 else 1).forEach { entry ->
                Text(entry.version, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                entry.points.forEach { Text("✓  $it", style = MaterialTheme.typography.bodySmall) }
                if (entry.fixes.isNotEmpty()) {
                    TextButton(onClick = { fixesOpen = if (fixesOpen == entry.version) null else entry.version }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(strings.getQuantityString(R.plurals.changelog_fixes, entry.fixes.size, entry.fixes.size), style = MaterialTheme.typography.labelMedium)
                    }
                    if (fixesOpen == entry.version) entry.fixes.forEach {
                        Text("•  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (changelog.size > 1) TextButton(onClick = { older = !older }) { Text(strings.getString(if (older) R.string.changelog_less else R.string.changelog_older)) }
        }
        Text(strings.getString(R.string.update_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
