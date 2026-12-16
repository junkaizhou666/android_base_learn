package com.example.myapplication

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArticleSearchScrollTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sameQueryKeepsItsPositionWhileReloadingButANewQueryStartsAtTheTop() {
        val articles = List(60) { Article(it, "Kotlin 与 Swift 第 ${it + 1} 篇") }
        val query = mutableStateOf("Kotlin")
        val state = mutableStateOf<ArticleSearchUiState>(ArticleSearchUiState.Success(articles))
        val tester = StateRestorationTester(compose)
        tester.setContent {
            ArticleSearchScreen(query.value, state.value, {}, {}, {})
        }

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(32)
        val row = compose.onNodeWithText(articles[32].title)
        val top = row.assertIsDisplayed().getUnclippedBoundsInRoot().top

        // 页面恢复时，Room 可能还没返回结果，列表会暂时离开组合。
        compose.runOnIdle { state.value = ArticleSearchUiState.Loading }
        compose.onNodeWithText("正在搜索…").assertIsDisplayed()
        tester.emulateSavedInstanceStateRestore()
        compose.runOnIdle { state.value = ArticleSearchUiState.Success(articles) }
        assertEquals(top, row.assertIsDisplayed().getUnclippedBoundsInRoot().top)

        compose.runOnIdle { query.value = "Swift" }
        compose.onNodeWithText(articles.first().title).assertIsDisplayed()
    }
}
