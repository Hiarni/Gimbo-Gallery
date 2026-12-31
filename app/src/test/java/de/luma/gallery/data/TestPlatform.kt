package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.util.AtomicFile
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.job
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Gleicht die Unterschiede zwischen Android und einer Windows-JVM in Robolectric-Tests aus. */
internal object TestPlatform {
    private val windows = File.separatorChar != '/'

    /** Leerer MediaStore wie auf einem Gerät ohne Fotos; ohne Provider liefert Robolectric keinen Cursor, und die Bibliothek gilt als nicht lesbar. */
    fun emptyMediaStore() = org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", object : android.content.ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, args: android.os.Bundle?, signal: android.os.CancellationSignal?) = android.database.MatrixCursor(projection ?: emptyArray())
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) = android.database.MatrixCursor(projection ?: emptyArray())
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    })

    /** Wie [Uri.fromFile], übersteht unter Windows aber toString/parse (sonst landen Laufwerk und Pfad in der Authority). */
    fun fileUri(file: File): Uri =
        if (!windows) Uri.fromFile(file)
        else Uri.Builder().scheme("file").authority("").path("/" + file.absolutePath.replace(File.separatorChar, '/')).build()

    /** Vor Tests, die mehrere Bilder gleichzeitig lesen: Robolectrics native Grafik richtet sich beim ersten Zugriff ohne Sperre ein, zwei Threads zugleich
     *  beenden dabei den ganzen Testprozess („JniConstants: Class not found: java/nio/…“, robolectric/robolectric#12044). Ein Aufruf in einem Thread genügt. */
    fun warmNativeGraphics() = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).run { copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4)); recycle() }

    /** Kurzer, eindeutiger Datenbankname: natives SQLite unter Windows scheitert ab 260 Zeichen Pfad, und Robolectrics Testordner trägt schon Klassen- und Methodennamen. */
    fun databaseName(prefix: String) = "$prefix-${java.util.UUID.randomUUID().toString().take(8)}.db"

    /** Räumt ViewModels ab und wartet auf ihre Coroutinen: kehrt späte IO-Arbeit während resetMain über Main zurück, wirft resetMain und Main bleibt für folgende Tests kaputt. */
    fun clearViewModels(store: ViewModelStore, vararg models: ViewModel) = clearViewModels(listOf(store), models.toList())

    fun clearViewModels(stores: List<ViewModelStore>, models: List<ViewModel>) {
        val jobs = models.map { it.viewModelScope.coroutineContext.job }
        stores.forEach { it.clear() }
        val main = Looper.getMainLooper()
        val end = System.nanoTime() + 10_000_000_000
        // Kein Fehlschlag nach Ablauf: blockierende Arbeit darf länger brauchen, das Warten soll nur das Zeitfenster schließen
        while (jobs.any { !it.isCompleted } && System.nanoTime() < end) {
            // Mit Handler-Main kommen die Fortsetzungen über die angehaltene Hauptschleife
            if (Looper.myLooper() == main) shadowOf(main).idle()
            Thread.sleep(2)
        }
    }

    /** Leert den FileProvider-Cache (Wurzeln zeigen sonst in den Ordner des vorigen Tests); unter Windows mit Wurzeln, die '\' verstehen. */
    fun resetFileProvider(context: Context) {
        val cache = ReflectionHelpers.getStaticField<MutableMap<String, Any>>(FileProvider::class.java, "sCache")
        cache.clear()
        // FileProvider prüft die Zugehörigkeit zur Wurzel mit '/', unter Windows findet es so nie eine Wurzel
        if (!windows) return
        val authority = "${context.packageName}.project-sources"
        // Der Provider wirft beim ersten Anbinden seinen Cache-Eintrag weg: vorher anbinden, sonst ersetzt er die Wurzeln unten wieder
        context.contentResolver.acquireContentProviderClient(authority)?.close()
        val roots = LinkedHashMap<String, File>()
        context.resources.getXml(de.luma.gallery.R.xml.project_source_paths).use { parser ->
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG) continue
                val base = when (parser.name) { "files-path" -> context.filesDir; "cache-path" -> context.cacheDir; else -> continue }
                roots[parser.getAttributeValue(null, "name")] = File(base, parser.getAttributeValue(null, "path")).canonicalFile
            }
        }
        fun inside(file: File, root: File) = file.path == root.path || file.path.startsWith(root.path + File.separator)
        val type = Class.forName("androidx.core.content.FileProvider\$PathStrategy", true, FileProvider::class.java.classLoader)
        cache[authority] = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "getUriForFile" -> {
                    val file = (args!![0] as File).canonicalFile
                    val (name, root) = roots.entries.filter { inside(file, it.value) }.maxByOrNull { it.value.path.length }
                        ?: throw IllegalArgumentException("Failed to find configured root that contains $file")
                    val relative = file.path.removePrefix(root.path).trimStart(File.separatorChar).replace(File.separatorChar, '/')
                    Uri.Builder().scheme("content").authority(authority).encodedPath(Uri.encode(name) + "/" + Uri.encode(relative, "/")).build()
                }
                "getFileForUri" -> {
                    val path = (args!![0] as Uri).encodedPath!!
                    val split = path.indexOf('/', 1)
                    val root = roots[Uri.decode(path.substring(1, split))] ?: throw IllegalArgumentException("Unable to find configured root for $path")
                    File(root, Uri.decode(path.substring(split + 1))).canonicalFile.also { if (!inside(it, root)) throw SecurityException("Resolved path jumped beyond configured root") }
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args!![0]
                else -> "TestPathStrategy"
            }
        }
    }
}

/** AtomicFile ab Android 11 ersetzt die Zieldatei mit File.renameTo; das klappt nur unter POSIX, Windows verweigert das Überschreiben. */
@Implements(AtomicFile::class, minSdk = 30)
class ShadowPosixAtomicFile {
    companion object {
        @JvmStatic @Implementation
        fun rename(source: File, target: File) {
            if (target.isDirectory) target.delete()
            runCatching { Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) }
        }
    }
}
