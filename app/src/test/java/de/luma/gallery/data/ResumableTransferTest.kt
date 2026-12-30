package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.net.Uri
import android.provider.DocumentsContract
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
class ResumableTransferTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var provider: DocumentToolsTest.TestProvider
    private val tree get()=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root")
    private fun uri(id: String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    @Before fun setup(){val app=context;provider=DocumentToolsTest.TestProvider().apply{attachInfo(app,ProviderInfo().apply{authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=Manifest.permission.MANAGE_DOCUMENTS;writePermission=Manifest.permission.MANAGE_DOCUMENTS})};ShadowContentResolver.registerProviderInternal("luma.test.docs",provider);TransferJournal(context).delete()}
    @After fun cleanup(){TransferJournal(context).delete();provider.folder.deleteRecursively()}
    private fun task(source: String="source",move: Boolean=false)=TransferTask(uri(source).toString(),uri("target").toString(),move,sourceParent=uri("root").toString())
    private fun engine()=ResumableTransfer(context){TransferJournal(context).write(it)}
    @Test fun restartAfterReservedDestinationReusesItAndVerifiesContent()=runBlocking {
        val task=task();var stopped=false
        assertTrue(runCatching {ResumableTransfer(context){TransferJournal(context).write(it);if(it.nodes.singleOrNull()?.target!=null && !stopped){stopped=true;throw java.io.IOException()}}.run(task){} }.isFailure)
        assertEquals(1,DocumentTools(context).children(uri("target")).size)
        engine().run(TransferJournal(context).read()!!){}
        assertEquals(1,DocumentTools(context).children(uri("target")).size)
        assertTrue(provider.records.containsKey("source"))
        val restored=TransferJournal(context).read()!!;assertNotNull(restored.nodes.single().hash)
    }
    // Anbieter meldet dauerhaft eine andere Größe als den Inhalt: die Kopie gelingt, statt bei jedem Versuch „Quelle geändert“
    @Test fun aSourceWithAWrongReportedSizeStillCopies()=runBlocking {
        provider.reportedSizes["source"]=999_999
        engine().run(task()){}
        assertNotNull(TransferJournal(context).read()?.nodes?.single()?.hash ?: DocumentTools(context).children(uri("target")).single())
    }
    // Verschieben mit abweichender Länge: die Quelle wird danach gelöscht, also nur mit vollständig gelesener Datei
    @Test fun aMoveWithAWrongReportedSizeIsNotFinished()=runBlocking {
        provider.reportedSizes["source"]=999_999
        assertTrue(runCatching {engine().run(task(move=true)){} }.isFailure)
        assertTrue("source" in provider.records)
    }
    // Zielanbieter nennt für dieselbe Datei einen anderen Typ (DNG, HEIC): der Inhalt zählt
    @Test fun aTargetReportingAnotherTypeStillCopies()=runBlocking {
        provider.targetMime="image/x-other"
        engine().run(task()){};assertNotNull(TransferJournal(context).read()!!.nodes.single().hash)
    }
    @Test fun aFreshCopyReadsSourceAndTargetOnlyOnce()=runBlocking {
        engine().run(task()){}
        // Quelle beim Kopieren gehasht, Ziel einmal geprüft: große Ordner von langsamen Speichern nicht mehrfach lesen
        assertEquals(1,provider.reads["source"])
        assertEquals(listOf(1),provider.reads.filterKeys{it.startsWith("new-")}.values.toList())
        assertNotNull(TransferJournal(context).read()?.nodes?.single()?.hash ?: DocumentTools(context).children(uri("target")).single())
    }
    @Test fun partiallyDeletedFolderResumesWithoutRecopyingOrRecursivelyDeleting()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2));provider.blockedDeletes.add("a")
        assertTrue(runCatching{engine().run(task("folder",true)){} }.isFailure)
        assertFalse(provider.records.containsKey("b"));assertTrue(provider.records.containsKey("a"))
        val targets=provider.records.keys.filter{it.startsWith("new-")}.toSet()
        provider.blockedDeletes.clear();engine().run(TransferJournal(context).read()!!){}
        assertFalse(provider.records.containsKey("folder"));assertEquals(targets,provider.records.keys.filter{it.startsWith("new-")}.toSet())
    }
    // Noch nicht kopierte Quelle in der Pause gelöscht: wahrer Grund, keine leere Datei im Ziel
    @Test fun aSourceDeletedDuringAPausedMoveIsNamedAndLeavesNoEmptyFile()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2))
        val task=task("folder",true)
        try {engine().run(task){if(it.phase==DocumentTransferPhase.COPYING && it.completed==2) throw CancellationException()};fail()} catch(_:CancellationException) {}
        val open=TransferJournal(context).read()!!;provider.records.remove(DocumentsContract.getDocumentId(Uri.parse(open.nodes[2].source)))
        val failure=runCatching {engine().run(open){}}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.folder_source_changed,failure.messageRes)
        assertTrue(provider.records.filterKeys {it.startsWith("new-")}.values.none {it.file?.length()==0L})
    }
    @Test fun lossBetweenProviderDeletionAndJournalCommitReconcilesDeleteIntent()=runBlocking {
        val task=task(move=true);var failed=false
        assertTrue(runCatching{ResumableTransfer(context){if(it.nodes.singleOrNull()?.removed==true && !failed){failed=true;throw java.io.IOException()} else TransferJournal(context).write(it)}.run(task){} }.isFailure)
        assertFalse(provider.records.containsKey("source"));val checkpoint=TransferJournal(context).read()!!;assertTrue(checkpoint.nodes.single().deleting);assertFalse(checkpoint.nodes.single().removed)
        engine().run(checkpoint){};assertTrue(checkpoint.nodes.single().removed)
    }
    @Test fun changedSourceOrDamagedCopyBlocksRemainingDeletesOnResume()=runBlocking {
        provider.failDeleteSource=true;assertTrue(runCatching{engine().run(task(move=true)){} }.isFailure)
        provider.failDeleteSource=false;provider.records.getValue("source").file!!.writeBytes(byteArrayOf(42))
        assertTrue(runCatching{engine().run(TransferJournal(context).read()!!){} }.isFailure);assertTrue(provider.records.containsKey("source"))
    }
    @Test fun newChildBeforeResumeKeepsEveryRemainingOriginal()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.blockedDeletes.add("a")
        assertTrue(runCatching{engine().run(task("folder",true)){} }.isFailure)
        provider.add("newchild","folder","Late.jpg",byteArrayOf(8));provider.blockedDeletes.clear()
        assertTrue(runCatching{engine().run(TransferJournal(context).read()!!){} }.isFailure)
        assertTrue(provider.records.containsKey("a"));assertTrue(provider.records.containsKey("newchild"))
    }
    @Test fun aCopyFinishesWhenTheSourceFolderChangesAfterwards()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2))
        var changed=false
        // Kommt nach dem Kopieren ein Bild dazu oder verschwindet eines, bleibt die fertige Kopie gültig
        engine().run(task("folder")){p->if(p.phase==DocumentTransferPhase.VERIFYING && !changed){changed=true;provider.add("late","folder","Late.jpg",byteArrayOf(3));provider.records.remove("b")}}
        assertTrue(TransferJournal(context).read()!!.verified)
        assertTrue(provider.records.containsKey("a"));assertTrue(provider.records.containsKey("late"))
    }
    // Beim Kopieren gelöscht: der Rest wird fertig, statt dass jede Wiederaufnahme an der fehlenden Datei scheitert
    @Test fun aCopyResumesWithoutFilesDeletedMeanwhile()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2));provider.add("c","folder","C.jpg",byteArrayOf(3))
        provider.addFolder("sub","folder","Sub");provider.add("d","sub","D.jpg",byteArrayOf(4))
        assertTrue(runCatching{engine().run(task("folder")){p->if(p.phase==DocumentTransferPhase.COPYING && p.name=="Sub") throw CancellationException()} }.isFailure)
        listOf("b","d","sub").forEach{provider.records.remove(it)}
        val resumed=TransferJournal(context).read()!!;engine().run(resumed){}
        assertEquals(setOf("B.jpg","Sub","D.jpg"),resumed.nodes.filter{it.skipped}.map{it.name}.toSet())
        val copied=DocumentTools(context).children(uri("target")).single();assertEquals(setOf("A.jpg","C.jpg"),DocumentTools(context).children(copied.uri).map{it.name}.toSet())
        assertEquals(resumed.nodes.map{it.skipped},TransferTask.read(resumed.json()).nodes.map{it.skipped})
        // Fehlt der ganze Quellordner, ist das kein Erfolg
        provider.records.keys.removeAll(setOf("folder","a","c"))
        assertTrue(runCatching{engine().run(task("folder")){} }.isFailure)
    }
    @Test fun aSourceThatGrowsWhileCopyingIsNotAcceptedAsVerified()=runBlocking {
        var opened=0
        // 1. Quelle lesen, 2. Ziel schreiben, 3. Ziel prüfen: dann ist die Quelle schon länger als das Gelesene
        provider.onOpenDocument={opened++;if(opened==3) provider.records.getValue("source").file!!.appendBytes(byteArrayOf(7,7,7))}
        val failure=runCatching{engine().run(task()){} }.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.copy_source_changed,(failure as? de.luma.gallery.localization.ResourceFailure)?.messageRes)
        assertNull(TransferJournal(context).read()!!.nodes.single().hash)
        provider.onOpenDocument=null
        engine().run(TransferJournal(context).read()!!){}
        assertEquals(200_003L,TransferJournal(context).read()!!.nodes.single().size)
    }
    @Test fun pauseAfterOneCopyRetainsCheckpointAndResumesOtherFiles()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2))
        assertTrue(runCatching{engine().run(task("folder")){p->if(p.phase==DocumentTransferPhase.COPYING && p.completed==2)throw CancellationException()} }.isFailure)
        val previous=TransferJournal(context).read()!!;val completed=previous.nodes.count{it.hash!=null};assertEquals(1,completed)
        engine().run(previous){};assertEquals(2,previous.nodes.count{it.hash!=null});assertTrue(provider.records.containsKey("a"));assertTrue(provider.records.containsKey("b"))
    }
    @Test fun journalRejectsBadParentsUrisHashesAndDeleteStates(){
        val valid=task().apply{nodes+=TransferNode(uri("source").toString(),-1,"Photo.jpg","image/jpeg",0)}
        assertEquals(valid,TransferTask.read(valid.json()))
        assertTrue(runCatching{TransferTask.read(org.json.JSONObject(valid.json()).put("source","https://bad/source").toString())}.isFailure)
        assertTrue(runCatching{TransferTask.read(valid.json().replace("\"parent\":-1","\"parent\":0"))}.isFailure)
        valid.nodes.single().deleting=true;assertTrue(runCatching{TransferTask.read(valid.json())}.isFailure)
    }
    // Ziel ist der Ordner, in dem die Datei schon liegt: weder „(2)“ noch gelöschtes Original
    @Test fun movingIntoTheSameFolderLeavesTheFileAlone()=runBlocking {
        engine().run(task(move=true).copy(destination=uri("root").toString())){}
        assertTrue(provider.records.containsKey("source"));assertTrue(provider.records.keys.none{it.startsWith("new-")})
    }
    @Test fun targetInsideSourceIsRejectedBeforeAnyDestinationIsCreated()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.addFolder("inner","folder","Inner")
        val task=task("folder").copy(destination=uri("inner").toString())
        assertTrue(runCatching{engine().run(task){} }.isFailure);assertTrue(provider.records.keys.none{it.startsWith("new-")})
    }
    @Test fun reparentedSourceDuringPauseStopsInsteadOfDeletingItsNewLocation()=runBlocking {
        provider.failDeleteSource=true
        assertTrue(runCatching{engine().run(task(move=true)){} }.isFailure)
        provider.addFolder("outside","root","Outside")
        provider.records["source"]=provider.records.getValue("source").copy(parent="outside")
        provider.failDeleteSource=false
        assertTrue(runCatching{engine().run(TransferJournal(context).read()!!){} }.isFailure)
        assertTrue(provider.records.containsKey("source"))
        assertEquals("outside",provider.records.getValue("source").parent)
    }
    // Liegt nach dem Abbruch eine fremde Datei unter dem vorgemerkten Namen (Sync, Nutzer), bleibt sie unberührt
    @Test fun aForeignFileUnderAPlannedNameIsNeitherAdoptedNorDiscarded()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1,2))
        assertTrue(runCatching{ResumableTransfer(context){if(it.nodes.any{n->n.hash!=null})throw java.io.IOException() else TransferJournal(context).write(it)}.run(task("folder")){} }.isFailure)
        val saved=TransferJournal(context).read()!!
        val planned=provider.records.entries.single{it.key.startsWith("new-") && it.value.name=="A.jpg"}
        planned.value.file!!.writeBytes(byteArrayOf(7))
        assertTrue(TransferController.partialTargets(context,saved).isEmpty())
        engine().run(saved){}
        assertArrayEquals(byteArrayOf(7),planned.value.file!!.readBytes())
    }
    // Kopie fertig, aber noch nicht vermerkt, und die Quelle danach gelöscht: die Kopie ist die einzige und bleibt
    @Test fun aCopyWhoseSourceIsGoneSurvivesResumingAndDiscarding()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1,2));provider.add("b","folder","B.jpg",byteArrayOf(3))
        engine().run(task("folder")){}
        val saved=TransferJournal(context).read()!!;saved.verified=false
        val node=saved.nodes.single{it.name=="A.jpg"};node.hash=null
        val copy=DocumentsContract.getDocumentId(Uri.parse(node.target))
        assertEquals(listOf(node.target),TransferController.partialTargets(context,saved))
        provider.records.remove("a")
        assertTrue(TransferController.partialTargets(context,saved).isEmpty())
        engine().run(saved){}
        assertArrayEquals(byteArrayOf(1,2),provider.records.getValue(copy).file!!.readBytes())
        // Eine leere, nur angelegte Datei darf weg
        node.target=uri(copy).toString();provider.records.getValue(copy).file!!.writeBytes(ByteArray(0))
        assertEquals(1,TransferController.partialTargets(context,saved).size)
    }
    @Test fun lossOfTheJournalAfterCreatingFilesAdoptsThemByTheirPlannedNames()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2))
        provider.add("taken","target","Folder",byteArrayOf(3))
        var writes=0
        // Journal geht nach dem Anlegen verloren: nur Stände ohne fertige Kopie erreichen die Platte
        assertTrue(runCatching{ResumableTransfer(context){if(it.nodes.any{n->n.hash!=null})throw java.io.IOException() else {writes++;TransferJournal(context).write(it)}}.run(task("folder")){} }.isFailure)
        val saved=TransferJournal(context).read()!!
        assertEquals(listOf("Folder (2)","A.jpg","B.jpg"),saved.nodes.map{it.targetName});assertEquals(listOf(null,null),saved.nodes.drop(1).map{it.target})
        // Ein Journal je Ordner, nicht je Datei
        assertTrue(writes<=4)
        val created=provider.records.keys.filter{it.startsWith("new-")}.toSet();assertEquals(3,created.size)
        // Verwerfen fände die angelegten, aber noch nicht vermerkten Dateien über ihren Namen
        assertEquals(setOf("A.jpg","B.jpg"),TransferController.partialTargets(context,saved).map{provider.records.getValue(DocumentsContract.getDocumentId(Uri.parse(it))).name}.toSet())
        // Ist die Quelle fort (vom Nutzer selbst verschoben), wird die gleichnamige Datei nie gelöscht
        val source=provider.records.remove("b")!!
        assertEquals(setOf("A.jpg"),TransferController.partialTargets(context,saved).map{provider.records.getValue(DocumentsContract.getDocumentId(Uri.parse(it))).name}.toSet())
        provider.records["b"]=source
        engine().run(saved){}
        assertEquals(created,provider.records.keys.filter{it.startsWith("new-")}.toSet())
        val copies=provider.records.filterKeys{it in created}.values.filter{it.file!=null}.associate{it.name to it.file!!.readBytes().toList()}
        assertEquals(mapOf("A.jpg" to listOf<Byte>(1),"B.jpg" to listOf<Byte>(2)),copies)
        assertTrue(TransferJournal(context).read()!!.nodes.all{it.target!=null && (it.directory || it.hash!=null)})
    }
    // Unterordner angelegt, aber noch nicht vermerkt (Journal nur alle 2 s): beim Fortsetzen derselbe Ordner, kein zweiter „Sub (1)“
    @Test fun aCreatedButUnrecordedSubfolderIsAdoptedOnResume()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.addFolder("sub","folder","Sub");provider.add("a","sub","A.jpg",byteArrayOf(1))
        provider.addFolder("dest","target","Folder");provider.addFolder("made","dest","Sub")
        val task=task("folder").apply {
            nodes+=TransferNode(uri("folder").toString(),-1,"Folder",DocumentsContract.Document.MIME_TYPE_DIR,0,target=uri("dest").toString(),targetName="Folder")
            nodes+=TransferNode(uri("sub").toString(),0,"Sub",DocumentsContract.Document.MIME_TYPE_DIR,0,targetName="Sub")
            nodes+=TransferNode(uri("a").toString(),1,"A.jpg","image/jpeg",0,targetName="A.jpg")
        }
        engine().run(task){}
        assertEquals(uri("made").toString(),task.nodes[1].target)
        assertEquals(listOf("Sub"),provider.records.values.filter{it.parent=="dest"}.map{it.name})
    }
    @Test fun plannedNameNeverAdoptsAFileThatAnotherEntryAlreadyOwns()=runBlocking {
        provider.addFolder("folder","root","Folder");provider.add("a","folder","A.jpg",byteArrayOf(1));provider.add("b","folder","B.jpg",byteArrayOf(2))
        // Der Anbieter hat die Kopie von A beim Anlegen "B.jpg" genannt
        provider.addFolder("dest","target","Folder");provider.add("existing","dest","B.jpg",byteArrayOf())
        val task=task("folder").apply {
            nodes+=TransferNode(uri("folder").toString(),-1,"Folder",DocumentsContract.Document.MIME_TYPE_DIR,0,target=uri("dest").toString(),targetName="Folder")
            nodes+=TransferNode(uri("a").toString(),0,"A.jpg","image/jpeg",0,target=uri("existing").toString(),targetName="B.jpg")
            nodes+=TransferNode(uri("b").toString(),0,"B.jpg","image/jpeg",0,targetName="B.jpg")
        }
        engine().run(task){}
        assertNotEquals(task.nodes[1].target,task.nodes[2].target)
        assertArrayEquals(byteArrayOf(1),provider.records.getValue("existing").file!!.readBytes())
        assertArrayEquals(byteArrayOf(2),provider.records.getValue(DocumentsContract.getDocumentId(Uri.parse(task.nodes[2].target))).file!!.readBytes())
    }
}
