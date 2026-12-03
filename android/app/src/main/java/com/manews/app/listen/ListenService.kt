package com.manews.app.listen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.manews.app.MaNewsApp
import com.manews.app.MainActivity
import com.manews.app.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps reading alive when the app is in the background or the screen is off, and offers the controls:
 * a media notification, the lock screen and headset buttons. The reading itself is in [ArticleListener].
 */
class ListenService : Service() {

    private val listener: ArticleListener get() = (application as MaNewsApp).listener
    private val scope = MainScope()
    private var observer: Job? = null
    private var lastStatus = ListenStatus.IDLE
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock

    private val noisyReceiver = object : BroadcastReceiver() {
        // Headphones unplugged: do not carry on out loud
        override fun onReceive(context: Context, intent: Intent) = listener.pause()
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Nghe bài viết", NotificationManager.IMPORTANCE_LOW)
            )
        }
        session = MediaSession(this, "MaNewsListen").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = listener.resume()
                override fun onPause() = listener.pause()
                override fun onSkipToNext() = listener.next()
                override fun onSkipToPrevious() = listener.previous()
                override fun onStop() = listener.stop()
                override fun onCustomAction(action: String, extras: android.os.Bundle?) {
                    if (action == ACTION_STOP) listener.stop()
                }
            })
            isActive = true
        }
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MaNews:listen")
            .apply { setReferenceCounted(false) }
        ContextCompat.registerReceiver(
            this, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must happen for every foreground start, even if reading has already been stopped again
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(listener.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
        when (intent?.action) {
            ACTION_TOGGLE -> listener.togglePause()
            ACTION_NEXT -> listener.next()
            ACTION_PREVIOUS -> listener.previous()
            ACTION_STOP -> listener.stop()
        }
        if (!listener.state.value.isActive) {
            finish()
        } else if (observer == null) {
            observer = scope.launch { listener.state.collect(::render) }
        }
        return START_NOT_STICKY
    }

    private fun render(state: ListenState) {
        if (!state.isActive) {
            finish()
            return
        }
        if (state.status == ListenStatus.PLAYING && lastStatus != ListenStatus.PLAYING) claimMediaButtons()
        lastStatus = state.status
        // Keep the CPU awake while reading or fetching the next article with the screen off
        if (state.status == ListenStatus.PAUSED) releaseWakeLock() else wakeLock.acquire(WAKE_LOCK_MILLIS)
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, state.source)
                .build()
        )
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (state.hasNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (state.hasPrevious) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        val playback = if (state.status == ListenStatus.PAUSED) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(playback, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                // Android 13+ builds the media controls from this state: closing needs its own button there
                .addCustomAction(ACTION_STOP, "Dừng đọc", android.R.drawable.ic_menu_close_clear_cancel)
                .build()
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
    }

    /**
     * Headset and car buttons go to the app that last played sound, and the speech is played by the
     * text-to-speech engine's process, not by us. A moment of silence of our own makes this session the target.
     */
    private fun claimMediaButtons() {
        runCatching {
            val silence = ShortArray(SILENCE_SAMPLES)
            val track = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SILENCE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                silence.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE
            )
            track.write(silence, 0, silence.size)
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 1000)
        }
    }

    private fun buildNotification(state: ListenState): Notification {
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        val paused = state.status == ListenStatus.PAUSED
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return builder
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(state.title.ifBlank { "Đang tải bài viết…" })
            .setContentText(state.source)
            .setContentIntent(open)
            .setDeleteIntent(command(ACTION_STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(!paused)
            .addAction(action(android.R.drawable.ic_media_previous, "Bài trước", ACTION_PREVIOUS))
            .addAction(
                action(
                    if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                    if (paused) "Đọc tiếp" else "Tạm dừng",
                    ACTION_TOGGLE
                )
            )
            .addAction(action(android.R.drawable.ic_media_next, "Bài tiếp", ACTION_NEXT))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Dừng đọc", ACTION_STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun action(icon: Int, title: String, command: String): Notification.Action =
        Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), title, command(command))
            .build()

    private fun command(action: String): PendingIntent = PendingIntent.getService(
        this, 0, Intent(this, ListenService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE
    )

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Swiping the app away ends the reading. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        listener.stop()
        finish()
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(noisyReceiver)
        releaseWakeLock()
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL_ID = "listen"
        const val NOTIFICATION_ID = 1
        const val SILENCE_RATE = 8000
        const val SILENCE_SAMPLES = 2000
        const val WAKE_LOCK_MILLIS = 30 * 60 * 1000L
        const val ACTION_TOGGLE = "com.manews.app.listen.TOGGLE"
        const val ACTION_NEXT = "com.manews.app.listen.NEXT"
        const val ACTION_PREVIOUS = "com.manews.app.listen.PREVIOUS"
        const val ACTION_STOP = "com.manews.app.listen.STOP"
    }
}
