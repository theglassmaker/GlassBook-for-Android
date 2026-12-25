# GlassBook

![GlassBook: story time, on a TV and a phone](docs/images/banner.jpg)

GlassBook is an audiobook player for Android phones and TVs. I made it because
I wanted a nice place to listen to the audiobooks I already have as files,
without a subscription. It's the sibling of
[GlassCast](https://github.com/theglassmaker/GlassCast-for-Android), my podcast app,
and the two share the same design.

You can download the latest APK from the
[releases page](https://github.com/theglassmaker/GlassBook-for-Android/releases/latest).
The app checks that page for updates itself, so you only need to install it once.
If you use Obtainium, you can add it there instead.

[<img src="https://raw.githubusercontent.com/theglassmaker/GlassCast-for-Android/main/docs/images/obtainium.png" alt="Get it on Obtainium" height="48">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.glassbook.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Ftheglassmaker%2FGlassBook-for-Android%22%2C%22author%22%3A%22theglassmaker%22%2C%22name%22%3A%22GlassBook%22%7D)

There's more about it, in English and Korean, at
[theglassmaker.github.io/glassbook](https://theglassmaker.github.io/glassbook/).

<p align="center">
  <img src="docs/images/listen.webp" width="24%" alt="Listen Now, with the book you're in the middle of">
  <img src="docs/images/player.webp" width="24%" alt="The player, in the colors of the book's cover">
  <img src="docs/images/book.webp" width="24%" alt="A book's page, tinted by its cover">
  <img src="docs/images/search.webp" width="24%" alt="Search, with the top 20 audiobooks">
</p>

## What it does

Point it at a folder and it finds your books: M4B, MP3, M4A, Opus, FLAC and the
rest. A book split into many files becomes one book. Chapters come from the
file, and a new book gets its cover, description and details from Audible's
catalog by itself when it's plainly the same book. You can pick a different
match, keep your file's own chapter times when you do, or give a book a cover
from your photos.

The player takes its colors from the cover of the book you're listening to,
and so do the mini player and the tab bar.

There are three looks to choose from in Settings. Besides the original one,
there's Sea Glass, where the pages are paper, the titles are set in a serif,
and the buttons are pieces of frosted glass in the colors of your books. And
there's Material Glass, where the pages are flat and full of color, and a
book's page takes two of its cover's colors. Only what floats is glass there:
the tab bar, the mini player and the menus, which bend and blur whatever is
behind them. You can have it frosted, or liquid, which is clearer.

![Material Glass: every book in its own color](docs/images/material-glass-screens.jpg)

![The three looks](docs/images/looks.jpg)

You can put a picture behind the whole app too, in Settings under Appearance.
There are twelve, from lemons and wildflowers to sea glass and dewdrops, and
any of them goes with any look. There's also one that follows the weather where
you are, realistic or drawn, with rain, snow and lightning that move. Or pick
one sky and keep it. The weather only needs a rough area, about 10 km across,
and you can type a city instead of sharing your location.

![Backgrounds and weather behind the app](docs/images/backgrounds.jpg)

You can also pick your own app icon in Settings. There are nineteen, in three
sets that match the looks.

Any book can have a cover of your own, in Settings under Appearance. If you'd
like one that's drawn, GlassBook sends the book's cover to whichever AI app you
use, with a prompt that asks for a flat illustration of it, and you choose the
picture that comes back. Or pick any square picture from your phone that's at
least 600 pixels a side. The whole app takes its colors from it.

Listen Now opens with the book you're in the middle of and the time you have
left. Under it is your daily goal, with your streak (which you can turn off)
and your week (tap a day to see that day), the books you added most recently, and the books you've
saved in Discover. In your library you can group books into collections, the
way you would apps on a home screen, and give a collection a cover from your
photos. Pinch the grid to make the covers bigger or smaller, and sort by
title or author in shelf order, where A, An and The are ignored and an accent
doesn't send an author to the end of the list.

Hold any book, anywhere, for a menu in the cover's colors: play it, mark it
finished or unfinished, move it to a collection, give it a cover, look its
details up again, or take it out of your library. Keep your finger down and
slide to pick, or lift and tap. The book's page and the player have a button
for the same menu. If you'd rather have a book's choices in round buttons
around your finger, turn on Simple Menu.

The clock button opens your history: your week, month or year as tubes that
fill up in the colors of what you listened to, and every book under it, day by
day, with a search. Pick a day to see just that one. It also counts how much
time speed and Skip Silence saved you.

In the player you can jump between chapters, change the speed from 0.5x to
2x, skip silences, boost quiet voices, and set a timer for a number of minutes
or the end of the chapter. Shaking the phone restarts the timer. Slide along
the bar at the bottom to get to your chapters, bookmarks, the transcript,
speed or the timer. Pull the player down and it shrinks back into the mini
player, cover and all, and swiping up on the mini player opens it again.
If you'd rather have less on the screen, Simple Player leaves three big
buttons under the cover.

Discover suggests books based on what you're listening to, from Audible's
public catalog, and Search opens on the top 20 audiobooks right now, overall or
by genre. You can play a sample, and keep the ones you like in Want to Listen.

If you sign in with Google, your library follows you to every phone you
sign in on, and to your TV: your places, bookmarks, collections, the covers
you changed and Want to Listen. You can also keep your books themselves in
your own Google Drive, in a GlassBook folder. On another phone they play
straight away and download as they go, so they're there offline afterwards.

There's a home screen widget, and holding the app icon gives you Resume,
Want to Listen, Search and Add books. It works with Android Auto and the
lock screen, where the two buttons beside play are back and forward by your
skip amount rather than previous and next track. In the car you get the
chapter buttons as well, and speed.

Without an account, you can save your places, bookmarks, collections and
settings to a backup file in Settings, Sync & Backup, and restore it on a new
phone.
Books you haven't added there yet pick up where you were as soon as you add
them.

On a phone turned sideways, an unfolded foldable or a tablet, the tabs move
to a rail down the side and the pages use the whole height.

You can also move between tabs by putting a finger on the tab bar and
sliding along it.

GlassBook can transcribe a book and show the transcript in the player, lit
word by word as it's read, with search and the book's chapters down the side.
It does it on your phone with a speech model you download once, the chapter
you're in first and the rest of the book while your phone charges, or with
your own Groq or Deepgram key. A book without chapters gets them from the
transcript.

The same APK installs on Google TV and Android TV, where it has its own pages
made for the remote, in all three looks. The backgrounds are there as well,
and the weather. Sign in with Google by scanning a code with your phone, and
the TV picks up where your phone left off. A book you keep in Drive plays
right away. The TV also finds the audiobooks on the TV itself or on a USB
drive in it, with no account. You can read along on the whole screen, and when
you're only listening, the screen goes dark after five minutes until you press
something.

![GlassBook on a TV](docs/images/tv-screens.jpg)

It's in English, Korean, German, Spanish and Dutch.

It's free, and there are no ads. If you'd like to support it, you can
[buy me a coffee](https://buymeacoffee.com/theglassmaker).

## Privacy

Your books, your places and your history stay on your phone unless you sign
in with Google. There are no analytics and there's no GlassBook server.
GlassBook goes online to search Audible's catalog for Discover, Search and
Match online, to get Apple's list of the top audiobooks, to load covers, to
download a speech model when you ask for one, to check GitHub for updates, and,
if you pick the weather as your background, to ask Open-Meteo what it's like in
a rough area around you, about 10 km across.

If you sign in, your library is kept in a GlassBook folder in your own Google
Drive, and with Keep Books in Drive on, your audiobook files go there too.
GlassBook can only see the files it made in your Drive. Signing out removes
its access; deleting the GlassBook folder removes what it stored. (Until 1.4
the library was in a hidden app folder. 1.5 copies it over the first time it
syncs.) A backup is a file you save yourself, wherever you choose.

If you transcribe on your phone, the audio never leaves it. If you transcribe
with a service, a chapter's audio goes to the service you chose, with your
key, and nowhere else. Transcripts are kept on your phone and, if you're
signed in, in the same GlassBook folder in your Drive. They're never shared.
Your key is encrypted on your phone. It goes to your Drive along with your
library, where only GlassBook can read it, so your other phones and your TV can
use it too. The
[privacy policy](https://theglassmaker.github.io/glassbook/privacy/) has the
details.

## Android Auto

Since it's installed from GitHub and not the Play Store, Android Auto hides it
until you allow unknown sources. Open Android Auto's settings, tap the version
number about ten times to unlock developer settings, then open the menu in the
top corner, choose Developer settings, and turn on Unknown sources.

## If it crashes

The next time you open GlassBook, Settings has a Crash Report row under About.
Tapping Send lets you share the report however you like, by email or in a
[GitHub issue](https://github.com/theglassmaker/GlassBook-for-Android/issues/new?template=crash-report.yml).
It stays on your device unless you send it, and it's deleted once you do.

## Building it

Open the folder in Android Studio and run it. It needs Android 8.0 or newer.
Signing in with Google only works in builds signed with my key, and on the TV
it needs a client of your own ([docs/GOOGLE-SETUP.md](docs/GOOGLE-SETUP.md)).
Everything else works without either.

## License

GlassBook is free software under the GNU General Public License v3.0. You can
use it, change it and share it, as long as what you share stays under the same
license with its source available. The full text is in [LICENSE](LICENSE).

## Credits

The typeface is [Google Sans Flex](https://github.com/googlefonts/googlesans-flex)
by Google, used under the SIL Open Font License (see GOOGLE-SANS-FLEX-OFL.txt).
The Original look has it bold and crisp, and the Material Glass look has it
lighter, with the ends of its letters rounded.
Google Sans is a trademark of Google; GlassBook isn't affiliated with Google.

The Sea Glass look sets its text in [Figtree](https://github.com/erikdkennedy/figtree)
by Erik Kennedy, also under the SIL Open Font License (see FIGTREE-OFL.txt),
its titles in [Newsreader](https://github.com/productiontype/Newsreader) by
Production Type, under the same license (see NEWSREADER-OFL.txt), and Korean
ones in [Noto Serif KR](https://github.com/notofonts/noto-cjk) by Google and
Adobe (see NOTO-SERIF-KR-OFL.txt). Its glass is adapted from the
[Sea Glass](https://github.com/mttmcknn/sea-glass) library for Compose, used
under the Apache License 2.0 (see SEA-GLASS-LICENSE.txt).

The Material Glass look started from [Rikin Marfatia](https://x.com/heyrikin)'s
[Material Glass](https://github.com/Rahkeen/MaterialGlass), his blend of
Material 3 Expressive and glass. GlassBook has its own code for it.

Most of the Material Glass look's symbols are
[Material Symbols](https://github.com/google/material-design-icons) by Google,
used under the Apache License 2.0 (see MATERIAL-SYMBOLS-LICENSE.txt). The way
its glass bends what's behind it is adapted from
[Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android), used
under the MIT License (see LIQUID-GLASS-ANDROID-LICENSE.txt).

The weather is from [Open-Meteo](https://open-meteo.com), whose data is offered
under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Its list of
cities is based on [GeoNames](https://www.geonames.org).

Transcribing on the phone uses
[sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) by the k2-fsa project,
used under the Apache License 2.0 (see SHERPA-ONNX-LICENSE.txt). Its models
are downloaded from Hugging Face when you ask for them, each under its own
license: Moonshine by Useful Sensors, Parakeet by NVIDIA, Whisper by OpenAI
and SenseVoice by FunAudioLLM, with Silero VAD to find the speech.

Book details and samples come from Audible's public catalog and
[Audnexus](https://audnex.us), and the best sellers are ranked by Apple's public
audiobook chart. Books saved to Want to Listen from Open
Library's trending list before 1.4 still load their covers from
[Open Library](https://openlibrary.org).
