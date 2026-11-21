package com.glassbook.app

import android.content.Context
import android.content.Intent
import com.glassbook.app.R
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.glassbook.app.ui.tr

/**
 * The launcher shortcuts (1.3): hold the app icon for Resume, Want to Listen,
 * Search and Add books. GlassCast's, with GlassBook's own four.
 *
 * Dynamic rather than declared in XML, so the labels come from tr() in the
 * phone's language like the rest of the app (an XML shortcut can only take a
 * string resource, and GlassBook's text doesn't live in resources). They're
 * set each time the app opens and each time it goes to the back, so Resume
 * names the book you were last in, and a language change shows on the next
 * launch.
 *
 * Each is an action on GlassBookActivity, which hands it to GlassBookRoot.
 */
object Shortcuts {
    const val RESUME = "com.glassbook.app.shortcut.RESUME"
    const val WANT = "com.glassbook.app.shortcut.WANT"
    const val SEARCH = "com.glassbook.app.shortcut.SEARCH"
    const val ADD = "com.glassbook.app.shortcut.ADD"

    val actions = setOf(RESUME, WANT, SEARCH, ADD)

    /** Off the main thread: the shortcut service is a binder call and a disk write. */
    fun publish(context: Context, lastTitle: String?) {
        // Pinned to whichever launcher entry is on (the app icon picked in
        // Settings), so they hang off the icon on the home screen. A
        // shortcut belonging to a disabled alias would vanish with it.
        val entry = runCatching { com.glassbook.app.data.AppIcons.current(context).component(context) }.getOrNull() ?: return
        val resumeLong = lastTitle?.takeIf { it.isNotBlank() }?.let { tr("Resume {0}", it) } ?: tr("Resume")
        val list = listOf(
            shortcut(context, entry, "resume", RESUME, tr("Resume"), resumeLong, R.drawable.ic_shortcut_resume, rank = 0),
            shortcut(context, entry, "want", WANT, tr("Want to Listen"), tr("Want to Listen"), R.drawable.ic_shortcut_want, rank = 1),
            shortcut(context, entry, "search", SEARCH, tr("Search"), tr("Search"), R.drawable.ic_shortcut_search, rank = 2),
            shortcut(context, entry, "add", ADD, tr("Add books"), tr("Add books"), R.drawable.ic_shortcut_add, rank = 3)
        )
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, list) }
    }

    private fun shortcut(
        context: Context,
        entry: android.content.ComponentName,
        id: String,
        action: String,
        label: String,
        longLabel: String,
        icon: Int,
        rank: Int
    ) = ShortcutInfoCompat.Builder(context, id)
        .setShortLabel(label)
        // A launcher cuts the long label at about 25 characters on its own.
        .setLongLabel(longLabel)
        .setIcon(IconCompat.createWithResource(context, icon))
        .setRank(rank)
        .setActivity(entry)
        .setIntent(Intent(context, GlassBookActivity::class.java).setAction(action))
        .build()
}
