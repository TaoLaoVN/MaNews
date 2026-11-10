package com.manews.app.ui.detail

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.HighlightEntity
import com.manews.app.ui.common.ChromeCustomTabHelper
import com.manews.app.ui.common.LangModeSwitch
import com.manews.app.ui.common.langDisplayName
import com.manews.app.ui.common.langModeOriginalLabel
import com.manews.app.ui.common.RelativeTimeFormatter
import com.manews.app.ui.common.Shown
import com.manews.app.ui.common.hasGeminiTranslation
import com.manews.app.ui.common.isForeign
import com.manews.app.ui.common.pair
import com.manews.app.ui.common.shown
import com.manews.app.ui.common.takeawayPairs
import com.manews.app.ui.common.titlePair
import com.manews.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailScreen(
    viewModel: ArticleDetailViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val langMode by viewModel.langMode.collectAsState()
    val context = LocalContext.current
    val articleWithHighlights = uiState.articleWithHighlights
    val article = articleWithHighlights?.article

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bài viết", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    if (article != null) {
                        IconButton(onClick = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ bài viết"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Chia sẻ")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (article != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        Button(
                            onClick = { ChromeCustomTabHelper.openUrl(context, article.url) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RedPrimary)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Đọc bài gốc tại ${article.source}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading && article == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = RedPrimary)
            }
        } else if (article == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = uiState.errorMessage ?: "Không tìm thấy nội dung bài viết.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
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
                            text = "• ${article.category}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = RelativeTimeFormatter.format(article.publishedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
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
                                color = TextSecondary
                            )
                        )
                    }
                }

                // International article: fast EN | VI | bilingual switch
                if (isEnglish) {
                    item {
                        Column {
                            LangModeSwitch(
                                mode = langMode,
                                onModeSelected = { viewModel.setLangMode(it) },
                                modifier = Modifier.padding(horizontal = 0.dp),
                                originalLabel = langModeOriginalLabel(article.lang)
                            )
                            if (langMode != ArticleLangMode.EN) {
                                val note = when {
                                    article.hasGeminiTranslation() -> null
                                    uiState.machineTranslationUnavailable ->
                                        "Chưa tải được gói dịch trên máy (cần mạng ở lần đầu). Tạm hiển thị ${langDisplayName(article.lang)}."
                                    else ->
                                        "Bản dịch tự động trên máy, sẽ được thay bằng bản dịch chất lượng cao khi sẵn sàng."
                                }
                                if (note != null) {
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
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
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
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
                                        tint = RedPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "TÓM TẮT 30 GIÂY",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.5.sp,
                                            color = RedPrimary
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                takeawayShown.forEach { takeaway ->
                                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                        Text(
                                            text = "• ",
                                            fontWeight = FontWeight.Bold,
                                            color = RedPrimary,
                                            fontSize = 16.sp
                                        )
                                        Column {
                                            Text(
                                                text = takeaway.primary,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    lineHeight = 24.sp
                                                )
                                            )
                                            if (takeaway.secondary != null) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = takeaway.secondary,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = TextSecondary,
                                                        fontStyle = FontStyle.Italic,
                                                        lineHeight = 21.sp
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
                                color = TextSecondary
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

                // Space for bottom button
                item {
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }
        }
    }
}

@Composable
fun HighlightCard(
    highlight: HighlightEntity,
    shown: Shown
) {
    val (bgColor, textColor, badgeText, badgeColor) = when (highlight.type) {
        "metric" -> Quad(MetricBgLight, MetricTextLight, "Số liệu", MetricBadge)
        "quote" -> Quad(QuoteBgLight, QuoteTextLight, "Trích dẫn", QuoteBadge)
        else -> Quad(LeadBgLight, LeadTextLight, "Mở đầu", LeadBadge)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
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
                            color = Color.White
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
                    lineHeight = 24.sp,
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
