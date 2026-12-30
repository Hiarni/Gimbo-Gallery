package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.graphics.*
import android.provider.DocumentsContract
import androidx.room.Room
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowContentResolver
import java.io.*
import java.util.zip.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaArchiveTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var provider: DocumentToolsTest.TestProvider
    private lateinit var database: ProjectDatabase
    private val tree get()=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root")
    private fun uri(id: String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    private val source get()=GalleryMedia("old-id",uri("source"),"Photo.jpg","Album",0,size=provider.records.getValue("source").file!!.length())
    private val archive get()=MediaArchive(context,ProjectBackup(database))
    // Wie der Dienst: eingelesen in eine eigene Datei, wiederhergestellt mit Journal (je Aufruf ein neuer Auftrag)
    private suspend fun read(target:android.net.Uri)=archive.read(target,File(context.cacheDir,"luma_backup_${java.util.UUID.randomUUID()}.zip"))
    private suspend fun restore(review:ArchiveReview)=ArchiveRestoreJournal(context,java.util.UUID.randomUUID().toString()).use {archive.restoreFile(review.file,tree,it) {_,_->}}
    @Before fun setup(){
        val app=context
        provider=DocumentToolsTest.TestProvider().apply{attachInfo(app,ProviderInfo().apply{authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=Manifest.permission.MANAGE_DOCUMENTS;writePermission=Manifest.permission.MANAGE_DOCUMENTS})}
        ShadowContentResolver.registerProviderInternal("luma.test.docs",provider)
        database=Room.inMemoryDatabaseBuilder(context,ProjectDatabase::class.java).build()
        val bitmap=Bitmap.createBitmap(32,24,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.BLUE);provider.records.getValue("source").file!!.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
    }
    @After fun cleanup(){database.close();provider.folder.deleteRecursively();context.cacheDir.listFiles()?.filter{it.name.startsWith("luma_backup_") || it.name.startsWith("archive-test")}?.forEach{it.delete()}}
    private suspend fun save(): File {
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Backup.zip")!!
        archive.write(target,listOf(source));return read(target).file
    }
    private fun mutate(file: File, transform: (String,ByteArray)->Pair<String,ByteArray>): File {
        val changed=File.createTempFile("archive-test",".zip",context.cacheDir)
        ZipFile(file).use{zip->ZipOutputStream(changed.outputStream()).use{out->for(entry in zip.entries().toList()){val (name,bytes)=transform(entry.name,zip.getInputStream(entry).use{it.readBytes()});out.putNextEntry(ZipEntry(name));out.write(bytes);out.closeEntry()}}}
        return changed
    }
    // Fehlgeschlagene Wiederherstellung verwerfen (Ziel weg, voll): das eingelesene Archiv bleibt, die Prüfung kommt zurück für ein anderes Ziel
    @Test fun discardingAFailedRestoreReturnsToTheReviewAndKeepsTheReadArchive()=runBlocking {
        val id=java.util.UUID.randomUUID().toString();val copy=BackupController.archiveFile(context,id)
        save().copyTo(copy,true)
        try {
            BackupController.update(BackupSnapshot(interrupted=true))
            BackupController.write(context,org.json.JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("operation",BackupOperation.ARCHIVE_RESTORE.name)
                .put("status","FAILED").put("source",copy.name).put("uri",tree.toString()))
            BackupController.dismiss(context)
            assertTrue(copy.isFile)
            assertEquals("REVIEW",BackupController.read(context)!!.getString("status"))
            assertEquals(copy,BackupController.state.value.archive!!.file)
        } finally {BackupController.update(BackupSnapshot());File(context.filesDir,"gimbo-backup-task.json").delete();copy.delete()}
    }
    @Test fun originalsAndRecipesArePortableAndAlbumsUseNewUris()=runBlocking {
        val original=provider.records.getValue("source").file!!.readBytes()
        ProjectRepository(database).save(source,"Project",photo=PhotoRecipe(exposure=.5f));AlbumRepository(database).create("Album",setOf(source.id))
        val file=save();val review=archive.validate(file)
        assertEquals(1,review.media.size);assertEquals(original.size.toLong(),review.totalBytes)
        val restored=restore(review)
        assertEquals(1,restored.size);assertNotEquals(source.uri,restored.single())
        assertArrayEquals(original,context.contentResolver.openInputStream(restored.single())!!.use{it.readBytes()});assertArrayEquals(original,provider.records.getValue("source").file!!.readBytes())
        val projects=ProjectRepository(database).projects.first();assertEquals(2,projects.size);assertTrue(projects.any{it.source.uri==restored.single() && it.photo!!.exposure==.5f})
        assertTrue(AlbumRepository(database).albums.first().any{it.name=="Album (2)" && it.mediaIds==setOf(restored.single().toString())})
    }
    @Test fun favouritesAndArchivedItemsPointToTheRestoredCopies()=runBlocking {
        val gallery=GalleryRepository(context);gallery.saveFavorites(setOf("before"));gallery.saveArchived(emptySet())
        try {
            val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Backup.zip")!!
            archive.write(target,listOf(source),ProjectBackup(database).snapshot(favorites=setOf(source.id,"gone"),archived=setOf(source.id)))
            val copy=restore(read(target)).single().toString()
            assertEquals(setOf("before",copy),gallery.favorites());assertEquals(setOf(copy),gallery.archived())
        } finally {gallery.saveFavorites(emptySet());gallery.saveArchived(emptySet())}
    }
    // Nach dem Projekt gekürzt: die Datei ist kürzer, als das Projekt sie kennt
    @Test fun aVideoTrimmedAfterItsProjectDoesNotBlockTheRestore()=runBlocking {
        val record=provider.records.getValue("source");val video=source.copy(name="Clip.mp4",isVideo=true,durationMs=60_000)
        ProjectRepository(database).save(video,"Film",video=VideoRecipe(0,60_000));AlbumRepository(database).create("Album",setOf(video.id))
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Backup.zip")!!
        archive.write(target,listOf(video.copy(durationMs=30_000)))
        restore(read(target))
        assertEquals(listOf(60_000L,60_000L),ProjectRepository(database).projects.first().map {it.source.durationMs});assertEquals(2,AlbumRepository(database).albums.first().size)
        assertTrue(record.file!!.isFile)
    }
    @Test fun corruptedMediaOrBadManifestAreRejectedBeforeCreatingCopies()=runBlocking {
        val file=save();val corrupt=mutate(file){name,bytes->name to if(name.startsWith("media/"))byteArrayOf(9)else bytes}
        val before=provider.records.keys.toSet();assertTrue(runCatching{archive.validate(corrupt)}.isFailure);assertEquals(before,provider.records.keys.toSet())
        val bad=mutate(file){name,bytes->name to if(name=="manifest.json")bytes.toString(Charsets.UTF_8).replace("\"version\":1","\"version\":99").toByteArray()else bytes}
        assertTrue(runCatching{archive.validate(bad)}.isFailure)
    }
    @Test fun pathTraversalUnlistedEntriesAndOversizedManifestAreRejected()=runBlocking {
        val file=save();val traversal=mutate(file){name,bytes->if(name.startsWith("media/"))"../outside" to bytes else name to bytes}
        assertTrue(runCatching{archive.validate(traversal)}.isFailure)
        val oversized=mutate(file){name,bytes->name to if(name=="manifest.json")ByteArray(MediaArchive.MAX_MANIFEST+1)else bytes}
        assertTrue(runCatching{archive.validate(oversized)}.isFailure)
    }
    @Test fun externallyChangedArchiveIsRevalidatedAtRestoreAndCannotPartiallyImportProjects()=runBlocking {
        ProjectRepository(database).save(source,"Project",photo=PhotoRecipe())
        val file=save();val review=archive.validate(file);val bad=mutate(file){name,bytes->name to if(name.startsWith("media/"))byteArrayOf(0)else bytes};bad.copyTo(file,true)
        assertTrue(runCatching{restore(review)}.isFailure);assertEquals(1,ProjectRepository(database).projects.first().size)
    }
    @Test fun duplicateReferencesAreStoredOnlyOnce()=runBlocking {
        val projects=ProjectRepository(database);projects.save(source,"One",photo=PhotoRecipe());projects.save(source,"Two",photo=PhotoRecipe(exposure=.3f))
        val file=save();assertEquals(1,archive.validate(file).media.size);assertEquals(2,archive.validate(file).backup.projects.size)
    }
    @Test fun albumUriAliasesForALibrarySourceAreRestoredToTheSameNewFile()=runBlocking {
        ProjectRepository(database).save(source.copy(id=source.uri.toString()),"Relinked",photo=PhotoRecipe())
        AlbumRepository(database).create("Aliases",setOf(source.uri.toString(),source.id))
        val file=save();val review=archive.validate(file);val restored=restore(review)
        assertEquals(1,restored.size)
        val album=AlbumRepository(database).albums.first().first{it.name=="Aliases (2)"}
        assertEquals(setOf(restored.single().toString()),album.mediaIds)
    }

    // Lesefehler mitten in einer Datei (defekte Karte, abgerissener Cloud-Strom) und unsinnige Dauer: übersprungen bzw. begrenzt, der Rest ist gesichert
    @Test fun aFileThatBreaksWhileReadingIsSkippedAndTheRestIsArchived()=runBlocking {
        provider.add("broken","root","Broken.jpg",ByteArray(10));provider.add("last","root","Last.jpg",byteArrayOf(5,6,7))
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStreamSupplier(uri("broken")) {object:InputStream() {
            var left=100_000
            override fun read():Int=if(left-->0) 7 else throw IOException("EIO")
        }}
        val odd=GalleryMedia("last",uri("last"),"Last.jpg","Album",0,durationMs=Long.MAX_VALUE,size=3)
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Partly.zip")!!
        val result=archive.write(target,listOf(source,GalleryMedia("broken",uri("broken"),"Broken.jpg","Album",0,size=10),odd))
        assertEquals(1,result.skipped)
        val review=read(target);assertEquals(listOf("Photo.jpg","Last.jpg"),review.media.map {it.source.name})
        val restored=restore(review);assertEquals(2,restored.size)
        assertArrayEquals(byteArrayOf(5,6,7),context.contentResolver.openInputStream(restored.last())!!.use {it.readBytes()})
        // Nicht vermerkte zusätzliche Einträge bleiben ein Fehler
        val unlisted=mutate(review.file) {name,bytes->name to if(name=="manifest.json") bytes.toString(Charsets.UTF_8).replace(",\"incomplete\":[\"media\\/1\"]","").toByteArray() else bytes}
        assertTrue(runCatching {archive.validate(unlisted)}.isFailure)
    }

    @Test fun failedArchiveWriteEmptiesTheDestinationForResume()=runBlocking {
        val broken=listOf(source,GalleryMedia("folder",uri("target"),"Folder","",0))
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Broken.zip")!!
        assertTrue(runCatching{archive.write(target,broken)}.isFailure)
        assertEquals(0L,provider.records.getValue(DocumentsContract.getDocumentId(target)).file!!.length());assertTrue(provider.records.containsKey("source"))
    }

    @Test fun cancelledArchiveReadRemovesItsOwnPartialCacheFileAndPreservesOriginals()=runBlocking {
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Backup.zip")!!
        archive.write(target,listOf(source))
        val before=context.cacheDir.listFiles()!!.filter{it.name.startsWith("luma_backup_")}.map{it.name}.toSet()
        val original=provider.records.getValue("source").file!!.readBytes()
        val request=async(start=CoroutineStart.LAZY){read(target)}
        provider.onOpenDocument={request.cancel()};request.start()
        assertTrue(runCatching{request.await()}.exceptionOrNull() is CancellationException)
        assertEquals(before,context.cacheDir.listFiles()!!.filter{it.name.startsWith("luma_backup_")}.map{it.name}.toSet())
        assertArrayEquals(original,provider.records.getValue("source").file!!.readBytes())
    }

    @Test fun largerArchiveRestoresIntoBrowsableGroupsWithAtMostOneThousandFiles()=runBlocking {
        val bytes=provider.records.getValue("source").file!!.readBytes()
        // Tonspuren: sie werden keine Importe, also gilt die Grenze für Ordner außerhalb des Gerätespeichers nicht
        val library=(0..1000).map { i ->
            provider.add("input-$i","root","Sound-$i.m4a",bytes);provider.records["input-$i"]=provider.records.getValue("input-$i").copy(mime="audio/mp4")
            GalleryMedia("input-$i",uri("input-$i"),"Sound-$i.m4a","",0)
        }
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Large.zip")!!
        archive.write(target,library)
        val review=read(target)
        assertEquals(1001,review.media.size);restore(review)
        val root=DocumentTools(context).children(uri("root")).single{it.name.startsWith("Gimbo-Galerie-Restore-")}
        val groups=DocumentTools(context).children(root.uri)
        assertEquals(listOf("0001","0002"),groups.map{it.name})
        assertEquals(listOf(1000,1),groups.map{DocumentTools(context).children(it.uri).size})
        assertArrayEquals(bytes,context.contentResolver.openInputStream(DocumentTools(context).children(groups.last().uri).single().uri)!!.use{it.readBytes()})
        assertTrue(GalleryRepository(context).importedReferences().isEmpty())
    }
    @Test fun restoringMorePhotosThanImportsCanHoldIntoAFolderOutsideDeviceStorageIsRefusedUpFront()=runBlocking {
        val bytes=provider.records.getValue("source").file!!.readBytes()
        val budget=GalleryRepository(context).importBudget
        val library=(0..budget).map { i -> provider.add("input-$i","root","Photo-$i.jpg",bytes);GalleryMedia("input-$i",uri("input-$i"),"Photo-$i.jpg","",0) }
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Many.zip")!!
        archive.write(target,library)
        val review=read(target);val before=provider.records.keys.toSet()
        val failure=runCatching{restore(review)}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.backup_restore_device_storage,failure.messageRes)
        assertEquals(before,provider.records.keys.toSet());assertTrue(GalleryRepository(context).importedReferences().isEmpty())
    }

    // Ein USB-Stick kommt vom selben Anbieter wie der Gerätespeicher, steht aber nicht in MediaStore: dort gilt die Importgrenze
    @Test fun onlyVolumesKnownToTheLibraryCountAsDeviceStorage() {
        val known=setOf("external_primary","1a2b-3c4d")
        listOf("primary:Pictures","home:","1A2B-3C4D:DCIM").forEach {assertTrue(it,MediaArchive.indexedVolume(it,known))}
        assertFalse(MediaArchive.indexedVolume("9F8E-7D6C:Restore",known))
        assertTrue(MediaArchive.indexedVolume("9F8E-7D6C:Restore",emptySet()))
    }
    @Test fun missingLibraryItemsAreSkippedAndProjectsWithMissingSourcesAreLeftOut():Unit=runBlocking {
        val gone=GalleryMedia("gone",uri("gone"),"Gone.jpg","",0)
        ProjectRepository(database).save(source,"Kept",photo=PhotoRecipe());ProjectRepository(database).save(GalleryMedia("lost",uri("lost"),"Lost.jpg","",0),"Lost",photo=PhotoRecipe())
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Skip.zip")!!
        val result=archive.write(target,listOf(source,gone))
        assertEquals(ArchiveWriteResult(2,1),result)
        val review=read(target)
        assertEquals(listOf("Photo.jpg"),review.media.map{it.source.name});assertEquals(listOf("Kept"),review.backup.projects.map{it.name})
        assertEquals(review.media.size,archive.validate(review.file,content=false).media.size)
    }
    // Eine Datei über der Grenze je Datei verhindert nicht das ganze Archiv
    @Test fun aFileOverTheLimitIsSkippedAndTheRestIsArchived()=runBlocking {
        provider.add("huge","root","Huge.jpg",byteArrayOf(1))
        val huge=GalleryMedia("huge",uri("huge"),"Huge.jpg","Album",0,size=MediaArchive.MAX_TOTAL+1)
        assertTrue(MediaArchive.fits(listOf(source,huge)))
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Skipped.zip")!!
        assertEquals(1,archive.write(target,listOf(huge,source)).skipped)
        assertEquals(listOf("Photo.jpg"),read(target).media.map {it.source.name})
    }
    @Test fun tooLargeLibraryIsRejectedBeforeTheDestinationIsTouched():Unit=runBlocking {
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Big.zip")!!
        val huge=List(6) {source.copy(id="huge-$it",uri=uri("huge-$it"),size=MediaArchive.MAX_FILE)}
        // Schon vor dem Dateiwähler erkennbar
        assertFalse(MediaArchive.fits(huge));assertTrue(MediaArchive.fits(listOf(source)))
        val failure=runCatching{archive.write(target,huge)}.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.backup_too_large,(failure as de.luma.gallery.localization.ResourceFailure).messageRes)
        assertEquals(0L,provider.records.getValue(DocumentsContract.getDocumentId(target)).file!!.length())
    }
    @Test fun libraryWhoseManifestWouldOverflowIsRejectedBeforeCopyingAnything():Unit=runBlocking {
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Many.zip")!!
        var opened=0;provider.onOpenDocument={opened++}
        val long="x".repeat(100_000)
        val library=(0 until 400).map {i->provider.add("many-$i","root","Many-$i.jpg",byteArrayOf(1));GalleryMedia("many-$i",uri("many-$i"),"$long-$i.jpg","",0)}
        assertTrue(MediaArchive.manifestEstimate("{}",library)>MediaArchive.MAX_MANIFEST)
        val failure=runCatching{archive.write(target,library)}.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.backup_too_large,(failure as de.luma.gallery.localization.ResourceFailure).messageRes)
        // Höchstens das Leeren des Ziels öffnet ein Dokument, keine Quelle wurde gelesen
        assertTrue(opened<=1);assertEquals(0L,provider.records.getValue(DocumentsContract.getDocumentId(target)).file!!.length())
        // Die zugesagte Höchstzahl passt mit wirklichkeitsnahen Einträgen (siebenstellige Nummern, echte Zeit und Größe) ins Verzeichnis
        assertTrue(MediaArchive.manifestEstimate("{}",List(MediaArchive.MAX_FILES) {val uri="content://media/external/images/media/${1_000_000+it}"
            source.copy(id=uri,uri=android.net.Uri.parse(uri),name="IMG_20240501_101112_$it.jpg",album="WhatsApp Images",timestamp=1_714_550_000_000,size=4_500_000)})<=MediaArchive.MAX_MANIFEST)
    }
    @Test fun albumsThatWouldNotFitBesideTheExistingOnesAreRefusedBeforeCopying():Unit=runBlocking {
        AlbumRepository(database).create("Klein",setOf(source.id,"other"))
        val file=save();val review=archive.validate(file)
        AlbumRepository(database).create("Groß",(0 until AlbumRepository.MAX_MEMBERS-2).mapTo(HashSet()) {"m$it"})
        val before=provider.records.keys.toSet()
        val failure=runCatching{restore(review)}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.album_limit_members,failure.messageRes);assertEquals(before,provider.records.keys.toSet())
    }
    @Test fun albumEntriesForMediaMissingInTheArchiveDoNotCountAgainstTheLimit():Unit=runBlocking {
        AlbumRepository(database).create("Klein",setOf(source.id,"other"))
        val review=archive.validate(save())
        AlbumRepository(database).create("Groß",(0 until AlbumRepository.MAX_MEMBERS-3).mapTo(HashSet()) {"m$it"})
        // Nur das mitgesicherte Foto kommt ins Album: das passt genau noch
        restore(review)
        assertEquals(AlbumRepository.MAX_MEMBERS,database.albums().memberCount())
    }
    @Test fun repeatingARestoreDoesNotCountItsOwnImportsAgainstTheLimit():Unit=runBlocking {
        val bytes=provider.records.getValue("source").file!!.readBytes()
        val count=GalleryRepository(context).importBudget*3/5
        val library=(0 until count).map { i -> provider.add("input-$i","root","Photo-$i.jpg",bytes);GalleryMedia("input-$i",uri("input-$i"),"Photo-$i.jpg","",0) }
        val target=DocumentsContract.createDocument(context.contentResolver,uri("target"),"application/zip","Some.zip")!!
        archive.write(target,library);val review=read(target)
        val first=ArchiveRestoreJournal(context,"test-imports").use {archive.restoreFile(review.file,tree,it) {_,_->}}
        assertEquals(count,GalleryRepository(context).importedReferences().size)
        assertEquals(first,ArchiveRestoreJournal(context,"test-imports").use {archive.restoreFile(review.file,tree,it) {_,_->}})
        ArchiveRestoreJournal(context,"test-imports").use {it.delete()}
        context.deleteDatabase("gimbo-restore.db")
    }
    @Test fun failedRestoreRemovesTheUnverifiedCopyAndTracksVerifiedOnes():Unit=runBlocking {
        val file=save();val checked=archive.validate(file)
        ArchiveRestoreJournal(context,"test-failure").use {journal->
            val before=provider.records.keys.toSet();provider.corruptNewReads=true
            assertTrue(runCatching{archive.restoreFile(checked.file,tree,journal) {_,_->}}.isFailure)
            assertNull(journal.target(0));assertTrue(journal.unverified().isEmpty())
            assertTrue(provider.records.filterKeys{it !in before}.values.none{it.file!=null})
            provider.corruptNewReads=false
            archive.restoreFile(checked.file,tree,journal) {_,_->}
            assertTrue(journal.done(0));assertTrue(journal.unverified().isEmpty())
            journal.delete()
        }
        context.deleteDatabase("gimbo-restore.db")
    }
    @Test fun interruptedArchiveRestoreReusesVerifiedCopiesAndRestoresProjectsOnce():Unit=runBlocking {
        ProjectRepository(database).save(source,"Draft",photo=PhotoRecipe())
        val file=save();val checked=archive.validate(file)
        val legacyFolder=DocumentTools(context).createFolder(DocumentTools(context).root(tree),"Gimbo-Restore-test-recovery")
        ArchiveRestoreJournal(context,"test-recovery").use {journal->
            try {archive.restoreFile(checked.file,tree,journal) {_,_->throw CancellationException()};fail()} catch(_:CancellationException) {}
            assertEquals(legacyFolder.toString(),journal.folder);assertNotNull(journal.target(0))
        }
        val result=ArchiveRestoreJournal(context,"test-recovery").use {journal->archive.restoreFile(checked.file,tree,journal) {_,_->}}
        val repeated=ArchiveRestoreJournal(context,"test-recovery").use {journal->archive.restoreFile(checked.file,tree,journal) {_,_->}}
        assertEquals(result,repeated);assertEquals(2,ProjectRepository(database).projects.first().size)
        ArchiveRestoreJournal(context,"test-recovery").use {it.delete()}
        context.deleteDatabase("gimbo-restore.db")
    }

}
