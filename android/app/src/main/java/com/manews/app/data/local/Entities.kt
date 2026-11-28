package com.manews.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "articles",
    indices = [
        Index("publishedAt"),
        Index("categoryId"),
        Index("sourceId")
    ]
)
data class ArticleEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val titleOriginal: String? = null,
    val source: String,
    val sourceId: String,
    val category: String,
    val categoryId: String? = null,
    val lang: String = "vi",
    val thumbnail: String? = null,
    val publishedAt: String,
    val takeaways: List<String> = emptyList(),
    /** English originals of [takeaways] when they hold a Gemini Vietnamese translation (else empty). */
    val takeawaysOriginal: List<String> = emptyList(),
    val clusterId: String? = null,
    val sentiment: String? = null,
    val impact: String? = null,
    val relatedSources: List<RelatedSourceItem> = emptyList(),
    val relatedArticles: List<RelatedArticleItem> = emptyList(),
    /** Epoch millis when [relatedSources] / [relatedArticles] were last fetched from the detail endpoint (0 = never). */
    val relatedFetchedAt: Long = 0,
    val cachedAt: Long = System.currentTimeMillis()
)

data class RelatedSourceItem(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val url: String
)

/** A story on the same topic (or, as a filler, the same category) shown under "Bài liên quan". */
data class RelatedArticleItem(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val thumbnail: String?,
    val publishedAt: String,
    val lang: String,
    val category: String,
    /** "topic" or "category". */
    val match: String
)

/**
 * On-device (ML Kit) EN -> VI translation cache, keyed by SHA-256 of the English text.
 * Only used until the server provides a Gemini translation for the article.
 */
@Entity(tableName = "translations")
data class TranslationEntity(
    @PrimaryKey val key: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "highlights",
    indices = [Index("articleId")]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val articleId: String,
    val position: Int = 0,
    val text: String,
    val textOriginal: String? = null,
    val type: String = "lead" // "metric" | "quote" | "lead"
)

data class ArticleWithHighlights(
    @Embedded val article: ArticleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "articleId"
    )
    val highlights: List<HighlightEntity> = emptyList()
)
