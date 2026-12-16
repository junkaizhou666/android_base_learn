package com.example.myapplication

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [FavoriteArticleEntity::class], version = 1)
internal abstract class ArticleDatabase : RoomDatabase() {
    abstract fun favoriteArticleDao(): FavoriteArticleDao
}
