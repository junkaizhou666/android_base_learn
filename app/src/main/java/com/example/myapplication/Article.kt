package com.example.myapplication

import kotlinx.serialization.Serializable

@Serializable
data class Article(
    val id: Int,
    val title: String,
    val author: String? = null,
    val url: String? = null,
)
