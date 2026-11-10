package com.manews.app.data.translate

import java.text.Normalizer

/**
 * Sanity checks for on-device (ML Kit) translations. ML Kit sometimes leaves Cyrillic letters inside Vietnamese
 * words ("máyб") or glues syllables together ("ngườỉổn"). Such output is worse than the original text, so it is
 * rejected and the UI keeps the original instead.
 */
object TranslationQuality {

    // Vietnamese tone marks (grave, acute, tilde, hook above, dot below). A syllable carries at most one.
    private val TONE_MARKS = setOf('̀', '́', '̃', '̉', '̣')

    /** NFC-normalised text, or null when it looks corrupted. */
    fun cleanOrNull(text: String): String? {
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC).trim()
        if (nfc.isEmpty()) return null
        return if (isPlausible(nfc)) nfc else null
    }

    fun isPlausible(text: String): Boolean {
        var letters = 0
        var cyrillic = 0
        for (word in text.split(Regex("[^\\p{L}\\p{M}]+"))) {
            if (word.isEmpty()) continue
            var hasLatin = false
            var hasCyrillic = false
            for (ch in word) {
                when {
                    ch in 'Ѐ'..'ӿ' -> { hasCyrillic = true; cyrillic++; letters++ }
                    ch.isLetter() -> { hasLatin = true; letters++ }
                }
            }
            if (hasLatin && hasCyrillic) return false // mixed-script word, e.g. "máyб"
            val tones = Normalizer.normalize(word, Normalizer.Form.NFD).count { it in TONE_MARKS }
            if (tones > 1) return false // impossible Vietnamese syllable, e.g. "ngườỉổn"
        }
        // Mostly untranslated Cyrillic: nothing was really translated
        return letters == 0 || cyrillic * 4 <= letters
    }
}
