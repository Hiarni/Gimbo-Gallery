package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class VaultItem(val id:String,val media:GalleryMedia,val bytes:Long,val mime:String="image/jpeg",val sha256:String="")
data class VaultVerification(val verified:List<GalleryMedia>,val changed:Int,val damaged:Int) {val kept get()=changed+damaged}

class VaultRepository(context:Context) {
    private val context=context.applicationContext
    private val directory=File(context.filesDir,"gimbo-vault").apply {mkdirs()}
    private fun wrappingKey():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        (store.getKey(ALIAS,null) as? SecretKey)?.let {return it}
        val builder=KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(false)
        if(Build.VERSION.SDK_INT>=30) builder.setUserAuthenticationParameters(30,KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
        // Android 10 kennt setUserAuthenticationParameters nicht; der alte Aufruf erlaubt dort ebenfalls Biometrie und Gerätesperre für 30 s
        else @Suppress("DEPRECATION") builder.setUserAuthenticationValidityDurationSeconds(30)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {init(builder.build())}.generateKey()
    }
    private fun hasVaultData()=directory.listFiles().orEmpty().any {it.extension in listOf("media","meta") || it.name.startsWith("pending")}
    internal fun unlock():ByteArray {
        val envelope=AtomicFile(File(directory,"key"))
        val sealed=envelope.baseFile.exists() || File(envelope.baseFile.path+".bak").exists()
        val alias=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}.containsAlias(ALIAS)
        if(keyLost(sealed,alias,hasVaultData())) invalidated()
        val key=wrappingKey()
        if(sealed) {
            val bytes=envelope.openRead().use {it.readBytes()};if(bytes.size !in 29..128) invalidated()
            val cipher=try {Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(0,12)))}}
                catch(e:android.security.keystore.KeyPermanentlyInvalidatedException) {invalidated()}
            val master=try {cipher.apply {updateAAD(AAD)}.doFinal(bytes.copyOfRange(12,bytes.size))} catch(e:javax.crypto.AEADBadTagException) {invalidated()}
            if(master.size!=32) {master.fill(0);invalidated()}
            return master
        }
        val master=ByteArray(32).also {SecureRandom().nextBytes(it)}
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key);updateAAD(AAD)}
        var stream:java.io.FileOutputStream?=null
        try {stream=envelope.startWrite();stream.write(cipher.iv+cipher.doFinal(master));envelope.finishWrite(stream)}
        catch(e:Throwable) {master.fill(0);stream?.let(envelope::failWrite);throw e}
        return master
    }
    internal fun cipher(key:ByteArray,mode:Int,id:String,iv:ByteArray?=null)=Cipher.getInstance("AES/GCM/NoPadding").apply {
        if(iv==null) init(mode,SecretKeySpec(key,"AES")) else init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,iv))
        updateAAD("Gimbo-vault:$id".toByteArray(Charsets.UTF_8))
    }
    internal fun seal(key:ByteArray,name:String,json:JSONObject) {
        val file=AtomicFile(File(directory,name));val encryption=cipher(key,Cipher.ENCRYPT_MODE,name)
        var stream:java.io.FileOutputStream?=null
        try {stream=file.startWrite();stream.write(encryption.iv+encryption.doFinal(json.toString().toByteArray(Charsets.UTF_8)));file.finishWrite(stream)}
        catch(e:Throwable) {stream?.let(file::failWrite);throw e}
    }
    internal fun unseal(key:ByteArray,name:String):JSONObject {
        val file=AtomicFile(File(directory,name));val bytes=file.openRead().use {it.readBytes()};require(bytes.size>=28)
        return JSONObject(cipher(key,Cipher.DECRYPT_MODE,name,bytes.copyOfRange(0,12)).doFinal(bytes.copyOfRange(12,bytes.size)).toString(Charsets.UTF_8))
    }
    internal fun pending(key:ByteArray):JSONObject? = if(File(directory,"pending").exists() || File(directory,"pending.bak").exists()) unseal(key,"pending") else null
    internal fun clearPending() {AtomicFile(File(directory,"pending")).delete()}
    internal fun items(key:ByteArray):List<VaultItem> = scan(key).first
    internal fun scan(key:ByteArray):Pair<List<VaultItem>,Int> {
        val files=directory.listFiles().orEmpty().filter {it.extension=="meta"}
        val items=files.mapNotNull {file->runCatching {
            val json=unseal(key,file.name)
            VaultItem(file.nameWithoutExtension,RecipeJson.readMedia(json.getJSONObject("media")),json.getLong("bytes"),json.optString("mime",if(RecipeJson.readMedia(json.getJSONObject("media")).isVideo) "video/mp4" else "image/jpeg"),json.optString("sha256"))
        }.getOrNull()}
        return items.sortedByDescending {it.media.timestamp} to files.size-items.size
    }
    internal fun removeOrphans() {
        val sealed=directory.listFiles().orEmpty().filter {it.extension=="meta"}.map {it.nameWithoutExtension}.toSet()
        directory.listFiles().orEmpty().filter {(it.extension=="media" || it.extension=="part") && it.nameWithoutExtension !in sealed}.forEach {it.delete()}
    }
    internal suspend fun import(key:ByteArray,id:String,media:GalleryMedia):VaultItem = withContext(Dispatchers.IO) {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        if(File(directory,"$id.meta").isFile) {
            val json=unseal(key,"$id.meta");return@withContext VaultItem(id,RecipeJson.readMedia(json.getJSONObject("media")),json.getLong("bytes"),json.optString("mime",if(RecipeJson.readMedia(json.getJSONObject("media")).isVideo) "video/mp4" else "image/jpeg"),json.optString("sha256"))
        }
        val target=File(directory,"$id.media");val temporary=File(directory,"$id.part")
        val mediaKey=mediaKey(key,id)
        val prefix=ByteArray(8).also {SecureRandom().nextBytes(it)}
        var size=0L
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        try {
            OriginalStreams.open(context,media.uri,strict=true,denied=de.luma.gallery.R.string.vault_location_required).use {input->temporary.outputStream().use {raw->
                val output=java.io.DataOutputStream(raw)
                output.writeInt(MAGIC);output.write(prefix);val buffer=ByteArray(65536);var index=0
                while(true) {
                    ensureActive();val count=input.read(buffer);if(count<0) break;if(count==0) continue
                    size+=count;digest.update(buffer,0,count)
                    val encrypted=cipher(mediaKey,Cipher.ENCRYPT_MODE,"$id:$index",nonce(prefix,index)).doFinal(buffer,0,count)
                    output.writeInt(encrypted.size);output.write(encrypted);index++
                }
                val end=cipher(mediaKey,Cipher.ENCRYPT_MODE,"$id:$index:end",nonce(prefix,index)).doFinal()
                output.writeInt(end.size);output.write(end);output.flush();raw.fd.sync()
            }}
            require(size>0 && temporary.renameTo(target))
            val mime=context.contentResolver.getType(media.uri) ?: if(media.isVideo) "video/mp4" else "image/jpeg"
            val hash=hex(digest.digest())
            seal(key,"$id.meta",JSONObject().put("media",RecipeJson.media(media)).put("bytes",size).put("mime",mime).put("sha256",hash))
            VaultItem(id,media,size,mime,hash)
        } catch(e:Throwable) {if(!File(directory,"$id.meta").isFile) target.delete();throw e}
        finally {mediaKey.fill(0);temporary.delete()}
    }
    internal suspend fun decrypt(key:ByteArray,item:VaultItem,target:File,check:()->Unit={})=withContext(Dispatchers.IO) {
        require(item.id.matches(Regex("[a-f0-9-]{36}")))
        try {
            dataSource(key,item,check).use {source->target.outputStream().use {output->
                val buffer=ByteArray(65536);var position=0L
                while(position<source.size) {ensureActive();check();val count=source.readAt(position,buffer,0,buffer.size);require(count>0);output.write(buffer,0,count);position+=count}
            }}
            require(target.length()==item.bytes);check()
        } catch(e:Throwable) {target.delete();throw e}
    }
    internal suspend fun restore(key:ByteArray,item:VaultItem):Uri=withContext(Dispatchers.IO) {
        // Einträge aus 2.1.0 ohne Endung tragen keinen Bildtyp: am Dateianfang erkennen statt pauschal JPEG
        val mime=if(item.mime.startsWith("image/") || item.media.isVideo) restoreMime(item.mime,item.media.isVideo)
            else sniffImage(ByteArray(16).also {head->dataSource(key,item).use {it.readAt(0,head,0,head.size)}})
        val extension=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if(item.media.isVideo) "mp4" else "jpg"
        val stem=item.media.name.substringBeforeLast('.').take(120)
        val name="${stem}_Gimbo-Galerie_${item.id}.$extension"
        val gallery=GalleryRepository(context)
        for(candidate in listOf(name,"${stem}_Gimbo_${item.id}.$extension")) gallery.exportExists(item.media.isVideo,candidate)?.let {return@withContext it}
        val collection=if(item.media.isVideo) android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI else android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val target=requireNotNull(context.contentResolver.insert(collection,android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,name);put(android.provider.MediaStore.MediaColumns.MIME_TYPE,mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,if(item.media.isVideo) "Movies/Gimbo Galerie" else "Pictures/Gimbo Galerie")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING,1)
        }))
        var success=false
        try {
            dataSource(key,item).use {source->context.contentResolver.openOutputStream(target)?.use {output->
                var position=0L;val buffer=ByteArray(65536)
                while(position<source.size) {ensureActive();val count=source.readAt(position,buffer,0,buffer.size);require(count>0);output.write(buffer,0,count);position+=count}
            } ?: error("Destination unavailable")}
            ensureActive()
            require(context.contentResolver.update(target,android.content.ContentValues().apply {put(android.provider.MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
            success=true;target
        } finally {if(!success) withContext(NonCancellable) {runCatching {context.contentResolver.delete(target,null,null)}}}
    }
    private fun mediaKey(key:ByteArray,id:String)=javax.crypto.Mac.getInstance("HmacSHA256").apply {init(SecretKeySpec(key,"HmacSHA256"))}.doFinal("Gimbo-vault-media:$id".toByteArray(Charsets.UTF_8))
    internal fun dataSource(key:ByteArray,item:VaultItem,check:()->Unit={})=VaultDataSource(this,mediaKey(key,item.id),item,File(directory,"${item.id}.media"),check)
    private suspend fun originalHash(media:GalleryMedia):String? = try {
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        OriginalStreams.open(context,media.uri,strict=true,denied=de.luma.gallery.R.string.vault_location_required).use {input->val buffer=ByteArray(65536);while(true) {currentCoroutineContext().ensureActive();val count=input.read(buffer);if(count<0) break;digest.update(buffer,0,count)}}
        hex(digest.digest())
    // Fehlende Standort-Freigabe heißt nicht "Original geändert": sonst gälten alle als verändert
    } catch(e:CancellationException) {throw e} catch(e:Exception) {if(e is de.luma.gallery.localization.ResourceFailure) throw e;null}
    private suspend fun copyMatches(key:ByteArray,item:VaultItem,check:()->Unit):Boolean = try {
        val digest=java.security.MessageDigest.getInstance("SHA-256");var position=0L
        dataSource(key,item,check).use {source->
            val buffer=ByteArray(65536)
            while(position<source.size) {currentCoroutineContext().ensureActive();val count=source.readAt(position,buffer,0,buffer.size);require(count>0);digest.update(buffer,0,count);position+=count}
        }
        position==item.bytes && hex(digest.digest())==item.sha256
    } catch(e:CancellationException) {throw e} catch(_:Exception) {check();false}
    internal suspend fun verifyOriginals(key:ByteArray,items:List<VaultItem>,check:()->Unit={},onProgress:(Int,Int)->Unit={_,_->}):VaultVerification = withContext(Dispatchers.IO) {
        val guard={try {check()} catch(e:CancellationException) {throw e} catch(_:Exception) {de.luma.gallery.localization.messageError(de.luma.gallery.R.string.vault_verify_locked)}}
        guard();val known=this@VaultRepository.items(key).associateBy {it.id}
        val verified=ArrayList<GalleryMedia>();var changed=0;var damaged=0
        onProgress(0,items.size)
        items.forEachIndexed {index,item->
            ensureActive();guard();val saved=known[item.id]
            when {
                saved==null || !saved.sha256.matches(Regex("[a-f0-9]{64}"))->damaged++
                originalHash(saved.media)!=saved.sha256->changed++
                !copyMatches(key,saved,guard)->damaged++
                else->verified+=saved.media
            }
            onProgress(index+1,items.size)
        }
        guard();VaultVerification(verified,changed,damaged)
    }
    internal fun removeId(id:String) {require(id.matches(Regex("[a-f0-9-]{36}")));AtomicFile(File(directory,"$id.meta")).delete();val media=File(directory,"$id.media");require(!media.exists() || media.delete())}
    internal fun reset() {
        val files=directory.listFiles().orEmpty().sortedBy {resetOrder(it.name)}
        files.forEach {check(!it.exists() || it.deleteRecursively())}
        KeyStore.getInstance("AndroidKeyStore").apply {load(null)}.deleteEntry(ALIAS)
        clearPreviews()
    }
    internal fun clearPreviews() {File(context.cacheDir,"gimbo-vault-preview").deleteRecursively()}
    companion object {
        internal const val MAGIC=0x474D4231
        internal fun nonce(prefix:ByteArray,index:Int)=java.nio.ByteBuffer.allocate(12).put(prefix).putInt(index).array()
        internal fun hex(bytes:ByteArray)=bytes.joinToString("") {"%02x".format(it.toInt() and 255)}
        // Ältere Einträge ohne Dateiendung tragen application/octet-stream, das MediaStore für Bilder/Videos ablehnt
        internal fun sniffImage(head:ByteArray):String {
            val text=String(head,Charsets.ISO_8859_1)
            return when {
                text.startsWith("GIF8") -> "image/gif"
                text.startsWith("\u0089PNG") -> "image/png"
                text.startsWith("RIFF") && text.substring(8,12)=="WEBP" -> "image/webp"
                text.substring(4,8)=="ftyp" && text.substring(8,12) in listOf("heic","heix","mif1","msf1") -> "image/heic"
                else -> "image/jpeg"
            }
        }
        internal fun restoreMime(mime:String,video:Boolean)=if(mime.startsWith("image/") || mime.startsWith("video/")) mime else if(video) "video/mp4" else "image/jpeg"
        internal fun keyLost(envelope:Boolean,alias:Boolean,data:Boolean)=(envelope && !alias) || (!envelope && data)
        internal fun resetOrder(name:String)=when {name.endsWith(".meta") || name.endsWith(".meta.bak") || name.startsWith("pending")->0;name=="key" || name=="key.bak"->2;else->1}
        private fun invalidated():Nothing=de.luma.gallery.localization.messageError(de.luma.gallery.R.string.vault_key_invalidated)
        private const val ALIAS="gimbo-vault-wrap-v1";private val AAD="Gimbo-vault-master-v1".toByteArray(Charsets.UTF_8)}
}
