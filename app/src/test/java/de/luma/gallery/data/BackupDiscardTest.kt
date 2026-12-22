package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.provider.DocumentsContract
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.util.UUID

// Verwerfen löscht Dateien des Nutzers: nur unfertige, selbst angelegte Ziele und ungeprüfte Wiederherstellungen dürfen weg
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class BackupDiscardTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var provider: DocumentToolsTest.TestProvider
    private val tree get()=DocumentsContract.buildTreeDocumentUri("luma.test.docs","root")
    private fun uri(id: String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    @Before fun setup(){val app=context;provider=DocumentToolsTest.TestProvider().apply{attachInfo(app,ProviderInfo().apply{authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=Manifest.permission.MANAGE_DOCUMENTS;writePermission=Manifest.permission.MANAGE_DOCUMENTS})};ShadowContentResolver.registerProviderInternal("luma.test.docs",provider)}
    @After fun cleanup(){provider.folder.deleteRecursively()}
    private fun task(operation: BackupOperation, status: String, target: String?, preexisting: Boolean=false)=JSONObject().put("id",UUID.randomUUID().toString())
        .put("operation",operation.name).put("status",status).put("preexisting",preexisting).apply {target?.let {put("uri",uri(it).toString())}}
    private fun discard(task: JSONObject)=BackupController.discard(context,task)
    private fun exists(id: String)=id in provider.records

    @Test fun aFinishedJournalDropsTheMediaListOnRecovery()=kotlinx.coroutines.runBlocking {
        // Ältere Versionen ließen die ganze Medienliste im Journal, das bei jeder Rückkehr in die App gelesen wird
        val media=org.json.JSONArray(List(3) {JSONObject().put("id","m$it")})
        BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"COMPLETE",null).put("media",media).put("backup","{}"))
        BackupController.recover(context)
        val journal=BackupController.read(context)!!
        assertFalse(journal.has("media"));assertFalse(journal.has("backup"));assertEquals("COMPLETE",journal.getString("status"))
    }

    // Die Freigabe-Prüfung liest nur das Ziel: es steht vor der Medienliste, auch dahinter wird es gefunden
    @Test fun theTargetIsReadWithoutTheMediaList() {
        val big=org.json.JSONArray().apply {repeat(2000) {put(org.json.JSONObject().put("id","m$it"))}}
        BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"RUNNING",null).put("uri","content://tree/a").put("media",big))
        assertEquals("content://tree/a",BackupController.targetUri(context))
        BackupController.write(context,org.json.JSONObject().put("media",big).put("id","x").put("uri","content://tree/b"))
        assertEquals("content://tree/b",BackupController.targetUri(context))
        BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"RUNNING",null).put("media",big))
        assertEquals(BackupController.read(context)!!.optString("uri").ifEmpty {null},BackupController.targetUri(context))
    }
    @Test fun aPausedJournalIsReadOnceNotOnEveryReturnToTheApp()=kotlinx.coroutines.runBlocking {
        BackupController.update(BackupSnapshot())
        try {
            BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"PAUSED",null))
            BackupController.recover(context)
            assertTrue(BackupController.state.value.interrupted)
            // Ein zweites Lesen würde an dem kaputten Inhalt scheitern
            java.io.File(context.filesDir,"gimbo-backup-task.json").writeText("{")
            BackupController.recover(context)
            assertTrue(BackupController.state.value.interrupted)
        } finally {java.io.File(context.filesDir,"gimbo-backup-task.json").delete();BackupController.update(BackupSnapshot())}
    }

    @Test fun onlyAnUnfinishedBackupThisAppCreatedIsDeleted() {
        listOf("new","done","old","read").forEach {provider.add(it,"target","$it.zip",byteArrayOf(1))}
        discard(task(BackupOperation.ARCHIVE_WRITE,"RUNNING","new"))
        discard(task(BackupOperation.ARCHIVE_WRITE,"COMPLETE","done"))
        discard(task(BackupOperation.PROJECT_WRITE,"FAILED","old",preexisting=true))
        discard(task(BackupOperation.ARCHIVE_READ,"RUNNING","read"))
        assertFalse(exists("new"))
        assertTrue(exists("done"));assertTrue(exists("old"));assertTrue(exists("read"))
    }

    @Test fun anInterruptedRestoreRemovesOnlyFilesThatWereNotVerified() {
        listOf("checked","partial").forEach {provider.add(it,"target","$it.jpg",byteArrayOf(1))}
        val running=task(BackupOperation.ARCHIVE_RESTORE,"RUNNING",null)
        ArchiveRestoreJournal(context,running.getString("id")).use {journal->
            journal.plan(0,"checked.jpg");journal.target(0,uri("checked").toString());journal.done(0,true)
            journal.plan(1,"partial.jpg");journal.target(1,uri("partial").toString())
        }
        discard(running)
        assertTrue(exists("checked"));assertFalse(exists("partial"))
        // Eine fertige Wiederherstellung behält alles, auch wenn das Journal noch etwas als ungeprüft führt
        provider.add("kept","target","kept.jpg",byteArrayOf(1))
        val complete=task(BackupOperation.ARCHIVE_RESTORE,"COMPLETE",null)
        ArchiveRestoreJournal(context,complete.getString("id")).use {it.plan(0,"kept.jpg");it.target(0,uri("kept").toString())}
        discard(complete)
        assertTrue(exists("kept"))
    }

    // Musik wiederhergestellter Videoprojekte liegt nur im Zielordner: Schließen der fertigen Wiederherstellung darf dessen Freigabe nicht entziehen
    @Test fun aFinishedRestoreKeepsItsFolderAccess()=kotlinx.coroutines.runBlocking {
        val resolver=context.contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(tree,flags)
        try {
            BackupController.update(BackupSnapshot())
            BackupController.write(context,task(BackupOperation.ARCHIVE_RESTORE,"COMPLETE",null).put("uri",tree.toString()))
            BackupController.dismiss(context)
            assertTrue(resolver.persistedUriPermissions.any {it.uri==tree})
        } finally {resolver.persistedUriPermissions.toList().forEach {runCatching {resolver.releasePersistableUriPermission(it.uri,flags)}};BackupController.update(BackupSnapshot())}
    }

    // Auch eine spätere Sicherung, Kopie oder Ordnerwahl darf den Ordner einer fertigen Wiederherstellung nicht freigeben
    @Test fun aFinishedRestoreFolderStaysAfterTheJournalIsReplaced()=kotlinx.coroutines.runBlocking {
        val resolver=context.contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(tree,flags)
        try {
            BackupController.update(BackupSnapshot())
            BackupController.write(context,task(BackupOperation.ARCHIVE_RESTORE,"COMPLETE",null).put("uri",tree.toString()))
            BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"COMPLETE",null))
            releaseUnusedPermission(context,tree)
            assertTrue(resolver.persistedUriPermissions.any {it.uri==tree})
        } finally {resolver.persistedUriPermissions.toList().forEach {runCatching {resolver.releasePersistableUriPermission(it.uri,flags)}};BackupController.update(BackupSnapshot())}
    }

    // Eine fertige Übertragung gibt den Ordner frei, den sie benutzt hat; zeigt „Dateien“ ihn gerade, bleibt die Freigabe
    @Test fun aFolderOpenInFilesKeepsItsPermissionAfterATransfer()=kotlinx.coroutines.runBlocking {
        val resolver=context.contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(tree,flags)
        val key=permissionKey(tree.toString())!!
        try {
            BackupController.update(BackupSnapshot())
            openFolders+=key
            releaseUnusedPermission(context,tree)
            assertTrue(resolver.persistedUriPermissions.any {it.uri==tree})
            releaseUnusedPermission(context,tree,ignoreOpen=true)
            assertFalse(resolver.persistedUriPermissions.any {it.uri==tree})
        } finally {openFolders-=key;resolver.persistedUriPermissions.toList().forEach {runCatching {resolver.releasePersistableUriPermission(it.uri,flags)}};BackupController.update(BackupSnapshot())}
    }

    // Wiederherstellung aus 2.33.x: ihr Journal ist schon fertig geschrieben, der Ordner nie gemerkt; Verwerfen gibt ihn trotzdem nicht frei
    @Test fun aRestoreFinishedByAnOlderVersionKeepsItsFolder()=kotlinx.coroutines.runBlocking {
        val resolver=context.contentResolver
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(tree,flags)
        try {
            BackupController.update(BackupSnapshot())
            context.getSharedPreferences("luma-backup",0).edit().clear().commit()
            java.io.File(context.filesDir,"gimbo-backup-task.json").writeText(task(BackupOperation.ARCHIVE_RESTORE,"COMPLETE",null).put("uri",tree.toString()).toString())
            BackupController.dismiss(context)
            assertTrue(resolver.persistedUriPermissions.any {it.uri==tree})
        } finally {resolver.persistedUriPermissions.toList().forEach {runCatching {resolver.releasePersistableUriPermission(it.uri,flags)}};BackupController.update(BackupSnapshot())}
    }

    // Ab dem Start einer Wiederherstellung ist der Prüfdialog zu: Pause, Fehler und Fortsetzen laufen über die Aufgabenkarte
    @Test fun startingARestoreClosesItsReview()=kotlinx.coroutines.runBlocking {
        try {
            BackupController.update(BackupSnapshot(backup=BackupReview(emptyList(),emptyList())))
            BackupController.start(context,BackupOperation.PROJECT_RESTORE,review=BackupReview(emptyList(),emptyList()))
            assertNull(BackupController.state.value.backup)
            assertNull(BackupController.state.value.archive)
        } finally {BackupController.update(BackupSnapshot());java.io.File(context.filesDir,"gimbo-backup-task.json").delete()}
    }

    // Nach Androids Zeitlimit bleibt der Auftrag auf RUNNING, darf aber nicht automatisch weiter: auch dann nur einmal lesen
    @Test fun aTimedOutJournalIsReadOnceNotOnEveryReturnToTheApp()=kotlinx.coroutines.runBlocking {
        BackupController.update(BackupSnapshot())
        try {
            TaskRecovery.automatic(context,"backup",false)
            BackupController.write(context,task(BackupOperation.ARCHIVE_WRITE,"RUNNING",null))
            BackupController.recover(context)
            assertTrue(BackupController.state.value.interrupted)
            java.io.File(context.filesDir,"gimbo-backup-task.json").writeText("{")
            BackupController.recover(context)
            assertTrue(BackupController.state.value.interrupted)
        } finally {java.io.File(context.filesDir,"gimbo-backup-task.json").delete();BackupController.update(BackupSnapshot())}
    }
}
