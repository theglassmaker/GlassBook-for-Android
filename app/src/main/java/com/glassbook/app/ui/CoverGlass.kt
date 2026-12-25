package com.glassbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

/**
 * Material Glass on a book's page is the book's: the same tones the player
 * takes from a cover, so the bar buttons, pills and cards belong to the page
 * they're on rather than to whatever is playing.
 */
@Composable
internal fun BookGlass(artUrl: String?, content: @Composable () -> Unit) {
    val look = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (look == null || artUrl.isNullOrBlank()) {
        content()
        return
    }
    val cover = rememberArtworkColors(artUrl).first
    val own = remember(look.dark, cover.meshAccent, cover.foot) {
        com.glassbook.app.ui.liquid.coverTokens(look.dark, cover.meshAccent, cover.foot)
    }
    CompositionLocalProvider(com.glassbook.app.ui.liquid.LocalLiquid provides own, content = content)
}

/**
 * The player in Material Glass is its cover's all through, whatever the rest
 * of the app is colored by: its buttons, its menu, the pages in its panel and
 * the sheets it opens. (With Dynamic Color off they were the app's own color
 * inside a player that wasn't.)
 */
@Composable
internal fun PlayerGlass(artUrl: String?, content: @Composable () -> Unit) {
    val look = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (look == null) {
        content()
        return
    }
    val cover = rememberArtworkColors(artUrl).first
    val own = remember(look.dark, cover.meshAccent, cover.foot) {
        com.glassbook.app.ui.liquid.coverTokens(look.dark, cover.meshAccent, cover.foot, player = true)
    }
    CompositionLocalProvider(com.glassbook.app.ui.liquid.LocalLiquid provides own) {
        FeltTheme(
            colorScheme = remember(own) { com.glassbook.app.ui.liquid.liquidScheme(own) },
            content = content
        )
    }
}
