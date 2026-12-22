package de.luma.gallery

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch


class LumaApplication: Application(), coil.ImageLoaderFactory, androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration get() = androidx.work.Configuration.Builder().build()
    override fun newImageLoader(): coil.ImageLoader = coil.ImageLoader.Builder(this)
        .components { add(de.luma.gallery.data.MediaThumbnailFetcher.Factory(this@LumaApplication)); add(coil.decode.VideoFrameDecoder.Factory()) }.build()
    override fun onCreate() {
        super.onCreate()
        de.luma.gallery.localization.AppLanguage.attach(this)
        // Aufräumen beim Start nicht auf dem Haupt-Thread: verzögert sonst das erste Bild
        val started=System.currentTimeMillis()
        CoroutineScope(SupervisorJob()+Dispatchers.IO).launch {
            runCatching {de.luma.gallery.data.VaultRepository(this@LumaApplication).clearPreviews()}
            // Nur Reste früherer Läufe: ein gerade neu gestarteter Export legt seine Datei vielleicht schon an
            cacheDir.listFiles()?.filter { (it.name.startsWith("luma_backup_") || it.name.startsWith("luma_tile_") || it.name.startsWith("luma_metadata_") ||
                it.name.startsWith("luma_export_") && it.extension == "mp4") && it.lastModified() < started - 5_000 }?.forEach { it.delete() }
            if(getDatabasePath("gimbo-analysis.db").exists()) runCatching {de.luma.gallery.data.AnalysisController.recover(this@LumaApplication)}
            if(java.io.File(filesDir,"luma-project-sources").exists()) runCatching {de.luma.gallery.data.ProjectSourceProtection(this@LumaApplication).cleanupUnused()}
        }
    }
}
