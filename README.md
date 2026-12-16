# Music Player

A framework-only Android music player by **Masud** (MASUD STUDIO BUILDER).

**Version:** 1.9.0 (versionCode 15)  
**Package:** `com.masud.musicplayer`  
**Min Android:** 7.0 (API 24) • **Target / compile:** Android 14 (API 34)

Music Player is built with plain Android framework APIs only: Kotlin + Android SDK. There is
no AndroidX, no Material library, no Compose, no Glide or Coil, no Media3 / ExoPlayer and no
OkHttp. The `dependencies { }` block is empty on purpose, so the app stays small and the
Termux build script (`build.sh`) keeps working.

Screenshots are not included in this repository.

## Features

### Music library and playback
- Scans songs from MediaStore: All Songs, Albums, Artists, Folders, Playlists.
- Search, multi-select, sort by name / date added / length / artist.
- Favorites, Recently Played, Most Played, Never Played, Recently Added, Unfav list.
- **Unfav**: blocked songs never autoplay. They play only when you tap them, then normal
  playback continues with the next allowed song.
- Hide folders, find duplicate songs, auto rescan when files change.
- Play all / shuffle by song, album, artist, folder or playlist.
- Queue screen with long-press drag reorder and "Play next".
- Fade in / fade out, crossfade (two players), gapless (`setNextMediaPlayer`), sleep timer
  with fade out, ReplayGain normaliser for tagged files.
- Per-song speed and pitch (0.5x to 2.0x) and balance.
- Lyrics: `.lrc` sidecar or embedded USLT / FLAC LYRICS tags, with synced line highlight.
- Tag editor: title, artist, album and cover (saved as an app override for every format and
  a best-effort MediaStore update).

### Sound
- Guarded AudioEffect layer: every effect call is wrapped, a failing effect switches off.
- Equalizer curve you can drag, bass boost, virtualizer, loudness, balance.
- Custom equalizer presets and per-output curves (speaker / wired / Bluetooth).
- Sound bottom sheet from the mini player bar (slide up, dim, back or tap outside to close)
  plus the full sound screen.

### Download music from links (new in 1.9.0)
- Paste a link or share one to the app from any app.
- Recognises **YouTube** (`youtube.com`, `youtu.be`, `music.youtube.com`), **Facebook**
  (`facebook.com`, `m.facebook.com`, `fb.watch`), **Instagram**, **TikTok**, **SoundCloud**,
  **X / Twitter**, and direct audio/video links (`.mp3`, `.m4a`, `.webm`, `.opus`, `.mp4`,
  `.aac`, `.ogg`, `.wav`, `.flac`).
- Resolves a real direct audio stream with plain HTTPS (no external app, no server).
- Quality choice: **Best**, **AAC ~128k**, **Small ~64k** where the site offers them.
- Real download queue: progress bar and big %, downloaded MB / total MB, speed, ETA, Cancel,
  Retry with HTTP Range resume.
- Foreground service (dataSync) with a progress notification that keeps going in the
  background.
- Files are saved to the **Music+** folder as `Title - Artist.m4a` (or the native audio
  format), tagged with title and artist in MediaStore, and added to the library at once.
- A half or cancelled download never enters the library.
- History with Retry and Remove, and a result card with **Play now** and **Add to playlist**.
- Clear one-line error messages for unsupported sites, private links, network errors and
  streams that are protected.

### Design
- Claymorphism theme engine with separate Light and Dark designs: accent colour (presets or
  custom hue), background depth, clay roundness, clay depth and text size.
- **Design Studio** with live preview; every change applies at once.
- Live layered page background on every screen: multi-colour gradient, drifting colour
  blobs, dot texture and a soft vignette that follow the accent and depth sliders.
- Real clay cards (dark lower shadow, light top rim, gradient body, inner gloss), primary
  and secondary gradient pill buttons with pressed states, round clay icon buttons, hero
  play button with halo, ring and gloss, clay chips, seek bars, switches and dialogs.
- Subtle 3D parallax tilt on cards while touched.
- Light animations only: scale, alpha, translation, rotation, colour and gradient; cached
  paints and shaders; tickers stop when a screen is hidden.
- Live opening animation drawn at runtime with Canvas (vinyl, clay mark, bars, particles,
  glow), tap to skip, short when music is already playing.
- Now Playing: spinning vinyl with shadow, idle float when paused, breathing play button,
  gestures (tap = play/pause, swipe left = next, swipe right = previous), landscape layout.
- Optional accent colour from the current album cover, with a smooth colour transition.
- In-app clay snackbar messages instead of plain system toasts.

### Widgets and system
- Small (4x1) and large (4x2) home screen widgets with real controls.
- Media notification and lock screen: large artwork, seek via MediaSession, Bluetooth and
  headset buttons; 1 / 2 / 3 click headset control.
- Basic Android Auto browsing through the framework `MediaBrowserService`.
- Android 14/15 foreground service types (mediaPlayback for music, dataSync for downloads).
- Backup and restore settings / playlists / Unfav / presets into one JSON file.
- Crash log with an 80-line cap at `Download/appcrash.txt`.

## Build with Termux

The project includes `build.sh`, a one-command build for Termux.

1. Install Termux from F-Droid (not the old Play Store build).
2. In Termux run:
   ```bash
   termux-setup-storage
   pkg install git
   git clone <your-repository-url> music-player
   cd music-player
   bash build.sh
   ```
3. The script installs the needed packages (`openjdk-17`, `aapt2`, `unzip`, `wget`), downloads
   Android command-line tools, platform 34 and build-tools 34.0.0 if they are missing,
   downloads Gradle 8.2, builds the debug APK and copies it to `Download/`.
4. The APK is also at `app/build/outputs/apk/debug/app-debug.apk`.

Requirements: Android SDK platform 34, build-tools 34.0.0, Gradle 8.2, JDK 17, `aapt2`
override (the script passes `-Pandroid.aapt2FromMavenOverride`). On a PC use the same Gradle
and SDK with `gradle assembleDebug`.

The debug APK is signed with the debug key and is fine for personal use. For a release
build, make your own keystore and keep it private. No keystore or password is stored in
this repository.

## Project structure

```
build.sh                      Termux one-command build
README.md
.gitignore
BUILD-REPORT.txt              Build report for every version
app/
  build.gradle.kts            versionCode 15, versionName 1.9.0, empty dependencies
  src/main/
    AndroidManifest.xml
    java/com/masud/musicplayer/
      MainActivity.kt         Tabs, mini player, sound bar, share entry
      Tabs.kt                 Home, Library, Playlist, Settings tabs
      Player.kt               MediaPlayer engine, fades, crossfade, gapless, Unfav skip
      PlaybackService.kt      Foreground playback service, MediaSession, Android Auto browser
      AudioFx.kt              Safe AudioEffect layer, presets, output profiles
      NowPlayingActivity.kt   Now Playing screen and gestures
      LinkDetector.kt         Link recognition, format picker, title cleaning (pure Kotlin)
      DownloadEngine.kt       YouTube / Facebook / Instagram / TikTok / SoundCloud / X resolver
      Downloads.kt            Download queue, resume, MediaStore save
      DownloadService.kt      Foreground dataSync service with progress notification
      DownloadActivity.kt     Download screen and history
      ThemeManager.kt         Clay theme engine
      ClayBackdropDrawable.kt Live layered page background
      AuroraView.kt           Accent aurora
      ClayMotion.kt           Spring motion and parallax
      ClaySnack.kt            In-app snackbar
      DesignStudioActivity.kt Design Studio and live preview
      ...                     other screens (equalizer, tags, lyrics, queue, unfav, widgets...)
    res/                      layouts, drawables, themes, widgets
```

## Permissions and why

| Permission | Why |
|---|---|
| `INTERNET` | Read the link page and download the audio you ask for. |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` (max 32) | Show the music files already on the phone. |
| `WRITE_EXTERNAL_STORAGE` (max 28) | Save downloads to `Music+` on Android 7–9 only. |
| `POST_NOTIFICATIONS` | Show the playback notification, download progress and download complete notices. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep music playing with the screen off. |
| `FOREGROUND_SERVICE_DATA_SYNC` | Keep a download running while the app is in the background. |
| `WAKE_LOCK` | Keep playback alive with the screen locked. |

The app has no analytics, no ads, no accounts and no server of its own. Download links are
sent only to the site you paste.

## Known limits

- **Downloader sites change.** YouTube, Facebook, Instagram, TikTok, SoundCloud and X change
  their pages and protection from time to time. The downloader uses plain HTTPS without a
  JavaScript engine. When a site returns something it cannot read, the card shows the real
  reason and nothing is faked.
  - YouTube: uses the InnerTube player endpoint with the Android VR client, which returns
    direct audio formats (AAC m4a / Opus webm) without a signature step. If YouTube stops
    giving direct URLs to that client, downloads fail with a clear message until the app is
    updated. Streams that need a signature the app cannot decode are skipped, not faked.
  - Facebook: reads public post pages for progressive or DASH audio/video URLs. Private,
    login-only, photo or region-locked posts cannot be fetched.
  - Instagram: reads the public embed page. Private or login-only posts cannot be fetched.
    Posts without audio-only streams save the post's media (m4a).
  - TikTok: reads the public page and oEmbed for the post music / video URL. Protected or
    removed posts fail with a message.
  - SoundCloud: resolves through SoundCloud's public API with the key taken from its own
    page. Go+ only and private tracks cannot be fetched.
  - X (Twitter): best effort through the public embed data. Login-only posts cannot be
    fetched.
  - Direct links: any public `http/https` audio or video file URL. Your link can expire if
    the site uses short-lived signed URLs.
- YouTube / Facebook / Instagram / TikTok / X video sources can contain a video track in an
  MP4 or WebM container. The file is saved under an audio extension and plays as audio in the
  app.
- Downloaded files get their title and artist from the file name and MediaStore tags; the
  app does not rewrite tags inside the audio bytes.
- ReplayGain only changes files that already carry ReplayGain tags. Loudness is not measured.
- `.lrc` lyric files next to songs can be blocked by Android 13+ storage rules; embedded
  lyrics are read when the file path is readable. No online lyrics lookup.
- Notification and lock-screen slider come from the MediaSession state, not a custom
  notification SeekBar.
- Android Auto browsing is basic (Songs, Albums, Artists, Playlists, Favorites). A full car
  interface needs the AndroidX car library, which this project does not use.
- Pull-to-refresh is not used because it needs AndroidX; Library has a **Rescan** button and
  the library also rescans by itself when files change.
- Equalizer bands and effects depend on the phone's audio system. Unsupported effects are
  shown as unavailable instead of dead sliders.
- The debug APK is not Play Store signed.

## Credits

Built by **Masud** (MASUD STUDIO BUILDER) with the Android framework and Kotlin.
Thanks to everyone who tests the app on real phones and reports what breaks.
