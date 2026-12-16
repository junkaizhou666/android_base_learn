package com.example.myapplication

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [FavoriteArticleEntity::class, CachedSearch::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class ArticleDatabase : RoomDatabase() {
    abstract fun favoriteArticleDao(): FavoriteArticleDao
    abstract fun searchCacheDao(): SearchCacheDao
}
