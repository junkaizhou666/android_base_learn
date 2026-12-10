package com.example.myapplication

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException

internal interface HackerNewsApi {
    @GET("api/v1/search")
    suspend fun search(
        @Query("query") query: String,
        @Query("tags") tags: String,
    ): Response<HackerNewsSearchResponse>

    companion object {
        fun create(client: OkHttpClient = OkHttpClient()): HackerNewsApi {
            val json = Json { ignoreUnknownKeys = true }
            return Retrofit.Builder()
                .baseUrl("https://hn.algolia.com/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(HackerNewsApi::class.java)
        }
    }
}

@Serializable
internal data class HackerNewsSearchResponse(val hits: List<HackerNewsHit>)

@Serializable
internal data class HackerNewsHit(
    @SerialName("objectID") val objectId: String? = null,
    val title: String? = null,
    val author: String? = null,
    val url: String? = null,
)

internal class HackerNewsArticleRepository(private val api: HackerNewsApi) : ArticleRepository {
    override suspend fun search(query: String): List<Article> {
        val response = try {
            api.search(query.trim(), tags = "story")
        } catch (error: SerializationException) {
            throw IOException("Hacker News 搜索响应格式有误", error)
        }

        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw IOException("Hacker News 搜索失败，HTTP ${response.code()}")
        }
        val body = response.body() ?: throw IOException("Hacker News 搜索响应缺少正文")
        return body.hits.mapNotNull { hit ->
            val id = hit.objectId?.toIntOrNull() ?: return@mapNotNull null
            val title = hit.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Article(id = id, title = title, author = hit.author, url = hit.url)
        }
    }
}
