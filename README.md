# Nextcloud Kiosk

A minimal Android app: on first launch it asks for your server address,
saves it, then always opens straight into a fullscreen WebView pointed at
that address -- status bar and nav bar hidden, back button trapped inside
the page, screen pinned so it can't be swiped away like a normal app.

## How to build it

1. Install **Android Studio** (free, from developer.android.com) on a
   PC/laptop if you don't already have it.
2. Open Android Studio -> **File > Open** -> select this `NextcloudKiosk`
   folder.
3. It will say the project is missing a Gradle wrapper -- click
   **"OK" / "Use Gradle wrapper"** when prompted, or just let it sync with
   Android Studio's bundled Gradle. Wait for the sync to finish (it needs
   internet the first time, to download Gradle/Kotlin/AndroidX).
4. Plug your phone in (USB debugging enabled) or use an emulator, then hit
   the green **Run** button.
5. The app installs and launches, asking for your server address the first
   time.

Once you're happy with it, use **Build > Generate Signed Bundle / APK** to
get an installable `.apk` you can side-load onto the phone directly,
without needing Android Studio there every time.

## How it behaves

- **First launch:** asks for your Nextcloud URL (e.g.
  `https://kamikaze.tail4bccca.ts.net:8443`), saves it locally, then loads it.
- **Every launch after that:** skips straight to the saved URL.
- **Fullscreen:** status bar and navigation bar are hidden; the app also
  calls `startLockTask()` to pin itself on screen (same mechanism as
  Android's "screen pinning" feature), so swiping to recents or pressing
  Home won't normally kick you out.
- **Back button:** only moves backward through the page's own history
  (e.g. out of a folder in the Files app). If there's no history, the
  button does nothing -- it never closes the app or exits to the home
  screen.
- **Getting out / changing the server:** press and hold anywhere on the
  screen for 3 seconds. A small menu pops up letting you change the saved
  server address or exit the app properly. This is deliberately hidden
  from casual use.

## About the certificate

Since your Nextcloud is served over HTTPS with Caddy's self-signed local
certificate, the app's `network_security_config.xml` is set to trust
**user-installed** certificates too (Android apps ignore those by default).
This only works if you've already installed Caddy's `root.crt` as a
trusted certificate on this same phone -- which you already did earlier
for Brave to accept it. If you install this app on a *different* device,
you'll need to install that same `root.crt` there too, the same way.

## If `startLockTask()` doesn't pin on your device

Some phone manufacturers restrict apps from self-pinning. If that happens,
everything else (fullscreen, saved URL, trapped back button) still works
-- you'll just be able to leave via the Recents/Home gesture instead of
needing the long-press menu. You can also manually enable Android's
built-in **screen pinning** (Settings > Security > "Pin apps" /
"App pinning") and pin the app yourself from the Recents screen for the
same lockdown effect.
