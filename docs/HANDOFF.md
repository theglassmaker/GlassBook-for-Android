# GlassBook: notes for the next chat

Written November 21, 2026, with 1.3 (what changed is in docs/NOTES-1.3.md,
1.2 in docs/NOTES-1.2.md, 1.1 in docs/NOTES-1.1.md, 1.0, GlassCast 2.2
parity, in docs/NOTES-1.0.md). Upload GlassBook.zip; it unpacks to
`GlassBook/`. The zip is made with `git archive`, so it carries no history:
run `git init` and commit once after unpacking, before changing anything.

## How we work

- Jonathan builds in Android Studio and runs it on a Xiaomi 17 Pro Max
  (HyperOS) and an OPPO Pad mini. Smoothness is judged on `fast` or `release`.
- American spelling. No explanatory text in the UI. Cider is the design
  reference. Explain a bug's cause plainly, then fix it.
- README and release notes in plain first person, no bold, no marketing words,
  no em dashes. Release notes: "GlassBook X.Y", "Update Notes:", short
  bullets, ending with "Bug fixes and improvements".
- Decisions that stand: speed
  presets 0.5 to 2 with a slider, "Timer" not "Sleep", chapter rows as
  `3m26s (12:29-16:06)`, no "Now playing" label, the opening mark rather than
  the page flip, no custom notification buttons.
- From his notes on 0.5: no sideways carousels (pages scroll up and down),
  no pull-down gestures that open or do things, the icon glyph at 75% of the
  visible icon (54% was "way too zoomed out"), the mini player card stops at
  the card (no tail behind the tab bar), Bookmarks as their own panel tab.
- From his notes on 0.6: Settings is a tab (fifth), not a sheet, with no
  icon-and-name header; shake to restart only in the player's Timer tab;
  nothing behind the tab bar or the mini player card takes taps; the bottom
  blur only as tall as the chrome; Want to Listen (`data/Wishlist.kt`) on
  Discover and store pages; Discover's refresh deals new picks rather than
  refetching.
- From his notes on 0.7: Search never opens the keyboard by itself; holding
  a store cover opens a menu (Want to Listen, Not interested), and hidden
  books can be brought back in Settings; Want to Listen is a page from a
  bookmark button beside Discover's refresh, not a section on Discover; text
  over a cover's blur takes its color from the cover's measured tone
  (`rememberCardInk`, `rememberHeaderInk` in Artwork.kt), not the theme.
- From his notes on 1.0: smoothness matters most (he judges on a 120Hz
  HyperOS phone); the player's panel should move like GlassCast's; play
  buttons show pause on the book that's playing and play/pause it in place;
  holding a book on Listen Now offers Mark as finished and Remove from
  Continue Listening; menus that are about one book use the Discover hold
  menu's build (SheetHeader, then a SettingsGroup of GroupRows with badges);
  the Glass and Prism icons have a white glyph.
- From his notes on 1.1: the panel's bounce is right but it was too
  quick (now PanelSpring, stiffness 150); Listen Now must not feel like a
  second Library (he chose a daily goal with streak, and Want to Listen;
  Recently added left it); new books match online by themselves, with the
  manual search and a cover from photos to override; the sideways layout
  should work for foldables too (the rail). He wants Google sign-in with
  books kept in a GlassBook folder in his own Drive (drive.file), metadata
  synced, and books playing while they download on other phones. That's
  1.3.
- From his notes on 1.2: the panel still felt wrong, so it's GlassCast's
  code now, verbatim (see below); Recently added came back to Listen Now,
  between the goal and Want to Listen, as rows in each cover's color; the
  goal's days can be tapped; the rail's now-playing must keep the bubble's
  shape (cookie, or Sea Glass's pebble) with the play button under it;
  launcher shortcuts (Shortcuts.kt).
- 1.0 brought GlassBook up to GlassCast 2.2: the three looks (Original, Sea
  Glass, Glass) on every screen, the icon picker, collections, grid size with
  pinch, History and the week, the backup file, the widget, and ko/de/es/nl.
  The TV app was left out on purpose (Google sign-in came in 1.3). Shared pieces
  (`ui/seaglass`, `ui/liquid`, Glass, TabBar, MiniPlayer, Toast, sheets) are
  GlassCast's with the package renamed; port fixes between the two apps.
- All UI text goes through `tr()`, with a row in docs/translations.txt
  (English || 한국어 || Deutsch || Español || Nederlands). Run
  `python3 -I tools/l10n.py` after adding rows, and `--check` to list missing
  ones.
- Goodreads has had no public API since 2020. Recommendations, store search
  and samples come from Audible's public catalog (`data/Catalog.kt`), what
  readers are reading from Open Library's trending list, and each store page
  links out to Goodreads.

## Things that cost frames before (1.1)

- Ask for the high refresh rate on every resume and focus, never once:
  skins can drop the app to 60Hz, and only touch raises it by itself.
- LibraryStore writes on its own thread. Don't build the library's JSON
  on the main thread; a playing book saves its place every five seconds.
- Don't take things out of the composition at a threshold of a drag or an
  animation (1.0's `fadedOut` in the player): fade them in their layer.
- The open player gets a book that ignores the saved place (GlassBookRoot),
  and the activity collects only the cover path. Keep it that way.
- The player's panel and drag-to-close are GlassCast's code line for line
  (1.3, at his request): the last drag delta times 60 as the release speed,
  1200 to count as a flick, and `spring(0.82, 380)` from rest. 1.1 and 1.2
  measured the fling with a VelocityTracker and carried it into a softer
  spring, and it never felt like GlassCast. Change the two apps together or
  not at all.
- There is one GlassSheet (GlassSheet.kt). `padded = true` for content that
  doesn't set its own margins. 1.0 had a second one in Sheets.kt, and
  overload resolution picked it silently for sheets written for the first.

## Before packaging

The sandbox can't reach Google's Maven, so there is no Gradle build here.
Run the seven checks in `tools/` (see tools/README.md), with kotlinc 2.0.21
from GitHub releases, and the type check (`sh tools/typecheck/typecheck.sh`),
which compiles the app with the Compose plugin against jars copied from the
Mac's Gradle cache (see tools/typecheck/README.md). Compare imports by whole line, replace identifiers with
word boundaries, and check new library calls against the library's source
(Media3 1.5.1 and Haze 1.3.1 clone fine from GitHub).

Package with `git archive --format=zip --prefix=GlassBook/ -o GlassBook.zip HEAD`
after committing.

## Map

- `GlassBookApp`: the stores, the player connection, the updater, and
  (lazily) `account` and `drive`.
- `data/`: `LibraryStore` (JSON in SharedPreferences, loaded off the main
  thread), `Settings`, `CoverStore` (decoded covers, cached by path and size),
  `CoverProvider` (content:// covers for the car and the lock screen),
  `Importer`, `MetadataReader`, `Mp4Parser`, `Audnexus`, `Catalog` (the
  store: Audible search, details, similar books, author, best sellers,
  genres; Open Library trending; cached in memory for half an hour),
  `Wishlist` (Want to Listen as JSON, and the Not interested keys, in
  SharedPreferences).
- `player/`: `PlaybackService` (MediaLibraryService, audio chain, positions,
  sleep timer, Android Auto tree), `BookPlayer` (skip amounts and chapter
  stepping for every surface), `PlayerConnection` (the app's StateFlows,
  restore, reconnect), `BookItems`, `SleepTimer`, `VoiceLevel`,
  `ShakeDetector`, `SamplePlayer` (store samples on a separate ExoPlayer).
- `ui/`: `GlassBookRoot` (five tabs, a page stack per tab, chrome,
  sheets), `Artwork` (the palette; takes a file path or a URL), `MiniPlayer`,
  `TabBar`, `PlayerScreen`, `PlayerPanel`, `BookScreen`, `LibraryScreen`,
  `HomeScreen`, `DiscoverScreen` (and `DiscoverModel`, kept by the root),
  `SearchScreen`, `StoreBookScreen`, `StoreUi` (store tiles, rows, the sample
  button, `LibraryIndex`), `SettingsScreen` (the Settings tab, the Add books
  and Remove from library sheets),
  `Sheets`, `UpdateSheet`, and the shared pieces (`Glass`, `Components`, `Toast`,
  `Skeletons`, `SwipeActions`, `ButtonGroup`, `WavySlider`, `CookieShape`,
  `SharedElements`, `SoftBitmaps`, `FrameClock`, `Haptics`, `ThinSlider`).
- Covers fly between pages by key (SharedElements.kt). Every tile is always
  a shared element (`flightSource`); its key is `slotKey(id, slot)`, which
  includes the tab and the page's depth in its stack, so no two pages share a
  tile key. A tapped tile writes its key to `CoverFlight.key`; the root keeps
  it in the pushed `Page`, and the page header uses it (`flightTarget`).
  Don't attach a tile's shared element only on tap: it has no starting
  bounds in that frame and the cover jumps (0.7 did this).
- The bottom chrome renders in the shared-transition overlay above flying
  covers during page changes (`renderInSharedTransitionScopeOverlay`, driven
  by the page `Transition`), never during the player's transition.
- `update/AppUpdater`: GitHub releases from anixitea/GlassBook-for-Android.
- 1.0 additions: `ui/Collections.kt` (collections, `GridMorph`, pinch, the
  Library hold menu; collections live on `Book.collection` by name, their
  covers in `data/CollectionArt`), `ui/PageLooks.kt` (Sea Glass page wash and
  page buttons), `ui/HistorySheet.kt` with `data/ListenStats` (sampled by the
  playback service), `data/Backup.kt` and `data/SavedBook.kt` (the backup
  file; books not on the phone yet wait in `LibraryStore.pending()`),
  `ui/BackupSettings.kt`, `widget/NowPlayingWidget`, `data/AppIcons`
  (launcher aliases in the manifest), `data/ImageStore` (replaces Coil).
- 1.3 additions: `data/GoogleAccount.kt` (sign-in with the Authorization
  API, scopes drive.appdata and drive.file, the library document
  `glassbook-library.json` in appDataFolder, merge with removal tombstones),
  `data/DriveStore.kt` (the GlassBook folder, resumable uploads in 8MB
  pieces with sessions kept in prefs), `sync/DriveUploadWorker.kt`
  (WorkManager, dataSync foreground), `player/DriveMedia.kt` (books from
  Drive have `gdrive://<id>` sources; a no-evict SimpleCache shared by the
  player and Media3's DownloadManager; `DriveDownloadService` with no
  scheduler), `ui/GoogleSettings.kt` (account card, Drive group, account
  sheet), `Shortcuts.kt`, `RailBubble` in SideRail.kt, `RecentRow` in
  HomeScreen.kt, `ui/Onboarding.kt` (the welcome, an overlay in
  GlassBookRoot until `Settings.introSeen`; `SyncPoints` and
  `SyncIntroSheet` are shared with the account card). Adaptive tab bar is
  on by default from 1.3 (key `adaptive_tab_bar_v2`). Google's side is done
  (project `glassbook-515404`, In production): docs/GOOGLE-SETUP.md.
- The site: docs/site is the same files as the `glassbook/` folder of
  anixitea/anixitea.github.io (its own light campaign look, English and
  Korean, screenshots in `shots/`). This session can't push to the site
  repo; it uploads through GitHub's upload page in Jonathan's Chrome, with
  files built in the page by script, and once the GlassBook repo is public
  with files in it, the page can fetch them from raw.githubusercontent.com
  (github.com allows that fetch). Still to do when the first release is up:
  put docs/site on the site and add GlassBook to the front page
  (`index.html`, an `.app` entry like GlassCast's, "An audiobook player for
  Android").
- 1.2 additions: `ui/ListenGoal.kt` (goal card and sheet; streaks in
  `ListenStats.goal`), `ui/SideRail.kt` with `isWideLayout` and
  `isShortLandscape` in Glass.kt (`ContentMaxWidth` is a composable getter
  now), `data/BookMatcher.kt` (manual and automatic matching share `apply`),
  `CoverStore.saveFromPhoto`.
- 1.1 additions: `ui/NowPlaying.kt` (`LocalNowPlaying`, `playPauseIcon`),
  `ListenNowMenu` and `SheetHeader` in LibrarySheets.kt, `Book.shelvedAt`
  with `LibraryStore.shelve` and `markFinished`.
- The activity is `GlassBookActivity`; `.MainActivity` is the default
  launcher alias, so existing home screen icons keep working.
  `GlassBookActivity.OPEN_PLAYER` opens the player (the widget and the
  notification use it).
