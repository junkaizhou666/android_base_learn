package com.example.myapplication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArticleDetailScreen(
    article: Article?,
    favoriteStatus: FavoriteArticleStatus,
    onSaveFavorite: (Article) -> Unit,
    onRemoveFavorite: (Int) -> Unit,
    onRetryRead: () -> Unit,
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
                FavoriteActions(
                    status = favoriteStatus,
                    onSave = { onSaveFavorite(article) },
                    onRemove = { onRemoveFavorite(article.id) },
                    onRetryRead = onRetryRead,
                )
                val context = LocalContext.current
                val url = remember(article.url) { articleWebUrl(article.url) }
                Text(
                    text = url?.toString() ?: stringResource(R.string.article_no_link),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { url?.let { openOriginalArticle(context, it) } },
                    enabled = url != null,
                ) {
                    Text(stringResource(R.string.article_open_original))
                }
            }
        }
    }
}

@Composable
private fun FavoriteActions(
    status: FavoriteArticleStatus,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onRetryRead: () -> Unit,
) {
    val saved = status == FavoriteArticleStatus.Saved || status == FavoriteArticleStatus.Removing ||
        status == FavoriteArticleStatus.RemoveFailed
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onSave,
            enabled = status == FavoriteArticleStatus.NotSaved || status == FavoriteArticleStatus.SaveFailed,
        ) {
            val label = when {
                saved -> R.string.article_favorite_saved
                status == FavoriteArticleStatus.Saving -> R.string.article_favorite_saving
                else -> R.string.article_save_favorite
            }
            Text(stringResource(label))
        }
        if (saved) {
            TextButton(onClick = onRemove, enabled = !status.isWriting) {
                val label = if (status.isWriting) {
                    R.string.article_favorite_removing
                } else {
                    R.string.article_remove_favorite
                }
                Text(stringResource(label))
            }
        } else if (status == FavoriteArticleStatus.ReadFailed) {
            TextButton(onClick = onRetryRead) { Text(stringResource(R.string.retry_action)) }
        }
    }
    val errorMessage = when (status) {
        FavoriteArticleStatus.ReadFailed -> R.string.article_favorite_read_failed
        FavoriteArticleStatus.SaveFailed -> R.string.article_favorite_save_failed
        FavoriteArticleStatus.RemoveFailed -> R.string.article_favorite_remove_failed
        else -> null
    }
    if (errorMessage != null) {
        Text(stringResource(errorMessage), color = MaterialTheme.colorScheme.error)
    }
}
