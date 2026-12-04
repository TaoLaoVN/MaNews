package com.manews.app

import android.app.Application
import android.os.SystemClock
import com.manews.app.data.api.MaNewsApiService
import com.manews.app.data.local.MaNewsDatabase
import com.manews.app.data.local.UserPreferences
import com.manews.app.data.repository.NewsRepository
import com.manews.app.data.translate.OnDeviceTranslator
import com.manews.app.listen.ArticleListener
import com.manews.app.update.AppUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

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

    private val _openedAt = MutableStateFlow(System.currentTimeMillis())

    /**
     * Changes each time the app counts as "opened": a new process, or a return after more than [REOPEN_AFTER_MS]
     * in the background. The feed then goes back to the newest articles.
     */
    val openedAt: StateFlow<Long> = _openedAt.asStateFlow()

    private var backgroundedAt: Long? = null

    fun onBackgrounded() {
        backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onForegrounded() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        if (SystemClock.elapsedRealtime() - since >= REOPEN_AFTER_MS) _openedAt.value = System.currentTimeMillis()
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.SELF_UPDATE) updater.check(manual = false)
    }

    private companion object {
        /** Shorter trips away (a link, a notification) keep the reading position. */
        val REOPEN_AFTER_MS = TimeUnit.MINUTES.toMillis(5)
    }
}
