package com.manews.app.listen

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.manews.app.ui.common.SpeechSegment
import com.manews.app.ui.common.speechLangName
import java.util.Locale

/** A message for the reader; [offerVoiceInstall] adds a shortcut to the system's voice data screen. */
data class SpeechNotice(val message: String, val offerVoiceInstall: Boolean = false)

/**
 * Speaks the passages of one article with the device's text-to-speech engine. The engine is only started on
 * the first play. All public methods must be called on the main thread.
 *
 * [onFinished]: the last passage was spoken. [onFailed]: nothing more will be spoken.
 * [onWarning]: some passages are skipped but reading goes on.
 */
class ArticleSpeaker(
    private val context: Context,
    private val onFinished: () -> Unit,
    private val onFailed: (SpeechNotice) -> Unit,
    private val onWarning: (SpeechNotice) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var engineReady = false

    /** Package of the engine in use; null = the one chosen in the system settings. */
    private var engineName: String? = null

    /** Other engines already looked at for the current reading. */
    private val triedEngines = mutableSetOf<String>()
    private var pending: List<SpeechSegment> = emptyList()
    private var pendingGap = false
    private var queued: List<SpeechSegment> = emptyList()
    private var position = 0
    private var rate = 1f

    /** Bumped on every play/stop so callbacks of an earlier reading are ignored. */
    private var session = 0
    private var lastUtteranceId: String? = null

    /** [leadingGap] leaves a short silence first, to separate one article from the next. */
    fun play(segments: List<SpeechSegment>, leadingGap: Boolean = false) {
        stop()
        if (segments.isEmpty()) {
            onFinished()
            return
        }
        pending = segments
        pendingGap = leadingGap
        triedEngines.clear()
        if (engineReady) speakPending() else if (engine == null) startEngine()
    }

    /** What is left to say, starting again at the passage being spoken. */
    fun remaining(): List<SpeechSegment> = if (queued.isNotEmpty()) queued.drop(position) else pending

    /** Applies right away: a reading in progress restarts the current passage at the new speed. */
    fun setRate(newRate: Float) {
        if (newRate == rate) return
        rate = newRate
        if (queued.isNotEmpty()) play(remaining())
    }

    fun stop() {
        session++
        pending = emptyList()
        queued = emptyList()
        position = 0
        lastUtteranceId = null
        engine?.stop()
    }

    fun shutdown() {
        stop()
        dropEngine()
        engineName = null
    }

    private fun dropEngine() {
        engine?.shutdown()
        engine = null
        engineReady = false
    }

    private fun startEngine() {
        var created: TextToSpeech? = null
        val onInit = TextToSpeech.OnInitListener { status ->
            // Posted: with no engine installed this runs inside the constructor, before `created` is assigned
            mainHandler.post { onEngineInit(created, status) }
        }
        created = engineName?.let { TextToSpeech(context, onInit, it) } ?: TextToSpeech(context, onInit)
        engine = created
    }

    private fun onEngineInit(initialized: TextToSpeech?, status: Int) {
        val current = engine
        if (current == null || current !== initialized) return // shut down in the meantime
        if (status != TextToSpeech.SUCCESS) {
            dropEngine()
            if (engineName != null) {
                // An alternative engine that does not start: back to the system's one, which tries the next
                engineName = null
                if (pending.isNotEmpty()) startEngine()
                return
            }
            fail(SpeechNotice("Máy chưa có bộ đọc văn bản (text-to-speech).", offerVoiceInstall = true))
            return
        }
        current.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        current.setOnUtteranceProgressListener(progressListener)
        engineReady = true
        if (pending.isNotEmpty()) speakPending()
    }

    private fun speakPending() {
        val tts = engine ?: return
        val segments = pending
        val languages = segments.map { it.lang }.distinct()
        val missing = languages.filter { !canSpeak(tts, it) }

        // The system's engine may lack a language that another installed engine has: look there first.
        // Vietnamese matters most here, then whatever comes first.
        val wanted = if ("vi" in languages) "vi" else languages.firstOrNull()
        if (wanted != null && wanted in missing && switchEngine(tts)) return

        pending = emptyList()
        val readable = segments.filter { it.lang !in missing }
        if (missing.isNotEmpty()) {
            val names = missing.joinToString(", ") { speechLangName(it) }
            val reader = engineLabel(tts)
            if (readable.isEmpty()) {
                fail(SpeechNotice("Bộ đọc $reader chưa có giọng $names.", offerVoiceInstall = true))
                return
            }
            onWarning(SpeechNotice("Bỏ qua đoạn $names vì bộ đọc $reader chưa có giọng.", offerVoiceInstall = true))
        }

        queued = readable
        lastUtteranceId = "$session:${readable.lastIndex}"
        tts.setSpeechRate(rate)
        if (pendingGap) tts.playSilentUtterance(GAP_MILLIS, TextToSpeech.QUEUE_ADD, "gap")
        readable.forEachIndexed { index, segment ->
            selectLanguage(tts, segment.lang) // applies to the utterances queued after it
            if (tts.speak(segment.text, TextToSpeech.QUEUE_ADD, null, "$session:$index") != TextToSpeech.SUCCESS) {
                fail(READ_FAILED)
                return
            }
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            mainHandler.post {
                if (utteranceId?.startsWith("$session:") == true) position = utteranceId.substringAfter(':').toInt()
            }
        }

        override fun onDone(utteranceId: String?) {
            mainHandler.post {
                if (utteranceId != null && utteranceId == lastUtteranceId) {
                    stop()
                    onFinished()
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainHandler.post { if (utteranceId?.startsWith("$session:") == true) fail(READ_FAILED) }
        }
    }

    private fun fail(notice: SpeechNotice) {
        stop()
        onFailed(notice)
    }

    /**
     * Moves on to another installed engine, keeping [pending]. When none is left, goes back to the system's
     * engine once so that the message names it; returns false when the current engine has to do.
     */
    private fun switchEngine(tts: TextToSpeech): Boolean {
        val installed = runCatching { tts.engines.map { it.name } }.getOrDefault(emptyList())
        val current = engineName ?: tts.defaultEngine
        current?.let { triedEngines.add(it) }
        val next = alternativeEngines(installed, current, triedEngines).firstOrNull()
        if (next == null && engineName == null) return false
        next?.let { triedEngines.add(it) } // also if it fails to start
        dropEngine()
        engineName = next
        startEngine()
        return true
    }

    private fun engineLabel(tts: TextToSpeech): String = runCatching {
        val current = engineName ?: tts.defaultEngine
        tts.engines.firstOrNull { it.name == current }?.label
    }.getOrNull() ?: "của máy"

    /** Some engines only answer to the bare language, or only through their voice list. */
    private fun canSpeak(tts: TextToSpeech, lang: String): Boolean =
        localesFor(lang).any { runCatching { tts.isLanguageAvailable(it) }.getOrDefault(-2) >= TextToSpeech.LANG_AVAILABLE } ||
            installedVoice(tts, lang) != null

    private fun installedVoice(tts: TextToSpeech, lang: String): Voice? = runCatching {
        tts.voices.orEmpty()
            .filter { isSameLanguage(it.locale.language, lang) }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .minByOrNull { if (it.isNetworkConnectionRequired) 1 else 0 }
    }.getOrNull()

    private fun selectLanguage(tts: TextToSpeech, lang: String) {
        if (localesFor(lang).any { tts.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }) return
        installedVoice(tts, lang)?.let { tts.voice = it }
    }

    private fun localesFor(lang: String): List<Locale> = listOf(localeFor(lang), Locale(lang))

    private fun localeFor(lang: String): Locale = when (lang) {
        "en" -> Locale.US
        "ru" -> Locale("ru", "RU")
        else -> Locale("vi", "VN")
    }

    private companion object {
        const val GAP_MILLIS = 900L
        val READ_FAILED = SpeechNotice("Không đọc được bài. Kiểm tra giọng đọc của máy hoặc kết nối mạng.", offerVoiceInstall = true)
    }
}
