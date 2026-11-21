# GlassBook 1.1

These are the fixes from your notes on 1.0, the two recordings and the three
screenshots. The version is 1.1, versionCode 14.

I type-checked the whole app with the Kotlin compiler against the libraries
from your Mac's Gradle cache, and it came out clean. The seven checks in
`tools/` pass too. I haven't built it with Gradle or run it on a phone. If the
build stops, send me the log.

## The lag

I can't profile the app from here, so I read through the code looking for
anything that matched what you described: scrolling is fine, but everything
else is choppy. I found two causes and fixed both.

The first is the refresh rate. 1.0 asked for your screen's fastest rate once,
when the app opened, and never asked again. GlassCast asks again every time
you come back to the app, and that's on purpose: skins like HyperOS can quietly
drop an app back to 60Hz, for example after a trip to the notification shade.
That would explain exactly what you saw. Touching the screen raises the rate
by itself, which is why scrolling felt fine. Everything that moves on its own,
like page changes, the player opening and the panel settling, would have run
at 60. GlassBook now asks again on every return to the app. On Android 15 and
up, it also marks the part of the screen that actually draws as wanting a high
frame rate.

The second cause only happens while a book is playing. Every five seconds the
app saves your place, and each save rewrote the whole library, every chapter of
every book, on the same thread that draws the screen. That was a small stutter
every five seconds in whatever was moving. The save now happens in the
background. A related problem was the open player and the top level of the app
redoing themselves on every save, even though neither uses the saved place.
They don't anymore.

If it still feels choppy, turn on Show refresh rate in Developer options and
record the screen while moving around. Then I'll know whether it's sitting at
60 or something else is slow.

## The player's panel

I found two problems behind the jerkiness.

First, when the panel was 40% open, 1.0 removed the full player's extras: the
bookmark button, the chapter line, the times, previous and next, and the volume.
On the way back down it built them all again. That cost a frame or two at the
same point of every pull, in both directions, which is the stall and jump you
can see in your recording. Now they stay in place and simply fade, the way
GlassCast's do.

Second, when you let go, the app worked out how fast your finger was moving as
if the screen ran at 60Hz. Then it threw that speed away, and the panel started
again from a standstill. On a 120Hz screen that halved every flick, so a quick
pull often didn't count as one. Now the real speed is measured and carried into
the settle, so the panel keeps going the way your finger sent it.

The strip's label also changed. Its "July 21... / Chapter 4 of 90" used to
swap for "Chapters" in a timed fade once the panel passed halfway. The fade ran
on after the panel had landed, and it's what overlapped the cover in your
recording. Now the two lines trade places as you drag.

## Sideways

In widescreen the controls needed 318dp of height above the strip, and a phone
on its side has about 400dp in total. The title ended up under the status bar
and the handle sat on the chapter line. I've done what GlassCast does: on a
phone turned sideways the volume row goes (the phone's own buttons are right
there), the transport is a little shorter, the gaps tighten, and the controls
center in the space. When you pull the panel up, its header moves up into the
handle's place and the handle fades out.

## Play and pause

The big card on Listen Now, the Continue listening rows, and the play buttons
on covers in Library, Recently added and collections now show pause while that
book is playing. On the book that's loaded, the button plays and pauses where
you are, like the mini player's does. On any other book, play starts it and
opens the player, as before.

## Holding a book on Listen Now

Holding the big card or a Continue listening row opens a menu with two
options:

- Mark as finished moves the book's place to the end, so it leaves Continue
  listening.
- Remove from Continue Listening takes it off the list but keeps your place.
  The book comes back the next time you play it.

Either way it also leaves Continue listening in Android Auto.

## The Library menu

The menu looked off because 1.0 had two versions of the sheet, an older one
that adds its own margins and a newer one that doesn't. The app quietly picked
the older one for sheets made for the newer one, so their margins doubled and
everything sat small in the middle. That was also the source of the empty
space under Remove from library. Now there's only one.

The menu also has a new look, the same as the one on Discover when you hold a
book: the book large at the top, then a card of rows with colored icons, with
Remove from library in red. The collection menu and Move to collection match
it. The app icon picker, the color picker, the update sheet and the remove
confirmation had the same doubled margins, and they're back to how they were
meant to look.

## The description

The area you tap to expand a description was cut to rounded corners right at
the edge of the text. That shaved the corners off the first and last lines.
The tap highlight now has room around the text, and store pages got the same
fix.

The small line under the title on book pages also no longer splits a length
across two lines, like the "7H" and "20M" in your screenshot.

## Icons

Glass and Prism now have a white glass headphones-and-book, with a soft
shadow under it and light along its top edges. It's the same size and in the
same place as before.

## Also

- "Not interested" and the chapter count on book pages weren't translated.
  They are now.
- GlassCast measures a flick the same 60Hz way. If you want, the
  `detectVerticalFling` function in PlayerPanel.kt drops straight into
  GlassCast's player.

## Release notes

GlassBook 1.1

If you enjoy GlassBook, you can support it at buymeacoffee.com/theglassmaker

Update Notes:
- Smoother animations, especially on 90, 120 and 144Hz screens
- Pulling the player's panel up and down is smooth, and it carries on at the speed you let go
- The player fits a phone turned sideways
- Play buttons on Listen Now and in the library turn to pause while that book is playing
- Hold a book on Listen Now to mark it finished or remove it from Continue Listening
- A cleaner menu when you hold a book or a collection in the library
- White headphones and book on the Glass and Prism icons
- Book descriptions are no longer cut off at the corners
- Bug fixes and improvements

## Worth trying first

- Move around with Show refresh rate on: switch tabs, open a book, open the
  player, pull the panel. It should stay at your screen's top rate.
- Pull the panel slowly and quickly, up and down, and flick it.
- Turn the phone sideways with the player open, then pull the panel up.
- Play a book from the Listen Now card, then pause it from the card.
- Hold a Continue listening row and remove it, then play that book again.
- Hold a book in Library, then open Move to collection.
