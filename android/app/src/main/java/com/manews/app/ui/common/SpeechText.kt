package com.manews.app.ui.common

import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity

/** One passage to read aloud; [lang] is the language of [text] ("vi", "en" or "ru"). */
data class SpeechSegment(val text: String, val lang: String)

/**
 * What the reader hears, in screen order: title, 30-second summary, highlights.
 * The original mode reads the original language. VI and bilingual modes read Vietnamese only (hearing both
 * would repeat everything), falling back to the original for passages that have no Vietnamese yet.
 */
fun speechSegments(
    article: ArticleEntity,
    highlights: List<HighlightEntity>,
    machine: MachineTranslations,
    mode: ArticleLangMode
): List<SpeechSegment> {
    val pairs = if (article.isForeign()) {
        listOf(article.titlePair(machine)) +
            article.takeawayPairs(machine) +
            highlights.map { it.pair(article, machine) }
    } else {
        (listOf(article.title) + article.takeaways + highlights.map { it.text }).map { TextPair(en = it, vi = null) }
    }
    return pairs.map { pair ->
        val vietnamese = pair.vi
        when {
            !article.isForeign() -> SpeechSegment(pair.en, "vi")
            mode != ArticleLangMode.EN && vietnamese != null -> SpeechSegment(vietnamese, "vi")
            else -> SpeechSegment(pair.en, article.lang)
        }
    }
        .map { it.copy(text = (if (it.lang == "vi") normalizeVietnameseForSpeech(it.text) else it.text).trim()) }
        .filter { it.text.isNotEmpty() }
}

/** Vietnamese name of a spoken language, used in messages about missing voices. */
fun speechLangName(lang: String): String = if (lang == "vi") "tiếng Việt" else langDisplayName(lang)
