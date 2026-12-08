package com.example.myapplication

data class Article(
    val id: Int,
    val title: String,
    val author: String? = null,
    val url: String? = null,
)
