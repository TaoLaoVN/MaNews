package com.manews.app.data.api

import com.google.gson.annotations.SerializedName

data class FeedResponse(
    @SerializedName("articles") val articles: List<ArticleDto> = emptyList(),
    @SerializedName("next_cursor") val nextCursor: String? = null,
    @SerializedName("has_more") val hasMore: Boolean = false,
    @SerializedName("active_sources") val activeSources: List<String> = emptyList()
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
    @SerializedName("highlights") val highlights: List<HighlightDto> = emptyList()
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
