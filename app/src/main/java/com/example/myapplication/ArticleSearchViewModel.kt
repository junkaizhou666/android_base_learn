package com.example.myapplication

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

class ArticleSearchViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    val query: StateFlow<String> = savedStateHandle.getStateFlow(QUERY_KEY, "")
    private val instanceId = System.identityHashCode(this)

    init {
        Log.d("ArticleLifecycle", "ArticleSearchViewModel.init id=$instanceId")
    }

    fun onQueryChange(query: String) {
        savedStateHandle[QUERY_KEY] = query
    }

    override fun onCleared() {
        Log.d("ArticleLifecycle", "ArticleSearchViewModel.onCleared id=$instanceId")
        super.onCleared()
    }

    private companion object {
        const val QUERY_KEY = "articleSearchQuery"
    }
}
