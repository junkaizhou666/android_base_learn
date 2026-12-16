package com.example.myapplication

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArticleLinkIntentTest {
    @Test
    fun createsBrowsableViewIntentWithoutPinningABrowser() {
        val url = "https://example.com/post?id=12#comments"
        val intent = articleViewIntent(requireNotNull(articleWebUrl(url)))

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertEquals(url, intent.dataString)
        assertNull(intent.component)
        assertNull(intent.`package`)
    }
}
