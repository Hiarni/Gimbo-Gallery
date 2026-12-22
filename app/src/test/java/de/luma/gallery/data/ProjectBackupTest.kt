package de.luma.gallery.data

import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import de.luma.gallery.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ProjectBackupTest {
    @Test fun referenceBackupRestoresIndependentProjectsAndResolvesAlbumNames() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val projects = ProjectRepository(database); val albums = AlbumRepository(database)
            val source = GalleryMedia("ref", Uri.parse("content://gone/image/1"), "A.png", "Device", 0)
            val recipe = PhotoRecipe(exposure = .3f, texts = listOf(PhotoText("t", "Two\nlines", opacity = .5f)))
            val id = projects.save(source, "Retained", photo = recipe)
            albums.create("Trip", setOf(source.id))
            val backup = ProjectBackup(database)
            val json = backup.snapshot()
            val checked = ProjectBackup.decode(json)
            backup.restore(checked)
            assertEquals(2, projects.projects.first().size)
            assertEquals(recipe, projects.find(id)!!.photo)
            assertTrue(projects.projects.first().all { it.source == source && it.photo == recipe })
            assertEquals(setOf("Trip", "Trip (2)"), albums.albums.first().map { it.name }.toSet())
        } finally { database.close() }
    }
    // Eine fremde Sicherung darf keine file://-Quelle eintragen (private Dateien der Galerie); Demo-Bilder aus der App bleiben möglich
    @Test fun backupsAcceptFileSourcesOnlyForBundledDemos() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val projects = ProjectRepository(database)
            projects.save(GalleryMedia("demo", Uri.parse("file:///android_asset/demo/a.jpg"), "a.jpg", "", 0, isDemo = true), "Demo", photo = PhotoRecipe())
            val json = ProjectBackup(database).snapshot()
            assertEquals(1, ProjectBackup.decode(json).projects.size)
            // org.json schreibt „\/“: nur den Ordner tauschen, file:///data/demo/a.jpg statt der Demo aus der App
            val private = json.replace("android_asset", "data").also { assertNotEquals(json, it) }
            assertTrue(runCatching { ProjectBackup.decode(private) }.isFailure)
            assertTrue(runCatching { ProjectBackup.decode(private.replace("\"demo\":true", "\"demo\":false")) }.isFailure)
            assertTrue(runCatching { RecipeJson.readMedia(RecipeJson.media(GalleryMedia("x", Uri.parse("file:///sdcard/x.jpg"), "x.jpg", "", 0))) }.isFailure)
        } finally { database.close() }
    }
    @Test fun invalidBackupCannotPartiallyImportProjects() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val valid = EditorProject("id", "Good", GalleryMedia("ref", Uri.parse("content://gone/1"), "A", "", 0), PhotoRecipe(), null, 0, 0)
            val review = BackupReview(listOf(valid, valid.copy(name = "\n")), emptyList())
            assertTrue(runCatching { ProjectBackup(database).restore(review) }.isFailure)
            assertTrue(ProjectRepository(database).projects.first().isEmpty())
            assertTrue(runCatching { ProjectBackup.decode("""{"format":"luma-projects","version":2,"projects":[],"albums":[]}""") }.isFailure)
        } finally { database.close() }
    }
    private fun limitOf(failure: Throwable?) = (failure as? de.luma.gallery.localization.ResourceFailure)?.messageRes
    private suspend fun fill(database: ProjectDatabase, count: Int) = database.withTransaction {
        repeat(count) { i -> database.projects().insert(ProjectEntity("p$i", "P$i", "s", "content://gone/$i", "A.png", "", 0, false, 0, 0, false, RecipeJson.photo(PhotoRecipe()), 0, 0)) }
    }
    @Test fun archiveRestoreChecksTheProjectLimitBeforeCopyingMedia() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            fill(database, ProjectRepository.MAX_PROJECTS - 1)
            val source=GalleryMedia("ref",Uri.parse("content://gone/image/1"),"Photo.png","Camera",0)
            val project=EditorProject("old","Project",source,PhotoRecipe(),null,0,0)
            ProjectBackup(database).checkRoom(BackupReview(listOf(project),emptyList()),"job",emptySet())
            val failure=runCatching {ProjectBackup(database).checkRoom(BackupReview(listOf(project,project),emptyList()),"job",emptySet())}.exceptionOrNull()
            assertEquals(de.luma.gallery.R.string.project_limit,limitOf(failure))
        } finally {database.close()}
    }
    @Test fun backupOfAnOldStockAboveTheLimitNamesTheReason() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            fill(database, ProjectRepository.MAX_PROJECTS + 1)
            assertEquals(de.luma.gallery.R.string.project_limit,limitOf(runCatching {ProjectBackup(database).snapshot()}.exceptionOrNull()))
        } finally {database.close()}
    }
    @Test fun retryAfterCommittedRestoreDoesNotDuplicateProjectsOrAlbums() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            val source=GalleryMedia("ref",Uri.parse("content://gone/image/1"),"Photo.png","Camera",0)
            val review=BackupReview(listOf(EditorProject("old","Project",source,PhotoRecipe(),null,0,0)),listOf(VirtualAlbum("old-album","Trip",setOf(source.id),0,0)))
            val backup=ProjectBackup(database)
            backup.restore(review,"restore-job");backup.restore(review,"restore-job")
            assertEquals(1,ProjectRepository(database).projects.first().size)
            assertEquals(1,AlbumRepository(database).albums.first().size)
            assertEquals(setOf(source.id),AlbumRepository(database).albums.first().single().mediaIds)
        } finally {database.close()}
    }

}
