package com.manews.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.manews.app.ui.about.AboutScreen
import com.manews.app.ui.detail.ArticleDetailScreen
import com.manews.app.ui.detail.ArticleDetailViewModel
import com.manews.app.ui.feed.FeedScreen
import com.manews.app.ui.feed.FeedViewModel
import com.manews.app.ui.navigation.Screen
import com.manews.app.ui.theme.MaNewsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as MaNewsApp
        val repository = app.repository

        setContent {
            MaNewsTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()

                    NavHost(
                        navController = navController,
                        startDestination = Screen.Feed.route
                    ) {
                        composable(Screen.Feed.route) {
                            val feedViewModel: FeedViewModel = viewModel(
                                factory = FeedViewModel.Factory(repository)
                            )
                            FeedScreen(
                                viewModel = feedViewModel,
                                onArticleClick = { articleId ->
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
                                factory = ArticleDetailViewModel.Factory(repository, articleId)
                            )
                            ArticleDetailScreen(
                                viewModel = detailViewModel,
                                onBackClick = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable(Screen.About.route) {
                            AboutScreen(
                                onBackClick = {
                                    navController.popBackStack()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
