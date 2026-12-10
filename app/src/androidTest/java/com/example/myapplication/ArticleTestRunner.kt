package com.example.myapplication

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

class ArticleTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application {
        return super.newApplication(cl, ArticleTestApplication::class.java.name, context)
    }
}

class ArticleTestApplication : ArticleApplication() {
    override fun createArticleRepository(): ArticleRepository = FakeArticleRepository(sampleArticles)
}
