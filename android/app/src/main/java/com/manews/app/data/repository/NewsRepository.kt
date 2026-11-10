package com.manews.app.data.repository

import com.manews.app.data.api.ArticleDto
import com.manews.app.data.api.HighlightDto
import com.manews.app.data.api.MaNewsApiService
import com.manews.app.data.local.ArticleDao
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleWithHighlights
import com.manews.app.data.local.HighlightEntity
import kotlinx.coroutines.flow.Flow

enum class NewsScope {
    ALL,
    DOMESTIC,      // lang == "vi"
    INTERNATIONAL  // lang != "vi" (e.g. "en")
}

class NewsRepository(
    private val api: MaNewsApiService,
    private val dao: ArticleDao
) {

    fun observeArticles(category: String?, scope: NewsScope): Flow<List<ArticleEntity>> {
        val catId = if (category.isNullOrBlank() || category == "all") null else category
        return when (scope) {
            NewsScope.ALL -> {
                if (catId == null) dao.getAllArticlesFlow()
                else dao.getArticlesByCategoryFlow(catId)
            }
            NewsScope.DOMESTIC -> {
                if (catId == null) dao.getArticlesByLangFlow("vi")
                else dao.getArticlesByCategoryAndLangFlow(catId, "vi")
            }
            NewsScope.INTERNATIONAL -> {
                if (catId == null) dao.getArticlesByLangFlow("en")
                else dao.getArticlesByCategoryAndLangFlow(catId, "en")
            }
        }
    }

    suspend fun refreshFeed(category: String? = null): Result<Pair<String?, Boolean>> {
        return try {
            val catParam = if (category.isNullOrBlank() || category == "all") null else category
            val response = api.getFeed(category = catParam, cursor = null, limit = 25)

            // 1. Sync inactive sources: delete from local cache
            if (response.activeSources.isNotEmpty()) {
                dao.deleteArticlesByInactiveSources(response.activeSources)
            }

            // 2. Save new articles to cache
            val entities = response.articles.map { it.toEntity() }
            dao.insertArticles(entities)

            Result.success(Pair(response.nextCursor, response.hasMore))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadMoreFeed(category: String? = null, cursor: String?): Result<Pair<String?, Boolean>> {
        if (cursor == null) return Result.success(Pair(null, false))
        return try {
            val catParam = if (category.isNullOrBlank() || category == "all") null else category
            val response = api.getFeed(category = catParam, cursor = cursor, limit = 20)

            val entities = response.articles.map { it.toEntity() }
            dao.insertArticles(entities)

            Result.success(Pair(response.nextCursor, response.hasMore))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getArticleDetail(id: String): Result<ArticleWithHighlights> {
        return try {
            // Check local cache first
            val cached = dao.getArticleWithHighlights(id)
            if (cached != null && cached.highlights.isNotEmpty()) {
                return Result.success(cached)
            }

            // Fetch from API
            val dto = api.getArticleDetail(id)
            val articleEntity = dto.toEntity()
            val highlightEntities = dto.highlights.mapIndexed { idx, h ->
                h.toEntity(dto.id, idx)
            }

            // Cache in Room
            dao.upsertArticleDetail(articleEntity, highlightEntities)

            val updated = dao.getArticleWithHighlights(id)
                ?: ArticleWithHighlights(articleEntity, highlightEntities)

            Result.success(updated)
        } catch (e: Exception) {
            // Fallback to cached article even if highlights are empty (offline mode)
            val cached = dao.getArticleWithHighlights(id)
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    private fun ArticleDto.toEntity(): ArticleEntity {
        return ArticleEntity(
            id = id,
            url = url,
            title = title,
            titleOriginal = titleOriginal,
            source = source,
            sourceId = sourceId,
            category = category,
            categoryId = categoryId ?: category,
            lang = lang,
            thumbnail = thumbnail,
            publishedAt = publishedAt,
            takeaways = takeaways
        )
    }

    private fun HighlightDto.toEntity(articleId: String, position: Int): HighlightEntity {
        return HighlightEntity(
            articleId = articleId,
            position = position,
            text = text,
            textOriginal = textOriginal,
            type = type
        )
    }
}
