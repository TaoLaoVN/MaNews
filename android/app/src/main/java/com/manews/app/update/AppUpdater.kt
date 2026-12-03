package com.manews.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.manews.app.BuildConfig
import com.manews.app.data.local.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class DownloadFailed(val update: AppUpdate) : UpdateState
    data class Ready(val update: AppUpdate, val file: File) : UpdateState
}

/**
 * Self-update for the APK distributed outside Google Play (the "direct" flavor):
 * reads MaNews-update.json, downloads the APK, verifies it and hands it to the system installer.
 * Android itself refuses an APK that is not signed with the same key as the installed app.
 */
class AppUpdater(
    private val context: Context,
    private val preferences: UserPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val folder = File(context.cacheDir, "updates")

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible.asStateFlow()

    private var job: Job? = null

    /** A start-up check ([manual] false) stays silent unless there is a version not yet postponed. */
    @Synchronized
    fun check(manual: Boolean) {
        if (job?.isActive == true) return
        val current = _state.value
        if (current is UpdateState.Ready) {
            if (manual) showDialog()
            return
        }
        _state.value = UpdateState.Checking
        job = scope.launch {
            try {
                val update = parseUpdate(
                    fetchManifest(), context.installedVersion().code.toInt(), BuildConfig.UPDATE_BASE_URL
                )
                if (update == null) {
                    folder.deleteRecursively() // the downloaded APK is already installed
                    _state.value = UpdateState.UpToDate
                } else {
                    _state.value = UpdateState.Available(update)
                    if (manual || update.versionCode > preferences.postponedUpdate) showDialog()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = if (manual) UpdateState.CheckFailed else UpdateState.Idle
            }
        }
    }

    @Synchronized
    fun download() {
        if (job?.isActive == true) return
        val update = when (val s = _state.value) {
            is UpdateState.Available -> s.update
            is UpdateState.DownloadFailed -> s.update
            else -> return
        }
        _state.value = UpdateState.Downloading(update, 0f)
        job = scope.launch {
            try {
                val file = fetchApk(update) { publish(this, UpdateState.Downloading(update, it)) }
                publish(this, UpdateState.Ready(update, file))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                publish(this, UpdateState.DownloadFailed(update))
            }
        }
    }

    /** A cancelled download must not overwrite the state set by whoever cancelled it. */
    @Synchronized
    private fun publish(download: CoroutineScope, state: UpdateState) {
        if (download.isActive) _state.value = state
    }

    fun showDialog() {
        _dialogVisible.value = true
    }

    /** "Later": hides the dialog, stops a running download and stops offering this version on start. */
    @Synchronized
    fun postpone() {
        _dialogVisible.value = false
        val update = when (val s = _state.value) {
            is UpdateState.Available -> s.update
            is UpdateState.DownloadFailed -> s.update
            is UpdateState.Ready -> s.update
            is UpdateState.Downloading -> {
                job?.cancel()
                _state.value = UpdateState.Available(s.update)
                s.update
            }
            else -> return
        }
        preferences.postponedUpdate = update.versionCode
    }

    /**
     * Opens the system installer. When the user has not yet allowed this app to install packages,
     * opens that setting instead; the downloaded file stays ready for a second tap.
     */
    fun install(activity: Context) {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (!ready.file.exists()) { // the system may clear the cache at any time
            _state.value = UpdateState.Available(ready.update)
            return
        }
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
        } else {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", ready.file)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            activity.startActivity(intent)
        } catch (_: Exception) {
            _state.value = UpdateState.DownloadFailed(ready.update)
        }
    }

    private fun fetchManifest(): String {
        val request = Request.Builder()
            .url(BuildConfig.UPDATE_BASE_URL + MANIFEST_NAME)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.string() ?: throw IOException("Empty response")
        }
    }

    private suspend fun fetchApk(update: AppUpdate, onProgress: (Float) -> Unit): File {
        folder.mkdirs()
        val target = File(folder, "MaNews-${update.versionCode}.apk")
        if (target.exists() && target.length() == update.size && sha256(target) == update.sha256) return target
        folder.listFiles()?.forEach { it.delete() }

        // A name of its own: a download just cancelled may still be writing
        val part = File.createTempFile("apk", ".part", folder)
        val digest = MessageDigest.getInstance("SHA-256")
        val coroutine = CoroutineScope(kotlin.coroutines.coroutineContext)
        try {
            client.newCall(Request.Builder().url(update.url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty response")
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var shown = 0
                        while (true) {
                            coroutine.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            if (done > update.size) throw IOException("APK is larger than announced")
                            val percent = (done * 100 / update.size).toInt()
                            if (percent != shown) {
                                shown = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
            }
            coroutine.ensureActive()
            if (part.length() != update.size || hex(digest.digest()) != update.sha256) {
                throw IOException("APK does not match the manifest")
            }
            if (!part.renameTo(target)) throw IOException("Cannot save the APK")
            return target
        } finally {
            part.delete() // already renamed on success
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return hex(digest.digest())
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private companion object {
        const val MANIFEST_NAME = "MaNews-update.json"
    }
}
