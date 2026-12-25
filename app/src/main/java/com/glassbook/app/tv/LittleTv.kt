package com.glassbook.app.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.Look
import com.glassbook.app.data.Settings
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.LibraryItem
import com.glassbook.app.ui.LocalStill
import com.glassbook.app.ui.TourCover
import com.glassbook.app.ui.artworkGround
import com.glassbook.app.ui.chromeBar
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.liquid.LocalLiquid
import com.glassbook.app.ui.liquid.pagePiece
import com.glassbook.app.ui.scenery.LocalScenery
import com.glassbook.app.ui.scenery.Wish
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.seaglass.sea
import com.glassbook.app.ui.theme.LookTheme
import com.glassbook.app.ui.tourBooks
import com.glassbook.app.ui.tr

/*
 * The TV's Library as a little TV, for Settings to show each look by. The
 * phone's are made the same way (LittlePhone.kt), and for the same reason:
 * they're the app's own rail, cards and tiles at a sixth of the size, so they
 * can't fall behind it.
 */

/** What's in the little TVs: Library as it is now. */
@Immutable
internal class TvLittleLibrary(
    val items: List<LibraryItem>,
    val count: Int,
    val collectionCover: (String) -> String,
    /** What's in the player. */
    val book: Book?,
    val progress: Float
)

/** How wide the TV in it is. */
private const val WIDE = 960f

/** [look], with what it has behind its pages. It's there once [ready]: three at once would hold up the page they're on. */
@Composable
internal fun LittleTv(look: Look, settings: Settings, library: TvLittleLibrary, ready: Boolean, modifier: Modifier = Modifier) {
    val on by settings.look.collectAsStateWithLifecycle()
    val current by settings.background.collectAsStateWithLifecycle()
    val sky by settings.weatherSky.collectAsStateWithLifecycle()
    val real by settings.weatherReal.collectAsStateWithLifecycle()
    val coloring by settings.weatherColoring.collectAsStateWithLifecycle()
    val background = if (look == on) current else remember(look, on, current) { settings.backgroundOf(look) }
    val outside by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glassbook.app.GlassBookApp).weather.sky.collectAsStateWithLifecycle()
    val wish = remember(background, sky, outside, real) { tvWish(background, sky ?: outside, real) }
    val art = library.book?.coverPath.orEmpty()
    val shown = remember { Animatable(0f) }
    LaunchedEffect(ready) { if (ready) shown.animateTo(1f, tween(220)) }
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        CompositionLocalProvider(
            LocalDensity provides Density(constraints.maxWidth / WIDE, 1f),
            LocalTvShown provides true,
            LocalStill provides true,
            LocalTvBackdropMoving provides false,
            LocalScenery provides null
        ) {
            LookTheme(dark = true, showAccent = null, look = look) {
                ProvideTv {
                    val colors = tvColorsOver(rememberTvColors(art), wish, coloring)
                    TvCoverTones(colors) {
                        Box(Modifier.fillMaxSize().background(remember(colors) { artworkGround(colors) })) {
                            if (ready) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) { LittleTvScreen(library, colors, art, wish) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LittleTvScreen(library: TvLittleLibrary, colors: ArtworkColors, art: String, wish: Wish?) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        if (wish != null) {
            val picture = if (size == IntSize.Zero) null else rememberTvScene(wish, size)
            if (picture != null) Canvas(Modifier.fillMaxSize()) {
                drawImage(picture, dstSize = IntSize(this.size.width.toInt() + 1, this.size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
            }
        } else if (art.isNotBlank()) TvCoverBackdrop(url = art, colors = colors, even = true)
        LittleTvLibrary(library, colors)
        LittleTvRail(library, colors, art, pictured = wish != null)
    }
}

/** The rail at rest, on Library. */
@Composable
private fun LittleTvRail(library: TvLittleLibrary, colors: ArtworkColors, art: String, pictured: Boolean) {
    val bar = LocalLiquid.current?.flipped
    val sea = LocalSea.current
    val accent = colors.chromeButton
    val tones = tvRailTones(accent)
    val ground = if (sea != null) tvPanelColor(colors) else colors.chromeBar
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .width(TvSpacing.railCollapsed - 24.dp)
                .then(
                    if (bar != null) Modifier.pagePiece(if (pictured) bar.container else bar.container.copy(alpha = 0.60f), 34.dp).clip(RoundedCornerShape(34.dp))
                    else Modifier.clip(RoundedCornerShape(32.dp)).background(ground.copy(alpha = 0.96f))
                )
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            library.book?.let { book ->
                TvRailNowPlaying(
                    artworkUrl = art, title = book.title, chapter = "", isPlaying = false,
                    progress = { library.progress }, open = { 0f }, accent = accent, glass = tones, onClick = {}
                )
                Box(
                    Modifier
                        .padding(horizontal = 22.dp, vertical = 4.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(bar?.onContainer?.copy(alpha = 0.16f) ?: Color.White.copy(alpha = 0.10f))
                )
            }
            TvTab.entries.forEach {
                if (it != TvTab.PLAYING) TvRailItem(it.label, it.icon, selected = it == TvTab.LIBRARY, open = { 0f }, accent = accent, glass = tones, onClick = {})
            }
        }
    }
}

/** Library: as many books as there's room for. */
@Composable
private fun LittleTvLibrary(library: TvLittleLibrary, colors: ArtworkColors) = Column(
    Modifier
        .fillMaxSize()
        .padding(start = TvSpacing.railCollapsed)
        .wrapContentHeight(Alignment.Top, unbounded = true)
        .padding(top = TvSpacing.overscanV)
) {
    // Nothing in it yet: the welcome tour's books.
    val made = if (library.items.isEmpty()) tourBooks() else emptyList()
    Box(Modifier.padding(start = TvSpacing.overscanH)) {
        TvHeading(tr("Library"), tr("{0} books", if (made.isEmpty()) library.count else made.size), colors)
    }
    val count = minOf(TV_COLUMNS * 2, if (made.isEmpty()) library.items.size else made.size)
    (0 until count).chunked(TV_COLUMNS).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = TvTileMargin), horizontalArrangement = Arrangement.spacedBy(TvTileGap)) {
            row.forEach { i ->
                Box(Modifier.weight(1f)) {
                    when (val item = library.items.getOrNull(i)) {
                        null -> Column(Modifier.padding(TvTilePad)) {
                            TourCover(made[i].art, Modifier.fillMaxWidth().aspectRatio(1f), corner = TvCoverCorner)
                            Spacer(Modifier.height(10.dp))
                            TvTileWords(made[i].name, made[i].author, colors)
                        }
                        is LibraryItem.Single -> TvBookTile(item.book, colors, onClick = {})
                        is LibraryItem.Collection -> TvCollectionTile(item.name, item.books, colors, cover = library.collectionCover(item.name), onClick = {})
                    }
                }
            }
            repeat(TV_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
