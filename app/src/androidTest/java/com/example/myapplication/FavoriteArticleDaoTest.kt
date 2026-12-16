package com.example.myapplication

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FavoriteArticleDaoTest {
    @Test
    fun duplicateFavoriteKeepsOneRecordAfterDatabaseReopens() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "favorites-test-${UUID.randomUUID()}.db"
        fun openDatabase() = Room.databaseBuilder(context, ArticleDatabase::class.java, databaseName).build()

        val article = FavoriteArticleEntity(42, "Kotlin 协程", null, "https://example.com/article")
        var database = openDatabase()
        try {
            val dao = database.favoriteArticleDao()
            // 保持同一次订阅，验证写入能主动通知正在展示的详情页。
            withTimeout(5_000) {
                val changes = dao.observeFavorite(article.id).produceIn(this)
                try {
                    assertNull(changes.receive())
                    assertEquals(article.id.toLong(), dao.insert(article))
                    assertEquals(article, changes.receive())
                } finally {
                    changes.cancel()
                }
            }
            assertEquals(-1L, dao.insert(article.copy(title = "重复收藏")))
            assertNull(dao.observeFavorite(99).first())

            database.close()
            database = openDatabase()
            val reopened = database.favoriteArticleDao()
            assertEquals(article, reopened.observeFavorite(article.id).first())
            assertEquals(listOf(article), reopened.observeAll().first())

            val other = article.copy(id = 7, url = null)
            withTimeout(5_000) {
                val lists = reopened.observeAll().produceIn(this)
                try {
                    assertEquals(listOf(article), lists.receive())
                    reopened.insert(other)
                    assertEquals(listOf(other, article), lists.receive())
                    reopened.deleteById(article.id)
                    assertEquals(listOf(other), lists.receive())
                    assertNull(reopened.observeFavorite(article.id).first())
                } finally {
                    lists.cancel()
                }
            }
            database.close()
            database = openDatabase()
            assertEquals(listOf(other), database.favoriteArticleDao().observeAll().first())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
