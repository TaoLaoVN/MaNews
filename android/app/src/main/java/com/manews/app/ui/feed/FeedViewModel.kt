package com.manews.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.repository.NewsRepository
import com.manews.app.data.repository.NewsScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val errorMessage: String? = null
)

class FeedViewModel(private val repository: NewsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private var articlesJob: Job? = null

    val categories = listOf(
        CategoryItem("all", "Tất cả"),
        CategoryItem("thoi-su", "Thời sự"),
        CategoryItem("the-gioi", "Thế giới"),
        CategoryItem("kinh-te", "Kinh tế"),
        CategoryItem("cong-nghe", "Công nghệ"),
        CategoryItem("the-thao", "Thể thao"),
        CategoryItem("giai-tri", "Giải trí"),
        CategoryItem("suc-khoe", "Sức khỏe")
    )

    init {
        observeArticles()
        refresh()
    }

    private fun observeArticles() {
        articlesJob?.cancel()
        val currentCategory = _uiState.value.selectedCategory
        val currentScope = _uiState.value.selectedScope

        articlesJob = viewModelScope.launch {
            repository.observeArticles(currentCategory, currentScope).collect { list ->
                _uiState.update { it.copy(articles = list) }
            }
        }
    }

    fun selectCategory(categoryId: String) {
        if (_uiState.value.selectedCategory == categoryId) return
        _uiState.update { it.copy(selectedCategory = categoryId, nextCursor = null, hasMore = false) }
        observeArticles()
        refresh()
    }

    fun selectScope(scope: NewsScope) {
        if (_uiState.value.selectedScope == scope) return
        _uiState.update { it.copy(selectedScope = scope) }
        observeArticles()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = repository.refreshFeed(_uiState.value.selectedCategory)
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
            val result = repository.loadMoreFeed(state.selectedCategory, state.nextCursor)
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

    class Factory(private val repository: NewsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FeedViewModel(repository) as T
        }
    }
}
