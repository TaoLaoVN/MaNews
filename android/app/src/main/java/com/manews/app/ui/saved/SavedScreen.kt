package com.manews.app.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.manews.app.data.local.ArticleEntity
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.ui.feed.ArticleCard
import com.manews.app.ui.theme.TextSecondary

/** Articles the user bookmarked from the detail screen, newest saved first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    repository: NewsRepository,
    preferences: UserPreferences,
    onBackClick: () -> Unit,
    onArticleClick: (String) -> Unit
) {
    val ids by preferences.bookmarkIds.collectAsState()
    val langMode by preferences.langMode.collectAsState()
    var articles by remember { mutableStateOf<List<ArticleEntity>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(ids) {
        articles = repository.getArticlesByIds(ids)
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bài đã lưu", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        if (loaded && articles.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    "Chưa có bài nào được lưu.\nChạm biểu tượng đánh dấu trong bài để lưu đọc sau.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(articles, key = { it.id }) { article ->
                    ArticleCard(
                        article = article,
                        mode = langMode,
                        machine = emptyMap(),
                        onClick = { onArticleClick(article.id) }
                    )
                }
            }
        }
    }
}
