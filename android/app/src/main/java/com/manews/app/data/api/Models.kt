package com.manews.app.data.api

import com.google.gson.annotations.SerializedName

data class FeedResponse(
    @SerializedName("articles") val articles: List<ArticleDto> = emptyList(),
    @SerializedName("next_cursor") val nextCursor: String? = null,
    @SerializedName("has_more") val hasMore: Boolean = false,
    @SerializedName("active_sources") val activeSources: List<String> = emptyList(),
    // Nullable: older servers do not send it (Gson ignores Kotlin defaults). Ids hidden/deleted by the admin.
    @SerializedName("removed_ids") val removedIds: List<String>? = null
)

data class ArticleDto(
    @SerializedName("id") val id: String,
    @SerializedName("url") val url: String,
    @SerializedName("title") val title: String,
    @SerializedName("title_original") val titleOriginal: String? = null,
    @SerializedName("source") val source: String,
    @SerializedName("source_id") val sourceId: String,
    @SerializedName("category") val category: String,
    @SerializedName("category_id") val categoryId: String? = null,
    @SerializedName("lang") val lang: String = "vi",
    @SerializedName("thumbnail") val thumbnail: String? = null,
    @SerializedName("published_at") val publishedAt: String,
    @SerializedName("takeaways") val takeaways: List<String> = emptyList(),
    @SerializedName("takeaways_original") val takeawaysOriginal: List<String>? = null,
    @SerializedName("cluster_id") val clusterId: String? = null,
    @SerializedName("sentiment") val sentiment: String? = null,
    @SerializedName("impact") val impact: String? = null,
    @SerializedName("related_sources") val relatedSources: List<RelatedSourceDto>? = null,
    // Nullable on purpose: Gson ignores Kotlin defaults, and the feed endpoint does not send this field
    @SerializedName("related_articles") val relatedArticles: List<RelatedArticleDto>? = null,
    @SerializedName("highlights") val highlights: List<HighlightDto> = emptyList()
)

data class RelatedSourceDto(
    @SerializedName("id") val id: String,
    @SerializedName("source_id") val sourceId: String,
    @SerializedName("source_name") val sourceName: String,
    @SerializedName("title") val title: String,
    @SerializedName("url") val url: String,
    @SerializedName("published_at") val publishedAt: String? = null
)

data class RelatedArticleDto(
    @SerializedName("id") val id: String,
    @SerializedName("source_id") val sourceId: String,
    @SerializedName("source_name") val sourceName: String,
    @SerializedName("title") val title: String,
    @SerializedName("thumbnail") val thumbnail: String? = null,
    @SerializedName("published_at") val publishedAt: String? = null,
    @SerializedName("lang") val lang: String? = null,
    @SerializedName("category") val category: String? = null,
    /** "topic" = same topic as the open article; "category" = recent story of the same category. */
    @SerializedName("match") val match: String? = null
)

data class HighlightDto(
    @SerializedName("text") val text: String,
    @SerializedName("text_original") val textOriginal: String? = null,
    @SerializedName("type") val type: String = "lead" // "metric" | "quote" | "lead"
)

data class CategoryDto(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("display_order") val displayOrder: Int = 0
)

data class SourceDto(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("is_active") val isActive: Boolean = true
)
