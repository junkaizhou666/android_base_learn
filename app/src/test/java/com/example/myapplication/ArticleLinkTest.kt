package com.example.myapplication

import android.content.ActivityNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticleLinkTest {
    @Test
    fun offlineTapDoesNotLaunchAndAnotherTapAfterReconnectSucceeds() {
        var launches = 0
        assertEquals(R.string.article_offline, tryOpenArticle(online = false) { launches++ })
        assertEquals(0, launches)
        assertNull(tryOpenArticle(online = true) { launches++ })
        assertEquals(1, launches)
    }

    @Test
    fun missingBrowserAndBlockedLaunchReturnAnErrorMessage() {
        assertEquals(R.string.article_no_browser, tryOpenArticle(true) { throw ActivityNotFoundException() })
        assertEquals(R.string.article_open_failed, tryOpenArticle(true) { throw SecurityException() })
    }

    @Test
    fun acceptsWebLinksAndPreservesQueryAndFragment() {
        val url = "https://example.com/post?id=7&lang=zh#part2"
        assertEquals(url, articleWebUrl("  $url  ")?.toString())
        assertEquals("http://example.com/", articleWebUrl("HTTP://example.com")?.toString())
    }

    @Test
    fun missingMalformedAndNonWebLinksAreNotOpened() {
        listOf(
            null, "", "  ", "https://", "https:///post", "https://bad host/post", "example.com",
            "intent://post", "file:///data/article", "javascript:alert(1)", "https://user:pass@example.com/",
        ).forEach { url -> assertNull(url, articleWebUrl(url)) }
    }
}
