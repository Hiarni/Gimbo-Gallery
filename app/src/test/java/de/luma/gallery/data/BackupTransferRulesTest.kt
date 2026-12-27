package de.luma.gallery.data

import android.content.pm.ProviderInfo
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.WorkInfo
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class BackupTransferRulesTest {
    private val app get()=RuntimeEnvironment.getApplication()
    private lateinit var docs:DocumentToolsTest.TestProvider
    private lateinit var originals:GalleryOperationsTest.OriginalProvider
    private val tree get()=DocumentsContract.buildTreeDocumentUri("luma.test.docs","target")
    private fun doc(id:String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    @Before fun setup() {
        app.getSharedPreferences("luma",0).edit().clear().commit();app.getSharedPreferences("luma-cloud",0).edit().clear().commit()
        val application=app
        docs=DocumentToolsTest.TestProvider();docs.attachInfo(application,ProviderInfo().apply {authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=android.Manifest.permission.MANAGE_DOCUMENTS;writePermission=android.Manifest.permission.MANAGE_DOCUMENTS})
        ShadowContentResolver.registerProviderInternal("luma.test.docs",docs)
        originals=GalleryOperationsTest.OriginalProvider();originals.attachInfo(application,ProviderInfo().apply {authority="media";exported=true;grantUriPermissions=true})
        ShadowContentResolver.registerProviderInternal("media",originals)
        originals.add(1,byteArrayOf(1,2,3));originals.add(2,byteArrayOf(4,5,6))
        SelectionJournal(app).delete();TransferJournal(app).delete()
    }
    @After fun cleanup() {docs.folder.deleteRecursively();(originals.files.values+originals.located.values).forEach {it.delete()};SelectionJournal(app).delete();TransferJournal(app).delete()}
    private fun media(id:Long)=GalleryMedia(GalleryOperationsTest.OriginalProvider.uri(id).toString(),GalleryOperationsTest.OriginalProvider.uri(id),"Photo-$id.jpg","Camera",1000,size=3)
    private fun cloud():CloudBackup {
        app.getSharedPreferences("luma-cloud",0).edit().putString("tree",tree.toString()).putBoolean("mirror",true).commit()
        return CloudBackup(app)
    }

    @Test fun copyNamesKeepExtensionsAndReplaceForbiddenCharacters() {
        val long="a".repeat(300)+".jpeg"
        assertEquals(120,copyName(long).length);assertTrue(copyName(long).endsWith(".jpeg"))
        assertEquals("a_b_c.jpg",copyName("a/b\\c.jpg"));assertEquals("Media",copyName(" .. "))
        val free=DocumentTools.freeName(long,setOf(copyName(long).lowercase()))
        assertTrue(free.endsWith(" (2).jpeg"));assertTrue(free.length<=120)
        assertTrue(runCatching {documentName(long)}.isFailure)
        assertEquals(long,storedName(long))
    }

    @Test fun cloudTreatsOnlyMatchingMetadataAsUnchangedAndUploadsNewItemsFirst() {
        val record=CloudRecord("id","src","target","Photo.jpg","h",10,cloudName="Photo.jpg",modified="m:5")
        val listed=DocumentEntry(Uri.parse("content://x/target"),"Photo.jpg","image/jpeg",0,10)
        assertTrue(cloudUnchanged(record,CloudLocal(10,"m:5"),"Photo.jpg",listed))
        assertTrue(cloudUnchanged(record,CloudLocal(10,"m:5"),"Photo.jpg",listed.copy(size=-1)))
        assertFalse(cloudUnchanged(record,CloudLocal(10,"m:6"),"Photo.jpg",listed))
        assertFalse(cloudUnchanged(record,CloudLocal(11,"m:5"),"Photo.jpg",listed))
        assertFalse(cloudUnchanged(record,CloudLocal(10,"m:5"),"Photo.jpg",listed.copy(size=9)))
        assertFalse(cloudUnchanged(record,CloudLocal(10,"m:5"),"Photo.jpg",listed.copy(name="Renamed.jpg")))
        assertFalse(cloudUnchanged(record.copy(modified=null),CloudLocal(10,null),"Photo.jpg",listed))
        assertFalse(cloudUnchanged(record,CloudLocal(10,"m:5"),"Photo.jpg",null))
        assertEquals(listOf(0,1,2),listOf(cloudPriority(null,false),cloudPriority(record,false),cloudPriority(record,true)))
        val video=GalleryMedia("v",android.net.Uri.parse("content://media/v"),"V.mp4","",0,true,size=4_000_000_000);val photo=video.copy(id="p",isVideo=false,size=3_000_000);val old=photo.copy(id="o",size=10)
        assertEquals(listOf("p","v","o"),cloudOrder(listOf(video to 0,old to 2,photo to 0)).map {it.first.id})
    }

    @Test fun finishedFolderTransferGivesBackOnlyTheTargetFolderAccess() {
        val resolver=RuntimeEnvironment.getApplication().contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val browse=DocumentsContract.buildTreeDocumentUri("luma.test.docs","browse");val target=DocumentsContract.buildTreeDocumentUri("luma.test.docs","target")
        listOf(browse,target).forEach {resolver.takePersistableUriPermission(it,flags)}
        try {
            val source=DocumentsContract.buildDocumentUriUsingTree(browse,"browse/Urlaub").toString()
            // Ziel im selben Baum wie die Quelle: das Recht gehört der Dateiansicht und bleibt
            releaseTransferTarget(RuntimeEnvironment.getApplication(),TransferTask(source,DocumentsContract.buildDocumentUriUsingTree(browse,"browse").toString(),false))
            assertEquals(2,resolver.persistedUriPermissions.size)
            releaseTransferTarget(RuntimeEnvironment.getApplication(),TransferTask(source,DocumentsContract.buildDocumentUriUsingTree(target,"target").toString(),false))
            assertEquals(listOf(browse),resolver.persistedUriPermissions.map {it.uri})
        } finally {resolver.persistedUriPermissions.toList().forEach {resolver.releasePersistableUriPermission(it.uri,flags)}}
    }

    // Verworfene Ordnerübertragung: auch dann geht das Zielrecht zurück, nicht nur nach Erfolg
    @Test fun discardedFolderTransferGivesBackTheTargetFolderAccess()=runBlocking {
        val app=RuntimeEnvironment.getApplication();val resolver=app.contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val browse=DocumentsContract.buildTreeDocumentUri("luma.test.docs","browse");val target=DocumentsContract.buildTreeDocumentUri("luma.test.docs","target")
        listOf(browse,target).forEach {resolver.takePersistableUriPermission(it,flags)}
        try {
            TransferJournal(app).write(TransferTask(DocumentsContract.buildDocumentUriUsingTree(browse,"browse/Urlaub").toString(),DocumentsContract.buildDocumentUriUsingTree(target,"target").toString(),false,verified=true))
            TransferController.update(TransferSnapshot(interrupted=true))
            TransferController.discard(app)
            assertEquals(listOf(browse),resolver.persistedUriPermissions.map {it.uri})
        } finally {resolver.persistedUriPermissions.toList().forEach {resolver.releasePersistableUriPermission(it.uri,flags)};TransferJournal(app).delete();TransferController.update(TransferSnapshot())}
    }
    @Test fun recordsOnUnmountedVolumesAreNeverOfferedForDeletion() {
        assertTrue(cloudKeepsVolume("1234-5678",setOf("external_primary")))
        assertFalse(cloudKeepsVolume("1234-5678",setOf("external_primary","1234-5678")))
        assertFalse(cloudKeepsVolume(null,setOf("external_primary")))
        assertFalse(cloudKeepsVolume("1234-5678",emptySet()))
    }

    @Test fun localFolderBackupNeedsNoNetworkAndBackUpNowReplacesAWaitingJob() {
        val local=CloudStatus(tree="content://com.android.externalstorage.documents/tree/primary%3ABackup",wifi=true)
        assertEquals(NetworkType.NOT_REQUIRED,CloudScheduler.network(local))
        assertEquals(NetworkType.UNMETERED,CloudScheduler.network(local.copy(tree="content://com.google.android.apps.docs.storage/tree/x")))
        assertEquals(NetworkType.CONNECTED,CloudScheduler.network(local.copy(tree="content://com.google.android.apps.docs.storage/tree/x",wifi=false)))
        assertEquals(ExistingWorkPolicy.REPLACE,CloudScheduler.manualPolicy(listOf(WorkInfo.State.ENQUEUED)))
        assertEquals(ExistingWorkPolicy.REPLACE,CloudScheduler.manualPolicy(emptyList()))
        assertEquals(ExistingWorkPolicy.KEEP,CloudScheduler.manualPolicy(listOf(WorkInfo.State.RUNNING)))
        val cloud=local.copy(tree="content://com.google.android.apps.docs.storage/tree/x")
        assertEquals(NetworkType.UNMETERED,CloudScheduler.manualRequest(cloud).workSpec.constraints.requiredNetworkType)
        assertEquals(NetworkType.NOT_REQUIRED,CloudScheduler.manualRequest(local).workSpec.constraints.requiredNetworkType)
        assertTrue(CloudScheduler.MANUAL in CloudScheduler.manualRequest(cloud).tags)
    }

    @Test fun restoredDocumentsMapToTheLibraryUriOfTheirCollection() {
        assertEquals(Uri.parse("content://media/external/images/media/42"),libraryUri(Uri.parse("content://media/external_primary/file/42"),"image/jpeg"))
        assertEquals(Uri.parse("content://media/external/video/media/7"),libraryUri(Uri.parse("content://media/external_primary/video/media/7"),"video/mp4"))
        assertNull(libraryUri(null,"image/jpeg"));assertNull(libraryUri(Uri.parse("content://media/external/audio/media/3"),"audio/mpeg"))
        assertNull(libraryUri(Uri.parse("content://other/file/3"),"image/jpeg"))
    }

    @Test fun unchangedCloudItemsAreNotReadAgainAndTheLedgerMovesOutOfPreferences()=runBlocking {
        originals.modified[1]=100;originals.modified[2]=200
        val cloud=cloud();cloud.synchronize();assertEquals(2,cloud.records().size)
        assertNull(app.getSharedPreferences("luma-cloud",0).getString("ledger",null))
        assertTrue(cloud.records().all {it.modified!=null && it.volume=="external_primary"})
        originals.opens=0;cloud.synchronize()
        assertEquals(0,originals.opens);assertEquals(2,cloud.records().size)
        originals.files.getValue(1).writeBytes(byteArrayOf(7,8,9));originals.modified[1]=101
        cloud.synchronize();assertEquals(3,cloud.records().size);assertEquals(1,cloud.records().count {it.superseded})
    }

    @Test fun legacyLedgerIsMigratedWithoutDownloadingCloudCopies()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val legacy=org.json.JSONArray(cloud.records().map {org.json.JSONObject().put("id",it.id).put("source",it.source).put("target",it.target).put("name",it.name).put("hash",it.hash).put("size",it.size)}).toString()
        java.io.File(app.filesDir,"luma-cloud-ledger.json").delete();app.getSharedPreferences("luma-cloud",0).edit().putString("ledger",legacy).commit()
        originals.modified[1]=100;originals.modified[2]=200
        val copies=docs.records.keys.filter {it.startsWith("new-")}.toSet()
        cloud.synchronize()
        assertEquals(copies,docs.records.keys.filter {it.startsWith("new-")}.toSet())
        assertEquals(2,cloud.records().size);assertTrue(cloud.records().all {it.modified!=null})
    }

    @Test fun unreadableSourceIsSkippedAndTheOthersAreStillBackedUp()=runBlocking {
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO)
        // Veralteter MediaStore-Eintrag: die Zeile existiert, die Datei lässt sich nicht öffnen
        originals.broken+=1L
        val cloud=cloud();cloud.synchronize()
        assertEquals(listOf(media(2).uri.toString()),cloud.records().map {it.source})
        assertNotNull(cloud.status().message)
        originals.broken.clear();cloud.synchronize()
        assertEquals(2,cloud.records().size);assertNull(cloud.status().message)
    }

    @Test fun sourceChangedWhileCopyingLeavesNoOrphanCopyBehind()=runBlocking {
        originals.modified[1]=100;originals.modified[2]=200
        val cloud=cloud();cloud.synchronize()
        originals.files.getValue(1).writeBytes(byteArrayOf(7,8,9));originals.modified[1]=101
        val before=docs.records.keys.filter {it.startsWith("new-")}.toSet()
        // Erst wird die Quelle geprüft, beim Kopieren ist sie schon wieder anders
        var reads=0;originals.onOpen={id->if(id==1L && ++reads==2) originals.files.getValue(1).writeBytes(byteArrayOf(4,4,4,4))}
        cloud.synchronize()
        assertEquals(before,docs.records.keys.filter {it.startsWith("new-")}.toSet());assertEquals(2,cloud.records().size)
        originals.onOpen=null;cloud.synchronize()
        assertEquals(3,cloud.records().size)
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg","Photo-1 (2).jpg"),docs.records.filterKeys {it.startsWith("new-")}.values.filter {it.file!=null}.map {it.name}.toSet())
    }

    @Test fun lostLedgerAdoptsVerifiedCloudCopiesInsteadOfUploadingDuplicates()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        java.io.File(app.filesDir,"luma-cloud-ledger.json").delete()
        val copies=docs.records.keys.filter {it.startsWith("new-")}.toSet()
        cloud.synchronize()
        assertEquals(copies,docs.records.keys.filter {it.startsWith("new-")}.toSet());assertEquals(2,cloud.records().size)
    }

    @Test fun copyJobResumesAfterTheUserDeletedACopyAndDoesNotNeedUnchangedSources()=runBlocking {
        val initial=SelectionTask(tree.toString(),false,listOf(SelectionCopy(media(1)),SelectionCopy(media(2))))
        SelectionJournal(app).write(initial)
        try {SelectionTransfer(app).run(initial) {if(it.completed==1) throw CancellationException()};fail()} catch(_:CancellationException) { }
        val partial=SelectionJournal(app).read()!!;val first=partial.copies[0].target!!
        docs.records.remove(DocumentsContract.getDocumentId(Uri.parse(first)))
        originals.files.getValue(2).writeBytes(byteArrayOf(9,9,9))
        SelectionTransfer(app).run(partial) {}
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
        assertNull(SelectionJournal(app).read())
    }

    @Test fun folderTransferAcceptsLongNamesAndDiscardRemovesOnlyUnverifiedCopies()=runBlocking {
        val long="L".repeat(150)+".jpg"
        docs.addFolder("folder","root","Folder");docs.add("a","folder",long,byteArrayOf(1));docs.add("b","folder","B.jpg",byteArrayOf(2))
        val root=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root")
        fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(root,id)
        var writes=0
        val task=TransferTask(uri("folder").toString(),uri("target").toString(),false,sourceParent=uri("root").toString())
        ResumableTransfer(app) {writes++;TransferJournal(app).write(it)}.run(task) {}
        val copied=docs.records.values.filter {it.parent!=null && docs.records[it.parent]?.name=="Folder" && it.file!=null && it!=docs.records["a"] && it!=docs.records["b"]}
        assertTrue(copied.any {it.name.length==120 && it.name.endsWith(".jpg")})
        assertTrue(writes<=5)
        val partial=TransferTask(uri("folder").toString(),uri("target").toString(),false).apply {
            nodes+=TransferNode(uri("folder").toString(),-1,"Folder",DocumentsContract.Document.MIME_TYPE_DIR,0,target=uri("target").toString(),targetName="Target")
            nodes+=TransferNode(uri("a").toString(),0,long,"image/jpeg",0,target=uri("x").toString(),targetName="x")
            nodes+=TransferNode(uri("b").toString(),0,"B.jpg","image/jpeg",0,target=uri("y").toString(),targetName="y",size=1,hash="0".repeat(64))
        }
        assertEquals(listOf(uri("x").toString()),runBlocking {TransferController.partialTargets(app,partial)})
        assertEquals(partial,TransferTask.read(partial.json()))
    }

    // „Abbrechen“ stoppt nur den Lauf: die automatische Sicherung darf dadurch nicht still ausgehen
    @Test fun cancellingACloudRunKeepsAutomaticBackupOn() {
        val app=RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma-cloud",0).edit().clear().putString("tree","content://com.android.externalstorage.documents/tree/primary%3ABackup").putBoolean("automatic",true).commit()
        CloudScheduler.cancel(app)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(CloudBackup(app).status().automatic)
    }
}
