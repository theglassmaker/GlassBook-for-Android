# GlassBook 1.0

GlassBook brought up to GlassCast 2.2. Version 1.0, versionCode 13.

This time I could check the types too: the Kotlin compiler ran over the whole
app against the same libraries GlassCast builds with, and it's clean, along
with the seven checks in `tools/`. It still hasn't been built by Gradle or run
on a phone, so if the build stops, send me the log.

## The looks

Settings > Appearance now has the three looks from GlassCast: Original, Sea
Glass, and Glass (frosted or liquid). They're in GlassBook's orange and reach
every screen: Listen Now, Library, collections, Discover, Search, Want to
Listen, book pages, store pages, the player and its panel, the mini player,
the tab bar, sheets and the toast. In Glass the mini player shrinks into a
bubble beside the tab bar as you scroll, as it does in GlassCast.

Also from GlassCast: the app icon picker (fifteen icons in three sets),
Custom color, and Adaptive tab bar.

## Collections

Hold a book in Library to move it to a collection or start a new one. A
collection sits in the grid where its first book would, as a pane of its first
four covers. Hold the collection to rename it, give it a cover from your
photos, or ungroup it. A new collection's name starts as the book's series, or
its genre. Collections show in the All view; grouped by author or genre,
every book is in its group.

Remove from library moved into the same hold menu, under Move to collection.

## Grid size

Pinch Library (or a collection) apart for large covers and together for small
ones. The covers grow or shrink into their new places. Settings > Library has
the same choice as Grid size.

## History

The clock beside Add on Listen Now opens History: every book you've played,
by the day you last listened, with a search. Finished books stay here after
they leave Continue listening. Above them is this week: a bar a day, the daily
average, the time speed and Skip silence saved, and the book you played most.
The week counts from 1.0 on, since nothing before it was measured.

## Backup

Settings > Backup saves a file with each book's place, speed, bookmarks and
collection, what Match online found, Want to Listen and Not interested,
collection covers, and your settings. Not the audio, and not the folders: a
new phone has to be given those again.

Restoring merges. A book already on the phone takes the backup's place only if
you listened to it more recently in the backup. A book that isn't there yet
waits, and when you add its folder it picks up its place, bookmarks and
collection. It's found by its file name (a book in parts, by its folder's
name), or by its title and author.

## Widget

A home screen widget, the same as GlassCast's: the cover, the book, the
chapter you're in, and back, play and forward on a card in the cover's color.
Tapping it opens the player, and so does tapping the notification now.

## Languages

Every screen goes through the translation table, in Korean, German, Spanish
and Dutch. `docs/translations.txt` now holds only GlassBook's strings, and
`python3 -I tools/l10n.py` writes them into the app.

## Fixed on the way

The update sheet still said GlassCast. It says GlassBook now.

## The GitHub repo

The repo gets a public README, the GPL v3 license (the same as GlassCast's,
change it if you'd rather have another), the license files for the fonts and
the two glass libraries, and the crash report issue template. The Obtainium
button and the website links point at theglassmaker/GlassBook-for-Android and
theglassmaker.github.io/glassbook.

## Release notes

GlassBook 1.0

If you enjoy GlassBook, you can support it at buymeacoffee.com/theglassmaker

Update Notes:
- Three looks in Settings: the original, Sea Glass, and Glass, frosted or liquid
- Pick your own app icon in Settings, from fifteen
- Choose your own accent color, or let the tab bar take the color of the cover
- Group books into collections and give a collection a cover from your photos. Hold a book or a collection to move it, rename it or ungroup it
- Pinch the library to make the covers bigger or smaller
- History, from the clock on Listen Now, shows every book you've played and your week: how long you listened each day and the time speed and Skip silence saved
- Save your places, bookmarks, collections and settings to a backup file and restore it on a new phone. Books you haven't added yet pick up where you were once you add them
- A home screen widget with your book, its chapter, and back, play and forward
- Tapping the notification or the widget opens the player
- GlassBook is now in Korean, German, Spanish and Dutch
- Bug fixes and improvements

## Worth trying first

- Each look on Listen Now, Library, a book page, Discover and the player, in
  light and dark.
- Make a collection, give it a cover, rename it, ungroup it.
- Pinch the library both ways while it's scrolled part way down.
- Save a backup, remove a book, restore, and add the book back.
- Place the widget, play from it with the app closed, and tap it.
- Switch the phone to Korean.

## Left out on purpose

Google sign-in sync (you had Drive taken out so progress stays on the phone)
and the TV app.
