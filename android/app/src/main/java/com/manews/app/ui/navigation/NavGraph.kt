package com.manews.app.ui.navigation

sealed class Screen(val route: String) {
    data object Feed : Screen("feed")
    data object ArticleDetail : Screen("article/{articleId}") {
        fun createRoute(articleId: String): String = "article/$articleId"
    }
    data object Saved : Screen("saved")
    data object About : Screen("about")
    data object Web : Screen("web?url={url}") {
        fun createRoute(url: String): String = "web?url=${android.net.Uri.encode(url)}"
    }
}
