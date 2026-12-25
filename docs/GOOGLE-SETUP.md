# Google sign-in: the one-time setup

On a phone GlassBook signs in with Google's Authorization API, the same way
GlassCast does. Nothing goes in the app: Google recognizes it by its package
name and the SHA-1 of the key that signed it. If that setup is missing, the
account card in Settings answers "Google sign-in isn't set up for this build
(code 10)".

A TV can't do that, because the account picker needs a finger. It uses
Google's other way in, the one for TVs: it shows a code, you type the code on
your phone, and Google hands the TV its access. That way in needs a client of
its own, with an ID and a secret that do go into the app (1.5).

## The TV's client: what's left to do

The client exists. I made it on December 25, 2026, in the same project, with
your go-ahead: GlassBook TV, of the type TVs and Limited Input devices. What's
left is getting its file onto the Mac you build on:

1. console.cloud.google.com, the GlassBook project, then Google Auth Platform
   > Clients > GlassBook TV.
2. Download JSON, under its client secret. (If Google only shows the last few
   characters of the secret by then, Add secret makes a new one with a
   Download JSON of its own, and the old one can be disabled.)
3. Leave the file in Downloads, or put it in the GlassBook folder. Its name
   starts with `client_secret`, and the build finds it in either place. It only
   takes a file whose project is GlassBook's, so another app's can lie there
   too.

That's all. If you'd rather type them, two lines in `local.properties` do the
same:

    glassbook.tvClientId=....apps.googleusercontent.com
    glassbook.tvClientSecret=...

Without either the build says so in its output, and the TV simply doesn't
offer Sign in with Google. Neither file goes to GitHub: both are in
`.gitignore`. Someone who takes the app apart can read the ID and the secret,
as they can in every TV app that signs in this way. It can't get at anyone's
account without them typing a code and agreeing.

To check it: on the TV, Settings > Sync > Sign in with Google. If a code and a
square to scan come up, it works.

## What's done

I set this up on your Google account on November 21, 2026:

- A project of its own, GlassBook (`glassbook-515404`), with the Google Drive
  API on.
- The consent screen: External, In production, with the home page, the
  privacy policy, the authorized domain and the permissions below.
- Two Android clients for `com.glassbook.app`: the release key
  (SHA-1 `97:B7:4E:37:13:C2:54:7A:1B:03:27:7C:D9:65:76:6E:4B:29:04:1D`) and
  the debug key (SHA-1 `B1:45:B9:F8:CD:6F:24:61:3C:B8:56:A1:39:BD:A4:5F:41:0B:22:F7`).
- The privacy policy's Google section, Limited Use statement included.

So release and debug builds can sign in as they are. The steps below are
what I did, for if you ever need to do it again, with a new key say.

GlassBook asks for one permission since 1.5. Google lists it as non-sensitive,
so there is no review and no user cap once the app is published:

- `https://www.googleapis.com/auth/drive.file`: the files GlassBook creates
  itself, which is the GlassBook folder in My Drive: the books, the library
  (`GlassBook library.json`), transcripts and covers. GlassBook can't see
  anything else in the Drive. The phones and the TV see the same files because
  their clients are in the same project.

1.3 and 1.4 asked for a second one, `https://www.googleapis.com/auth/drive.appdata`,
for a hidden app folder where the library document lived. Google refuses that
one to TVs, which is why the library moved. Leave it on the consent screen:
1.5 still uses it, on a phone that was given it, to copy the old library and
transcripts over once. It never asks for it.

## In Google Cloud

I'd use a project of its own rather than GlassCast's, so the consent screen
says GlassBook.

1. console.cloud.google.com: create a project, GlassBook.
2. APIs and services > Library: enable the Google Drive API.
3. Google Auth Platform (the OAuth consent screen):
   - Branding: app name GlassBook, your support email, the home page
     `https://theglassmaker.github.io/glassbook/`, the privacy policy
     `https://theglassmaker.github.io/glassbook/privacy/`, and the authorized
     domain `theglassmaker.github.io` (already verified in Search Console for
     GlassCast, so it should go through at once).
   - Audience: External.
   - Data access: add `drive.file` (and `drive.appdata`, for what 1.3 and 1.4
     left).
   - Then Publish app, so it's In production. While it's in Testing, only
     the test users listed there can sign in, and their access lapses after
     seven days.
4. Clients > Create client > Android, for the release build:
   - Package name `com.glassbook.app`.
   - The SHA-1 of the release key:
     `keytool -list -v -keystore "<the .jks in ~/Documents/App Key>" -alias <alias>`
5. Clients > Create client > Android again, for debug and fast builds,
   with the debug key's SHA-1:
   `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`
6. Clients > Create client > TVs and Limited Input devices, for the TV, and
   its JSON as above. The same client does for debug and release builds.

Changes can take a few minutes to reach a phone. If sign-in says code 8 or
10 after that, the package or the SHA-1 doesn't match the build that's
installed.

## The privacy policy

The policy at theglassmaker.github.io/glassbook/privacy/ has a section for this,
since Google checks it. The page has 1.4's text until 1.5 is published. This
is 1.5's:

> If you sign in with Google, GlassBook keeps a copy of your library in a
> GlassBook folder in your own Google Drive, on your phone and on your TV:
> each book's title, author, chapters, where you are in it, your bookmarks,
> collections and the details Match online found, covers you've chosen, your
> transcripts, your Want to Listen list, how long you listened by day, and
> your settings. If you turn on Keep Books in Drive, it also uploads your
> audiobook files there. If you added a Groq or Deepgram key, it's kept with
> the library where only GlassBook can read it, so sharing the folder doesn't
> share the key. GlassBook can only see the files it created (the drive.file
> permission). Nothing goes to any server of mine; there isn't one. Signing
> out in Settings removes GlassBook's access. To delete what it stored, delete
> the GlassBook folder in Drive. Versions before 1.5 kept the library in a
> hidden app folder; if you used one, you can delete that under Drive's
> Settings > Manage apps.
>
> GlassBook's use and transfer of information received from Google APIs
> adheres to the Google API Services User Data Policy, including the Limited
> Use requirements.

The last paragraph is the Limited Use statement Google asks for word for
word.
