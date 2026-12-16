package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import de.luma.gallery.model.GalleryMedia
import java.io.File
import java.util.UUID

// Eingang für "In den Tresor teilen": private Kopien, die der Tresor danach verschlüsselt übernimmt
object VaultInbox {
    private const val LIMIT=4L*1024*1024*1024
    /** Unverschlüsselte Kopie entfernen, sobald sie im Tresor liegt. */
    fun discard(context:Context,uri:Uri) {
        if(uri.authority=="${context.packageName}.project-sources" && uri.pathSegments.firstOrNull()=="vault_inbox")
            uri.lastPathSegment?.let {File(File(context.cacheDir,"vault-inbox"),File(it).name).delete()}
    }
    fun receive(context:Context,uris:List<Uri>):List<GalleryMedia> {
        val folder=File(context.cacheDir,"vault-inbox").apply {mkdirs()}
        // Reste älter als eine Woche aufräumen, aber nie, solange ein Tresor-Auftrag noch auf sie zeigen kann
        if(!VaultController.state.value.pending && !VaultController.state.value.running)
            folder.listFiles()?.filter {System.currentTimeMillis()-it.lastModified()>7*86_400_000L}?.forEach {it.delete()}
        return uris.mapNotNull {uri->
            val mime=context.contentResolver.getType(uri) ?: return@mapNotNull null
            if(!mime.startsWith("image/") && !mime.startsWith("video/")) return@mapNotNull null
            val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {if(it.moveToFirst()) it.getString(0) else null}
                ?.replace(Regex("[^A-Za-z0-9._ -]"),"_")?.takeIf {it.isNotBlank()} ?: "shared"
            val file=File(folder,"${UUID.randomUUID()}-$name")
            val declared=context.contentResolver.query(uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use {if(it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null}
            require(declared==null || declared<=LIMIT)
            context.contentResolver.openInputStream(uri)!!.use {input->file.outputStream().use {output->
                val buffer=ByteArray(65536);var total=0L
                while(true) {val count=input.read(buffer);if(count<0) break;total+=count;if(total>LIMIT) {file.delete();throw IllegalArgumentException("too large")};output.write(buffer,0,count)}
            }}
            GalleryMedia("vault-inbox:${file.name}",FileProvider.getUriForFile(context,"${context.packageName}.project-sources",file),name,"",
                System.currentTimeMillis(),isVideo=mime.startsWith("video/"),size=file.length(),isImported=true)
        }
    }
}
