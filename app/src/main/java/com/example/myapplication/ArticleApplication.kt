package com.example.myapplication

import android.app.Application
import androidx.room.Room

open class ArticleApplication : Application() {
    private val hackerNewsApi by lazy { HackerNewsApi.create() }
    internal open val articleDatabase by lazy {
        Room.databaseBuilder(this, ArticleDatabase::class.java, "articles.db").build()
    }

    open fun createArticleRepository(): ArticleRepository = CachingArticleRepository(
        remote = HackerNewsArticleRepository(hackerNewsApi),
        cache = articleDatabase.searchCacheDao(),
    )
}
