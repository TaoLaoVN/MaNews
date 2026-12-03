package com.manews.app.listen

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.ArticleWithHighlights
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.ui.common.SpeechSegment
import com.manews.app.ui.common.hasGeminiTranslation
import com.manews.app.ui.common.isForeign
import com.manews.app.ui.common.speechSegments
import com.manews.app.ui.common.textsNeedingMachineTranslation
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class ListenStatus { IDLE, LOADING, PLAYING, PAUSED }

data class ListenState(
    val status: ListenStatus = ListenStatus.IDLE,
    val articleId: String? = null,
    val title: String = "",
    val source: String = "",
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false
) {
    val isActive: Boolean get() = status != ListenStatus.IDLE
}

/**
 * Reads articles aloud for the whole app, so it carries on while the reader moves around or leaves the app
 * ([ListenService] keeps the process in the foreground). Main thread only.
 */
class ArticleListener(
    private val context: Context,
    private val repository: NewsRepository,
    private val preferences: UserPreferences
) {

    /** Ids of the list the reader last opened an article from; continuous listening walks down it. */
    var browsing: List<String> = emptyList()

    private val _state = MutableStateFlow(ListenState())
    val state: StateFlow<ListenState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<SpeechNotice?>(null)
    val notice: StateFlow<SpeechNotice?> = _notice.asStateFlow()

    private val scope = MainScope()
    private var queue: ListenQueue? = null
    private var loadJob: Job? = null

    /** Passages waiting for [resume]. */
    private var held: List<SpeechSegment> = emptyList()
    private var resumeOnFocusGain = false

    private val speaker = ArticleSpeaker(
        context,
        onFinished = ::onArticleFinished,
        onFailed = { notice ->
            _notice.value = notice
            stop()
        },
        onWarning = { _notice.value = it }
    )

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocusGain) resume()
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            // A call or a short prompt: wait, then carry on
            else -> if (isRunning()) {
                hold()
                resumeOnFocusGain = true
            }
        }
    }

    init {
        scope.launch { preferences.speechRate.collect { speaker.setRate(it.rate) } }
        scope.launch { preferences.langMode.drop(1).collect { onLanguageChanged() } }
    }

    fun start(articleId: String) {
        queue = ListenQueue.of(articleId, browsing)
        resumeOnFocusGain = false
        if (!requestFocus()) return
        load(leadingGap = false)
        ContextCompat.startForegroundService(context, Intent(context, ListenService::class.java))
    }

    fun togglePause() {
        if (_state.value.status == ListenStatus.PAUSED) resume() else pause()
    }

    fun pause() {
        resumeOnFocusGain = false
        if (!isRunning()) return
        hold()
        releaseFocus()
    }

    fun resume() {
        resumeOnFocusGain = false
        if (_state.value.status != ListenStatus.PAUSED || !requestFocus()) return
        val segments = held
        held = emptyList()
        when {
            segments.isNotEmpty() -> {
                setStatus(ListenStatus.PLAYING)
                speaker.play(segments)
            }
            loadJob?.isActive == true -> setStatus(ListenStatus.LOADING)
            else -> load(leadingGap = false)
        }
    }

    fun next() = move { if (it.hasNext) it.next() else null }

    fun previous() = move { if (it.hasPrevious) it.previous() else null }

    fun stop() {
        loadJob?.cancel()
        speaker.stop()
        held = emptyList()
        queue = null
        resumeOnFocusGain = false
        releaseFocus()
        _state.value = ListenState()
    }

    fun consumeNotice() {
        _notice.value = null
    }

    private fun isRunning() = _state.value.status.let { it == ListenStatus.PLAYING || it == ListenStatus.LOADING }

    /** Pauses without giving up audio focus. */
    private fun hold() {
        // While loading, the speaker is empty and the load job fills `held` when it is done
        if (_state.value.status == ListenStatus.PLAYING) {
            held = speaker.remaining()
            speaker.stop()
        }
        setStatus(ListenStatus.PAUSED)
    }

    private fun move(step: (ListenQueue) -> ListenQueue?) {
        val moved = queue?.let(step) ?: return
        queue = moved
        resumeOnFocusGain = false
        if (requestFocus()) load(leadingGap = false)
    }

    private fun onArticleFinished() {
        val current = queue
        if (current != null && current.hasNext && preferences.continuousListen.value) {
            queue = current.next()
            load(leadingGap = true)
        } else {
            stop()
        }
    }

    private fun onLanguageChanged() {
        when (_state.value.status) {
            ListenStatus.IDLE -> Unit
            ListenStatus.PAUSED -> {
                loadJob?.cancel()
                held = emptyList() // read again in the new language on resume
            }
            else -> load(leadingGap = false)
        }
    }

    private fun load(leadingGap: Boolean) {
        val current = queue ?: return
        loadJob?.cancel()
        speaker.stop()
        held = emptyList()
        _state.update {
            val same = it.articleId == current.current
            ListenState(
                status = ListenStatus.LOADING,
                articleId = current.current,
                title = if (same) it.title else "",
                source = if (same) it.source else "",
                hasPrevious = current.hasPrevious,
                hasNext = current.hasNext
            )
        }
        loadJob = scope.launch {
            repository.getCachedArticle(current.current)?.let { showTitle(it, emptyMap()) }
            val data = repository.getArticleDetail(current.current).getOrNull()
            ensureActive() // the repository turns a cancellation into a failed result
            if (data == null) {
                if (_state.value.status == ListenStatus.PAUSED) return@launch // resume tries again
                _notice.value = SpeechNotice("Không tải được một bài để đọc.")
                onArticleFinished()
                return@launch
            }
            val machine = translate(data)
            ensureActive()
            showTitle(data, machine)
            val segments = speechSegments(data.article, data.highlights, machine, preferences.langMode.value)
            preferences.markRead(current.current)
            if (_state.value.status == ListenStatus.PAUSED) {
                held = segments
            } else {
                setStatus(ListenStatus.PLAYING)
                speaker.play(segments, leadingGap)
            }
        }
    }

    /** On-device Vietnamese for a foreign article the server has not translated yet; empty if unavailable. */
    private suspend fun translate(data: ArticleWithHighlights): Map<String, String> {
        val article = data.article
        if (preferences.langMode.value == ArticleLangMode.EN || !article.isForeign() || article.hasGeminiTranslation()) {
            return emptyMap()
        }
        val result = mutableMapOf<String, String>()
        val texts = article.textsNeedingMachineTranslation(includeAllTakeaways = true) + data.highlights.map { it.text }
        withTimeoutOrNull(TRANSLATE_TIMEOUT_MILLIS) {
            repository.machineTranslate(texts, article.lang) { original, vietnamese -> result[original] = vietnamese }
        }
        return result
    }

    private fun showTitle(data: ArticleWithHighlights, machine: Map<String, String>) {
        val article = data.article
        val vietnamese = machine[article.title.trim()]
        val title = if (preferences.langMode.value == ArticleLangMode.EN) {
            article.titleOriginal?.takeIf { it.isNotBlank() } ?: article.title
        } else {
            vietnamese ?: article.title
        }
        _state.update { it.copy(title = title, source = article.source) }
    }

    private fun setStatus(status: ListenStatus) {
        _state.update { it.copy(status = status) }
    }

    @Suppress("DEPRECATION") // AudioFocusRequest needs API 26, minSdk is 24
    private fun requestFocus(): Boolean {
        val granted = audioManager.requestAudioFocus(
            focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN
        ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!granted) _notice.value = SpeechNotice("Thiết bị đang bận âm thanh khác (ví dụ cuộc gọi).")
        return granted
    }

    @Suppress("DEPRECATION")
    private fun releaseFocus() {
        audioManager.abandonAudioFocus(focusListener)
    }

    private companion object {
        const val TRANSLATE_TIMEOUT_MILLIS = 20_000L
    }
}
