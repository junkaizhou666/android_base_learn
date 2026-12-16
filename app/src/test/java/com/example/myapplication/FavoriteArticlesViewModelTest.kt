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
    fun simultaneousSavesAreDeduplicatedPerArticleInsteadOfBlockingTheWholeList() = runTest {
        val viewModel = FavoriteArticlesViewModel(dao)
        val other = article.copy(id = 85, author = "小李", url = null)

        viewModel.save(article)
        viewModel.save(other)
        viewModel.save(article)
        runCurrent()

        assertEquals(2, dao.insertCount)
        assertEquals(FavoriteArticleStatus.Saving, viewModel.observeStatus(article.id).first())
        assertEquals(FavoriteArticleStatus.Saving, viewModel.observeStatus(other.id).first())
        assertEquals(FavoriteListState.Content(emptyList()), viewModel.favorites.first())

        dao.allowWrite.complete(Unit)
        runCurrent()
        assertEquals(FavoriteListState.Content(listOf(article, other)), viewModel.favorites.first())
        assertEquals(FavoriteArticleStatus.Saved, viewModel.observeStatus(article.id).first())
        assertEquals(FavoriteArticleStatus.Saved, viewModel.observeStatus(other.id).first())
    }

    @Test
    fun removingAndResavingUsesTheUpdatedArticleEvenAfterTheViewModelIsRecreated() = runTest {
        val first = FavoriteArticlesViewModel(dao)
        dao.allowWrite.complete(Unit)
        dao.allowDelete.complete(Unit)
        first.save(article)
        runCurrent()
        first.remove(article.id)
        runCurrent()
        assertEquals(FavoriteListState.Content(emptyList()), first.favorites.first())

        val updated = article.copy(title = "Kotlin 协程（修订版）", author = "小周", url = null)
        val reopened = FavoriteArticlesViewModel(dao)
        assertEquals(FavoriteArticleStatus.NotSaved, reopened.observeStatus(article.id).first())
        reopened.save(updated)
        runCurrent()
        assertEquals(FavoriteListState.Content(listOf(updated)), reopened.favorites.first())
        assertEquals(FavoriteArticleStatus.Saved, first.observeStatus(article.id).first())
        assertEquals(2, dao.insertCount)
        assertEquals(1, dao.deleteCount)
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
    fun collectionAndDetailFollowTheSameRowsDuringSaveAndRemove() = runTest {
        val viewModel = FavoriteArticlesViewModel(dao)
        val lists = mutableListOf<FavoriteListState>()
        val statuses = mutableListOf<FavoriteArticleStatus>()
        backgroundScope.launch { viewModel.favorites.toList(lists) }
        backgroundScope.launch { viewModel.observeStatus(article.id).toList(statuses) }
        runCurrent()
        assertEquals(FavoriteListState.Content(emptyList()), lists.last())

        dao.allowWrite.complete(Unit)
        viewModel.save(article)
        runCurrent()
        assertEquals(FavoriteListState.Content(listOf(article)), lists.last())
        assertEquals(FavoriteArticleStatus.Saved, statuses.last())

        viewModel.remove(article.id)
        viewModel.remove(article.id)
        viewModel.save(article)
        runCurrent()
        assertEquals(1, dao.deleteCount)
        assertEquals(1, dao.insertCount)
        assertEquals(FavoriteArticleStatus.Removing, statuses.last())
        assertEquals(FavoriteListState.Content(listOf(article)), lists.last())

        dao.allowDelete.complete(Unit)
        runCurrent()
        assertEquals(FavoriteArticleStatus.NotSaved, statuses.last())
        assertEquals(FavoriteListState.Content(emptyList()), lists.last())
        assertEquals(FavoriteListState.Content(emptyList()), FavoriteArticlesViewModel(dao).favorites.first())
    }

    @Test
    fun failedRemovalKeepsFavoriteAndRetryOnlyRemovesTheSelectedId() = runTest {
        val viewModel = FavoriteArticlesViewModel(dao)
        val other = article.copy(id = 99, author = "小周", url = null)
        dao.allowWrite.complete(Unit)
        dao.allowDelete.complete(Unit)
        viewModel.save(article)
        viewModel.save(other)
        runCurrent()

        dao.writeFails = true
        viewModel.remove(article.id)
        runCurrent()
        assertEquals(FavoriteArticleStatus.RemoveFailed, viewModel.observeStatus(article.id).first())
        assertEquals(FavoriteListState.Content(listOf(article, other)), viewModel.favorites.first())
        assertEquals(FavoriteArticleStatus.Saved, viewModel.observeStatus(other.id).first())

        dao.writeFails = false
        viewModel.remove(article.id)
        runCurrent()
        assertEquals(2, dao.deleteCount)
        assertEquals(FavoriteArticleStatus.NotSaved, viewModel.observeStatus(article.id).first())
        assertEquals(FavoriteListState.Content(listOf(other)), viewModel.favorites.first())
    }

    @Test
    fun readErrorIsDifferentFromAnEmptyResultAndRetryResubscribes() = runTest {
        dao.readFails = true
        val viewModel = FavoriteArticlesViewModel(dao)
        val lists = mutableListOf<FavoriteListState>()
        val statuses = mutableListOf<FavoriteArticleStatus>()
        backgroundScope.launch { viewModel.favorites.toList(lists) }
        backgroundScope.launch { viewModel.observeStatus(article.id).toList(statuses) }
        runCurrent()
        assertEquals(FavoriteArticleStatus.ReadFailed, statuses.last())
        assertEquals(FavoriteListState.ReadFailed, lists.last())

        dao.readFails = false
        viewModel.retryRead()
        runCurrent()
        assertEquals(FavoriteArticleStatus.NotSaved, statuses.last())
        assertEquals(FavoriteListState.Content(emptyList()), lists.last())
    }

    private class FakeFavoriteDao : FavoriteArticleDao {
        val rows = MutableStateFlow<Map<Int, FavoriteArticleEntity>>(emptyMap())
        val allowWrite = CompletableDeferred<Unit>()
        val allowDelete = CompletableDeferred<Unit>()
        var insertCount = 0
        var deleteCount = 0
        var writeFails = false
        var readFails = false

        override fun observeAll() = rows.map {
            if (readFails) throw SQLiteException()
            it.values.toList()
        }

        override suspend fun deleteById(articleId: Int) {
            deleteCount++
            allowDelete.await()
            if (writeFails) throw SQLiteException()
            rows.value -= articleId
        }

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
