package de.luma.gallery.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.luma.gallery.R

object PermissionSetup {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("setup", Context.MODE_PRIVATE)
    fun done(ctx: Context) = prefs(ctx).getBoolean("permissions", false)
    fun markDone(ctx: Context) = prefs(ctx).edit().putBoolean("permissions", true).apply()
    // Nur beim normalen Start fragen: bei „Öffnen mit“, Teilen oder Auswahl verdeckte der Dialog die Anfrage der anderen App
    fun showOnStart(done: Boolean, external: Boolean, action: String?) = !done && !external && (action == null || action == android.content.Intent.ACTION_MAIN)

    fun mediaPermissions() = when {
        Build.VERSION.SDK_INT >= 34 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    private fun granted(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    // Teilzugriff (nur ausgewählte Fotos) zählt nicht als voller Zugriff
    fun media(ctx: Context) = mediaPermissions().filter { it != Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED }.all { granted(ctx, it) }
    /** Auch Teilzugriff. */
    fun anyMedia(ctx: Context) = mediaPermissions().any { granted(ctx, it) }
    fun location(ctx: Context) = granted(ctx, Manifest.permission.ACCESS_MEDIA_LOCATION)
    fun notifications(ctx: Context) = Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS)
    // Ab Android 12: Löschen, Papierkorb und Überschreiben ohne Systemdialog bei jedem Mal
    // Das Angebot „Medien verwalten“ nach dem Löschen kommt genau einmal
    fun manageOffer(ctx: Context) = Build.VERSION.SDK_INT >= 31 && !manageMedia(ctx) && !prefs(ctx).getBoolean("manage_offered", false)
    fun manageOffered(ctx: Context) = prefs(ctx).edit().putBoolean("manage_offered", true).apply()
    fun manageMedia(ctx: Context) = Build.VERSION.SDK_INT < 31 || MediaStore.canManageMedia(ctx)
    fun installs(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun missingRuntime(ctx: Context) = buildList {
        if (!media(ctx)) addAll(mediaPermissions())
        if (!location(ctx)) add(Manifest.permission.ACCESS_MEDIA_LOCATION)
        if (!notifications(ctx)) add(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
internal fun PermissionSetupDialog(onChanged: () -> Unit, onClose: () -> Unit) {
    val strings = appStrings()
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    // -1: einzeln; 0..2: „Alle erlauben“ arbeitet Laufzeit-, Medienverwaltungs- und Installationsrecht nacheinander ab
    var step by rememberSaveable { mutableIntStateOf(-1) }
    // Beim Drehen über der Systemabfrage läuft sie weiter: den Schritt nicht ein zweites Mal starten
    var launched by rememberSaveable { mutableIntStateOf(-1) }
    fun changed() { version++; onChanged(); if (step >= 0) step++ }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { changed() }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { changed() }
    fun open(action: String) = runCatching { settings.launch(Intent(action, Uri.parse("package:${context.packageName}"))) }.onFailure { changed() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) version++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    fun close() { PermissionSetup.markDone(context); onClose() }
    LaunchedEffect(step) {
        if (step == launched) return@LaunchedEffect
        launched = step
        when (step) {
            0 -> PermissionSetup.missingRuntime(context).takeIf { it.isNotEmpty() }?.let { runtime.launch(it.toTypedArray()) } ?: step++
            1 -> if (!PermissionSetup.manageMedia(context) && Build.VERSION.SDK_INT >= 31) open(Settings.ACTION_REQUEST_MANAGE_MEDIA) else step++
            2 -> if (!PermissionSetup.installs(context)) open(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) else step++
            3 -> close()
        }
    }
    data class Row(val icon: ImageVector, val title: Int, val hint: Int, val ok: Boolean, val ask: () -> Unit)
    val rows = remember(version) {
        buildList {
            add(Row(LumaIcons.PhotoLibrary, R.string.perm_media, R.string.perm_media_hint, PermissionSetup.media(context)) { runtime.launch(PermissionSetup.mediaPermissions().toTypedArray()) })
            add(Row(LumaIcons.FilterHdr, R.string.perm_location, R.string.perm_location_hint, PermissionSetup.location(context)) { runtime.launch(arrayOf(Manifest.permission.ACCESS_MEDIA_LOCATION)) })
            if (Build.VERSION.SDK_INT >= 33) add(Row(LumaIcons.Info, R.string.perm_notifications, R.string.perm_notifications_hint, PermissionSetup.notifications(context)) { runtime.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) })
            if (Build.VERSION.SDK_INT >= 31) add(Row(LumaIcons.DeleteOutline, R.string.perm_manage, R.string.perm_manage_hint, PermissionSetup.manageMedia(context)) { open(Settings.ACTION_REQUEST_MANAGE_MEDIA) })
            add(Row(LumaIcons.Download, R.string.perm_install, R.string.perm_install_hint, PermissionSetup.installs(context)) { open(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) })
        }
    }
    val allOk = rows.all { it.ok }
    CompactDialog(strings.getString(R.string.permissions_title), ::close, actions = {
        TextButton(onClick = ::close) { Text(strings.getString(if (allOk) R.string.close else R.string.perm_later)) }
        if (!allOk) Button(onClick = { step = 0 }, enabled = step < 0) { Text(strings.getString(R.string.perm_allow_all)) }
    }) {
        Text(strings.getString(R.string.permissions_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(row.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(strings.getString(row.title), style = MaterialTheme.typography.titleSmall)
                    Text(strings.getString(row.hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (row.ok) Icon(LumaIcons.CheckCircle, strings.getString(R.string.perm_granted), tint = MaterialTheme.colorScheme.primary)
                else TextButton(onClick = row.ask, enabled = step < 0) { Text(strings.getString(R.string.perm_allow)) }
            }
        }
    }
}
