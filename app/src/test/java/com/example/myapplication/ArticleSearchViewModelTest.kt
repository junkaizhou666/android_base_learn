package com.example.myapplication

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ArticleSearchViewModelTest {
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun fakeSearchYieldsToTheMainDispatcherBeforeReturningResults() = runTest {
        val articles = listOf(Article(1, "Kotlin 协程"))
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), FakeArticleRepository(articles))

        // 只执行当前时刻的任务。delay 会让出线程，Thread.sleep 会阻塞到搜索结束。
        runCurrent()
        assertEquals(ArticleSearchUiState.Loading, viewModel.uiState.value)

        advanceUntilIdle()
        assertEquals(ArticleSearchUiState.Success(articles), viewModel.uiState.value)
    }

    @Test
    fun retryAfterFailureImmediatelySearchesTheSameKeyword() = runTest {
        val swiftArticles = listOf(Article(1, "Swift 写时复制"))
        var swiftAttempts = 0
        val repository = RecordingRepository { query ->
            when (query) {
                "" -> emptyList()
                "Swift" -> {
                    swiftAttempts++
                    if (swiftAttempts == 1) throw IOException("模拟网络异常")
                    swiftArticles
                }
                else -> error("收到意外的关键词 $query")
            }
        }
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), repository)
        runCurrent()

        viewModel.onQueryChange("Swift")
        advanceUntilIdle()
        assertEquals(ArticleSearchUiState.Error, viewModel.uiState.value)

        viewModel.retry()
        assertEquals(ArticleSearchUiState.Loading, viewModel.uiState.value)
        runCurrent()

        assertEquals(listOf("", "Swift", "Swift"), repository.queries)
        assertEquals(ArticleSearchUiState.Success(swiftArticles), viewModel.uiState.value)
    }

    @Test
    fun coldStartShowsCacheDuringRefreshAndKeepsItUntilRetrySucceeds() = runTest {
        val old = listOf(Article(4, "Swift 写时复制", "Alice", "https://example.com/4"))
        val fresh = listOf(Article(8, "Swift 并发"))
        val cache = MemoryCache()
        val online = RecordingRepository { if (it == "Swift") old else emptyList() }
        val first = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(online, cache))
        first.onQueryChange("Swift")
        advanceUntilIdle()
        assertEquals(CachedSearch("Swift", old), cache.value)

        var offline = true
        val remote = RecordingRepository {
            delay(500)
            if (offline) throw IOException("离线")
            fresh
        }
        val reopened = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(remote, cache))
        runCurrent()
        val refreshing = ArticleSearchUiState.Success(old, RefreshState.Refreshing)
        assertEquals("Swift", reopened.query.value)
        assertEquals(refreshing, reopened.uiState.value)
        advanceUntilIdle()
        assertEquals(ArticleSearchUiState.Success(old, RefreshState.Failed), reopened.uiState.value)
        assertEquals(CachedSearch("Swift", old), cache.value)

        offline = false
        reopened.retry()
        assertEquals(refreshing, reopened.uiState.value)
        advanceUntilIdle()
        assertEquals(listOf("Swift", "Swift"), remote.queries)
        assertEquals(ArticleSearchUiState.Success(fresh), reopened.uiState.value)
        assertEquals(CachedSearch("Swift", fresh), cache.value)
    }

    @Test
    fun savingBeforeTheFirstCacheReadDoesNotTurnAnUnresolvedQueryIntoAnExplicitClear() = runTest {
        val old = listOf(Article(7, "Kotlin 协程"))
        val cache = MemoryCache(CachedSearch("Kotlin", old))
        val offline = RecordingRepository { throw IOException("离线") }
        val repository = CachingArticleRepository(offline, cache)
        val handle = SavedStateHandle()
        val original = ArticleSearchViewModel(handle, repository)

        // 调度器还没有执行第一次读取。此时保存任务，不能把输入框的占位空串当成用户输入。
        val restored = ArticleSearchViewModel(saveAndStop(original, handle), repository)
        advanceUntilIdle()

        assertEquals("Kotlin", restored.query.value)
        assertEquals(listOf("Kotlin"), offline.queries)
        assertEquals(ArticleSearchUiState.Success(old, RefreshState.Failed), restored.uiState.value)
    }

    @Test
    fun restoredTaskKeepsPendingInputButANewTaskUsesTheLastSuccessfulSearch() = runTest {
        val articles = listOf(Article(42, "Kotlin 协程"))
        val cache = MemoryCache(CachedSearch("Kotlin", articles))
        val offline = RecordingRepository { throw IOException("离线") }
        val repository = CachingArticleRepository(offline, cache)
        val handle = SavedStateHandle()
        val original = ArticleSearchViewModel(handle, repository)
        runCurrent()
        original.onQueryChange("Swift")

        // 新词还在 300 ms 防抖期，任务里应已保存输入，Room 仍只有上次成功的结果。
        val snapshot = saveAndStop(original, handle)
        assertEquals(setOf("articleSearchQuery"), snapshot.keys())
        val restored = ArticleSearchViewModel(snapshot, repository)
        runCurrent()
        assertEquals("Swift", restored.query.value)
        assertEquals("Swift", offline.queries.last())
        assertEquals(ArticleSearchUiState.Error, restored.uiState.value)

        val fresh = ArticleSearchViewModel(SavedStateHandle(), repository)
        advanceUntilIdle()
        assertEquals(listOf("Kotlin", "Swift", "Kotlin"), offline.queries)
        assertEquals("Kotlin", fresh.query.value)
        assertEquals(ArticleSearchUiState.Success(articles, RefreshState.Failed), fresh.uiState.value)
        assertEquals(CachedSearch("Kotlin", articles), cache.value)
    }

    @Test
    fun clearingTheInputSurvivesRestorationEvenBeforeTheEmptySearchCompletes() = runTest {
        val cache = MemoryCache(CachedSearch("Kotlin", listOf(Article(7, "Kotlin 协程"))))
        val offline = RecordingRepository { throw IOException("离线") }
        val repository = CachingArticleRepository(offline, cache)
        val handle = SavedStateHandle()
        val original = ArticleSearchViewModel(handle, repository)
        runCurrent()
        original.onQueryChange("")
        val restored = ArticleSearchViewModel(saveAndStop(original, handle), repository)
        advanceUntilIdle()

        assertEquals("", restored.query.value)
        assertEquals(listOf("Kotlin", ""), offline.queries)
        assertEquals(ArticleSearchUiState.Error, restored.uiState.value)
    }

    @Test
    fun restoredEmptyQueryTakesPriorityAndOnlyMatchingQueriesShowCachedResults() = runTest {
        val old = listOf(Article(4, "Swift 写时复制"))
        val cache = MemoryCache(CachedSearch("Swift", old))
        val remote = RecordingRepository { throw IOException("离线") }
        val cleared = SavedStateHandle(mapOf("articleSearchQuery" to ""))
        val viewModel = ArticleSearchViewModel(cleared, CachingArticleRepository(remote, cache))
        runCurrent()
        assertEquals("", viewModel.query.value)
        assertEquals(ArticleSearchUiState.Error, viewModel.uiState.value)

        viewModel.onQueryChange("Swift")
        advanceUntilIdle()
        assertEquals(ArticleSearchUiState.Success(old, RefreshState.Failed), viewModel.uiState.value)
        viewModel.onQueryChange("Kotlin")
        advanceUntilIdle()
        assertEquals(ArticleSearchUiState.Error, viewModel.uiState.value)
        assertEquals(listOf("", "Swift", "Kotlin"), remote.queries)
        assertEquals(CachedSearch("Swift", old), cache.value)
    }

    @Test
    fun typingDuringSlowCacheReadDoesNotRestoreTheOldQuery() = runTest {
        val cache = object : SearchCacheDao {
            override suspend fun read(): CachedSearch {
                withContext(NonCancellable) { delay(500) }
                return CachedSearch("Swift", listOf(Article(1, "Swift")))
            }

            override suspend fun replace(search: CachedSearch) = Unit
        }
        val remote = RecordingRepository { emptyList() }
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(remote, cache))
        runCurrent()
        viewModel.onQueryChange("Kotlin")
        advanceUntilIdle()
        assertEquals("Kotlin", viewModel.query.value)
        assertEquals(listOf("Kotlin"), remote.queries)
    }

    @Test
    fun emptyResponseReplacesPreviousResultsAndRestoresOffline() = runTest {
        val cache = MemoryCache(CachedSearch("Swift", listOf(Article(1, "Swift"))))
        val remote = RecordingRepository { emptyList() }
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(remote, cache))
        runCurrent()
        assertEquals(ArticleSearchUiState.Success(emptyList()), viewModel.uiState.value)
        assertEquals(CachedSearch("Swift", emptyList()), cache.value)
        val offline = RecordingRepository { throw IOException() }
        val reopened = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(offline, cache))
        runCurrent()
        assertEquals("Swift", reopened.query.value)
        assertEquals(ArticleSearchUiState.Success(emptyList(), RefreshState.Failed), reopened.uiState.value)
    }

    @Test
    fun cacheFailuresDoNotBlockOnlineResultsOrManualRefresh() = runTest {
        val cache = object : SearchCacheDao {
            override suspend fun read() = CachedSearch("", ArticleListConverters().decode("invalid"))
            override suspend fun replace(search: CachedSearch): Unit = throw SQLiteException()
        }
        val articles = listOf(Article(3, "Android"))
        var offline = false
        val remote = RecordingRepository {
            if (offline) throw IOException()
            articles
        }
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(remote, cache))
        runCurrent()
        assertEquals(ArticleSearchUiState.Success(articles), viewModel.uiState.value)
        offline = true
        viewModel.retry()
        runCurrent()
        assertEquals(ArticleSearchUiState.Success(articles, RefreshState.Failed), viewModel.uiState.value)
    }

    @Test
    fun cachePreservesOrderMissingFieldsAndSpecialCharacters() {
        val articles = listOf(
            Article(8, "Swift \"并发\"\n入门", "作者", "https://example.com/8"),
            Article(2, "Kotlin"),
        )
        val converter = ArticleListConverters()
        assertEquals(articles, converter.decode(converter.encode(articles)))
    }

    @Test
    fun lateResultFromCancelledSearchDoesNotOverwriteNewResults() = runTest {
        val kotlinArticles = listOf(Article(2, "Kotlin 协程"))
        var oldRequestReturnedAfterCancellation = false
        val repository = RecordingRepository { query ->
            when (query) {
                "" -> emptyList()
                "Swift" -> {
                    // 模拟旧请求收到取消信号后，仍然晚于新请求返回数据。
                    withContext(NonCancellable) { delay(1_000) }
                    oldRequestReturnedAfterCancellation = !currentCoroutineContext().isActive
                    listOf(Article(1, "Swift 写时复制"))
                }
                "Kotlin" -> kotlinArticles
                else -> error("收到意外的关键词 $query")
            }
        }
        val cache = MemoryCache()
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), CachingArticleRepository(repository, cache))
        runCurrent()

        viewModel.onQueryChange("Swift")
        advanceTimeBy(299)
        runCurrent()
        assertEquals(listOf(""), repository.queries)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("", "Swift"), repository.queries)

        viewModel.onQueryChange("Kotlin")
        advanceTimeBy(300)
        runCurrent()
        val expected = ArticleSearchUiState.Success(kotlinArticles)
        assertEquals(listOf("", "Swift", "Kotlin"), repository.queries)
        assertEquals(expected, viewModel.uiState.value)

        advanceUntilIdle()
        assertTrue(oldRequestReturnedAfterCancellation)
        assertEquals(expected, viewModel.uiState.value)
        assertEquals(CachedSearch("Kotlin", kotlinArticles), cache.value)
    }

    // 只复制可恢复的字段，取消原实例的在途请求。真实 Bundle 往返由设备测试覆盖。
    private fun saveAndStop(model: ArticleSearchViewModel, handle: SavedStateHandle): SavedStateHandle {
        val snapshot = handle.keys().associateWith { handle.get<Any?>(it) }
        model.viewModelScope.cancel()
        return SavedStateHandle(snapshot)
    }

    private class MemoryCache(var value: CachedSearch? = null) : SearchCacheDao {
        override suspend fun read(): CachedSearch? = value
        override suspend fun replace(search: CachedSearch) {
            value = search
        }
    }

    private class RecordingRepository(
        private val respond: suspend (String) -> List<Article>,
    ) : ArticleRepository {
        val queries = mutableListOf<String>()

        override suspend fun search(query: String): List<Article> {
            queries += query
            return respond(query)
        }
    }
}
