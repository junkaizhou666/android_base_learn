package com.example.myapplication

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class HackerNewsArticleRepositoryTest {
    @Test
    fun searchSendsKeywordAndMapsStoryResults() {
        val repository = repositoryWithResponse { request ->
            assertEquals("GET", request.method)
            assertEquals("hn.algolia.com", request.url.host)
            assertEquals("/api/v1/search", request.url.encodedPath)
            assertEquals("Kotlin + Compose", request.url.queryParameter("query"))
            assertEquals("story", request.url.queryParameter("tags"))
            response(
                request,
                200,
                """
                {
                    "hits": [
                        {"objectID":"123","title":"Compose","author":"poster","url":"https://example.com/post","points":10},
                        {"objectID":"124","title":"Ask HN"},
                        {"objectID":"bad","title":"Invalid ID"},
                        {"objectID":"125","title":null}
                    ],
                    "page": 0
                }
                """.trimIndent(),
            )
        }

        val articles = runBlocking { repository.search(" Kotlin + Compose ") }

        assertEquals(
            listOf(
                Article(123, "Compose", "poster", "https://example.com/post"),
                Article(124, "Ask HN"),
            ),
            articles,
        )
    }

    @Test
    fun httpErrorAndMalformedResponseAreReportedAsIoErrors() {
        val httpError = repositoryWithResponse { response(it, 503, "Unavailable") }
        val malformed = repositoryWithResponse { response(it, 200, """{"unexpected":true}""") }

        assertThrows(IOException::class.java) { runBlocking { httpError.search("Kotlin") } }
        assertThrows(IOException::class.java) { runBlocking { malformed.search("Kotlin") } }
    }

    private fun repositoryWithResponse(respond: (Request) -> Response): ArticleRepository {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain -> respond(chain.request()) }
            .build()
        return HackerNewsArticleRepository(HackerNewsApi.create(client))
    }

    private fun response(request: Request, status: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("Test response")
            .body(body.toResponseBody())
            .build()
}
