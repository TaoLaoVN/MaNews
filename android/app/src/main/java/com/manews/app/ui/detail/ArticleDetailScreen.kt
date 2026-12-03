package com.manews.app.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import com.manews.app.data.local.FontSizeScale
import com.manews.app.data.local.UserPreferences
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity
import com.manews.app.data.local.SpeechRate
import com.manews.app.ui.common.ArticleSkeleton
import com.manews.app.ui.common.ChromeCustomTabHelper
import com.manews.app.ui.common.ImpactBadge
import com.manews.app.ui.common.LangModeChip
import com.manews.app.ui.common.SentimentBadge
import com.manews.app.ui.common.ZoomableImageViewer
import com.manews.app.ui.common.categoryLabel
import com.manews.app.ui.common.langDisplayName
import com.manews.app.ui.common.langModeOriginalLabel
import com.manews.app.ui.common.RelativeTimeFormatter
import com.manews.app.ui.common.Shown
import com.manews.app.ui.common.hasGeminiTranslation
import com.manews.app.ui.common.isForeign
import com.manews.app.ui.common.pair
import com.manews.app.ui.common.shown
import com.manews.app.ui.common.speechSegments
import com.manews.app.ui.common.takeawayPairs
import com.manews.app.ui.common.titlePair
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.manews.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailScreen(
    viewModel: ArticleDetailViewModel,
    preferences: UserPreferences,
    onBackClick: () -> Unit,
    onOpenOriginal: (String) -> Unit,
    onOpenArticle: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val langMode by viewModel.langMode.collectAsState()
    val context = LocalContext.current
    val fontSize by preferences.fontSize.collectAsState()
    val bookmarks by preferences.bookmarkIds.collectAsState()
    val articleWithHighlights = uiState.articleWithHighlights
    val article = articleWithHighlights?.article
    var viewedImage by rememberSaveable { mutableStateOf<String?>(null) }
    viewedImage?.let { url -> ZoomableImageViewer(url = url, onDismiss = { viewedImage = null }) }

    // Read aloud: stops when the reader leaves the article, backgrounds the app or switches language
    val speaker = remember { ArticleSpeaker(context.applicationContext) }
    val isSpeaking by speaker.isSpeaking.collectAsState()
    val speechNotice by speaker.notice.collectAsState()
    val speechRate by preferences.speechRate.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(speechRate) { speaker.setRate(speechRate.rate) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { speaker.stop() }
    LaunchedEffect(langMode) { speaker.stop() }
    LaunchedEffect(speechNotice) {
        val notice = speechNotice ?: return@LaunchedEffect
        val result = snackbarHost.showSnackbar(
            message = notice.message,
            actionLabel = if (notice.offerVoiceInstall) "Cài giọng đọc" else null,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) openVoiceSettings(context)
        speaker.consumeNotice()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            Column {
            TopAppBar(
                title = { Text("Bài viết", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    // International article: one-tap original | VI | bilingual switch (no toolbar row of its own)
                    if (article != null && article.isForeign()) {
                        LangModeChip(
                            mode = langMode,
                            onModeSelected = { viewModel.setLangMode(it) },
                            originalLabel = langModeOriginalLabel(article.lang)
                        )
                    }
                    if (article != null) {
                        // Quick text-size cycle (Nhỏ -> Chuẩn -> Lớn) so readers need not leave the article
                        IconButton(onClick = {
                            val v = FontSizeScale.values()
                            preferences.setFontSize(v[(fontSize.ordinal + 1) % v.size])
                        }) {
                            Icon(Icons.Default.TextFields, contentDescription = "Cỡ chữ: ${fontSize.title}")
                        }
                        val saved = article.id in bookmarks
                        IconButton(onClick = { preferences.toggleBookmark(article.id) }) {
                            Icon(
                                if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (saved) "Bỏ lưu bài viết" else "Lưu bài viết để đọc sau",
                                tint = if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(onClick = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, "📰 Đọc tin bằng MaNews: tóm tắt và dịch tin trong nước & quốc tế.\n${article.url}")
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ bài viết"))
                        }) {
                            Icon(Icons.Default.IosShare, contentDescription = "Chia sẻ")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
            // Thin bar while highlights/translation are fetched behind the already visible cached article
            if (uiState.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            }
        },
        bottomBar = {
            if (article != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                    if (isSpeaking) {
                        SpeechRateRow(selected = speechRate, onSelected = { preferences.setSpeechRate(it) })
                    }
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedIconButton(
                            onClick = {
                                if (isSpeaking) {
                                    speaker.stop()
                                } else {
                                    speaker.play(
                                        speechSegments(
                                            article,
                                            articleWithHighlights.highlights,
                                            uiState.machineTranslations,
                                            langMode
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Dừng đọc" else "Nghe bài viết",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { onOpenOriginal(article.url) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ĐỌC BÀI GỐC TẠI ${article.source.uppercase()}",
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    }
                }
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading && article == null) {
            ArticleSkeleton(modifier = Modifier.padding(paddingValues))
        } else if (article == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = uiState.errorMessage ?: "Không tìm thấy nội dung bài viết.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { viewModel.loadArticleDetail() }) { Text("Thử lại") }
                }
            }
        } else {
            val isEnglish = article.isForeign()
            val machine = uiState.machineTranslations
            val titleShown = if (isEnglish) article.titlePair(machine).shown(langMode) else Shown(article.title, null)
            val takeawayShown = article.takeawayPairs(machine).map {
                if (isEnglish) it.shown(langMode) else Shown(it.en, null)
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Metadata Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = article.source,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "• ${categoryLabel(article.category)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (article.impact == "high") {
                            Spacer(modifier = Modifier.width(6.dp))
                            ImpactBadge(article.impact, compact = true)
                        }
                        if (article.sentiment in listOf("positive", "negative")) {
                            Spacer(modifier = Modifier.width(6.dp))
                            SentimentBadge(article.sentiment)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = RelativeTimeFormatter.format(article.publishedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = titleShown.primary,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (titleShown.secondary != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = titleShown.secondary,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }

                // One short note while the Vietnamese comes from the on-device translator
                if (isEnglish && langMode != ArticleLangMode.EN && !article.hasGeminiTranslation()) {
                    item {
                        Text(
                            text = if (uiState.machineTranslationUnavailable) {
                                "Chưa tải được gói dịch trên máy (cần mạng lần đầu), tạm hiển thị ${langDisplayName(article.lang)}."
                            } else {
                                "Dịch tự động trên máy, sẽ thay bằng bản chất lượng cao khi sẵn sàng."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // The Vietnamese text of a foreign article was produced by an AI model: say so
                if (article.hasGeminiTranslation() && langMode != ArticleLangMode.EN) {
                    item {
                        Text(
                            text = "Bản dịch tiếng Việt do AI thực hiện, có thể có sai sót. Hãy xem bài gốc để đối chiếu.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Banner image
                if (!article.thumbnail.isNullOrBlank()) {
                    item {
                        AsyncImage(
                            model = article.thumbnail,
                            contentDescription = "Ảnh đại diện bài viết",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClickLabel = "Xem ảnh toàn màn hình") { viewedImage = article.thumbnail }
                        )
                    }
                }

                // 30-Second Summary Card (Takeaways)
                if (takeawayShown.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.ElectricBolt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "TÓM TẮT 30 GIÂY",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.5.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                takeawayShown.forEach { takeaway ->
                                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                        Text(
                                            text = "• ",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 16.sp
                                        )
                                        Column {
                                            Text(
                                                text = takeaway.primary,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    lineHeight = 23.sp
                                                )
                                            )
                                            if (takeaway.secondary != null) {
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = takeaway.secondary,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontStyle = FontStyle.Italic,
                                                        lineHeight = 20.sp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Highlights Section
                val highlights = articleWithHighlights.highlights
                if (highlights.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "ĐIỂM NHẤN QUAN TRỌNG",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    items(
                        items = highlights,
                        key = { it.id }
                    ) { highlight ->
                        val shown = if (isEnglish) {
                            highlight.pair(article, machine).shown(langMode)
                        } else {
                            Shown(highlight.text, null)
                        }
                        HighlightCard(highlight = highlight, shown = shown)
                    }
                }

                // Related sources section (Phương án B: Topic Clustering)
                if (article.relatedSources.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "CÁC BÁO KHÁC CÙNG ĐƯA TIN (${article.relatedSources.size})",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    items(
                        items = article.relatedSources,
                        key = { "src_" + it.id }
                    ) { rel ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { onOpenArticle(rel.id) },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = rel.sourceName.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp,
                                            fontSize = 11.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = rel.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // "Bài liên quan": other stories on the same topic, then newest of the same category
                val topicRelated = article.relatedArticles.filter { it.match == "topic" }
                val categoryRelated = article.relatedArticles.filter { it.match != "topic" }
                if (topicRelated.isNotEmpty()) {
                    item(key = "related_topic_header") { RelatedHeader("BÀI LIÊN QUAN") }
                    items(items = topicRelated, key = { "topic_" + it.id }) { rel ->
                        RelatedArticleRow(rel) { onOpenArticle(rel.id) }
                    }
                }
                if (categoryRelated.isNotEmpty()) {
                    item(key = "related_category_header") {
                        RelatedHeader("CÙNG CHUYÊN MỤC · " + categoryLabel(article.category).uppercase())
                    }
                    items(items = categoryRelated, key = { "cat_" + it.id }) { rel ->
                        RelatedArticleRow(rel) { onOpenArticle(rel.id) }
                    }
                }

                // Space for bottom button
                item {
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }
        }
    }
}

/** Speed choice, shown above the bottom bar while an article is being read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeechRateRow(selected: SpeechRate, onSelected: (SpeechRate) -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Tốc độ đọc",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SpeechRate.entries.forEach { rate ->
            FilterChip(selected = rate == selected, onClick = { onSelected(rate) }, label = { Text(rate.title) })
        }
    }
}

/** The engine's voice download screen, or the system text-to-speech settings when it has none. */
private fun openVoiceSettings(context: Context) {
    for (action in listOf(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA, "com.android.settings.TTS_SETTINGS")) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // try the next screen
        }
    }
}

@Composable
fun HighlightCard(
    highlight: HighlightEntity,
    shown: Shown
) {
    // Follow the theme actually applied (the in-app Sáng/Tối setting), not the system setting
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (bgColor, textColor, badgeText, badgeColor) = when (highlight.type) {
        "metric" -> if (isDark) Quad(MetricBgDark, MetricTextDark, "SỐ LIỆU", MetricBadgeDark) else Quad(MetricBgLight, MetricTextLight, "SỐ LIỆU", MetricBadge)
        "quote" -> if (isDark) Quad(QuoteBgDark, AmberTerminalDark, "TRÍCH DẪN", AmberTerminalDark) else Quad(QuoteBgLight, QuoteTextLight, "TRÍCH DẪN", QuoteBadge)
        else -> if (isDark) Quad(LeadBgDark, RedPrimaryDark, "TIÊU ĐIỂM", RedPrimary) else Quad(LeadBgLight, LeadTextLight, "TIÊU ĐIỂM", LeadBadge)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeColor
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            // Light badge colors (dark theme) need dark text
                            color = if (badgeColor.luminance() > 0.3f) Color(0xFF121316) else Color.White
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = shown.primary,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium,
                    lineHeight = 23.sp,
                    color = textColor
                )
            )

            // Bilingual mode: second language below the primary text
            if (shown.secondary != null) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = badgeColor.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = shown.secondary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        lineHeight = 20.sp,
                        color = textColor.copy(alpha = 0.85f)
                    )
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)


@Composable
private fun RelatedHeader(text: String) {
    Column {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun RelatedArticleRow(item: com.manews.app.data.local.RelatedArticleItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = item.sourceName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val time = RelativeTimeFormatter.format(item.publishedAt)
                    if (time.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = time,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!item.thumbnail.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                AsyncImage(
                    model = item.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
    }
}
