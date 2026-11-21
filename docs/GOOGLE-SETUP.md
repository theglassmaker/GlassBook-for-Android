# Google sign-in: the one-time setup

GlassBook 1.3 signs in with Google's Authorization API, the same way
GlassCast does. Nothing goes in the app: Google recognizes it by its package
name and the SHA-1 of the key that signed it. If that setup is missing, the
account card in Settings answers "Google sign-in isn't set up for this build
(code 10)".

## What's done

I set this up on your Google account on November 21, 2026:

- A project of its own, GlassBook (`glassbook-515404`), with the Google Drive
  API on.
- The consent screen: External, In production, with the home page, the
  privacy policy, the authorized domain and the two permissions below.
- Two Android clients for `com.glassbook.app`: the release key
  (SHA-1 `97:B7:4E:37:13:C2:54:7A:1B:03:27:7C:D9:65:76:6E:4B:29:04:1D`) and
  the debug key (SHA-1 `B1:45:B9:F8:CD:6F:24:61:3C:B8:56:A1:39:BD:A4:5F:41:0B:22:F7`).
- The privacy policy's Google section, Limited Use statement included.

So release and debug builds can sign in as they are. The steps below are
what I did, for if you ever need to do it again, with a new key say.

GlassBook asks for two permissions, and Google lists both as non-sensitive,
so there is no review and no user cap once the app is published:

- `https://www.googleapis.com/auth/drive.appdata`: the hidden app folder in
  the account's Drive, where the library document lives
  (`glassbook-library.json`).
- `https://www.googleapis.com/auth/drive.file`: the files GlassBook creates
  itself, which is the GlassBook folder in My Drive and the books in it.
  GlassBook can't see anything else in the Drive.

## In Google Cloud

I'd use a project of its own rather than GlassCast's, so the consent screen
says GlassBook.

1. console.cloud.google.com: create a project, GlassBook.
2. APIs and services > Library: enable the Google Drive API.
3. Google Auth Platform (the OAuth consent screen):
   - Branding: app name GlassBook, your support email, the home page
     `https://anixitea.github.io/glassbook/`, the privacy policy
     `https://anixitea.github.io/glassbook/privacy/`, and the authorized
     domain `anixitea.github.io` (already verified in Search Console for
     GlassCast, so it should go through at once).
   - Audience: External.
   - Data access: add `drive.appdata` and `drive.file`.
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

Changes can take a few minutes to reach a phone. If sign-in says code 8 or
10 after that, the package or the SHA-1 doesn't match the build that's
installed.

## The privacy policy

The policy at anixitea.github.io/glassbook/privacy/ has a section for this,
since Google checks it. It's along these lines:

> If you sign in with Google, GlassBook keeps a copy of your library in a
> hidden app folder in your own Google Drive: each book's title, author,
> chapters, where you are in it, your bookmarks, collections and the details
> Match online found, your Want to Listen list, and your settings. If you
> turn on Keep books in Drive, it also uploads your audiobook files and
> covers to a GlassBook folder in your Drive. GlassBook can only see the
> files it created there (the drive.file permission). Nothing goes to any
> server of mine; there isn't one. Signing out in Settings removes
> GlassBook's access. To delete what it stored, delete the GlassBook folder
> in Drive, and remove GlassBook's hidden app data under Drive's Settings >
> Manage apps.
>
> GlassBook's use and transfer of information received from Google APIs
> adheres to the Google API Services User Data Policy, including the Limited
> Use requirements.

The last paragraph is the Limited Use statement Google asks for word for
word.
