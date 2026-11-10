package com.manews.app.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val title: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Giao diện sáng"),
    DARK("Giao diện tối")
}

enum class FontSizeScale(val title: String, val scale: Float) {
    SMALL("Nhỏ", 0.88f),
    MEDIUM("Chuẩn", 1.0f),
    LARGE("Lớn", 1.18f)
}

/** How English (international) articles are shown. */
enum class ArticleLangMode(val title: String) {
    EN("EN"),
    VI("VI"),
    BILINGUAL("Song ngữ")
}

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _fontSize = MutableStateFlow(loadFontSize())
    val fontSize: StateFlow<FontSizeScale> = _fontSize.asStateFlow()

    private val _isGridView = MutableStateFlow(loadIsGridView())
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _langMode = MutableStateFlow(loadLangMode())
    val langMode: StateFlow<ArticleLangMode> = _langMode.asStateFlow()

    // Ids of opened articles, oldest first; capped so the preference never grows unbounded
    private val readList = LinkedHashSet<String>(
        (prefs.getString(KEY_READ_IDS, "") ?: "").split(',').filter { it.isNotBlank() }
    )
    private val _readIds = MutableStateFlow<Set<String>>(readList.toSet())
    val readIds: StateFlow<Set<String>> = _readIds.asStateFlow()

    fun markRead(id: String) {
        if (id in readList && readList.last() == id) return
        readList.remove(id)
        readList.add(id)
        while (readList.size > MAX_READ_IDS) readList.remove(readList.first())
        prefs.edit().putString(KEY_READ_IDS, readList.joinToString(",")).apply()
        _readIds.value = readList.toSet()
    }

    // Saved ("read later") article ids, newest first
    private val bookmarkList = ArrayList<String>(
        (prefs.getString(KEY_BOOKMARKS, "") ?: "").split(',').filter { it.isNotBlank() }
    )
    private val _bookmarkIds = MutableStateFlow<List<String>>(bookmarkList.toList())
    val bookmarkIds: StateFlow<List<String>> = _bookmarkIds.asStateFlow()

    fun toggleBookmark(id: String) {
        if (!bookmarkList.remove(id)) bookmarkList.add(0, id)
        prefs.edit().putString(KEY_BOOKMARKS, bookmarkList.joinToString(",")).apply()
        _bookmarkIds.value = bookmarkList.toList()
    }

    private val _dockHintSeen = MutableStateFlow(prefs.getBoolean(KEY_DOCK_HINT_SEEN, false))
    val dockHintSeen: StateFlow<Boolean> = _dockHintSeen.asStateFlow()

    fun markDockHintSeen() {
        if (_dockHintSeen.value) return
        prefs.edit().putBoolean(KEY_DOCK_HINT_SEEN, true).apply()
        _dockHintSeen.value = true
    }

    private fun loadLangMode(): ArticleLangMode {
        val name = prefs.getString(KEY_LANG_MODE, ArticleLangMode.VI.name)
        return try {
            ArticleLangMode.valueOf(name ?: ArticleLangMode.VI.name)
        } catch (_: Exception) {
            ArticleLangMode.VI
        }
    }

    fun setLangMode(mode: ArticleLangMode) {
        prefs.edit().putString(KEY_LANG_MODE, mode.name).apply()
        _langMode.value = mode
    }

    private fun loadThemeMode(): AppThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return try {
            AppThemeMode.valueOf(name ?: AppThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            AppThemeMode.SYSTEM
        }
    }

    private fun loadFontSize(): FontSizeScale {
        val name = prefs.getString(KEY_FONT_SIZE, FontSizeScale.MEDIUM.name)
        return try {
            FontSizeScale.valueOf(name ?: FontSizeScale.MEDIUM.name)
        } catch (_: Exception) {
            FontSizeScale.MEDIUM
        }
    }

    private fun loadIsGridView(): Boolean {
        return prefs.getBoolean(KEY_IS_GRID_VIEW, false)
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setFontSize(scale: FontSizeScale) {
        prefs.edit().putString(KEY_FONT_SIZE, scale.name).apply()
        _fontSize.value = scale
    }

    fun setGridView(isGrid: Boolean) {
        prefs.edit().putBoolean(KEY_IS_GRID_VIEW, isGrid).apply()
        _isGridView.value = isGrid
    }

    fun toggleGridView() {
        setGridView(!_isGridView.value)
    }

    companion object {
        private const val PREFS_NAME = "manews_user_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_IS_GRID_VIEW = "is_grid_view"
        private const val KEY_LANG_MODE = "article_lang_mode"
        private const val KEY_BOOKMARKS = "bookmark_article_ids"
        private const val KEY_DOCK_HINT_SEEN = "dock_hint_seen"
        private const val KEY_READ_IDS = "read_article_ids"
        private const val MAX_READ_IDS = 1000
    }
}
