package com.example.myapplication

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.json.Json

// 只保留最近一次成功的搜索。关键词和整页结果在同一行，替换时不会出现新词配旧列表。
@Entity(tableName = "last_search")
@TypeConverters(ArticleListConverters::class)
data class CachedSearch(
    val query: String,
    val articles: List<Article>,
    @PrimaryKey val slot: Int = 1,
)

internal class ArticleListConverters {
    @TypeConverter
    fun encode(articles: List<Article>): String = Json.encodeToString(articles)

    @TypeConverter
    fun decode(value: String): List<Article> = Json.decodeFromString(value)
}

@Dao
internal interface SearchCacheDao {
    @Query("SELECT * FROM last_search WHERE slot = 1")
    suspend fun read(): CachedSearch?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(search: CachedSearch)
}
