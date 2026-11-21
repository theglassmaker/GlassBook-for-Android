# GlassBook 1.2

These are your notes on 1.1 and the two recordings. Version 1.2, versionCode 15.

It type-checks clean against your Mac's libraries and passes the seven checks
in `tools/`. I haven't built it with Gradle or run it on a phone, so if the
build stops, send me the log.

Google sign-in and Drive come next, as 1.3. That one is big enough to get its
own round.

## The panel

I kept the bounce and slowed the settle. It now takes about 280ms from rest
to landed instead of about 180ms. The speed your flick carries into it is
capped a little lower too, so a hard flick doesn't race.

## The Glass icon on your home screen

The zip I sent had the white Glass icon, and it's the same image the
launcher uses. So the old one on your home screen is almost certainly the
launcher's saved copy. In Settings > Appearance, switch to another icon and
then back to Glass, and it should redraw. If the picker in Settings shows the
old icon too, the build came from an older copy of the project.

## Listen Now

Recently added is gone from Listen Now. Library already sorts by it. Listen
Now has two new sections in its place.

The first is today's listening, under Continue listening. A ring fills toward
your daily goal, with the minutes in the middle and a check once you reach it.
Beside the ring is your streak, the days in a row you've reached the goal, and
under it is the week as seven small rings. A streak isn't broken until a
whole day goes by without reaching the goal, so in the morning you still see
yesterday's. Tap the card to set the goal, from 10 minutes to 2 hours (30 to
start). The sheet also shows your longest streak. Like History, it only counts
from 1.0 on.

The second is Want to Listen, with the newest four from Discover and See all
for the rest. Holding one opens the same menu as on Discover.

If you have books but haven't started any, the top of the page says Nothing
in progress, with a button to Library.

## Metadata when a book is added

A new book is now matched online by itself. GlassBook searches Audible's
catalog for its title and author, the same search Match online does, and
applies the top result, but only if it's plainly the same book. That means
the title words mostly match, the author shares a name if the file has one,
and a length far off the file's counts against it. If nothing is close
enough, the book stays as the file describes it rather than getting someone
else's cover. A folder of new books is matched one at a time, a moment apart.

There are two ways to change it:

- **Holding a book in Library** now offers Find details online, which is the
  Match online search, and Choose cover, which picks from your photos. The
  photo is turned upright, cut to a square, and kept at up to 1200px.
- **Settings > Library** has a Match new books online switch, on by default,
  in case you'd rather not.

## Sideways and foldables

The tab bar and the mini player took about 170dp off the bottom of a 400dp
tall screen. That's why everything looked squeezed in your recording.

Now, on a phone on its side, an unfolded foldable or a tablet, the tabs move
to a rail down the left side, and pages use the full height. The rail is
icons in a pill the bar's color. What's playing sits at its foot: the cover
in a ring of the chapter's progress, which opens the player when you tap it
and flies there the way the mini player does, with a play button under it.
On a very short screen it keeps only the cover.

The pages adapt too:

- **Covers.** On a phone on its side, covers come smaller and more fit in a
  row, so a row isn't taller than the screen. Content runs wider there as
  well.
- **Book pages.** These are now two panes: the cover, buttons and
  description on the left, and the chapters on the right. That used to
  happen only on tablets.
- **Store pages.** The cover shrinks to leave room for the title.
- **Settings.** It stays a readable column, no wider than 640dp.

The rail uses the bar's colors in every look, Glass included. The Glass
look's liquid capsule is built for a bar across the bottom, so on the rail
it's a plain pill for now.

## Release notes

GlassBook 1.2

If you enjoy GlassBook, you can support it at buymeacoffee.com/theglassmaker

Update Notes:
- Listen Now has a daily listening goal with your streak and your week, and your Want to Listen books
- New books get their cover and details from Audible's catalog by themselves
- Hold a book in your library to find its details online or give it a cover from your photos
- On a phone turned sideways, a foldable or a tablet, the tabs move to a rail down the side
- The player's panel settles a little slower
- Bug fixes and improvements

## Worth trying first

- Turn the phone sideways on each tab, then open a book and the player.
- Add a book or two, and watch the covers and titles change on their own.
- Set a goal, listen past it, and check the ring and the week.
- Hold a book in Library, then Choose cover.
