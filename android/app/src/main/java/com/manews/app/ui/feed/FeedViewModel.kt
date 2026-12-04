package com.manews.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.data.repository.NewsScope
import com.manews.app.ui.common.textsNeedingMachineTranslation
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoryItem(val id: String, val name: String)

data class FeedUiState(
    val articles: List<ArticleEntity> = emptyList(),
    val selectedCategory: String = "all",
    val selectedScope: NewsScope = NewsScope.ALL,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    /** See MaNewsApp.openedAt: when it changes, the list returns to the newest articles. */
    val openedAt: Long = 0L,
    /** On-device EN -> VI translations (English text -> Vietnamese), for English articles Gemini hasn't translated yet. */
    val machineTranslations: Map<String, String> = emptyMap(),
    /** True when the on-device language pack could not be downloaded (needs internet once). */
    val machineTranslationUnavailable: Boolean = false
)

class FeedViewModel(
    private val repository: NewsRepository,
    private val preferences: UserPreferences,
    openedAt: StateFlow<Long>
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState(openedAt = openedAt.value))
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    val langMode: StateFlow<ArticleLangMode> = preferences.langMode

    private var articlesJob: Job? = null
    private var translateJob: Job? = null

    val categories = listOf(
        CategoryItem("all", "Tất cả"),
        CategoryItem("thoi-su", "Thời sự"),
        CategoryItem("the-gioi", "Thế giới"),
        CategoryItem("kinh-te", "Kinh tế"),
        CategoryItem("cong-nghe", "Công nghệ"),
        CategoryItem("the-thao", "Thể thao"),
        CategoryItem("giai-tri", "Giải trí"),
        CategoryItem("suc-khoe", "Sức khỏe"),
        CategoryItem("chuyen-la", "Chuyện lạ")
    )

    fun observeCategoryArticles(categoryId: String): kotlinx.coroutines.flow.Flow<List<ArticleEntity>> {
        return repository.observeArticles(categoryId, _uiState.value.selectedScope)
    }

    init {
        observeArticles()
        refresh()
        // Reopened after a while in the background: fetch what is new
        viewModelScope.launch {
            openedAt.drop(1).collect { time ->
                _uiState.update { it.copy(openedAt = time) }
                refresh()
            }
        }
        // Switching language mode: translate on-device when Vietnamese is now wanted
        viewModelScope.launch {
            preferences.langMode.drop(1).collect { requestMachineTranslation() }
        }
    }

    private fun observeArticles() {
        articlesJob?.cancel()
        val currentCategory = _uiState.value.selectedCategory
        val currentScope = _uiState.value.selectedScope

        articlesJob = viewModelScope.launch {
            repository.observeArticles(currentCategory, currentScope).collect { list ->
                _uiState.update { it.copy(articles = list) }
                requestMachineTranslation()
            }
        }
    }

    /**
     * Stopgap translation: English articles that Gemini has not translated yet get a Vietnamese title and
     * preview on-device (ML Kit, cached). Once the server provides the Gemini version it replaces these.
     */
    private fun requestMachineTranslation() {
        if (preferences.langMode.value == ArticleLangMode.EN) return
        val state = _uiState.value
        // Texts to translate, grouped by source language (English / Russian)
        val neededByLang = state.articles
            .take(MAX_TRANSLATED_ARTICLES)
            .groupBy { it.lang }
            .mapValues { (_, list) ->
                list.flatMap { it.textsNeedingMachineTranslation(includeAllTakeaways = false) }
                    .map { it.trim() }
                    .distinct()
                    .filter { it !in state.machineTranslations }
            }
            .filterValues { it.isNotEmpty() }
        if (neededByLang.isEmpty()) return

        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            var allOk = true
            for ((lang, needed) in neededByLang) {
                val ok = repository.machineTranslate(needed, lang) { original, vietnamese ->
                    _uiState.update { it.copy(machineTranslations = it.machineTranslations + (original to vietnamese)) }
                }
                if (!ok) allOk = false
            }
            _uiState.update { it.copy(machineTranslationUnavailable = !allOk) }
        }
    }

    fun setLangMode(mode: ArticleLangMode) {
        preferences.setLangMode(mode)
    }

    fun selectCategory(categoryId: String) {
        if (_uiState.value.selectedCategory == categoryId) return
        _uiState.update { it.copy(selectedCategory = categoryId, nextCursor = null, hasMore = false) }
        observeArticles()
        refresh()
    }

    fun selectScope(scope: NewsScope) {
        if (_uiState.value.selectedScope == scope) return
        _uiState.update { it.copy(selectedScope = scope, nextCursor = null, hasMore = false) }
        observeArticles()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = repository.refreshFeed(
                _uiState.value.selectedCategory,
                _uiState.value.selectedScope,
                protectedIds = preferences.bookmarkIds.value
            )
            result.onSuccess { (nextCursor, hasMore) ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        nextCursor = nextCursor,
                        hasMore = hasMore
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        errorMessage = error.localizedMessage ?: "Không thể kết nối máy chủ"
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || !state.hasMore || state.nextCursor == null) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = repository.loadMoreFeed(state.selectedCategory, state.nextCursor, state.selectedScope)
            result.onSuccess { (nextCursor, hasMore) ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        nextCursor = nextCursor,
                        hasMore = hasMore
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    class Factory(
        private val repository: NewsRepository,
        private val preferences: UserPreferences,
        private val openedAt: StateFlow<Long>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FeedViewModel(repository, preferences, openedAt) as T
        }
    }

    private companion object {
        const val MAX_TRANSLATED_ARTICLES = 30
    }
}
