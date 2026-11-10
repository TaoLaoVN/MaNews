package com.manews.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.manews.app.data.local.ArticleEntity
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.manews.app.data.local.AppThemeMode
import com.manews.app.data.local.FontSizeScale
import kotlinx.coroutines.launch
import com.manews.app.data.local.ArticleLangMode
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsScope
import androidx.compose.ui.graphics.Color
import com.manews.app.ui.common.LangModeChip
import com.manews.app.ui.common.categoryLabel
import com.manews.app.ui.common.MachineTranslations
import com.manews.app.ui.common.RelativeTimeFormatter
import com.manews.app.ui.common.Shown
import com.manews.app.ui.common.isForeign
import com.manews.app.ui.common.langDisplayName
import com.manews.app.ui.common.langModeOriginalLabel
import com.manews.app.ui.common.shown
import com.manews.app.ui.common.takeawayPairs
import com.manews.app.ui.common.titlePair
import com.manews.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    preferences: UserPreferences,
    onArticleClick: (String) -> Unit,
    onAboutClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val isGridView by preferences.isGridView.collectAsState()
    val langMode by viewModel.langMode.collectAsState()

    val readIds by preferences.readIds.collectAsState()
    val themeMode by preferences.themeMode.collectAsState()
    val fontSize by preferences.fontSize.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val hintSeen by preferences.dockHintSeen.collectAsState()
    // Auto-dismiss the long-press hint after a few seconds
    LaunchedEffect(hintSeen) {
        if (!hintSeen) { kotlinx.coroutines.delay(6000); preferences.markDockHintSeen() }
    }

    // Dock hides while scrolling down (reading) and returns on scroll up or at the top
    var dockVisible by remember { mutableStateOf(true) }
    val dockScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) dockVisible = false else if (available.y > 6f) dockVisible = true
                return Offset.Zero
            }
        }
    }
    val dockClearance = 96.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    // Detect when user scrolled near end of list to load more
    val shouldLoadMoreList by remember {
        derivedStateOf {
            val totalItems = listState.layoutInfo.totalItemsCount
            val lastVisibleItem = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleItem >= totalItems - 3
        }
    }

    val shouldLoadMoreGrid by remember {
        derivedStateOf {
            val totalItems = gridState.layoutInfo.totalItemsCount
            val lastVisibleItem = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleItem >= totalItems - 4
        }
    }

    val atTop by remember {
        derivedStateOf {
            if (isGridView) gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
            else listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    // Switching source or category: jump back to the newest articles
    LaunchedEffect(uiState.selectedScope, uiState.selectedCategory) {
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
        dockVisible = true
    }

    LaunchedEffect(shouldLoadMoreList, shouldLoadMoreGrid, isGridView) {
        val trigger = if (isGridView) shouldLoadMoreGrid else shouldLoadMoreList
        if (trigger && uiState.hasMore && !uiState.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    Scaffold(
        topBar = {
            // Compact bar (44dp instead of the 64dp TopAppBar, no tagline) to leave room for articles
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(44.dp)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MaNews",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 20.sp
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "30s",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))

                    // International / Russian news: one-tap original | VI | bilingual switch
                    if (uiState.selectedScope == NewsScope.INTERNATIONAL || uiState.selectedScope == NewsScope.RUSSIA) {
                        LangModeChip(
                            mode = langMode,
                            onModeSelected = { viewModel.setLangMode(it) },
                            originalLabel = langModeOriginalLabel(uiState.selectedScope.lang)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                    IconButton(onClick = { preferences.toggleGridView() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                            contentDescription = if (isGridView) "Chuyển sang dạng danh sách" else "Chuyển sang dạng lưới",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
      Box(modifier = Modifier.fillMaxSize().padding(paddingValues).nestedScroll(dockScrollConnection)) {
        // Swipe down at the top of the feed to refresh
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize()
        ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Category Tabs
            CategoryTabs(
                categories = viewModel.categories,
                selectedCategory = uiState.selectedCategory,
                onCategorySelected = { viewModel.selectCategory(it) }
            )

            // Only shown when the on-device language pack could not be downloaded
            if ((uiState.selectedScope == NewsScope.INTERNATIONAL || uiState.selectedScope == NewsScope.RUSSIA) &&
                langMode != ArticleLangMode.EN && uiState.machineTranslationUnavailable
            ) {
                Text(
                    text = "Chưa tải được gói dịch trên máy (cần mạng ở lần đầu). Tạm hiển thị ${langDisplayName(uiState.selectedScope.lang)}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            // Progress Indicator during initial refresh
            if (uiState.isRefreshing && uiState.articles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (uiState.articles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Chưa có bài viết nào.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { viewModel.refresh() }) {
                            Text("Tải lại")
                        }
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = dockClearance),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.articles,
                        key = { it.id }
                    ) { article ->
                        ReadFade(read = article.id in readIds) {
                            ArticleGridCard(
                                article = article,
                                mode = langMode,
                                machine = uiState.machineTranslations,
                                onClick = {
                                    preferences.markRead(article.id)
                                    onArticleClick(article.id)
                                }
                            )
                        }
                    }

                    if (uiState.isLoadingMore) {
                        item(span = { GridItemSpan(2) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = dockClearance),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = uiState.articles,
                        key = { it.id }
                    ) { article ->
                        ReadFade(read = article.id in readIds) {
                            ArticleCard(
                                article = article,
                                mode = langMode,
                                machine = uiState.machineTranslations,
                                isRead = article.id in readIds,
                                onClick = {
                                    preferences.markRead(article.id)
                                    onArticleClick(article.id)
                                }
                            )
                        }
                    }

                    if (uiState.isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        FloatingDock(
            visible = dockVisible || atTop,
            scope = uiState.selectedScope,
            onScopeSelected = { viewModel.selectScope(it) },
            onSettingsClick = onAboutClick,
            onScrollTop = {
                coroutineScope.launch {
                    if (isGridView) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0)
                }
            },
            onRefresh = { viewModel.refresh() },
            isGridView = isGridView,
            onToggleGrid = { preferences.toggleGridView() },
            themeMode = themeMode,
            onCycleTheme = {
                val v = AppThemeMode.values()
                preferences.setThemeMode(v[(themeMode.ordinal + 1) % v.size])
            },
            fontSize = fontSize,
            onCycleFont = {
                val v = FontSizeScale.values()
                preferences.setFontSize(v[(fontSize.ordinal + 1) % v.size])
            },
            showHint = !hintSeen && uiState.articles.isNotEmpty(),
            onHintDismiss = { preferences.markDockHintSeen() },
            modifier = Modifier.fillMaxSize()
        )
      }
    }
}

@Composable
fun CategoryTabs(
    categories: List<CategoryItem>,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit
) {
    // Compact tabs (~36dp instead of 48dp): text + a 2dp underline on the selected one
    Surface(color = MaterialTheme.colorScheme.surface) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) {
            items(categories, key = { it.id }) { category ->
                val isSelected = category.id == selectedCategory
                Column(
                    modifier = Modifier
                        .clickable { onCategorySelected(category.id) }
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else TextSecondary
                        ),
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .height(2.dp)
                            .fillMaxWidth()
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    )
                }
            }
        }
    }
}

@Composable
fun ScopeFilterBar(
    selectedScope: NewsScope,
    onScopeSelected: (NewsScope) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = selectedScope == NewsScope.ALL,
            onClick = { onScopeSelected(NewsScope.ALL) },
            label = { Text("Tất cả") }
        )
        FilterChip(
            selected = selectedScope == NewsScope.DOMESTIC,
            onClick = { onScopeSelected(NewsScope.DOMESTIC) },
            label = { Text("Trong nước") }
        )
        FilterChip(
            selected = selectedScope == NewsScope.INTERNATIONAL,
            onClick = { onScopeSelected(NewsScope.INTERNATIONAL) },
            label = { Text("Quốc tế") }
        )
        FilterChip(
            selected = selectedScope == NewsScope.RUSSIA,
            onClick = { onScopeSelected(NewsScope.RUSSIA) },
            label = { Text("Nga") }
        )
    }
}

@Composable
fun ArticleCard(
    article: ArticleEntity,
    mode: ArticleLangMode,
    machine: MachineTranslations,
    onClick: () -> Unit,
    isRead: Boolean = false
) {
    val title = article.titlePair(machine).let { if (article.isForeign()) it.shown(mode) else Shown(article.title, null) }
    val takeaways = article.takeawayPairs(machine)
        .map { if (article.isForeign()) it.shown(mode).primary else it.en }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Source badge + Category + Time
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

            // Title + Thumbnail Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.primary,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        ),
                        maxLines = if (isRead) 2 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (title.secondary != null && !isRead) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = title.secondary,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextSecondary,
                                lineHeight = 19.sp
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!article.thumbnail.isNullOrBlank()) {
                    AsyncImage(
                        model = article.thumbnail,
                        contentDescription = "Hình ảnh bài viết",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(if (isRead) 48.dp else 76.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }

            // Quick takeaways preview
            if (takeaways.isNotEmpty() && !isRead) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        takeaways.take(2).forEach { takeaway ->
                            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    text = "• ",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = takeaway,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 18.sp
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArticleGridCard(
    article: ArticleEntity,
    mode: ArticleLangMode,
    machine: MachineTranslations,
    onClick: () -> Unit
) {
    val title = article.titlePair(machine).let { if (article.isForeign()) it.shown(mode) else Shown(article.title, null) }
    val firstTakeaway = article.takeawayPairs(machine).firstOrNull()
        ?.let { if (article.isForeign()) it.shown(mode).primary else it.en }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            if (!article.thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = article.thumbnail,
                    contentDescription = "Hình ảnh bài viết",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(105.dp)
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                )
            }

            Column(modifier = Modifier.padding(10.dp)) {
                // Source badge + Relative time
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
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = RelativeTimeFormatter.format(article.publishedAt),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = TextSecondary,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Title
                Text(
                    text = title.primary,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (title.secondary != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = title.secondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            lineHeight = 16.sp
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 1 takeaway preview if available
                if (firstTakeaway != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• $firstTakeaway",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            lineHeight = 15.sp,
                            fontSize = 11.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Subtle dim for articles the user has already opened; fades smoothly when the state changes. */
@Composable
private fun ReadFade(read: Boolean, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (read) 0.55f else 1f, label = "readFade")
    Box(modifier = Modifier.graphicsLayer { this.alpha = alpha }) { content() }
}
