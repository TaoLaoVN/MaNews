package com.manews.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.manews.app.data.local.AppThemeMode
import com.manews.app.ui.about.AboutScreen
import com.manews.app.ui.common.ListenBar
import com.manews.app.ui.common.ListenNotices
import com.manews.app.ui.common.UpdateDialog
import com.manews.app.ui.detail.ArticleDetailScreen
import com.manews.app.ui.detail.ArticleDetailViewModel
import com.manews.app.ui.feed.FeedScreen
import com.manews.app.ui.feed.FeedViewModel
import com.manews.app.ui.navigation.Screen
import com.manews.app.ui.saved.SavedScreen
import com.manews.app.ui.theme.MaNewsTheme
import com.manews.app.ui.web.WebViewScreen

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        (application as MaNewsApp).onForegrounded()
    }

    override fun onStop() {
        super.onStop()
        // A rotation or theme change restarts the activity without the user leaving
        if (!isChangingConfigurations) (application as MaNewsApp).onBackgrounded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as MaNewsApp
        val repository = app.repository
        val preferences = app.preferences
        val listener = app.listener

        setContent {
            val themeMode by preferences.themeMode.collectAsState()
            val fontSizeScale by preferences.fontSize.collectAsState()

            val isDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = currentDensity.fontScale * fontSizeScale.scale
                )
            ) {
                MaNewsTheme(darkTheme = isDarkTheme, dynamicColor = false) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        val navController = rememberNavController()

                        val listenState by listener.state.collectAsState()

                        Box {
                            Column(modifier = Modifier.fillMaxSize()) {
                                NavHost(
                                    navController = navController,
                                    startDestination = Screen.Feed.route,
                                    // The listen bar below takes over the navigation bar area while it is showing
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (listenState.isActive) Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                                            else Modifier
                                        )
                                ) {
                                    composable(Screen.Feed.route) {
                                        val feedViewModel: FeedViewModel = viewModel(
                                            factory = FeedViewModel.Factory(repository, preferences, app.openedAt)
                                        )
                                        FeedScreen(
                                            viewModel = feedViewModel,
                                            preferences = preferences,
                                            onArticleClick = { articleId, shownIds ->
                                                listener.browsing = shownIds
                                                navController.navigate(Screen.ArticleDetail.createRoute(articleId))
                                            },
                                            onAboutClick = {
                                                navController.navigate(Screen.About.route)
                                            }
                                        )
                                    }

                                    composable(
                                        route = Screen.ArticleDetail.route,
                                        arguments = listOf(
                                            navArgument("articleId") { type = NavType.StringType }
                                        )
                                    ) { backStackEntry ->
                                        val articleId = backStackEntry.arguments?.getString("articleId") ?: ""
                                        val detailViewModel: ArticleDetailViewModel = viewModel(
                                            key = articleId,
                                            factory = ArticleDetailViewModel.Factory(repository, preferences, articleId)
                                        )
                                        ArticleDetailScreen(
                                            viewModel = detailViewModel,
                                            preferences = preferences,
                                            listener = listener,
                                            onBackClick = {
                                                navController.popBackStack()
                                            },
                                            onOpenOriginal = { url ->
                                                navController.navigate(Screen.Web.createRoute(url))
                                            },
                                            onOpenArticle = { id ->
                                                navController.navigate(Screen.ArticleDetail.createRoute(id))
                                            }
                                        )
                                    }

                                    composable(
                                        route = Screen.Web.route,
                                        arguments = listOf(
                                            navArgument("url") { type = NavType.StringType }
                                        )
                                    ) { backStackEntry ->
                                        WebViewScreen(
                                            url = backStackEntry.arguments?.getString("url") ?: "",
                                            onBackClick = { navController.popBackStack() }
                                        )
                                    }

                                    composable(Screen.Saved.route) {
                                        SavedScreen(
                                            repository = repository,
                                            preferences = preferences,
                                            onBackClick = { navController.popBackStack() },
                                            onArticleClick = { id, shownIds ->
                                                listener.browsing = shownIds
                                                preferences.markRead(id)
                                                navController.navigate(Screen.ArticleDetail.createRoute(id))
                                            }
                                        )
                                    }

                                    composable(Screen.About.route) {
                                        AboutScreen(
                                            preferences = preferences,
                                            updater = app.updater,
                                            onBackClick = {
                                                navController.popBackStack()
                                            },
                                            onOpenSaved = { navController.navigate(Screen.Saved.route) },
                                            onOpenUrl = { url ->
                                                navController.navigate(Screen.Web.createRoute(url))
                                            }
                                        )
                                    }
                                }

                                ListenBar(listener, preferences) { id ->
                                    navController.navigate(Screen.ArticleDetail.createRoute(id)) { launchSingleTop = true }
                                }
                            }
                            ListenNotices(listener, Modifier.align(Alignment.BottomCenter))
                        }
                        if (BuildConfig.SELF_UPDATE) UpdateDialog(app.updater)
                    }
                }
            }
        }
    }
}
