package com.example.myapplication

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface ArticleSearchUiState {
    data object Loading : ArticleSearchUiState
    data class Success(val articles: List<Article>) : ArticleSearchUiState
    data object Empty : ArticleSearchUiState
    data object Error : ArticleSearchUiState
}

class ArticleSearchViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ArticleRepository,
) : ViewModel() {
    val query: StateFlow<String> = savedStateHandle.getStateFlow(QUERY_KEY, "")
    private val _uiState = MutableStateFlow<ArticleSearchUiState>(ArticleSearchUiState.Loading)
    val uiState: StateFlow<ArticleSearchUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private val instanceId = System.identityHashCode(this)

    init {
        Log.d("ArticleLifecycle", "ArticleSearchViewModel.init id=$instanceId")
        search(query.value)
    }

    fun onQueryChange(query: String) {
        if (query == this.query.value) return
        savedStateHandle[QUERY_KEY] = query
        search(query, debounceMillis = if (query.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS)
    }

    fun retry() {
        search(query.value)
    }

    private fun search(query: String, debounceMillis: Long = 0L) {
        searchJob?.cancel()
        _uiState.value = ArticleSearchUiState.Loading
        searchJob = viewModelScope.launch {
            delay(debounceMillis)
            try {
                val articles = repository.search(query)
                ensureActive()
                _uiState.value = if (articles.isEmpty()) {
                    ArticleSearchUiState.Empty
                } else {
                    ArticleSearchUiState.Success(articles)
                }
            } catch (_: IOException) {
                ensureActive()
                _uiState.value = ArticleSearchUiState.Error
            }
        }
    }

    override fun onCleared() {
        Log.d("ArticleLifecycle", "ArticleSearchViewModel.onCleared id=$instanceId")
        super.onCleared()
    }

    private companion object {
        const val QUERY_KEY = "articleSearchQuery"
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
