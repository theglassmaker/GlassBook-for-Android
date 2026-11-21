package com.glassbook.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.GOAL_CHOICES
import com.glassbook.app.data.GoalStats

/*
 * Listen Now's goal (1.2): a ring for today against the daily goal, the
 * streak beside it, and the week underneath as seven small rings. It's what
 * makes Listen Now about your listening rather than a second library. Tapping
 * it sets the goal.
 */

/** A ring filled to [fraction], drawn from twelve o'clock. */
@Composable
private fun GoalRing(
    fraction: Float,
    size: Dp,
    stroke: Dp,
    accent: Color,
    track: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            if (fraction > 0f) {
                drawArc(
                    accent,
                    -90f,
                    360f * fraction.coerceIn(0f, 1f),
                    false,
                    Offset(inset, inset),
                    arc,
                    style = Stroke(w, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

/** "1h 5m" or "18 min": a day's listening, short. */
private fun minutesLabel(ms: Long): String {
    val minutes = (ms / 60_000L).toInt()
    return if (minutes >= 60) tr("{0}h {1}m", minutes / 60, minutes % 60) else tr("{0} min", minutes)
}

/**
 * Today's ring, the streak, and the week. A day in the week can be tapped
 * (1.3): the big ring and the line beside it then show that day, until you
 * tap it again or tap today. Anywhere else on the card sets the goal.
 */
@Composable
fun GoalCard(stats: GoalStats, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val ink = MaterialTheme.colorScheme.onSurface
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val haptics = rememberHaptics()
    val week = stats.week
    // The day shown up top: today unless another has been picked. Back to
    // today when the week turns over.
    var picked by remember(week.today, week.labels) { mutableStateOf(week.today) }
    val dayMs = if (picked == week.today) stats.todayMs else week.days.getOrElse(picked) { 0L }
    val dayFraction = if (stats.goalMs > 0) (dayMs.toFloat() / stats.goalMs).coerceIn(0f, 1f) else 0f
    val dayMet = stats.goalMs > 0 && dayMs >= stats.goalMs
    val dayName = if (picked == week.today) tr("Today") else week.names.getOrElse(picked) { week.labels.getOrElse(picked) { "" } }

    SettingsGroup(null) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoalRing(dayFraction, 84.dp, 9.dp, accent, track) {
                    androidx.compose.animation.AnimatedContent(
                        // The day, met or not, and its minutes: what leaves
                        // keeps its own number while it fades.
                        targetState = Triple(picked, dayMet, dayMs / 60_000L),
                        transitionSpec = {
                            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) togetherWith
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                        },
                        label = "goalDay"
                    ) { (_, met, minutes) ->
                        if (met) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$minutes",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ink
                                )
                                Text(text = tr("min"), style = MaterialTheme.typography.labelSmall, color = dim)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = dayName.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (picked == week.today) dim else accent
                    )
                    Text(
                        text = when {
                            dayMet && picked == week.today -> tr("Goal reached")
                            dayMet -> tr("{0}, goal reached", minutesLabel(dayMs))
                            else -> tr("{0} of {1}", minutesLabel(dayMs), minutesLabel(stats.goalMs))
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (stats.streak > 0) accent else dim,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when (stats.streak) {
                                0 -> tr("No streak yet")
                                1 -> tr("1 day in a row")
                                else -> tr("{0} days in a row", stats.streak)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (stats.streak > 0) ink else dim
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            // The week: a small ring a day, full on the days the goal was
            // met. Days so far can be picked; the picked one sits on a soft
            // disc of the accent.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                week.days.forEachIndexed { i, ms ->
                    val future = i > week.today
                    val fraction = if (stats.goalMs > 0) (ms.toFloat() / stats.goalMs).coerceIn(0f, 1f) else 0f
                    val selected = i == picked
                    val disc by androidx.compose.animation.animateColorAsState(
                        if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
                        androidx.compose.animation.core.tween(200),
                        label = "dayDisc"
                    )
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .drawBehind { drawRect(disc) }
                            .then(
                                if (future) {
                                    Modifier
                                } else {
                                    Modifier.clickable {
                                        haptics.play(Haptic.Tap)
                                        picked = if (picked == i) week.today else i
                                    }
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GoalRing(
                            fraction = if (future) 0f else fraction,
                            size = 26.dp,
                            stroke = 4.dp,
                            accent = accent,
                            track = if (future) track.copy(alpha = 0.05f) else track
                        ) {
                            if (!future && fraction >= 1f) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = week.labels.getOrElse(i) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected || i == week.today) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                selected -> accent
                                i == week.today -> ink
                                else -> dim
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Setting the daily goal: a choice of minutes, and the best streak so far. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalSheet(stats: GoalStats, goalMinutes: Int, onChoose: (Int) -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    GlassSheet(onDismiss, padded = true) {
        Text(
            text = tr("Daily goal"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GOAL_CHOICES.forEach { minutes ->
                Pill(
                    label = minutesLabel(minutes * 60_000L),
                    active = minutes == goalMinutes,
                    onClick = {
                        haptics.play(Haptic.Tap)
                        onChoose(minutes)
                    }
                )
            }
        }
        if (stats.longest > 1) {
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tr("Longest streak: {0} days", stats.longest),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}
