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
    ReadFailed,
    SaveFailed,
}

internal class FavoriteArticlesViewModel(
    private val favoriteArticleDao: FavoriteArticleDao,
) : ViewModel() {
    // 只记录写入中和写入失败的文章，是否已收藏由 Room 决定。
    private val pendingSaves = MutableStateFlow<Map<Int, FavoriteArticleStatus>>(emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStatus(articleId: Int): Flow<FavoriteArticleStatus> =
        pendingSaves.map { it[articleId] }
            .distinctUntilChanged()
            .flatMapLatest { pending ->
                // 写入结束后重新查询，避免旧的空结果让按钮短暂恢复可点。
                if (pending == FavoriteArticleStatus.Saving) {
                    return@flatMapLatest flowOf(FavoriteArticleStatus.Saving)
                }
                favoriteArticleDao.observeFavorite(articleId)
                    .map { favorite ->
                        if (favorite != null) FavoriteArticleStatus.Saved
                        else pending ?: FavoriteArticleStatus.NotSaved
                    }
                    .catch { error ->
                        if (error !is SQLiteException) throw error
                        Log.e(TAG, "Failed to read favorite article $articleId", error)
                        emit(FavoriteArticleStatus.ReadFailed)
                    }
            }

    fun save(article: Article) {
        viewModelScope.launch {
            val id = article.id
            if (pendingSaves.value[id] == FavoriteArticleStatus.Saving) return@launch
            pendingSaves.update { it + (id to FavoriteArticleStatus.Saving) }
            try {
                favoriteArticleDao.insert(
                    FavoriteArticleEntity(id, article.title, article.author, article.url),
                )
                pendingSaves.update { it - id }
            } catch (error: SQLiteException) {
                Log.e(TAG, "Failed to save favorite article $id", error)
                pendingSaves.update { it + (id to FavoriteArticleStatus.SaveFailed) }
            }
        }
    }

    private companion object {
        const val TAG = "FavoriteArticles"
    }
}
