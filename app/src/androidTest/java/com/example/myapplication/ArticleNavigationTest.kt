package com.example.myapplication

import android.view.View
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArticleNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun favoriteRoundTripAfterSearchRetryKeepsBothListsAndDetailInSync() {
        val app = compose.activity.application as ArticleTestApplication
        app.articleDatabase.clearAllTables()
        val article = sampleArticles.single { it.title == "Swift 写时复制" }
        val field = compose.onNode(hasSetTextAction())

        // 测试仓库首次搜索 Swift 固定失败。重试后只通过界面增删收藏。
        field.performClick().performTextInput("Swift")
        field.performImeAction()
        waitForText("搜索失败，请重试")
        compose.onNodeWithText("重试").performClick()
        waitForText(article.title)
        compose.onNodeWithText(article.title).performClick()
        waitForEnabled("收藏")
        compose.onNodeWithText("收藏").performClick()
        waitForText("已收藏")
        compose.onNodeWithText("已收藏").assertIsNotEnabled()
        compose.onNodeWithText("返回").performClick()

        // XML 列表必须收到 Compose 详情页写入的那条 Room 记录。
        compose.onNodeWithText("XML 收藏").performClick()
        waitForFavoriteRows(article.id)
        onView(withText(article.title)).perform(click())
        waitForEnabled("取消收藏")
        compose.onNodeWithText("取消收藏").performClick()
        waitForEnabled("收藏")
        pressBack()
        waitForXmlView(R.id.message)
        onView(withId(R.id.message)).check(matches(withText(R.string.favorites_empty)))
        onView(withId(R.id.back)).perform(click())

        compose.onNodeWithText("我的收藏").performClick()
        waitForText("还没有收藏文章")
        compose.onNodeWithText("去浏览文章").performClick()
        field.assertTextContains("Swift")
        compose.onNodeWithText(article.title).performClick()
        waitForEnabled("收藏")
        compose.onNodeWithText("已收藏").assertDoesNotExist()
    }

    @Test
    fun xmlFavoritesOpenTheRightArticleAfterAnInsertionAndRemoval() {
        val database = (compose.activity.application as ArticleTestApplication).articleDatabase
        database.clearAllTables()
        val dao = database.favoriteArticleDao()
        val first = FavoriteArticleEntity(31, "同名收藏", "小周", null)
        val second = FavoriteArticleEntity(85, "同名收藏", "小李", "https://example.com/85")

        compose.onNodeWithText("XML 收藏").performClick()
        waitForXmlView(R.id.message)
        runBlocking { dao.insert(first) }
        waitForFavoriteRows(first.id)
        runBlocking { dao.insert(second) }
        waitForFavoriteRows(first.id, second.id)

        // 页面保持打开，让第二行移动到第一行，再验证点击打开的详情。
        runBlocking { dao.deleteById(first.id) }
        waitForFavoriteRows(second.id)
        onView(withText("小李")).perform(click())
        waitForText("已收藏")
        compose.onNodeWithText("小李").assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(second.url)).assertIsDisplayed()
    }

    @Test
    fun rebindingTheSameHolderClearsThePreviousAuthor() {
        val activity = compose.activity
        compose.runOnIdle {
            val adapter = FavoriteListAdapter { }
            adapter.submitList(listOf(Article(1, "第一篇", "小周"), Article(2, "第二篇")))
            val holder = adapter.onCreateViewHolder(RecyclerView(activity), 0)
            val author = requireNotNull(holder.itemView.findViewById<TextView>(R.id.author))
            adapter.onBindViewHolder(holder, 0)
            assertEquals("小周", author.text.toString())
            adapter.onBindViewHolder(holder, 1)
            assertEquals(activity.getString(R.string.article_unknown_author), author.text.toString())
        }
    }

    @Test
    fun xmlFavoritesSurviveRecreationAndReflectRemovalFromDetails() {
        val database = (compose.activity.application as ArticleTestApplication).articleDatabase
        database.clearAllTables()
        val article = FavoriteArticleEntity(91, "仅在收藏中的文章", null, null)
        runBlocking { database.favoriteArticleDao().insert(article) }

        compose.onNodeWithText("XML 收藏").performClick()
        waitForXmlView(R.id.title)
        val oldList = compose.runOnIdle { compose.activity.findViewById<RecyclerView>(R.id.articles)!! }
        compose.activityRule.scenario.recreate()
        waitForXmlView(R.id.title)
        compose.runOnIdle { assertNull(oldList.adapter) }
        onView(withId(R.id.author)).check(matches(withText(R.string.article_unknown_author)))
        onView(withText(article.title)).perform(click())

        waitForText("已收藏")
        compose.onNodeWithText("取消收藏").performClick()
        waitForEnabled("收藏")
        pressBack()
        waitForXmlView(R.id.message)
        onView(withId(R.id.message)).check(matches(withText(R.string.favorites_empty)))
        onView(withId(R.id.back)).perform(click())
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText("我的收藏").performClick()
        waitForText("还没有收藏文章")
    }

    @Test
    fun xmlFavoritesReleaseTheirViewOnBackAndCanBeOpenedAgain() {
        val database = (compose.activity.application as ArticleTestApplication).articleDatabase
        database.clearAllTables()
        compose.onNodeWithText("XML 收藏").performClick()
        waitForXmlView(R.id.action)
        val fragment = compose.runOnIdle {
            compose.activity.supportFragmentManager.fragments.filterIsInstance<XmlFavoritesFragment>().single()
        }
        pressBack()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.runOnUiThread { fragment.view == null && fragment.viewLifecycleOwnerLiveData.value == null }
        }

        compose.onNodeWithText("XML 收藏").performClick()
        waitForXmlView(R.id.action)
        onView(withId(R.id.action)).perform(click())
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun favoritesOpenOutsideCurrentSearchAndReturnToTheRightListAfterRemoval() {
        val app = compose.activity.application as ArticleTestApplication
        app.articleDatabase.clearAllTables()
        val article = sampleArticles.first()
        waitForText(article.title)
        compose.onNodeWithText(article.title).performClick()
        waitForEnabled("收藏")
        compose.onNodeWithText("收藏").performClick()
        waitForText("已收藏")
        compose.onNodeWithText("返回").performClick()

        val field = compose.onNode(hasSetTextAction())
        field.performClick().performTextInput("协程取消")
        field.performImeAction()
        waitForText("Kotlin 协程取消")
        compose.onNodeWithText(article.title).assertDoesNotExist()
        compose.onNodeWithText("我的收藏").performClick()
        waitForText(article.title)
        compose.onNodeWithText(article.title).performClick()
        compose.activityRule.scenario.recreate()
        waitForText("已收藏")
        compose.onNodeWithText(requireNotNull(article.author)).assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(article.url)).assertIsDisplayed()
        compose.onNodeWithText("打开原文").assertIsEnabled()
        compose.onNodeWithText("取消收藏").performClick()
        waitForEnabled("收藏")
        pressBack()
        waitForText("还没有收藏文章")
        compose.onNodeWithText(article.title).assertDoesNotExist()
        compose.onNodeWithText("返回").performClick()
        field.assertTextContains("协程取消")
        compose.onNodeWithText("Kotlin 协程取消").assertIsDisplayed()
    }

    @Test
    fun missingUrlDisablesOpeningTheOriginalButKeepsCachedDetails() {
        val app = compose.activity.application as ArticleTestApplication
        app.articleDatabase.clearAllTables()
        val article = FavoriteArticleEntity(90, "仅保存在本地的文章", null, null)
        runBlocking { app.articleDatabase.favoriteArticleDao().insert(article) }
        compose.onNodeWithText("我的收藏").performClick()
        waitForText(article.title)
        compose.onNodeWithText(article.title).performClick()
        waitForText("已收藏")
        compose.onNodeWithText("匿名作者").assertIsDisplayed()
        compose.onNodeWithText("暂无链接").assertIsDisplayed()
        compose.onNodeWithText("打开原文").assertIsNotEnabled()
        compose.onNodeWithText("返回").performClick()
        waitForText(article.title)
        pressBack()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun savedArticleStaysSavedWhenOpeningDetailsAgain() {
        val app = compose.activity.application as ArticleTestApplication
        app.articleDatabase.clearAllTables()
        val title = sampleArticles.first().title
        waitForText(title)
        compose.onNodeWithText(title).performClick()

        waitForEnabled("收藏")
        compose.onNodeWithText("收藏").performClick()
        waitForText("已收藏")
        compose.onNodeWithText("已收藏").assertIsNotEnabled()

        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText(title).performClick()
        waitForText("已收藏")
        compose.onNodeWithText("已收藏").assertIsNotEnabled()
    }

    @Test
    fun searchQueryAndResultsSurviveActivityRecreation() {
        val keyword = "协程取消"
        val searchField = compose.onNode(hasSetTextAction())
        searchField.performClick().performTextInput(keyword)
        searchField.performImeAction()
        waitForText("Kotlin 协程取消")
        compose.onNodeWithText("Kotlin 协程取消").assertIsDisplayed()

        val oldActivity = compose.activity
        val oldModel = compose.runOnIdle { ViewModelProvider(oldActivity)[ArticleSearchViewModel::class.java] }
        compose.activityRule.scenario.recreate()

        val newActivity = compose.activity
        assertNotSame(oldActivity, newActivity)
        compose.runOnIdle {
            assertSame(oldModel, ViewModelProvider(newActivity)[ArticleSearchViewModel::class.java])
        }
        searchField.assertTextContains(keyword)
        compose.onNodeWithText("Kotlin 协程取消").assertIsDisplayed()
        compose.onNodeWithText("Swift 写时复制").assertDoesNotExist()
    }

    @Test
    fun retryRunsTheSameQueryAfterSimulatedFailure() {
        val keyword = "Swift"
        val searchField = compose.onNode(hasSetTextAction())
        searchField.performClick().performTextInput(keyword)
        searchField.performImeAction()

        waitForText("搜索失败，请重试")
        compose.onNodeWithText("重试").performClick()

        val resultTitle = "Swift 写时复制"
        waitForText(resultTitle)
        searchField.assertTextContains(keyword)
        compose.onNodeWithText(resultTitle).assertIsDisplayed()
    }

    @Test
    fun bothBackActionsRestoreSearchAndListPosition() {
        val keyword = "o"
        val matches = sampleArticles.filter { it.title.contains(keyword, ignoreCase = true) }
        val article = matches.last()
        val searchField = compose.onNode(hasSetTextAction())
        val articleRow = compose.onNodeWithText(article.title)

        searchField.performClick().performTextInput(keyword)
        searchField.performImeAction()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(matches.lastIndex)
        val articleRowTop = articleRow.getUnclippedBoundsInRoot().top

        articleRow.performClick()
        compose.onNodeWithText("文章详情").assertIsDisplayed()
        compose.onNodeWithText(article.title).assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        searchField.assertTextContains(keyword)
        articleRow.assertIsDisplayed()
        assertEquals(articleRowTop, articleRow.getUnclippedBoundsInRoot().top)

        articleRow.performClick()
        compose.onNodeWithText("文章详情").assertIsDisplayed()
        pressBack()
        searchField.assertTextContains(keyword)
        articleRow.assertIsDisplayed()
        assertEquals(articleRowTop, articleRow.getUnclippedBoundsInRoot().top)
    }

    private fun waitForFavoriteRows(vararg ids: Int) {
        val activity = compose.activity
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.runOnUiThread {
                val list = activity.findViewById<RecyclerView>(R.id.articles)
                val adapter = list?.adapter ?: return@runOnUiThread false
                list.isShown && !list.hasPendingAdapterUpdates() && !list.isAnimating &&
                    adapter.hasStableIds() && adapter.itemCount == ids.size &&
                    ids.indices.all { adapter.getItemId(it) == ids[it].toLong() }
            }
        }
    }

    private fun waitForXmlView(id: Int) {
        val activity = compose.activity
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.runOnUiThread { activity.findViewById<View>(id)?.isShown == true }
        }
    }

    private fun waitForEnabled(text: String) {
        val enabled = hasText(text) and isEnabled()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
