package com.glassbook.app.data

data class Bookmark(
    val id: String,
    val positionMs: Long,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** When its name was last changed (1.5), so the latest one wins on every phone. */
    val editedAt: Long = 0L
)
