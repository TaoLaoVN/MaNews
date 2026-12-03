package com.manews.app.listen

import java.util.Locale

private const val GOOGLE_ENGINE = "com.google.android.tts"

/**
 * Installed engines worth trying when [current] cannot speak a language. Google's goes first: it is the one
 * that most often has Vietnamese on phones whose default engine (often the maker's own) does not.
 */
fun alternativeEngines(installed: List<String>, current: String?, tried: Set<String>): List<String> =
    installed.distinct()
        .filter { it != current && it !in tried }
        .sortedBy { if (it == GOOGLE_ENGINE) 0 else 1 }

/** Engines name voice locales either way: "vi" or the three-letter "vie". */
fun isSameLanguage(voiceLanguage: String, lang: String): Boolean {
    if (voiceLanguage.equals(lang, ignoreCase = true)) return true
    val threeLetter = runCatching { Locale(lang).isO3Language }.getOrNull()
    return voiceLanguage.equals(threeLetter, ignoreCase = true)
}
