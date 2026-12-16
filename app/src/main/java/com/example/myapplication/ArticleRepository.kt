package com.example.myapplication

import kotlinx.coroutines.delay
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

interface ArticleRepository {
    suspend fun lastSearch(): CachedSearch? = null

    suspend fun search(query: String): List<Article>
}

class FakeArticleRepository(private val articles: List<Article>) : ArticleRepository {
    private val simulatedFailurePending = AtomicBoolean(true)

    override suspend fun search(query: String): List<Article> {
        delay(500)
        val keyword = query.trim()
        // 只让演示关键词的第一次请求失败，重试继续使用正常的标题匹配。
        if (keyword == "Swift" && simulatedFailurePending.compareAndSet(true, false)) {
            throw IOException("模拟搜索请求失败")
        }
        return articles.filter { it.title.contains(keyword, ignoreCase = true) }
    }
}
