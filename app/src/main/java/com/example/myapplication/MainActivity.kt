package com.example.myapplication

import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.myapplication.ui.theme.MyApplicationTheme

class MainActivity : FragmentActivity() {
    private val searchViewModel: ArticleSearchViewModel by viewModels {
        viewModelFactory {
            initializer {
                ArticleSearchViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    repository = (application as ArticleApplication).createArticleRepository(),
                )
            }
        }
    }
    internal val favoritesViewModel: FavoriteArticlesViewModel by viewModels {
        viewModelFactory {
            initializer {
                val database = (application as ArticleApplication).articleDatabase
                FavoriteArticlesViewModel(database.favoriteArticleDao())
            }
        }
    }
    private val instanceId = System.identityHashCode(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trace("onCreate hasSavedState=${savedInstanceState != null}")
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                ArticleNavigation(
                    searchViewModel = searchViewModel,
                    favoritesViewModel = favoritesViewModel,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        trace("onStart")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        trace("onSaveInstanceState")
    }

    override fun onStop() {
        super.onStop()
        trace("onStop")
    }

    override fun onDestroy() {
        trace("onDestroy changingConfigurations=$isChangingConfigurations")
        super.onDestroy()
    }

    // 旋转时对比 Activity 和 ViewModel 实例，进程重建时同时对比 PID。日志不打印搜索内容。
    private fun trace(event: String) {
        Log.d(
            "ArticleLifecycle",
            "MainActivity.$event pid=${Process.myPid()} activity=$instanceId " +
                "viewModel=${System.identityHashCode(searchViewModel)}",
        )
    }
}
