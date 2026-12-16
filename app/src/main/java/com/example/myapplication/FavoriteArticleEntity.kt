package com.example.myapplication

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_articles")
internal data class FavoriteArticleEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val author: String?,
    val url: String?,
)
