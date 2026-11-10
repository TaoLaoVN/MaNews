package com.manews.app.ui.navigation

sealed class Screen(val route: String) {
    data object Feed : Screen("feed")
    data object ArticleDetail : Screen("article/{articleId}") {
        fun createRoute(articleId: String): String = "article/$articleId"
    }
    data object About : Screen("about")
}
