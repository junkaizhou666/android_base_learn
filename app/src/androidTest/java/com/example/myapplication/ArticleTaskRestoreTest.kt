package com.example.myapplication

import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.enableSavedStateHandles
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ArticleTaskRestoreTest {
    @Test
    fun savedTaskAndFreshLaunchUseDifferentQueriesWithTheSameOfflineDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "restore-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, ArticleDatabase::class.java, name).build()
        val offline = object : ArticleRepository {
            override suspend fun search(query: String): List<Article> = throw IOException("离线")
        }
        val cached = CachedSearch("Kotlin", listOf(Article(7, "Kotlin 协程")))
        val favorite = FavoriteArticleEntity(42, "已收藏的另一篇文章", "小周", null)
        var db = open()
        try {
            withTimeout(10_000) {
                db.searchCacheDao().replace(cached)
                db.favoriteArticleDao().insert(favorite)
                val saved = withContext(Dispatchers.Main) {
                    SearchOwner().use { owner ->
                        val model = owner.search(CachingArticleRepository(offline, db.searchCacheDao()))
                        model.uiState.first { it is ArticleSearchUiState.Success }
                        model.onQueryChange("Swift")
                        owner.save()
                    }
                }

                // 销毁旧的 ViewModelStore 并重开数据库，避免靠内存里的对象通过测试。
                db.close()
                db = open()
                val repository = CachingArticleRepository(offline, db.searchCacheDao())
                withContext(Dispatchers.Main) {
                    SearchOwner(saved).use { owner ->
                        val restored = owner.search(repository)
                        assertEquals("Swift", restored.query.value)
                        val result = restored.uiState.first { it != ArticleSearchUiState.Loading }
                        assertEquals(ArticleSearchUiState.Error, result)
                        assertEquals(listOf(favorite), db.favoriteArticleDao().observeAll().first())
                    }
                    SearchOwner().use { owner ->
                        val fresh = owner.search(repository)
                        val result = fresh.uiState.first {
                            it is ArticleSearchUiState.Success && it.refresh == RefreshState.Failed
                        }
                        assertEquals("Kotlin", fresh.query.value)
                        assertEquals(ArticleSearchUiState.Success(cached.articles, RefreshState.Failed), result)
                        assertEquals(listOf(favorite), db.favoriteArticleDao().observeAll().first())
                    }
                }
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    // 在测试进程内重建 AndroidX 保存状态的宿主。真实进程回收另用设备验证。
    private class SearchOwner(saved: Bundle? = null) : SavedStateRegistryOwner, ViewModelStoreOwner, AutoCloseable {
        override val lifecycle = LifecycleRegistry(this)
        override val viewModelStore = ViewModelStore()
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = controller.savedStateRegistry

        init {
            controller.performAttach()
            enableSavedStateHandles()
            controller.performRestore(saved)
            lifecycle.currentState = Lifecycle.State.CREATED
        }

        fun search(repository: ArticleRepository): ArticleSearchViewModel {
            val extras = MutableCreationExtras().apply {
                this[SAVED_STATE_REGISTRY_OWNER_KEY] = this@SearchOwner
                this[VIEW_MODEL_STORE_OWNER_KEY] = this@SearchOwner
            }
            val factory = viewModelFactory {
                initializer { ArticleSearchViewModel(createSavedStateHandle(), repository) }
            }
            return ViewModelProvider.create(this, factory, extras)[ArticleSearchViewModel::class]
        }

        fun save(): Bundle {
            val parcel = Parcel.obtain()
            return try {
                parcel.writeBundle(Bundle().also { controller.performSave(it) })
                parcel.setDataPosition(0)
                requireNotNull(parcel.readBundle(javaClass.classLoader))
            } finally {
                parcel.recycle()
            }
        }

        override fun close() {
            lifecycle.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }
}
