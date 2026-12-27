package de.luma.gallery

import de.luma.gallery.data.sha256Hex
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL


// sha256: von GitHub gemeldete und mit dem Gimbo-Schlüssel signierte Prüfsumme der APK; die geladene Datei muss sie haben
data class UpdateInfo(val version: String, val url: String, val size: Long, val notes: List<String>, val sha256: String = "")

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class Failed(val messageRes: Int, val info: UpdateInfo?) : UpdateState
}

object Updater {
    private const val API = "https://api.github.com/repos/Hiarni/Gimbo-Gallery/releases/latest"
    // Öffentlicher Gimbo-Release-Schlüssel (ECDSA P-256), derselbe wie in Gimbo Launcher, Wall und Covery
    const val RELEASE_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEY17IkfehibhVpfmGC4h0kt1b6QXaCzVynZzdr0Ibz7iSvvnkT+8VSGMuR5zUBccxXTsyIMCxtP+lw90BXVDVWg=="
    private const val EVERY = 3 * 60 * 60 * 1000L
    private const val ACTION = "de.luma.gallery.UPDATE"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("updates", Context.MODE_PRIVATE)

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        internal set

    fun automatic(ctx: Context) = prefs(ctx).getBoolean("automatic", true)
    fun lastChecked(ctx: Context) = prefs(ctx).getLong("checked", 0)
    fun automatic(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("automatic", on).apply(); Notices.schedule(ctx) }
    fun keepFile(ctx: Context) = prefs(ctx).getBoolean("keepFile", false)
    fun keepFile(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("keepFile", on).apply()
    internal fun folder(ctx: Context) = File(ctx.applicationContext.cacheDir, "update")

    /** Beim App-Start: übrig gebliebene Update-Dateien im Cache löschen, außer eine Installation läuft (behaltene liegen in Downloads). */
    fun cleanup(ctx: Context) {
        if (state is UpdateState.Downloading || state is UpdateState.Installing) return
        folder(ctx).listFiles()?.forEach { it.delete() }
    }

    fun infoOf(s: UpdateState): UpdateInfo? = when (s) {
        is UpdateState.Available -> s.info
        is UpdateState.Downloading -> s.info
        is UpdateState.Installing -> s.info
        is UpdateState.Failed -> s.info
        else -> null
    }

    // Bestätigung des Installers, falls Android den Start aus dem Hintergrund blockiert hat; MainActivity holt sie nach
    @Volatile internal var pendingConfirm: Intent? = null
    // Laufende Installation; beim Verwerfen einer alten meldet Android deren Abbruch, der gilt nicht für die neue (null: nach Prozessende unbekannt)
    @Volatile internal var session: Int? = null
    // Der Installer hat nach Bestätigung gefragt und noch nicht geantwortet; onPause löscht das anders als pendingConfirm nicht
    @Volatile internal var confirmRequested = false
    // Die App war seit der Rückfrage gestoppt (Home); nach „Aktualisieren“ im durchsichtigen Dialog pausiert sie nur und installiert weiter
    @Volatile internal var confirmLeft = false

    /** Aus onResume: blockierte Bestätigung zeigen und Installieren wieder freigeben, falls sie erneut verschwindet. */
    fun resumeConfirm(ctx: Context) {
        val confirm = pendingConfirm
        if (confirm == null) {
            // Bestätigung mit Home verlassen, ohne Antwort des Installers: sonst bliebe „Installieren“ für immer gesperrt; commit() verwirft die alte Sitzung
            if (confirmRequested && confirmLeft && state is UpdateState.Installing) { confirmRequested = false; confirmLeft = false; infoOf(state)?.let { state = UpdateState.Available(it) } }
            return
        }
        pendingConfirm = null
        infoOf(state)?.let { state = UpdateState.Available(it) }
        runCatching { ctx.startActivity(confirm) }
    }

    private val busy get() = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
    // Doppeltes Tippen startet sonst zwei Läufe in dieselbe Datei; der zweite kehrt sofort zurück statt zu warten
    private val running = java.util.concurrent.atomic.AtomicBoolean()
    // Arbeit, die ein Neustart der App abbräche und die man von Hand fortsetzen müsste
    private fun busy() = de.luma.gallery.data.ExportController.state.value.running || de.luma.gallery.data.TransferController.state.value.running ||
        de.luma.gallery.data.BackupController.state.value.running || de.luma.gallery.data.VaultController.state.value.running || de.luma.gallery.data.CloudBackup.running
    private inline fun exclusive(block: () -> Unit) {
        if (!running.compareAndSet(false, true)) return
        try { block() } finally { running.set(false) }
    }

    /** Beim Start: nur wenn erlaubt, einmal je App-Start und sonst höchstens alle 3 Stunden (blockiert, im Thread aufrufen). */
    fun checkIfDue(ctx: Context) {
        if (!automatic(ctx)) return
        val age = System.currentTimeMillis() - prefs(ctx).getLong("checked", 0)
        if (age in 0 until EVERY && state != UpdateState.Idle) return
        check(ctx)
    }

    /** Blockiert; im Thread aufrufen. */
    fun check(ctx: Context) = exclusive {
        if (busy) return@exclusive
        val before = infoOf(state)
        state = UpdateState.Checking
        val info = runCatching { latest(ctx) }
        prefs(ctx).edit().putLong("checked", System.currentTimeMillis()).apply()
        state = when {
            info.isFailure -> before?.let { UpdateState.Available(it) }
                ?: UpdateState.Failed(if (info.exceptionOrNull() is RateLimited) R.string.update_rate_limited else R.string.update_offline, null)
            // Neuere Version ohne gültige Signatur: sagen statt „aktuell“, installiert wird sie nie
            info.getOrNull()?.let { newer(BuildConfig.VERSION_NAME, it.version) && it.sha256.isEmpty() } == true -> UpdateState.Failed(R.string.update_unsigned, null)
            info.getOrNull()?.let { newer(BuildConfig.VERSION_NAME, it.version) } == true -> UpdateState.Available(info.getOrNull()!!)
            else -> UpdateState.UpToDate
        }
    }

    /** Laden, prüfen, an Androids Installer geben (blockiert; im Thread aufrufen). */
    fun install(ctx: Context) = exclusive {
        val info = infoOf(state) ?: return@exclusive
        if (state is UpdateState.Downloading || state is UpdateState.Installing) return@exclusive
        // Das stille Update beendet die App: laufende Arbeit erst fertig werden lassen, „Installieren“ bleibt für später
        if (busy()) { state = UpdateState.Failed(R.string.update_wait_for_tasks, info); return@exclusive }
        confirmRequested = false
        val app = ctx.applicationContext
        val file = File(folder(app).apply { mkdirs(); listFiles()?.forEach { it.delete() } }, "Gimbo-Gallery.apk")
        state = UpdateState.Downloading(info, 0f)
        if (runCatching { download(info, file) }.isFailure) {
            state = UpdateState.Failed(R.string.update_download_failed, info)
            return@exclusive
        }
        // Während des Downloads gestartete Arbeit (Export, Sicherung) würde das stille Update sonst abbrechen
        if (busy()) { file.delete(); state = UpdateState.Failed(R.string.update_wait_for_tasks, info); return@exclusive }
        // Genau das signierte Paket: ein ausgetauschtes oder unterwegs verändertes wird nicht installiert
        if (info.sha256.isEmpty() || file.inputStream().use(::sha256Hex) != info.sha256) {
            file.delete()
            state = UpdateState.Failed(R.string.update_invalid, info)
            return@exclusive
        }
        // Nur eine neuere Gimbo Galerie; die Signatur prüft Android beim Installieren selbst
        val pm = app.packageManager
        val archive = pm.getPackageArchiveInfo(file.path, 0)
        val installed = pm.getPackageInfo(app.packageName, 0)
        if (archive == null || !acceptable(archive.packageName, PackageInfoCompat.getLongVersionCode(archive), app.packageName, PackageInfoCompat.getLongVersionCode(installed))) {
            file.delete()
            state = UpdateState.Failed(R.string.update_invalid, info)
            return@exclusive
        }
        state = UpdateState.Installing(info)
        // Auf Wunsch nach Downloads/Gimbo (im Cache unerreichbar); vor commit(), denn das stille Update beendet die App womöglich mitten im Kopieren
        if (keepFile(app)) runCatching { keepInDownloads(app, file, info.version) }
        runCatching { commit(app, file) }.onFailure { state = UpdateState.Failed(R.string.update_install_failed, info) }
        file.delete()
    }

    private fun keepInDownloads(app: Context, file: File, version: String) {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "Gimbo-Gallery-$version.apk")
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Gimbo")
            // Bis die Kopie vollständig ist unsichtbar, damit nie eine halbe APK in Downloads liegt
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = app.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        val copied = runCatching {
            app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            app.contentResolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }.isSuccess
        if (!copied) app.contentResolver.delete(uri, null, null)
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Gimbo-Gallery")
    }

    internal class RateLimited : Exception()
    // GitHub erlaubt 60 Abfragen je Stunde und Adresse (Mobilfunk teilt Adressen): unverändert (304) zählt nicht, die gemerkte Antwort gilt weiter
    internal fun releaseText(code: Int, cached: String?, read: () -> String): String = when {
        code == 304 && cached != null -> cached
        code == 403 || code == 429 -> throw RateLimited()
        else -> { kotlin.check(code == 200) { "HTTP $code" }; read() }
    }

    private fun latest(ctx: Context): UpdateInfo? {
        val p = prefs(ctx); val cached = p.getString("body", null)
        val c = open(API).apply { setRequestProperty("Accept", "application/vnd.github+json")
            if (cached != null) p.getString("etag", null)?.let { setRequestProperty("If-None-Match", it) } }
        try {
            val text = releaseText(c.responseCode, cached) { c.inputStream.bufferedReader().use { it.readText() }
                .also { p.edit().putString("body", it).putString("etag", c.getHeaderField("ETag")).apply() } }
            return parseRelease(text)
        } finally {
            c.disconnect()
        }
    }

    /**
     * Antwort der Releases-API: null bei Entwurf, Vorabversion oder ohne APK dieser Version; ohne gültige Gimbo-Signatur
     * bleibt sha256 leer (nicht installierbar); eine Nicht-HTTPS-Adresse gilt als Fehler.
     */
    internal fun parseRelease(json: String, key: String = RELEASE_KEY): UpdateInfo? {
        val root = JSONObject(json)
        if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
        val assets = root.optJSONArray("assets") ?: return null
        val version = root.getString("tag_name").removePrefix("v")
        val name = "Gimbo-Gallery-$version.apk"
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name") == name } ?: return null
        val url = apk.getString("browser_download_url")
        kotlin.check(url.startsWith("https://")) { "url" }
        val body = root.optString("body")
        val sha = apk.optString("digest").removePrefix("sha256:").lowercase().takeIf { it.length == 64 && signed(body, name, it, key) }
        return UpdateInfo(version, url, apk.optLong("size"), notes(body), sha.orEmpty())
    }

    /**
     * Am Ende der Release-Notizen steht ein versteckter Block, eine Zeile je Paket: „<Name> <Signatur base64>“, signiert über
     * „<Name>\n<sha256 klein>“ (sign-release.py am PC des Herausgebers). Die Signatur kommt als r||s (64 Bytes), Java erwartet DER.
     */
    private fun signed(notes: String, name: String, sha: String, key: String): Boolean = runCatching {
        val block = notes.substringAfter("<!-- gimbo-signature", "")
        val m = Regex("^${Regex.escape(name)} ([A-Za-z0-9+/]+={0,2})\\s*$", RegexOption.MULTILINE).find(block) ?: return false
        val raw = java.util.Base64.getDecoder().decode(m.groupValues[1])
        if (raw.size != 64) return false
        fun int(b: ByteArray): ByteArray {
            var i = 0
            while (i < b.size - 1 && b[i] == 0.toByte()) i++
            val v = b.copyOfRange(i, b.size)
            return if (v[0] < 0) byteArrayOf(0) + v else v
        }
        val r = int(raw.copyOfRange(0, 32))
        val s = int(raw.copyOfRange(32, 64))
        val seq = byteArrayOf(2, r.size.toByte()) + r + byteArrayOf(2, s.size.toByte()) + s
        java.security.Signature.getInstance("SHA256withECDSA").run {
            initVerify(java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(key))))
            update("$name\n$sha".toByteArray())
            verify(byteArrayOf(0x30, seq.size.toByte()) + seq)
        }
    }.getOrDefault(false)

    /** Nur dieselbe App mit höherem versionCode; gleiche oder ältere Versionen nie. */
    internal fun acceptable(archivePackage: String?, archiveCode: Long, ownPackage: String, installedCode: Long) =
        archivePackage == ownPackage && archiveCode > installedCode

    /** Hauptpunkte aus dem versteckten Block der Release-Notizen: „- Deutsch · English“. */
    fun notes(body: String, german: Boolean = java.util.Locale.getDefault().language == "de"): List<String> =
        body.lines().map { it.trim() }.filter { it.startsWith("- ") && " · " in it }.map {
            val text = it.removePrefix("- ")
            val cut = text.lastIndexOf(" · ")
            if (german) text.substring(0, cut) else text.substring(cut + 3)
        }

    /** „0.97-beta“ < „1.0.0“ < „1.10.0“: Zahlenteile vergleichen, Zusätze wie „Beta“ zählen nicht. */
    fun newer(current: String, latest: String): Boolean {
        val a = current.split('.', '-', ' ').mapNotNull { it.toIntOrNull() }
        val b = latest.split('.', '-', ' ').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = b.getOrElse(i) { 0 } - a.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    private fun download(info: UpdateInfo, file: File) {
        val c = open(info.url)
        try {
            kotlin.check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = if (info.size > 0) info.size else c.contentLength.toLong()
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (pct != shown) { shown = pct; state = UpdateState.Downloading(info, pct / 100f) }
                    }
                }
            }
            kotlin.check(info.size <= 0 || file.length() == info.size) { "size" }
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }

    private fun commit(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        session = -1
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            // Ab Android 12 still; fragt Android trotzdem, kommt STATUS_PENDING_USER_ACTION
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        session = id
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable, damit das System Status und Bestätigungs-Abfrage eintragen kann
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java).setAction(ACTION), flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Rückmeldung des Installers: Bestätigung öffnen oder Fehler zeigen. Erfolg beendet die App ohnehin. */
    class UpdateReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            session?.let { if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, it) != it) return }
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                    pendingConfirm = confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    confirmRequested = true; confirmLeft = false
                    runCatching { ctx.startActivity(confirm) }.onFailure { infoOf(state)?.let { state = UpdateState.Available(it) } }
                }
                PackageInstaller.STATUS_SUCCESS -> { pendingConfirm = null; confirmRequested = false }
                // Nur Abbruch durch den Nutzer heißt „abgebrochen“; Platzmangel, Konflikt oder ungültige APK sind Fehler
                PackageInstaller.STATUS_FAILURE_ABORTED -> fail(R.string.update_cancelled)
                else -> fail(R.string.update_install_failed)
            }
        }

        private fun fail(messageRes: Int) {
            pendingConfirm = null; confirmRequested = false
            state = UpdateState.Failed(messageRes, infoOf(state))
        }
    }
}

data class ChangelogEntry(val version: String, val points: List<String>, val fixes: List<String>)

object Changelog {
    fun load(ctx: Context, german: Boolean): List<ChangelogEntry> = runCatching {
        parse(ctx.assets.open(if (german) "changelog.de.md" else "changelog.en.md").bufferedReader().use { it.readText() })
    }.getOrDefault(emptyList())

    private val fixRow = Regex("""^\|\s*<picture>.*?</picture>\s*\|(.*)\|\s*$""")

    fun parse(markdown: String): List<ChangelogEntry> {
        val out = mutableListOf<ChangelogEntry>()
        var version: String? = null
        var points = mutableListOf<String>()
        var fixes = mutableListOf<String>()
        fun flush() { version?.let { out += ChangelogEntry(it, points, fixes) }; points = mutableListOf(); fixes = mutableListOf() }
        for (raw in markdown.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("## ") -> { flush(); version = line.drop(3).trim() }
                version == null -> Unit
                line.startsWith("- ") -> points += clean(line.drop(2))
                else -> fixRow.find(line)?.let { fixes += clean(it.groupValues[1]) }
            }
        }
        flush()
        return out
    }

    private fun clean(s: String) = s.replace("**", "").replace("`", "").trim()
}
