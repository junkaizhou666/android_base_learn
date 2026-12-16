package com.example.myapplication

import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException

internal class CachingArticleRepository(
    private val remote: ArticleRepository,
    private val cache: SearchCacheDao,
) : ArticleRepository {
    override suspend fun lastSearch(): CachedSearch? = accessCache { cache.read() }

    override suspend fun search(query: String): List<Article> {
        val articles = remote.search(query)
        // 即使旧请求忽略了取消信号，也不能覆盖新关键词的离线数据。
        currentCoroutineContext().ensureActive()
        accessCache { cache.replace(CachedSearch(query, articles)) }
        return articles
    }

    // 缓存损坏或磁盘异常时，在线搜索仍然可用。协程取消和网络错误交给上层处理。
    private suspend fun <T> accessCache(block: suspend () -> T): T? = try {
        block()
    } catch (error: SQLiteException) {
        Log.w("ArticleSearch", "无法访问搜索缓存", error)
        null
    } catch (error: SerializationException) {
        Log.w("ArticleSearch", "搜索缓存格式异常", error)
        null
    }
}
