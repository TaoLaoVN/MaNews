package com.manews.app.ui.detail

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.manews.app.ui.common.SpeechSegment
import com.manews.app.ui.common.speechLangName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** A message for the reader; [offerVoiceInstall] adds a shortcut to the system's voice data screen. */
data class SpeechNotice(val message: String, val offerVoiceInstall: Boolean = false)

/**
 * Reads article passages with the device's text-to-speech engine. The engine is only started on the first
 * play. All public methods must be called on the main thread; call [shutdown] when the screen goes away.
 */
class ArticleSpeaker(private val context: Context) {

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _notice = MutableStateFlow<SpeechNotice?>(null)
    val notice: StateFlow<SpeechNotice?> = _notice.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        // A call or another player took over: stop rather than talk over it
        if (change < 0) stop()
    }

    private var engine: TextToSpeech? = null
    private var engineReady = false
    private var pending: List<SpeechSegment> = emptyList()
    private var queued: List<SpeechSegment> = emptyList()
    private var position = 0
    private var rate = 1f

    /** Bumped on every play/stop so callbacks of an earlier reading are ignored. */
    private var session = 0
    private var lastUtteranceId: String? = null

    fun play(segments: List<SpeechSegment>) {
        stop()
        if (segments.isEmpty()) return
        _isSpeaking.value = true
        pending = segments
        if (engineReady) speakPending() else if (engine == null) startEngine()
    }

    /** Applies right away: a reading in progress restarts the current passage at the new speed. */
    fun setRate(newRate: Float) {
        if (newRate == rate) return
        rate = newRate
        if (queued.isNotEmpty()) play(queued.drop(position))
    }

    fun stop() {
        session++
        pending = emptyList()
        queued = emptyList()
        position = 0
        lastUtteranceId = null
        engine?.stop()
        releaseFocus()
        _isSpeaking.value = false
    }

    fun consumeNotice() {
        _notice.value = null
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
            val message = if (readable.isEmpty()) "Máy chưa có giọng đọc $names." else "Bỏ qua đoạn $names vì máy chưa có giọng đọc."
            _notice.value = SpeechNotice(message, offerVoiceInstall = true)
        }
        if (readable.isEmpty()) {
            _isSpeaking.value = false
            return
        }

        @Suppress("DEPRECATION") // AudioFocusRequest needs API 26, minSdk is 24
        audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)

        queued = readable
        lastUtteranceId = "$session:${readable.lastIndex}"
        tts.setSpeechRate(rate)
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
            mainHandler.post { if (utteranceId != null && utteranceId == lastUtteranceId) stop() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainHandler.post { if (utteranceId?.startsWith("$session:") == true) fail(READ_FAILED) }
        }
    }

    private fun fail(notice: SpeechNotice) {
        stop()
        _notice.value = notice
    }

    private fun releaseFocus() {
        @Suppress("DEPRECATION")
        audioManager.abandonAudioFocus(focusListener)
    }

    private fun localeFor(lang: String): Locale = when (lang) {
        "en" -> Locale.US
        "ru" -> Locale("ru", "RU")
        else -> Locale("vi", "VN")
    }

    private companion object {
        val READ_FAILED = SpeechNotice("Không đọc được bài. Kiểm tra giọng đọc của máy hoặc kết nối mạng.", offerVoiceInstall = true)
    }
}
