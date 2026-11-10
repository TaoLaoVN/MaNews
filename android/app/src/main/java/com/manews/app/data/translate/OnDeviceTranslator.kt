package com.manews.app.data.translate

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Free, offline English -> Vietnamese translation (ML Kit). The ~30 MB language pack is downloaded
 * once on first use; until then (or if the download fails) every call returns null and the UI keeps English.
 */
class OnDeviceTranslator {

    private val translator: Translator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.VIETNAMESE)
                .build()
        )
    }

    private val modelLock = Mutex()
    @Volatile private var modelReady = false

    /** True when the language pack is on the device (downloading it first if needed). */
    suspend fun ensureModel(): Boolean {
        if (modelReady) return true
        return modelLock.withLock {
            if (modelReady) return@withLock true
            try {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                modelReady = true
            } catch (_: Exception) {
                modelReady = false
            }
            modelReady
        }
    }

    /** Translated text, or null when the model is unavailable or translation failed. */
    suspend fun translate(text: String): String? {
        if (text.isBlank()) return null
        if (!ensureModel()) return null
        return try {
            translator.translate(text).await().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
