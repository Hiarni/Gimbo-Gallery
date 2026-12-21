package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import de.luma.gallery.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class AlbumRepositoryTest {
    private lateinit var context: Context
    private lateinit var database: ProjectDatabase
    private lateinit var repository: AlbumRepository
    private lateinit var name: String
    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        name = TestPlatform.databaseName("albums")
        database = ProjectDatabase.open(context, name)
        repository = AlbumRepository(database)
    }
    @After fun cleanup() { database.close(); context.deleteDatabase(name) }

    @Test fun namesMembershipsAndEmptyAlbumsSurviveDatabaseReopening() = runBlocking {
        val id = repository.create("  Urlaub  ", setOf("photo", "video", "demo:0"))
        val empty = repository.create("Leer")
        val initial = repository.find(id)!!
        database.close(); database = ProjectDatabase.open(context, name); repository = AlbumRepository(database)
        assertEquals(initial, repository.find(id)); assertEquals("Urlaub", initial.name)
        assertTrue(repository.find(empty)!!.mediaIds.isEmpty())
        assertEquals(listOf("Leer", "Urlaub"), repository.albums.first().map { it.name })
    }

    @Test fun addingIsIdempotentAndRemovingFromOneAlbumKeepsOtherAlbumsProjectsAndFiles() = runBlocking {
        val file = File.createTempFile("album-original-", ".jpg", context.cacheDir).apply { writeBytes(byteArrayOf(1, 3, 5, 7)) }
        try {
            val source = GalleryMedia(file.toURI().toString(), Uri.fromFile(file), "Original.jpg", "Test", 0)
            val projects = ProjectRepository(database)
            val project = projects.save(source, "Bearbeitung", photo = PhotoRecipe(shadows = .3f))
            val first = repository.create("A", setOf(source.id))
            val second = repository.create("B", setOf(source.id))
            assertEquals(0, repository.add(first, setOf(source.id)))
            assertEquals(1, repository.add(first, setOf(source.id, "video")))
            assertEquals(1, repository.remove(first, setOf(source.id)))
            assertEquals(setOf("video"), repository.find(first)!!.mediaIds)
            assertEquals(setOf(source.id), repository.find(second)!!.mediaIds)
            repository.delete(first)
            assertNotNull(projects.find(project)); assertNotNull(repository.find(second))
            assertArrayEquals(byteArrayOf(1, 3, 5, 7), file.readBytes())
        } finally { file.delete() }
    }

    @Test fun normalizedDuplicateNamesCannotCreateOrOverwriteAlbums() = runBlocking {
        val first = repository.create("Fächer", setOf("one"))
        val second = repository.create("Andere", setOf("two"))
        assertTrue(runCatching { repository.create("  FA\u0308CHER ") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.rename(second, "FÄCHER") }.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Andere", repository.find(second)!!.name)
        assertEquals(setOf("two"), repository.find(second)!!.mediaIds)
        repository.rename(first, "fächer")
        assertEquals("fächer", repository.find(first)!!.name)
        assertEquals(setOf("one"), repository.find(first)!!.mediaIds)
    }

    @Test fun invalidBatchesAndStaleAlbumIdsDoNotPartiallyWrite() = runBlocking {
        assertTrue(runCatching { repository.create("Ungültig", setOf("photo", "")) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(repository.albums.first().isEmpty())
        val id = repository.create("A", setOf("existing"))
        assertTrue(runCatching { repository.add(id, setOf("new", " ")) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(setOf("existing"), repository.find(id)!!.mediaIds)
        repository.delete(id)
        assertTrue(runCatching { repository.add(id, setOf("new")) }.exceptionOrNull() is IllegalStateException)
        assertTrue(repository.albums.first().isEmpty())
    }

    @Test fun missingMediaAndTemporaryAccessChangesKeepStoredMemberships() = runBlocking {
        val photo = GalleryMedia("photo", Uri.EMPTY, "Photo.jpg", "Ordner", 0)
        val video = GalleryMedia("video", Uri.EMPTY, "Video.mp4", "Ordner", 1, true)
        val id = repository.create("Sammlung", setOf(photo.id, video.id))
        val album = repository.find(id)!!
        assertEquals(listOf(photo), albumMedia(album, listOf(photo)))
        assertTrue(albumMedia(album, emptyList()).isEmpty())
        assertEquals(setOf("photo", "video"), repository.find(id)!!.mediaIds)
        assertEquals(listOf(video, photo), albumMedia(album, listOf(video, photo)))
    }

    @Test fun deletingAlbumCascadesOnlyItsOwnMembershipsAndRejectsOrphans() = runBlocking {
        val first = repository.create("A", setOf("one", "two"))
        val second = repository.create("B", setOf("two"))
        repository.delete(first)
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM album_members").use {
            assertTrue(it.moveToFirst()); assertEquals(1, it.getInt(0))
        }
        assertEquals(setOf("two"), repository.find(second)!!.mediaIds)
        assertNotNull(runCatching { database.albums().add(listOf(AlbumMemberEntity(first, "orphan", 0))) }.exceptionOrNull())
        assertNull(repository.find(first))
    }

    @Test fun albumsAndAssignmentsStayWithinWhatABackupCanHold() = runBlocking {
        val big = repository.create("Groß", (0 until AlbumRepository.MAX_MEMBERS - 1).mapTo(HashSet()) { "m$it" })
        assertEquals(1, repository.add(big, setOf("last")))
        val full = runCatching { repository.add(big, setOf("one more")) }.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.album_limit_members, full.messageRes)
        val tooMany = runCatching { repository.create("Neu", setOf("one more")) }.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.album_limit_members, tooMany.messageRes)
        assertEquals(AlbumRepository.MAX_MEMBERS, database.albums().memberCount()); assertEquals(1, database.albums().albumCount())
        repository.delete(big)
        repeat(AlbumRepository.MAX_ALBUMS) { repository.create("Album $it") }
        val albums = runCatching { repository.create("Eins zu viel") }.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.album_limit_albums, albums.messageRes)
        assertEquals(AlbumRepository.MAX_ALBUMS, database.albums().albumCount())
    }

    @Test fun oldStockAboveTheLimitStillAllowsEmptyAlbumsAndRepeatedAdds() = runBlocking {
        // Zuordnungen aus der Zeit vor der Grenze, direkt in die Datenbank
        database.albums().insert(AlbumEntity("alt", "Alt", "alt", 1, 1))
        database.albums().add((0..AlbumRepository.MAX_MEMBERS).map { AlbumMemberEntity("alt", "m$it", 1) })
        val empty = repository.create("Leer")
        assertEquals(0, repository.add("alt", setOf("m1", "m2")))
        val more = runCatching { repository.add(empty, setOf("neu")) }.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.album_limit_members, more.messageRes)
    }

    @Test fun assignmentsOfMediaConfirmedGoneAreForgottenOthersStay() = runBlocking {
        val first = repository.create("A", setOf("shown", "gone", "hidden"))
        val second = repository.create("B", setOf("gone", "content://media/external/images/media/7"))
        val shown = GalleryMedia("shown", Uri.EMPTY, "Shown.jpg", "Ordner", 0)
        val asked = mutableListOf<String>()
        assertEquals(2, repository.forgetMissing(listOf(shown, GalleryMedia("x", Uri.parse("content://media/external/images/media/7"), "7.jpg", "", 0))) { ids -> asked += ids; setOf("gone") })
        assertEquals(setOf("gone", "hidden"), asked.toSet())
        assertEquals(setOf("shown", "hidden"), repository.find(first)!!.mediaIds)
        assertEquals(setOf("content://media/external/images/media/7"), repository.find(second)!!.mediaIds)
        // Fehlt nichts, wird trotzdem gefragt (leer), damit die Wartezeit wieder aufgetauchte Einträge vergisst
        asked.clear()
        assertEquals(0, repository.forgetMissing(listOf(shown, GalleryMedia("hidden", Uri.EMPTY, "", "", 0), GalleryMedia("content://media/external/images/media/7", Uri.EMPTY, "", "", 0))) { ids -> asked += ids; emptySet() })
        assertTrue(asked.isEmpty())
    }
}
