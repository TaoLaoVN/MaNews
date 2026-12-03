package com.manews.app

import com.manews.app.listen.alternativeEngines
import com.manews.app.listen.isSameLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechEnginesTest {

    private val installed = listOf("com.samsung.SMT", "org.other.tts", "com.google.android.tts")

    @Test
    fun otherEnginesAreTriedOnceGoogleFirst() {
        assertEquals(
            listOf("com.google.android.tts", "org.other.tts"),
            alternativeEngines(installed, "com.samsung.SMT", emptySet())
        )
        assertEquals(
            listOf("org.other.tts"),
            alternativeEngines(installed, "com.google.android.tts", setOf("com.samsung.SMT", "com.google.android.tts"))
        )
        assertEquals(emptyList<String>(), alternativeEngines(installed, "org.other.tts", installed.toSet()))
    }

    @Test
    fun voiceLanguagesMayUseTwoOrThreeLetters() {
        assertTrue(isSameLanguage("vi", "vi"))
        assertTrue(isSameLanguage("vie", "vi"))
        assertTrue(isSameLanguage("rus", "ru"))
        assertFalse(isSameLanguage("en", "vi"))
    }
}
