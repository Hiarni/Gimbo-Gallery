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

class MainActivity : AppCompatActivity() {
    private val model: GalleryViewModel by viewModels()
    override fun onResume() {super.onResume();Updater.resumeConfirm(this)}
    // Lief die Bestätigung im Vordergrund an, pausiert sie diese Activity: dann nicht beim Zurückkehren erneut zeigen
    override fun onPause() {Updater.pendingConfirm=null;super.onPause()}
    override fun onStop() {if(!isChangingConfigurations) de.luma.gallery.data.VaultController.lock(this);super.onStop()}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Nach Prozessende ist das ViewModel neu und die Anfrage verloren; der Tresor-Eingang nie doppelt (würde zweimal importieren)
        val lost=!model.requestHandled && intent?.component?.className?.endsWith(".VaultShare")!=true &&
            intent?.action in listOf(Intent.ACTION_VIEW,Intent.ACTION_EDIT,Intent.ACTION_SEND,Intent.ACTION_GET_CONTENT,Intent.ACTION_PICK)
        if(savedInstanceState==null || lost) launchRequest(intent)
        kotlin.concurrent.thread {Updater.cleanup(applicationContext);Updater.checkIfDue(applicationContext)}
        // Widget sofort neu zeichnen, etwa nachdem die Medienfreigabe erteilt wurde (sonst erst beim täglichen Lauf)
        android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetIds(android.content.ComponentName(this,de.luma.gallery.widget.OnThisDayWidget::class.java))
            .takeIf {it.isNotEmpty()}?.let {ids->sendBroadcast(Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE).setClass(this,de.luma.gallery.widget.OnThisDayWidget::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS,ids))}
        de.luma.gallery.data.CloudScheduler.trash(this)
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
        launchRequest(intent)
    }
    private fun launchRequest(intent: Intent?) {
        model.requestHandled=true
        intent?.getStringExtra("gimbo.analysis")?.takeIf {it=="DUPLICATES" || it=="MOODS"}?.let {model.launchRequest.value=it}
        // Teilen-Ziel "In den Tresor": eigener Eintrag (activity-alias), damit Teilen an die Galerie weiter den Editor öffnet
        if(intent?.component?.className?.endsWith(".VaultShare")==true && intent.action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE)) {
            val uris=if(intent.action==Intent.ACTION_SEND) listOfNotNull(androidx.core.content.IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java))
                else androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java).orEmpty()
            model.vaultIncoming.value=uris.take(500);return
        }
        when(intent?.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data?.let {model.openExternal(if(intent.action==Intent.ACTION_VIEW) ExternalKind.VIEW else ExternalKind.EDIT,it,intent.type)}
            Intent.ACTION_SEND -> androidx.core.content.IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,android.net.Uri::class.java)?.let {model.openExternal(ExternalKind.EDIT,it,intent.type)}
            Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK -> model.external.value=ExternalRequest(ExternalKind.PICK,mime=intent.type ?: intent.data?.let(contentResolver::getType) ?: "*/*",
                multiple=intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false))
        }
    }
}
