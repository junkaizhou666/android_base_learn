package com.example.myapplication

import androidx.recyclerview.widget.DiffUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteListAdapterTest {
    private val first = Article(31, "协程取消", "小周")
    private val second = Article(85, "协程取消", "小李")
    private val diff = FavoriteListAdapter.DIFF

    @Test
    fun changesToTheSameArticleUpdateContentWithoutReplacingTheRow() {
        assertTrue(diff.areContentsTheSame(first, first.copy()))
        for (updated in listOf(
            first.copy(title = "新标题"),
            first.copy(author = null),
            first.copy(url = "https://example.com/article"),
        )) {
            assertTrue(diff.areItemsTheSame(first, updated))
            assertFalse(diff.areContentsTheSame(first, updated))
        }
    }

    @Test
    fun insertingAndRemovingASameTitleArticlePreservesTheOtherArticle() {
        assertFalse(diff.areItemsTheSame(first, first.copy(id = second.id)))
        val both = listOf(first, second)
        val inserted = changes(listOf(second), both)
        assertEquals(DiffUtil.DiffResult.NO_POSITION, inserted.convertNewPositionToOld(0))
        assertEquals(1, inserted.convertOldPositionToNew(0))

        val removed = changes(both, listOf(second))
        assertEquals(DiffUtil.DiffResult.NO_POSITION, removed.convertOldPositionToNew(0))
        assertEquals(0, removed.convertOldPositionToNew(1))
    }

    @Test
    fun reorderedArticlesKeepTheirIdsAndClearingRemovesEveryRow() {
        val before = listOf(first, second)
        val moved = changes(before, before.reversed())
        assertEquals(1, moved.convertOldPositionToNew(0))
        assertEquals(0, moved.convertOldPositionToNew(1))

        val cleared = changes(before, emptyList())
        before.indices.forEach { position ->
            assertEquals(DiffUtil.DiffResult.NO_POSITION, cleared.convertOldPositionToNew(position))
        }
    }

    // 直接用生产代码的比较规则运行 DiffUtil，无需设备或主线程消息循环。
    private fun changes(old: List<Article>, new: List<Article>) =
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(oldPosition: Int, newPosition: Int) =
                diff.areItemsTheSame(old[oldPosition], new[newPosition])

            override fun areContentsTheSame(oldPosition: Int, newPosition: Int) =
                diff.areContentsTheSame(old[oldPosition], new[newPosition])
        })
}
