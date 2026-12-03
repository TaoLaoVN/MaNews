package com.manews.app

import android.app.Application
import com.manews.app.data.api.MaNewsApiService
import com.manews.app.data.local.MaNewsDatabase
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.data.translate.OnDeviceTranslator
import com.manews.app.listen.ArticleListener
import com.manews.app.update.AppUpdater

class MaNewsApp : Application() {

    val database: MaNewsDatabase by lazy {
        MaNewsDatabase.getInstance(this)
    }

    val preferences: UserPreferences by lazy {
        UserPreferences(this)
    }

    val apiService: MaNewsApiService by lazy {
        MaNewsApiService.create()
    }

    val repository: NewsRepository by lazy {
        NewsRepository(apiService, database.articleDao(), database.translationDao(), OnDeviceTranslator())
    }

    val listener: ArticleListener by lazy {
        ArticleListener(this, repository, preferences)
    }

    val updater: AppUpdater by lazy {
        AppUpdater(this, preferences)
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.SELF_UPDATE) updater.check(manual = false)
    }
}
