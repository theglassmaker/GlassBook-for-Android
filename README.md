# GlassBook

GlassBook is an audiobook player for Android. I made it because I wanted a
nice place to listen to the audiobooks I already have as files, without an
account or a subscription. It's the sibling of
[GlassCast](https://github.com/anixitea/GlassCast-for-Android), my podcast app,
and the two share the same design.

You can download the latest APK from the
[releases page](https://github.com/anixitea/GlassBook-for-Android/releases/latest).
The app checks that page for updates itself, so you only need to install it once.
If you use Obtainium, you can add it there instead.

[<img src="https://raw.githubusercontent.com/anixitea/GlassCast-for-Android/main/docs/images/obtainium.png" alt="Get it on Obtainium" height="48">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.glassbook.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanixitea%2FGlassBook-for-Android%22%2C%22author%22%3A%22anixitea%22%2C%22name%22%3A%22GlassBook%22%7D)

There's more about it, in English and Korean, at
[anixitea.github.io/glassbook](https://anixitea.github.io/glassbook/).

<p>
  <img src="docs/site/shots/listen.webp" alt="Listen Now" width="24%">
  <img src="docs/site/shots/player.webp" alt="The player" width="24%">
  <img src="docs/site/shots/book2.webp" alt="A book's page" width="24%">
  <img src="docs/site/shots/library.webp" alt="Library" width="24%">
</p>

## What it does

Point it at a folder and it finds your books: M4B, MP3, M4A, Opus, FLAC and the
rest. A book split into many files becomes one book. Chapters come from the
file, and a new book gets its cover, description and details from Audible's
catalog by itself when it's plainly the same book. You can pick a different
match, or give a book a cover from your photos.

The player takes its colors from the cover of the book you're listening to,
and so do the mini player and the tab bar. There are three looks in Settings:
the original, Sea Glass, where the pages are paper and the buttons are pieces
of frosted glass, and Glass, where the tab bar, the mini player and the
player's controls are glass that bends what's behind it. You can also pick
your own app icon, from fifteen.

Listen Now opens with the book you're in the middle of and the time you have
left. Hold a book there to mark it finished or take it off the list. Under
it is your daily goal, with your streak and your week (tap a day to see that
day), the books you added most recently, and the books you've saved in
Discover. In your library you can group books into collections, the way you would
apps on a home screen, and give a collection a cover from your photos. Pinch
the grid to make the covers bigger or smaller.

In the player you can jump between chapters, change the speed from 0.5x to
2x, skip silences, boost quiet voices, and set a timer for a number of minutes
or the end of the chapter. Shaking the phone restarts the timer. Bookmarks
have their own tab.

History shows every book you've played, day by day, with a look at your week:
how long you listened each day, and how much time speed and Skip silence saved
you.

Discover suggests books based on what you're listening to, from Audible's
public catalog and what readers are reading on Open Library. You can play a
sample, and keep the ones you like in Want to Listen.

If you sign in with Google, your library follows you to every phone you
sign in on: your places, bookmarks, collections and Want to Listen. You can
also keep your books themselves in your own Google Drive, in a GlassBook
folder. On another phone they play straight away and download as they go,
so they're there offline afterwards.

There's a home screen widget, and holding the app icon gives you Resume,
Want to Listen, Search and Add books. It works with Android Auto and the
lock screen. Without an account, you can save your places, bookmarks,
collections and settings to a backup file and restore it on a new phone.
Books you haven't added there yet pick up where you were as soon as you add
them.

On a phone turned sideways, an unfolded foldable or a tablet, the tabs move
to a rail down the side and the pages use the whole height.

It's in English, Korean, German, Spanish and Dutch.

It's free, and there are no ads. If you'd like to support it, you can
[buy me a coffee](https://buymeacoffee.com/theglassmaker).

## Privacy

Your books, your places and your history stay on your phone unless you sign
in with Google. There are no analytics and there's no GlassBook server.
GlassBook goes online to search Audible's catalog and Open Library for
Discover and Match online, to load covers from them, and to check GitHub for
updates.

If you sign in, your library is kept in a hidden app folder in your own
Google Drive, and with Keep books in Drive on, your audiobook files go to a
GlassBook folder there too. GlassBook can only see the files it made in your
Drive. Signing out removes its access; deleting the GlassBook folder and its
app data in Drive removes what it stored. A backup is a file you save
yourself, wherever you choose. The
[privacy policy](https://anixitea.github.io/glassbook/privacy/) has the
details.

## Android Auto

Since it's installed from GitHub and not the Play Store, Android Auto hides it
until you allow unknown sources. Open Android Auto's settings, tap the version
number about ten times to unlock developer settings, then open the menu in the
top corner, choose Developer settings, and turn on Unknown sources.

## If it crashes

The next time you open GlassBook, Settings has a Crash report row under About.
Tapping Send lets you share the report however you like, by email or in a
[GitHub issue](https://github.com/anixitea/GlassBook-for-Android/issues/new?template=crash-report.yml).
It stays on your device unless you send it, and it's deleted once you do.

## Building it

Open the folder in Android Studio and run it. It needs Android 8.0 or newer.

## License

GlassBook is free software under the GNU General Public License v3.0. You can
use it, change it and share it, as long as what you share stays under the same
license with its source available. The full text is in [LICENSE](LICENSE).

## Credits

The typeface is [Figtree](https://github.com/erikdkennedy/figtree) by Erik
Kennedy, used under the SIL Open Font License (see FIGTREE-OFL.txt).

The Glass look is set in [Inter](https://github.com/rsms/inter) by Rasmus
Andersson, also under the SIL Open Font License (see INTER-OFL.txt). The way
its glass bends what's behind it is adapted from
[Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android), used
under the MIT License (see LIQUID-GLASS-ANDROID-LICENSE.txt).

The Sea Glass look sets its titles in
[Newsreader](https://github.com/productiontype/Newsreader) by Production Type,
also under the SIL Open Font License (see NEWSREADER-OFL.txt). Its glass is
adapted from the [Sea Glass](https://github.com/mttmcknn/sea-glass) library for
Compose, used under the Apache License 2.0 (see SEA-GLASS-LICENSE.txt).

Book details and samples come from Audible's public catalog and
[Audnexus](https://audnex.us), and trending books and some covers from
[Open Library](https://openlibrary.org).
