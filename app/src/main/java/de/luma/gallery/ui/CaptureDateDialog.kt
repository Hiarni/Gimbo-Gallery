package de.luma.gallery.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.luma.gallery.R
import de.luma.gallery.data.CaptureDates
import de.luma.gallery.localization.appLocale
import de.luma.gallery.model.GalleryMedia
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Aufnahmedatum eines oder mehrerer Medien ändern; holt vor dem Übernehmen die Android-Freigaben ein. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CaptureDateDialog(items: List<GalleryMedia>, newestFirst: Boolean, onDismiss: () -> Unit, onApply: (Map<GalleryMedia, Long>) -> Unit) {
    val strings = appStrings(); val context = LocalContext.current; val zone = ZoneId.systemDefault()
    val usable = remember(items) { items.filter(CaptureDates::supported) }
    val named = remember(usable) { usable.mapNotNull { item -> CaptureDates.fromName(item)?.let { item to it } }.toMap() }
    val start = remember { Instant.ofEpochMilli((usable.minOfOrNull { it.timestamp } ?: 0).takeIf { it > 0 } ?: System.currentTimeMillis()).atZone(zone).toLocalDateTime() }
    var fromName by rememberSaveable { mutableStateOf(named.isNotEmpty()) }
    // Kameras mit falscher Uhr melden auch künftige Jahre, die kennt der Kalender nicht
    var day by rememberSaveable { mutableLongStateOf(start.toLocalDate().toEpochDay().coerceIn(0, LocalDate.now(zone).toEpochDay())) }
    var minute by rememberSaveable { mutableIntStateOf(start.hour * 60 + start.minute) }
    var pickDay by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    fun text(millis: Long) = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(strings.appLocale).format(Instant.ofEpochMilli(millis).atZone(zone))
    fun values(): Map<GalleryMedia, Long> = if (fromName) named
        else CaptureDates.sameDate(usable, LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli(), newestFirst)
    fun apply() { onApply(values()); onDismiss() }
    val write = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { if (it.resultCode == Activity.RESULT_OK) apply() }
    fun grant() {
        // Android 10 kennt keine Sammelfreigabe und fragt je Datei beim Schreiben
        if (Build.VERSION.SDK_INT < 30) { apply(); return }
        try { write.launch(IntentSenderRequest.Builder(MediaStore.createWriteRequest(context.contentResolver, values().keys.map { it.uri }).intentSender).build()) }
        catch (_: Exception) { denied = true }
    }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) grant() else denied = true }
    CompactDialog(strings.getString(R.string.capture_date_change), onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) }
        TextButton(enabled = usable.isNotEmpty() && (!fromName || named.isNotEmpty()), onClick = {
            denied = false
            // Ohne dieses Recht schwärzt Android den Ort, und er ginge beim Zurückschreiben verloren
            if (values().keys.any { !it.isVideo } && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED)
                location.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) else grant()
        }) { Text(strings.getString(R.string.capture_date_apply)) }
    }) {
        if (usable.isEmpty()) { Text(strings.getString(R.string.capture_date_unsupported)); return@CompactDialog }
        if (items.size == 1) Text(strings.getString(R.string.capture_date_now, text(items[0].timestamp)), style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.selectableGroup()) {
            Choice(strings.getString(R.string.capture_date_from_name), when {
                named.isEmpty() -> strings.getString(R.string.capture_date_no_name)
                usable.size == 1 -> text(named.values.first())
                else -> strings.getString(R.string.capture_date_named, named.size, usable.size, text(named.values.first()))
            }, fromName, named.isNotEmpty()) { fromName = true }
            Choice(strings.getString(R.string.capture_date_own), if (usable.size > 1) strings.getString(R.string.capture_date_own_hint) else null, !fromName, true) { fromName = false }
            if (!fromName) FlowRow(Modifier.padding(start = 40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pickDay = true }) { Text(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(strings.appLocale).format(LocalDate.ofEpochDay(day))) }
                OutlinedButton({ pickTime = true }) { Text(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(strings.appLocale).format(LocalTime.of(minute / 60, minute % 60))) }
            }
        }
        Text(strings.getString(R.string.capture_date_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val skipped = items.size - usable.size
        if (skipped > 0) Text(strings.getQuantityString(R.plurals.capture_date_skipped, skipped, skipped), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (denied) Text(strings.getString(R.string.capture_date_denied), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (pickDay) {
        val picker = rememberDatePickerState(LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), yearRange = 1970..LocalDate.now(zone).year,
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= System.currentTimeMillis() + 24 * 3_600_000L })
        DatePickerDialog(onDismissRequest = { pickDay = false }, dismissButton = { TextButton({ pickDay = false }) { Text(strings.getString(R.string.cancel)) } }, confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                picker.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }; pickDay = false
            }) { Text(strings.getString(R.string.apply)) } }) { DatePicker(picker) }
    }
    if (pickTime) {
        val picker = rememberTimePickerState(minute / 60, minute % 60, android.text.format.DateFormat.is24HourFormat(context))
        CompactDialog(strings.getString(R.string.capture_date_time), { pickTime = false }, actions = {
            TextButton({ pickTime = false }) { Text(strings.getString(R.string.cancel)) }
            TextButton({ minute = picker.hour * 60 + picker.minute; pickTime = false }) { Text(strings.getString(R.string.apply)) }
        }) { TimeInput(picker) }
    }
}

@Composable
private fun Choice(title: String, detail: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled, Role.RadioButton, onClick = onClick).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        RadioButton(selected, null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f))
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
