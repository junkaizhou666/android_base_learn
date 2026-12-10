package com.example.myapplication

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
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
        val viewModel = ArticleSearchViewModel(SavedStateHandle(), repository)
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
