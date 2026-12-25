package com.glassbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow

/**
 * A book's description as it was written (1.4): paragraphs and lists kept,
 * links that open, web addresses shortened, and, where [onSeekTo] is given
 * (the player, whose book it is), times that play from there. It was one run
 * of text with the paragraphs lost. One Text, so [maxLines] can fold it on
 * the book page.
 */
@Composable
fun BookNotes(
    text: String,
    accent: Color,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    maxLines: Int = Int.MAX_VALUE,
    onSeekTo: ((Long) -> Unit)? = null
) {
    val uri = LocalUriHandler.current
    val seek = rememberUpdatedState(onSeekTo)
    val listener = remember(uri) {
        LinkInteractionListener { link ->
            val url = (link as? LinkAnnotation.Url)?.url ?: return@LinkInteractionListener
            val ms = NotesMarkup.seekTarget(url)
            if (ms != null) seek.value?.invoke(ms) else runCatching { uri.openUri(url) }
        }
    }
    val times = onSeekTo != null
    val notes = remember(text, accent, times) {
        val styles = TextLinkStyles(
            style = SpanStyle(color = accent, fontWeight = FontWeight.Medium),
            pressedStyle = SpanStyle(color = accent, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
        )
        val html = AnnotatedString.fromHtml(NotesMarkup.prepare(text, times), styles, listener)
        // Paragraphs a blank line apart; a list's bullets one under another.
        val parts = NotesMarkup.paragraphRanges(html.text).map { html.subSequence(it.first, it.last + 1) }
        buildAnnotatedString {
            parts.forEachIndexed { i, part ->
                if (i > 0) append(if (part.text.startsWith("•") && parts[i - 1].text.startsWith("•")) "\n" else "\n\n")
                append(part)
            }
        }
    }
    Text(
        text = notes,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/** The same, for a menu's tray (GlassMenu.kt), which has its own ink. */
@Composable
fun ShowNotes(
    html: String,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) = BookNotes(
    text = html,
    accent = accent,
    color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
    modifier = modifier,
    onSeekTo = onSeekTo
)
