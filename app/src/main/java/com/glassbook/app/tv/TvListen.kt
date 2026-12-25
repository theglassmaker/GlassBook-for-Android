package com.glassbook.app.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.GOAL_CHOICES
import com.glassbook.app.data.GoalStats
import com.glassbook.app.data.chapterAt
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.GoalRing
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.minutesLabel
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.tr

/**
 * Listen Now on the TV: the book you're in, large; the others you've begun;
 * how today is going; and what's new in the library. OK on a book you're in
 * the middle of plays it, and on one that's new opens its page. Holding OK
 * opens a book's menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvListenScreen(
    books: List<Book>,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    /** Null with Daily Goal off. */
    goal: GoalStats?,
    showStreak: Boolean,
    onPlay: (Book) -> Unit,
    onOpen: (Book) -> Unit,
    onBookMenu: (Book) -> Unit,
    onGoal: () -> Unit
) {
    val kept = LocalTvKept.current
    val begun = remember(books) { books.filter { it.inProgress }.sortedByDescending { it.lastPlayedAt } }
    val lead = begun.firstOrNull()
    val others = begun.drop(1).take(12)
    val fresh = remember(books) { books.filter { !it.inProgress }.sortedByDescending { it.addedAt }.take(14) }
    val cameFrom = remember { kept.opened(TvKept.LISTEN) }
    val home = cameFrom?.takeIf { id -> books.any { it.id == id } } ?: lead?.id ?: fresh.firstOrNull()?.id
    val list = kept.list(TvKept.LISTEN)
    val top = rememberTvTop { list.animateScrollToItem(0) }
    val wide = remember { TvWide() }
    fun open(book: Book, play: Boolean) {
        kept.open(TvKept.LISTEN, book.id)
        if (play) onPlay(book) else onOpen(book)
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = TvSpacing.overscanV, bottom = bottomRoom()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "heading") {
                Box(Modifier.padding(horizontal = TvSpacing.overscanH)) { TvHeading(tr("Listen Now"), null, colors) }
            }
            if (lead != null) item(key = "lead") {
                TvLeadCard(
                    book = lead, colors = colors,
                    modifier = top.first("lead").then(wide.card("lead")).tvLeftIsRail().then(if (home == lead.id) Modifier.focusRequester(focusRequester) else Modifier),
                    onLongClick = { onBookMenu(lead) }, onClick = { open(lead, true) }
                )
            }
            if (others.isNotEmpty()) item(key = "others") {
                val row = kept.list(TvKept.LISTEN + ":begun")
                val doors = remember(row) { TvDoors(row, wide) }
                TvShelf(tr("Continue listening"), colors, row, gap = 14.dp, doors = doors) {
                    itemsIndexed(others, key = { _, b -> b.id }) { i, book ->
                        TvContinueCard(
                            book, colors,
                            modifier = (if (i == 0) Modifier.tvLeftIsRail() else Modifier).then(doors.at(i)).then(if (home == book.id) Modifier.focusRequester(focusRequester) else Modifier),
                            onLongClick = { onBookMenu(book) }, onClick = { open(book, true) }
                        )
                    }
                }
            }
            if (goal != null) item(key = "goal") {
                TvGoalCard(goal, showStreak, colors, (if (lead == null) top.first("goal") else Modifier).then(wide.card("goal")).tvLeftIsRail(), onGoal)
            }
            if (fresh.isNotEmpty()) item(key = "fresh") {
                val row = kept.list(TvKept.LISTEN + ":fresh")
                val doors = remember(row) { TvDoors(row, wide) }
                TvShelf(tr("Recently added"), colors, row, if (lead == null && goal == null) top.first("fresh") else Modifier, doors = doors) {
                    itemsIndexed(fresh, key = { _, b -> b.id }) { i, book ->
                        TvBookTile(
                            book, colors,
                            modifier = Modifier.width(166.dp + TvTilePad * 2).then(if (i == 0) Modifier.tvLeftIsRail() else Modifier).then(doors.at(i))
                                .then(if (home == book.id) Modifier.focusRequester(focusRequester) else Modifier),
                            onLongClick = { onBookMenu(book) }, onClick = { open(book, false) }
                        )
                    }
                }
            }
        }
    }
}

/** The book you're in, across the page in its cover's color. */
@Composable
private fun TvLeadCard(book: Book, colors: ArtworkColors, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val ring = colors.chromeButton
    val rest = tvCard(colors, book.coverPath)
    val chapter = remember(book.chapters, book.positionMs) { if (book.hasChapters) book.chapters.chapterAt(book.positionMs) else null }
    Row(
        modifier
            .padding(horizontal = TvTileMargin)
            .fillMaxWidth()
            .tvFocusable(
                shape = RoundedCornerShape(TvCardCorner + 6.dp), accent = ring, scale = 1.02f,
                rest = rest, lift = tvLift(ring, rest), onLongClick = onLongClick, onClick = onClick
            )
            .padding(TvTilePad + 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(url = book.coverPath, sizeDp = 212.dp, corner = 24.dp)
        Spacer(Modifier.width(30.dp))
        Column(Modifier.weight(1f).padding(end = 18.dp)) {
            if (chapter != null) Text(
                text = tr("Chapter {0} of {1}", chapter.index + 1, book.chapters.size),
                style = MaterialTheme.typography.labelLarge, color = colors.contentVariant, maxLines = 1
            )
            if (chapter != null) Spacer(Modifier.height(overTitle))
            Text(book.title, style = MaterialTheme.typography.displaySmall, color = colors.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(book.author, style = MaterialTheme.typography.titleMedium, color = ring, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (chapter != null) Text(
                text = chapter.title, style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(20.dp))
            TvHowFar(book.progress, ring, colors.content.copy(alpha = 0.16f), Modifier.fillMaxWidth(), thick = 6.dp)
            Spacer(Modifier.height(8.dp))
            Row {
                Text("${(book.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = colors.contentVariant)
                Spacer(Modifier.weight(1f))
                Text(book.standing(), style = MaterialTheme.typography.labelLarge, color = colors.contentVariant)
            }
        }
    }
}

/** Today against the goal, the days in a row, and the week. OK sets the goal. */
@Composable
private fun TvGoalCard(goal: GoalStats, showStreak: Boolean, colors: ArtworkColors, modifier: Modifier, onClick: () -> Unit) {
    val ring = colors.chromeButton
    val track = colors.content.copy(alpha = 0.14f)
    val rest = tvPlainCard(colors)
    Row(
        modifier
            .padding(horizontal = TvTileMargin)
            .fillMaxWidth()
            .tvFocusable(shape = RoundedCornerShape(TvCardCorner), accent = ring, scale = 1.02f, rest = rest, lift = tvLift(ring, rest), onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GoalRing(goal.fraction, 92.dp, 10.dp, ring, track) {
            if (goal.met) Icon(Icons.Filled.Check, contentDescription = null, tint = ring, modifier = Modifier.size(38.dp))
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${goal.todayMs / 60_000L}", style = MaterialTheme.typography.headlineSmall, color = colors.content)
                Text(tr("min"), style = MaterialTheme.typography.labelSmall, color = colors.contentVariant)
            }
        }
        Spacer(Modifier.width(26.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Today"), style = MaterialTheme.typography.labelLarge, color = colors.contentVariant)
            Text(
                text = if (goal.met) tr("Goal reached") else tr("{0} of {1}", minutesLabel(goal.todayMs), minutesLabel(goal.goalMs)),
                style = MaterialTheme.typography.titleLarge, color = colors.content, maxLines = 1
            )
            if (showStreak) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = if (goal.streak > 0) ring else colors.contentVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when (goal.streak) {
                        0 -> tr("No streak yet")
                        1 -> tr("1 day in a row")
                        else -> tr("{0} days in a row", goal.streak)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant, maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            val week = goal.week
            week.days.forEachIndexed { i, ms ->
                val ahead = i > week.today
                val part = if (ahead || goal.goalMs <= 0) 0f else (ms.toFloat() / goal.goalMs).coerceIn(0f, 1f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GoalRing(part, 34.dp, 5.dp, ring, if (ahead) track.copy(alpha = 0.07f) else track) {
                        if (part >= 1f) Icon(Icons.Filled.Check, contentDescription = null, tint = ring, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = week.labels.getOrElse(i) { "" }, style = MaterialTheme.typography.labelMedium,
                        color = if (i == week.today) colors.content else colors.contentVariant
                    )
                }
            }
        }
    }
}

/** How long a day should have in it. */
@Composable
internal fun TvGoalPanel(minutes: Int, colors: ArtworkColors, onChoose: (Int) -> Unit, onDismiss: () -> Unit) {
    val on = remember { FocusRequester() }
    LaunchedEffect(Unit) { on.requestWhenReady() }
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().ignoreHeldSelect().tvKeepsIn().background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.width(680.dp).tvPanel(34.dp, container = tvSheet(colors)).padding(32.dp)) {
            Text(tr("Daily Goal"), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(20.dp))
            GOAL_CHOICES.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { m ->
                        TvGlass(
                            accent = colors.chromeButton, modifier = Modifier.weight(1f).height(54.dp).then(if (m == minutes) Modifier.focusRequester(on) else Modifier),
                            filled = m == minutes, focusLights = false, seed = glassSeed("goal$m"), grow = 1.04f, onClick = { onChoose(m) }
                        ) { ink -> Text(minutesLabel(m * 60_000L), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1) }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
