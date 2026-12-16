package com.example.myapplication

import android.os.Bundle
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.core.os.bundleOf
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

private sealed interface ArticleRoute
private data object ArticleListRoute : ArticleRoute
private enum class FavoritesRoute(@get:StringRes val titleRes: Int) : ArticleRoute {
    Compose(R.string.favorites_title),
    Xml(R.string.xml_favorites_title),
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArticleNavigation(
    searchViewModel: ArticleSearchViewModel,
    favoritesViewModel: FavoriteArticlesViewModel,
) {
    // 保存打开时的文章，详情恢复时可以直接显示，无需等待列表重新加载。
    var selectedArticle by rememberSaveable(stateSaver = selectedArticleSaver) {
        mutableStateOf<Article?>(null)
    }
    var favoritesRoute by rememberSaveable { mutableStateOf<FavoritesRoute?>(null) }
    val backStack = listOfNotNull(
        ArticleListRoute,
        favoritesRoute,
        selectedArticle?.let { ArticleDetailRoute(it.id) },
    )
    val onBack = {
        if (selectedArticle != null) selectedArticle = null else favoritesRoute = null
    }
    // 从点击的行取快照，收藏文章可能不在当前搜索结果中。
    val openArticle = { article: Article ->
        Log.d("ArticleClick", "articleId=${article.id}")
        selectedArticle = article
    }

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        entryProvider = entryProvider {
            entry<ArticleListRoute> {
                val query by searchViewModel.query.collectAsStateWithLifecycle()
                val searchUiState by searchViewModel.uiState.collectAsStateWithLifecycle()
                val focusManager = LocalFocusManager.current
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.article_list_title)) },
                            actions = {
                                FavoritesRoute.entries.forEach { route ->
                                    TextButton(
                                        onClick = {
                                            focusManager.clearFocus()
                                            favoritesRoute = route
                                        },
                                    ) {
                                        Text(stringResource(route.titleRes))
                                    }
                                }
                            },
                        )
                    },
                ) { innerPadding ->
                    ArticleSearchScreen(
                        query = query.orEmpty(),
                        uiState = searchUiState,
                        onQueryChange = searchViewModel::onQueryChange,
                        onRetry = searchViewModel::retry,
                        onArticleClick = openArticle,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding(),
                    )
                }
            }
            entry<FavoritesRoute> { route ->
                when (route) {
                    FavoritesRoute.Compose -> {
                        val favorites by favoritesViewModel.favorites.collectAsStateWithLifecycle(
                            initialValue = FavoriteListState.Loading,
                        )
                        FavoriteArticlesScreen(
                            state = favorites,
                            onArticleClick = openArticle,
                            onRetry = favoritesViewModel::retryRead,
                            onBack = onBack,
                        )
                    }
                    FavoritesRoute.Xml -> AndroidFragment<XmlFavoritesFragment>(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    ) { fragment ->
                        fragment.onArticleClick = openArticle
                        fragment.onBack = onBack
                    }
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
                    onRemoveFavorite = favoritesViewModel::remove,
                    onRetryRead = favoritesViewModel::retryRead,
                    onBack = onBack,
                )
            }
        },
    )
}
