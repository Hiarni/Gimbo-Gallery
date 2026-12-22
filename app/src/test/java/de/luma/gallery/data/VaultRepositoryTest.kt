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
    private suspend fun secure()=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("original",TestPlatform.fileUri(source),source.name,"Private album",0,size=source.length()))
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
        try {
            val changed=repository.import(key,UUID.randomUUID().toString(),GalleryMedia("second",TestPlatform.fileUri(other),other.name,"Private album",1,size=other.length()))
            val damaged=secure();RandomAccessFile(File(directory,"${damaged.id}.media"),"rw").use {file->file.seek(42);val value=file.read();file.seek(42);file.write(value xor 1)}
            other.appendBytes(byteArrayOf(1))
            val progress=ArrayList<Pair<Int,Int>>()
            val result=repository.verifyOriginals(key,listOf(good,changed,damaged,good.copy(id=UUID.randomUUID().toString())),onProgress={done,total->progress+=done to total})
            assertEquals(listOf(good.media),result.verified);assertEquals(1,result.changed);assertEquals(2,result.damaged);assertEquals(3,result.kept)
            assertEquals((0..4).map {it to 4},progress)
        } finally {other.delete()}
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
