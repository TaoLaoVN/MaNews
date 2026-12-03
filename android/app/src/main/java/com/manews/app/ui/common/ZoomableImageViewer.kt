package com.manews.app.ui.common

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val DOUBLE_TAP_SCALE = 2.5f

/** Full-screen photo viewer: pinch to zoom, drag to pan, double tap to zoom in/out; X or Back closes. */
@Composable
fun ZoomableImageViewer(url: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var zoom by remember { mutableStateOf(ZoomState()) }
        var viewport by remember { mutableStateOf(Size.Zero) }
        var image by remember { mutableStateOf(Size.Unspecified) }
        var state by remember { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
        val scope = rememberCoroutineScope()
        var animation by remember { mutableStateOf<Job?>(null) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clipToBounds()
                .onSizeChanged { viewport = it.toSize() }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        animation?.cancel()
                        zoom = zoom.transform(centroid, pan, gestureZoom, viewport, image)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tap ->
                        val start = zoom
                        val target = if (start.scale > 1f) {
                            ZoomState()
                        } else {
                            start.transform(tap, Offset.Zero, DOUBLE_TAP_SCALE, viewport, image)
                        }
                        animation?.cancel()
                        animation = scope.launch {
                            animate(0f, 1f) { t, _ -> zoom = start.lerpTo(target, t) }
                        }
                    })
                }
        ) {
            AsyncImage(
                model = url,
                contentDescription = "Ảnh bài viết, chụm hai ngón để phóng to hoặc thu nhỏ",
                contentScale = ContentScale.Fit,
                onState = {
                    state = it
                    if (it is AsyncImagePainter.State.Success) image = it.painter.intrinsicSize
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offset.x
                        translationY = zoom.offset.y
                    }
            )

            if (state is AsyncImagePainter.State.Loading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            } else if (state is AsyncImagePainter.State.Error) {
                Text(
                    text = "Không tải được ảnh. Kiểm tra kết nối mạng.",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
            }

            IconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.55f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(12.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Đóng ảnh")
            }
        }
    }
}
