package com.manews.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.ArticleWithHighlights
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.ui.common.hasGeminiTranslation
import com.manews.app.ui.common.isForeign
import com.manews.app.ui.common.textsNeedingMachineTranslation
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val articleWithHighlights: ArticleWithHighlights? = null,
    val isLoading: Boolean = true,
    /** True while the full article is fetched in the background behind an already visible cached copy. */
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    /** On-device EN -> VI translations (English text -> Vietnamese), used until Gemini's version exists. */
    val machineTranslations: Map<String, String> = emptyMap(),
    val machineTranslationUnavailable: Boolean = false
)

class ArticleDetailViewModel(
    private val repository: NewsRepository,
    private val preferences: UserPreferences,
    private val articleId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val langMode: StateFlow<ArticleLangMode> = preferences.langMode

    private var translateJob: Job? = null

    init {
        loadArticleDetail()
        viewModelScope.launch {
            preferences.langMode.drop(1).collect { requestMachineTranslation() }
        }
    }

    fun loadArticleDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            // Show the feed's cached copy right away; the network fetch below only fills in/refreshes the rest
            if (_uiState.value.articleWithHighlights == null) {
                repository.getCachedArticle(articleId)?.let { cached ->
                    _uiState.update { it.copy(articleWithHighlights = cached, isLoading = false, isRefreshing = true) }
                    requestMachineTranslation()
                }
            }
            val result = repository.getArticleDetail(articleId)
            result.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        articleWithHighlights = data
                    )
                }
                requestMachineTranslation()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = error.localizedMessage ?: "Không thể tải chi tiết bài viết"
                    )
                }
            }
        }
    }

    fun setLangMode(mode: ArticleLangMode) {
        preferences.setLangMode(mode)
    }

    /** True while the Vietnamese shown comes from the on-device translator rather than Gemini. */
    fun usesMachineTranslation(): Boolean {
        val article = _uiState.value.articleWithHighlights?.article ?: return false
        return article.isForeign() && !article.hasGeminiTranslation()
    }

    private fun requestMachineTranslation() {
        if (preferences.langMode.value == ArticleLangMode.EN) return
        val data = _uiState.value.articleWithHighlights ?: return
        val article = data.article
        if (!article.isForeign() || article.hasGeminiTranslation()) return

        val needed = (article.textsNeedingMachineTranslation(includeAllTakeaways = true) + data.highlights.map { it.text })
            .map { it.trim() }
            .distinct()
            .filter { it !in _uiState.value.machineTranslations }
        if (needed.isEmpty()) return

        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            val ok = repository.machineTranslate(needed, article.lang) { original, vietnamese ->
                _uiState.update { it.copy(machineTranslations = it.machineTranslations + (original to vietnamese)) }
            }
            _uiState.update { it.copy(machineTranslationUnavailable = !ok) }
        }
    }

    class Factory(
        private val repository: NewsRepository,
        private val preferences: UserPreferences,
        private val articleId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArticleDetailViewModel(repository, preferences, articleId) as T
        }
    }
}
