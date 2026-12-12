package io.github.catadoxy.disketarr.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import io.github.catadoxy.disketarr.data.model.ListSort
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.data.network.BaseUrlNormalizer
import io.github.catadoxy.disketarr.viewmodel.AnimeLibraryMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the two things this app needs to talk to Disketarr:
 *   - baseUrl: e.g. "https://floppy.example.com" or "http://192.168.1.10:8000"
 *   - apiToken: from Disketarr's Settings -> Advanced -> API Token
 *
 * Stored in EncryptedSharedPreferences so the token isn't sitting in
 * plaintext prefs if the phone is ever compromised.
 */
class SettingsStore(context: Context) {
    private val appContext: Context = context.applicationContext

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "Disketarr_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var baseUrl: String?
        get() = prefs.getString(KEY_BASE_URL, null)
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    var apiToken: String?
        get() = prefs.getString(KEY_API_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_API_TOKEN, value).apply()

    var selectedThemeId: String
        get() = prefs.getString(KEY_SELECTED_THEME, io.github.catadoxy.disketarr.ui.theme.ThemeCatalog.DEFAULT_ID) ?: io.github.catadoxy.disketarr.ui.theme.ThemeCatalog.DEFAULT_ID
        set(value) = prefs.edit().putString(KEY_SELECTED_THEME, value).apply()

    var hideSpecialEpisodes: Boolean
        get() = prefs.getBoolean(KEY_HIDE_SPECIAL_EPISODES, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_SPECIAL_EPISODES, value).apply()

    var episodeRemindersEnabled: Boolean
        get() = prefs.getBoolean(KEY_EPISODE_REMINDERS, false)
        set(value) = prefs.edit().putBoolean(KEY_EPISODE_REMINDERS, value).apply()

    /** Show the rating/notes prompt after marking watched (issue #34). Off by default. */
    var ratingAfterWatched: Boolean
        get() = prefs.getBoolean(KEY_RATING_AFTER_WATCHED, false)
        set(value) = prefs.edit().putBoolean(KEY_RATING_AFTER_WATCHED, value).apply()

    var reminderLeadMinutes: Int
        get() = prefs.getInt(KEY_REMINDER_LEAD_MINUTES, 1440)
        set(value) = prefs.edit().putInt(KEY_REMINDER_LEAD_MINUTES, value.coerceAtLeast(0)).apply()

    fun selectedCategories(): Set<String> {
        val allowed = setOf("movie", "tv", "anime")
        val raw = prefs.getStringSet(KEY_SELECTED_CATEGORIES, null)
        val chosen = raw?.toSet()?.intersect(allowed) ?: allowed
        return chosen.ifEmpty { allowed }
    }

    fun saveSelectedCategories(selection: Set<String>) {
        val allowed = setOf("movie", "tv", "anime")
        prefs.edit().putStringSet(KEY_SELECTED_CATEGORIES, selection.intersect(allowed)).apply()
        refreshCategories()
    }

    fun availableCategories(): Set<String> {
        val raw = prefs.getStringSet(KEY_AVAILABLE_CATEGORIES, null)
        return raw?.toSet() ?: io.github.catadoxy.disketarr.data.model.LibraryMediaTypes.ALL.toSet()
    }

    fun saveAvailableCategories(selection: Set<String>) {
        prefs.edit().putStringSet(KEY_AVAILABLE_CATEGORIES, selection).apply()
        refreshCategories()
    }

    /**
     * Where Floppy files the anime: "anime", "tv" or "both".
     *
     * Floppy's setting decides whether the app has an Anime tab at all, so it is
     * read from the server and kept here.
     *
     * The mode also decides what is in the TV library - with the anime in it,
     * the TV list holds them - so the screens watch it and reload when it
     * changes.
     */
    var animeLibraryMode: String
        get() = _animeLibraryMode.value
        set(value) {
            _animeLibraryMode.value = value
            prefs.edit().putString(KEY_ANIME_LIBRARY_MODE, value).apply()
            refreshCategories()
        }

    private val _animeLibraryMode = MutableStateFlow(AnimeLibraryMode.ANIME)

    /** The mode as a flow, so the screens can react to it changing. */
    val animeLibraryModeFlow: StateFlow<String> = _animeLibraryMode.asStateFlow()

    /**
     * The categories the app shows.
     *
     * The selection is the user's choice. What Floppy's anime setting rules
     * out is taken off it: with the anime in the TV library there is no Anime
     * tab, because there is no Anime library to show.
     */
    private val _categories = MutableStateFlow(Categories())
    val categories: StateFlow<Categories> = _categories.asStateFlow()

    /**
     * The order of the bottom navigation bar. Reordering this does not change
     * which categories are enabled; it only changes their position and the
     * position of Lists/Stats/Settings.
     */
    private val _bottomNavOrder = MutableStateFlow(BottomNav.DEFAULT)
    val bottomNavOrder: StateFlow<List<String>> = _bottomNavOrder.asStateFlow()

    /** Non-category destinations (Lists, Stats) the user has unchecked. */
    private val _hiddenBottomNav = MutableStateFlow<Set<String>>(emptySet())
    val hiddenBottomNav: StateFlow<Set<String>> = _hiddenBottomNav.asStateFlow()

    data class Categories(
        val selected: Set<String> = emptySet(),
        val available: Set<String> = emptySet(),
        val effective: Set<String> = emptySet(),
    )

    init {
        _bottomNavOrder.value = readBottomNavOrder()
        _hiddenBottomNav.value = readHiddenBottomNav()
        animeLibraryMode = prefs.getString(KEY_ANIME_LIBRARY_MODE, AnimeLibraryMode.ANIME)
            ?: AnimeLibraryMode.ANIME
        refreshCategories()
    }

    private fun readBottomNavOrder(): List<String> {
        val raw = prefs.getString(KEY_BOTTOM_NAV_ORDER, null) ?: return BottomNav.DEFAULT
        return runCatching {
            val array = JSONArray(raw)
            BottomNav.normalize((0 until array.length()).map { array.optString(it) })
        }.getOrDefault(BottomNav.DEFAULT)
    }

    fun saveBottomNavOrder(order: List<String>) {
        val normalized = BottomNav.normalize(order)
        val array = JSONArray()
        normalized.forEach { array.put(it) }
        prefs.edit().putString(KEY_BOTTOM_NAV_ORDER, array.toString()).apply()
        _bottomNavOrder.value = normalized
    }

    private fun readHiddenBottomNav(): Set<String> =
        (prefs.getStringSet(KEY_BOTTOM_NAV_HIDDEN, emptySet()) ?: emptySet())
            .filter { it in BottomNav.HIDEABLE }
            .toSet()

    fun setBottomNavVisible(id: String, visible: Boolean) {
        if (id !in BottomNav.HIDEABLE) return
        val updated = _hiddenBottomNav.value.toMutableSet()
        if (visible) updated -= id else updated += id
        prefs.edit().putStringSet(KEY_BOTTOM_NAV_HIDDEN, updated).apply()
        _hiddenBottomNav.value = updated
    }

    private fun refreshCategories() {
        val selected = selectedCategories()
        val available = availableCategories()
        val effective = AnimeLibraryMode.effectiveCategories(selected, animeLibraryMode)
        _categories.value = Categories(selected = selected, available = available, effective = effective)
    }

    /** How title collections are laid out on person profiles. */
    var personTitleLayout: TitleLayout
        get() = TitleLayout.fromStorage(prefs.getString(KEY_PERSON_TITLE_LAYOUT, null))
        set(value) {
            prefs.edit().putString(KEY_PERSON_TITLE_LAYOUT, value.name).apply()
        }

    /** How titles are laid out on list detail pages. */
    var listTitleLayout: TitleLayout
        get() = TitleLayout.fromStorage(prefs.getString(KEY_LIST_TITLE_LAYOUT, null))
        set(value) {
            prefs.edit().putString(KEY_LIST_TITLE_LAYOUT, value.name).apply()
        }

    var personTitleColumns: TitleGridColumns
        get() = TitleGridColumns.fromStorage(prefs.getString(KEY_PERSON_TITLE_COLUMNS, null))
        set(value) {
            prefs.edit().putString(KEY_PERSON_TITLE_COLUMNS, value.name).apply()
        }

    var listTitleColumns: TitleGridColumns
        get() = TitleGridColumns.fromStorage(prefs.getString(KEY_LIST_TITLE_COLUMNS, null))
        set(value) {
            prefs.edit().putString(KEY_LIST_TITLE_COLUMNS, value.name).apply()
        }

    /** How titles are laid out on the genre browse screen. */
    var genreTitleLayout: TitleLayout
        get() = TitleLayout.fromStorage(
            prefs.getString(KEY_GENRE_TITLE_LAYOUT, null),
            TitleLayout.GRID,
        )
        set(value) {
            prefs.edit().putString(KEY_GENRE_TITLE_LAYOUT, value.name).apply()
        }

    var genreTitleColumns: TitleGridColumns
        get() = TitleGridColumns.fromStorage(prefs.getString(KEY_GENRE_TITLE_COLUMNS, null))
        set(value) {
            prefs.edit().putString(KEY_GENRE_TITLE_COLUMNS, value.name).apply()
        }

    /** How search results are laid out. */
    var searchTitleLayout: TitleLayout
        get() = TitleLayout.fromStorage(
            prefs.getString(KEY_SEARCH_TITLE_LAYOUT, null),
            TitleLayout.GRID,
        )
        set(value) {
            prefs.edit().putString(KEY_SEARCH_TITLE_LAYOUT, value.name).apply()
        }

    var searchTitleColumns: TitleGridColumns
        get() = TitleGridColumns.fromStorage(prefs.getString(KEY_SEARCH_TITLE_COLUMNS, null))
        set(value) {
            prefs.edit().putString(KEY_SEARCH_TITLE_COLUMNS, value.name).apply()
        }

    /** The order the Lists screen asks Floppy for. */
    var listSort: ListSort
        get() = ListSort.fromApiValue(
            prefs.getString(KEY_LIST_SORT, ListSort.DEFAULT.apiValue),
        )
        set(value) {
            prefs.edit().putString(KEY_LIST_SORT, value.apiValue).apply()
        }

    fun seriesReminders(): Set<String> =
        prefs.getStringSet(KEY_SERIES_REMINDERS, emptySet()) ?: emptySet()

    fun toggleSeriesReminder(key: String, enabled: Boolean) {
        val updated = seriesReminders().toMutableSet()
        if (enabled) updated += key else updated -= key
        prefs.edit().putStringSet(KEY_SERIES_REMINDERS, updated).apply()
    }

    fun isSeriesReminderEnabled(key: String): Boolean = key in seriesReminders()

    val isConfigured: Boolean
        get() = !baseUrl.isNullOrBlank() && !apiToken.isNullOrBlank()

    fun clear() {
        prefs.edit().clear().apply()
        refreshCategories()
        _bottomNavOrder.value = BottomNav.DEFAULT
        _hiddenBottomNav.value = emptySet()
    }

    fun recentSearches(limit: Int = 8): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }.distinct().take(limit)
        }.getOrDefault(emptyList())
    }

    fun pushRecentSearch(query: String, limit: Int = 8) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + recentSearches(limit = limit))
            .distinct()
            .take(limit)
        val array = JSONArray()
        updated.forEach { array.put(it) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, array.toString()).apply()
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    fun saveBrowseFilter(mediaType: String, json: String) {
        prefs.edit().putString(KEY_BROWSE_FILTER_PREFIX + mediaType, json).apply()
    }

    fun loadBrowseFilter(mediaType: String): String? =
        prefs.getString(KEY_BROWSE_FILTER_PREFIX + mediaType, null)

    data class SavedServer(
        val id: String,
        val name: String,
        val baseUrl: String,
        val apiToken: String,
    )

    fun savedServers(): List<SavedServer> {
        val raw = prefs.getString(KEY_SAVED_SERVERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").ifBlank { return@mapNotNull null }
                val name = item.optString("name").ifBlank { "Server" }
                val baseUrl = item.optString("baseUrl")
                val apiToken = item.optString("apiToken")
                if (baseUrl.isBlank()) return@mapNotNull null
                SavedServer(id, name, baseUrl, apiToken)
            }
        }.getOrDefault(emptyList())
    }

    fun saveServer(name: String, baseUrl: String, apiToken: String): SavedServer {
        val normalized = BaseUrlNormalizer.normalize(baseUrl)
        val updated = savedServers().toMutableList()
        val existingIndex = updated.indexOfFirst { it.baseUrl == normalized }
        val server = SavedServer(
            id = if (existingIndex >= 0) updated[existingIndex].id else UUID.randomUUID().toString(),
            name = name.ifBlank { "Server ${updated.size + 1}" },
            baseUrl = normalized,
            apiToken = apiToken.trim(),
        )
        if (existingIndex >= 0) updated[existingIndex] = server else updated += server
        val array = JSONArray()
        updated.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("baseUrl", s.baseUrl)
                    .put("apiToken", s.apiToken),
            )
        }
        prefs.edit().putString(KEY_SAVED_SERVERS, array.toString()).apply()
        return server
    }

    fun removeServer(id: String) {
        val updated = savedServers().filterNot { it.id == id }
        val array = JSONArray()
        updated.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("baseUrl", s.baseUrl)
                    .put("apiToken", s.apiToken),
            )
        }
        prefs.edit().putString(KEY_SAVED_SERVERS, array.toString()).apply()
    }

    fun getRecentMedia(limit: Int = 60): List<SearchResult> {
        val raw = prefs.getString(KEY_RECENT_MEDIA, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val items = mutableListOf<SearchResult>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val mediaId = item.optString("mediaId")
                val source = item.optString("source")
                val mediaType = item.optString("mediaType")
                if (mediaId.isBlank() || source.isBlank() || mediaType.isBlank()) continue
                items += SearchResult(
                    mediaId = mediaId,
                    source = source,
                    mediaType = mediaType,
                    title = item.optString("title").ifBlank { null },
                    image = item.optString("image").ifBlank { null },
                    lastWatchedAt = item.optString("lastWatchedAt").ifBlank { null },
                )
            }
            items.take(limit)
        }.getOrDefault(emptyList())
    }

    fun pushRecentMedia(item: SearchResult, maxItems: Int = 60) {
        val existing = getRecentMedia(limit = maxItems)
            .filterNot { it.mediaId == item.mediaId && it.source == item.source && it.mediaType == item.mediaType }
        val updated = listOf(item) + existing
        val array = JSONArray()
        updated.take(maxItems).forEach { media ->
            val payload = JSONObject()
                .put("mediaId", media.mediaId)
                .put("source", media.source)
                .put("mediaType", media.mediaType)
                .put("title", media.title)
                .put("image", media.image)
                .put("lastWatchedAt", media.lastWatchedAt)
            array.put(payload)
        }
        prefs.edit().putString(KEY_RECENT_MEDIA, array.toString()).apply()
    }

    /** Watched episode keys for shows whose episodes aren't tracked individually
     *  (e.g. anime). Persisted so the watched state survives navigation. */
    fun watchedEpisodeKeys(): Set<String> {
        val set = appContext.getSharedPreferences("disketarr_watched_episodes", Context.MODE_PRIVATE)
            .getStringSet("keys", emptySet()) ?: emptySet()

        return set
    }

    fun setWatchedEpisodeKeys(keys: Set<String>) {
        val ok = appContext.getSharedPreferences("disketarr_watched_episodes", Context.MODE_PRIVATE)
            .edit().putStringSet("keys", keys).commit()

    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_TOKEN = "api_token"
        private const val KEY_RECENT_MEDIA = "recent_media"
        private const val KEY_SELECTED_THEME = "selected_theme"
        private const val KEY_HIDE_SPECIAL_EPISODES = "hide_special_episodes"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val KEY_BROWSE_FILTER_PREFIX = "browse_filter_"
        private const val KEY_EPISODE_REMINDERS = "episode_reminders"
        private const val KEY_RATING_AFTER_WATCHED = "rating_after_watched"
        private const val KEY_REMINDER_LEAD_MINUTES = "reminder_lead_minutes"
        private const val KEY_SELECTED_CATEGORIES = "selected_categories"
        private const val KEY_AVAILABLE_CATEGORIES = "available_categories"
        private const val KEY_BOTTOM_NAV_ORDER = "bottom_nav_order"
        private const val KEY_BOTTOM_NAV_HIDDEN = "bottom_nav_hidden"
        private const val KEY_ANIME_LIBRARY_MODE = "anime_library_mode"
        private const val KEY_SERIES_REMINDERS = "series_reminders"
        private const val KEY_LIST_SORT = "list_sort"
        private const val KEY_PERSON_TITLE_LAYOUT = "person_title_layout"
        private const val KEY_LIST_TITLE_LAYOUT = "list_title_layout"
        private const val KEY_PERSON_TITLE_COLUMNS = "person_title_columns"
        private const val KEY_LIST_TITLE_COLUMNS = "list_title_columns"
        private const val KEY_GENRE_TITLE_LAYOUT = "genre_title_layout"
        private const val KEY_GENRE_TITLE_COLUMNS = "genre_title_columns"
        private const val KEY_SEARCH_TITLE_LAYOUT = "search_title_layout"
        private const val KEY_SEARCH_TITLE_COLUMNS = "search_title_columns"
        private const val KEY_SAVED_SERVERS = "saved_servers"
    }
}
