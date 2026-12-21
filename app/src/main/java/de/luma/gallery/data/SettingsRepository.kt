package de.luma.gallery.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val SETTINGS_KEYS = setOf("theme", "accent", "columns", "newestFirst", "exportFormat", "exportSize", "exportQuality")
private val Context.lumaSettings by preferencesDataStore(name = "luma-settings",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "luma", keysToMigrate = SETTINGS_KEYS)) })

data class StoredSettings(val appearance: AppSettings = AppSettings(), val export: PhotoExportOptions = PhotoExportOptions())


class SettingsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.lumaSettings)
    val values: Flow<StoredSettings> = store.data.map(::decode)

    suspend fun saveAppearance(value: AppSettings) {
        requireMessage(value.columns in 2..8 && value.albumColumns in 2..6 && value.trashColumns in 1..5 && value.trashDays in 0..30 && value.accent in 0xFF000000L..0xFFFFFFFFL, R.string.invalid_settings)
        store.edit {
            it[THEME] = value.theme.name; it[ACCENT] = value.accent
            requireMessage(value.toolOrder.size == DEFAULT_PHOTO_TOOLS.size && value.toolOrder.toSet() == DEFAULT_PHOTO_TOOLS.toSet(), R.string.invalid_settings)
            it[SORT] = value.sort.name; it[GROUP] = value.groupByDay; it[ALBUM_ORDER] = org.json.JSONArray(value.albumOrder.take(5000)).toString()
            it[ALBUM_COLUMNS] = value.albumColumns; it[COLUMNS] = value.columns; it[NEWEST] = value.newestFirst
            it[REVIEW_GESTURES]=value.reviewGestures;it[REVIEW_LEFT]=value.reviewLeft.name;it[REVIEW_RIGHT]=value.reviewRight.name;it[REVIEW_PLAYFUL]=value.reviewPlayful;it[SYSTEM_COLORS]=value.systemColors;it[AUTO_PLAY] = value.autoPlayVideos; it[REMEMBER_GRID] = value.rememberGrid; it[TRASH_DAYS] = value.trashDays
            it[ANIMATIONS] = value.thumbnailAnimations; it[TOOLS] = value.toolOrder.joinToString(",")
            it[SHORTCUTS] = org.json.JSONArray(value.shortcuts.distinct().take(64)).toString()
            it[HIDDEN_SECTIONS] = value.hiddenSections; it[COLLAPSED_SECTIONS] = value.collapsedSections; it[SHARE_NO_LOCATION] = value.shareWithoutLocation
            it[TILE_STYLE] = value.tileStyle.name; it[VIDEO_LENGTH] = value.showVideoLength; it[SCRUBBER_ALWAYS] = value.scrubberAlways; it[PURE_BLACK] = value.pureBlack
            it[REVIEW_SOUND] = value.reviewSound; it[ALBUM_SORT] = value.albumSort.name; it[TEXT_SIZE] = value.textSize.name; it[NAV_LABELS] = value.navLabels
            it[SWIPE_UP] = value.swipeUp.name; it[SWIPE_DOWN] = value.swipeDown.name; it[DOUBLE_TAP] = value.doubleTap.name
            it[PINCH] = value.pinchColumns; it[DRAG_SELECT] = value.dragSelect; it[REVIEW_UP] = value.reviewUp.name
            it[SHARE_SIZE] = value.shareSize.name; it[TRASH_COLUMNS] = value.trashColumns; it[TRASH_SORT] = value.trashSort.name
            it[ALBUM_COVERS] = org.json.JSONObject(value.albumCovers.entries.take(5000).associate { e -> e.key to e.value }).toString()
        }
    }
    suspend fun saveExport(value: PhotoExportOptions) { store.edit {
        it[FORMAT] = value.format.name; it[SIZE] = value.maxEdge; it[QUALITY] = value.quality; it[METADATA] = value.metadata.name
    } }

    private fun decode(prefs: Preferences): StoredSettings {

        val raw = prefs.asMap()
        val theme = (raw[THEME] as? String)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK
        val accent = (raw[ACCENT] as? Long)?.takeIf { it in 0xFF000000L..0xFFFFFFFFL } ?: AppSettings().accent
        val columns = (raw[COLUMNS] as? Int)?.coerceIn(2, 8) ?: 3
        val newest = raw[NEWEST] as? Boolean ?: true
        val format = (raw[FORMAT] as? String)?.let { runCatching { PhotoFormat.valueOf(it) }.getOrNull() } ?: PhotoFormat.JPEG
        val size = (raw[SIZE] as? Int)?.takeIf { it in listOf(1280, 1920, 2560, 4096, 8192, 16384) } ?: 4096
        val quality = (raw[QUALITY] as? Int)?.takeIf { it in 60..100 } ?: 95
        val animations = raw[ANIMATIONS] as? Boolean ?: true
        val order = (raw[TOOLS] as? String)?.split(",").orEmpty().filter { it in DEFAULT_PHOTO_TOOLS }.distinct()
        val tools = order + DEFAULT_PHOTO_TOOLS.filter { it !in order }
        val metadata = (raw[METADATA] as? String)?.let { runCatching { MetadataMode.valueOf(it) }.getOrNull() } ?: MetadataMode.NONE
        return StoredSettings(AppSettings(theme, accent, columns, newest, animations, tools, raw[REMEMBER_GRID] as? Boolean ?: true, (raw[TRASH_DAYS] as? Int)?.coerceIn(0,30) ?: 30,
            (raw[SORT] as? String)?.let {runCatching {MediaSort.valueOf(it)}.getOrNull()} ?: MediaSort.DATE,
            raw[GROUP] as? Boolean ?: true,
            (raw[ALBUM_ORDER] as? String)?.let {runCatching {val array=org.json.JSONArray(it); (0 until minOf(array.length(),5000)).map {i->array.getString(i)}.distinct()}.getOrNull()}.orEmpty(), (raw[ALBUM_COLUMNS] as? Int)?.coerceIn(2,4) ?: 2, raw[AUTO_PLAY] as? Boolean ?: true, raw[REVIEW_GESTURES] as? Boolean ?: true,
            (raw[REVIEW_LEFT] as? String)?.let {runCatching {ReviewAction.valueOf(it)}.getOrNull()} ?: ReviewAction.REMOVE,
            (raw[REVIEW_RIGHT] as? String)?.let {runCatching {ReviewAction.valueOf(it)}.getOrNull()} ?: ReviewAction.KEEP, raw[REVIEW_PLAYFUL] as? Boolean ?: true, systemColors = raw[SYSTEM_COLORS] as? Boolean ?: false,
            shortcuts = (raw[SHORTCUTS] as? String)?.let {runCatching {val array=org.json.JSONArray(it); (0 until minOf(array.length(),64)).map {i->array.getString(i)}.distinct()}.getOrNull()} ?: DEFAULT_SHORTCUTS,
            hiddenSections = (raw[HIDDEN_SECTIONS] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            collapsedSections = (raw[COLLAPSED_SECTIONS] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            shareWithoutLocation = raw[SHARE_NO_LOCATION] as? Boolean ?: true,
            tileStyle = (raw[TILE_STYLE] as? String)?.let { runCatching { TileStyle.valueOf(it) }.getOrNull() } ?: TileStyle.STANDARD,
            showVideoLength = raw[VIDEO_LENGTH] as? Boolean ?: true, scrubberAlways = raw[SCRUBBER_ALWAYS] as? Boolean ?: false, pureBlack = raw[PURE_BLACK] as? Boolean ?: false,
            reviewSound = raw[REVIEW_SOUND] as? Boolean ?: true,
            albumSort = (raw[ALBUM_SORT] as? String)?.let { runCatching { AlbumSort.valueOf(it) }.getOrNull() } ?: if ((raw[ALBUM_ORDER] as? String).let { it != null && it != "[]" }) AlbumSort.MANUAL else AlbumSort.NEWEST, // vor 2.27 galt eine gespeicherte Reihenfolge immer
            albumCovers = (raw[ALBUM_COVERS] as? String)?.let { runCatching { val o = org.json.JSONObject(it); o.keys().asSequence().take(5000).associateWith { k -> o.getString(k) } }.getOrNull() }.orEmpty(),
            textSize = (raw[TEXT_SIZE] as? String)?.let { runCatching { TextSize.valueOf(it) }.getOrNull() } ?: TextSize.NORMAL,
            navLabels = raw[NAV_LABELS] as? Boolean ?: true,
            swipeUp = gesture(raw[SWIPE_UP], ViewerGesture.swipes) ?: ViewerGesture.INFO,
            swipeDown = gesture(raw[SWIPE_DOWN], ViewerGesture.swipes) ?: ViewerGesture.CLOSE,
            doubleTap = gesture(raw[DOUBLE_TAP], ViewerGesture.taps) ?: ViewerGesture.ZOOM,
            pinchColumns = raw[PINCH] as? Boolean ?: true, dragSelect = raw[DRAG_SELECT] as? Boolean ?: true,
            reviewUp = (raw[REVIEW_UP] as? String)?.let { runCatching { ReviewAction.valueOf(it) }.getOrNull() } ?: ReviewAction.FAVORITE,
            shareSize = (raw[SHARE_SIZE] as? String)?.let { runCatching { ShareSize.valueOf(it) }.getOrNull() } ?: ShareSize.ORIGINAL,
            trashColumns = (raw[TRASH_COLUMNS] as? Int)?.coerceIn(1, 5) ?: 3,
            trashSort = (raw[TRASH_SORT] as? String)?.let { runCatching { TrashSort.valueOf(it) }.getOrNull() } ?: TrashSort.EXPIRES), PhotoExportOptions(format, size, quality, metadata))
    }
    private companion object {
        val SORT=stringPreferencesKey("mediaSort"); val GROUP=booleanPreferencesKey("groupByDay"); val ALBUM_ORDER=stringPreferencesKey("albumOrder")
        val REMEMBER_GRID = booleanPreferencesKey("rememberGrid"); val TRASH_DAYS = intPreferencesKey("trashDays")
        val ANIMATIONS = booleanPreferencesKey("thumbnailAnimations"); val TOOLS = stringPreferencesKey("toolOrder")
        val THEME = stringPreferencesKey("theme"); val ACCENT = longPreferencesKey("accent")
        val REVIEW_GESTURES=booleanPreferencesKey("reviewGestures");val REVIEW_LEFT=stringPreferencesKey("reviewLeft");val REVIEW_RIGHT=stringPreferencesKey("reviewRight")
        val REVIEW_PLAYFUL=booleanPreferencesKey("reviewPlayful"); val SYSTEM_COLORS=booleanPreferencesKey("systemColors"); val SHORTCUTS=stringPreferencesKey("shortcuts"); val HIDDEN_SECTIONS=stringSetPreferencesKey("hiddenSections"); val COLLAPSED_SECTIONS=stringSetPreferencesKey("collapsedSections"); val SHARE_NO_LOCATION=booleanPreferencesKey("shareWithoutLocation")
        val AUTO_PLAY = booleanPreferencesKey("autoPlayVideos")
        val TILE_STYLE = stringPreferencesKey("tileStyle"); val VIDEO_LENGTH = booleanPreferencesKey("showVideoLength"); val SCRUBBER_ALWAYS = booleanPreferencesKey("scrubberAlways"); val PURE_BLACK = booleanPreferencesKey("pureBlack")
        val REVIEW_SOUND = booleanPreferencesKey("reviewSound"); val ALBUM_SORT = stringPreferencesKey("albumSort"); val ALBUM_COVERS = stringPreferencesKey("albumCovers")
        val TEXT_SIZE = stringPreferencesKey("textSize"); val NAV_LABELS = booleanPreferencesKey("navLabels")
        val SWIPE_UP = stringPreferencesKey("swipeUp"); val SWIPE_DOWN = stringPreferencesKey("swipeDown"); val DOUBLE_TAP = stringPreferencesKey("doubleTap")
        val PINCH = booleanPreferencesKey("pinchColumns"); val DRAG_SELECT = booleanPreferencesKey("dragSelect"); val REVIEW_UP = stringPreferencesKey("reviewUp")
        val SHARE_SIZE = stringPreferencesKey("shareSize"); val TRASH_COLUMNS = intPreferencesKey("trashColumns"); val TRASH_SORT = stringPreferencesKey("trashSort")
        // Nur Werte, die an dieser Stelle erlaubt sind (z. B. kein Zoomen beim Wischen)
        fun gesture(raw: Any?, allowed: List<ViewerGesture>) = allowed.firstOrNull { it.name == raw }
        val ALBUM_COLUMNS = intPreferencesKey("albumColumns")
        val COLUMNS = intPreferencesKey("columns"); val NEWEST = booleanPreferencesKey("newestFirst")
        val METADATA = stringPreferencesKey("exportMetadata")
        val FORMAT = stringPreferencesKey("exportFormat"); val SIZE = intPreferencesKey("exportSize"); val QUALITY = intPreferencesKey("exportQuality")
    }
}
