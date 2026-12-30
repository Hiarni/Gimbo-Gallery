package de.luma.gallery.data

import android.app.Application
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
class VaultRepositoryTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var source:File
    private lateinit var key:ByteArray
    private lateinit var repository:VaultRepository
    private val directory get()=File(context.filesDir,"gimbo-vault")
    @Before fun setup() {
        directory.deleteRecursively();repository=VaultRepository(context)
        key=ByteArray(32).also {SecureRandom().nextBytes(it)}
        source=File(context.cacheDir,"private-name-test.bin").apply {writeBytes(ByteArray(240123) {(it*31).toByte()})}
    }
    @After fun cleanup() {key.fill(0);source.delete();directory.deleteRecursively();File(context.cacheDir,"decrypted-test").delete()}
    private suspend fun secure()=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("original",TestPlatform.fileUri(source),source.name,"Private album",1714000000000L,size=source.length()))
    @Test fun encryptedMediaAndMetadataDoNotExposeNamesAndRandomAccessIsExact():Unit=runBlocking {
        val item=secure();val original=source.readBytes()
        assertEquals(listOf(item),repository.items(key));assertTrue(source.isFile)
        assertEquals(DuplicateScanner.hash(context,item.media).first,item.sha256)
        directory.listFiles()!!.forEach {assertFalse(it.readBytes().toString(Charsets.ISO_8859_1).contains(source.name))}
        repository.dataSource(key,item).use {data->
            assertEquals(original.size.toLong(),data.size)
            listOf(0L,65500L,196700L,100L).forEach {offset->
                val buffer=ByteArray(10000);val size=data.readAt(offset,buffer,0,buffer.size)
                assertArrayEquals(original.copyOfRange(offset.toInt(),offset.toInt()+size),buffer.copyOf(size))
            }
        }
        assertArrayEquals(original,plain(key,item))
    }
    // Ganzer Klartext über denselben Weg wie Ansicht und Wiederherstellen
    private fun plain(key:ByteArray,item:VaultItem)=repository.dataSource(key,item).use {data->
        val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(65536);var position=0L
        while(position<data.size) {val count=data.readAt(position,buffer,0,buffer.size);require(count>0);out.write(buffer,0,count);position+=count}
        out.toByteArray()
    }
    @Test fun tamperingOrWrongKeysCannotProduceAUsablePlaintextFile():Unit=runBlocking {
        val item=secure()
        assertTrue(runCatching {plain(ByteArray(32),item)}.isFailure)
        RandomAccessFile(File(directory,"${item.id}.media"),"rw").use {file->file.seek(42);val value=file.read();file.seek(42);file.write(value xor 1)}
        assertTrue(runCatching {plain(key,item)}.isFailure);assertTrue(source.exists())
    }
    @Test fun truncatedOrReorderedEncryptedChunksAreRejected():Unit=runBlocking {
        val item=secure();val encrypted=File(directory,"${item.id}.media");val original=encrypted.readBytes()
        encrypted.writeBytes(original.copyOf(original.size-1))
        assertTrue(runCatching {repository.dataSource(key,item).close()}.isFailure)
        encrypted.writeBytes(original)
        RandomAccessFile(encrypted,"rw").use {file->
            file.seek(12);val length=file.readInt();val first=ByteArray(length);file.readFully(first)
            val secondStart=file.filePointer;val secondLength=file.readInt();assertEquals(length,secondLength)
            val second=ByteArray(length);file.readFully(second);file.seek(16);file.write(second);file.seek(secondStart+4);file.write(first)
        }
        repository.dataSource(key,item).use {data->assertTrue(runCatching {data.readAt(0,ByteArray(10),0,10)}.isFailure)}
    }
    @Test fun aLockedSessionStopsFurtherReadsAndEncryptedRequestsRemainPrivate():Unit=runBlocking {
        val item=secure();var unlocked=true
        repository.dataSource(key,item) {check(unlocked)}.use {data->unlocked=false;assertTrue(runCatching {data.readAt(0,ByteArray(10),0,10)}.isFailure)}
        val request=JSONObject().put("name",source.name).put("done",1)
        repository.seal(key,"pending",request)
        assertFalse(File(directory,"pending").readText(Charsets.ISO_8859_1).contains(source.name))
        assertEquals(request.toString(),repository.pending(key)!!.toString())
    }
    @Test fun interruptedImportsReuseTheirPlannedItemWithoutDuplicatingOrRemovingTheSource():Unit=runBlocking {
        val item=secure();val again=repository.import(key,item.id,item.media)
        assertEquals(item,again);assertEquals(1,repository.items(key).size);assertTrue(source.isFile)
    }
    @Test fun sourceRemovalVerificationRejectsEditedOrMissingOriginals():Unit=runBlocking {
        val item=secure()
        assertEquals(VaultVerification(listOf(item.media),0,0),repository.verifyOriginals(key,listOf(item)))
        source.appendBytes(byteArrayOf(42))
        assertEquals(VaultVerification(emptyList(),1,0),repository.verifyOriginals(key,listOf(item)))
        assertEquals(1,repository.items(key).size)
        source.delete()
        assertEquals(VaultVerification(emptyList(),1,0),repository.verifyOriginals(key,listOf(item)))
    }
    @Test fun verificationChecksEachItemSeparatelyAndReportsProgress():Unit=runBlocking {
        val good=secure();val other=File(context.cacheDir,"second-test.bin").apply {writeBytes(ByteArray(5000) {it.toByte()})}
        val third=File(context.cacheDir,"third-test.bin").apply {writeBytes(ByteArray(9000) {(it*7).toByte()})}
        try {
            val changed=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("second",TestPlatform.fileUri(other),other.name,"Private album",1,size=other.length()))
            val damaged=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("third",TestPlatform.fileUri(third),third.name,"Private album",1,size=third.length()));RandomAccessFile(File(directory,"${damaged.id}.media"),"rw").use {file->file.seek(42);val value=file.read();file.seek(42);file.write(value xor 1)}
            other.appendBytes(byteArrayOf(1))
            val progress=ArrayList<Pair<Int,Int>>()
            val unknown=good.copy(id=UUID.randomUUID().toString(),media=good.media.copy(uri=android.net.Uri.parse("content://gimbo.test.unknown/1")))
            val result=repository.verifyOriginals(key,listOf(good,changed,damaged,unknown),onProgress={done,total->progress+=done to total})
            assertEquals(listOf(good.media),result.verified);assertEquals(1,result.changed);assertEquals(2,result.damaged);assertEquals(3,result.kept)
            assertEquals((0..4).map {it to 4},progress)
        } finally {other.delete();third.delete()}
    }
    // Dasselbe Album zweimal gesichert: das Original steht einmal zur Löschung, eine unbeschädigte Kopie reicht
    @Test fun anOriginalStoredTwiceIsVerifiedOnceAndNeedsOneGoodCopy():Unit=runBlocking {
        val broken=secure();val good=secure();val progress=ArrayList<Pair<Int,Int>>()
        RandomAccessFile(File(directory,"${broken.id}.media"),"rw").use {file->file.seek(42);val value=file.read();file.seek(42);file.write(value xor 1)}
        assertEquals(VaultVerification(listOf(good.media),0,0),repository.verifyOriginals(key,listOf(broken,good),onProgress={done,total->progress+=done to total}))
        assertEquals(listOf(0 to 1,1 to 1),progress)
        assertEquals(VaultVerification(emptyList(),0,1),repository.verifyOriginals(key,listOf(broken)))
    }
    // Zurückgeholte Datei inzwischen überschrieben: noch einmal zurückholen legt das Original daneben, statt Erfolg zu melden
    @Test fun restoringAgainAfterTheFileWasOverwrittenBringsTheOriginalBack():Unit=runBlocking {
        val gallery=RestoredFiles();gallery.attachInfo(context,android.content.pm.ProviderInfo().apply {authority="media";exported=true;grantUriPermissions=true})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",gallery)
        try {
            val item=secure();val original=source.readBytes()
            val first=repository.restore(key,item);assertArrayEquals(original,gallery.files.getValue(1).readBytes())
            assertEquals("1",first.lastPathSegment);assertEquals("1",repository.restore(key,item).lastPathSegment);assertEquals(1,gallery.files.size)
            // Ohne Aufnahmezeit in der Datei bleibt das alte Datum gemerkt, sonst stünde sie unter heute
            assertEquals(item.media.timestamp,MovedDates(context).all().getValue(first.toString()).first)
            gallery.files.getValue(1).writeBytes(byteArrayOf(1,2,3))
            assertEquals("2",repository.restore(key,item).lastPathSegment)
            assertArrayEquals(original,gallery.files.getValue(2).readBytes());assertEquals(3,gallery.files.getValue(1).length().toInt())
            // Der Ersatz wird wiedergefunden, statt bei jedem Zurückholen eine weitere Kopie anzulegen
            assertEquals("2",repository.restore(key,item).lastPathSegment);assertEquals(2,gallery.files.size)
        } finally {gallery.files.values.forEach {it.delete()}}
    }
    class RestoredFiles:android.content.ContentProvider() {
        val files=linkedMapOf<Int,File>();private val names=mutableMapOf<Int,String>()
        private fun id(uri:android.net.Uri)=uri.lastPathSegment!!.toInt()
        override fun onCreate()=true
        override fun getType(uri:android.net.Uri)="image/jpeg"
        override fun insert(uri:android.net.Uri,values:android.content.ContentValues?):android.net.Uri {
            val id=files.size+1;files[id]=File.createTempFile("restored-test-",".bin",context!!.cacheDir);names[id]=values!!.getAsString("_display_name")
            return android.content.ContentUris.withAppendedId(uri,id.toLong())
        }
        override fun query(uri:android.net.Uri,projection:Array<out String>?,args:android.os.Bundle?,signal:android.os.CancellationSignal?):android.database.Cursor {
            val wanted=args?.getStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS)?.first()
            return android.database.MatrixCursor(projection!!).apply {names.filterValues {it==wanted}.keys.forEach {addRow(arrayOf(it,0))}}
        }
        override fun query(uri:android.net.Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):android.database.Cursor =
            android.database.MatrixCursor(projection!!).apply {names.filterValues {it==args?.first()}.keys.forEach {addRow(arrayOf(it,0))}}
        override fun update(uri:android.net.Uri,values:android.content.ContentValues?,selection:String?,args:Array<out String>?)=1
        override fun delete(uri:android.net.Uri,selection:String?,args:Array<out String>?)=1
        override fun openFile(uri:android.net.Uri,mode:String):android.os.ParcelFileDescriptor=android.os.ParcelFileDescriptor.open(files.getValue(id(uri)),android.os.ParcelFileDescriptor.parseMode(mode))
    }
    @Test fun missingLocationAccessDuringVerificationIsReportedInsteadOfCountingOriginalsAsChanged():Unit=runBlocking {
        val originals=GalleryOperationsTest.OriginalProvider()
        originals.attachInfo(context,android.content.pm.ProviderInfo().apply {authority="media";exported=true;grantUriPermissions=true})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",originals);originals.add(1,source.readBytes())
        try {
            val shadow=org.robolectric.Shadows.shadowOf(context);shadow.grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
            val item=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("1",GalleryOperationsTest.OriginalProvider.uri(1),source.name,"Private album",0,size=source.length()))
            assertEquals(VaultVerification(listOf(item.media),0,0),repository.verifyOriginals(key,listOf(item)))
            shadow.denyPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
            val failure=runCatching {repository.verifyOriginals(key,listOf(item))}.exceptionOrNull()
            assertEquals(de.luma.gallery.R.string.vault_location_required,(failure as de.luma.gallery.localization.ResourceFailure).messageRes)
        } finally {originals.files.values.forEach {it.delete()}}
    }
    @Test fun aLockDuringVerificationIsReportedAsLockedNotAsChanged():Unit=runBlocking {
        val item=secure()
        val failure=runCatching {repository.verifyOriginals(key,listOf(item),check={error("locked")})}.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.vault_verify_locked,(failure as de.luma.gallery.localization.ResourceFailure).messageRes)
    }
    @Test fun damagedMetadataIsSkippedAndOrphanedCopiesAreRemoved():Unit=runBlocking {
        val item=secure();val broken=secure()
        File(directory,"${broken.id}.meta").writeBytes(ByteArray(40))
        val (items,failed)=repository.scan(key)
        assertEquals(listOf(item),items);assertEquals(1,failed)
        File(directory,"${broken.id}.meta").delete();File(directory,"orphan.part").writeBytes(ByteArray(3))
        repository.removeOrphans()
        assertFalse(File(directory,"${broken.id}.media").exists());assertFalse(File(directory,"orphan.part").exists())
        assertTrue(File(directory,"${item.id}.media").exists());assertEquals(listOf(item),repository.items(key))
    }
    @Test fun aFailedImportLeavesNoInvisibleCopyBehind():Unit=runBlocking {
        val id=UUID.randomUUID().toString()
        assertTrue(runCatching {repository.import(key,id,GalleryMedia("gone",TestPlatform.fileUri(File(context.cacheDir,"missing.bin")),"missing.bin","Private album",0))}.isFailure)
        assertFalse(File(directory,"$id.media").exists());assertFalse(File(directory,"$id.part").exists())
    }
    @Test fun aLostKeystoreKeyIsReportedAsInvalidatedAndResetDeletesTheKeyEnvelopeLast() {
        assertFalse(VaultRepository.keyLost(envelope=false,alias=false,data=false))
        assertFalse(VaultRepository.keyLost(envelope=false,alias=true,data=false))
        assertFalse(VaultRepository.keyLost(envelope=true,alias=true,data=true))
        assertTrue(VaultRepository.keyLost(envelope=true,alias=false,data=false))
        assertTrue(VaultRepository.keyLost(envelope=true,alias=false,data=true))
        assertTrue(VaultRepository.keyLost(envelope=false,alias=true,data=true))
        val order=listOf("key","a.media","pending","key.bak","a.meta","b.part","pending.bak").sortedBy {VaultRepository.resetOrder(it)}
        assertEquals(setOf("a.meta","pending","pending.bak"),order.take(3).toSet());assertEquals(setOf("key","key.bak"),order.takeLast(2).toSet())
    }

    @Test fun itemsWithoutUsableMimeAreRestoredAsPhotoOrVideo() {
        assertEquals("image/gif",VaultRepository.sniffImage("GIF89a\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("image/png",VaultRepository.sniffImage(byteArrayOf(0x89.toByte(),0x50,0x4E,0x47,13,10,26,10,0,0,0,0,0,0,0,0)))
        assertEquals("image/jpeg",VaultRepository.sniffImage(ByteArray(16)))
        assertEquals("image/png",VaultRepository.restoreMime("image/png",false))
        assertEquals("image/jpeg",VaultRepository.restoreMime("application/octet-stream",false))
        assertEquals("video/mp4",VaultRepository.restoreMime("application/octet-stream",true))
        org.robolectric.Shadows.shadowOf(android.webkit.MimeTypeMap.getSingleton()).apply {
            addExtensionMimeTypeMapping("png","image/png");addExtensionMimeTypeMapping("jpg","image/jpeg");addExtensionMimeTypeMapping("mp4","video/mp4")
        }
        assertEquals("photo.png",VaultInbox.withExtension("photo.png","image/png"))
        assertEquals("shared.jpg",VaultInbox.withExtension("shared","image/jpeg"))
        assertEquals("clip.mp4",VaultInbox.withExtension("clip","video/mp4"))
    }

    @Test fun retriedVaultDeletionIsIdempotentAndKeepsPublicOriginals():Unit=runBlocking {
        val item=secure();repository.removeId(item.id);repository.removeId(item.id)
        assertTrue(repository.items(key).isEmpty());assertTrue(source.isFile)
    }

}
