package com.manews.app.data.repository

import com.manews.app.data.api.ArticleDto
import com.manews.app.data.api.HighlightDto
import com.manews.app.data.api.RelatedArticleDto
import com.manews.app.data.api.RelatedSourceDto
import com.manews.app.data.api.MaNewsApiService
import com.manews.app.data.local.ArticleDao
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleWithHighlights
import com.manews.app.data.local.HighlightEntity
import com.manews.app.data.local.RelatedArticleItem
import com.manews.app.data.local.RelatedSourceItem
import com.manews.app.data.local.TranslationDao
import com.manews.app.data.local.TranslationEntity
import com.manews.app.data.translate.OnDeviceTranslator
import com.manews.app.data.translate.TranslationQuality
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class NewsScope {
    ALL,
    DOMESTIC,      // lang == "vi"
    INTERNATIONAL, // lang == "en" (shown in English / Vietnamese / bilingual, see ArticleLangMode)
    RUSSIA;        // lang == "ru" (same behaviour as INTERNATIONAL, original language is Russian)

    /** Language filter sent to the API / local cache. */
    val lang: String? get() = when (this) {
        ALL -> null
        DOMESTIC -> "vi"
        INTERNATIONAL -> "en"
        RUSSIA -> "ru"
    }
}

class NewsRepository(
    private val api: MaNewsApiService,
    private val dao: ArticleDao,
    private val translationDao: TranslationDao,
    private val onDeviceTranslator: OnDeviceTranslator
) {

    fun observeArticles(category: String?, scope: NewsScope): Flow<List<ArticleEntity>> {
        val catId = if (category.isNullOrBlank() || category == "all") null else category
        val lang = scope.lang
        return when {
            lang == null -> {
                if (catId == null) dao.getAllArticlesFlow()
                else dao.getArticlesByCategoryFlow(catId)
            }
            catId == null -> dao.getArticlesByLangFlow(lang)
            else -> dao.getArticlesByCategoryAndLangFlow(catId, lang)
        }
    }

    /** Cached articles for the given ids, in the order of [ids] (ids no longer cached are skipped). */
    suspend fun getArticlesByIds(ids: List<String>): List<ArticleEntity> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.chunked(500).flatMap { dao.getArticlesByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    /**
     * Loads the first page of the feed into the local cache.
     * [protectedIds] (the saved articles) are never pruned for age, so a saved article stays readable.
     */
    suspend fun refreshFeed(
        category: String? = null,
        scope: NewsScope = NewsScope.ALL,
        protectedIds: Collection<String> = emptyList()
    ): Result<Pair<String?, Boolean>> {
        return try {
            val catParam = if (category.isNullOrBlank() || category == "all") null else category
            val response = api.getFeed(category = catParam, cursor = null, limit = 25, lang = scope.lang)

            // 1. Sync inactive sources: delete from local cache
            if (response.activeSources.isNotEmpty()) {
                dao.deleteArticlesByInactiveSources(response.activeSources)
            }

            // 1b. Articles the admin hid or deleted (takedown): drop them from this device too, saved or not.
            response.removedIds?.takeIf { it.isNotEmpty() }?.let { removeArticles(it) }

            // 2. Save new articles to cache. REPLACE means an article that now carries a Gemini
            //    translation (titleOriginal set) overwrites the untranslated English copy.
            val existingArticles = dao.getArticlesByIds(response.articles.map { it.id }).associateBy { it.id }
            val entities = response.articles.map { dto ->
                val entity = dto.toEntity()
                val existing = existingArticles[entity.id]
                if (existing != null && (entity.sentiment == null || entity.impact == null)) {
                    entity.copy(
                        sentiment = entity.sentiment ?: existing.sentiment,
                        impact = entity.impact ?: existing.impact
                    )
                } else {
                    entity
                }
            }
            dao.insertArticles(entities)

            // 2b. The server keeps articles for RETENTION_DAYS only: do not let the local feed grow without bound.
            runCatching { pruneExpired(protectedIds) }

            // 3. Housekeeping: on-device translations are only a stopgap, don't keep them forever
            runCatching {
                translationDao.deleteOlderThan(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30))
            }

            Result.success(Pair(response.nextCursor, response.hasMore))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadMoreFeed(
        category: String? = null,
        cursor: String?,
        scope: NewsScope = NewsScope.ALL
    ): Result<Pair<String?, Boolean>> {
        if (cursor == null) return Result.success(Pair(null, false))
        return try {
            val catParam = if (category.isNullOrBlank() || category == "all") null else category
            val response = api.getFeed(category = catParam, cursor = cursor, limit = 20, lang = scope.lang)

            val existingArticles = dao.getArticlesByIds(response.articles.map { it.id }).associateBy { it.id }
            val entities = response.articles.map { dto ->
                val entity = dto.toEntity()
                val existing = existingArticles[entity.id]
                if (existing != null && (entity.sentiment == null || entity.impact == null)) {
                    entity.copy(
                        sentiment = entity.sentiment ?: existing.sentiment,
                        impact = entity.impact ?: existing.impact
                    )
                } else {
                    entity
                }
            }
            dao.insertArticles(entities)

            Result.success(Pair(response.nextCursor, response.hasMore))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Deletes articles (and their highlights) from the local cache. */
    suspend fun removeArticles(ids: Collection<String>) {
        ids.distinct().chunked(500).forEach { chunk ->
            dao.deleteHighlightsByArticleIds(chunk)
            dao.deleteArticlesByIds(chunk)
        }
    }

    /** Deletes cached articles older than the server's retention, except [protectedIds] (saved articles). */
    suspend fun pruneExpired(protectedIds: Collection<String>) {
        val format = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val cutoff = format.format(java.util.Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS)))
        val keep = protectedIds.toSet()
        removeArticles(dao.getArticleIdsPublishedBefore(cutoff).filter { it !in keep })
    }

    /** Whatever is already in the local DB (the feed row at least), for showing instantly while the detail loads. */
    suspend fun getCachedArticle(id: String): ArticleWithHighlights? = dao.getArticleWithHighlights(id)

    suspend fun getArticleDetail(id: String): Result<ArticleWithHighlights> {
        val cached = dao.getArticleWithHighlights(id)

        // An English article cached without a complete Gemini translation is re-fetched: the server may
        // have translated it since, and that version must replace the cached one.
        val awaitingGemini = cached != null && (cached.article.lang == "en" || cached.article.lang == "ru") && !cached.isFullyTranslated()
        if (cached != null && cached.highlights.isNotEmpty() && !awaitingGemini) {
            return Result.success(refreshRelatedIfStale(id, cached))
        }

        return try {
            val dto = api.getArticleDetail(id)
            val parsedEntity = dto.toEntity(fromDetail = true)
            val articleEntity = if (cached != null && (parsedEntity.sentiment == null || parsedEntity.impact == null)) {
                parsedEntity.copy(
                    sentiment = parsedEntity.sentiment ?: cached.article.sentiment,
                    impact = parsedEntity.impact ?: cached.article.impact
                )
            } else {
                parsedEntity
            }
            val highlightEntities = dto.highlights.mapIndexed { idx, h ->
                h.toEntity(dto.id, idx)
            }

            dao.upsertArticleDetail(articleEntity, highlightEntities)

            val updated = dao.getArticleWithHighlights(id)
                ?: ArticleWithHighlights(articleEntity, highlightEntities)

            // Gemini version arrived: drop the stopgap on-device translations of the old English text.
            if (awaitingGemini && updated.isFullyTranslated()) {
                runCatching { translationDao.deleteByKeys(cached!!.englishTexts().map(::sha256)) }
            }

            Result.success(updated)
        } catch (e: Exception) {
            // Offline / server error: keep showing what we have (even without highlights)
            if (cached != null) Result.success(cached) else Result.failure(e)
        }
    }

    /**
     * A cached article is complete, but its "related" lists come from the detail endpoint and go stale (new stories
     * appear all day): refetch them when older than [RELATED_TTL_MS]. Any failure keeps the cached article as is.
     */
    private suspend fun refreshRelatedIfStale(id: String, cached: ArticleWithHighlights): ArticleWithHighlights {
        val age = System.currentTimeMillis() - cached.article.relatedFetchedAt
        if (age in 0 until RELATED_TTL_MS) return cached
        return try {
            val dto = api.getArticleDetail(id)
            dao.updateRelated(
                id = id,
                clusterId = dto.clusterId,
                relatedSources = dto.relatedSources.orEmpty().toItems(),
                relatedArticles = dto.relatedArticles.orEmpty().toArticleItems(),
                fetchedAt = System.currentTimeMillis()
            )
            dao.getArticleWithHighlights(id) ?: cached
        } catch (e: Exception) {
            cached
        }
    }

    /**
     * On-device EN -> VI translation with a persistent cache. [onEach] is called for each text as soon as its
     * translation is known (cache hits first). Returns false if the ML Kit language pack is unavailable.
     */
    suspend fun machineTranslate(
        texts: List<String>,
        lang: String,
        onEach: (original: String, vietnamese: String) -> Unit
    ): Boolean {
        val distinct = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinct.isEmpty()) return true

        val cached = distinct.chunked(400)
            .flatMap { chunk -> translationDao.getByKeys(chunk.map(::sha256)) }
            .associate { it.key to it.text }

        val missing = mutableListOf<String>()
        for (text in distinct) {
            val hit = cached[sha256(text)]
            when {
                hit == null -> missing.add(text)
                // Earlier versions cached garbled output; ignore it so the original text is shown instead
                TranslationQuality.isPlausible(hit) -> onEach(text, hit)
            }
        }

        if (missing.isEmpty()) return true
        // "Unavailable" means the language pack is missing. One sentence failing to translate is not that:
        // skip it (it keeps its original text) and carry on with the rest.
        if (!onDeviceTranslator.ensureModel(lang)) return false

        for (text in missing) {
            val translated = onDeviceTranslator.translate(text, lang) ?: continue
            translationDao.insert(TranslationEntity(key = sha256(text), text = translated))
            onEach(text, translated)
        }
        return true
    }

    private fun ArticleDto.toEntity(fromDetail: Boolean = false): ArticleEntity {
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
            takeaways = takeaways,
            takeawaysOriginal = takeawaysOriginal.orEmpty(),
            clusterId = clusterId,
            sentiment = sentiment,
            impact = impact,
            relatedSources = relatedSources.orEmpty().toItems(),
            relatedArticles = relatedArticles.orEmpty().toArticleItems(),
            relatedFetchedAt = if (fromDetail) System.currentTimeMillis() else 0L
        )
    }

    private fun List<RelatedSourceDto>.toItems(): List<RelatedSourceItem> = map {
        RelatedSourceItem(id = it.id, sourceId = it.sourceId, sourceName = it.sourceName, title = it.title, url = it.url)
    }

    private fun List<RelatedArticleDto>.toArticleItems(): List<RelatedArticleItem> = map {
        RelatedArticleItem(
            id = it.id,
            sourceId = it.sourceId,
            sourceName = it.sourceName,
            title = it.title,
            thumbnail = it.thumbnail,
            publishedAt = it.publishedAt.orEmpty(),
            lang = it.lang ?: "vi",
            category = it.category.orEmpty(),
            match = it.match ?: "topic"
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

/** Must match the server's RETENTION_DAYS (Worker wrangler.jsonc, crawler config.py). */
private const val RETENTION_DAYS = 3L

/** How long a cached article's related lists are trusted before the detail endpoint is asked again. */
private val RELATED_TTL_MS = TimeUnit.MINUTES.toMillis(15)

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/** True when title, takeaways and every highlight carry a server-side (Gemini) Vietnamese translation. */
fun ArticleWithHighlights.isFullyTranslated(): Boolean =
    !article.titleOriginal.isNullOrBlank() &&
        article.takeawaysOriginal.size == article.takeaways.size &&
        highlights.all { !it.textOriginal.isNullOrBlank() }

/** Every English text of an untranslated article (the texts the on-device translator was given). */
fun ArticleWithHighlights.englishTexts(): List<String> =
    listOf(article.title) + article.takeaways + highlights.map { it.text }
