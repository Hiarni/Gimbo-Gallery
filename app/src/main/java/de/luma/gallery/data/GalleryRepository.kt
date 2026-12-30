package de.luma.gallery.data

import de.luma.gallery.localization.*
import de.luma.gallery.R
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.core.net.toUri
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.PhotoRecipe
import de.luma.gallery.model.CropBounds
import de.luma.gallery.model.PhotoExportOptions
import de.luma.gallery.model.PhotoFormat
import de.luma.gallery.model.VideoRecipe
import de.luma.gallery.model.canManageMedia
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Favoriten und Archiv in eigener Datei: zehntausende Einträge würden sonst bei jeder Änderung an Importen, Schutz und Entwürfen in „luma“ mitgeschrieben
private val markMove = Any()

/** Bild- oder Videosammlung des MediaStore, standardmäßig über alle Speicher. */
internal fun mediaCollection(video: Boolean, volume: String = MediaStore.VOLUME_EXTERNAL): android.net.Uri =
    if (video) MediaStore.Video.Media.getContentUri(volume) else MediaStore.Images.Media.getContentUri(volume)
internal fun markPreferences(context: Context): android.content.SharedPreferences {
    val marks = context.getSharedPreferences("gimbo-marks", Context.MODE_PRIVATE)
    if (!marks.getBoolean("moved", false)) synchronized(markMove) {
        if (marks.getBoolean("moved", false)) return@synchronized
        val old = context.getSharedPreferences("luma", Context.MODE_PRIVATE)
        val edit = marks.edit()
        listOf("archived", "favorites").forEach { key -> old.getStringSet(key, null)?.let { edit.putStringSet(key, it.toSet()) } }
        // Erst nach sicherem Umzug aus „luma“ löschen: bei vollem Speicher bleibt alles, wo es war, und der Umzug folgt beim nächsten Start
        if (edit.putBoolean("moved", true).commit()) old.edit().remove("archived").remove("favorites").apply()
    }
    return marks
}

class GalleryRepository internal constructor(private val context: Context, private val projectDatabase: ProjectDatabase?, private val regions: (java.io.File) -> PhotoRegions?) {
    constructor(context: Context, projectDatabase: ProjectDatabase? = null) : this(context, projectDatabase, { PlatformPhotoRegions.open(it) })
    private val resolver = context.contentResolver
    private val strings get() = de.luma.gallery.localization.localizedResources(context)
    private val prefs = context.getSharedPreferences("luma", Context.MODE_PRIVATE)

    // Erst beim ersten Zugriff: das Lesen der Datei blockiert, der Konstruktor läuft im Hauptthread
    private val marks by lazy { markPreferences(context) }
    fun archived(): Set<String> = marks.getStringSet("archived", emptySet())!!.toSet()
    fun saveArchived(value: Set<String>) { marks.edit { putStringSet("archived", value) }; de.luma.gallery.widget.refreshWidgets(context) }
    fun favorites(): Set<String> = marks.getStringSet("favorites", emptySet())!!.toSet()
    /** Aus einer Sicherung: zu den vorhandenen dazu. */
    fun addMarks(favorites: Set<String>, archived: Set<String>) {
        if (favorites.isNotEmpty()) saveFavorites(favorites() + favorites)
        if (archived.isNotEmpty()) saveArchived(archived() + archived)
    }
    fun saveFavorites(value: Set<String>) { marks.edit { putStringSet("favorites", value) } }

    suspend fun loadLibrary(): List<GalleryMedia> = withContext(Dispatchers.IO) {
        val items = mutableListOf<GalleryMedia>(); val dates = MovedDates(context).all()
        for (video in listOf(false, true)) {
            val collection = mediaCollection(video)
            val projection = mutableListOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.RELATIVE_PATH,
                if (video) MediaStore.Video.Media.DATE_TAKEN else MediaStore.Images.Media.DATE_TAKEN,
                if (video) MediaStore.Video.Media.BUCKET_DISPLAY_NAME else MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            )
            if (video) projection += MediaStore.Video.Media.DURATION
            projection += MediaStore.MediaColumns.DATE_MODIFIED
            val modifiedColumn = projection.lastIndex
            projection += MediaStore.MediaColumns.VOLUME_NAME
            val volumeColumn = projection.lastIndex
            if (!video) projection += MediaStore.Images.Media.ORIENTATION
            val orientationColumn = projection.lastIndex
            val selection = if (Build.VERSION.SDK_INT >= 30) "is_pending = 0 AND is_trashed = 0" else "is_pending = 0"

            try {
                var beforeAdded: Long? = null
                var beforeId: Long? = null
                val seen = mutableSetOf<String>()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val boundary = beforeAdded
                    val args = Bundle().apply {
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,
                            selection + if (boundary != null) " AND (date_added < ? OR (date_added = ? AND _id < ?))" else "")
                        if (boundary != null) putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                            arrayOf(boundary.toString(), boundary.toString(), beforeId.toString()))
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "date_added DESC, _id DESC")
                        putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, PAGE)
                    }
                    var rows = 0
                    var added = 0
                    // Kein Cursor (MediaProvider startet gerade neu): Fehler statt einer still unvollständigen Bibliothek
                    (resolver.query(collection, projection.toTypedArray(), args, null) ?: de.luma.gallery.localization.messageError(R.string.media_load_failed)).use { cursor ->
                        while (cursor.moveToNext()) {
                            currentCoroutineContext().ensureActive()
                            rows++
                            val id = cursor.getLong(0)
                            val uri = ContentUris.withAppendedId(collection, id)
                            beforeAdded = cursor.getLong(2); beforeId = id
                            if (!seen.add(uri.toString())) continue
                            added++
                            val takenKnown = cursor.getLong(5) > 0
                            val taken = if (takenKnown) cursor.getLong(5) else cursor.getLong(2) * 1000
                            items += MovedDates.apply(GalleryMedia(uri.toString(), uri, cursor.getString(1) ?: strings.getString(R.string.unnamed),
                                cursor.getString(6) ?: strings.getString(R.string.pictures), taken, video,
                                if (video) cursor.getLong(7) else 0, cursor.getLong(3), dateModified = cursor.getLong(modifiedColumn),
                                folder = "${cursor.getString(volumeColumn).orEmpty()}/${cursor.getString(4).orEmpty()}", takenKnown = takenKnown,
                                orientation = if (video) 0 else cursor.getInt(orientationColumn)), dates)
                        }
                    }


                    if (rows != PAGE || added == 0) break
                    kotlinx.coroutines.yield()
                }
            } catch (_: SecurityException) {   }
        }
        val imports = prefs.getStringSet("imports", emptySet())!!.toSet()
        // Läuft das Einlesen vom letzten Laden noch (langsamer Anbieter), darauf weiter warten statt einen
        // zweiten Durchlauf zu starten: sonst stapeln sich bei häufigem Neuladen volle Durchläufe
        val scan = synchronized(scanLock) {
            importScan?.takeIf { it.job.isActive && it.imports == imports } ?: run {
                importScan?.job?.cancel()
                val described = java.util.concurrent.ConcurrentHashMap<String, Result<GalleryMedia>>()
                val copies = java.util.concurrent.ConcurrentHashMap<String, String>()
                ImportScan(imports, described, copies, describeScope.launch { imports.forEach { value ->
                    ensureActive()
                    mediaStoreCopy(value.toUri())?.let { copies[value] = mediaKey(it) }
                    described[value] = runCatching { describe(value.toUri(), cachedImport(value)) }
                } }).also { importScan = it }
            }
        }
        val described = scan.described; val copies = scan.copies
        withTimeoutOrNull(IMPORT_DESCRIBE_TIMEOUT_MS) { scan.job.join() }
        val known = items.mapTo(HashSet()) { it.uri }
        val libraryKeys = items.mapTo(HashSet()) { mediaKey(it.uri) }
        imports.forEach { value ->
            if (copies[value]?.let { it in libraryKeys } == true) return@forEach
            val result = described[value]
            val item = when {
                result == null -> cachedImport(value)
                result.isSuccess -> result.getOrThrow().also { if (it != cachedImport(value)) cacheImport(it) }
                else -> null
            }
            if (item != null && known.add(item.uri)) items += item
        }
        items.sortedByDescending { it.timestamp }
    }

    // Nur mit vollem Zugriff zählt "fehlt in der Mediathek" überhaupt. Ein ausgeworfener Speicher (SD-Karte, USB) blendet
    // seine Medien bloß aus: ist ein in den letzten 180 Tagen gesehener gerade nicht eingehängt, gilt nichts als gelöscht.
    // Eingehängte (auch leere) Speicher blockieren nie; beim ersten Lauf ist unbekannt, welche dazugehören: dann nur merken.
    internal fun canForgetMissing(library: List<GalleryMedia>, now: Long = System.currentTimeMillis(),
        mounted: Set<String>? = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull()): Boolean {
        if (!de.luma.gallery.ui.PermissionSetup.media(context)) return false
        val present = library.mapNotNullTo(HashSet()) { item -> item.folder.substringBefore('/').takeIf { item.uri.authority == MediaStore.AUTHORITY && it.isNotEmpty() } }
        if (present.isEmpty()) return false
        // Ältere Entwicklungsstände speicherten hier eine andere Form
        if (prefs.contains(LEGACY_MEDIA_VOLUMES)) prefs.edit { remove(LEGACY_MEDIA_VOLUMES) }
        val stored = prefs.getString(MEDIA_VOLUMES, null)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val attached = mounted ?: present
        val seen = HashMap<String, Long>()
        stored?.keys()?.forEach { volume -> stored.optLong(volume).takeIf { now - it <= VOLUME_MEMORY_MS }?.let { seen[volume] = it } }
        val blocked = seen.any { (volume, _) -> volume !in attached && volume !in present }
        // Nur Speicher mit Medien merken: ein kurz gesteckter Stick ohne Fotos hielte das Aufräumen sonst lange an
        // Schreiben nur, wenn ein Speicher neu ist, abgelaufen oder sein Stand einen Tag alt: jedes Neuladen kommt hier vorbei
        // Auch ein Stand in der Zukunft (Uhr ging einmal vor) wird ersetzt, sonst hielte er das Aufräumen bis weit danach an
        fun old(volume: String) = seen[volume]?.let { now - it >= VOLUME_REFRESH_MS || it > now } ?: true
        val stale = present.any(::old) || stored?.length() != seen.size
        present.filter(::old).forEach { seen[it] = now }
        if (stale) prefs.edit { putString(MEDIA_VOLUMES, org.json.JSONObject(seen).toString()) }
        return stored != null && !blocked
    }

    // Für den Papierkorb: fehlt ein in den letzten 180 Tagen gesehener Speicher, sieht die Abfrage dessen Einträge nicht
    internal fun volumeMissing(now: Long = System.currentTimeMillis(),
        mounted: Set<String>? = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull()): Boolean {
        val stored = prefs.getString(MEDIA_VOLUMES, null)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() } ?: return false
        if (mounted == null) return true
        return stored.keys().asSequence().any { now - stored.optLong(it) <= VOLUME_MEMORY_MS && it !in mounted }
    }

    // MediaStore blendet etwa Ordner mit .nomedia aus und bringt dieselben IDs später zurück: erst was bei mehreren
    // Prüfungen über mindestens 30 Tage fehlt, gilt als gelöscht. Wieder aufgetauchte Einträge fallen aus der Liste.
    internal suspend fun longMissing(ids: Collection<String>, now: Long = System.currentTimeMillis()): Set<String> = withContext(Dispatchers.IO) {
        val gone = vanished(ids) ?: return@withContext emptySet()
        val file = android.util.AtomicFile(java.io.File(context.filesDir, "luma-missing-media.json"))
        val previous = runCatching { file.readJson() }.getOrDefault(org.json.JSONObject())
        val next = org.json.JSONObject(); val due = HashSet<String>()
        for (id in gone) {
            val old = previous.optJSONArray(id); val first = old?.optLong(0) ?: now; val checks = (old?.optInt(1) ?: 0) + 1
            if (now - first >= MISSING_GRACE_MS && checks >= MISSING_CHECKS) due += id else next.put(id, org.json.JSONArray().put(first).put(checks))
        }
        if (previous.length() > 0 || next.length() > 0) file.writeJson(next)
        due
    }

    // Was MediaStore auch im Papierkorb nicht mehr kennt; andere Verweise (Importe, Beispiele) bleiben unangetastet
    // null: MediaStore antwortet nicht, dann ist nichts bekannt
    internal suspend fun vanished(ids: Collection<String>): Set<String>? = withContext(Dispatchers.IO) {
        val gone = HashSet<String>()
        for (video in listOf(false, true)) {
            val collection = mediaCollection(video)
            val wanted = HashMap<Long, MutableList<String>>()
            ids.forEach { id -> val uri = id.toUri()
                if (uri.authority == MediaStore.AUTHORITY && uri.pathSegments.getOrNull(1) == (if (video) "video" else "images"))
                    uri.lastPathSegment?.toLongOrNull()?.let { wanted.getOrPut(it) { mutableListOf() } += id } }
            for (chunk in wanted.keys.chunked(500)) {
                currentCoroutineContext().ensureActive()
                val args = Bundle().apply {
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns._ID} IN (${chunk.joinToString(",")})")
                    if (Build.VERSION.SDK_INT >= 30) { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE); putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE) }
                }
                val found = resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), args, null)?.use { c -> HashSet<Long>().apply { while (c.moveToNext()) add(c.getLong(0)) } }
                    ?: return@withContext null
                chunk.filter { it !in found }.forEach { gone += wanted.getValue(it) }
            }
        }
        gone
    }

    private fun mediaKey(uri: Uri) = "${uri.pathSegments.getOrNull(1)}/${uri.lastPathSegment}"
    private fun mediaStoreCopy(uri: Uri): Uri? = if (uri.authority in listOf("com.android.externalstorage.documents", "com.android.providers.media.documents"))
        runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()?.takeIf { it.authority == "media" } else null
    private fun cachedImport(value: String): GalleryMedia? = prefs.getString(IMPORT_META + value, null)?.let { text -> runCatching {
        val json = org.json.JSONObject(text)
        GalleryMedia(value, value.toUri(), json.getString("name"), strings.getString(R.string.imported_media_collection), 0, json.getBoolean("video"), json.getLong("duration"), json.getLong("size"), isImported = true)
    }.getOrNull() }
    private fun cacheImport(item: GalleryMedia) { prefs.edit { putString(IMPORT_META + item.id, org.json.JSONObject().put("name", item.name).put("video", item.isVideo).put("duration", item.durationMs).put("size", item.size).toString()) } }

    internal suspend fun uriStillUsed(uri: String): Boolean = withContext(Dispatchers.IO) {
        val escaped = uri.replace("/", "\\/")
        fun mentions(text: String?) = text != null && (text.contains(uri) || text.contains(escaped))
        uri in importedReferences() || prefs.all.any { (key, value) -> !key.startsWith(IMPORT_META) && value is String && mentions(value) } ||
            runCatching { (projectDatabase ?: ProjectDatabase.get(context)).projects().all().any { it.sourceUri == uri || mentions(it.recipeJson) } }.getOrDefault(true)
    }
    internal suspend fun releaseUnused(uri: Uri) { if (!uriStillUsed(uri.toString())) runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }

    fun importedReferences():Set<String> = prefs.getStringSet("imports",emptySet())!!.toSet()

    suspend fun forgetReferences(ids:Set<String>)=withContext(Dispatchers.IO) {importsMutex.withLock {
        val existing=importedReferences()
        check(prefs.edit().putStringSet("imports",existing-ids).also {editor->ids.forEach {editor.remove(IMPORT_META+it)}}.commit())
        (existing intersect ids).forEach {id->releaseUnused(id.toUri())}
    }}

    suspend fun import(uris: List<Uri>):List<Exception> = withContext(Dispatchers.IO) {importsMutex.withLock {
        val persistent = prefs.getStringSet("imports", emptySet())!!.toMutableSet()
        val failures = mutableListOf<Exception>()
        val held = runCatching { resolver.persistedUriPermissions.map { it.uri.toString() }.toSet() }.getOrDefault(emptySet())
        val budget = importBudget
        requireMessage(held.size + uris.count { it.toString() !in held } <= budget, R.string.import_too_many, (budget - held.size).coerceAtLeast(0))
        uris.forEach { uri ->
            ensureActive()
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                cacheImport(describe(uri))
                persistent += uri.toString()
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                failures += error
                if (uri.toString() !in persistent && uri.toString() !in held) releaseUnused(uri)
            }
        }
        check(prefs.edit().putStringSet("imports",persistent).commit())
        failures
    }}


    // Android behält nur begrenzt viele Freigaben, und jeder Import wird beim Laden einzeln beschrieben
    internal val importBudget get() = if (Build.VERSION.SDK_INT >= 30) 400 else 100

    // known: schon bekannte Angaben (Archiv-Wiederherstellung), sonst je Datei auslesen; eine unlesbare Datei bleibt angemeldet und wird beim Laden beschrieben
    internal suspend fun registerGranted(uris: List<Uri>, known: Map<Uri, GalleryMedia> = emptyMap()) = withContext(Dispatchers.IO) {importsMutex.withLock {
        val persistent = prefs.getStringSet("imports", emptySet())!!.toMutableSet()
        uris.forEach { uri -> (known[uri] ?: runCatching { describe(uri) }.getOrNull())?.let(::cacheImport); persistent += uri.toString() }
        check(prefs.edit().putStringSet("imports",persistent).commit())
    }}

    internal fun describe(uri: Uri, cached: GalleryMedia? = null, fallbackMime: String? = null): GalleryMedia {
        val mime = (resolver.getType(uri) ?: fallbackMime).orEmpty()
        requireMessage(mime.startsWith("image/") || mime.startsWith("video/"), R.string.not_media_file)
        var name = strings.getString(R.string.import_label)
        var size = 0L
        resolver.query(uri, arrayOf("_display_name", "_size"), Bundle(), null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(0) ?: name
                size = cursor.getLong(1)
            }
        }
        val video = mime.startsWith("video/")
        val duration = if (video && cached?.isVideo == true && cached.size == size && size > 0) cached.durationMs else if (video) MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } else 0
        val item = GalleryMedia(uri.toString(), uri, name, strings.getString(R.string.imported_media_collection), 0, video, duration, size,isImported=true)
        requireMessage(!isTrashed(item), R.string.file_in_trash)
        return item
    }

    suspend fun inspectSource(uri: Uri): GalleryMedia = withContext(Dispatchers.IO) { describe(uri) }

    suspend fun clearDraft(id:String)=withContext(Dispatchers.IO) {check(prefs.edit().remove("recipe:$id").remove("videoRecipe:$id").commit())}
    fun loadRecipe(id: String): PhotoRecipe = runCatching { RecipeJson.readPhoto(prefs.getString("recipe:$id", "{}")!!) }.getOrDefault(PhotoRecipe())

    // Ein unveränderter Entwurf ist keiner: nicht speichern, sonst sammelt jedes nur angesehene Foto einen Eintrag in „luma“
    fun saveRecipe(id: String, recipe: PhotoRecipe) {
        prefs.edit { if (recipe == PhotoRecipe()) remove("recipe:$id") else putString("recipe:$id", RecipeJson.photo(recipe)) }
    }

    fun loadVideoRecipe(item: GalleryMedia): VideoRecipe = runCatching {
        RecipeJson.readVideo(prefs.getString("videoRecipe:${item.id}", "")!!).takeIf { it.isValid(item.durationMs) }
    }.getOrNull() ?: VideoRecipe(0, item.durationMs)

    fun saveVideoRecipe(id: String, recipe: VideoRecipe) { prefs.edit { putString("videoRecipe:$id", RecipeJson.video(recipe)) } }

    // Medien mit Entwurf, damit Entwürfe längst gelöschter Medien aufgeräumt werden können
    internal fun draftIds(): Set<String> = prefs.all.keys.mapNotNullTo(HashSet()) { key ->
        if (key.startsWith("recipe:")) key.removePrefix("recipe:") else if (key.startsWith("videoRecipe:")) key.removePrefix("videoRecipe:") else null }
    internal fun clearDrafts(ids: Collection<String>) { if (ids.isNotEmpty()) prefs.edit { ids.forEach { remove("recipe:$it"); remove("videoRecipe:$it") } } }

    suspend fun checkSource(item: GalleryMedia) = withContext(Dispatchers.IO) {
        requireMessage(!isTrashed(item), R.string.source_in_trash)
        val stream = PhotoEngine.openDemo(context, item) ?: resolver.openInputStream(item.uri)
        requireNotNull(stream).use { require(it.read() != -1) }
    }

    internal fun isTrashed(item: GalleryMedia): Boolean {
        if (Build.VERSION.SDK_INT < 30 || !canManageMedia(item)) return false
        val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        return resolver.query(item.uri, arrayOf(MediaStore.MediaColumns.IS_TRASHED), args, null)?.use {
            it.moveToFirst() && it.getInt(0) == 1
        } ?: false
    }

    suspend fun exportPhoto(item: GalleryMedia, recipe: PhotoRecipe, options: PhotoExportOptions, outputName: String? = null): Uri = withContext(Dispatchers.IO) {
        outputName?.let { exportExists(false, "$it.${options.format.extension}")?.let { uri -> return@withContext uri } }
        // Formate ohne Ausschnitt-Decoder (DNG, GIF, BMP) passen meist in den Speicher: dann wie sonst im Ganzen, die Grenze prüft bitmapBudget
        if (options.maxEdge >= 8192) try {
            return@withContext writeMedia(false, options.format.mime, options.format.extension, outputName) { uri ->
                val size = resolver.openOutputStream(uri)?.use { TiledPhotoExporter(context, regions).render(item, recipe, options, it) }
                    ?: messageError(R.string.storage_unavailable)
                if (options.format == PhotoFormat.JPEG) PhotoMetadata.copy(context, item, uri, options.metadata, size.first, size.second)
            }
        } catch (e: Exception) { if ((e as? de.luma.gallery.localization.ResourceFailure)?.messageRes != R.string.large_format_unsupported) throw e }
        val renderContext = currentCoroutineContext()
        val budget = PhotoEngine.bitmapBudget(context)
        val source = PhotoEngine.decode(context, item.uri) { w, h -> PhotoEngine.exportEdge(w, h, recipe, options.maxEdge, budget) }
        val edited = try { PhotoEngine.render(source, recipe) { renderContext.ensureActive() } } finally { source.recycle() }
        try {
            writeMedia(false, options.format.mime, options.format.extension, outputName) { uri ->
                resolver.openOutputStream(uri)?.use { stream ->
                    PhotoEngine.encode(edited, options, stream)
                } ?: messageError(R.string.storage_unavailable)
                if (options.format == PhotoFormat.JPEG) PhotoMetadata.copy(context, item, uri, options.metadata, edited.width, edited.height)
            }
        } finally { edited.recycle() }
    }

    suspend fun exportCollage(items:List<GalleryMedia>,spec:de.luma.gallery.model.CollageSpec,options:PhotoExportOptions,outputName:String?=null):Uri=withContext(Dispatchers.IO) {
        outputName?.let {exportExists(false,"$it.${options.format.extension}")?.let {uri->return@withContext uri}}
        val bitmap=CollageEngine.render(context,items,spec,options.maxEdge)
        try {writeMedia(false,options.format.mime,options.format.extension,outputName) {uri->
            resolver.openOutputStream(uri)?.use {PhotoEngine.encode(bitmap,options,it)} ?: messageError(R.string.storage_unavailable)
        }} finally {bitmap.recycle()}
    }

    suspend fun saveVideoFile(file: java.io.File, outputName: String? = null): Uri = withContext(Dispatchers.IO) {
        writeMedia(true, "video/mp4", "mp4", outputName) { uri ->
            resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
                ?: messageError(R.string.storage_unavailable)
        }
    }

    // Fester Name: ein zweiter Versuch nach einem Abbruch findet die fertige Kopie wieder, statt eine weitere anzulegen
    internal suspend fun saveCopy(file: java.io.File, video: Boolean, mime: String, extension: String, outputName: String): Uri = withContext(Dispatchers.IO) {
        exportExists(video, "$outputName.$extension") ?: writeMedia(video, mime, extension, outputName) { uri ->
            resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) }; output.flush()
                // Auf den Datenträger, bevor der Aufrufer seine Vorlage löscht; Pipes können kein sync
                try { (output as? java.io.FileOutputStream)?.fd?.sync() } catch (_: java.io.SyncFailedException) {} }
                ?: messageError(R.string.storage_unavailable)
        }
    }

    /** Das Bild an dieser Stelle in voller Auflösung als Foto; es bekommt die Aufnahmezeit des Augenblicks im Video. */
    suspend fun saveFrame(item: GalleryMedia, positionMs: Long): Uri = withContext(Dispatchers.IO) {
        val bitmap = MediaMetadataRetriever().use { reader ->
            reader.setDataSource(context, item.uri)
            // Ganz am Ende gibt es kein nächstes Bild mehr
            reader.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: reader.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
        } ?: messageError(R.string.frame_failed)
        val file = java.io.File.createTempFile("luma_tile_", ".jpg", context.cacheDir)
        try {
            try { file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it)) } } finally { bitmap.recycle() }
            if (item.timestamp > 0) androidx.exifinterface.media.ExifInterface(file).run { CaptureDates.stamp(this, item.timestamp + positionMs); saveAttributes() }
            val stamp = SimpleDateFormat("HHmmssSSS", Locale.ROOT).format(Date())
            saveCopy(file, false, "image/jpeg", "jpg", "${item.name.substringBeforeLast('.').take(80)}_${positionMs / 1000}s_$stamp")
        } finally { file.delete() }
    }

    suspend fun exportExists(video: Boolean, name: String): Uri? = withContext(Dispatchers.IO) {
        val collection = mediaCollection(video, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?"
        val path=if(video) "Movies/Gimbo Galerie/" else "Pictures/Gimbo Galerie/"
        run {
            // Unfertige Einträge einschließen (nach Prozessende liegengeblieben), sonst blendet MediaStore sie aus und sie werden nie gelöscht
            val args=android.os.Bundle().apply {putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,selection);putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,arrayOf(name,path,context.packageName))
                if(android.os.Build.VERSION.SDK_INT>=30) putInt(MediaStore.QUERY_ARG_MATCH_PENDING,MediaStore.MATCH_INCLUDE)}
            @Suppress("DEPRECATION") val queried=if(android.os.Build.VERSION.SDK_INT>=30) collection else MediaStore.setIncludePending(collection)
            resolver.query(queried,arrayOf(MediaStore.MediaColumns._ID,MediaStore.MediaColumns.IS_PENDING),args,null)?.use {cursor->
                while(cursor.moveToNext()) {
                    val uri=ContentUris.withAppendedId(collection,cursor.getLong(0))
                    if(cursor.getInt(1)==0) return@withContext uri
                    check(resolver.delete(uri,null,null)==1)
                }
            }
        }
        null
    }

    private suspend fun writeMedia(video: Boolean, mime: String, extension: String, outputName: String? = null, write: suspend (Uri) -> Unit): Uri {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${outputName ?: "Gimbo-Galerie_$stamp"}.$extension")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/Gimbo Galerie" else "Pictures/Gimbo Galerie")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = mediaCollection(video, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: messageError(R.string.file_create_failed)
        try {
            write(uri)
            currentCoroutineContext().ensureActive()
            check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
            return uri
        } catch (error: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }
    private class ImportScan(val imports: Set<String>, val described: Map<String, Result<GalleryMedia>>,
        val copies: Map<String, String>, val job: kotlinx.coroutines.Job)
    private companion object {
        val scanLock=Any()
        @Volatile var importScan: ImportScan?=null
        val importsMutex=Mutex()
        val describeScope=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.IO)
        const val IMPORT_META="importMeta:"
        const val LEGACY_MEDIA_VOLUMES="mediaVolumes"
        const val MEDIA_VOLUMES="mediaVolumesSeen"
        const val VOLUME_MEMORY_MS=180L*24*60*60*1000
        private const val VOLUME_REFRESH_MS=24L*60*60*1000
        const val MISSING_GRACE_MS=30L*24*60*60*1000
        const val MISSING_CHECKS=3
        // Größere Seiten sparen Abfragen bei großen Bibliotheken; ein Cursor-Fenster fasst sie noch ganz
        const val PAGE=2000
        const val IMPORT_DESCRIBE_TIMEOUT_MS=3000L
    }
}
