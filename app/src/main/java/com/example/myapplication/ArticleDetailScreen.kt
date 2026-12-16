package com.example.myapplication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArticleDetailScreen(
    article: Article?,
    favoriteStatus: FavoriteArticleStatus,
    onSaveFavorite: (Article) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.article_detail_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.article_detail_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (article == null) {
                Text(stringResource(R.string.article_not_found))
            } else {
                Text(article.title, style = MaterialTheme.typography.headlineSmall)
                Text(article.author ?: stringResource(R.string.article_unknown_author))
                Text(article.url ?: stringResource(R.string.article_no_link))
                Button(
                    onClick = { onSaveFavorite(article) },
                    enabled = favoriteStatus == FavoriteArticleStatus.NotSaved ||
                        favoriteStatus == FavoriteArticleStatus.SaveFailed,
                ) {
                    val label = when (favoriteStatus) {
                        FavoriteArticleStatus.Saving -> R.string.article_favorite_saving
                        FavoriteArticleStatus.Saved -> R.string.article_favorite_saved
                        else -> R.string.article_save_favorite
                    }
                    Text(stringResource(label))
                }
                val errorMessage = when (favoriteStatus) {
                    FavoriteArticleStatus.ReadFailed -> R.string.article_favorite_read_failed
                    FavoriteArticleStatus.SaveFailed -> R.string.article_favorite_save_failed
                    else -> null
                }
                if (errorMessage != null) {
                    Text(stringResource(errorMessage), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
