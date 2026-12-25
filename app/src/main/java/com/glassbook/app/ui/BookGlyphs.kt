package com.glassbook.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.ui.graphics.vector.ImageVector

/** The symbols only a book player has, from the same set as the rest ([MaterialGlyphs]). */
object BookGlyphs {
    /** The chapters: a list of them. */
    val Chapters: ImageVector get() = MaterialGlyphs.named("Chapters") ?: Icons.AutoMirrored.Filled.List

    /** The daily goal. */
    val Goal: ImageVector get() = MaterialGlyphs.named("Goal") ?: Icons.Filled.TrackChanges
}
