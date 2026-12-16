package com.example.myapplication

import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.os.bundleOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

private sealed interface ArticleRoute
private data object ArticleListRoute : ArticleRoute
private data class ArticleDetailRoute(val articleId: Int) : ArticleRoute

private val selectedArticleSaver = Saver<Article?, Any>(
    save = { article ->
        article?.let {
            bundleOf("id" to it.id, "title" to it.title, "author" to it.author, "url" to it.url)
        }
    },
    restore = { saved ->
        val fields = saved as? Bundle
        fields?.getString("title")?.let { title ->
            Article(fields.getInt("id"), title, fields.getString("author"), fields.getString("url"))
        }
    },
)

@Composable
internal fun ArticleNavigation(
    searchViewModel: ArticleSearchViewModel,
    favoritesViewModel: FavoriteArticlesViewModel,
) {
    // 保存打开时的文章，详情恢复时可以直接显示，无需等待列表重新加载。
    var selectedArticle by rememberSaveable(stateSaver = selectedArticleSaver) {
        mutableStateOf<Article?>(null)
    }
    val backStack = listOfNotNull(ArticleListRoute, selectedArticle?.let { ArticleDetailRoute(it.id) })
    val onBack = { selectedArticle = null }

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        entryProvider = entryProvider {
            entry<ArticleListRoute> {
                val query by searchViewModel.query.collectAsStateWithLifecycle()
                val searchUiState by searchViewModel.uiState.collectAsStateWithLifecycle()
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ArticleSearchScreen(
                        query = query,
                        uiState = searchUiState,
                        onQueryChange = searchViewModel::onQueryChange,
                        onRetry = searchViewModel::retry,
                        onArticleClick = { articleId ->
                            Log.d("ArticleClick", "articleId=$articleId")
                            val articles = (searchUiState as? ArticleSearchUiState.Success)?.articles
                            selectedArticle = articles?.firstOrNull { it.id == articleId }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding(),
                    )
                }
            }
            entry<ArticleDetailRoute> { route ->
                val article = remember(route.articleId) {
                    selectedArticle?.takeIf { it.id == route.articleId }
                }
                val favoriteStatusFlow = remember(favoritesViewModel, route.articleId) {
                    favoritesViewModel.observeStatus(route.articleId)
                }
                val favoriteStatus by favoriteStatusFlow.collectAsStateWithLifecycle(
                    initialValue = FavoriteArticleStatus.Loading,
                )
                ArticleDetailScreen(
                    article = article,
                    favoriteStatus = favoriteStatus,
                    onSaveFavorite = favoritesViewModel::save,
                    onBack = onBack,
                )
            }
        },
    )
}
