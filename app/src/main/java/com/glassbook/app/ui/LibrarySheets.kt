package com.glassbook.app.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.R
import com.glassbook.app.data.Book
import com.glassbook.app.data.chapterAt
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.SortMode
import com.glassbook.app.data.ThemeMode
import com.glassbook.app.ui.theme.ErrorRed
import dev.chrisbanes.haze.HazeState

/** "primary:Audiobooks/Fantasy" → "Fantasy". */
internal fun folderName(treeUri: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
        .substringAfter(':')
        .trimEnd('/')
        .substringAfterLast('/')
        .ifBlank { "Folder" }
}.getOrDefault("Folder")

// ------------------------------------------------------------------ adding books

/**
 * Add books: two big tiles, files or a folder, in the icon's orange and a
 * violet. Below them, the folders you've added and the button that looks
 * through them for books that arrived since (what pull to refresh used to do).
 */
@Composable
fun AddSourceSheet(
    folders: Set<String>,
    checking: Boolean,
    upToDate: Boolean,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onCheckFolders: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    GlassSheet(onDismiss, scrollable = true, padded = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CookieShape())
                    .background(Brush.linearGradient(IconGradient)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.LibraryAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = tr("Add books"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AddTile(
                label = "Choose files",
                icon = Icons.Filled.LibraryMusic,
                brush = Brush.linearGradient(listOf(Color(0xFFFFB340), Color(0xFFF2542D))),
                ink = Color(0xFFEA5A38),
                modifier = Modifier.weight(1f)
            ) {
                haptics.play(Haptic.Tap)
                onPickFiles()
            }
            AddTile(
                label = "Choose a folder",
                icon = Icons.Filled.CreateNewFolder,
                brush = Brush.linearGradient(listOf(Color(0xFF7D7AFF), Color(0xFFB04FE0))),
                ink = Color(0xFF6E5BEF),
                modifier = Modifier.weight(1f)
            ) {
                haptics.play(Haptic.Tap)
                onPickFolder()
            }
        }

        if (folders.isNotEmpty()) {
            SettingsGroup(tr("YOUR FOLDERS")) {
                folders.sorted().forEachIndexed { index, folder ->
                    if (index > 0) GroupDivider()
                    GroupRow(Icons.Filled.Folder, Badge.Yellow, folderName(folder), glyph = Color(0xFF3A2A00))
                }
            }
            Spacer(Modifier.height(14.dp))
            CheckFoldersButton(checking = checking, upToDate = upToDate) {
                haptics.play(Haptic.Select)
                onCheckFolders()
            }
        }
    }
}

/** A big gradient tile with its icon twice: small in a white disc, and huge and faint in the corner. */
@Composable
private fun AddTile(
    label: String,
    icon: ImageVector,
    brush: Brush,
    ink: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val squash by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f), label = "addTile")
    Box(
        modifier
            .height(150.dp)
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
            }
            .clip(RoundedCornerShape(26.dp))
            .background(brush)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 26.dp, y = 22.dp)
                .size(120.dp)
                .rotate(-12f)
        )
        Box(
            Modifier
                .padding(14.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        )
    }
}

/** Looks through the folders for new books; the icon turns while it does, and it says so when there's nothing. */
@Composable
private fun CheckFoldersButton(checking: Boolean, upToDate: Boolean, onClick: () -> Unit) {
    val spin = rememberInfiniteTransition(label = "checkSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "checkAngle"
    )
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(accent.copy(alpha = 0.16f))
            .clickable(enabled = !checking, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (upToDate && !checking) Icons.Filled.Check else Icons.Filled.Sync,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = if (checking) -spin.value else 0f }
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = when {
                checking -> tr("Checking folders")
                upToDate -> tr("Up to date")
                else -> tr("Check for new books")
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
    }
}

// ------------------------------------------------------------------ removing a book

/**
 * Remove from library, in the same shape as the other sheets rather than a
 * stock dialog: the book itself (cover, title, author, length) so it's clear
 * which one, then one red button and Cancel.
 */
@Composable
fun RemoveBookSheet(
    book: Book,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    /** The book is in your Drive (1.3): remove it and move its folder there to the bin. */
    onRemoveFromDrive: (() -> Unit)? = null
) {
    val haptics = rememberHaptics()
    GlassSheet(onDismiss, padded = true) {
        SheetHeader(
            art = { Artwork(path = book.coverPath, sizeDp = 76.dp, corner = 14.dp) },
            title = book.title,
            subtitle = book.author,
            meta = {
                SheetMeta(
                    listOfNotNull(
                        book.durationMs.takeIf { it > 0 }?.let { timeLeft(it) },
                        book.chapters.size.takeIf { it > 1 }?.let { tr("{0} chapters", it) },
                        book.bookmarks.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 bookmark") else tr("{0} bookmarks", it) }
                    ).joinToString("  ·  ")
                )
            }
        )
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(ErrorRed.copy(alpha = 0.16f))
                .clickable {
                    haptics.play(Haptic.ToggleOff)
                    onRemove()
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Remove from library"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ErrorRed)
        }
        if (onRemoveFromDrive != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(ErrorRed.copy(alpha = 0.16f))
                    .clickable {
                        haptics.play(Haptic.ToggleOff)
                        onRemoveFromDrive()
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Remove and delete from Drive"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ErrorRed)
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("Cancel"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

// ------------------------------------------------------------------ a store book's menu

/**
 * What holding a store book's cover opens: the book at the top, then Want to
 * Listen (or Remove from Want to Listen) and Not interested, on one card. In
 * 0.7 holding a cover added it to the list straight away, with no way to say
 * the other thing.
 */
@Composable
fun StoreBookMenu(
    book: CatalogBook,
    saved: Boolean,
    onToggleWant: () -> Unit,
    onNotInterested: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    GlassSheet(onDismiss, padded = true) {
        SheetHeader(
            art = { Artwork(path = book.coverUrl, sizeDp = 76.dp, corner = 14.dp) },
            title = book.title,
            subtitle = book.author,
            meta = { StoreMeta(book) }
        )
        SettingsGroup(null) {
            GroupRow(
                icon = if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                color = Badge.Orange,
                label = if (saved) tr("Remove from Want to Listen") else tr("Add to Want to Listen"),
                onClick = {
                    haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                    onToggleWant()
                }
            )
            GroupDivider()
            GroupRow(
                icon = Icons.Filled.VisibilityOff,
                color = Badge.Gray,
                label = tr("Not interested"),
                onClick = {
                    haptics.play(Haptic.ToggleOff)
                    onNotInterested()
                }
            )
        }
    }
}

// ------------------------------------------------------------------ the top of a book's sheet

/**
 * A sheet's book: the cover at 76dp, the title large, the author, and a line
 * of small facts. The same in every sheet that's about one book (or one
 * collection), so they read as one family.
 */
@Composable
internal fun SheetHeader(
    art: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    meta: (@Composable () -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        art()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (meta != null) {
                Spacer(Modifier.height(4.dp))
                meta()
            }
        }
    }
}

/** A line of small facts under a sheet's title. */
@Composable
internal fun SheetMeta(text: String) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

// ------------------------------------------------------------------ holding a book on Listen Now

/**
 * What holding the big card or a Continue listening row opens (1.1): the
 * book and how far into it you are, then Mark as finished and Remove from
 * Continue Listening. Removing only takes it off the list; it comes back the
 * next time it plays, and its place is kept.
 */
@Composable
fun ListenNowMenu(
    book: Book,
    onFinished: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val chapter = book.chapters.chapterAt(book.positionMs)?.takeIf { book.hasChapters }
    val meta = listOfNotNull(
        chapter?.let { tr("Chapter {0} of {1}", book.chapters.indexOf(it) + 1, book.chapters.size) },
        "${(book.progress * 100).toInt()}%",
        book.durationMs.takeIf { it > 0 }?.let { tr("{0} left", timeLeft(book.durationMs - book.positionMs)) }
    ).joinToString("  ·  ")
    GlassSheet(onDismiss, padded = true) {
        SheetHeader(
            art = { Artwork(path = book.coverPath, sizeDp = 76.dp, corner = 14.dp) },
            title = book.title,
            subtitle = book.author,
            meta = { SheetMeta(meta) }
        )
        SettingsGroup(null) {
            GroupRow(
                icon = Icons.Filled.Check,
                color = Badge.Green,
                label = tr("Mark as finished"),
                onClick = {
                    haptics.play(Haptic.ToggleOn)
                    onFinished()
                }
            )
            GroupDivider()
            GroupRow(
                icon = Icons.Filled.PlaylistRemove,
                color = Badge.Gray,
                label = tr("Remove from Continue Listening"),
                onClick = {
                    haptics.play(Haptic.ToggleOff)
                    onRemove()
                }
            )
        }
    }
}
