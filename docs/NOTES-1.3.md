# GlassBook 1.3

These are your notes on 1.2: the panel, Listen Now, the rail's cover, Google
sign-in with your books in Drive, the app icon's shortcuts, the tab bar in
dark mode, and a short welcome for new users. Version 1.3, versionCode 16.

It type-checks clean against your Mac's libraries, Google's sign-in library
and WorkManager included, and passes the checks in `tools/`. I haven't built
it with Gradle or run it on a phone, so if the build stops, send me the log.

Google sign-in is set up. I made a GlassBook project in Google Cloud on your
account, added your release key and your debug key, and published it, so
anyone can sign in, not only test users. docs/GOOGLE-SETUP.md has what I did.

## The panel

I stopped tuning my own version and copied GlassCast's code, from the
GlassCast you sent, line for line: how a drag moves the panel, how a release
decides open or closed, and the spring it settles on.

Here's why mine felt wrong even after it was slowed down. When you let go,
1.1 and 1.2 measured how fast your finger was moving and carried that speed
into the settle, on a softer spring. So a quick flick shot the panel ahead
faster than your finger had been going, and then the soft spring dragged out
the end. It was snappy at the start and slow at the finish, which reads as
unnatural. GlassCast settles from rest on a firmer spring, so it eases out of
your hand and lands with a small bounce. That's what's in 1.3, for pulling
the panel up and down and for pulling the player down to close it.

## Sideways: the cover at the foot of the rail

That was a bug. In 1.2 the cover sat in a round progress ring drawn in the
tab bar's text color, which is white. On a light page that's white on white,
so all you saw was a square cover. I also hadn't given it the bubble's shape.

Now it's the same bubble the mini player turns into when you hold the phone
upright: the cover cut to the scalloped shape, turning slowly while it plays,
with the chapter's progress running round a ring of the same shape in the
cover's colors. In Sea Glass it's the worn pebble with its shadow. The play
button stays under it, a pebble of the cover's glass in Sea Glass. Tapping
the bubble flies the cover into the player and back out of it, landing on
the same shape.

## Listen Now

Recently added is back, between the goal and Want to Listen. It shows the
six newest books as rows rather than a grid of covers: the cover on the
left, the title, the author and the length, and a play button, each row on
a card in its own cover's color. On a wide screen they're two to a line. If
you have more than six books, See all goes to your Library.

The days under the goal can be tapped now. Tap one, and the big ring and the
line beside it show that day: how long you listened and whether you reached
the goal. The day's name replaces "Today" in your accent color. Tap the same
day again, or today, to go back. Days still to come can't be picked.

## Google sign-in and your books in Drive

Settings now opens with an account card, the way a phone's own Settings
does. Sign in with Google there.

Once you're signed in, your library follows your account. That's each book's
place, bookmarks, collection, the details Match online found, your
collections' covers, Want to Listen and Not interested, and your settings the
first time a phone signs in. It's kept in a hidden app folder in your own
Drive, and it syncs when GlassBook comes to the front or goes to the back (at
most every two minutes), and from Sync now in the account sheet. Removing a
book or a bookmark on one phone removes it on the others.

Under the card is a Google Drive group:

- Keep books in Drive uploads every book on the phone to a GlassBook folder
  in My Drive, a folder per book with its audio files and cover. You can see
  them in Drive like anything else, and they count against your storage.
  Uploads go one book at a time, in 8MB pieces, and carry on with the app
  closed. A dropped connection picks up where it stopped rather than from
  the start. The row says what's uploading, how far along it is, and how
  many are left.
- Wi-Fi only holds uploads, and the downloads below, for Wi-Fi. It's on to
  start.

On another phone signed in to the same account, those books show up in the
library after a sync, with a small cloud in the corner of the cover. They
play straight away: what you hear is fetched from Drive and kept as it plays,
and the whole book downloads alongside, so after a while it's on the phone
and plays offline. The cloud fills with a ring as it downloads, and goes once
it's all there. Holding one of those books in Library offers Download, or
Remove download to free the space (it streams from Drive again next time).

When you remove a book that's in Drive, the sheet has a second button,
Remove and delete from Drive, which moves its folder to Drive's bin.

GlassBook can only see what it put in Drive (Google's drive.file
permission), so files you add to the GlassBook folder yourself won't appear.
Signing out leaves your library on the phone and your books in Drive. Books
that came from Drive keep what's downloaded but can't stream until you sign
in again.

Uploads and downloads show a quiet notification if notifications are
allowed. GlassBook doesn't ask for that permission.

## The app icon's shortcuts

Hold GlassBook's icon on the home screen for four shortcuts, each with a
white glyph on the icon's orange:

- Resume plays the book you were last in and opens the player. Where the
  launcher has room, it names the book.
- Want to Listen opens your list.
- Search opens Search.
- Add books opens the Add books sheet.

They follow whichever app icon you've picked in Settings, and they're in the
phone's language like the rest of the app.

## The tab bar in dark mode

This was a setting. In 1.2 the tab bar only went light over a dark page when
Adaptive tab bar was on in Settings, and it was off unless you turned it on.
So in dark mode the bar stayed dark on a dark page. Adaptive tab bar is on
for everyone now, people updating included (the setting moved to a new key,
so the old off doesn't carry over). Turning it off keeps the bar dark
everywhere, as before.

## A welcome

The first time someone opens GlassBook, a few quick pages come up over the
app, with Skip at the top:

- GlassBook, an audiobook player for the books you have.
- Your books: choose a folder, covers found for you, your place kept.
- Sync with Google: what syncs, that books can go in their own Drive, and
  that there's no GlassBook server. Sign in with Google is right there, or
  Not now.
- Free, with no ads: it's made by one person, with Buy me a coffee, and
  Start listening to finish.

Someone updating from 1.2 who already has books only gets the last two, with
"New in 1.3" over the Google page. It shows once either way. Back goes to the
page before.

Signing in from Settings now opens a sheet first with the same three lines
about syncing, then Google's own screens.

## The site and the pictures

The GlassBook page now looks like GlassCast's, with a look of its own: warm
and light where GlassCast's is dark, your screenshots on blurs of themselves,
and an English and a Korean page. It's in docs/site, the same files as the
site's glassbook folder. I'll put it on the site, and GlassBook on the front
page, once the repo and the first release are on GitHub, since the download
buttons point at the release.

The campaign pictures are in Downloads/GlassBook-promos, with a caption file.

## Release notes

GlassBook 1.3

If you enjoy GlassBook, you can support it at buymeacoffee.com/theglassmaker

Update Notes:
- Sign in with Google to keep your library in sync across your phones
- Keep your books in your own Google Drive, and play them on another phone while they download
- Recently added is back on Listen Now
- Tap a day under your goal to see how long you listened
- Hold the app icon for Resume, Want to Listen, Search and Add books
- The player's panel moves the way GlassCast's does
- On a phone turned sideways, what's playing keeps its shape at the foot of the rail
- The tab bar turns light in dark mode, so it's easier to see
- A short welcome for new users
- Bug fixes and improvements

## Worth trying first

- Pull the player's panel up and down, slowly and with a flick.
- Turn the phone sideways with a book playing, in each look.
- Tap the days under your goal.
- Sign in, turn on Keep books in Drive, and watch the row count down. Then
  sign in on the OPPO Pad and play one of the books.
- Dark mode: the tab bar should be light now.
- The welcome: clear GlassBook's storage on a spare phone, or install it on
  the OPPO Pad, to see it in full.
- Hold the app icon.
