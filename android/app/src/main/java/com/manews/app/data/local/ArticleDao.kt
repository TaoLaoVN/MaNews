package com.manews.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ArticleDao {

    @Query("SELECT * FROM articles ORDER BY publishedAt DESC")
    fun getAllArticlesFlow(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE (categoryId = :categoryId OR category = :categoryId) ORDER BY publishedAt DESC")
    fun getArticlesByCategoryFlow(categoryId: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE lang = :lang ORDER BY publishedAt DESC")
    fun getArticlesByLangFlow(lang: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE (categoryId = :categoryId OR category = :categoryId) AND lang = :lang ORDER BY publishedAt DESC")
    fun getArticlesByCategoryAndLangFlow(categoryId: String, lang: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE id IN (:ids)")
    suspend fun getArticlesByIds(ids: List<String>): List<ArticleEntity>

    @Transaction
    @Query("SELECT * FROM articles WHERE id = :id LIMIT 1")
    suspend fun getArticleWithHighlights(id: String): ArticleWithHighlights?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArticles(articles: List<ArticleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArticle(article: ArticleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlights(highlights: List<HighlightEntity>)

    @Query(
        "UPDATE articles SET clusterId = :clusterId, relatedSources = :relatedSources, " +
            "relatedArticles = :relatedArticles, relatedFetchedAt = :fetchedAt WHERE id = :id"
    )
    suspend fun updateRelated(
        id: String,
        clusterId: String?,
        relatedSources: List<RelatedSourceItem>,
        relatedArticles: List<RelatedArticleItem>,
        fetchedAt: Long
    )

    @Query("DELETE FROM highlights WHERE articleId = :articleId")
    suspend fun deleteHighlightsByArticleId(articleId: String)

    @Transaction
    suspend fun upsertArticleDetail(article: ArticleEntity, highlights: List<HighlightEntity>) {
        insertArticle(article)
        deleteHighlightsByArticleId(article.id)
        insertHighlights(highlights)
    }

    /**
     * Requirement: Delete articles from inactive sources immediately upon sync
     */
    @Query("DELETE FROM articles WHERE sourceId NOT IN (:activeSourceIds)")
    suspend fun deleteArticlesByInactiveSources(activeSourceIds: List<String>)

    @Query("DELETE FROM articles WHERE cachedAt < :thresholdMillis")
    suspend fun deleteOldArticles(thresholdMillis: Long)

    @Query("SELECT id FROM articles WHERE publishedAt < :cutoffIso")
    suspend fun getArticleIdsPublishedBefore(cutoffIso: String): List<String>

    @Query("DELETE FROM articles WHERE id IN (:ids)")
    suspend fun deleteArticlesByIds(ids: List<String>)

    @Query("DELETE FROM highlights WHERE articleId IN (:ids)")
    suspend fun deleteHighlightsByArticleIds(ids: List<String>)

    @Query("DELETE FROM articles")
    suspend fun clearAll()
}
