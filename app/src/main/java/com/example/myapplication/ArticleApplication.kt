package com.example.myapplication

import android.app.Application

open class ArticleApplication : Application() {
    private val hackerNewsApi by lazy { HackerNewsApi.create() }

    open fun createArticleRepository(): ArticleRepository = HackerNewsArticleRepository(hackerNewsApi)
}
