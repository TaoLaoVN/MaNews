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

/** What happens to a feed card once the article has been opened. */
enum class ReadCardStyle(val title: String, val tip: String) {
    DIM(
        "Mờ & gọn",
        "Bài đã xem được làm mờ. Ở dạng danh sách sẽ thu gọn (bỏ tóm tắt, ảnh nhỏ lại), ở dạng lưới chỉ làm mờ."
    ),
    HIDE(
        "Ẩn",
        "Bài đã xem sẽ được ẩn khỏi danh sách."
    ),
    NONE(
        "Giữ nguyên",
        "Không có sự khác biệt giữa bài đã xem và chưa xem."
    )
}

/** Read-aloud speed. */
enum class SpeechRate(val title: String, val rate: Float) {
    SLOW("x0.5", 0.5f),
    NORMAL("x1", 1.0f),
    FAST("x2", 2.0f)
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

    private val _readCardStyle = MutableStateFlow(loadReadCardStyle())
    val readCardStyle: StateFlow<ReadCardStyle> = _readCardStyle.asStateFlow()

    private fun loadReadCardStyle(): ReadCardStyle {
        val name = prefs.getString(KEY_READ_CARD_STYLE, ReadCardStyle.DIM.name)
        return try {
            ReadCardStyle.valueOf(name ?: ReadCardStyle.DIM.name)
        } catch (_: Exception) {
            ReadCardStyle.DIM
        }
    }

    fun setReadCardStyle(style: ReadCardStyle) {
        prefs.edit().putString(KEY_READ_CARD_STYLE, style.name).apply()
        _readCardStyle.value = style
    }

    private val _speechRate = MutableStateFlow(
        SpeechRate.entries.find { it.name == prefs.getString(KEY_SPEECH_RATE, null) } ?: SpeechRate.NORMAL
    )
    val speechRate: StateFlow<SpeechRate> = _speechRate.asStateFlow()

    fun setSpeechRate(rate: SpeechRate) {
        prefs.edit().putString(KEY_SPEECH_RATE, rate.name).apply()
        _speechRate.value = rate
    }

    /** Whether reading goes on to the next article of the list. */
    private val _continuousListen = MutableStateFlow(prefs.getBoolean(KEY_CONTINUOUS_LISTEN, false))
    val continuousListen: StateFlow<Boolean> = _continuousListen.asStateFlow()

    fun setContinuousListen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUOUS_LISTEN, enabled).apply()
        _continuousListen.value = enabled
    }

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

    // Ids of articles explicitly hidden by the user (swipe to hide)
    private val hiddenList = LinkedHashSet<String>(
        (prefs.getString(KEY_HIDDEN_ARTICLE_IDS, "") ?: "").split(',').filter { it.isNotBlank() }
    )
    private val _hiddenArticleIds = MutableStateFlow<Set<String>>(hiddenList.toSet())
    val hiddenArticleIds: StateFlow<Set<String>> = _hiddenArticleIds.asStateFlow()

    fun hideArticle(id: String) {
        if (id in hiddenList) return
        hiddenList.add(id)
        while (hiddenList.size > MAX_HIDDEN_IDS) hiddenList.remove(hiddenList.first())
        prefs.edit().putString(KEY_HIDDEN_ARTICLE_IDS, hiddenList.joinToString(",")).apply()
        _hiddenArticleIds.value = hiddenList.toSet()
    }

    fun unhideArticle(id: String) {
        if (hiddenList.remove(id)) {
            prefs.edit().putString(KEY_HIDDEN_ARTICLE_IDS, hiddenList.joinToString(",")).apply()
            _hiddenArticleIds.value = hiddenList.toSet()
        }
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

    fun removeBookmark(id: String) {
        if (bookmarkList.remove(id)) {
            prefs.edit().putString(KEY_BOOKMARKS, bookmarkList.joinToString(",")).apply()
            _bookmarkIds.value = bookmarkList.toList()
        }
    }

    fun restoreBookmark(id: String, index: Int = 0) {
        if (!bookmarkList.contains(id)) {
            val insertAt = index.coerceIn(0, bookmarkList.size)
            bookmarkList.add(insertAt, id)
            prefs.edit().putString(KEY_BOOKMARKS, bookmarkList.joinToString(",")).apply()
            _bookmarkIds.value = bookmarkList.toList()
        }
    }

    private val _dockHintSeen = MutableStateFlow(prefs.getBoolean(KEY_DOCK_HINT_SEEN, false))
    val dockHintSeen: StateFlow<Boolean> = _dockHintSeen.asStateFlow()

    fun markDockHintSeen() {
        if (_dockHintSeen.value) return
        prefs.edit().putBoolean(KEY_DOCK_HINT_SEEN, true).apply()
        _dockHintSeen.value = true
    }

    /** versionCode of the update the user answered "later" to; it is not offered on start again. */
    var postponedUpdate: Int
        get() = prefs.getInt(KEY_POSTPONED_UPDATE, 0)
        set(value) = prefs.edit().putInt(KEY_POSTPONED_UPDATE, value).apply()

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
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_CONTINUOUS_LISTEN = "continuous_listen"
        private const val KEY_LANG_MODE = "article_lang_mode"
        private const val KEY_BOOKMARKS = "bookmark_article_ids"
        private const val KEY_DOCK_HINT_SEEN = "dock_hint_seen"
        private const val KEY_READ_IDS = "read_article_ids"
        private const val KEY_READ_CARD_STYLE = "read_card_style"
        private const val KEY_HIDDEN_ARTICLE_IDS = "hidden_article_ids"
        private const val KEY_POSTPONED_UPDATE = "postponed_update_version"
        private const val MAX_READ_IDS = 1000
        private const val MAX_HIDDEN_IDS = 1000
    }
}
