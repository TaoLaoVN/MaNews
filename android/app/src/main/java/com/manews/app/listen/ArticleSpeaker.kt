package com.manews.app.listen

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
        engine?.shutdown()
        engine = null
        engineReady = false
    }

    private fun startEngine() {
        var created: TextToSpeech? = null
        created = TextToSpeech(context) { status ->
            // Posted: with no engine installed this runs inside the constructor, before `created` is assigned
            mainHandler.post { onEngineInit(created, status) }
        }
        engine = created
    }

    private fun onEngineInit(initialized: TextToSpeech?, status: Int) {
        val current = engine
        if (current == null || current !== initialized) return // shut down in the meantime
        if (status != TextToSpeech.SUCCESS) {
            current.shutdown()
            engine = null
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
        pending = emptyList()

        val missing = segments.map { it.lang }.distinct()
            .filter { tts.isLanguageAvailable(localeFor(it)) < TextToSpeech.LANG_AVAILABLE }
        val readable = segments.filter { it.lang !in missing }
        if (missing.isNotEmpty()) {
            val names = missing.joinToString(", ") { speechLangName(it) }
            if (readable.isEmpty()) {
                fail(SpeechNotice("Máy chưa có giọng đọc $names.", offerVoiceInstall = true))
                return
            }
            onWarning(SpeechNotice("Bỏ qua đoạn $names vì máy chưa có giọng đọc.", offerVoiceInstall = true))
        }

        queued = readable
        lastUtteranceId = "$session:${readable.lastIndex}"
        tts.setSpeechRate(rate)
        if (pendingGap) tts.playSilentUtterance(GAP_MILLIS, TextToSpeech.QUEUE_ADD, "gap")
        readable.forEachIndexed { index, segment ->
            tts.language = localeFor(segment.lang) // applies to the utterances queued after it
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
