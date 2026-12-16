package com.example.myapplication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteListAdapterTest {
    @Test
    fun sameTitleKeepsTheCorrectIdAndArticleWhenPositionsChange() {
        val first = Article(31, "协程取消", "小周")
        val second = Article(85, "协程取消", "小李")
        val adapter = FavoriteListAdapter()
        adapter.submit(listOf(first, second))

        assertTrue(adapter.hasStableIds())
        assertEquals(31L, adapter.getItemId(0))
        assertEquals(85L, adapter.getItemId(1))
        assertEquals(second, adapter.getItem(1))

        // 删除第一篇后，原来位于第二行的文章成为第一行。
        adapter.submit(listOf(second))
        assertEquals(1, adapter.count)
        assertEquals(85L, adapter.getItemId(0))
        assertEquals(second, adapter.getItem(0))

        adapter.submit(emptyList())
        assertEquals(0, adapter.count)
    }
}
