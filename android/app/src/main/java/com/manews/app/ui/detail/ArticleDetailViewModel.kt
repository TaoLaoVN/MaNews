package com.manews.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.manews.app.data.local.ArticleWithHighlights
import com.manews.app.data.repository.NewsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val articleWithHighlights: ArticleWithHighlights? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val expandedOriginalHighlightIds: Set<Long> = emptySet()
)

class ArticleDetailViewModel(
    private val repository: NewsRepository,
    private val articleId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    init {
        loadArticleDetail()
    }

    fun loadArticleDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.getArticleDetail(articleId)
            result.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        articleWithHighlights = data
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "Không thể tải chi tiết bài viết"
                    )
                }
            }
        }
    }

    fun toggleOriginalText(highlightId: Long) {
        _uiState.update { current ->
            val set = current.expandedOriginalHighlightIds.toMutableSet()
            if (set.contains(highlightId)) set.remove(highlightId) else set.add(highlightId)
            current.copy(expandedOriginalHighlightIds = set)
        }
    }

    class Factory(
        private val repository: NewsRepository,
        private val articleId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArticleDetailViewModel(repository, articleId) as T
        }
    }
}
