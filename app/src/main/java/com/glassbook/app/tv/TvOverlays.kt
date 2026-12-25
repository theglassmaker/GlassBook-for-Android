package com.glassbook.app.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.requestSafely
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.runtimeLabel
import com.glassbook.app.ui.seaglass.GlassRecipe
import com.glassbook.app.ui.stripHtml
import com.glassbook.app.ui.timeLeft
import com.glassbook.app.ui.tr
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ toast

/**
 * A confirmation that something happened ("Marked as finished") as a pill
 * with the cover, low on the screen, gone after two seconds.
 */
@Stable
class TvToastState {
    internal var current by mutableStateOf<Pair<Long, Pair<String, String>>?>(null)
    fun show(text: String, artUrl: String = "") {
        current = System.nanoTime() to (text to artUrl)
    }
}

@Composable
fun TvToastHost(state: TvToastState, accent: Color, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf("" to "") }
    val current = state.current
    LaunchedEffect(current?.first) {
        val c = current ?: return@LaunchedEffect
        shown = c.second
        visible = true
        delay(2_200)
        visible = false
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            Row(
                Modifier
                    .padding(bottom = TvSpacing.overscanV + 12.dp)
                    .tvPanel(30.dp, Color(0xF01C1A22))
                    .padding(start = 10.dp, end = 26.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (shown.second.isNotBlank()) {
                    Artwork(url = shown.second, sizeDp = 40.dp, corner = 10.dp)
                    Spacer(Modifier.width(14.dp))
                }
                Text(shown.first, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
    }
}

// --------------------------------------------------------------- book menu

/** The panel the menus are: a cover, a name and a line under it, and what there is to do, two to a line. */
@Composable
internal fun TvMenuPanel(
    art: String,
    title: String,
    detail: String,
    /** The panel's own colors: the page's, or the book's. */
    colors: ArtworkColors,
    onDismiss: () -> Unit,
    text: String = "",
    lines: Int = 3,
    width: Dp = 860.dp,
    choices: @Composable ColumnScope.() -> Unit
) {
    BackHandler { onDismiss() }
    Box(
        Modifier
            .fillMaxSize()
            // Opened by holding select: ignore that press's repeats and release.
            .ignoreHeldSelect()
            .tvKeepsIn()
            .background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .width(width)
                .tvPanel(34.dp, container = tvSheet(colors))
                .padding(32.dp)
        ) {
            Artwork(url = art, sizeDp = 200.dp, corner = 22.dp)
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.labelLarge, color = colors.chromeButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (text.isNotBlank() && lines > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = choices)
            }
        }
    }
}

/**
 * What holding select on one of your books opens: its cover, its name and
 * where you are in it, and what there is to do with it. Back closes it.
 */
@Composable
internal fun TvBookMenu(
    book: Book,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    /** Null on its own page. */
    onOpen: (() -> Unit)?,
    onToggleFinished: () -> Unit,
    /** On Continue listening: takes it off, until it plays again. */
    onShelve: (() -> Unit)?,
    onRemove: () -> Unit
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    val own = rememberTvColors(book.coverPath.orEmpty())
    val line = listOfNotNull(
        book.author.takeIf { it.isNotBlank() },
        when {
            book.finished -> tr("Finished")
            book.positionMs > 1_000 -> tr("{0} left", timeLeft(book.durationMs - book.positionMs))
            book.durationMs > 0 -> timeLeft(book.durationMs)
            else -> null
        }
    ).joinToString(" · ")
    TvCoverTones(own) {
        TvMenuPanel(book.coverPath.orEmpty(), book.title, line, own, onDismiss, text = stripHtml(book.description.orEmpty()), lines = 2) {
            TvMenuPiece(Icons.Filled.PlayArrow, if (book.inProgress) tr("Resume") else tr("Play"), Modifier.fillMaxWidth().focusRequester(first)) { onPlay(); onDismiss() }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (onOpen != null) TvMenuPiece(Icons.AutoMirrored.Filled.MenuBook, tr("Go to book"), Modifier.weight(1f)) { onOpen(); onDismiss() }
                TvMenuPiece(
                    if (book.finished) Icons.Filled.RemoveDone else Icons.Filled.Check,
                    if (book.finished) tr("Mark as unfinished") else tr("Mark as finished"),
                    Modifier.weight(1f)
                ) { onToggleFinished(); onDismiss() }
            }
            if (onShelve != null) TvMenuPiece(Icons.Filled.PlaylistRemove, tr("Remove from Continue Listening"), Modifier.fillMaxWidth()) { onShelve(); onDismiss() }
            TvMenuPiece(Icons.Filled.Delete, tr("Remove from library"), Modifier.fillMaxWidth()) { onRemove(); onDismiss() }
        }
    }
}

/** A choice in a menu: a piece of its own, filled while the remote is on it. */
@Composable
internal fun TvMenuPiece(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvGlass(
        accent = LocalTvColors.current?.chromeButton ?: Color.White,
        modifier = modifier.height(54.dp),
        recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Quiet,
        seed = glassSeed(label),
        grow = 1.03f,
        onClick = onClick
    ) { ink ->
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// -------------------------------------------------------------- store menu

/**
 * What holding select on a book in Discover or Search opens: the two things
 * you'd want from here without opening it. In the book's own color. It opens
 * while select is still held, so it ignores that press (see
 * [ignoreHeldSelect]); Back closes it.
 */
@Composable
internal fun TvStoreMenu(
    book: CatalogBook,
    wanted: Boolean,
    onDismiss: () -> Unit,
    onToggleWant: () -> Unit,
    /** Null where it can't be hidden (it was searched for). */
    onNotInterested: (() -> Unit)?
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    val own = rememberTvColors(book.coverUrl.orEmpty())
    val line = listOfNotNull(book.author.takeIf { it.isNotBlank() }, runtimeLabel(book.runtimeMin).takeIf { it.isNotBlank() }).joinToString(" · ")
    TvCoverTones(own) {
        TvMenuPanel(book.coverUrl.orEmpty(), book.title, line, own, onDismiss, text = stripHtml(book.summary.orEmpty()), lines = 3) {
            TvMenuPiece(
                if (wanted) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd, if (wanted) tr("Remove from Want to Listen") else tr("Want to Listen"),
                Modifier.fillMaxWidth().focusRequester(first)
            ) { onToggleWant() }
            if (onNotInterested != null) TvMenuPiece(Icons.Outlined.Block, tr("Not interested"), Modifier.fillMaxWidth()) { onNotInterested() }
        }
    }
}

// ---------------------------------------------------------------- confirm

/** The TV's confirmation, worded as the phone's. Focus starts on Cancel. */
@Composable
fun TvConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    colors: ArtworkColors,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancel.requestWhenReady() }
    BackHandler { onDismiss() }
    val accent = colors.chromeButton
    Box(
        Modifier
            .fillMaxSize()
            // Opened by holding select: ignore that press's repeats and
            // release, or letting go would choose the first option.
            .ignoreHeldSelect()
            .tvKeepsIn()
            .background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .width(620.dp)
                .tvPanel(30.dp, container = tvSheet(colors))
                .padding(32.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(10.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TvDialogButton(tr("Cancel"), accent, filled = false, modifier = Modifier.focusRequester(cancel), onClick = onDismiss)
                TvDialogButton(confirmLabel, Color(0xFFFF6B6B), filled = true) { onConfirm(); onDismiss() }
            }
        }
    }
}

@Composable
internal fun TvDialogButton(label: String, accent: Color, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvGlass(
        accent = accent,
        modifier = modifier.height(54.dp),
        filled = filled,
        seed = glassSeed(label),
        onClick = onClick
    ) { ink ->
        Text(label, style = MaterialTheme.typography.titleMedium, color = ink, modifier = Modifier.padding(horizontal = 28.dp))
    }
}

// ------------------------------------------------------------- text field

/**
 * A text field for the remote. Moving through it does nothing; select opens
 * the keyboard.
 *
 * The field used to be the focus stop itself, and a text field that gains
 * focus raises the keyboard — so scrolling down the gPodder settings popped
 * the keyboard at every field on the way past. Now the stop is the box around
 * it, and the text field can't take focus until the box is selected; then it
 * takes focus and the keyboard opens. Done on the keyboard, or moving off
 * the field, hands focus back and puts it out of reach again.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text
) {
    var editing by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val box = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val boxInteraction = remember { MutableInteractionSource() }
    val boxFocused by boxInteraction.collectIsFocusedAsState()
    var fieldFocused by remember { mutableStateOf(false) }
    val lit = boxFocused || fieldFocused
    val shape = RoundedCornerShape(20.dp)
    val ground by animateColorAsState(if (lit) tvLift(accent).fill else Color.White.copy(alpha = 0.09f), tween(160), label = "field")
    LaunchedEffect(editing) { if (editing) field.requestWhenReady() }

    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.65f))
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .focusRequester(box)
                .clip(shape)
                .background(ground)
                .tvPress(boxInteraction) { editing = true }
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                cursorBrush = SolidColor(accent),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    // Focus back to the box first: switching the field off
                    // while it still held focus would leave focus nowhere.
                    box.requestSafely()
                    editing = false
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    // A remote with no keyboard of its own has only the arrows
                    // to leave by, and the field kept those for its cursor.
                    .onPreviewKeyEvent { e ->
                        val way = when (e.key) {
                            Key.DirectionDown -> FocusDirection.Down
                            Key.DirectionUp -> FocusDirection.Up
                            else -> return@onPreviewKeyEvent false
                        }
                        if (e.type == KeyEventType.KeyDown) {
                            box.requestSafely()
                            editing = false
                            focusManager.moveFocus(way)
                        }
                        true
                    }
                    .focusRequester(field)
                    .focusProperties { canFocus = editing }
                    .onFocusChanged { state ->
                        if (fieldFocused && !state.isFocused) editing = false
                        fieldFocused = state.isFocused
                    }
            )
        }
    }
}
