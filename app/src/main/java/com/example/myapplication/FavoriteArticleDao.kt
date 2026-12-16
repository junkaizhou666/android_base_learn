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

    @Query("DELETE FROM favorite_articles WHERE id = :articleId")
    suspend fun deleteById(articleId: Int)

    @Query("SELECT * FROM favorite_articles ORDER BY title COLLATE NOCASE, id")
    fun observeAll(): Flow<List<FavoriteArticleEntity>>

    @Query("SELECT * FROM favorite_articles WHERE id = :articleId")
    fun observeFavorite(articleId: Int): Flow<FavoriteArticleEntity?>
}
