package com.example.myapplication

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.runner.AndroidJUnitRunner

class ArticleTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application {
        return super.newApplication(cl, ArticleTestApplication::class.java.name, context)
    }
}

class ArticleTestApplication : ArticleApplication() {
    // UI 测试使用独立的内存库，避免写入用户收藏。
    internal override val articleDatabase by lazy {
        Room.inMemoryDatabaseBuilder(this, ArticleDatabase::class.java).build()
    }

    override fun createArticleRepository(): ArticleRepository = FakeArticleRepository(sampleArticles)
}
