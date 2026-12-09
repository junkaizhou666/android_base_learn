package com.example.myapplication

import android.util.Log
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

private sealed interface ArticleRoute
private data object ArticleListRoute : ArticleRoute
private data class ArticleDetailRoute(val articleId: Int) : ArticleRoute

@Composable
fun ArticleNavigation(articles: List<Article>, searchViewModel: ArticleSearchViewModel) {
    // 列表始终在栈底，保存选中的 ID 就能重建这两个页面的返回栈。
    var selectedArticleId by rememberSaveable { mutableStateOf<Int?>(null) }
    val backStack = listOfNotNull(ArticleListRoute, selectedArticleId?.let(::ArticleDetailRoute))
    val onBack = { selectedArticleId = null }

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
                            selectedArticleId = articleId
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
                ArticleDetailScreen(
                    article = articles.firstOrNull { it.id == route.articleId },
                    onBack = onBack,
                )
            }
        },
    )
}
