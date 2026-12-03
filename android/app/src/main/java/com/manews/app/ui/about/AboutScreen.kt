package com.manews.app.ui.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manews.app.data.local.AppThemeMode
import com.manews.app.data.local.FontSizeScale
import com.manews.app.data.local.ReadCardStyle
import com.manews.app.BuildConfig
import com.manews.app.data.local.UserPreferences
import com.manews.app.ui.common.UpdateCard
import com.manews.app.update.AppUpdater
import com.manews.app.update.installedVersion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    preferences: UserPreferences,
    updater: AppUpdater,
    onBackClick: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val contactEmail = "mahung09.12@gmail.com"

    val currentTheme by preferences.themeMode.collectAsState()
    val currentFontSize by preferences.fontSize.collectAsState()
    val isGridView by preferences.isGridView.collectAsState()
    val readStyle by preferences.readCardStyle.collectAsState()
    val savedCount = preferences.bookmarkIds.collectAsState().value.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cài đặt & Giới thiệu", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "MANEWS",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tình báo tin tức thông minh • Tóm tắt 30 giây",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Phiên bản ${context.installedVersion().name}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            if (BuildConfig.SELF_UPDATE) UpdateCard(updater)

            // Saved articles
            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSaved),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Bài đã lưu ($savedCount)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Display Settings Section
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
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tùy chỉnh hiển thị",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    SettingChoiceRow(
                        label = "Giao diện",
                        options = AppThemeMode.entries.map { it to it.shortTitle() },
                        selected = currentTheme,
                        onSelect = { preferences.setThemeMode(it) }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    SettingChoiceRow(
                        label = "Cỡ chữ",
                        options = FontSizeScale.entries.map { it to it.title },
                        selected = currentFontSize,
                        onSelect = { preferences.setFontSize(it) }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    SettingChoiceRow(
                        label = "Bố cục danh sách tin",
                        options = listOf(false to "Danh sách", true to "Lưới 2 cột"),
                        selected = isGridView,
                        onSelect = { preferences.setGridView(it) }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    SettingChoiceRow(
                        label = "Bài đã xem",
                        options = ReadCardStyle.entries.map { it to it.title },
                        selected = readStyle,
                        onSelect = { preferences.setReadCardStyle(it) },
                        tip = readStyle.tip
                    )
                }
            }

            // About Section
            AboutSectionCard(
                icon = Icons.Default.Info,
                title = "Về ứng dụng",
                content = "MaNews giúp bạn nắm bắt tin tức quan trọng nhất chỉ trong 30 giây. Mỗi bài viết được tóm tắt thành những ý chính cô đọng, kèm theo trích dẫn và số liệu nổi bật — giúp bạn hiểu nhanh mà không bỏ sót thông tin."
            )

            // Copyright and Fair Use
            AboutSectionCard(
                icon = Icons.Default.Shield,
                title = "Cam kết bản quyền & Sử dụng hợp lý",
                content = "• MaNews chỉ hiển thị phần tóm tắt ngắn gọn, không sao chép toàn bộ bài viết gốc.\n" +
                        "• Luôn ghi rõ nguồn báo, tên tác giả và thời gian đăng.\n" +
                        "• Mỗi bài đều có nút \"Đọc bài gốc\" để bạn xem đầy đủ trên trang báo chính thức."
            )

            // Takedown policy
            AboutSectionCard(
                icon = Icons.Default.Gavel,
                title = "Chính sách gỡ nội dung & Hủy nguồn",
                content = "Nếu tòa soạn hoặc tác giả muốn gỡ nội dung khỏi MaNews, vui lòng gửi email cho chúng tôi tại $contactEmail.\n\n" +
                        "Chúng tôi cam kết xử lý yêu cầu trong vòng 24 giờ. Nội dung liên quan sẽ được gỡ hoàn toàn khỏi ứng dụng."
            )

            // Automatic and AI-made content
            ExpandableCard(icon = Icons.Default.AutoAwesome, title = "Nội dung tự động và AI") {
                Column {
                    Text(
                        text = "Tin trong nước: các ý chính và câu nổi bật được chọn tự động từ bài gốc bằng thuật toán, " +
                            "giữ nguyên văn câu của báo, không dùng AI viết lại.",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tin quốc tế: bản dịch tiếng Việt do mô hình AI thực hiện và có thể có sai sót. " +
                            "Câu gốc luôn có thể xem bằng cách chuyển ngôn ngữ, và nút \"Đọc bài gốc\" dẫn tới bài đầy đủ trên trang của báo.",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Mọi bài đều ghi rõ tên báo và có liên kết về bài gốc. Bản quyền thuộc về các báo.",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Privacy Policy
            ExpandableCard(icon = Icons.Default.Policy, title = "Chính sách quyền riêng tư") {
                Column {
                    Text(
                        text = "MaNews cam kết không thu thập dữ liệu cá nhân, không theo dõi vị trí hay yêu cầu tạo tài khoản người dùng.",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            onOpenUrl("https://manews-api.mahung09-12.workers.dev/privacy")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Xem chính sách quyền riêng tư đầy đủ")
                    }
                }
            }

            // Contact
            ExpandableCard(icon = Icons.Default.Email, title = "Liên hệ & Khiếu nại") {
                Column {
                    Text(
                        text = "Email: $contactEmail",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:$contactEmail")
                                putExtra(Intent.EXTRA_SUBJECT, "[MaNews] Yêu cầu gỡ nguồn / Khiếu nại nội dung")
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Gửi email liên hệ")
                    }
                }
            }
        }
    }
}

private fun AppThemeMode.shortTitle(): String = when (this) {
    AppThemeMode.SYSTEM -> "Hệ thống"
    AppThemeMode.LIGHT -> "Sáng"
    AppThemeMode.DARK -> "Tối"
}

/** A labelled single-choice row: equal-width segments that never overflow or wrap on narrow screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SettingChoiceRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    tip: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, title) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    icon = {},
                    label = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                )
            }
        }
        if (tip != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.animateContentSize()
                )
            }
        }
    }
}

@Composable
private fun AboutSectionCard(
    icon: ImageVector,
    title: String,
    content: String
) {
    ExpandableCard(icon = icon, title = title) {
        Text(
            text = content,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** One-line card (icon + title + chevron); tap to expand the body. */
@Composable
private fun ExpandableCard(
    icon: ImageVector,
    title: String,
    body: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.animateContentSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    body()
                }
            }
        }
    }
}
