package com.manews.app

import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity
import com.manews.app.ui.common.SpeechSegment
import com.manews.app.ui.common.normalizeVietnameseForSpeech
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
    fun vietnameseAbbreviationsAreSpelledOut() {
        val cases = mapOf(
            "UBND TP.HCM họp" to "Ủy ban nhân dân Thành phố Hồ Chí Minh họp",
            "TP Đà Nẵng, TP. Huế và TPHCM" to "Thành phố Đà Nẵng, Thành phố Huế và Thành phố Hồ Chí Minh",
            "Sở GD&ĐT, HLV của CLB" to "Sở Giáo dục và Đào tạo, huấn luyện viên của câu lạc bộ",
            "Chạy 120 km/h trên 50m2, giá 3 USD" to "Chạy 120 ki lô mét trên giờ trên 50 mét vuông, giá 3 đô la Mỹ",
            "Tại Km877+600" to "Tại ki lô mét 877 cộng 600"
        )
        cases.forEach { (written, spoken) -> assertEquals(spoken, normalizeVietnameseForSpeech(written)) }
    }

    @Test
    fun datesAreReadOnlyAfterAWordOfTime() {
        assertEquals("Sáng 3 tháng 12, ngày 5 tháng 1 năm 2027", normalizeVietnameseForSpeech("Sáng 3/12, ngày 05/01/2027"))
        assertEquals("tháng 8 năm 2026", normalizeVietnameseForSpeech("tháng 8/2026"))
        listOf("Tỷ số 3/1", "Có 3/4 số phiếu", "ngày 24/7/365", "MUBNDX", "TP là viết tắt", "nhà hát").forEach {
            assertEquals(it, normalizeVietnameseForSpeech(it))
        }
    }

    @Test
    fun onlyVietnamesePassagesAreRewritten() {
        val segments = speechSegments(article("CLB", lang = "en"), emptyList(), emptyMap(), ArticleLangMode.EN)
        assertEquals(listOf(SpeechSegment("CLB", "en")), segments)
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
