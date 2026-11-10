package com.manews.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/** Fast EN | VI | Song ngữ switch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LangModeSwitch(
    mode: ArticleLangMode,
    onModeSelected: (ArticleLangMode) -> Unit,
    modifier: Modifier = Modifier,
    originalLabel: String = "EN"
) {
    val modes = ArticleLangMode.entries
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = item == mode,
                    onClick = { onModeSelected(item) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    label = { Text(if (item == ArticleLangMode.EN) originalLabel else item.title) }
                )
            }
        }
    }
}
