package com.example.myapplication

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class FavoriteArticleStatus {
    Loading,
    NotSaved,
    Saving,
    Saved,
    Removing,
    ReadFailed,
    SaveFailed,
    RemoveFailed;

    val isWriting: Boolean get() = this == Saving || this == Removing
}

internal sealed interface FavoriteListState {
    data object Loading : FavoriteListState
    data class Content(val articles: List<Article>) : FavoriteListState
    data object ReadFailed : FavoriteListState
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class FavoriteArticlesViewModel(
    private val favoriteArticleDao: FavoriteArticleDao,
) : ViewModel() {
    // 只保留操作中的状态和错误。列表及单篇文章是否已收藏都由 Room 决定。
    private val pendingWrites = MutableStateFlow<Map<Int, FavoriteArticleStatus>>(emptyMap())
    private val readAttempt = MutableStateFlow(0)

    val favorites: Flow<FavoriteListState> = favoriteArticleDao.observeAll()
        .map { rows ->
            FavoriteListState.Content(rows.map { Article(it.id, it.title, it.author, it.url) })
        }
        .withReadRetry(FavoriteListState.ReadFailed)

    fun observeStatus(articleId: Int): Flow<FavoriteArticleStatus> =
        pendingWrites.map { it[articleId] }
            .distinctUntilChanged()
            .flatMapLatest { pending ->
                // 操作结束后重新查询，避免用旧状态恢复按钮。
                if (pending != null && pending.isWriting) {
                    return@flatMapLatest flowOf(pending)
                }
                favoriteArticleDao.observeFavorite(articleId).map { favorite ->
                    when {
                        favorite != null && pending == FavoriteArticleStatus.RemoveFailed -> pending
                        favorite != null -> FavoriteArticleStatus.Saved
                        pending == FavoriteArticleStatus.SaveFailed -> pending
                        else -> FavoriteArticleStatus.NotSaved
                    }
                }
            }
            .withReadRetry(FavoriteArticleStatus.ReadFailed)

    fun retryRead() {
        readAttempt.update { it + 1 }
    }

    private fun <T> Flow<T>.withReadRetry(failed: T): Flow<T> =
        readAttempt.flatMapLatest {
            this@withReadRetry.catch { error ->
                if (error !is SQLiteException) throw error
                Log.e(TAG, "Failed to read favorites", error)
                emit(failed)
            }
        }

    fun save(article: Article) {
        write(article.id, FavoriteArticleStatus.Saving, FavoriteArticleStatus.SaveFailed) {
            favoriteArticleDao.insert(FavoriteArticleEntity(article.id, article.title, article.author, article.url))
        }
    }

    fun remove(articleId: Int) {
        write(articleId, FavoriteArticleStatus.Removing, FavoriteArticleStatus.RemoveFailed) {
            favoriteArticleDao.deleteById(articleId)
        }
    }

    private fun write(
        id: Int,
        inProgress: FavoriteArticleStatus,
        failed: FavoriteArticleStatus,
        action: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            if (pendingWrites.value[id]?.isWriting == true) return@launch
            pendingWrites.update { it + (id to inProgress) }
            try {
                action()
                pendingWrites.update { it - id }
            } catch (error: SQLiteException) {
                Log.e(TAG, "Failed to update favorite article $id", error)
                pendingWrites.update { it + (id to failed) }
            }
        }
    }

    private companion object {
        const val TAG = "FavoriteArticles"
    }
}
