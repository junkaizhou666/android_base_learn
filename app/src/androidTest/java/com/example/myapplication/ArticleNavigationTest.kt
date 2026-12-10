package com.example.myapplication

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArticleNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun searchQueryAndResultsSurviveActivityRecreation() {
        val keyword = "协程取消"
        val searchField = compose.onNode(hasSetTextAction())
        searchField.performClick().performTextInput(keyword)
        searchField.performImeAction()
        waitForText("Kotlin 协程取消")
        compose.onNodeWithText("Kotlin 协程取消").assertIsDisplayed()

        compose.activityRule.scenario.recreate()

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

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
