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
    override fun onStop() {if(!isChangingConfigurations) de.luma.gallery.data.VaultController.lock(this);super.onStop()}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null) launchRequest(intent)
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
        intent?.getStringExtra("gimbo.analysis")?.takeIf {it=="DUPLICATES" || it=="MOODS"}?.let {model.launchRequest.value=it}
    }
}
