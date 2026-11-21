package com.glassbook.app.data

data class Bookmark(
    val id: String,
    val positionMs: Long,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)
