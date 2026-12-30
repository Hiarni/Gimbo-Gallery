package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import de.luma.gallery.model.GalleryMedia
import org.json.JSONObject
import java.io.File
import java.util.UUID

// Eingang für "In den Tresor teilen": private Kopien, die der Tresor danach verschlüsselt übernimmt
object VaultInbox {
    private const val LIMIT=4L*1024*1024*1024
    fun discard(context:Context,uri:Uri) {file(context,uri)?.let(::drop)}
    internal fun drop(file:File) {file.delete();current-=file.name}
    internal fun file(context:Context,uri:Uri):File?=if(uri.authority=="${context.packageName}.project-sources" && uri.pathSegments.firstOrNull()=="vault_inbox")
        uri.lastPathSegment?.let {File(folder(context),File(it).name)} else null
    internal fun pending(context:Context)=File(context.filesDir,"gimbo-vault").let {File(it,"pending").exists() || File(it,"pending.bak").exists()}
    // Kopien, auf die der entschlüsselte Tresor-Auftrag als Quelle zeigt
    internal fun referenced(context:Context,task:JSONObject?):Set<File> {
        val media=task?.optJSONArray("media") ?: return emptySet()
        return (0 until media.length()).mapNotNullTo(HashSet()) {i->media.optJSONObject(i)?.optJSONObject("source")?.let {runCatching {RecipeJson.readMedia(it)}.getOrNull()}?.let {file(context,it.uri)}}
    }
    // Kopien dieses Prozesses: nur sie kann die Tresor-Ansicht noch zeigen, die Auswahl überlebt kein Prozessende
    private val current=java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    // Unverschlüsselte Reste früherer Läufe löschen, außer denen des offenen Auftrags
    internal fun prune(context:Context,keep:Set<File>,before:Long=Long.MAX_VALUE) {
        folder(context).listFiles()?.filter {it !in keep && it.name !in current && it.lastModified()<before}?.forEach {it.delete()}
    }
    /** Auch beim App-Start. Ohne Schlüssel ist ein offener Auftrag nicht lesbar, dann räumt erst das Entsperren auf. */
    internal fun cleanup(context:Context,before:Long=Long.MAX_VALUE) {if(!pending(context)) prune(context,emptySet(),before)}
    // filesDir statt cacheDir: das System darf den Cache leeren, während ein pausierter Import die Kopien noch braucht
    internal fun folder(context:Context)=File(context.filesDir,"vault-inbox").also {dir->
        // Kopien aus 2.1.0 lagen im Cache; gleicher Pfadname im Provider, darum passen gespeicherte Verweise nach dem Verschieben wieder
        File(context.cacheDir,"vault-inbox").listFiles()?.forEach {dir.mkdirs();it.renameTo(File(dir,it.name))}
    }
    // Manche Apps teilen Dateien, deren Anbieter keinen Typ nennt; dann gilt der Typ der Freigabe selbst.
    // Nur für content://: ein file://-Pfad könnte auf eigene private Dateien zeigen, die die Galerie mit ihren Rechten lesen würde
    // Eigener Anbieter: nur zum Teilen bereitgestellte Kopien. Andere Apps könnten sonst Projektquellen und Tresor-Eingang der Galerie nennen.
    // Android lässt vor dem Namen noch eine Nutzernummer zu („0@…“)
    internal fun internalFile(context:Context,uri:Uri)=uri.authority.orEmpty().substringAfterLast('@').startsWith("${context.packageName}.") && uri.pathSegments.firstOrNull()!="share"
    internal fun mimeOf(context:Context,uri:Uri,shared:String?):String? {
        if(uri.scheme!=android.content.ContentResolver.SCHEME_CONTENT) return null
        if(internalFile(context,uri)) return null
        return (context.contentResolver.getType(uri) ?: shared)?.takeIf {it.startsWith("image/") || it.startsWith("video/")}
    }
    fun receive(context:Context,uris:List<Uri>,shared:String?=null,check:()->Unit={}):List<GalleryMedia> {
        val folder=folder(context).apply {mkdirs()}
        cleanup(context)
        val created=mutableListOf<File>()
        // Scheitert eine Datei oder bricht der Aufrufer ab, keine unverschlüsselten Reste liegen lassen
        try {return uris.mapNotNull {uri->var current:File?=null;try {
            val mime=mimeOf(context,uri,shared) ?: return@mapNotNull null
            val sanitized=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {if(it.moveToFirst()) it.getString(0) else null}
                ?.replace(Regex("[^A-Za-z0-9._ -]"),"_")?.takeIf {it.isNotBlank()} ?: "shared"
            val name=withExtension(fitName(sanitized),mime)
            val file=File(folder,"${UUID.randomUUID()}-$name").also {VaultInbox.current+=it.name;created+=it;current=it}
            val declared=context.contentResolver.query(uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use {if(it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null}
            require(declared==null || declared<=LIMIT)
            // Ohne Standort-Freigabe käme die Datei ohne Aufnahmeort an, und der fehlte dann auch im Tresor.
            // Nicht strict: eine Freigabe der anderen App gilt nur für genau diese Adresse, der Zusatz für das Original kann daran scheitern
            if(OriginalStreams.eligible(uri) && !OriginalStreams.located(context)) de.luma.gallery.localization.messageError(de.luma.gallery.R.string.vault_location_required)
            OriginalStreams.open(context,uri).use {input->file.outputStream().use {output->
                val buffer=ByteArray(65536);var total=0L
                while(true) {check();val count=input.read(buffer);if(count<0) break;total+=count;require(total<=LIMIT) {"too large"};output.write(buffer,0,count)}
                // Bricht die Verbindung einer Cloud-App ab, endet der Strom oft ohne Fehler: eine halbe Datei gälte als sicher und das Original würde gelöscht.
                // MediaStore ausgenommen: dort weicht die gemeldete Größe bei umgewandelten Dateien ab
                require(total>0 && (declared==null || uri.authority==android.provider.MediaStore.AUTHORITY || total>=declared)) {"truncated"}
            }}
            GalleryMedia("vault-inbox:${file.name}",FileProvider.getUriForFile(context,"${context.packageName}.project-sources",file),name,"",
                System.currentTimeMillis(),isVideo=mime.startsWith("video/"),size=file.length(),isImported=true)
        } catch(e:Exception) {
            // Eine unlesbare oder zu große Datei fehlt nur selbst (der Aufrufer meldet, wie viele); voller Speicher, fehlende Standort-Freigabe oder Abbruch betrifft alle
            if(e is kotlinx.coroutines.CancellationException || e is de.luma.gallery.localization.ResourceFailure || de.luma.gallery.noSpace(e)) throw e
            current?.let {created-=it;drop(it)};null
        }}} catch(e:Throwable) {created.forEach(::drop);throw e}
    }
    // Der Tresor liest den Typ später über die Dateiendung (FileProvider); ohne passende Endung wäre er application/octet-stream
    // Dateisysteme erlauben 255 Byte je Name; mit UUID davor ließe ein sehr langer Name sonst den ganzen Stapel scheitern
    internal fun fitName(name:String,limit:Int=100):String {
        if(name.length<=limit) return name
        val extension=name.substringAfterLast('.',"").takeIf {it.length in 1..10}?.let {".$it"} ?: ""
        return name.dropLast(extension.length).take(limit-extension.length)+extension
    }
    internal fun withExtension(name:String,mime:String):String {
        val map=MimeTypeMap.getSingleton()
        if(map.getMimeTypeFromExtension(name.substringAfterLast('.',"").lowercase())?.substringBefore('/')==mime.substringBefore('/')) return name
        return "$name.${map.getExtensionFromMimeType(mime) ?: if(mime.startsWith("video/")) "mp4" else "jpg"}"
    }
}
