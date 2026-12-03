package com.manews.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.manews.app.update.AppUpdate
import com.manews.app.update.AppUpdater
import com.manews.app.update.UpdateState
import com.manews.app.update.installedVersion
import java.util.Locale

private fun UpdateState.update(): AppUpdate? = when (this) {
    is UpdateState.Available -> update
    is UpdateState.Downloading -> update
    is UpdateState.DownloadFailed -> update
    is UpdateState.Ready -> update
    else -> null
}

private fun AppUpdate.sizeText(): String = String.format(Locale("vi"), "%.0f MB", size / 1_048_576.0)

/** Offers, downloads and installs a new version; shown over whichever screen is open. */
@Composable
fun UpdateDialog(updater: AppUpdater) {
    val state by updater.state.collectAsState()
    val visible by updater.dialogVisible.collectAsState()
    val context = LocalContext.current
    val update = state.update()
    if (!visible || update == null) return

    // Go straight to the installer once, right after the download the user asked for
    var launched by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(state) {
        if (state is UpdateState.Ready && launched != update.versionCode) {
            launched = update.versionCode
            updater.install(context)
        }
    }

    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) updater.postpone() },
        title = { Text("Có bản mới ${update.versionName}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Bạn đang dùng bản ${context.installedVersion().name}. Dung lượng tải: ${update.sizeText()}.")
                if (update.notes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(update.notes)
                }
                when (val s = state) {
                    is UpdateState.Downloading -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Đang tải ${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                    }
                    is UpdateState.DownloadFailed -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Chưa cập nhật được. Kiểm tra mạng, dung lượng trống rồi thử lại.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is UpdateState.Ready -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Đã tải xong. Nếu máy hỏi, hãy cho phép MaNews cài ứng dụng, rồi bấm \"Cài đặt\".")
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = updater::download) { Text("Cập nhật") }
                is UpdateState.DownloadFailed -> TextButton(onClick = updater::download) { Text("Thử lại") }
                is UpdateState.Ready -> TextButton(onClick = { updater.install(context) }) { Text("Cài đặt") }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = updater::postpone) {
                Text(if (state is UpdateState.Downloading) "Hủy" else "Để sau")
            }
        }
    )
}

/** The "check for updates" entry of the settings screen. */
@Composable
fun UpdateCard(updater: AppUpdater) {
    val state by updater.state.collectAsState()
    val update = state.update()
    val installed = LocalContext.current.installedVersion().name
    val message = when {
        update != null -> "Có bản mới ${update.versionName}"
        state is UpdateState.Checking -> "Đang kiểm tra…"
        state is UpdateState.UpToDate -> "Bạn đang dùng bản mới nhất"
        state is UpdateState.CheckFailed -> "Chưa kiểm tra được, hãy thử lại sau"
        else -> "Đang dùng bản $installed"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cập nhật ứng dụng",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { if (update != null) updater.showDialog() else updater.check(manual = true) },
                enabled = state !is UpdateState.Checking,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (update != null) "Xem và cập nhật" else "Kiểm tra cập nhật")
            }
        }
    }
}
