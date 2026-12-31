package de.luma.gallery.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
class SettingsRepositoryTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var directory: File
    private lateinit var file: File
    private lateinit var job: Job
    private lateinit var store: androidx.datastore.core.DataStore<Preferences>
    private lateinit var repository: SettingsRepository

    @Before fun setup() {
        directory = File(app.cacheDir, "settings-${UUID.randomUUID()}").apply { mkdirs() }
        file = File(directory, "settings.preferences_pb")
        open()
    }
    private fun open() {
        job = SupervisorJob()
        store = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO), produceFile = { file })
        repository = SettingsRepository(store)
    }
    @After fun cleanup() = runBlocking { job.cancelAndJoin(); directory.deleteRecursively(); Unit }

    @Test fun sortingAndManualAlbumOrderSurviveReopening()=runBlocking {
        val expected=AppSettings(sort=MediaSort.NAME,newestFirst=false,groupByDay=false,albumOrder=listOf("virtual:b","virtual:a","folder:Camera"))
        repository.saveAppearance(expected);job.cancelAndJoin();open()
        assertEquals(expected,repository.values.first().appearance)
    }
    @Test fun lightIsTheDefaultButASavedDarkDesignStays()=runBlocking {
        assertEquals(ThemeMode.LIGHT,repository.values.first().appearance.theme)
        repository.saveAppearance(AppSettings(theme=ThemeMode.DARK));job.cancelAndJoin();open()
        assertEquals(ThemeMode.DARK,repository.values.first().appearance.theme)
    }
    @Test fun gesturesSurviveReopeningAndSwipesNeverZoom()=runBlocking {
        val expected=AppSettings(swipeUp=ViewerGesture.FAVORITE,swipeDown=ViewerGesture.TRASH,doubleTap=ViewerGesture.NONE,
            pinchColumns=false,dragSelect=false,reviewUp=ReviewAction.ARCHIVE,scrubberAlways=true)
        repository.saveAppearance(expected);job.cancelAndJoin();open()
        assertEquals(expected,repository.values.first().appearance)
        // Zoomen beim Wischen ist nicht vorgesehen: gespeichert fällt es auf die Vorgabe zurück
        repository.saveAppearance(expected.copy(swipeUp=ViewerGesture.ZOOM));job.cancelAndJoin();open()
        assertEquals(ViewerGesture.INFO,repository.values.first().appearance.swipeUp)
    }
    @Test fun shareSizeSurvivesReopening()=runBlocking {
        assertEquals(ShareSize.ORIGINAL,repository.values.first().appearance.shareSize)
        val expected=AppSettings(shareSize=ShareSize.SMALL,shareWithoutLocation=false)
        repository.saveAppearance(expected);job.cancelAndJoin();open()
        assertEquals(expected,repository.values.first().appearance)
    }
    @Test fun invalidIndividualTypesAndValuesDoNotResetOtherSettings() = runBlocking {
        store.edit { it[intPreferencesKey("theme")] = 3; it[longPreferencesKey("accent")] = 42; it[intPreferencesKey("columns")] = 99
            it[booleanPreferencesKey("newestFirst")] = false; it[stringPreferencesKey("exportFormat")] = "TIFF"; it[intPreferencesKey("exportSize")] = 15
            it[intPreferencesKey("exportQuality")] = 80 }
        val saved = repository.values.first()
        assertEquals(AppSettings(columns = 8, newestFirst = false), saved.appearance)
        assertEquals(PhotoExportOptions(quality = 80), saved.export)
    }

    @Test fun concurrentAppearanceAndExportWritesPersistIndependentlyAcrossReopen() = runBlocking {
        val appearance = AppSettings(ThemeMode.SYSTEM, 0xFF9DCBEA, 5, false, albumColumns=4,autoPlayVideos=false,reviewGestures=false,reviewLeft=ReviewAction.ARCHIVE,reviewRight=ReviewAction.FAVORITE,reviewPlayful=false)
        val export = PhotoExportOptions(PhotoFormat.PNG, 2560, 65)
        coroutineScope { awaitAll(async { repository.saveAppearance(appearance) }, async { repository.saveExport(export) }) }
        job.cancelAndJoin(); open()
        assertEquals(StoredSettings(appearance, export), repository.values.first())
        assertTrue(runCatching { repository.saveAppearance(appearance.copy(columns = 9)) }.isFailure)
        assertEquals(StoredSettings(appearance, export), repository.values.first())
    }

    @Test fun corruptedStoreIsNeverReplaced() = runBlocking {
        val bytes = byteArrayOf(-1, -2, 0)
        file.writeBytes(bytes)
        assertTrue(runCatching { repository.values.first() }.exceptionOrNull() is CorruptionException)
        assertTrue(runCatching { repository.saveAppearance(AppSettings()) }.isFailure)
        assertArrayEquals(bytes, file.readBytes())
    }
}
