package com.manews.app.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity

/**
 * One piece of text in both languages. [vi] is null while no Vietnamese is available yet
 * (Gemini translation missing AND on-device translation not finished).
 */
data class TextPair(val en: String, val vi: String?)

/** What to render: [primary] always; [secondary] (smaller, below) only in bilingual mode. */
data class Shown(val primary: String, val secondary: String?)

/** `machine` = on-device translations keyed by English text. */
typealias MachineTranslations = Map<String, String>

fun TextPair.shown(mode: ArticleLangMode): Shown = when (mode) {
    ArticleLangMode.EN -> Shown(en, null)
    ArticleLangMode.VI -> Shown(vi ?: en, null) // keep English until the translation is ready
    ArticleLangMode.BILINGUAL -> Shown(en, vi?.takeIf { it != en })
}

/** Non-Vietnamese article (English or Russian): shown with the original | VI | bilingual switch. */
fun ArticleEntity.isForeign(): Boolean = lang == "en" || lang == "ru"

/** Label of the "original language" mode in the switch. */
fun langModeOriginalLabel(lang: String?): String = if (lang == "ru") "RU" else "EN"

/** Name of the original language, used in notes ("Tạm hiển thị tiếng Nga"). */
fun langDisplayName(lang: String?): String = if (lang == "ru") "tiếng Nga" else "tiếng Anh"

/** The server (Gemini) already provided the Vietnamese version: title holds VI, titleOriginal holds EN. */
fun ArticleEntity.hasGeminiTranslation(): Boolean = isForeign() && !titleOriginal.isNullOrBlank()

fun ArticleEntity.titlePair(machine: MachineTranslations): TextPair =
    if (hasGeminiTranslation()) TextPair(en = titleOriginal!!, vi = title)
    else TextPair(en = title, vi = machine[title.trim()])

fun ArticleEntity.takeawayPairs(machine: MachineTranslations): List<TextPair> =
    if (hasGeminiTranslation() && takeawaysOriginal.size == takeaways.size) {
        takeaways.indices.map { TextPair(en = takeawaysOriginal[it], vi = takeaways[it]) }
    } else {
        takeaways.map { TextPair(en = it, vi = machine[it.trim()]) }
    }

fun HighlightEntity.pair(article: ArticleEntity, machine: MachineTranslations): TextPair =
    if (article.hasGeminiTranslation() && !textOriginal.isNullOrBlank()) TextPair(en = textOriginal, vi = text)
    else TextPair(en = text, vi = machine[text.trim()])

/** English texts that still need an on-device translation (nothing for Vietnamese or Gemini-translated articles). */
fun ArticleEntity.textsNeedingMachineTranslation(includeAllTakeaways: Boolean): List<String> {
    if (!isForeign() || hasGeminiTranslation()) return emptyList()
    return listOf(title) + if (includeAllTakeaways) takeaways else takeaways.take(2)
}

/**
 * Compact language switch for the top bar: shows the current mode (EN/RU | VI | Song ngữ) and a single tap
 * moves to the next one, so switching stays fast without a toolbar row of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LangModeChip(
    mode: ArticleLangMode,
    onModeSelected: (ArticleLangMode) -> Unit,
    modifier: Modifier = Modifier,
    originalLabel: String = "EN"
) {
    val modes = ArticleLangMode.entries
    val next = modes[(modes.indexOf(mode) + 1) % modes.size]
    val label = if (mode == ArticleLangMode.EN) originalLabel else mode.title
    FilterChip(
        selected = true,
        onClick = { onModeSelected(next) },
        modifier = modifier.semantics { contentDescription = "Ngôn ngữ hiển thị: $label. Chạm để đổi" },
        leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(label, maxLines = 1) }
    )
}
