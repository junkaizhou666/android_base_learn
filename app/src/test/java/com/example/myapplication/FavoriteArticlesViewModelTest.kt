package com.example.myapplication

import android.database.sqlite.SQLiteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteArticlesViewModelTest {
    private val dao = FakeFavoriteDao()
    private val article = Article(42, "Kotlin 协程", url = "https://example.com/article")

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun rapidTapsStartOneWriteAndTheSameObserverSeesItFinish() = runTest {
        val viewModel = FavoriteArticlesViewModel(dao)
        val states = mutableListOf<FavoriteArticleStatus>()
        backgroundScope.launch { viewModel.observeStatus(article.id).toList(states) }
        runCurrent()

        viewModel.save(article)
        viewModel.save(article)
        runCurrent()
        assertEquals(1, dao.insertCount)
        assertEquals(FavoriteArticleStatus.Saving, states.last())
        assertEquals(FavoriteArticleStatus.NotSaved, viewModel.observeStatus(99).first())

        dao.allowWrite.complete(Unit)
        runCurrent()
        assertEquals(
            listOf(FavoriteArticleStatus.NotSaved, FavoriteArticleStatus.Saving, FavoriteArticleStatus.Saved),
            states,
        )
        assertEquals(FavoriteArticleEntity(42, article.title, null, article.url), dao.rows.value[42])
        val reopened = FavoriteArticlesViewModel(dao)
        assertEquals(FavoriteArticleStatus.Saved, reopened.observeStatus(article.id).first())
    }

    @Test
    fun failedWriteCanBeRetriedWithoutAffectingOtherArticles() = runTest {
        val viewModel = FavoriteArticlesViewModel(dao)
        dao.allowWrite.complete(Unit)
        dao.writeFails = true
        viewModel.save(article)
        runCurrent()
        assertEquals(FavoriteArticleStatus.SaveFailed, viewModel.observeStatus(article.id).first())
        assertEquals(FavoriteArticleStatus.NotSaved, viewModel.observeStatus(99).first())

        dao.writeFails = false
        viewModel.save(article)
        runCurrent()
        assertEquals(FavoriteArticleStatus.Saved, viewModel.observeStatus(article.id).first())
        assertEquals(2, dao.insertCount)
    }

    @Test
    fun readErrorIsDifferentFromAnEmptyResult() = runTest {
        dao.readFails = true
        val viewModel = FavoriteArticlesViewModel(dao)
        assertEquals(FavoriteArticleStatus.ReadFailed, viewModel.observeStatus(article.id).first())
    }

    private class FakeFavoriteDao : FavoriteArticleDao {
        val rows = MutableStateFlow<Map<Int, FavoriteArticleEntity>>(emptyMap())
        val allowWrite = CompletableDeferred<Unit>()
        var insertCount = 0
        var writeFails = false
        var readFails = false

        override fun observeFavorite(articleId: Int) = rows.map {
            if (readFails) throw SQLiteException()
            it[articleId]
        }

        override suspend fun insert(article: FavoriteArticleEntity): Long {
            insertCount++
            allowWrite.await()
            if (writeFails) throw SQLiteException()
            if (article.id in rows.value) return -1L
            rows.value += article.id to article
            return article.id.toLong()
        }
    }
}
