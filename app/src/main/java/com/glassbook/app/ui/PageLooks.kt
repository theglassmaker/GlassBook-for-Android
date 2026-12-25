package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.glassbook.app.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.glassbook.app.ui.seaglass.clearGlass
import com.glassbook.app.ui.seaglass.drawSeaWash

/**
 * A book's page in each look. Sea Glass: paper (or the tide), not the blurred
 * cover. The cover's color stays, as glass: a wash of it at the top of the
 * page, a pool under the cover, and the accent in its ink. Material Glass:
 * the page is the color the cover ends in, and what sits on it is the cover's
 * accent (BookGlass). Every part of the page reads [colors], so they're
 * swapped here once; in Original they're the cover's own.
 */
class SeaPage(
    val glass: com.glassbook.app.ui.seaglass.Pigment?,
    val wash: com.glassbook.app.ui.seaglass.SeaWash?,
    val colors: ArtworkColors
)

@Composable
fun rememberSeaPage(cover: ArtworkColors): SeaPage {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    if (tokens == null) {
        val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones ?: return SeaPage(null, null, cover)
        return SeaPage(
            null, null,
            cover.copy(
                background = glass.surface,
                wash = glass.wash,
                elevated = glass.cardHigh,
                accent = glass.primary,
                content = glass.onSurface,
                contentVariant = glass.onSurfaceVariant,
                divider = glass.outline,
                card = glass.card
            )
        )
    }
    val glass = com.glassbook.app.ui.seaglass.animatePigment(
        remember(cover.accent, tokens.dark) { com.glassbook.app.ui.seaglass.seaPigment(cover.accent, tokens.dark) }
    )
    val wash = com.glassbook.app.ui.seaglass.seaWash(cover, glass, tokens)
    return SeaPage(
        glass = glass,
        wash = wash,
        colors = cover.copy(
            background = wash.ground,
            wash = wash.ground,
            elevated = com.glassbook.app.ui.seaglass.quietFill(tokens),
            accent = if (tokens.dark) glass.edge else glass.ink,
            content = tokens.ink,
            contentVariant = tokens.muted,
            divider = tokens.hairline,
            // Paper with a little of the book's color in it.
            card = androidx.compose.ui.graphics.lerp(tokens.card, glass.body, if (tokens.dark) 0.16f else 0.18f),
            coverBackground = null
        )
    )
}

/** Sea Glass: the cover's colors washed across the page around [center]. Nothing in the other looks. */
@Composable
fun Modifier.seaPageWash(page: SeaPage, center: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Offset): Modifier {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val wash = page.wash
    if (tokens == null || wash == null) return this
    return this.drawBehind {
        drawSeaWash(wash, tokens.dark, center(), maxOf(size.width * 0.85f, 440.dp.toPx()))
    }
}

/**
 * A round button floating at the top of a page (back, the menu): a pebble of
 * clear glass in Sea Glass, real glass over the page in Material Glass ([pageGlass],
 * from rememberPageBackdrop), and a dark disc on the cover's blur otherwise.
 */
@Composable
fun PageButton(
    icon: ImageVector,
    description: String,
    page: SeaPage,
    pageGlass: com.glassbook.app.ui.liquid.LiquidBackdrop?,
    glassDark: Boolean,
    modifier: Modifier = Modifier,
    seed: Int = 51,
    onClick: () -> Unit
) {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    when {
        tokens != null -> com.glassbook.app.ui.seaglass.GlassButton(
            onClick = onClick,
            pigment = tokens.clearGlass(page.glass),
            dark = tokens.dark,
            seed = seed,
            modifier = modifier.size(44.dp)
        ) {
            Icon(icon, contentDescription = description, tint = tokens.ink, modifier = Modifier.size(22.dp))
        }
        pageGlass != null -> com.glassbook.app.ui.liquid.LiquidGlassButton(
            backdrop = pageGlass,
            icon = icon,
            description = description,
            dark = glassDark,
            modifier = modifier,
            onClick = onClick
        )
        else -> Box(
            modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}
