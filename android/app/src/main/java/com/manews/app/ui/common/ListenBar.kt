package com.manews.app.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.manews.app.data.local.SpeechRate
import com.manews.app.data.local.UserPreferences
import com.manews.app.listen.ArticleListener
import com.manews.app.listen.ListenStatus

/** Controls of the reading in progress, pinned under every screen while something is being read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenBar(listener: ArticleListener, preferences: UserPreferences, onOpenArticle: (String) -> Unit) {
    val state by listener.state.collectAsState()
    val rate by preferences.speechRate.collectAsState()
    val continuous by preferences.continuousListen.collectAsState()
    if (!state.isActive) return
    val paused = state.status == ListenStatus.PAUSED

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.title.ifBlank { "Đang tải bài viết…" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClickLabel = "Mở bài đang đọc") { state.articleId?.let(onOpenArticle) }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                )
                IconButton(onClick = { listener.stop() }) {
                    Icon(Icons.Default.Close, contentDescription = "Dừng đọc")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { listener.previous() }, enabled = state.hasPrevious) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Bài trước")
                }
                FilledIconButton(onClick = { listener.togglePause() }) {
                    Icon(
                        if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (paused) "Đọc tiếp" else "Tạm dừng"
                    )
                }
                IconButton(onClick = { listener.next() }, enabled = state.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Bài tiếp")
                }
                // Speed sits with the playback buttons; the auto-advance switch keeps to the right edge
                AssistChip(
                    onClick = { preferences.setSpeechRate(SpeechRate.entries[(rate.ordinal + 1) % SpeechRate.entries.size]) },
                    label = { Text(rate.title) },
                    modifier = Modifier.semantics { contentDescription = "Tốc độ đọc ${rate.title}. Chạm để đổi" }
                )
                Spacer(modifier = Modifier.weight(1f))
                FilterChip(
                    selected = continuous,
                    onClick = { preferences.setContinuousListen(!continuous) },
                    label = { Text("Tự chuyển bài") }
                )
            }
        }
    }
}

/** The system text-to-speech settings (engine and voices), or the engine's voice download screen. */
fun openVoiceSettings(context: Context) {
    for (action in listOf("com.android.settings.TTS_SETTINGS", TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // try the next screen
        }
    }
}

/** Shows what the reading has to tell the user (missing voice, failed article), on whichever screen is open. */
@Composable
fun ListenNotices(listener: ArticleListener, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val host = remember { SnackbarHostState() }
    val notice by listener.notice.collectAsState()
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        val result = host.showSnackbar(
            message = current.message,
            actionLabel = if (current.offerVoiceInstall) "Cài đặt giọng đọc" else null,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) openVoiceSettings(context)
        listener.consumeNotice()
    }
    SnackbarHost(host, modifier = modifier)
}
