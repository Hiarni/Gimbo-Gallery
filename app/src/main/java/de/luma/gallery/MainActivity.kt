package de.luma.gallery

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import de.luma.gallery.ui.GalleryApp

// Eigene Schriftgröße als Faktor auf die System-Schriftgröße; wirkt in allen Fenstern und behält Androids nichtlineare Skalierung
internal object TextScale {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("display", android.content.Context.MODE_PRIVATE)
    // Nur die Schriftgröße überschreiben: eine Kopie der ganzen Konfiguration hielte auch Hell/Dunkel fest (uiMode wechselt ohne Neustart)
    internal fun override(base: android.content.Context, scale: Float) = android.content.res.Configuration().apply { fontScale = base.resources.configuration.fontScale * scale }
    fun wrap(base: android.content.Context): android.content.Context {
        val scale = prefs(base).getFloat("textScale", 1f)
        if (scale == 1f) return base
        return base.createConfigurationContext(override(base, scale))
    }
    /** true, wenn sich der Faktor geändert hat und die Activity neu aufgebaut werden muss */
    fun store(c: android.content.Context, scale: Float): Boolean {
        if (prefs(c).getFloat("textScale", 1f) == scale) return false
        prefs(c).edit().putFloat("textScale", scale).commit(); return true
    }
}

class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(TextScale.wrap(newBase))
    private val model: GalleryViewModel by viewModels()
    override fun onResume() {super.onResume();Updater.resumeConfirm(this);Notices.refresh(this)}
    // Lief die Bestätigung im Vordergrund an, pausiert sie diese Activity: dann nicht beim Zurückkehren erneut zeigen
    override fun onPause() {Updater.pendingConfirm=null;super.onPause()}
    override fun onStop() {if(Updater.confirmRequested) Updater.confirmLeft=true;if(!isChangingConfigurations) de.luma.gallery.data.VaultController.lock(this);super.onStop()}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Nach Prozessende ist das ViewModel neu und die Anfrage verloren; der Tresor-Eingang nie doppelt (würde zweimal importieren)
        val lost=!model.requestHandled && intent?.component?.className?.endsWith(".VaultShare")!=true &&
            intent?.action in listOf(Intent.ACTION_VIEW,Intent.ACTION_EDIT,Intent.ACTION_SEND,Intent.ACTION_GET_CONTENT,Intent.ACTION_PICK)
        if(savedInstanceState==null || lost) launchRequest(intent)
        // Drehen baut die Activity neu auf: Startarbeit nur bei neuem Start, neuem Prozess (etwa nach einem Update) oder anderer Sprache (Kanal- und Widget-Texte)
        val language=resources.configuration.locales.toLanguageTags()
        if(savedInstanceState==null || startedLanguage!=language) {
            startedLanguage=language
            kotlin.concurrent.thread {runCatching {Notices.channels(applicationContext)};Updater.cleanup(applicationContext);Notices.schedule(applicationContext);Notices.settle(applicationContext);Updater.checkIfDue(applicationContext)}
            // Etwa nachdem die Medienfreigabe erteilt wurde (sonst erst beim täglichen Lauf)
            de.luma.gallery.widget.refreshWidgets(this)
            de.luma.gallery.data.CloudScheduler.trash(this)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    de.luma.gallery.data.AnalysisController.recover(this@MainActivity)
                    de.luma.gallery.data.TaskRecovery.recover(this@MainActivity)
                } catch(e: Exception) {if(e is CancellationException) throw e}
            }
        }
        setContent { GalleryApp(model) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Nur eigene Widgets kennzeichnen sich: ein „Öffnen mit“ anderer Apps bleibt deren Ablauf, auch wenn es hier per onNewIntent ankommt
        launchRequest(intent, inApp = intent.getBooleanExtra(EXTRA_IN_APP, false))
    }
    private companion object {
        // Je Prozess; null nach Prozessende, damit die Startarbeit auch bei wiederhergestellter Activity läuft
        var startedLanguage: String?=null
    }
    private fun launchRequest(intent: Intent?, inApp: Boolean = false) {
        model.requestHandled=true
        intent?.getStringExtra("gimbo.analysis")?.takeIf {it=="DUPLICATES" || it=="MOODS"}?.let {model.launchRequest.value=it}
        intent?.getStringExtra(EXTRA_OPEN)?.takeIf {it==OPEN_REVIEW || it==OPEN_TRASH}?.let {model.launchRequest.value=it}
        if(intent?.getStringExtra(EXTRA_OPEN)==Notices.OPEN_SETTINGS) {de.luma.gallery.ui.settingsRequest.value=intent.getStringExtra(Notices.EXTRA_SECTION);model.launchRequest.value=Notices.OPEN_SETTINGS}
        // Teilen-Ziel "In den Tresor": eigener Eintrag (activity-alias), damit Teilen an die Galerie weiter den Editor öffnet
        if(intent?.component?.className?.endsWith(".VaultShare")==true && intent.action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE)) {
            val uris=if(intent.action==Intent.ACTION_SEND) listOfNotNull(androidx.core.content.IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java))
                else androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java).orEmpty()
            model.vaultIncomingType=intent.type;model.vaultIncoming.value=uris;return
        }
        when(intent?.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data?.let {model.openExternal(if(intent.action==Intent.ACTION_VIEW) ExternalKind.VIEW else ExternalKind.EDIT,it,intent.type,inApp)}
            Intent.ACTION_SEND -> androidx.core.content.IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java)?.let {model.openExternal(ExternalKind.EDIT,it,intent.type,inApp)}
            Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK -> model.external.value=ExternalRequest(ExternalKind.PICK,mime=pickMime(intent.type,intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),intent.data?.let(contentResolver::getType)),
                multiple=intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false))
        }
    }
}

internal const val EXTRA_IN_APP = "gimbo.inApp"

// Mehrere erlaubte Typen stehen in EXTRA_MIME_TYPES, der Haupttyp ist dann oft nur „*/*“
internal fun pickMime(type: String?, extra: Array<String>?, dataType: String?) =
    extra?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.joinToString(" ") ?: type ?: dataType ?: "*/*"
