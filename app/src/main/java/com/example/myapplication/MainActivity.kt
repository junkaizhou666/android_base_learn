package com.example.myapplication

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.myapplication.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val searchViewModel: ArticleSearchViewModel by viewModels {
        viewModelFactory {
            initializer {
                ArticleSearchViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    repository = FakeArticleRepository(sampleArticles),
                )
            }
        }
    }
    private val instanceId = System.identityHashCode(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("ArticleLifecycle", "MainActivity.onCreate id=$instanceId")
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                ArticleNavigation(articles = sampleArticles, searchViewModel = searchViewModel)
            }
        }
    }

    override fun onDestroy() {
        Log.d(
            "ArticleLifecycle",
            "MainActivity.onDestroy id=$instanceId changingConfigurations=$isChangingConfigurations",
        )
        super.onDestroy()
    }
}
