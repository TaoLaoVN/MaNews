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
    val cachedAt: Long = System.currentTimeMillis()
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
