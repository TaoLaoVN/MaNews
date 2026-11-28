package com.manews.app.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manews.app.data.local.AppThemeMode
import com.manews.app.data.local.FontSizeScale
import com.manews.app.data.repository.NewsScope
import kotlin.math.cos
import kotlin.math.sin

private val DockShape = CircleShape
private val ButtonSize = 48.dp
private val PillPadding = 6.dp
private val PillHeight = ButtonSize + PillPadding * 2
private const val FanRadius = 104f
private const val IdleCollapseMs = 4000L
private val FanAngles = listOf(140f, 90f, 40f)

private val SOURCES = listOf(NewsScope.DOMESTIC, NewsScope.INTERNATIONAL, NewsScope.RUSSIA)

private enum class Fan(val centerX: Int) { HOME(-48), SOURCE(0), SETTINGS(48) }

private class FanItem(
    val description: String,
    val selected: Boolean = false,
    /** Toggles stay open so the user sees the effect right away; actions close the fan. */
    val keepOpen: Boolean = false,
    val onClick: () -> Unit,
    val icon: @Composable (tint: Color) -> Unit
)

/**
 * Floating pill dock that hugs its three icons: Home | source | Settings.
 * Tap = main action, long-press = fan of extra actions around that button.
 */
@Composable
fun FloatingDock(
    visible: Boolean,
    scope: NewsScope,
    onScopeSelected: (NewsScope) -> Unit,
    onSettingsClick: () -> Unit,
    onScrollTop: () -> Unit,
    onRefresh: () -> Unit,
    isGridView: Boolean,
    onToggleGrid: () -> Unit,
    themeMode: AppThemeMode,
    onCycleTheme: () -> Unit,
    fontSize: FontSizeScale,
    onCycleFont: () -> Unit,
    showHint: Boolean = false,
    onHintDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var fan by remember { mutableStateOf<Fan?>(null) }
    var shown by remember { mutableStateOf(Fan.SOURCE) }
    // After a few idle seconds the pill shrinks to a small round button; tapping it brings the dock back
    var collapsed by remember { mutableStateOf(false) }
    LaunchedEffect(visible, fan, scope, collapsed) {
        if (visible && fan == null && !collapsed) {
            kotlinx.coroutines.delay(IdleCollapseMs)
            collapsed = true
        }
    }
    LaunchedEffect(visible) { if (!visible) collapsed = false }
    fun open(f: Fan) { shown = f; fan = f; onHintDismiss() }

    val onSource = scope in SOURCES
    val shownSource = if (onSource) scope else NewsScope.DOMESTIC

    val homeTap by rememberUpdatedState {
        fan = null
        if (scope == NewsScope.ALL) onScrollTop() else onScopeSelected(NewsScope.ALL)
    }
    val sourceTap by rememberUpdatedState {
        val next = if (onSource) SOURCES[(SOURCES.indexOf(scope) + 1) % SOURCES.size] else SOURCES[0]
        onScopeSelected(next)
    }
    val settingsTap by rememberUpdatedState { fan = null; onSettingsClick() }

    val items: List<FanItem> = when (shown) {
        Fan.HOME -> listOf(
            FanItem("Làm mới", onClick = onRefresh) { Icon(Icons.Default.Refresh, null, tint = it) },
            FanItem("Lên đầu trang", onClick = onScrollTop) { Icon(Icons.Default.VerticalAlignTop, null, tint = it) },
            FanItem(
                if (isGridView) "Chuyển sang danh sách" else "Chuyển sang lưới",
                keepOpen = true,
                onClick = onToggleGrid
            ) { Icon(if (isGridView) Icons.Default.ViewList else Icons.Default.GridView, null, tint = it) }
        )
        Fan.SOURCE -> SOURCES.map { src ->
            FanItem(sourceName(src), selected = scope == src, onClick = { onScopeSelected(src) }) { SourceIcon(src, it) }
        }
        Fan.SETTINGS -> listOf(
            FanItem("Giao diện: ${themeMode.title}", keepOpen = true, onClick = onCycleTheme) {
                Icon(
                    when (themeMode) {
                        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                        AppThemeMode.LIGHT -> Icons.Default.LightMode
                        AppThemeMode.DARK -> Icons.Default.DarkMode
                    },
                    null, tint = it
                )
            },
            FanItem("Cỡ chữ: ${fontSize.title}", keepOpen = true, onClick = onCycleFont) {
                Text(
                    "A",
                    color = it,
                    fontWeight = FontWeight.Bold,
                    fontSize = when (fontSize) {
                        FontSizeScale.SMALL -> 15.sp
                        FontSizeScale.MEDIUM -> 20.sp
                        FontSizeScale.LARGE -> 26.sp
                    }
                )
            },
            FanItem("Mở cài đặt", onClick = onSettingsClick) { Icon(Icons.Default.Settings, null, tint = it) }
        )
    }

    Box(modifier = modifier) {
        if (fan != null) {
            // Scrim: tap anywhere outside to close the fan
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .pointerInput(Unit) { detectTapGestures { fan = null } }
            )
        }

        // Slide the whole dock off-screen while the user reads; never hide it with the fan open
        val hideOffset by animateDpAsState(
            targetValue = if (visible || fan != null) 0.dp else 140.dp,
            label = "dockHide"
        )
        if (fan == null && !collapsed) {
            val bg = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(PillHeight + 40.dp)
                    .navigationBarsPadding()
                    .offset(y = hideOffset)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.92f))))
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = hideOffset)
                .navigationBarsPadding()
                .padding(bottom = 8.dp)
        ) {
            items.forEachIndexed { i, item ->
                val rad = Math.toRadians(FanAngles[i].toDouble())
                val dx = (FanRadius * cos(rad)).toFloat()
                val dy = (FanRadius * sin(rad)).toFloat()
                AnimatedVisibility(
                    visible = fan != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.3f),
                    exit = fadeOut() + scaleOut(targetScale = 0.3f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(
                            x = (shown.centerX + dx).dp,
                            // pill centre sits PillHeight/2 above the bottom; each button is ButtonSize tall
                            y = -(PillHeight / 2 + dy.dp - ButtonSize / 2)
                        )
                ) {
                    Surface(
                        shape = DockShape,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = if (item.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .size(ButtonSize)
                            .clip(DockShape)
                            .clickable {
                                if (!item.keepOpen) fan = null
                                item.onClick()
                            }
                            .semantics { contentDescription = item.description }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            item.icon(if (item.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (showHint && fan == null && visible && !collapsed) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = -(PillHeight + 8.dp))
                        .clickable { onHintDismiss() }
                ) {
                    Text(
                        "Nhấn giữ một nút để mở menu nhanh",
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = !collapsed || fan != null,
                enter = fadeIn() + scaleIn(initialScale = 0.4f),
                exit = fadeOut() + scaleOut(targetScale = 0.4f),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
            Surface(
                shape = DockShape,
                shadowElevation = 8.dp,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.padding(PillPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockButton(
                        selected = scope == NewsScope.ALL,
                        description = "Tất cả tin: chạm để về đầu, nhấn giữ để xem thêm",
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures(onTap = { homeTap() }, onLongPress = { open(Fan.HOME) })
                        }
                    ) { tint -> Icon(Icons.Default.Home, contentDescription = null, tint = tint) }

                    DockButton(
                        selected = onSource,
                        description = "Nguồn tin: chạm để đổi, nhấn giữ để chọn",
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures(onTap = { fan = null; sourceTap() }, onLongPress = { open(Fan.SOURCE) })
                        }
                    ) { tint -> if (onSource) SourceIcon(shownSource, tint) else Icon(Icons.Default.Public, contentDescription = null, tint = tint) }

                    DockButton(
                        selected = false,
                        description = "Cài đặt: chạm để mở, nhấn giữ để chỉnh nhanh",
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures(onTap = { settingsTap() }, onLongPress = { open(Fan.SETTINGS) })
                        }
                    ) { tint -> Icon(Icons.Default.Settings, contentDescription = null, tint = tint) }
                }
            }
            }

            AnimatedVisibility(
                visible = collapsed && fan == null,
                enter = fadeIn() + scaleIn(initialScale = 0.4f),
                exit = fadeOut() + scaleOut(targetScale = 0.4f),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    shape = DockShape,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(DockShape)
                        .clickable { collapsed = false }
                        .semantics { contentDescription = "Mở thanh điều hướng" }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Menu, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun sourceName(s: NewsScope) = when (s) {
    NewsScope.DOMESTIC -> "Tin trong nước"
    NewsScope.INTERNATIONAL -> "Tin quốc tế"
    NewsScope.RUSSIA -> "Tin Nga"
    NewsScope.ALL -> "Tất cả"
}

@Composable
private fun DockButton(
    selected: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable (tint: Color) -> Unit
) {
    Box(
        modifier = Modifier
            .size(ButtonSize)
            .clip(DockShape)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .then(modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        content(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceIcon(source: NewsScope, tint: Color) {
    when (source) {
        NewsScope.DOMESTIC -> Text("🇻🇳", fontSize = 22.sp)
        NewsScope.RUSSIA -> Text("🇷🇺", fontSize = 22.sp)
        else -> Icon(Icons.Default.Public, contentDescription = null, tint = tint)
    }
}
