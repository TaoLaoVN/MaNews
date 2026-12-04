package com.manews.app.ui.feed

import com.manews.app.ui.common.ChromeCustomTabHelper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.manews.app.data.local.ArticleEntity
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.manews.app.data.local.AppThemeMode
import com.manews.app.data.local.ReadCardStyle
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
import com.manews.app.ui.common.FeedSkeleton
import com.manews.app.ui.common.ImpactBadge
import com.manews.app.ui.common.SentimentBadge
import com.manews.app.ui.common.takeawayPairs
import com.manews.app.ui.common.titlePair
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    preferences: UserPreferences,
    /** The opened article and the ids of the list it was opened from. */
    onArticleClick: (String, List<String>) -> Unit,
    onAboutClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val isGridView by preferences.isGridView.collectAsState()
    val langMode by viewModel.langMode.collectAsState()

    val readIds by preferences.readIds.collectAsState()
    val bookmarkIds by preferences.bookmarkIds.collectAsState()
    val hiddenArticleIds by preferences.hiddenArticleIds.collectAsState()
    val readStyle by preferences.readCardStyle.collectAsState()
    val dimRead = readStyle == ReadCardStyle.DIM
    // Ids already read when this screen appeared: with "Ẩn" a card only disappears on the next visit,
    // so it does not vanish under the user's finger while the detail screen is opening.
    val hiddenIds = remember { preferences.readIds.value }

    val themeMode by preferences.themeMode.collectAsState()
    val fontSize by preferences.fontSize.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val hintSeen by preferences.dockHintSeen.collectAsState()
    // Auto-dismiss the long-press hint after a few seconds
    LaunchedEffect(hintSeen) {
        if (!hintSeen) { kotlinx.coroutines.delay(6000); preferences.markDockHintSeen() }
    }

    // Pager state for category tabs swiping
    val initialPageIndex = remember {
        viewModel.categories.indexOfFirst { it.id == uiState.selectedCategory }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPageIndex) {
        viewModel.categories.size
    }

    // Synchronize pager swipe -> selectedCategory
    LaunchedEffect(pagerState.currentPage) {
        val category = viewModel.categories[pagerState.currentPage]
        if (category.id != uiState.selectedCategory) {
            viewModel.selectCategory(category.id)
        }
    }

    // Synchronize selectedCategory -> pager
    LaunchedEffect(uiState.selectedCategory) {
        val targetPage = viewModel.categories.indexOfFirst { it.id == uiState.selectedCategory }
        if (targetPage >= 0 && targetPage != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetPage)
        }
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
    var atTop by remember { mutableStateOf(true) }
    var scrollActiveToTop by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Switching source or category, or reopening the app: bring the dock back
    LaunchedEffect(uiState.selectedScope, uiState.selectedCategory, uiState.openedAt) {
        dockVisible = true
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
                    // "Ma" = prefix of the MaApp ecosystem (subtle); "News" = the product (bold, accent)
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    fontSize = 15.sp
                                )
                            ) { append("Ma") }
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 22.sp
                                )
                            ) { append("News") }
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "30s",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }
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
                selectedCategory = viewModel.categories[pagerState.currentPage].id,
                onCategorySelected = { categoryId ->
                    val targetPage = viewModel.categories.indexOfFirst { it.id == categoryId }
                    if (targetPage >= 0) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(targetPage)
                        }
                    }
                }
            )

            // Only shown when the on-device language pack could not be downloaded
            if ((uiState.selectedScope == NewsScope.INTERNATIONAL || uiState.selectedScope == NewsScope.RUSSIA) &&
                langMode != ArticleLangMode.EN && uiState.machineTranslationUnavailable
            ) {
                Text(
                    text = "Chưa tải được gói dịch trên máy (cần mạng ở lần đầu). Tạm hiển thị ${langDisplayName(uiState.selectedScope.lang)}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().weight(1f)
            ) { pageIndex ->
                val category = viewModel.categories[pageIndex]
                val pageArticlesFlow = remember(category.id, uiState.selectedScope) {
                    viewModel.observeCategoryArticles(category.id)
                }
                val rawArticles by pageArticlesFlow.collectAsState(initial = emptyList())
                val pageVisibleArticles = remember(rawArticles, readStyle, hiddenIds, hiddenArticleIds) {
                    rawArticles.filter { it.id !in hiddenArticleIds }
                        .let { list ->
                            if (readStyle == ReadCardStyle.HIDE) list.filter { it.id !in hiddenIds } else list
                        }
                }

                val pageListState = rememberLazyListState()
                val pageGridState = rememberLazyGridState()

                // Opening the app shows the newest articles, even if the saved position was further down
                var seenOpenedAt by rememberSaveable { mutableStateOf(uiState.openedAt) }
                LaunchedEffect(uiState.openedAt) {
                    if (seenOpenedAt != uiState.openedAt) {
                        seenOpenedAt = uiState.openedAt
                        pageListState.requestScrollToItem(0)
                        pageGridState.requestScrollToItem(0)
                    }
                }

                // A list keeps its first visible card in place when newer ones are inserted above it, which
                // would leave them out of sight: if the user is at the top, stay at the top.
                val firstId = pageVisibleArticles.firstOrNull()?.id
                val previousFirstId = remember { arrayOf(firstId) }
                SideEffect {
                    if (previousFirstId[0] != firstId) {
                        previousFirstId[0] = firstId
                        // Read without observing: scrolling alone must not recompose the page
                        Snapshot.withoutReadObservation {
                            if (isGridView) {
                                if (!pageGridState.canScrollBackward) pageGridState.requestScrollToItem(0)
                            } else {
                                if (!pageListState.canScrollBackward) pageListState.requestScrollToItem(0)
                            }
                        }
                    }
                }

                if (pageIndex == pagerState.currentPage) {
                    LaunchedEffect(pageListState, pageGridState, isGridView) {
                        scrollActiveToTop = {
                            coroutineScope.launch {
                                if (isGridView) pageGridState.animateScrollToItem(0)
                                else pageListState.animateScrollToItem(0)
                            }
                        }
                    }

                    val pageAtTop by remember {
                        derivedStateOf {
                            if (isGridView) pageGridState.firstVisibleItemIndex == 0 && pageGridState.firstVisibleItemScrollOffset == 0
                            else pageListState.firstVisibleItemIndex == 0 && pageListState.firstVisibleItemScrollOffset == 0
                        }
                    }
                    LaunchedEffect(pageAtTop) {
                        atTop = pageAtTop
                    }

                    val shouldLoadMore by remember {
                        derivedStateOf {
                            if (isGridView) {
                                val total = pageGridState.layoutInfo.totalItemsCount
                                val last = pageGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                total > 0 && last >= total - 4
                            } else {
                                val total = pageListState.layoutInfo.totalItemsCount
                                val last = pageListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                total > 0 && last >= total - 3
                            }
                        }
                    }
                    LaunchedEffect(shouldLoadMore, isGridView) {
                        if (shouldLoadMore && uiState.hasMore && !uiState.isLoadingMore) {
                            viewModel.loadMore()
                        }
                    }

                    LaunchedEffect(pageVisibleArticles.isEmpty(), rawArticles.size, uiState.hasMore, uiState.isLoadingMore) {
                        if (pageVisibleArticles.isEmpty() && rawArticles.isNotEmpty() && uiState.hasMore && !uiState.isLoadingMore) {
                            viewModel.loadMore()
                        }
                    }
                }

                if (uiState.isRefreshing && rawArticles.isEmpty()) {
                    FeedSkeleton()
                } else if (pageVisibleArticles.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (rawArticles.isEmpty()) "Chưa có bài viết nào." else "Bạn đã đọc hết tin ở mục này.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        state = pageGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = dockClearance),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = pageVisibleArticles,
                            key = { it.id }
                        ) { article ->
                            val isSaved = article.id in bookmarkIds
                            ReadFade(read = dimRead && article.id in readIds) {
                                ArticleGridCard(
                                    article = article,
                                    mode = langMode,
                                    machine = uiState.machineTranslations,
                                    isBookmarked = isSaved,
                                    onClick = {
                                        preferences.markRead(article.id)
                                        onArticleClick(article.id, pageVisibleArticles.map { it.id })
                                    }
                                )
                            }
                        }

                        if (uiState.isLoadingMore && pageIndex == pagerState.currentPage) {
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
                        state = pageListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = dockClearance),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = pageVisibleArticles,
                            key = { it.id }
                        ) { article ->
                            val isSaved = article.id in bookmarkIds
                            val dismissState = rememberSwipeToDismissBoxState(
                                positionalThreshold = { totalDistance -> totalDistance * 0.5f },
                                confirmValueChange = { dismissValue ->
                                    when (dismissValue) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            // Swipe right: Bookmark / Unbookmark
                                            preferences.toggleBookmark(article.id)
                                            val willBeSaved = !isSaved
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    message = if (willBeSaved) "Đã lưu vào danh sách bài đã lưu" else "Đã bỏ lưu bài viết",
                                                    duration = SnackbarDuration.Short
                                                )
                                            }
                                            false
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> {
                                            // Swipe left: Hide from list
                                            preferences.hideArticle(article.id)
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Đã ẩn bài viết khỏi danh sách",
                                                    actionLabel = "Hoàn tác",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    preferences.unhideArticle(article.id)
                                                }
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                            )

                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = true,
                                enableDismissFromEndToStart = true,
                                modifier = Modifier.animateItem(),
                                backgroundContent = {
                                    val direction = dismissState.dismissDirection
                                    val isRight = direction == SwipeToDismissBoxValue.StartToEnd
                                    val isLeft = direction == SwipeToDismissBoxValue.EndToStart

                                    val isTargetRight = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd
                                    val isTargetLeft = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart

                                    val bgColor by animateColorAsState(
                                        targetValue = when {
                                            isTargetRight -> MaterialTheme.colorScheme.primaryContainer
                                            isTargetLeft -> MaterialTheme.colorScheme.errorContainer
                                            isRight -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            isLeft -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                            else -> Color.Transparent
                                        },
                                        label = "SwipeBgColor"
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(bgColor)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd
                                    ) {
                                        if (isRight) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSaved) Icons.Default.BookmarkBorder else Icons.Default.Bookmark,
                                                    contentDescription = if (isSaved) "Bỏ lưu" else "Lưu bài",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Text(
                                                    text = if (isSaved) "Bỏ lưu" else "Lưu bài",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        } else if (isLeft) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Ẩn bài",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.VisibilityOff,
                                                    contentDescription = "Ẩn bài",
                                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            ) {
                                ReadFade(read = dimRead && article.id in readIds) {
                                    ArticleCard(
                                        article = article,
                                        mode = langMode,
                                        machine = uiState.machineTranslations,
                                        isRead = dimRead && article.id in readIds,
                                        isBookmarked = isSaved,
                                        onClick = {
                                            preferences.markRead(article.id)
                                            onArticleClick(article.id, pageVisibleArticles.map { it.id })
                                        }
                                    )
                                }
                            }
                        }

                        if (uiState.isLoadingMore && pageIndex == pagerState.currentPage) {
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
        }

        FloatingDock(
            visible = dockVisible || atTop,
            scope = uiState.selectedScope,
            onScopeSelected = { viewModel.selectScope(it) },
            onSettingsClick = onAboutClick,
            onScrollTop = {
                scrollActiveToTop?.invoke()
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
    val listState = rememberLazyListState()
    val selectedIndex = remember(selectedCategory, categories) {
        categories.indexOfFirst { it.id == selectedCategory }.coerceAtLeast(0)
    }

    LaunchedEffect(selectedIndex) {
        listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }

    // Compact tabs (~36dp instead of 48dp): text + a 2dp underline on the selected one
    Surface(color = MaterialTheme.colorScheme.surface) {
        LazyRow(
            state = listState,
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
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .height(2.dp)
                            .fillMaxWidth()
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(1.dp)
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun ArticleCard(
    article: ArticleEntity,
    mode: ArticleLangMode,
    machine: MachineTranslations,
    onClick: () -> Unit,
    isRead: Boolean = false,
    isBookmarked: Boolean = false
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
            // Source badge + Category + Badges + Time + Bookmark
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
                if (isBookmarked) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Đã lưu",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title + Takeaways beside Thumbnail Row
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 19.sp
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Quick takeaways sit under the title, beside the thumbnail, so short titles leave no gap
                    if (takeaways.isNotEmpty() && !isRead) {
                        Spacer(modifier = Modifier.height(8.dp))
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

            // Related sources coverage
            if (article.relatedSources.isNotEmpty() && !isRead) {
                val context = androidx.compose.ui.platform.LocalContext.current
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cùng đưa tin: ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(article.relatedSources, key = { it.id }) { rel ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    ChromeCustomTabHelper.openUrl(context, rel.url)
                                }
                            ) {
                                Text(
                                    text = rel.sourceName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
    onClick: () -> Unit,
    isBookmarked: Boolean = false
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
                Box {
                    AsyncImage(
                        model = article.thumbnail,
                        contentDescription = "Hình ảnh bài viết",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(105.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    )
                    if (isBookmarked) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = "Đã lưu",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(3.dp)
                                    .size(12.dp)
                            )
                        }
                    }
                    if (article.impact == "high" || article.sentiment in listOf("positive", "negative")) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (article.impact == "high") {
                                ImpactBadge(article.impact, compact = true)
                            }
                            if (article.sentiment in listOf("positive", "negative")) {
                                SentimentBadge(article.sentiment, compact = true)
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                // Source badge + Relative time + Bookmark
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
                    if (article.relatedSources.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "+${article.relatedSources.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = RelativeTimeFormatter.format(article.publishedAt),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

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
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title.secondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
