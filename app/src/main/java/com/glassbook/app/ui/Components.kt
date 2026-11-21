package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextOverflow
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * The one repeated container. Rounded 18dp, onBackground at 10%, accent-tinted
 * at 20% when active. Speed, timer, filters, secondary actions.
 */
/**
 * A field's ground (a search bar, the library filter): [fallback] in the
 * other looks; in Frosted Glass a pane of frosted glass lifted off the page.
 */
@Composable
fun Modifier.glassField(fallback: Color, corner: androidx.compose.ui.unit.Dp): Modifier {
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    val shape = RoundedCornerShape(corner)
    return if (liquid != null) {
        with(com.glassbook.app.ui.liquid.FrostedGlass) {
            this@glassField.frosted(
                if (liquid.dark) Color.White.copy(alpha = 0.10f) else Color(0xFFF2F2F6).copy(alpha = 0.92f),
                liquid.dark,
                corner
            )
        }.clip(shape)
    } else {
        this.clip(shape).background(fallback)
    }
}

/** An episode's length (or time left) on a row: a quiet pill, or in Liquid Glass, Apple's play capsule. */
@Composable
fun LengthPill(label: String, modifier: Modifier = Modifier) {
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        com.glassbook.app.ui.liquid.LiquidLengthCapsule(label, liquid, modifier)
    } else {
        Pill(label = label, modifier = modifier)
    }
}

@Composable
fun Pill(
    label: String,
    active: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    // Sea Glass: the lit pill is a capsule of glass in the accent's color, the
    // others a quiet groove with a hairline.
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        SeaPill(label, active, accent, contentPadding, modifier, onClick, tokens)
        return
    }
    // Liquid Glass: Apple's capsules. The chosen one filled in the accent,
    // the rest the faint system fill.
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        // Frosted glass capsules: the chosen one glass in the accent.
        Box(
            modifier
                .then(
                    with(com.glassbook.app.ui.liquid.FrostedGlass) {
                        Modifier.frosted(
                            if (active) accent else if (liquid.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.62f),
                            liquid.dark
                        )
                    }
                )
                .clip(RoundedCornerShape(percent = 50))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (active) (if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White) else liquid.ink,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        return
    }
    val bg = if (active) accent.copy(alpha = 0.20f)
    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)

    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (active) accent else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SeaPill(
    label: String,
    active: Boolean,
    accent: Color,
    contentPadding: PaddingValues,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    tokens: com.glassbook.app.ui.seaglass.SeaTokens
) {
    val text: @Composable () -> Unit = {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (active) com.glassbook.app.ui.seaglass.rememberPigment(accent, tokens.dark).ink else tokens.ink,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(contentPadding)
        )
    }
    if (active) {
        val pigment = com.glassbook.app.ui.seaglass.rememberPigment(accent, tokens.dark)
        if (onClick != null) {
            com.glassbook.app.ui.seaglass.GlassButton(
                onClick = onClick,
                pigment = pigment,
                dark = tokens.dark,
                recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Quiet,
                seed = label.hashCode(),
                modifier = modifier
            ) { text() }
        } else {
            com.glassbook.app.ui.seaglass.GlassSurface(
                pigment = pigment,
                dark = tokens.dark,
                seed = label.hashCode(),
                modifier = modifier
            ) { text() }
        }
    } else {
        Box(
            modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(com.glassbook.app.ui.seaglass.quietFill(tokens))
                .border(0.75.dp, tokens.hairline, RoundedCornerShape(percent = 50))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center
        ) { text() }
    }
}

/**
 * The app's switch: Material's in the Original look, a glass bead in a
 * channel in Sea Glass. [accent] colors it where a screen has its own (the
 * player's panel, a show's sheet).
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    colors: SwitchColors = glassSwitchColors(),
    accent: Color? = null
) {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (tokens != null) {
        com.glassbook.app.ui.seaglass.SeaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            tokens = tokens,
            pigment = accent?.let { com.glassbook.app.ui.seaglass.rememberPigment(it, tokens.dark) } ?: tokens.brand,
            modifier = modifier
        )
    } else if (liquid != null) {
        com.glassbook.app.ui.liquid.LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            tokens = liquid,
            accent = accent ?: liquid.accent,
            modifier = modifier
        )
    } else {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = colors,
            modifier = modifier
        )
    }
}

/** Hairline rule. One physical-ish line, not Material's 1dp divider. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outline, alpha: Float = 1f) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(color.copy(alpha = color.alpha * alpha))
    )
}

/** 1:02:03 or 12:34. Never -0:00 — that shape is what a zero duration looks like. */
fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

fun formatRemaining(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0) return "--:--"
    return "-" + formatTime((durationMs - positionMs).coerceAtLeast(0))
}

/** "3m26s" — the chapter-list shape, reused for episode length. */
fun formatCompact(ms: Long): String {
    if (ms <= 0) return ""
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        m > 0 -> "${m}m"
        else -> "${total}s"
    }
}

private val dayFormat = SimpleDateFormat("d MMM", Locale.getDefault())
private val yearFormat = SimpleDateFormat("d MMM yyyy", Locale.getDefault())

fun formatDate(epochMs: Long): String {
    if (epochMs <= 0) return ""
    val now = System.currentTimeMillis()
    val days = abs(now - epochMs) / 86_400_000L
    return when {
        days < 1 -> tr("Today")
        days < 2 -> tr("Yesterday")
        days < 330 -> dayFormat.format(Date(epochMs))
        else -> yearFormat.format(Date(epochMs))
    }
}

/** Strips the HTML that feeds put in <description> so list rows stay one line. */
fun stripHtml(raw: String): String =
    raw.replace(Regex("<[^>]*>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * Ask for focus once the node actually exists.
 *
 * `FocusRequester.requestFocus()` throws if the requester is not attached to a
 * composed node, and on this screen that is the normal case rather than the
 * exception: a rail tap changes the tab and asks the *new* screen for focus in
 * the same frame, before it has composed. Worse, most of these requesters live
 * on the first item of a lazy list, which does not exist until that list
 * measures — and stops existing again once it scrolls away.
 *
 * So: try, yield a frame, try again, and give up quietly. Focus landing a frame
 * late is invisible; an exception is not.
 */
suspend fun FocusRequester.requestWhenReady(attempts: Int = 6) {
    repeat(attempts) {
        if (runCatching { requestFocus() }.isSuccess) return
        delay(40)
    }
}

/** Fire-and-forget version for callbacks, where there is no scope to suspend in. */
fun FocusRequester.requestSafely() {
    runCatching { requestFocus() }
}

/**
 * A list's reading width: at most [max] wide, centered. A phone is narrower
 * than that and sees no change; on a tablet a list stops stretching edge to
 * edge.
 */
fun Modifier.readableWidth(max: Dp = 720.dp): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = max)
    .fillMaxWidth()

/**
 * The app's switch colors. Material's defaults draw an off switch's thumb and
 * rim in the theme's outline color, and the light theme's outline is the same
 * gray as the switch's track, so an off switch was an empty oval. Off is now
 * a gray thumb inside a rimmed track, in light and dark alike; on is the
 * accent with a white thumb (dark on a pale custom accent).
 */
@Composable
internal fun glassSwitchColors(accent: Color = MaterialTheme.colorScheme.primary): SwitchColors {
    val ink = MaterialTheme.colorScheme.onSurface
    return SwitchDefaults.colors(
        checkedTrackColor = accent,
        checkedThumbColor = if (accent.luminance() > 0.6f) Color(0xFF16141A) else Color.White,
        checkedBorderColor = accent,
        uncheckedTrackColor = ink.copy(alpha = 0.06f),
        uncheckedThumbColor = ink.copy(alpha = 0.42f),
        uncheckedBorderColor = ink.copy(alpha = 0.26f)
    )
}

// ------------------------------------------------------------------ GlassBook's own

/** A section label: labelMedium, onSurfaceVariant, and uppercase in the string itself. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = modifier
    )
}

/**
 * A section's title on a page: bold titleLarge, Apple Books' shelf heading,
 * with room for a pill at the end ("More").
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/** 1:02:03 or 12:34. Never "-0:00": that shape is what a zero duration looks like. */
fun clock(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    val h = TimeUnit.MILLISECONDS.toHours(safe)
    val m = TimeUnit.MILLISECONDS.toMinutes(safe) % 60
    val s = TimeUnit.MILLISECONDS.toSeconds(safe) % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** Time left, or "--:--" while the length isn't known yet. */
fun remainingClock(positionMs: Long, durationMs: Long): String =
    if (durationMs <= 0) "--:--" else "-" + clock((durationMs - positionMs).coerceAtLeast(0))

/** The chapter-list shape: 1h04m, 3m26s, 47s. */
fun compactDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    val h = TimeUnit.MILLISECONDS.toHours(safe)
    val m = TimeUnit.MILLISECONDS.toMinutes(safe) % 60
    val s = TimeUnit.MILLISECONDS.toSeconds(safe) % 60
    return when {
        h > 0 -> "${h}h${String.format(Locale.US, "%02d", m)}m"
        m > 0 -> "${m}m${String.format(Locale.US, "%02d", s)}s"
        else -> "${s}s"
    }
}

/** Hours and minutes left in a book: "4h 12m", "38m". */
fun timeLeft(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    val h = TimeUnit.MILLISECONDS.toHours(safe)
    val m = TimeUnit.MILLISECONDS.toMinutes(safe) % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

/** 1×, 1.25×, 0.8×. */
fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100).roundToInt() / 100f
    val text = if (rounded % 1f == 0f) rounded.toInt().toString()
    else rounded.toString().trimEnd('0').trimEnd('.')
    return "$text×"
}
