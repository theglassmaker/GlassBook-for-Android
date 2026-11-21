package com.glassbook.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.ListenStats
import com.glassbook.app.data.WeekStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Listen Now > History (1.0, from GlassCast 2.1): every book you've played,
 * most recent first, under the day you last listened. Each row says how far
 * you got, and tapping it opens the book. Finished books stay here after
 * they leave Continue listening.
 *
 * Over the list, this week's listening: a bar a day, the daily average, the
 * time speed and Skip silence saved, and the book played most. The card
 * appears once there's a week to show; stats count from 1.0 on.
 */
@Composable
internal fun HistorySheet(
    books: List<Book>,
    onOpen: (Book) -> Unit,
    onDismiss: () -> Unit,
    stats: ListenStats? = null
) {
    val rows = remember(books) { books.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt } }
    val byId = remember(books) { books.associateBy { it.id } }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(rows, query) {
        val q = query.trim()
        if (q.isEmpty()) rows
        else rows.filter { book ->
            book.title.contains(q, ignoreCase = true) ||
                book.author.contains(q, ignoreCase = true) ||
                book.narrator?.contains(q, ignoreCase = true) == true
        }
    }
    val days = remember(shown) { shown.groupBy { historyDay(it.lastPlayedAt) }.toList() }

    val statDays = stats?.days?.collectAsStateWithLifecycle()?.value
    val week = remember(statDays) { if (stats == null || statDays == null) null else stats.week(statDays) }

    GlassSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = tr("History"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp)
            )
            if (rows.isNotEmpty()) {
                HistorySearchField(
                    query = query,
                    onQuery = { query = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            if (rows.isEmpty()) {
                Text(
                    text = tr("Nothing here yet"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 620.dp)) {
                    // The week, folded away while searching: the results
                    // are what you're looking for then.
                    if (week != null && week.totalMs > 0) {
                        item(key = "week", contentType = "week") {
                            AnimatedVisibility(
                                visible = query.isBlank(),
                                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(tween(180, delayMillis = 60)),
                                exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeOut(tween(120))
                            ) {
                                WeekCard(
                                    week = week,
                                    topBook = byId[week.topBook]?.title.orEmpty(),
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                        }
                    }
                    if (shown.isEmpty()) {
                        item(key = "none", contentType = "none") {
                            Text(
                                text = tr("No matches"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                            )
                        }
                    }
                    days.forEach { (day, list) ->
                        item(key = "day:$day", contentType = "day") {
                            Text(
                                text = day.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(start = 20.dp, top = 14.dp, bottom = 4.dp)
                            )
                        }
                        items(list, key = { "h:" + it.id }, contentType = { "row" }) { book ->
                            val status = when {
                                book.progress >= 0.99f -> tr("Finished")
                                book.durationMs > 0 && book.positionMs > 0 ->
                                    tr("{0} left", timeLeft((book.durationMs - book.positionMs).coerceAtLeast(0L)))
                                else -> ""
                            }
                            // Rows slide into place as a search narrows the
                            // list, instead of the list redrawing in one jump.
                            Row(
                                Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onOpen(book)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Artwork(path = book.coverPath, sizeDp = 52.dp, corner = 10.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = book.title,
                                        style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            book.author.takeIf { it.isNotBlank() },
                                            status.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.padding(bottom = 8.dp)) }
                }
            }
        }
    }
}

/** History's search: a field in the shape of Library's, with a clear button once there's text. */
@Composable
private fun HistorySearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current
    Row(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .glassField(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), 23.dp)
            .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(23.dp)) else Modifier)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = tr("Search your history"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth()
            )
        }
        AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onQuery("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = tr("Clear"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * This week, as a card: the total and a bar a day (today in the accent, days
 * still to come as faint stubs), then the daily average so far, the time
 * saved, and the book you played most. The bars rise when the sheet opens.
 */
@Composable
private fun WeekCard(week: WeekStats, topBook: String, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(22.dp)
    val ground = if (sea != null) {
        Modifier
            .clip(shape)
            .background(com.glassbook.app.ui.seaglass.quietFill(sea))
            .border(0.75.dp, sea.hairline, shape)
    } else {
        Modifier.glassField(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), 22.dp)
    }
    // One rise for all seven, each a beat after the last.
    val rise = remember { List(7) { Animatable(0f) } }
    LaunchedEffect(Unit) {
        rise.forEachIndexed { i, a ->
            launch {
                delay(80L + i * 35L)
                a.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
            }
        }
    }
    val most = week.days.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column(
        modifier
            .fillMaxWidth()
            .then(ground)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = tr("This week"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatCompact(week.totalMs),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                week.days.forEachIndexed { i, ms ->
                    val future = i > week.today
                    val fraction = if (future || ms <= 0L) 0f else ms.toFloat() / most
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(64.dp).width(14.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    // A stub for an empty day, so the week still reads as seven.
                                    .fillMaxHeight(maxOf(fraction, 0.09f))
                                    .graphicsLayer {
                                        val r = rise[i].value
                                        scaleY = r
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                                    }
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        when {
                                            i == week.today -> accent
                                            future || ms <= 0L -> accent.copy(alpha = 0.12f)
                                            else -> accent.copy(alpha = 0.32f)
                                        }
                                    )
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = week.labels.getOrElse(i) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (i == week.today) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (i == week.today) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeekFigure(
                value = formatCompact(week.totalMs / week.daysSoFar.coerceAtLeast(1)),
                label = tr("a day, on average"),
                modifier = Modifier.weight(1f)
            )
            WeekFigure(
                value = formatCompact(week.savedMs).ifBlank { "0m" },
                label = tr("saved by speed and Skip silence"),
                modifier = Modifier.weight(1f)
            )
            if (topBook.isNotBlank()) {
                WeekFigure(value = topBook, label = tr("most played"), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WeekFigure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3
        )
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
