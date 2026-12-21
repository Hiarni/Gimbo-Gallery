package de.luma.gallery

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.luma.gallery.data.CloudBackup
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.ui.PermissionSetup
import java.util.concurrent.TimeUnit

/** Hinweise, wenn etwas Aufmerksamkeit braucht: Punkt am Zahnrad und an der Einstellung, leise Benachrichtigung. */
object Notices {
    const val CHANNEL = "gimbo-notices"
    const val UPDATE_WORK = "gimbo-update-check"
    const val OPEN_SETTINGS = "SETTINGS"
    const val EXTRA_SECTION = "gimbo.section"

    enum class Kind(val key: String, val section: String, val label: Int) {
        UPDATE("update", "update", R.string.notice_update),
        CLOUD("cloud", "cloud", R.string.notice_cloud),
        ACCESS("access", "privacy", R.string.notice_access),
    }

    /** Einstellungsbereiche, die gerade ein Problem melden. */
    var problems by mutableStateOf(emptySet<String>())
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("notices", Context.MODE_PRIVATE)
    fun enabled(context: Context, kind: Kind) = prefs(context).getBoolean(kind.key, true)
    fun enabled(context: Context, kind: Kind, on: Boolean) {
        prefs(context).edit().putBoolean(kind.key, on).apply()
        if (!on) clear(context, kind)
        if (kind == Kind.UPDATE) schedule(context)
        refresh(context)
    }

    internal fun find(context: Context): Set<String> = buildSet {
        if (enabled(context, Kind.CLOUD) && prefs(context).getBoolean("cloud-failed", false) && CloudBackup(context).status().tree != null) add(Kind.CLOUD.section)
        if (enabled(context, Kind.ACCESS) && PermissionSetup.done(context) &&
            (!PermissionSetup.media(context) || CloudBackup(context).status().automatic && !PermissionSetup.notifications(context))) add(Kind.ACCESS.section)
    }

    private var notifying: Boolean? = null
    fun refresh(context: Context): Set<String> {
        // Benachrichtigungen erst nach dem Start erlaubt oder verboten (Freigabe-Dialog, Systemeinstellungen): tägliche Prüfung neu planen
        val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (allowed != notifying) { if (notifying != null) schedule(context); notifying = allowed }
        val found = runCatching { find(context) }.getOrDefault(problems)
        if (found != problems) problems = found
        return found
    }

    // Akzentfarbe der App, damit Benachrichtigungen zum Design passen; die Einstellungen liegen im DataStore und sind hier nicht synchron lesbar
    fun accent(context: Context): Int = prefs(context).getInt("accent", 0xFFFF7AB6.toInt())
    fun rememberAccent(context: Context, color: Int) { if (accent(context) != color) prefs(context).edit().putInt("accent", color).apply() }

    /** Alle Kanäle gleich nach dem Start anlegen, in der App-Sprache; erneut aufgerufen benennt Android sie nur um. */
    fun channels(context: Context) {
        val strings = localizedResources(context)
        val low = NotificationManager.IMPORTANCE_LOW
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannels(listOf(
            NotificationChannel(CHANNEL, strings.getString(R.string.notices_title), low),
            NotificationChannel("gimbo-backup", strings.getString(R.string.backup_title), low),
            NotificationChannel("luma-cloud", strings.getString(R.string.cloud_title), low),
            NotificationChannel("gimbo-analysis", strings.getString(R.string.background_tasks), low),
            NotificationChannel("luma-exports", strings.getString(R.string.export_channel), low),
            NotificationChannel("luma-transfers", strings.getString(R.string.transfer_channel), low),
            NotificationChannel("gimbo-vault", strings.getString(R.string.vault_title), low),
            NotificationChannel("luma-trash", strings.getString(R.string.trash), NotificationManager.IMPORTANCE_DEFAULT)))
    }

    private fun tag(kind: Kind) = "gimbo://notice/${kind.key}"

    internal fun openIntent(context: Context, kind: Kind): Intent = Intent(context, MainActivity::class.java).setData(Uri.parse(tag(kind)))
        .putExtra(EXTRA_OPEN, OPEN_SETTINGS).putExtra(EXTRA_SECTION, kind.section)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    // Je Anlass („version“) nur einmal melden; clear() setzt das zurück
    private fun post(context: Context, kind: Kind, version: String, title: String, body: String) {
        val prefs = prefs(context)
        if (!enabled(context, kind) || prefs.getString("sent-${kind.key}", null) == version) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        channels(context)
        val open = PendingIntent.getActivity(context, 900 + kind.ordinal, openIntent(context, kind), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(accent(context))
            .setCategory(NotificationCompat.CATEGORY_STATUS).setAutoCancel(true).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).build()
        try { NotificationManagerCompat.from(context).notify(tag(kind), 1, notification) } catch (_: SecurityException) { return }
        prefs.edit().putString("sent-${kind.key}", version).apply()
    }

    fun clear(context: Context, kind: Kind) {
        if (!prefs(context).contains("sent-${kind.key}")) return
        prefs(context).edit().remove("sent-${kind.key}").apply()
        NotificationManagerCompat.from(context).cancel(tag(kind), 1)
    }

    fun cloud(context: Context, failed: Boolean, message: String? = null) {
        if (prefs(context).getBoolean("cloud-failed", false) != failed) prefs(context).edit().putBoolean("cloud-failed", failed).apply()
        refresh(context)
        if (!failed) { clear(context, Kind.CLOUD); return }
        val strings = localizedResources(context)
        post(context, Kind.CLOUD, "failed", strings.getString(R.string.notice_cloud),
            message?.let { strings.getString(R.string.notice_cloud_text, it) } ?: strings.getString(R.string.notice_cloud_summary))
    }

    fun update(context: Context, available: UpdateInfo? = (Updater.state as? UpdateState.Available)?.info) {
        val info = available ?: return
        val strings = localizedResources(context)
        val notes = info.notes.joinToString("\n") { "• $it" }
        post(context, Kind.UPDATE, info.version, strings.getString(R.string.notice_update_title, strings.getString(R.string.app_name), info.version),
            notes.ifBlank { strings.getString(R.string.notice_update_text) })
    }

    /** Nach dem Update die Meldung zur nun installierten Version wegräumen. */
    fun settle(context: Context) {
        val sent = prefs(context).getString("sent-${Kind.UPDATE.key}", null) ?: return
        if (!Updater.newer(BuildConfig.VERSION_NAME, sent)) clear(context, Kind.UPDATE)
    }

    fun schedule(context: Context) {
        val work = try { WorkManager.getInstance(context) } catch (_: IllegalStateException) { return }
        // Ohne erlaubte Benachrichtigungen bliebe die tägliche Prüfung unsichtbar; der nächste App-Start plant sie neu
        if (!Updater.automatic(context) || !enabled(context, Kind.UPDATE) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            work.cancelUniqueWork(UPDATE_WORK); return
        }
        work.enqueueUniquePeriodicWork(UPDATE_WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build())
    }
}

/** Einmal am Tag im Hintergrund nach einer neuen Version suchen und leise darauf hinweisen. */
class UpdateCheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!Updater.automatic(context) || !Notices.enabled(context, Notices.Kind.UPDATE)) return Result.success()
        Updater.check(context)
        Notices.update(context)
        return Result.success()
    }
}
