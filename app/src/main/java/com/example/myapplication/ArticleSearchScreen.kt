package com.example.myapplication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
fun ArticleSearchScreen(
    query: String,
    uiState: ArticleSearchUiState,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onArticleClick: (Article) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isSearchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val finishInput = { focusManager.clearFocus() }
    // 加载中列表会暂时离开组合。把位置留在页面上，换关键词时才重置。
    val listState = key(query) { rememberLazyListState() }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.search_article_title)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { finishInput() }),
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = { onQueryChange("") }) {
                            Text(stringResource(R.string.clear_article_search))
                        }
                    }
                    if (isSearchFocused) {
                        TextButton(onClick = finishInput) {
                            Text(stringResource(R.string.finish_article_search_input))
                        }
                    } else if (uiState is ArticleSearchUiState.Success && uiState.refresh == RefreshState.Idle) {
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.refresh_article_search))
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .onFocusChanged { isSearchFocused = it.isFocused },
        )

        if (uiState is ArticleSearchUiState.Success) {
            when (uiState.refresh) {
                RefreshState.Idle -> Unit
                RefreshState.Refreshing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                RefreshState.Failed -> Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.article_refresh_error),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.retry_action))
                    }
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when (uiState) {
                ArticleSearchUiState.Loading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.article_search_loading))
                    }
                }
                is ArticleSearchUiState.Success -> {
                    if (uiState.articles.isEmpty()) {
                        Text(stringResource(R.string.no_matching_articles))
                    } else {
                        ArticleList(
                            articles = uiState.articles,
                            listState = listState,
                            onArticleClick = { article ->
                                finishInput()
                                onArticleClick(article)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                ArticleSearchUiState.Error -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.article_search_error))
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.retry_action))
                        }
                    }
                }
            }
        }
    }
}
