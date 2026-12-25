package com.glassbook.app.ui

import java.util.Date
import androidx.compose.foundation.layout.widthIn
import com.glassbook.app.data.Book
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.ListenStats
import com.glassbook.app.data.StatsSpan
import com.glassbook.app.ui.liquid.LocalLiquid
import com.glassbook.app.ui.liquid.fillOf
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.scenery.hasPicture
import com.glassbook.app.ui.scenery.rememberCalm
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.seaglass.chromePill
import com.glassbook.app.ui.seaglass.rememberPigment
import dev.chrisbanes.haze.hazeSource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Listen Now > History. A page, opened out of its button: what you've
 * listened to as tubes that fill up (Listening.kt), the books behind it, and
 * every book you've played, most recent first, under the day you last
 * listened. Pick a day and all three are about that day: the books are the
 * ones you heard then, with how long. Finished books stay here after they
 * leave Continue listening.
 *
 * With no picture behind the pages, Material Glass and Sea Glass light the top
 * of it in the colors of what was played most, and picking a day changes the
 * light.
 */
@Composable
internal fun HistoryPage(
    books: List<Book>,
    stats: ListenStats,
    /** Something is playing now, so today is still filling. */
    isPlaying: Boolean,
    /** Whether this page is what's in front, and not the player over it: the back gesture is its own then, and it moves. */
    front: Boolean,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpen: (Book) -> Unit,
    onPlay: (Book) -> Unit
) {
    val haptics = rememberHaptics()
    val nowPlaying = LocalNowPlaying.current
    val byId = remember(books) { books.associateBy { it.id } }
    val rows = remember(books) { books.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt } }

    // ---- which days
    val days by stats.days.collectAsStateWithLifecycle()
    val counted = remember(days) { days.values.any { it.listenedMs > 0 } }
    var span by rememberSaveable { mutableStateOf(StatsSpan.WEEK) }
    var shift by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val period = remember(span, shift, days) { stats.period(span, shift, days) }
    val streak = remember(days) { stats.streak(days) }
    val top = remember(period, picked, byId) {
        val among = period.bars.getOrNull(picked)?.let(::listOf) ?: period.bars
        period.topBooks(12, among).mapNotNull { (id, ms) -> byId[id]?.let { it to ms } }.filter { it.second >= 30_000L }.take(5)
    }

    // ---- looking for one
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val leave = {
        searching = false
        query = ""
    }
    BackHandler(enabled = front && (searching || picked >= 0)) { if (searching) leave() else picked = -1 }

    /*
     * A day's books are the ones heard that day, however often since: a book
     * goes on for weeks, and by the day you last listened it was on one of
     * them only.
     */
    val pick = if (searching) null else period.bars.getOrNull(picked)
    val heard = remember(pick, byId) {
        pick?.byBook.orEmpty().entries.sortedByDescending { it.value }.filter { it.value >= 30_000L }.mapNotNull { (id, ms) -> byId[id]?.let { it to ms } }
    }
    val groups = remember(rows, query, searching, pick, heard) {
        val q = query.trim()
        when {
            pick != null -> if (heard.isEmpty()) emptyList() else listOf(period.names[picked] to heard)
            searching && q.isNotEmpty() -> rows.filter { b -> b.title.contains(q, true) || b.author.contains(q, true) || b.narrator?.contains(q, true) == true }
                .map { it to 0L }.groupBy { historyDay(it.first.lastPlayedAt) }.toList()
            else -> rows.map { it to 0L }.groupBy { historyDay(it.first.lastPlayedAt) }.toList()
        }
    }

    val list = rememberLazyListState()
    val collapse = rememberTitleCollapse(list)
    val pageHaze = rememberPageHaze()
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    // Out here and not in the list, which drops what's scrolled off it: the tubes filled up again every time you came back to them.
    val scope = rememberCoroutineScope()
    val chart = remember { Chart(scope) }
    val stand = remember(period, byId) { Stand(period, byId) }
    LaunchedEffect(stand, counted) { if (counted) chart.show(stand) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp),
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .imePadding()
                .hazeSource(pageHaze)
                .liquidBackdrop(pageGlass)
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter)
        ) {
            item(key = "title", contentType = "title") {
                Box {
                    if (!hasPicture() && counted) PageLight(top.take(3).map { it.first.coverPath.orEmpty() }, awake = front)
                    Column {
                        Spacer(Modifier.statusRoomPadding().height(PageTitleTop))
                        Text(
                            text = tr("History"),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 20.dp).bigTitleFade { collapse.value }
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
            // Folded away while searching: what's found is what you're looking for then.
            if (counted) item(key = "listening", contentType = "listening") {
                Fold(open = !searching) {
                    Listening(
                        period = period,
                        chart = chart,
                        onSpan = {
                            span = it
                            shift = 0
                            picked = -1
                        },
                        onPage = {
                            shift += it
                            picked = -1
                        },
                        picked = picked,
                        onPick = { picked = it },
                        booksById = byId,
                        live = isPlaying,
                        awake = front,
                        streak = streak,
                        modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 26.dp)
                    )
                }
            }
            if (counted) item(key = "most", contentType = "most") {
                // The last ones that were there, for the way out.
                val last = remember { arrayOf(top) }
                if (top.isNotEmpty()) last[0] = top
                // A day's books are listed right under it, longest first.
                Fold(open = !searching && picked < 0 && top.isNotEmpty()) {
                    Column(Modifier.padding(bottom = 18.dp)) {
                        Text(
                            text = tr("Most Played"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                        )
                        MostPlayed(top.ifEmpty { last[0] }, onOpen, awake = front)
                    }
                }
            }
            if (groups.isEmpty()) item(key = "none", contentType = "none") {
                Nothing(
                    text = when {
                        searching -> tr("No matches")
                        rows.isEmpty() -> tr("Nothing here yet")
                        // The line at the top has said so already for a day with nothing in it.
                        (pick?.listenedMs ?: period.totalMs) < 1_000L -> tr("Nothing played")
                        else -> tr("Nothing played that's still in your library")
                    },
                    slim = counted && !searching,
                    modifier = Modifier.animateItem(placementSpec = null)
                )
            }
            /*
             * They come and go, and don't slide. A row on its way out past the
             * bottom of a list that ends above the bars is left standing there
             * by Compose 1.7 until the list is next measured, over whatever
             * pushed it out.
             */
            groups.forEach { (day, found) ->
                item(key = "day:$day", contentType = "day") {
                    Text(
                        text = day,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.animateItem(placementSpec = null).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp)
                    )
                }
                itemsIndexed(found, key = { _, it -> "h:" + it.first.id }, contentType = { _, _ -> "row" }) { index, (book, ms) ->
                    val status = when {
                        ms > 0L -> tr("{0} listened", formatCompact(ms).ifBlank { "0m" })
                        book.progress >= 0.99f -> tr("Finished")
                        book.durationMs > 0 && book.positionMs > 0 -> tr("{0} left", timeLeft((book.durationMs - book.positionMs).coerceAtLeast(0L)))
                        else -> ""
                    }
                    BookRow(
                        book = book,
                        first = index == 0,
                        last = index == found.lastIndex,
                        slot = "history",
                        detail = listOf(status, book.author).filter { it.isNotBlank() }.joinToString(" · "),
                        onOpen = {
                            haptics.play(Haptic.Tap)
                            onOpen(book)
                        },
                        onPlay = {
                            haptics.play(if (nowPlaying?.isPlaying(book.id) == true) Haptic.Pause else Haptic.Resume)
                            onPlay(book)
                        },
                        modifier = Modifier.animateItem(placementSpec = null).padding(horizontal = 12.dp, vertical = rowGap())
                    )
                }
            }
        }

        val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
        TopGlassFade(pageHaze, MaterialTheme.colorScheme.background, Modifier.align(Alignment.TopCenter), active = scrolled)

        // The bar, as a collection's: the way back, the small title, and what there is to do. Looking for one, it's a field.
        val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        Row(
            Modifier
                .fillMaxWidth()
                .statusRoomPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.chromePill(pillColor, seed = 14, backdrop = pageGlass).padding(2.dp)) {
                BarButton(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) { if (searching) leave() else onBack() }
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = searching,
                transitionSpec = {
                    (fadeIn(tween(200, 40)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 500f), 0.9f, TransformOrigin(1f, 0.5f))) togetherWith
                        (fadeOut(tween(110)) + scaleOut(tween(160), 0.94f, TransformOrigin(1f, 0.5f))) using SizeTransform(clip = false)
                },
                modifier = Modifier.weight(1f),
                label = "historyBar"
            ) { looking ->
                if (looking) SearchPill(query, { query = it }, pillColor, pageGlass) else Row(verticalAlignment = Alignment.CenterVertically) {
                    TitlePill(tr("History"), collapse, pageGlass, seed = 15)
                    Spacer(Modifier.weight(1f))
                    if (rows.isNotEmpty()) Row(
                        Modifier.chromePill(pillColor, seed = 16, backdrop = pageGlass).padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BarButton(Icons.Filled.Search, tr("Search your history")) {
                            haptics.play(Haptic.Tap)
                            searching = true
                        }
                    }
                }
            }
        }
    }
}

/** Something at the top of the list that folds away, and what's under it follows. */
@Composable
private fun Fold(open: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = open,
        enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(tween(180, delayMillis = 60)),
        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeOut(tween(120))
    ) { content() }
}

/**
 * Nothing to show: a shape with the page's own symbol in it, and why. [slim],
 * one line of it, right under the chart: at its full size it stood down
 * behind the mini player.
 */
@Composable
private fun Nothing(text: String, modifier: Modifier = Modifier, slim: Boolean = false) {
    val accent = MaterialTheme.colorScheme.primary
    @Composable
    fun Mark(across: Dp, symbol: Dp) = Box(contentAlignment = Alignment.Center) {
        val pictured = hasPicture()
        val ink = if (pictured) MaterialTheme.colorScheme.onBackground else accent
        Canvas(Modifier.size(across)) {
            val path = androidx.compose.ui.graphics.Path()
            cookie7Path(path, size.width / 2f, size.height / 2f, size.minDimension / 2f)
            drawPath(path, ink.copy(alpha = 0.16f))
        }
        Icon(Icons.Outlined.History, contentDescription = null, tint = ink, modifier = Modifier.size(symbol))
    }
    if (slim) {
        Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(48.dp, 21.dp)
            Spacer(Modifier.width(14.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mark(104.dp, 42.dp)
        Spacer(Modifier.height(18.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
    }
}

/** The bar's field, with the keyboard up as it comes. */
@Composable
private fun SearchPill(query: String, onQuery: (String) -> Unit, color: Color, page: com.glassbook.app.ui.liquid.LiquidBackdrop?) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestWhenReady() }
    val ink = LocalLiquid.current?.tones?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .chromePill(color, seed = 17, backdrop = page)
            .height(44.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(tr("Search your history"), style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.66f), maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = ink),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        }
        AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = tr("Clear"), tint = ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * The light at the top of the page in Material Glass and Sea Glass: soft pools
 * in the colors of [art], the most played first, wandering a little. It's
 * drawn behind the title and goes up with it. Original's page is flat, and
 * has none.
 */
@Composable
private fun PageLight(art: List<String>, awake: Boolean) {
    val liquid = LocalLiquid.current
    val sea = LocalSea.current
    if (liquid == null && sea == null) return
    val calm = rememberCalm()
    val clock by rememberFrameClock(running = awake && !calm, fps = 12)
    // One that's gone fades out in the color it had.
    val last = remember { arrayOf(Color.Transparent, Color.Transparent, Color.Transparent) }
    val pools = List(3) { i ->
        val url = art.getOrNull(i).orEmpty()
        val colors = rememberArtworkColors(url).first
        val color = if (liquid != null) liquid.tones.fillOf(colors.meshAccent) else rememberPigment(colors.meshAccent, sea!!.dark).body
        val to = if (url.isBlank()) last[i].copy(alpha = 0f) else color.also { last[i] = it }
        androidx.compose.animation.animateColorAsState(to, tween(700), label = "pool")
    }
    val dark = liquid?.dark ?: sea!!.dark
    val strength by animateFloatAsState(if (dark) 0.30f else if (sea != null) 0.62f else 0.34f, label = "light")
    // As tall as it reaches, but taking up no room in the list.
    Canvas(Modifier.layout { it, given ->
        val tall = it.measure(Constraints.fixed(given.maxWidth, given.maxWidth * 2))
        layout(given.maxWidth, 0) { tall.place(0, 0) }
    }) {
        val w = size.width
        // Where each is, in screens' widths, and how far it reaches.
        val spots = listOf(Triple(0.10f, 0.10f, 1.15f), Triple(1.02f, 0.50f, 0.98f), Triple(0.22f, 1.00f, 0.92f))
        spots.forEachIndexed { i, (x, y, reach) ->
            val c = pools[i].value
            if (c.alpha < 0.01f) return@forEachIndexed
            val at = Offset(w * (x + 0.05f * sin(clock * 0.21f + i * 2.1f)), w * (y + 0.05f * cos(clock * 0.17f + i * 1.3f)))
            drawCircle(
                Brush.radialGradient(
                    0f to c.copy(alpha = strength), 0.5f to c.copy(alpha = strength * 0.46f), 1f to c.copy(alpha = 0f),
                    center = at, radius = w * reach
                ),
                radius = w * reach, center = at
            )
        }
    }
}

// The phone's own order for weekday, month and day ("Thursday, Nov 19", "11월 19일 목요일").
private val historyDayFormat = SimpleDateFormat(
    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMd"),
    Locale.getDefault()
)

/** The calendar day [at] falls on, as a heading: Today, Yesterday, or the date. */
internal fun historyDay(at: Long): String {
    if (at <= 0) return tr("Earlier")
    val day = Calendar.getInstance().apply {
        timeInMillis = at
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val diff = ((today.timeInMillis - day.timeInMillis) / 86_400_000L).toInt()
    return when (diff) {
        0 -> tr("Today")
        1 -> tr("Yesterday")
        else -> historyDayFormat.format(Date(at))
    }
}
