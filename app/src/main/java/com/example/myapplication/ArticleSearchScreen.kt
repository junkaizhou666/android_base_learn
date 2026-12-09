package com.example.myapplication

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
    articles: List<Article>,
    onArticleClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val finishInput = { focusManager.clearFocus() }
    val keyword = query.trim()
    val filteredArticles = articles.filter { it.title.contains(keyword, ignoreCase = true) }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_article_title)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { finishInput() }),
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = { query = "" }) {
                            Text(stringResource(R.string.clear_article_search))
                        }
                    }
                    if (isSearchFocused) {
                        TextButton(onClick = finishInput) {
                            Text(stringResource(R.string.finish_article_search_input))
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .onFocusChanged { isSearchFocused = it.isFocused },
        )

        if (filteredArticles.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.no_matching_articles))
            }
        } else {
            ArticleList(
                articles = filteredArticles,
                onArticleClick = { articleId ->
                    finishInput()
                    onArticleClick(articleId)
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}
