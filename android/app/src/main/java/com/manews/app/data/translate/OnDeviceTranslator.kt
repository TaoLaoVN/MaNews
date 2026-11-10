package com.manews.app.data.translate

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Free, offline English/Russian -> Vietnamese translation (ML Kit). Each language pack (~30 MB) is downloaded
 * once on first use; until then (or if the download fails) every call returns null and the UI keeps the original.
 */
class OnDeviceTranslator {

    private val translators = mutableMapOf<String, Translator>()
    private val ready = mutableSetOf<String>()
    private val modelLock = Mutex()

    private fun sourceFor(lang: String): String = when (lang) {
        "ru" -> TranslateLanguage.RUSSIAN
        else -> TranslateLanguage.ENGLISH
    }

    private fun translatorFor(lang: String): Translator = synchronized(translators) {
        translators.getOrPut(lang) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(sourceFor(lang))
                    .setTargetLanguage(TranslateLanguage.VIETNAMESE)
                    .build()
            )
        }
    }

    /** True when the language pack is on the device (downloading it first if needed). */
    suspend fun ensureModel(lang: String): Boolean {
        if (synchronized(ready) { lang in ready }) return true
        return modelLock.withLock {
            if (synchronized(ready) { lang in ready }) return@withLock true
            try {
                translatorFor(lang).downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                synchronized(ready) { ready.add(lang) }
                true
            } catch (e: CancellationException) {
                throw e // a cancelled job is not a download failure
            } catch (_: Exception) {
                false
            }
        }
    }

    /** Translated text, or null when the model is unavailable or translation failed. */
    suspend fun translate(text: String, lang: String): String? {
        if (text.isBlank()) return null
        if (!ensureModel(lang)) return null
        return try {
            TranslationQuality.cleanOrNull(translatorFor(lang).translate(text).await())
        } catch (e: CancellationException) {
            throw e // keep coroutine cancellation working (a newer translation job replaces this one)
        } catch (_: Exception) {
            null
        }
    }
}
