package com.example.myapplication

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface FavoriteArticleDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(article: FavoriteArticleEntity): Long

    @Query("SELECT * FROM favorite_articles WHERE id = :articleId")
    fun observeFavorite(articleId: Int): Flow<FavoriteArticleEntity?>
}
