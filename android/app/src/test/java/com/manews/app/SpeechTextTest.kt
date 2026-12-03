package com.manews.app

import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity
import com.manews.app.ui.common.SpeechSegment
import com.manews.app.ui.common.speechSegments
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextTest {

    private fun article(
        title: String,
        lang: String = "vi",
        titleOriginal: String? = null,
        takeaways: List<String> = emptyList(),
        takeawaysOriginal: List<String> = emptyList()
    ) = ArticleEntity(
        id = "a", url = "https://example.com/a", title = title, titleOriginal = titleOriginal,
        source = "Nguồn", sourceId = "s", category = "thoi-su", lang = lang,
        publishedAt = "2026-12-03T00:00:00Z", takeaways = takeaways, takeawaysOriginal = takeawaysOriginal
    )

    private fun highlight(text: String, original: String? = null) =
        HighlightEntity(articleId = "a", text = text, textOriginal = original)

    @Test
    fun vietnameseArticleIsReadInVietnameseWhateverTheMode() {
        val segments = speechSegments(
            article("Tiêu đề", takeaways = listOf(" Ý một ", "  ")),
            listOf(highlight("Điểm nhấn")),
            emptyMap(),
            ArticleLangMode.EN
        )
        assertEquals(listOf("Tiêu đề", "Ý một", "Điểm nhấn").map { SpeechSegment(it, "vi") }, segments)
    }

    @Test
    fun translatedArticleFollowsTheLanguageMode() {
        val article = article(
            "Tiêu đề", lang = "en", titleOriginal = "Title",
            takeaways = listOf("Ý một"), takeawaysOriginal = listOf("Point one")
        )
        val highlights = listOf(highlight("Điểm nhấn", original = "Highlight"))
        val original = speechSegments(article, highlights, emptyMap(), ArticleLangMode.EN)
        assertEquals(listOf("Title", "Point one", "Highlight").map { SpeechSegment(it, "en") }, original)
        val vietnamese = listOf("Tiêu đề", "Ý một", "Điểm nhấn").map { SpeechSegment(it, "vi") }
        assertEquals(vietnamese, speechSegments(article, highlights, emptyMap(), ArticleLangMode.VI))
        assertEquals(vietnamese, speechSegments(article, highlights, emptyMap(), ArticleLangMode.BILINGUAL))
    }

    @Test
    fun passagesWithoutVietnameseYetAreReadInTheOriginalLanguage() {
        val segments = speechSegments(
            article("Заголовок", lang = "ru", takeaways = listOf("Пункт")),
            emptyList(),
            mapOf("Заголовок" to "Tiêu đề"),
            ArticleLangMode.VI
        )
        assertEquals(listOf(SpeechSegment("Tiêu đề", "vi"), SpeechSegment("Пункт", "ru")), segments)
    }
}
