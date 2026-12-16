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

enum class RefreshState { Idle, Refreshing, Failed }

sealed interface ArticleSearchUiState {
    data object Loading : ArticleSearchUiState
    // 空列表也是一次成功的搜索，离线时同样可以恢复关键词和空结果。
    data class Success(
        val articles: List<Article>,
        val refresh: RefreshState = RefreshState.Idle,
    ) : ArticleSearchUiState
    data object Error : ArticleSearchUiState
}

class ArticleSearchViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ArticleRepository,
) : ViewModel() {
    // null 表示尚未从 Room 读到初始词，"" 表示用户清空了搜索框。任务恢复时必须保留这个区别。
    val query: StateFlow<String?> = savedStateHandle.getStateFlow(QUERY_KEY, null)
    private val _uiState = MutableStateFlow<ArticleSearchUiState>(ArticleSearchUiState.Loading)
    val uiState: StateFlow<ArticleSearchUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private val instanceId = System.identityHashCode(this)

    init {
        Log.d("ArticleLifecycle", "ArticleSearchViewModel.init id=$instanceId savedQuery=${query.value != null}")
        search(query.value)
    }

    fun onQueryChange(query: String) {
        if (query == this.query.value) return
        savedStateHandle[QUERY_KEY] = query
        search(query, debounceMillis = if (query.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS)
    }

    fun retry() {
        search(query.value, visible = _uiState.value as? ArticleSearchUiState.Success)
    }

    private fun search(
        requestedQuery: String?,
        debounceMillis: Long = 0L,
        visible: ArticleSearchUiState.Success? = null,
    ) {
        searchJob?.cancel()
        _uiState.value = visible?.copy(refresh = RefreshState.Refreshing) ?: ArticleSearchUiState.Loading
        searchJob = viewModelScope.launch {
            delay(debounceMillis)
            val cached = if (visible == null) repository.lastSearch() else null
            ensureActive()
            val keyword = requestedQuery ?: cached?.query.orEmpty()
            if (requestedQuery == null) {
                // 只写入轻量的输入状态，列表和收藏仍由 Room 持久化。
                savedStateHandle[QUERY_KEY] = keyword
                Log.d("ArticleLifecycle", "Initial search fromRoom=${cached != null}")
            }

            // 只有同一关键词才能沿用旧结果，搜索其他词时不能把旧文章当成新结果。
            val previous = visible ?: cached?.takeIf { it.query == keyword }?.let {
                ArticleSearchUiState.Success(it.articles)
            }
            if (previous != null) {
                if (visible == null) {
                    Log.d("ArticleLifecycle", "Restored search results from Room count=${previous.articles.size}")
                }
                _uiState.value = previous.copy(refresh = RefreshState.Refreshing)
            }
            try {
                val articles = repository.search(keyword)
                ensureActive()
                _uiState.value = ArticleSearchUiState.Success(articles)
            } catch (_: IOException) {
                ensureActive()
                _uiState.value = previous?.copy(refresh = RefreshState.Failed) ?: ArticleSearchUiState.Error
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
