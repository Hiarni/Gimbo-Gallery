package de.luma.gallery.data

import android.content.*
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
open class GalleryOperationsTest {
    protected val app get()=RuntimeEnvironment.getApplication()
    private lateinit var docs:DocumentToolsTest.TestProvider
    protected lateinit var originals:OriginalProvider
    private val tree get()=DocumentsContract.buildTreeDocumentUri("luma.test.docs","target")
    @Before fun setup() {
        app.getSharedPreferences("luma",0).edit().clear().commit();app.getSharedPreferences("luma-cloud",0).edit().clear().commit()
        val application=app
        docs=DocumentToolsTest.TestProvider();docs.attachInfo(application,ProviderInfo().apply {authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=android.Manifest.permission.MANAGE_DOCUMENTS;writePermission=android.Manifest.permission.MANAGE_DOCUMENTS})
        ShadowContentResolver.registerProviderInternal("luma.test.docs",docs)
        originals=OriginalProvider();originals.attachInfo(application,ProviderInfo().apply {authority="media";exported=true;grantUriPermissions=true})
        ShadowContentResolver.registerProviderInternal("media",originals)
        originals.add(1,byteArrayOf(1,2,3));originals.add(2,byteArrayOf(4,5,6))
        shadowOf(application).grantPermissions(android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO)
        SelectionJournal(app).delete()
    }
    @After fun cleanup() {docs.folder.deleteRecursively();(originals.files.values+originals.located.values).forEach {it.delete()};SelectionJournal(app).delete()}
    private fun media(id:Long)=GalleryMedia(OriginalProvider.uri(id).toString(),OriginalProvider.uri(id),"Photo-$id.jpg","Camera",1000,size=3)
    private val both get()=setOf(media(1).id,media(2).id)
    private fun task(move:Boolean=false)=SelectionTask(tree.toString(),move,listOf(SelectionCopy(media(1)),SelectionCopy(media(2))))
    protected fun cloud():CloudBackup {
        app.getSharedPreferences("luma-cloud",0).edit().putString("tree",tree.toString()).putBoolean("mirror",true).commit()
        return CloudBackup(app)
    }
    @Test fun copyingSelectionKeepsOriginalsAndResumingDoesNotDuplicateCompletedFiles()=runBlocking {
        val initial=task();SelectionJournal(app).write(initial)
        try {SelectionTransfer(app).run(initial) {if(it.completed==1) throw CancellationException()};fail()} catch(_:CancellationException) { }
        val partial=SelectionJournal(app).read()!!;assertNotNull(partial.copies[0].target);assertNull(partial.copies[1].target)
        SelectionTransfer(app).run(partial) {}
        val children=DocumentTools(app).children(DocumentTools(app).root(tree));assertEquals(2,children.size)
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),children.map {it.name}.toSet())
        assertArrayEquals(byteArrayOf(1,2,3),originals.files.getValue(1).readBytes());assertNull(SelectionJournal(app).read())
    }
    // Fast voller Zielordner: die geplanten Kopien zählen mit, sonst scheiterten Prüfung und Fortsetzen erst danach
    @Test fun aSelectionThatWouldOverfillTheFolderIsRefusedBeforeCopying()=runBlocking {
        repeat(4999) {docs.add("full-$it","target","Old-$it.jpg",byteArrayOf(0))}
        val initial=task();SelectionJournal(app).write(initial)
        val refused=runCatching {SelectionTransfer(app).run(initial) {}}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.folder_too_large,refused.messageRes)
        assertEquals(4999,DocumentTools(app).children(DocumentTools(app).root(tree),limit=6000).size)
    }
    // Erneut in eine volle Sicherung kopieren: schon vorhandene gleiche Dateien belegen keinen zweiten Platz
    @Test fun copyingAgainIntoAFullFolderCountsAlreadyPresentFilesOnce()=runBlocking {
        repeat(4997) {docs.add("full-$it","target","Old-$it.jpg",byteArrayOf(0))}
        docs.add("same-1","target","Photo-1.jpg",byteArrayOf(1,2,3));docs.add("same-2","target","Photo-2.jpg",byteArrayOf(4,5,6))
        val initial=task();SelectionJournal(app).write(initial)
        SelectionTransfer(app).run(initial) {}
        assertEquals(4999,DocumentTools(app).children(DocumentTools(app).root(tree),limit=6000).size)
    }
    // Prozessende vor dem nächsten Journal-Schreiben: die schon fertige Kopie wird übernommen, keine „Photo-1 (2).jpg“
    @Test fun copiesMadeAfterTheLastJournalWriteAreAdoptedInsteadOfDuplicated()=runBlocking {
        val initial=task();SelectionJournal(app).write(initial)
        try {SelectionTransfer(app).run(initial) {if(it.completed==1) throw CancellationException()};fail()} catch(_:CancellationException) { }
        SelectionJournal(app).write(initial)
        SelectionTransfer(app).run(initial) {}
        val children=DocumentTools(app).children(DocumentTools(app).root(tree))
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),children.map {it.name}.toSet())
    }
    // Prozessende mitten in einer Datei: das Fortsetzen ersetzt die halbe Kopie unter dem geplanten Namen statt „(2)“ daneben zu legen
    @Test fun aCopyCutOffByProcessDeathIsReplacedUnderItsPlannedName()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true).let { t -> t.copy(copies=t.copies.map { it.copy(planned=it.media.name) }) }
        SelectionJournal(app).write(initial)
        docs.add("partial","target","Photo-1.jpg",byteArrayOf(1))
        SelectionTransfer(app).run(SelectionJournal(app).read()!!) {}
        val children=DocumentTools(app).children(DocumentTools(app).root(tree))
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),children.map {it.name}.toSet())
        assertArrayEquals(byteArrayOf(1,2,3),app.contentResolver.openInputStream(children.first { it.name=="Photo-1.jpg" }.uri)!!.use { it.readBytes() })
    }
    // Gleichnamige, kleinere Datei des Nutzers im Ziel (in der Pause abgelegt): weder Fortsetzen noch Verwerfen löscht sie
    @Test fun aSmallerFileOfTheUserUnderThePlannedNameSurvives()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true).let { t -> t.copy(copies=t.copies.map { it.copy(planned=it.media.name) }) }
        docs.add("mine","target","Photo-1.jpg",byteArrayOf(7))
        SelectionTransfer(app).dropPartials(initial)
        suspend fun mine()=DocumentTools(app).children(DocumentTools(app).root(tree)).firstOrNull { it.name=="Photo-1.jpg" }
        assertArrayEquals(byteArrayOf(7),app.contentResolver.openInputStream(mine()!!.uri)!!.use { it.readBytes() })
        SelectionJournal(app).write(initial)
        SelectionTransfer(app).run(SelectionJournal(app).read()!!) {}
        assertArrayEquals(byteArrayOf(7),app.contentResolver.openInputStream(mine()!!.uri)!!.use { it.readBytes() })
    }
    // Eine während des Laufs gelöschte Quelle wird übersprungen und aus dem Journal genommen, statt jedes Fortsetzen zu blockieren
    @Test fun aSourceDeletedDuringTheRunIsSkipped()=runBlocking {
        originals.broken+=2;originals.files.remove(2L)
        val initial=task();SelectionJournal(app).write(initial)
        val transfer=SelectionTransfer(app)
        transfer.run(initial) {}
        assertEquals(1,transfer.skipped)
        assertEquals(setOf("Photo-1.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
        assertNull(SelectionJournal(app).read())
    }
    // Eine fremde Karte fehlt: das sagt nichts über eine gelöschte Datei auf dem Gerätespeicher
    @Test fun aMissingOtherCardDoesNotKeepADeletedSourceFromBeingSkipped()=runBlocking {
        app.getSharedPreferences("luma",0).edit().putString("mediaVolumesSeen","{\"external_primary\":${System.currentTimeMillis()},\"1234-abcd\":${System.currentTimeMillis()}}").commit()
        assertTrue(GalleryRepository(app).volumeMissing())
        val initial=task();SelectionJournal(app).write(initial);val transfer=SelectionTransfer(app)
        transfer.run(initial) {if(it.completed==1) {originals.broken+=2;originals.files.remove(2L)}}
        assertEquals(1,transfer.skipped);assertNull(SelectionJournal(app).read())
        // Lag die gelöschte Datei selbst auf der fehlenden Karte, bleibt die Aufgabe offen
        val onCard=task().let {it.copy(copies=listOf(SelectionCopy(media(2),volume="1234-abcd")))}
        assertTrue(runCatching {SelectionTransfer(app).run(onCard) {}}.isFailure)
    }
    // Zielordner ist der Ordner, in dem die Datei schon liegt: weder „(2)“ noch gelöschtes Original
    @Test fun movingIntoTheSameFolderLeavesTheFileAlone()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        docs.add("same","target","Photo-1.jpg",byteArrayOf(1,2,3));originals.documents["same"]=1
        val initial=task(true);SelectionJournal(app).write(initial);val transfer=SelectionTransfer(app)
        assertEquals(listOf(media(2).id),transfer.run(initial) {}.map {it.id});assertEquals(1,transfer.unchanged)
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
        assertEquals(listOf(media(2).id),SelectionJournal(app).read()!!.copies.map {it.media.id})
        val alone=initial.copy(copies=initial.copies.take(1));SelectionJournal(app).write(alone)
        assertTrue(SelectionTransfer(app).run(alone) {}.isEmpty());assertNull(SelectionJournal(app).read())
        // Gleicher Name, andere Datei: wird weiter als „(2)“ kopiert
        originals.documents["same"]=77;SelectionJournal(app).write(alone)
        assertEquals(1,SelectionTransfer(app).run(alone) {}.size)
        assertTrue(DocumentTools(app).children(DocumentTools(app).root(tree)).any {it.name=="Photo-1 (2).jpg"})
    }
    // Quelle nur gerade nicht lesbar (offline, Karte gezogen), MediaStore kennt sie noch: unterbrochen statt übersprungen, das Fortsetzen holt sie nach
    @Test fun anUnreadableButStillListedSourceInterruptsInsteadOfBeingSkipped()=runBlocking {
        originals.broken+=2
        val initial=task();SelectionJournal(app).write(initial)
        assertTrue(runCatching { SelectionTransfer(app).run(initial) {} }.isFailure)
        assertEquals(2,SelectionJournal(app).read()!!.copies.size)
        originals.broken-=2
        SelectionTransfer(app).run(SelectionJournal(app).read()!!) {}
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
    }
    // Verwerfen räumt die halbe Kopie weg; eine fremde, größere Datei unter dem Namen bleibt
    @Test fun discardingRemovesOnlyCutOffCopies()=runBlocking {
        val initial=task().let { t -> t.copy(copies=t.copies.map { it.copy(planned=it.media.name) }) }
        docs.add("partial","target","Photo-1.jpg",byteArrayOf(1));docs.add("foreign","target","Photo-2.jpg",byteArrayOf(9,9,9,9))
        SelectionTransfer(app).dropPartials(initial)
        assertEquals(setOf("Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
    }
    // Fortsetzen einer Verschiebung: fertige Kopien nicht noch einmal ganz lesen, verifyMove prüft sie vor dem Löschen
    @Test fun resumingAMoveDoesNotReadFinishedCopiesAgain()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial)
        try {SelectionTransfer(app).run(initial) {if(it.completed==1) throw CancellationException()};fail()} catch(_:CancellationException) { }
        docs.reads.clear()
        SelectionTransfer(app).run(SelectionJournal(app).read()!!) {}
        assertEquals("${docs.reads}",1,docs.reads.values.sum())
    }
    // Verschieben großer Videos: jede Kopie nur einmal beim Kopieren prüfen, verifyMove prüft vor dem Löschen ohnehin noch einmal
    @Test fun movingReadsEachCopyOnceBeforeTheDeletionCheck()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial)
        docs.reads.clear();originals.opens=0
        assertEquals(2,SelectionTransfer(app).run(initial) {}.size)
        assertEquals("${docs.reads}",2,docs.reads.values.sum())
        // Auch jede Quelle nur einmal: verifyMove liest sie vor dem Löschen ohnehin noch einmal
        assertEquals(2,originals.opens)
    }
    @Test fun moveWaitsForSystemDeletionAndRechecksChangedOriginalBeforeRequest()=runBlocking {
        val initial=task(true);SelectionJournal(app).write(initial)
        // Ohne Freigabe für Standortdaten kein stilles Verschieben ohne Standort
        val denied=runCatching {SelectionTransfer(app).run(initial) {}}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.move_location_required,denied.messageRes);assertEquals(2,originals.files.size)
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        assertEquals(2,SelectionTransfer(app).run(initial) {}.size)
        assertTrue(SelectionJournal(app).read()!!.waiting);assertEquals(2,originals.files.size)
        assertEquals(MoveVerification(listOf(media(1),media(2)),0),SelectionTransfer(app).verifyMove(both))
        // Ein geändertes Original bleibt liegen und wird gezählt, es sperrt die übrigen nicht
        originals.files.getValue(1).writeBytes(byteArrayOf(9,9,9))
        assertEquals(MoveVerification(listOf(media(2)),1),SelectionTransfer(app).verifyMove(both))
        assertTrue(runCatching {SelectionTransfer(app).verifyMove(setOf(media(1).id))}.isFailure)
        assertEquals(2,originals.files.size)
    }
    // Abgewählt und inzwischen geändert: blockiert die bestätigten nicht. Nach dem Kopieren gelöschte Quelle: Rest geht weiter, ihre Kopie bleibt
    @Test fun confirmingAMoveChecksOnlyChosenAndStillExistingSources()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        originals.files.getValue(2).writeBytes(byteArrayOf(9,9,9))
        assertEquals(listOf(media(1).id),SelectionTransfer(app).verifyMove(setOf(media(1).id)).verified.map {it.id})
        originals.broken+=2;originals.files.remove(2L)
        assertEquals(listOf(media(1).id),SelectionTransfer(app).verifyMove(both).verified.map {it.id})
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
    }
    // Nach dem Löschen beendet, bevor der Abschluss lief: beim Fortsetzen ziehen auch die Markierungen der schon gelöschten Originale um
    @Test fun marksOfOriginalsDeletedInAnInterruptedMoveFollowTheirCopies()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        SelectionJournal(app).read()!!.copies.forEachIndexed {i,c->originals.documents[DocumentsContract.getDocumentId(Uri.parse(c.target))]=50L+i}
        assertTrue(SelectionTransfer(app).movedIds(emptySet()).isEmpty())
        originals.files.remove(1L)!!.delete()
        assertEquals(mapOf(media(1).id to media(50).id),SelectionTransfer(app).movedIds(emptySet()))
        assertEquals(mapOf(media(1).id to media(50).id,media(2).id to media(51).id),SelectionTransfer(app).movedIds(setOf(media(2).id)))
        // Verwerfen statt Fortsetzen: der Umzug des schon gelöschten Originals bleibt gemerkt
        app.getSharedPreferences("gimbo-moved",0).edit().clear().commit();val before=TransferController.state.value
        try {TransferController.update(TransferSnapshot(interrupted=true));TransferController.discard(app)
            assertEquals(mapOf(media(1).id to media(50).id),MovedMedia(app).pending());assertEquals(1L,TransferController.state.value.event)
        } finally {TransferController.update(before);app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()}
    }
    @Test fun sourceChangesAndDestinationCorruptionStopResumptionWithoutDeletion()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        val copy=SelectionJournal(app).read()!!.copies.first()
        docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(copy.target))).file!!.writeBytes(byteArrayOf(8))
        assertEquals(MoveVerification(listOf(media(2)),1),SelectionTransfer(app).verifyMove(both));assertEquals(2,originals.files.size)
        assertTrue(runCatching {SelectionTransfer(app).verifyMove(setOf(media(1).id))}.isFailure)
    }
    // Entzogener Fotozugriff: MediaStore nennt nichts mehr, die Originale sind trotzdem da. Keine Markierung zieht um
    @Test fun withoutPhotoAccessNoOriginalCountsAsDeleted()=runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        SelectionJournal(app).read()!!.copies.forEachIndexed {i,c->originals.documents[DocumentsContract.getDocumentId(Uri.parse(c.target))]=50L+i}
        originals.files.clear()
        val access=arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO)
        shadowOf(app).denyPermissions(*access)
        assertTrue(SelectionTransfer(app).movedIds(emptySet()).isEmpty())
        shadowOf(app).grantPermissions(*access)
        assertEquals(2,SelectionTransfer(app).movedIds(emptySet()).size)
    }
    // Eine fertige Kopie in der Pause gelöscht: neu anlegen, statt jedes Fortsetzen scheitern zu lassen
    @Test fun aCopyDeletedDuringThePauseIsMadeAgain()=runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial)
        try {SelectionTransfer(app).run(initial) {if(it.completed==1) throw CancellationException()};fail()} catch(_:CancellationException) { }
        docs.records.remove(DocumentsContract.getDocumentId(Uri.parse(SelectionJournal(app).read()!!.copies.first().target)))
        assertEquals(2,SelectionTransfer(app).run(SelectionJournal(app).read()!!) {}.size)
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg"),DocumentTools(app).children(DocumentTools(app).root(tree)).map {it.name}.toSet())
        assertEquals(2,SelectionTransfer(app).verifyMove(both).verified.size)
    }
    // Android beendet die App, während nur noch die Frage nach den Originalen offen ist: sie kommt wieder, statt als „pausiert“ zu gelten
    @Test fun afterAProcessDeathTheQuestionAboutTheOriginalsReturns()=runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val before=TransferController.state.value
        try {
            val initial=task(true);SelectionJournal(app).write(initial)
            TransferController.update(TransferSnapshot());TransferController.inspect(app)
            assertTrue(TransferController.state.value.interrupted);assertTrue(TransferController.state.value.moveSources.isEmpty())
            SelectionTransfer(app).run(initial) {}
            TransferController.update(TransferSnapshot());TransferController.inspect(app)
            assertFalse(TransferController.state.value.interrupted);assertEquals(both,TransferController.state.value.moveSources.map {it.id}.toSet())
        } finally {TransferController.update(before)}
    }
    // Nach einem Prozessende sind Tausende offen und eine Quelle vielleicht nicht abfragbar (Karte gezogen): die übrigen zählen trotzdem alle
    @Test fun everyDeletedOriginalIsRememberedHoweverLongTheLookupTakes()=runBlocking {
        val root=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root");fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(root,id).toString()
        app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()
        val nodes=(1L..50L).map {originals.documents["copy-$it"]=100+it;TransferNode(uri("gone-$it"),0,"$it.jpg","image/jpeg",0,uri("copy-$it"),removed=true,media=media(it).id)}
        val unknown=TransferNode("content://luma.gone/document/x",0,"x.jpg","image/jpeg",0,uri("copy-1"),deleting=true,media=media(99).id)
        originals.onLookup={org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))}
        try {
            assertTrue(ResumableTransfer(app) {}.remember(TransferTask(uri("root"),uri("target"),true,(listOf(unknown)+nodes).toMutableList())))
            assertEquals((1L..50L).associate {media(it).id to media(100+it).id},MovedMedia(app).pending())
        } finally {originals.onLookup=null;app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()}
    }
    // Ordner verschieben, Prozessende beim Löschen, dann verwerfen: die Zuordnung der schon gelöschten Originale bleibt
    @Test fun discardingAFolderMoveRemembersAlreadyDeletedOriginals()=runBlocking {
        val root=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root");fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(root,id).toString()
        app.getSharedPreferences("gimbo-moved",0).edit().clear().commit();val before=TransferController.state.value
        docs.addFolder("from","root","From");docs.add("a","from","A.jpg",byteArrayOf(1));docs.add("b","from","B.jpg",byteArrayOf(2))
        originals.add(31,byteArrayOf(2));originals.names[31]="B.jpg";originals.documents["b"]=31;originals.newDocuments=41;docs.blockedDeletes.add("a")
        assertTrue(runCatching {ResumableTransfer(app) {TransferJournal(app).write(it)}.run(TransferTask(uri("from"),uri("target"),true,sourceParent=uri("root"))) {}}.isFailure)
        // Wie nach einem Prozessende: der Lauf selbst konnte nichts mehr vermerken, auch nicht das letzte Löschen
        app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()
        TransferJournal(app).read()!!.let {task->task.nodes.filter {it.removed}.forEach {it.removed=false};TransferJournal(app).write(task)}
        try {TransferController.update(TransferSnapshot(interrupted=true));TransferController.discard(app)
            assertEquals(mapOf(media(31).id to media(41).id),MovedMedia(app).pending());assertNull(TransferJournal(app).read())
        } finally {TransferController.update(before);TransferJournal(app).delete();app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()}
    }
    @Test fun cloudSkipsUnchangedFilesAndKeepsChangedVersionsUntilDeletionReview()=runBlocking {
        val cloud=cloud();cloud.synchronize();assertEquals(2,cloud.records().size)
        cloud.synchronize();assertEquals(2,cloud.records().size)
        originals.files.getValue(1).writeBytes(byteArrayOf(7,8,9));cloud.synchronize()
        assertEquals(3,cloud.records().size);assertEquals(1,cloud.deletionReview().size)
        cloud.deleteConfirmed(cloud.deletionReview().map {it.first}.toSet())
        assertEquals(2,cloud.records().size);assertEquals(2,originals.files.size)
    }
    // Ziel im Gerätespeicher oder auf der SD-Karte: Android nimmt die Kopien in die Bibliothek auf, sie werden nicht selbst wieder gesichert
    @Test fun copiesInAFolderOnTheDeviceAreNotBackedUpAgain()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val folder=docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(app.getSharedPreferences("luma-cloud",0).getString("root",null)))).name
        fun index(first:Long) {var id=first;cloud.records().forEach {r->val file=docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(r.target)))
            if(originals.paths.keys.none {originals.names[it]==file.name}) {originals.add(id,file.file!!.readBytes());originals.names[id]=file.name;originals.paths[id]="Backup/$folder/";id++}}}
        index(20);cloud.synchronize()
        assertEquals(2,cloud.records().size);assertTrue(cloud.deletionReview().isEmpty())
        // Ein gelöschtes Original wird trotz seiner eigenen Kopie in der Bibliothek angeboten
        originals.files.remove(1L)!!.delete();assertEquals(listOf("Photo-1.jpg"),cloud.deletionReview().map {it.second})
    }
    @Test fun copiesBackedUpByMistakeCanBeRemoved()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val folder=docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(app.getSharedPreferences("luma-cloud",0).getString("root",null)))).name
        // Stand früherer Versionen: die Kopie wurde wie ein eigenes Foto gesichert
        originals.add(20,byteArrayOf(1,2,3));originals.names[20]="Photo-1.jpg";cloud.synchronize();assertEquals(3,cloud.records().size)
        originals.paths[20]="Backup/$folder/";cloud.synchronize()
        assertEquals(1,cloud.deletionReview().size);cloud.deleteConfirmed(cloud.deletionReview().map {it.first}.toSet())
        assertEquals(both.map {it}.toSet(),cloud.records().map {it.source}.toSet())
    }
    // Zugriff entzogen: MediaStore liefert dann einfach nichts, das ist keine erfolgreiche Sicherung
    @Test fun cloudBackupWithoutMediaAccessFails()=runBlocking {
        val cloud=cloud()
        shadowOf(app).denyPermissions(android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO)
        originals.files.clear()
        val failure=runCatching {cloud.synchronize()}.exceptionOrNull() as? de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.cloud_access_missing,failure?.messageRes);assertEquals(0L,cloud.status().lastSync)
    }
    // Verschieben gibt der Datei eine neue MediaStore-Adresse: ihre Kopie bleibt die Kopie, statt neu hochgeladen und zum Löschen angeboten zu werden
    @Test fun aMovedFileKeepsItsCloudCopy()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val before=cloud.records().single {it.source==media(1).uri.toString()};val copies=docs.records.keys.toSet()
        originals.files[9]=originals.files.remove(1L)!!;originals.names[9]="Photo-1.jpg"
        // Schon vor dem nächsten Abgleich nie zum Löschen angeboten
        assertTrue(cloud.deletionReview().isEmpty())
        cloud.synchronize()
        assertEquals(copies,docs.records.keys.toSet());assertTrue(cloud.deletionReview().isEmpty());assertEquals(2,cloud.records().size)
        assertEquals(before.target,cloud.records().single {it.source==media(9).uri.toString()}.target)
        // Gleicher Name, anderer Inhalt: keine Verwechslung, die neue Datei wird eigens gesichert
        originals.files.remove(9L)!!.delete();originals.add(10,byteArrayOf(9,9,9));originals.names[10]="Photo-1.jpg"
        cloud.synchronize()
        assertEquals(3,cloud.records().size);assertEquals(listOf(before.target),cloud.records().filter {it.source==media(9).uri.toString()}.map {it.target})
    }
    // Über „Dateien“ oder „Ordner verschieben“: die neue Bibliotheks-ID wird für Favoriten, Archiv und Alben gemerkt, auch bei einem Abbruch mittendrin
    @Test fun movingAFolderRemembersTheNewLibraryIds()=runBlocking {
        val root=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root");fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(root,id).toString()
        app.getSharedPreferences("gimbo-moved",0).edit().clear().commit()
        docs.addFolder("from","root","From");docs.add("a","from","A.jpg",byteArrayOf(1));docs.add("b","from","B.jpg",byteArrayOf(2))
        originals.add(31,byteArrayOf(2));originals.names[31]="B.jpg";originals.documents["b"]=31;originals.newDocuments=41;docs.blockedDeletes.add("a")
        val task=TransferTask(uri("from"),uri("target"),true,sourceParent=uri("root"))
        assertTrue(runCatching {ResumableTransfer(app) {TransferJournal(app).write(it)}.run(task) {}}.isFailure)
        assertEquals(mapOf(media(31).id to media(41).id),MovedMedia(app).pending())
        assertEquals(1_000_000L,MovedDates(app).all().getValue(media(41).id).first)
        docs.blockedDeletes.clear();originals.documents["a"]=30;originals.newDocuments=40
        ResumableTransfer(app) {}.run(TransferJournal(app).read()!!) {};TransferJournal(app).delete()
        assertEquals(media(40).id,MovedMedia(app).pending()[media(30).id])
        // Vor dem Umschreiben noch einmal verschoben: beide zeigen auf die neueste ID
        MovedMedia(app).record(mapOf(media(40).id to media(50).id))
        assertEquals(media(50).id,MovedMedia(app).pending()[media(30).id])
        MovedMedia(app).done(MovedMedia(app).pending());assertTrue(MovedMedia(app).pending().isEmpty())
    }
    @Test fun cloudDeletionNeedsFullPermissionsAndNeverDeletesUntrackedFiles()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val root=Uri.parse(app.getSharedPreferences("luma-cloud",0).getString("root",null))
        docs.add("foreign",DocumentsContract.getDocumentId(root),"Personal.jpg",byteArrayOf(42))
        originals.files.remove(1)?.delete()
        shadowOf(app).denyPermissions(*(if(android.os.Build.VERSION.SDK_INT>=33) arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)))
        assertTrue(cloud.deletionReview().isEmpty())
        shadowOf(app).grantPermissions(*(if(android.os.Build.VERSION.SDK_INT>=33) arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)))
        val review=cloud.deletionReview();assertEquals(1,review.size)
        cloud.deleteConfirmed(review.map {it.first}.toSet())
        assertTrue(docs.records.containsKey("foreign"));assertEquals(1,cloud.records().size)
    }
    // Prozessende mitten in einer Cloud-Kopie (Neustart, Update): die halbe Datei wird beim nächsten Lauf ersetzt statt als Leiche neben „(2)“ zu bleiben
    @Test fun aCloudCopyCutOffByProcessDeathIsReplaced()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val root=Uri.parse(app.getSharedPreferences("luma-cloud",0).getString("root",null))
        originals.add(3,byteArrayOf(7,8,9))
        docs.add("cut",DocumentsContract.getDocumentId(root),"Photo-3.jpg",byteArrayOf(7))
        app.getSharedPreferences("luma-cloud",0).edit().putString("inflight","Photo-3.jpg").commit()
        cloud.synchronize()
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg","Photo-3.jpg"),DocumentTools(app).children(root).map {it.name}.toSet())
        assertFalse(docs.records.containsKey("cut"))
        assertNull(app.getSharedPreferences("luma-cloud",0).getString("inflight",null))
    }
    // Ziel mitten im Kopieren weg (USB-Stick gezogen): der Rest lässt sich erst beim nächsten Lauf entfernen
    @Test fun aHalfCloudCopyThatCouldNotBeRemovedIsClearedByTheNextRun()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val root=Uri.parse(app.getSharedPreferences("luma-cloud",0).getString("root",null))
        originals.add(3,byteArrayOf(7,8,9));docs.corruptNewReads=true;docs.blockNewDeletes=true;docs.storedAs={it.replace('-','_')}
        cloud.synchronize()
        val half=docs.records.filterValues {it.name=="Photo_3.jpg"}.keys.single()
        docs.corruptNewReads=false;docs.storedAs={it}
        // Noch immer nicht löschbar: bleibt vorgemerkt
        docs.records.getValue(half).file!!.writeBytes(byteArrayOf(7));originals.files.remove(3L)!!.delete();cloud.synchronize();assertTrue(docs.records.containsKey(half))
        docs.blockNewDeletes=false;originals.add(3,byteArrayOf(7,8,9));cloud.synchronize()
        assertFalse(docs.records.containsKey(half))
        assertEquals(setOf("Photo-1.jpg","Photo-2.jpg","Photo-3.jpg"),DocumentTools(app).children(root).map {it.name}.toSet())
        assertFalse(app.getSharedPreferences("luma-cloud",0).contains("leftovers"))
    }
    @Test fun externallyChangedOrRenamedCloudCopiesAreProtected()=runBlocking {
        val cloud=cloud();cloud.synchronize();originals.files.getValue(1).writeBytes(byteArrayOf(8,8,8));cloud.synchronize()
        val old=cloud.records().first {it.superseded}
        val record=docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(old.target)))
        record.name="Kept by user.jpg"
        assertTrue(runCatching {cloud.deleteConfirmed(setOf(old.id))}.isFailure)
        // Die Kopie gehört jetzt dem Nutzer: sie bleibt liegen, steht aber nicht mehr in jeder Prüfung
        assertTrue(record in docs.records.values);assertTrue(cloud.deletionReview().isEmpty())
        originals.files.getValue(2).writeBytes(byteArrayOf(9,9,9));cloud.synchronize()
        val changed=cloud.records().first {it.superseded};val file=docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(changed.target)))
        file.file!!.writeBytes(byteArrayOf(44))
        assertTrue(runCatching {cloud.deleteConfirmed(setOf(changed.id))}.isFailure)
        assertTrue(file in docs.records.values);assertTrue(cloud.deletionReview().isEmpty())
    }
    // Eine umbenannte Kopie darf das Löschen der übrigen bestätigten Kopien nicht abbrechen
    @Test fun oneRenamedCopyDoesNotStopTheOtherDeletions()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        originals.files.getValue(1).writeBytes(byteArrayOf(8,8,8));originals.files.getValue(2).writeBytes(byteArrayOf(7,7,7));cloud.synchronize()
        val old=cloud.records().filter {it.superseded}.sortedBy {it.name};assertEquals(2,old.size)
        docs.records.getValue(DocumentsContract.getDocumentId(Uri.parse(old[0].target))).name="Kept by user.jpg"
        val failure=runCatching {cloud.deleteConfirmed(old.map {it.id}.toSet())}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.cloud_conflict,failure.messageRes)
        // Auch wenn die Seite beim Drehen verschwunden ist: das Ergebnis steht danach in der Cloud-Karte
        assertEquals(de.luma.gallery.localization.localizedResources(app).getString(de.luma.gallery.R.string.cloud_conflict),cloud.status().message)
        assertTrue(cloud.records().none {it.superseded});assertTrue(docs.records.values.any {it.name=="Kept by user.jpg"})
        assertFalse(docs.records.containsKey(DocumentsContract.getDocumentId(Uri.parse(old[1].target))))
        // Danach erfolgreich gelöscht: die alte Fehlermeldung verschwindet
        app.getSharedPreferences("luma-cloud",0).getString("message",null)!!.let {message->
            originals.files.getValue(1).writeBytes(byteArrayOf(5,5,5));cloud.synchronize()
            app.getSharedPreferences("luma-cloud",0).edit().putString("message",message).putString("deleteMessage",message).commit()}
        cloud.deleteConfirmed(cloud.deletionReview().map {it.first}.toSet())
        assertEquals(null,cloud.status().message)
    }
    // Volles Cloud-Ziel: einmal „Speicher nicht verfügbar“ statt jede Datei als fehlgeschlagen zu zählen
    @Test fun aFullCloudTargetStopsWithStorageUnavailable()=runBlocking {
        val cloud=cloud();var opened=0
        docs.onOpenDocument={opened++;throw java.io.IOException("write failed: ENOSPC",android.system.ErrnoException("write",android.system.OsConstants.ENOSPC))}
        try {
            val failure=runCatching {cloud.synchronize()}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
            assertEquals(de.luma.gallery.R.string.storage_unavailable,failure.messageRes)
            assertEquals(1,opened)
        } finally {docs.onOpenDocument=null}
    }
    @Test fun retentionOnlyAppliesToRecordedMediaAndCanBeCancelled() {
        val policy=TrashRetention(app);val a=media(1);val b=media(2)
        policy.record(listOf(a),2,1000)
        assertTrue(policy.due(listOf(TrashMedia(a),TrashMedia(b)),1000+86_400_000).isEmpty())
        assertEquals(listOf(a),policy.due(listOf(TrashMedia(a),TrashMedia(b)),1000+2*86_400_000))
        policy.forget(listOf(a));assertTrue(policy.due(listOf(TrashMedia(a)),Long.MAX_VALUE-1).isEmpty())
    }
    @Test fun retentionDeadlinesArePrunedOnceMediaLeftTheTrashElsewhere() {
        val policy=TrashRetention(app);val a=media(1);val b=media(2)
        policy.record(listOf(a,b),2,1000)
        policy.prune(listOf(b),0);assertNotNull(policy.deadline(a))
        policy.prune(listOf(b),Long.MAX_VALUE);assertNull(policy.deadline(a));assertNotNull(policy.deadline(b))
    }
    @Test fun selectionJournalIsRecoveredFromItsBackupFile() {
        SelectionJournal(app).write(task());val base=File(app.filesDir,"luma-selection-transfer.json")
        assertTrue(base.renameTo(File(base.path+".bak")));assertEquals(2,SelectionJournal(app).read()!!.copies.size)
    }
    @Test fun copiesReadUnredactedOriginalsWhenLocationAccessIsGranted()=runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        originals.located[1]=File.createTempFile("gallery-located-",".jpg",app.cacheDir).apply {writeBytes(byteArrayOf(1,2,3,77))}
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        val copied=DocumentTools(app).children(DocumentTools(app).root(tree)).first {it.name=="Photo-1.jpg"}
        assertArrayEquals(byteArrayOf(1,2,3,77),docs.records.getValue(DocumentsContract.getDocumentId(copied.uri)).file!!.readBytes())
        assertEquals(2,SelectionTransfer(app).verifyMove(both).verified.size)
        val cloud=cloud();cloud.synchronize()
        assertTrue(cloud.records().any {it.source==media(1).uri.toString() && it.size==4L})
    }
    @Test fun cloudCopiesWithoutLocationAreRedoneOnceAccessIsGranted()=runBlocking {
        originals.located[1]=File.createTempFile("gallery-located-",".jpg",app.cacheDir).apply {writeBytes(byteArrayOf(1,2,3,77))}
        val cloud=cloud();cloud.synchronize()
        fun active(id:Long)=cloud.records().single {!it.superseded && it.source==media(id).uri.toString()}
        assertTrue(active(1).redacted);assertEquals(3L,active(1).size)
        cloud.synchronize();assertEquals(2,cloud.records().size)
        // Nach der Freigabe einmal mit Standort neu sichern; die Kopie ohne Standort wird ersetzt, nicht als Dublette behalten.
        // Ein Foto ohne Standort bleibt, wie es ist
        val old=active(1).target
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        cloud.synchronize()
        assertFalse(active(1).redacted);assertEquals(4L,active(1).size)
        assertFalse(active(2).redacted);assertEquals(2,cloud.records().size)
        assertNull(DocumentTools(app).find(Uri.parse(old)))
    }
    // Volles Ledger und ein Anbieter, der das Löschen verweigert: die alte Kopie darf nicht zusätzlich als alte Fassung bleiben, sonst wäre das Ledger danach unlesbar
    @Test fun replacingALocationlessCopyNeverOverfillsTheLedger()=runBlocking {
        originals.located[1]=File.createTempFile("gallery-located-",".jpg",app.cacheDir).apply {writeBytes(byteArrayOf(1,2,3,77))}
        val cloud=cloud();cloud.synchronize()
        val old=cloud.records().single {it.source==media(1).uri.toString()}.target
        docs.blockedDeletes+=DocumentsContract.getDocumentId(Uri.parse(old))
        val file=File(app.filesDir,"luma-cloud-ledger.json");val ledger=legacyLedger(cloud.records())
        // Platzhalter mit fehlender Kopie zu einem vorhandenen Foto: bleiben im Ledger, bis es voll ist
        while(ledger.length()<CloudBackup.MAX_LEDGER) ledger.put(org.json.JSONObject().put("id","pad-${ledger.length()}").put("source",media(2).uri.toString())
            .put("target","content://luma.test.docs/document/pad").put("name","Pad").put("hash","0").put("size",1))
        file.writeText(ledger.toString())
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        cloud.synchronize()
        val records=cloud.records()
        assertTrue(records.size<=CloudBackup.MAX_LEDGER)
        assertFalse(records.single {it.source==media(1).uri.toString()}.redacted)
    }
    // Volles Ledger: macht ein neues Foto den Eintrag des verschobenen frei, wird das verschobene neu gesichert statt still übergangen
    @Test fun aMovedFileIsNeverSkippedWhenTheLedgerIsFull()=runBlocking {
        val cloud=cloud();app.getSharedPreferences("luma-cloud",0).edit().putBoolean("mirror",false).commit();cloud.synchronize()
        // Die neuen sind kleiner und kommen deshalb zuerst an die Reihe
        originals.add(10,byteArrayOf(9));originals.add(3,byteArrayOf(8));originals.files[9]=originals.files.remove(1L)!!;originals.names[9]="Photo-1.jpg"
        val file=File(app.filesDir,"luma-cloud-ledger.json");val real=legacyLedger(cloud.records());val ledger=org.json.JSONArray()
        while(ledger.length()<CloudBackup.MAX_LEDGER-real.length()) ledger.put(org.json.JSONObject().put("id","pad-${ledger.length()}").put("source",media(2).uri.toString())
            .put("target","content://luma.test.docs/document/pad").put("name","Pad").put("hash","0").put("size",1))
        for(n in 0 until real.length()) ledger.put(real.get(n))
        file.writeText(ledger.toString())
        cloud.synchronize();val sources=cloud.records().map {it.source}
        val skipped=cloud.status().message?.takeIf {"100.000" in it || "100,000" in it}?.substringBefore(' ')?.toInt() ?: 0
        // Nur ein Platz war frei: was nicht hineinpasst, muss als übersprungen gemeldet sein
        assertEquals(sources.count {it in listOf(3L,9L,10L).map {id->media(id).uri.toString()}},3-skipped)
    }
    // Liste, wie sie bis 2.50 als JSON-Datei gespeichert war
    private fun legacyLedger(records:List<CloudRecord>)=org.json.JSONArray(records.map {org.json.JSONObject().put("id",it.id).put("source",it.source).put("target",it.target).put("name",it.name).put("hash",it.hash)
        .put("size",it.size).put("old",it.superseded).put("cloudName",it.cloudName).put("modified",it.modified).put("volume",it.volume).put("redacted",it.redacted)})
    @Test fun theOldLedgerFileMovesIntoTheDatabaseWithoutLosingAnything()=runBlocking {
        val cloud=cloud();cloud.synchronize();originals.files.getValue(1).writeBytes(byteArrayOf(8,8,8));cloud.synchronize()
        val before=cloud.records();assertEquals(3,before.size)
        val file=File(app.filesDir,"luma-cloud-ledger.json");file.writeText(legacyLedger(before).toString());app.deleteDatabase("gimbo-cloud.db")
        assertEquals(before,cloud.records());assertFalse(file.exists())
        // Danach gilt nur noch die Datenbank
        assertEquals(before,cloud.records())
    }
    // Neuer Sicherungsordner gewählt, der alte liegt noch im Gerätespeicher: seine Kopien sind keine neuen Fotos, außer das Original ist weg
    @Test fun copiesInAFormerBackupFolderAreOnlyBackedUpWhenTheirOriginalIsGone()=runBlocking {
        originals.add(20,byteArrayOf(1,2,3));originals.names[20]="Photo-1.jpg";originals.paths[20]="Backup/Gimbo-Galerie-Backup-0123abcd/"
        originals.add(21,byteArrayOf(6,6,6));originals.names[21]="Only.jpg";originals.paths[21]="Backup/Gimbo-Galerie-Backup-0123abcd/"
        val cloud=cloud();cloud.synchronize()
        assertEquals(setOf(1L,2L,21L).map {media(it).uri.toString()}.toSet(),cloud.records().map {it.source}.toSet())
    }
    // Prozessende genau beim Löschen der alten Kopie: die neue muss schon verzeichnet sein, sonst läge sie danach doppelt
    @Test fun theNewCopyIsRecordedBeforeTheOldOneIsDeleted()=runBlocking {
        originals.located[1]=File.createTempFile("gallery-located-",".jpg",app.cacheDir).apply {writeBytes(byteArrayOf(1,2,3,77))}
        val cloud=cloud();cloud.synchronize()
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        var atDelete:List<CloudRecord>?=null;docs.onDelete={if(atDelete==null) atDelete=CloudLedger(app).read()}
        cloud.synchronize()
        assertTrue(atDelete!!.any {it.source==media(1).uri.toString() && !it.redacted && !it.superseded})
        assertEquals(2,cloud.records().size)
    }
    // Ohne Aufnahmezeit in der Datei bekommt eine verschobene Kopie von Android das heutige Datum: sie behält in der Galerie ihr altes
    @Test fun movedMediaWithoutACaptureDateKeepTheirDate()=runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val initial=task(true);SelectionJournal(app).write(initial);SelectionTransfer(app).run(initial) {}
        SelectionJournal(app).read()!!.copies.forEachIndexed {i,c->originals.documents[DocumentsContract.getDocumentId(Uri.parse(c.target))]=50L+i}
        originals.files.remove(1L)!!.delete();SelectionTransfer(app).movedIds(emptySet())
        val copy=media(50).copy(name="Photo-1.jpg",timestamp=9000,takenKnown=false);val dates=MovedDates(app).all()
        assertEquals(1000L,MovedDates.apply(copy,dates).timestamp)
        // Andere Datei unter derselben ID oder eigene Aufnahmezeit: nichts ändern
        assertEquals(9000L,MovedDates.apply(copy.copy(name="Other.jpg"),dates).timestamp)
        assertEquals(9000L,MovedDates.apply(copy.copy(takenKnown=true),dates).timestamp)
        originals.add(50,byteArrayOf(1,2,3));originals.names[50]="Photo-1.jpg";originals.untaken+=50L
        assertEquals(1000L,GalleryRepository(app).loadLibrary().single {it.id==media(50).id}.timestamp)
        // Kopie heißt anders als geplant: gemerkt wird der wirkliche Name. Hat sie eine Aufnahmezeit, wird nichts gemerkt
        originals.names[50]="Photo-1 (2).jpg";SelectionTransfer(app).movedIds(emptySet())
        assertEquals(1000L to "Photo-1 (2).jpg",MovedDates(app).all()[media(50).id])
        MovedDates(app).record(mapOf("new" to (5L to "A.jpg")),setOf(media(50).id));assertEquals(setOf("new"),MovedDates(app).all().keys)
        originals.untaken-=50L;SelectionTransfer(app).movedIds(emptySet());assertEquals(setOf("new"),MovedDates(app).all().keys)
    }
    @Test fun aBackupFolderInsideAVeryFullParentStillWorks()=runBlocking {
        repeat(5001) {docs.addFolder("full-$it","target","Ordner $it")}
        val cloud=cloud();cloud.synchronize();assertEquals(2,cloud.records().size)
        cloud.synchronize();cloud.choose(tree)
        assertNotNull(app.getSharedPreferences("luma-cloud",0).getString("root",null))
    }
    @Test fun choosingTheSameFolderAgainReplacesADeletedBackupRoot()=runBlocking {
        val cloud=cloud();cloud.synchronize()
        val prefs=app.getSharedPreferences("luma-cloud",0);val root=DocumentsContract.getDocumentId(Uri.parse(prefs.getString("root",null)))
        docs.records.entries.removeAll {it.key==root || it.value.parent==root}
        assertTrue(runCatching {cloud.synchronize()}.isFailure)
        cloud.choose(tree);assertNull(prefs.getString("root",null));assertTrue(cloud.records().isEmpty())
        cloud.synchronize();assertEquals(2,cloud.records().size)
    }
    // Andere App dreht nur über die Orientierung und behält Änderungszeit und Größe: die alte Kachel zählt nicht mehr
    @Test fun aRotationWithTheSameDateAndSizeNeedsANewTile()=runBlocking {
        suspend fun photo()=GalleryRepository(app).loadLibrary().single {it.id==media(1).id}
        originals.modified[1]=100;val before=photo();assertEquals("100-3",TileCache.stamp(before))
        originals.turned[1]=90;val turned=photo()
        assertEquals(before.dateModified to before.size,turned.dateModified to turned.size)
        assertNotEquals("Bibliothek gilt als geändert",before,turned);assertNotEquals(TileCache.key(before),TileCache.key(turned))
        val folder=File(app.cacheDir,"tiles-turned");val cache=TileCache(folder)
        try {
            val old=cache.file("1",TileCache.stamp(before),300,300).apply {parentFile!!.mkdirs();writeText("x")}
            assertNull(cache.find("1",TileCache.stamp(turned),300,300))
            cache.keepOnly(setOf(TileCache.key(turned)));assertFalse(old.exists())
        } finally {folder.deleteRecursively()}
    }
    class OriginalProvider:ContentProvider() {
        val files=linkedMapOf<Long,File>()
        val located=linkedMapOf<Long,File>()
        val trashed=mutableSetOf<Long>()
        val modified=mutableMapOf<Long,Long>()
        val turned=mutableMapOf<Long,Int>()
        val broken=mutableSetOf<Long>()
        // Dokument-ID → MediaStore-ID, für MediaStore.getMediaUri
        val documents=mutableMapOf<String,Long>();var onLookup:(()->Unit)?=null
        var newDocuments:Long?=null // ID, unter der neu angelegte Dokumente in der Bibliothek stehen
        val names=mutableMapOf<Long,String>()
        val paths=mutableMapOf<Long,String>()
        override fun call(method:String,arg:String?,extras:android.os.Bundle?):android.os.Bundle? {
            @Suppress("DEPRECATION") val uri=extras?.getParcelable<Uri>("uri") ?: return null
            onLookup?.invoke()
            return android.os.Bundle().apply {(documents[DocumentsContract.getDocumentId(uri)] ?: newDocuments?.takeIf {DocumentsContract.getDocumentId(uri).startsWith("new-")})?.let {putParcelable("uri",uri(it))}}
        }
        val untaken=mutableSetOf<Long>() // ohne Aufnahmezeit
        var opens=0
        var onOpen:((Long)->Unit)?=null
        fun add(id:Long,bytes:ByteArray) {files[id]=File.createTempFile("gallery-source-", ".jpg",RuntimeEnvironment.getApplication().cacheDir).apply {writeBytes(bytes)}}
        override fun onCreate()=true
        override fun getType(uri:Uri)="image/jpeg"
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {val id=uri.lastPathSegment!!.toLong();opens++;onOpen?.invoke(id);if(id in broken) throw java.io.FileNotFoundException()
            return ParcelFileDescriptor.open((if(uri.getQueryParameter("requireOriginal")=="1") located[id] else null) ?: files.getValue(id),ParcelFileDescriptor.MODE_READ_ONLY)}
        override fun query(uri:Uri,projection:Array<out String>?,queryArgs:android.os.Bundle?,signal:android.os.CancellationSignal?):Cursor? {
            val id=uri.lastPathSegment?.toLongOrNull()
            if(id!=null && id in trashed && queryArgs?.getInt(android.provider.MediaStore.QUERY_ARG_MATCH_TRASHED)!=android.provider.MediaStore.MATCH_INCLUDE) return MatrixCursor(projection?:arrayOf("_id"))
            return super.query(uri,projection,queryArgs,signal)
        }
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):Cursor {
            val columns=projection?:arrayOf("_id")
            val cursor=MatrixCursor(columns)
            if(uri.pathSegments.contains("video")) return cursor
            val id=uri.lastPathSegment?.toLongOrNull()
            files.filterKeys {id==null || it==id}.forEach { (key,file)->cursor.addRow(columns.map {column->when(column) {
                "_id"->key;"_display_name"->(names[key] ?: "Photo-$key.jpg");"_size"->file.length();"date_added"->1000L;"datetaken"->(if(key in untaken) 0L else 1000000L);
                "relative_path"->(paths[key] ?: "Pictures/Camera/");"bucket_display_name"->"Camera";"date_modified"->(modified[key] ?: 0L);"volume_name"->"external_primary";"orientation"->(turned[key] ?: 0);else->0L
            }}) }
            return cursor
        }
        override fun insert(uri:Uri,values:ContentValues?):Uri?=null
        override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=0
        override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
        companion object {fun uri(id:Long)=Uri.parse("content://media/external/images/media/$id")}
    }
}
