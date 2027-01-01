# Music Player

A framework-only Android music player by **Masud** (MASUD STUDIO BUILDER).

**Version:** 7.4.0 (versionCode 31)  
**Package:** `com.masud.musicplayer`  
**Min Android:** 7.0 (API 24) • **Target / compile:** Android 14 (API 34)

Music Player is built with plain Android framework APIs only: Kotlin + Android SDK. There is
no AndroidX, no Material library, no Compose, no Glide or Coil, no Media3 / ExoPlayer and no
OkHttp. The `dependencies { }` block is empty on purpose, so the app stays small and the
Termux build script (`build.sh`) keeps working.

## What is new in 7.4.0

Version 7.4.0 is the "Automatic Download Setup Made Simple" update. Downloading a link needs no Python knowledge.

### How it works now

1. Install Termux once on the phone (F-Droid or GitHub release page).
2. Open **Download music** and tap **Auto setup** once. The app sends the setup command to
   Termux through RUN_COMMAND. Termux checks or installs Python, downloads the downloader
   tool if it is missing, sets `allow-external-apps = true`, runs `install.sh` for yt-dlp and
   starts the status server on `127.0.0.1:8765`. The status chip shows **Permission needed**,
   **Termux missing**, **Setting up...** or **Downloader ready**.
3. After that, paste a link or share one from another app and tap **Download**. The app
   checks `127.0.0.1:8765` when the app or Download opens and starts the tool by itself in
   Termux when it is not running (20 second cooldown between attempts). When the tool is
   ready, Termux mode turns on by itself and the link and quality (M4A or MP4 144p to 1440p)
   go to the tool. Percent, speed and time left still show live on the screen.

A **How download works** guide in English and Bangla shows the 3 simple steps, what is needed
once, and a **Copy setup command** button as the fallback.

### Honest RUN_COMMAND limit

Termux only accepts RUN_COMMAND after `allow-external-apps = true` is set once inside Termux.
The Auto setup command sets that line for next time. If the very first command is refused,
the app copies the setup command to the clipboard and asks for one paste in Termux: open
Termux, paste, press Enter once. After that Auto setup and auto-start work without typing.

### Also in 7.4.0

- One `AutoSetupMath` in `V10Core.kt` holds the setup state machine, auto-start rules, link
  handoff plan, the idempotent setup command, the server-only start command and the guide
  strings. `AutoSetup.kt` probes the server, runs the commands through Termux and reports states.
- The old one-time setup dialog and Copy setup commands stay behind the guide as a fallback.
- Test110 is new. Test26, Test30, Test40, Test50, Test60, Test70, Test80, Test90 and Test100
  stay green. Downloader tool tests stay green.
- Version 7.4.0 (versionCode 31). Same package, same fixed debug key, empty
  `dependencies { }`, `build.sh` unchanged. No new permission was added.

See `BUILD-REPORT.txt` section "VERSION 7.4.0 (versionCode 31)" for details and limits.

## What is new in 7.3.0

Version 7.3.0 is the "Premium Live Home-Screen Widgets" update. The widgets are the main goal.

### Home screen widgets (how to add)

Long press an empty spot on the home screen, tap **Widgets**, find **MUSIC PLAYER**, then press
and hold a widget and place it. Settings also has a **Home screen widgets** row with the same
steps in English and বাংলা and a button that asks the launcher to place the Now Playing widget
(Android 8 and newer, when the launcher supports it).

1. **Now Playing (4x2, resizable).** Rounded album art, title, artist, a progress bar with
   elapsed and total time, Prev, Play-Pause and Next. Tap the art or title to open Now Playing.
2. **Premium Player (4x4, resizable).** Large art with a per-track bloom glow, big title and
   artist, a seek bar with times, Shuffle, Prev, Play-Pause, Next and Like, plus an "Up next"
   line. A tap on the seek bar jumps forward 15 seconds.
3. **Mini Player (2x1).** A tiny glass bar with album art, title and Play-Pause.
4. **Quick Play (4x2).** One-tap shortcuts for Favorites, Recent and Playlists that start
   playback directly, plus a now playing strip with Play-Pause.

Live behaviour: widgets refresh when the track or play state changes. While music plays the
progress bar and time move about every second (1 s tick), paused widgets stop the tick, and
Low power slows the tick to 5 seconds. The tick pauses when the screen is off. A backup update
runs every 30 minutes, and widgets also refresh after reboot and after the app updates.
Buttons use framework `PendingIntent` broadcasts to the real player actions (play/pause, next,
previous, shuffle, like, quick play, seek); only the art, title or open area opens Now Playing.
Widgets follow the current theme colours and light or dark mode across all 12 presets; art is
scaled and cached for the Binder limit. No new sensitive permission was added (only the
normal `RECEIVE_BOOT_COMPLETED`).

### Also in 7.3.0

5. **One WidgetsCore.kt** with pure JVM-tested rules: size to layout mapping, resize handling,
   percent and time text, Up next line, cache keys, update interval (1 s playing, 0 paused,
   5 s Low power), control to action mapping. One `WidgetRenderer`/`WidgetUpdateManager`
   builds all four widgets.
6. **Kept from v7.2 and v7.1:** per-track bloom colour, one glass dialog builder, render-time
   Bangla translation, Aurora Glass surfaces, glass tab bar with active pill, collapsing
   titles, playlist collage, multi-job Termux progress on ports 8765 to 8772, downloader tool
   7.1.0.
7. **Version 7.3.0 (versionCode 30).** Same package, same fixed debug key, empty
   `dependencies { }`, `build.sh` unchanged.
8. **Tests.** Test26, Test30, Test40, Test50, Test60, Test70, Test80, Test90 stay green. New
   Test100 covers widget rules, providers, manifest, provider XML, layout ids, boot update
   path, widget labels in English and Bangla and the Settings row in both languages.

See `BUILD-REPORT.txt` section "VERSION 7.3.0 (versionCode 30)" for details, real test counts
and the honest "Left for later" list.

## What is new in 7.2.0

Version 7.2.0 is the "Screen-by-Screen New Look & Complete English/Bangla" update.

1. **Per-track bloom colour.** The glow behind the main cover art now uses a colour taken
   from each cover bitmap (`BloomColorMath` in `V9Core.kt`: dominant usable colour over a
   16x16 sample), cached per track key and per colour. Black, white, grey or missing covers
   fall back to the theme accent. No allocation happens in draw.
2. **One glass dialog builder.** Every old `AlertDialog.Builder` call site (36 sites) now
   goes through `GlassDialog.Builder` (`V8Ui.kt`). It keeps the same builder calls and puts
   title, message, positive/negative/neutral buttons and item labels through the language
   table when the dialog is created, then re-applies the localizer when it shows.
3. **Translation at render time.** `Localizer.mount` attaches a global layout listener to
   the root so text set after `ThemeManager.apply` is also translated on the next layout.
   English is restored fully when switching back.
4. **Larger bilingual table.** `WhatsNew72.extraBn` adds dialog, error, permission, update,
   settings and common action sentences in Bangla. `LegacyBn.tr` checks both tables plus
   number patterns.
5. **Row action strip rules.** `RowStripMath` gives the open fraction, snap threshold,
   strip alpha and clamped strip width for the open-row action strip; pure and tested.
6. **Kept from v7.1:** Aurora Glass surfaces, glass tab bar, collapsing titles, playlist
   collage, multi-job Termux progress on ports 8765 to 8772, downloader tool 7.1.0.
7. **Version 7.2.0 (versionCode 29).** Same package, same fixed debug key, empty
   `dependencies { }`, `build.sh` unchanged.
8. **Tests.** Test26, Test30, Test40, Test50, Test60, Test70, Test80 stay green. New Test90
   covers AppVersion9, every key in both language tables, glass dialog mapping, bloom colour
   and cache keys, row strip rules, wiring markers and a hardcoded-string allowlist scan.

See `BUILD-REPORT.txt` section "VERSION 7.2.0 (versionCode 29)" for details and limits.

## What is new in 7.1.0

Version 7.1.0 is the "Full English/Bangla, Aurora Glass Look & Finishing Touches" update.

1. **Full English and বাংলা.** The Language switch now reaches the older screens too. A
   translation table (`LegacyBn` in `V8Core.kt`, 293 entries plus number patterns) is applied
   to every view tree by `Localizer` (called from `ThemeManager.apply`), and to snackbars and
   toasts. It covers Home, Library, Playlist list and detail, Now Playing, Queue, Settings,
   Guide chrome, update screens, What's new, About, empty states, common dialogs and messages.
   The English original is kept in a keyed tag, so switching back restores it.
2. **Aurora Glass redesign and finishing touches.** All clay surfaces get an accent-tinted
   glass rim and a diagonal sheen, the bottom tab bar is a translucent glass bar (cheap
   translucency, not a blur pass), the main cover art gets a static cached colour bloom
   bitmap, and the Library and Settings titles collapse on scroll. The default theme keeps
   its neon-pink and black glass identity; all 12 presets use the new surfaces. Render rules
   (morph corner and position, collapse, drag scrim, bloom, tab translucency) are pure
   functions in `V8Core.kt`, and the bloom is static (one small bitmap per accent).
3. **Playlist collage cover.** A playlist with no custom cover and 2 or more songs draws a
   2, 3 or 4 tile collage (`CollageDrawable` + `CollageStore`, cache keyed by song ids) on
   the playlist list row and in the playlist detail header. Tiles decode once on a single
   background thread; the collage refreshes when the playlist changes.
4. **Termux multi-job progress.** Each Termux job gets its own port from 8765 to 8772
   (`TermuxPorts.choosePort`), stored with the job, and the app polls and stops that job on
   its own port. Each job shows its own progress card. The single-job path on port 8765 works
   as before.
5. **Version 7.1.0 (versionCode 28).** Same package, same fixed debug key, empty
   `dependencies { }`, `build.sh` unchanged. Downloader tool 7.1.0 (same CLI, version bump).
6. **Tests.** Test26, Test30, Test40, Test50, Test60, Test70 stay green. New Test80 (184
   checks) covers version values, multi-job port choice and poll/stop URLs, collage slots and
   keys, render helper rules, every LegacyBn entry in both languages and wiring markers.
   Python tool tests: 130 pass, including two jobs on two ports at the same time.

See `BUILD-REPORT.txt` section "VERSION 7.1.0 (versionCode 28)" for details and limits.

## What is new in 7.0.0

Version 7.0.0 is the "New Look, Termux Background Download & Full English/Bangla" update.

1. **Termux background download (top priority).** The app now declares the Termux
   `com.termux.permission.RUN_COMMAND` permission and a `<queries>` entry for `com.termux`.
   Download music has a new **Termux download (background)** card that shows if Termux is
   installed and connected, a **Connect and setup** helper with one-time commands (copy,
   open Termux, `allow-external-apps` note in English and Bangla), and a **Use Termux mode**
   toggle. In Termux mode the app sends link + type (audio/video) + quality + job id to
   `com.termux/.app.RunCommandService` with `RUN_COMMAND_BACKGROUND=true`,
   `RUN_COMMAND_PATH=/data/data/com.termux/files/usr/bin/bash`, working dir
   `/data/data/com.termux/files/home` and `RUN_COMMAND_SESSION_ACTION=1` (keep running).
   Every argument is shell-quoted by one tested helper. If Termux is missing or refuses the
   command, the app shows a clear English + Bangla message and offers the in-app downloader
   as fallback. The link preview card also has a quick **Send to Termux** button.
2. **Live progress.** While a Termux job runs, the app polls
   `http://127.0.0.1:8765/status?job=<id>` about once a second off the main thread (3 s in
   Low power), stops when the job ends or the screen is hidden, and shows real percent,
   speed, ETA and title in the progress card and in a notification with a **Cancel** action
   that sends a stop command to Termux. If polling fails the card shows "Running in Termux"
   with an indeterminate bar and keeps the notification. When the job reports done, the app
   scans the library and offers Play; errors show the message and Retry. The active job id
   is saved in SharedPreferences, picked up again when Download music is reopened, and
   cleaned up when finished. Video MP4 144p to 1440p is offered in Termux mode; the in-app
   grid keeps its real audio formats.
3. **Downloader tool 7.0.0.** `downloader/download.py` gains `--job <id>`, `--status-dir`,
   `--serve-port 8765` and a localhost progress server (`/status?job=`, `/stop?job=`,
   `/jobs`). It writes one atomic JSON status file per job on every tick
   (`state, percent, speed, eta, title, filename, filepath, error, job, ...`), stops on the
   stop marker and reports `paused` while keeping the `.part` file. Output goes to
   `~/storage/shared/Music/Music+` (or the app folder) when writable. `sites.json` gains the
   `termux` block (port, job pattern, paths, setup command and ten messages in English and
   Bangla). The app copy in `res/raw/sites.json` stays byte-for-byte identical and Test70
   fails if they differ. `downloader/README.md` documents Termux background use.
4. **Aurora Glass design system.** New pure tokens in `V7Core.kt` (`AuroraGlass`): spacing
   scale 4 to 32, type scale 11 to 28, corner radii 12 to 36, glass card alpha for dark and
   light, card elevation steps and accent gradient stops that start with the owner's neon
   pink and continue violet to cyan. The v7 Termux card uses the new spacing and the default
   theme keeps its neon-pink and black glass identity. All 12 themes still work.
5. **Karaoke lyric highlight.** Synced lyrics now fill the active line with the accent
   colour as playback moves, updating about every 200 ms. This also fixes an old
   `parseLrc` bug where lines with text after the `[mm:ss]` tag were treated as unsynced.
6. **Listening streak.** Listening Stats shows the current daily streak and the best streak
   next to the weekly total.
7. **Smart playlist collage picking (logic + tests).** `CollageMath` picks up to four
   distinct non-zero song tiles and builds a stable cache key. The playlist cover UI is not
   changed yet; see Known limits.
8. **New messages in English and বাংলা** for every Termux state: not installed, permission
   refused, send failed, running, paused, done, failed, stop sent, sent and setup note.
   `sites.json` shares these texts with the app.
9. **Version 7.0.0 (versionCode 27).** Same package, same fixed debug key, framework-only
   Kotlin, `dependencies { }` empty, `build.sh` unchanged. Test26, Test30, Test40, Test50
   and Test60 stay green; new Test70 adds 212 checks and the Python tool tests now have 124.

See `BUILD-REPORT.txt` section "VERSION 7.0.0 (versionCode 27)" for the per-file list, the
NOT DEVICE-TESTED list and the left-for-later list.

## What is new in 6.0.0

Version 6.0.0 is the "Open-Source Downloader, English/Bangla & Pro Polish" update.

1. **Download bug fixed (top priority).** v5 and older wrote new files to the bare folder
   `Music+` at the storage root. Android 10 and newer refuse that with
   "Primary directory Music+ not allowed". v6.0.0 has one storage resolver
   (`StorageRules` in `V6Core.kt`):
   - a folder you pick with the system folder picker (SAF, permission kept across restarts),
   - on Android 10+: the public Music collection with `RELATIVE_PATH` = `Music/Music+`
     (no storage permission needed),
   - always-working fallback: `getExternalFilesDir(DIRECTORY_MUSIC)/Music+`.
   If a folder is refused the download continues in the next target and the task shows the
   reason in English or Bangla. A refused folder is never a dead end. Old saved folder
   `Music+` is moved under `Music/` so the same name works everywhere.
2. **Redesigned Download music screen.** Preview card (thumbnail, title, duration, Rename),
   save location row (real folder, free space, Change and Reset), two-column Music quality
   grid with only the real formats the engine produces (Best M4A, 128K M4A, 64K M4A), a
   Video quality note that points to the open-source tool, a big Download button, and the
   open-source tool row. All new text is in English and Bangla.
3. **Link preview before download.** Paste a link and the app reads the real title and
   thumbnail (YouTube, Vimeo and SoundCloud oEmbed, plus Open Graph page title and image for
   other sites) into a glass card. When the network preview fails the card says so and keeps
   the site name.
4. **Background download manager.** Progress notification with Pause, Cancel, Continue
   (Retry keeps the `.part` file and resumes with HTTP Range) and an Open action on the
   finished notification. Downloads keep running when you leave the screen.
5. **Language switch (English / বাংলা).** Settings has a new Language row. The choice is
   saved at once and applied to the Download screen, the consent dialog, the download
   notification, the new v6 Guide entries and the What's new card. See Known limits for the
   screens that still use the older mixed text.
6. **More sites in the app.** The in-app downloader now also recognises Vimeo and
   Dailymotion, plus YouTube Shorts, youtu.be, music.youtube.com, Facebook watch/reel and
   fb.watch, Instagram reels and posts, TikTok short links, X, Twitter and t.co, SoundCloud
   and snd.sc, and direct media links.
7. **Downloader tool on GitHub.** See the section below.

## Downloader tool

The folder [`downloader/`](downloader) holds an open-source (MIT) Python 3 + yt-dlp tool:
CLI (`download.py`, short `dl`), Termux installer (`install.sh`) and a small local web page
(`web.py`). It downloads video (MP4) or audio (M4A / MP3) from YouTube, Facebook,
Instagram, TikTok, X/Twitter, SoundCloud, Vimeo, Dailymotion and direct links.

- GitHub page: https://github.com/masudredgaming-dot/music-player/tree/main/downloader
- The app's Download music screen has a row "Open-source downloader tool" that opens that page.
- `downloader/sites.json` is the shared spec: hosts, quality mapping, filename sanitizer,
  the Termux/job contract (port 8765, job id pattern, output and status folders, setup
  command) and English/Bangla messages. The app ships the same file byte for byte in
  `app/src/main/res/raw/sites.json`; `Test60` and `Test70` fail if they differ.
- Termux background mode (v7): the app sends a job to the tool through the Termux
  RUN_COMMAND service and polls `http://127.0.0.1:8765/status?job=<id>` for live progress.
  See `downloader/README.md` for the one-time setup commands.
- The Android app stays framework-only: no Python, no new app dependency. `yt-dlp` lives only
  in the tool.

## What is new in 5.0.0

Version 5.0.0 is the "Premium Motion, iOS Feel & 360 degree Colour Upgrade". It keeps every
v4.0.0 feature and adds:

1. **One shared MotionEngine (`MotionEngine.kt`).** Physics springs with presets snappy
   (520, 0.82), smooth (300, 0.90) and gentle (160, 0.95); tween tokens 120 / 220 / 380 ms;
   iOS-like easing curves; press scale 0.94 with a light haptic on every tappable view; the
   play/pause morph gets a 40 ms bounce; the seek thumb grows 1.35 on touch and ticks a haptic
   at 0:00, every 30 s and at the end; time labels use tabular digits. Every motion honours
   the Animations switch, Low power AND Android's system "Remove animations"
   (`ANIMATOR_DURATION_SCALE = 0` jumps straight to the end state). Only translation, scale,
   alpha, rotation and colour are animated.
2. **iOS feel.** Push screens (Guide, Song list, Listening Stats and others) slide in from
   the right with 30% parallax and 12% dim. Edge-swipe back follows the finger 1:1 from the
   left 20 dp edge and completes past 40% width or 800 dp/s. The Sound sheet has three
   detents (peek 25%, half 55%, full 92%) with rubber-band 0.35 and spring snapping. Tabs
   cross-fade with a 4% scale-in and the nav pill glides on the snappy spring with an 8%
   stretch. The mini player artwork morphs into the Now Playing disc (shared element), and
   still works when the song changes mid-morph. Home has a collapsing title (34 sp to 17 sp).
   Song rows swipe left for Play next (blue) and Favorite (pink) with haptic ticks.
3. **360 degree Colour cycle (signature feature).** New Settings rows: Colour cycle
   (Off / Album / Cycle 360, default Cycle 360) and period (30 / 60 / 120 s, default 60 s).
   OKLCH maths with chroma 0.12-0.18 and a 180-step (2 degree) palette precomputed once.
   Text contrast is kept at least 4.5:1 on every step (checked for all 360 hues in both
   modes). One shared Choreographer clock throttled to 30 fps owns the phase; it pauses in
   the background, with the screen off, on Low power and on battery saver, and resumes with
   a 300 ms colour fade.
4. **Living Now Playing.** Stage gradient sits 120 degrees from the accent; disc spins at
   0.25 rev/s and eases to 0 over 400 ms on pause; beat pulse 1.0 to 1.02 from the bass bin
   or a 60 BPM sine; reflection sweep every 6 s; up to 24 particles (8 in Low power).
5. **Bug, safety and threading fixes.**
   - Force unwraps `!!` replaced with null checks and Bengali messages (CrashLog, LinkImport,
     TagEdit, Library/Playlist/Settings tabs, ToggleSwitchView).
   - `Player.queue` and `Player.order` have one lock (`queueLock`) and expose immutable
     snapshots (`queueSnapshot()`, `orderSnapshot()`).
   - Raw `Thread {}` blocks replaced with the shared `AppExecutors.bg` pool and every UI
     update checks `isFinishing` / `isDestroyed`.
   - Catch audit: 385 catch blocks counted; 159 empty harmless ones got a one-line comment,
     72 log with `CrashLog.handled`, 145 handle locally, 9 had comments only.
   - Updates: allow-listed GitHub release URL only, SHA-256 verified before install, no
     downgrades, single `AppVersion.USER_AGENT`.
   - Downloader first-run consent screen (English + Bengali), stored as a setting.
6. **Structure split.** `Tabs.kt` (1,564 lines) is now `HomeTab.kt`, `LibraryTab.kt`,
   `PlaylistTab.kt` and `SettingsTab.kt`. `ThemeManager.kt` (1,056 lines) is split into
   `Palette.kt`, `Surfaces.kt` and `Buttons.kt`; pure colour maths live in `V5Core.kt`.

See `SECURITY.md` for the signing key note and the update safety rules. See
`BUILD-REPORT.txt` section "VERSION 5.0.0 (versionCode 25)" for the full file list, tests,
code-level performance reasoning and the NOT DEVICE-TESTED list.

## What is new in 4.0.0

Version 4.0.0 is a premium upgrade: the Feature Guide crash is fixed, the look is richer,
motion is smoother and new features are added. Every v3.0.0 and older feature still works.

1. **Guide crash fixed (real bug, found and verified).** The Guide screen closed the app as
   soon as it opened. `GuideActivity` created its `GuideAdapter` as a field, and the adapter
   read `resources` in its constructor. That runs before Android calls `Activity.attach()`,
   so `mBase` was null and Android threw:
   `NullPointerException: Cannot invoke "android.content.Context.getResources()" because "this.mBase" is null`.
   The adapter and its density value are now created lazily after attach, and section headers
   get proper `AbsListView.LayoutParams`. Verified with Robolectric JVM tests: the Guide
   opens, all 72 rows bind, draw and click, search (English and Bengali) filters the list,
   and every action button runs without a crash.
2. **Auto DJ (Smart Continuation).** When a queue ends and Auto DJ is on, the app appends
   more songs: same artist first, then same album, then favorites, then the rest of the
   library. Unfav songs are never picked and no song repeats in the same session. Turn it on
   in Settings, or use "Play similar (Auto DJ)" in every song menu. The picker is pure code
   in `V4Core.kt` (`AutoDjMath`) with 21 JVM checks.
3. **Recent plays history.** Every play is saved with its time (up to 60 entries, local).
   Listening Stats has a new RECENT PLAYS card with "just now", "12 min ago", "3 hr ago",
   "yesterday" and so on. Reset clears it too.
4. **Notification Favorite action.** The playback notification has a Favorite / Unfavorite
   button for the playing song. It works without opening the app and shows a short toast.
5. **Home search bar and greeting.** A new search pill at the top of Home opens Global Search
   in one tap. The home subtitle now greets you by time of day: Good morning, Good afternoon,
   Good evening or Good night.
6. **Cache cleaner.** Settings > Cache & temp files shows the cache size and clears artwork
   previews and temp files in one tap, with the freed size in a toast. Songs, downloads,
   playlists and favorites are not touched. `StorageMath` formats the sizes and is JVM tested.
7. **4 new theme presets, 12 in total.** Royal Crimson, Rose Gold, Cyber Lime and Electric
   Cobalt join the 8 existing presets. Each has its own dark and light base, card, text and
   stroke colours.
8. **Premium backdrop.** The live background now has soft glowing stars that twinkle and a
   slow light sheen over the aurora ribbons. With Animations off or Low power on, everything
   stays still.
9. **More motion.** The Listening Stats bar chart grows in with an ease-out animation,
   Home adds the search pill to its entrance stagger, and Now Playing has a new gesture:
   swipe up on the record to open the Queue. Tap, swipe left and swipe right still work.
10. **Guide and What's new updated.** The Bengali guide has a new "নতুন (v4.0.0)" group with
    8 entries (Auto DJ, Recent plays, Notification favorite, Home search, Cache cleaner,
    12 themes, swipe up for queue, guide crash fix). The one-time What's new card on Home
    shows the 11 v4.0.0 notes. About and the update check read version 4.0.0.
11. **Version 4.0.0 (versionCode 24).** Same package `com.masud.musicplayer`, minSdk 24,
    targetSdk 34, same fixed debug key (SHA-256
    `06b7d29b9b3a9890f75edfb065b53c154124fae65cbfdb542ba705c57e5a9dda`), so it installs over
    v3.0.0 and older. No new libraries: `dependencies { }` is still empty and `build.sh` is
    unchanged.

**Tests for v4.0.0:**
- `jvm-tests/Test40.kt`: 72 PASS, 0 FAIL (Auto DJ order, blocked songs, duplicates, limits,
  history cap and labels, byte formatting, 12 presets, What's new notes, version compare).
- `jvm-tests/Test30.kt`: 116 PASS, 0 FAIL (updated for 12 presets). `Test26.kt`: 70 PASS, 0 FAIL.
- Robolectric UI smoke tests (run from a temporary copy, not shipped in the app):
  GuideActivity opens and all 72 rows bind, draw and click, search and action buttons work;
  MainActivity opens Home and Settings, the Auto DJ switch and Cache row exist and respond;
  Listening Stats saves and shows plays and history; 9 other screens open and draw.

## What is new in 3.0.0

Version 3.0.0 is the biggest update so far: a bug and error sweep from small to big, new
modern app icon, big new features, a 3.0 look and a new Bengali guide section.
Every v2.0.0 to v2.6.0 feature still works, including the Unfav autoplay block, the
Bengali Feature Guide, the **সব আপডেট** screen and the in-app update flow.

1. **New modern app icon:** adaptive icon (API 26+) with a gradient background, a
   four-colour glowing ring (pink, violet, blue, gold) and a clean white music note on a
   deep dark tile, plus a monochrome layer for Android 13+ themed icons. Legacy PNGs
   (mdpi to xxxhdpi) cover Android 7.0-7.1. The opening splash mark now matches it.
2. **Listening Stats screen** (Home card and Settings): total listening time, songs
   played, top 5 artists, albums and songs, a real 7-day bar chart, a 30-day total and a
   Reset button. Data is stored on the phone only (StatsStore) and updates as songs play.
3. **Resume memory for long tracks:** songs of 10 minutes or more (mixes, podcasts)
   continue from where you stopped. Switch it off in Settings. `Start from beginning` is
   in every song menu.
4. **A-B repeat:** the A-B button on Now Playing cycles off -> A -> B (loop) -> off. A
   chip shows the active range. Normal seek, next and previous still work.
5. **Launcher app shortcuts:** long-press the app icon for Play All, Shuffle All,
   Favorites, Downloads and Search. Registered with the framework `ShortcutManager`
   (API 25+) and also listed as static shortcuts XML.
6. **Global search:** one box finds songs, albums, artists, playlists and folders, with
   grouped results, instant filter and a recent-search list.
7. **Play next and Add to queue everywhere:** in every song menu, plus Library
   multi-select for Play next, Add to queue, Add to playlist, Add to favorites and Unfav.
8. **Queue improvements:** remaining time of the queue (with the playing song's time
   left), Clear upcoming and Save queue as playlist.
9. **Batch downloads:** paste or share several links at once (one per line). They join
   the queue in order and each keeps real progress, cancel and retry.
10. **Sleep timer upgrades:** 10, 15, 30, 45, 60 or 90 minutes, End of current song, End
    of queue, fade out and a small remaining-time chip on Now Playing.
11. **8 theme presets:** Midnight Neon, Sunset Glow, Deep Ocean, Mono Steel and the new
    Galaxy Violet, Forest Mint, Candy Rose and Golden Amber. Each has its own dark and
    light background mood and gradient accents.
12. **Animations switch:** one switch in Settings turns every motion effect off (rings,
    particles, stage, transitions). Everything stays still and still looks good. Low
    power mode keeps its own lighter effect set.
13. **Downloads folder setting:** new downloads go to Music+ by default, or to a folder
    name you choose or rename (for example `Music/MySongs`). Old files stay where they are.
14. **নতুন কী (What's new) card on Home:** shows the numbered v3.0.0 notes once after an
    update, with a close button.
15. **Bug and error sweep (real fixes):**
    - Lock-screen / Bluetooth progress now updates every second while music plays
      (PlaybackService keeps the MediaSession state in step instead of showing an old
      position).
    - Notification Play / Next / Previous actions use `PendingIntent.getForegroundService`
      on Android 8+, so tapping Play on a stopped playback service is not refused.
    - Notification posts are wrapped against `SecurityException` for Android 13+ phones
      without the notification permission; playback still works without the banner.
    - One play ticker in `Player` drives A-B looping, resume saves and listening stats,
      stops on pause / stop / release, and flushes stats to storage so nothing leaks.
    - Resume points are cleared when a song finishes normally, and saved before next,
      previous, jump and pause, so a long track never resumes at the wrong spot.
    - Queue clearing uses one guarded `Player.clearUpcoming()` call; the queue save and
      remaining-time update stop cleanly when the screen closes.
    - Batch link parsing ignores duplicates, trailing punctuation and non-http text, and
      tells the user exactly how many links were added and how many were skipped.
    - Downloads folder names are sanitized (no `..`, no empty parts), and download
      errors, progress and completion text use the chosen folder name.
    - Settings, Playlist and History labels now describe the real sleep timer options.
      Update flow, Atom fallback, APK checks and "সব আপডেট" stay as fixed in v2.6.0.

Self-tests: 116 checks in `work23/jvm/Test30.kt` (stats maths, A-B repeat bounds, queue
helpers, sleep timer end-of-song / end-of-queue, resume rules, batch link parsing, version
compare, release parsing, theme presets and What's new text) and 70 checks in
`work22/jvm/Test26.kt` for release parsing, all pass.

## What is new in 2.6.0

This update fixes the in-app update system, adds a **সব আপডেট** screen, makes the whole
look more colourful and turns Now Playing into a living stage while a song plays.
Every v2.5.0 feature (including the Bengali guide) still works.

- **Update system fixed (whole chain):**
  - GitHub API first with two tries, then the public Atom feed
    (`releases.atom`) as fallback, so a rate limit (HTTP 403/429) or a blocked API still
    finds the newest release.
  - The `checking` flag always clears. A slow worker times out after 25 seconds, a newer
    check wins over an older one, and real errors show a clear Bengali message and a
    Retry button instead of staying silent.
  - The installer Intent now carries `ClipData.newRawUri` **and**
    `FLAG_GRANT_READ_URI_PERMISSION`.
  - Downloaded APKs are verified before install: size, ZIP header, package name,
    version code / name, and the signing certificate. A bad file is deleted and
    downloaded again once; a clear Bengali reason is shown.
  - Android 8+ **Install unknown apps**: the app opens the system page, remembers the
    APK, and continues the install automatically when you come back.
  - **ব্রাউজারে ডাউনলোড** fallback opens the APK URL in the system browser on the banner,
    in the সব আপডেট screen and in error dialogs.
  - Clear Bengali text for checking, connecting, downloading %, verifying, and
    "উপরের সেটিংসে অনুমতি দাও, ফিরে এলে ইনস্টল নিজেই চলবে".
  - **Fixed signing key:** every release APK is signed with the same debug key,
    stored as base64 in `keystore/debug.keystore.b64` and used by Gradle for both
    Termux `build.sh` and CI builds. See "Signing key" below.
- **সব আপডেট (All updates) screen:** open it from Settings → সব আপডেট (Check for
  updates) or by tapping the update banner. It lists every GitHub release, newest first,
  with version, date, size, numbered notes, **আপনার ফোনে আছে** and **নতুন** badges.
  The newest release has in-app **Download APK** (plus browser fallback); older releases
  open their APK in the browser. Every release with a ZIP has a **Source ZIP** button.
  Offline it keeps the last cached list, shows your installed version and a Retry button.
- **More colourful design:** the palette now has four theme-linked colours (accent,
  purple-blue partner, cool partner, gold). Flowing gradient headings on Home, Settings,
  Guide, সব আপডেট and Now Playing; each Home quick card has its own gradient and glowing
  border; the bottom-nav pill, primary buttons, icon spheres, Settings icon circles and
  cards carry richer colour in Dark, Light and all four presets.
- **Beautiful Now Playing while a song plays:**
  - gradient stage built from the current song accent (album cover colour), drifting
    bokeh glows and floating light particles;
  - glass reflection sweep over the disc;
  - bigger glowing gradient title;
  - waving colour bars that use the real Visualizer spectrum when the phone provides it
    (gentle decorative wave otherwise);
  - soft beat pulse from the real bass when available;
  - smooth entry for stage, disc and title. Low power mode keeps a static lighter frame
    with no particles or animators; paused or hidden stops all effects.
  - Effects run at about 30 fps, reuse their arrays and shaders, and do not allocate in
    `onDraw` (palette is cached).
- **Version:** 2.6.0 (versionCode 22).

## What is new in 2.5.0

This update adds a live Bengali Feature Guide and a clean, grouped Settings screen.
Every v2.4.0 feature still works.

- **গাইড (Feature Guide):** a new in-app guide in simple Bengali. Open it from the
  **গাইড (Feature Guide)** card at the top of Settings, or from **More (...)** in Now
  Playing. Features are grouped into গান ও লাইব্রেরি, প্লেব্যাক, সাউন্ড, ডাউনলোড,
  ডিজাইন ও অ্যানিমেশন, and আপডেট, উইজেট ও সিস্টেম.
- **Every guide row is live and real:** Bengali name + English name, one-line Bengali
  explanation, a "কীভাবে ব্যবহার করবেন" step, a small animated demo drawn fully in
  code ("লাইভ দেখানো") and a **দেখাও** button that opens the real screen or runs the
  real action — Now Playing, Library, Queue, Sound screen/sheet, Design Studio,
  Download, Song list, sleep timer dialog, settings and permissions. Rows with no
  real screen (widgets, Android Auto) show no button.
- **Search and what's new:** search by Bengali or English words. At the top of the
  guide, a local **নতুন কী আছে — v2.5.0** card lists the changes as a numbered Bengali
  list. No internet is needed for the guide.
- **Redesigned Settings:** grouped glass cards with small section headers, soft
  coloured icon circles, bold title + short subtitle, aligned chevrons and badges,
  subtle dividers and touch ripple. Every old setting ID and action still works.
- **One smooth switch style:** all switches (Appearance, Rotating glow ring, Accent
  from album cover, Crossfade, Gapless, Low power, Haptic feedback) use the new
  animated `ToggleSwitchView` with a gliding thumb, clear ON/OFF colour and the active
  theme accent in Dark/Light and all four presets.
- **Version:** 2.5.0 (versionCode 21). Update from v2.4.0 and older shows the in-app
  update banner.

## What is new in 2.4.0

This is a big visual and feel upgrade. Every v2.3.0 feature still works.

- **Colour boost + theme presets:** four ready themes in Settings and Design Studio —
  **Midnight Neon** (deep black + hot pink), **Sunset Glow** (warm orange on plum),
  **Deep Ocean** (cool aqua on sea blue) and **Mono Steel** (clean silver + graphite).
  Each theme has its own deep gradient background, glass cards and accent glow in both
  Dark and Light mode. The background now drifts slowly with soft moving colour blobs and
  ribbons (about 15 frames per second, only while a screen is visible).
- **Accent glow from the album cover:** now **On by default**. The app picks the main
  vivid colour from the current song cover and uses it for buttons, rings, progress,
  glow and the notification. You can still turn it off in Settings.
- **Real audio-reactive effects:** new `VisualizerBus` uses the Android Visualizer API on
  the app's own audio session (no extra permission). Now Playing has a real live spectrum
  bar row, the colour ring breathes with the real bass, and the mini player equalizer
  bars react to the real sound. If the device refuses the Visualizer, those views hide
  quietly and the old gentle bars come back — the app never crashes.
- **Low power effects switch:** one tap in Settings makes the background static, stops
  the ring spin and visualizer, and shortens animations. Made for weak phones and long
  battery hours.
- **Haptic feedback switch:** small tick on button and card taps (now On by default and
  can be turned off in Settings).
- **Smoother motion everywhere:** play/pause buttons flip with a spring morph; the mini
  player card lifts and expands into Now Playing; Now Playing slides down and fades on
  close or back; the sound sheet can be dragged down by its handle to close; the now
  playing disc springs in and has a glass reflection sheen; the seek bar shows a live
  "Jump to 1:23 of 3:45 (+0:12)" preview while you drag; theme changes morph colours
  smoothly.
- **Small details:** loading cover art shows a soft shimmer; songs without cover art get
  a gradient initial avatar; empty screens show a code-drawn music disc illustration;
  the progress bar thumb glows; settings state labels fade when they change; the sleep
  timer shows a live countdown (minutes:seconds); the widget title takes the live theme
  accent; the notification keeps the live accent colour.
- **Version:** 2.4.0 (versionCode 20). Update from v2.3.0 and older shows the in-app
  update banner.

## What is new in 2.3.0

- **Sound reset + auto reset:** the Sound screen and the bottom sound sheet now have a clear
  **Reset sound to normal** button. It puts EQ bands, bass, virtualizer, loudness,
  normalizer, speed (1.0x), pitch (1.0x) and balance back to normal at once. A new switch
  **Reset custom tweaks on next song** (default On) makes every new song start with normal
  sound; only a named preset you picked (Bass, Rock, your saved preset...) stays.
- **Crystal-clear text:** all text uses upright sans-serif (no italic, no fake slant, no
  blurry shadow), and the card tilt effect is removed so text never leans while you touch
  it.
- **Title and artist cleanup everywhere:** underscores, "Official", "Topic" and junk tags are
  removed in the mini player, Home hero, Continue Listening, Library rows, Playlists,
  queue, widget, notification and Android Auto. "Artist - Title" is split into artist and
  title. Saved tag edits are cleaned on rescan and when read. If the artist is missing, the
  artist line is hidden instead of showing "Unknown artist".
- **Glossy 3D spheres:** collection icons, the play buttons, the Home disc, the mini player
  artwork and the Now Playing disc are drawn as glossy spheres with a radial highlight
  top-left, a darker bottom-right, a soft drop shadow below and a small specular highlight.
  They keep the small press scale on tap.
- **Live motion:** the colour ring keeps spinning on Home, Now Playing and the mini player;
  the Home hero disc floats gently; the mini player has a smooth progress bar and live
  equalizer bars; Now Playing has its animated bars and rotating disc.
- **Quick extras:** swipe down on Now Playing to close it; long-press a song on Home for
  options (favorite, Unfav, play next, add to playlist, lyrics, edit tags).

### Version 2.2.0 highlights


- **YouTube 403 fix:** the client list now follows yt-dlp 2026.11.23 (VISIONOS first, then
  ANDROID_VR 1.60.19 / 1.61.48, IOS 21.26.4 / 20.49.6 / 20.10.4, ANDROID 21.26.364 /
  20.10.35, TVHTML5_SIMPLY, WEB_EMBEDDED_PLAYER, WEB). The broken ANDROID_VR 1.65.10 is
  removed. Every download sends the same User-Agent, Referer and Range header as the probe.
  If the media server answers HTTP 403/410 (or another error), the app gets a fresh link
  from the next client (avoiding the one that failed) and retries the download up to 4
  times. Formats with YouTube's "n" parameter are skipped when a plain stream exists, and
  muxed MP4 (itag 18) is a fallback when no audio-only stream is accepted.
- **Glow ring spins on Home:** the ring view was rebuilt with two layers (pink -> purple ->
  orange -> gold main ring turning every 12 s and a thin outer ring turning the other way
  every 18 s), a thicker stroke and a stronger glow. It now runs on the Home hero disc,
  Now Playing vinyl and mini player artwork, and pauses when playback pauses.
- **Ring motion switch:** Settings has a new "Rotating glow ring" row (default On).
- **Update banner with numbered changes:** the GitHub release body is shown as 1. 2. 3.
  points in the banner and in Settings > Check for updates, with version and size. Buttons:
  Update now (download + install at once), Later, Skip version (remembered; the next newer
  version shows again).
- **More polish:** one pink pill slides between the bottom tabs, page changes fade + rise
  + settle, setting labels fade when they change, download quality chips pulse, and the
  downloader card explains the real HTTP error with Retry / Open in browser / Share link.

### Version 2.1.0 highlights

- **Downloader rebuilt and tested live:** YouTube InnerTube clients with CDN probing,
  Facebook embed-player MP4 fields, TikTok web data JSON, SoundCloud HLS (fMP4) joining,
  header-based extension detection, and clear "Open in browser" / "Share link" fallback
  buttons on every failed download card.
- **UI polish:** active bottom-nav label and icon are pure white on the pink pill; lists
  have bottom padding so the last rows scroll clear; every collection in Playlists has its
  own icon (heart, clock, plus, star, moon, ban, playlist note) in a pink circle; screens
  fade + rise on first open and the mini player slides up.
- **Library text fixes:** underscores become spaces, "Artist - Title" is split into artist
  and title, junk tags like (Official Video) / (Lyrics) are removed, emoji and unsupported
  symbols are stripped so no empty boxes appear, missing artist is left blank instead of
  "Unknown Artist", and duplicates are removed by file path and by title + duration.
- **Playing-time colour ring:** a pink -> purple -> orange -> gold glow ring turns 360°
  around the Now Playing vinyl, the mini-player artwork and the Home hero disc once every
  12 seconds, only while music plays. The background stays calm and static.

Screenshots are not included in this repository.

## Features

### New in 4.0.0 (all free, all real)
- Feature Guide crash fixed (lazy adapter) and verified row by row.
- Auto DJ: similar songs are added when the queue ends (same artist, album, favorites),
  with a Settings switch and "Play similar (Auto DJ)" in every song menu.
- Recent plays list with relative time inside Listening Stats.
- Favorite / Unfavorite action in the playback notification.
- Home search bar (opens Global Search) and time-of-day greeting.
- Cache size and one-tap cache cleaner in Settings.
- 4 new theme presets (12 total): Royal Crimson, Rose Gold, Cyber Lime, Electric Cobalt.
- Premium backdrop layer with glowing stars and a slow light sheen.
- Animated Stats bar chart and a swipe-up-to-queue gesture on Now Playing.
- New Bengali guide group "নতুন (v4.0.0)" and new What's new card notes.

### New in 3.0.0 (all free, all real)
- New adaptive app icon (vector foreground, gradient background, monochrome layer) plus
  legacy PNGs, and a matching splash mark.
- Listening Stats screen with local storage and Reset.
- Resume memory for tracks of 10 minutes or more, with a Settings switch.
- A-B repeat on Now Playing (button cycles A, B, clear; chip shows the range).
- Launcher shortcuts (dynamic + static XML): Play All, Shuffle All, Favorites, Downloads, Search.
- Global search with grouped results and recent searches.
- Play next / Add to queue in every song menu and in Library multi-select.
- Queue remaining time, Clear upcoming, Save queue as playlist.
- Batch downloads (many links at once, one per line or shared text).
- Sleep timer: 10/15/30/45/60/90 minutes, End of current song, End of queue, fade out, chip.
- 8 theme presets and an Animations on/off switch.
- Downloads folder setting (Music+ default, rename or choose another folder).
- One-time "নতুন কী" What's new card on Home.

### Music library and playback
- Scans songs from MediaStore: All Songs, Albums, Artists, Folders, Playlists.
- Search, multi-select, sort by name / date added / length / artist.
- Favorites, Recently Played, Most Played, Never Played, Recently Added, Unfav list.
- **Unfav**: blocked songs never autoplay. They play only when you tap them, then normal
  playback continues with the next allowed song.
- Hide folders, find duplicate songs, auto rescan when files change.
- Play all / shuffle by song, album, artist, folder or playlist.
- Queue screen with long-press drag reorder, Play next / Add to queue, remaining time,
  Save queue as playlist and Clear upcoming.
- Fade in / fade out, crossfade (two players), gapless (`setNextMediaPlayer`), sleep timer
  with fade out, ReplayGain normalizer for tagged files.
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

### Download music from links (rebuilt in 2.0.0)
- Paste a link or share one to the app from any app.
- Recognises **YouTube** (`youtube.com`, `youtu.be`, `music.youtube.com`), **Facebook**
  (`facebook.com`, `m.facebook.com`, `fb.watch`), **Instagram**, **TikTok**, **SoundCloud**,
  **X / Twitter**, and direct audio/video links (`.mp3`, `.m4a`, `.webm`, `.opus`, `.mp4`,
  `.aac`, `.ogg`, `.wav`, `.flac`).
- Resolves a real direct audio stream with plain HTTPS (no external app, no Python, no server).
- YouTube uses **6 InnerTube clients in order**: ANDROID_VR (two versions), ANDROID app,
  IOS app (two versions) and WEB as the last try. Every client gets **2 attempts** with a
  short pause, so a dropped connection or a busy server is retried before moving on.
- Progress text shows the current step, for example "Asking YouTube (ANDROID_VR)…" and
  "Trying the next YouTube client…".
- M4A (audio/mp4) streams are picked first, so a saved file is a normal `.m4a` with a clean
  `Title - Artist.m4a` name in **Music+**.
- If a link still fails, the failed card shows **Open in another app**: it opens the system
  chooser so you can hand the link to a browser or another downloader (view + share intent).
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

### Design (v2.0: premium black + neon pink)
- Deep black page with static soft pink ribbon waves and a soft pink top glow. **No moving
  or spinning background colours.**
- Dark glass cards: rounded, translucent dark fill, thin neon pink border and a soft inner
  highlight. Primary buttons and the active nav tab use a neon pink gradient pill.
- Bottom navigation (Home, Library, Playlist, Settings) with a glowing pink rounded pill on
  the active tab.
- Home: "MUSIC PLAYER" title + "Feel the music" subtitle, hero card with artwork and play
  button, Quick Access cards (Favorites, All Songs, Recently Played, Playlists), Recently
  Played / Recently Added lists, mini player above the bottom navigation.
- Now Playing: big circular vinyl disc with a neon pink ring and the cover in the centre,
  title / artist / album, progress bar with time, glowing pink play button, circular
  controls (shuffle, previous, play, next, repeat), second row (favorite, Block, sound,
  queue, add to playlist), live equalizer bars and light spin/float while playing.
- Sound screen: "Sound" title, Equalizer ON/OFF master switch, equalizer curve with band
  frequency labels (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz), preset chips (Flat, Bass, Vocal,
  Rock, Night, Custom) that never wrap, Bass boost, Virtualizer, Loudness and Normalizer
  rows, playback speed, pitch and balance.
- Settings: glass list cards with rescan, download, check for updates, permissions, about,
  sleep timer, Design Studio, sound, appearance, Unfav, hidden folders, duplicates,
  dynamic accent, crossfade, gapless, backup and restore.
- Light animations only: tap scale, fades, screen transitions, equalizer bars and the
  vinyl spin; bring-up shaded cards, cached paints and shaders, tickers stop when hidden.
- Light haptic feedback on tap.
- Live opening animation drawn at runtime with Canvas (vinyl, clay mark, bars, particles,
  glow), tap to skip, short when music is already playing.
- Optional accent colour from the current album cover.
- In-app clay snackbar messages instead of plain system toasts.
- No premium, pro, trial, subscription or purchase screens: every feature is free and open.

### In-app update banner (new in 2.0.0)
- On app open the app asks the public GitHub Releases API for the latest release of
  `masudredgaming-dot/music-player` (plain `HttpURLConnection` + `org.json`).
- If a newer version exists, a banner shows **"New version available"**, the version name,
  the APK size in MB and a **Download** button. The button downloads the APK with real
  progress (%) and opens the Android installer.
- The banner stays hidden when there is no update. Offline or a failed check stays silent
  and never crashes.
- **Settings → Check for updates** runs the same check on demand and shows a dialog with
  download progress and the installer.
- Uses the `REQUEST_INSTALL_PACKAGES` permission and a small framework `ContentProvider`
  (`UpdateFileProvider`) to hand the APK to the installer (no AndroidX FileProvider).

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

### Signing key (important for updates)

Every APK from v1.6.0 to v2.6.0 is signed with the **same Android debug key**
(SHA-256 `06:B7:D2:9B:9B:3A:98:90:F7:5E:DF:B0:65:B5:3C:15:41:24:FA:E6:5C:BF:DB:54:2B:A7:05:C5:7E:5A:9D:DA`).
The key is stored as base64 in `keystore/debug.keystore.b64` (alias `androiddebugkey`,
store and key password `android`). `app/build.gradle.kts` decodes it into
`build/signing/debug.keystore` and signs both debug and release builds with it.

This keeps the signature chain, so a new APK installs over the old app. **Do not replace
this key for future updates** — Android rejects an APK signed with a different key with
"App not installed". The same file works in Termux `build.sh` and CI, so a fresh build
machine cannot create a new key by accident. This is a public debug key for this personal
app only; do not use it for Play Store or other apps.

## Project structure

```
build.sh                      Termux one-command build
README.md
.gitignore
BUILD-REPORT.txt              Build report for every version
app/
  build.gradle.kts            versionCode 27, versionName 7.0.0, fixed debug signing key, empty dependencies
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
      DownloadActivity.kt     Download screen, history, Termux card and live progress
      TermuxBridge.kt         Termux RUN_COMMAND intent, saved job ids, polling, notification
      V7Core.kt               Pure v7 logic: Aurora Glass tokens, Termux spec, job ids, status parse, lyrics, streak, collage
      UpdateChecker.kt        GitHub API + Atom fallback, timeout-safe check, APK verify, installer hand-off, pending-install resume
      ReleaseParser.kt        Pure Kotlin release/Atom/notes parsers (JVM testable)
      UpdateCenterActivity.kt সব আপডেট screen: every release, notes, badges, APK/ZIP buttons
      UpdateFileProvider.kt   Framework provider that shares the update APK
      NowPlayingStageView.kt  Living Now Playing stage: gradient, bokeh, particles, beat pulse
      DiscSweepView.kt        Reflection sweep over the record
      WaveBarsView.kt         Waving colour bars (real spectrum or gentle fallback)
      GradientText.kt         Gradient headings and glowing title
keystore/debug.keystore.b64   Fixed public debug signing key (base64)
      EqBarsView.kt           Light live equalizer bars
      LinkFallback.kt         Open / share a failed link in another app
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
| `REQUEST_INSTALL_PACKAGES` | Install a downloaded update APK after you tap Download in the update banner. |
| `com.termux.permission.RUN_COMMAND` | Send a download command to the Termux app you installed, for background downloads with live progress. The `<queries>` entry for `com.termux` lets the app check if Termux is installed. |

The app has no analytics, no ads, no accounts and no server of its own. Download links are
sent only to the site you paste.

## Known limits

- **Auto DJ** picks songs by artist, album and favorites. It does not analyse audio or
  tempo. It never picks Unfav songs and never repeats a song that is already in the queue.
- **Cache cleaner** clears only the app cache folders (artwork previews, temp files). Your
  songs, downloads, playlists and settings stay.
- **Downloader sites change.** YouTube, Facebook, Instagram, TikTok, SoundCloud and X change
  their pages and protection from time to time. The downloader uses plain HTTPS without a
  JavaScript engine. When a site returns something it cannot read, the card shows the real
  reason and nothing is faked.
  - YouTube: tries 11 InnerTube clients in the yt-dlp 2026.11.23 order (VISIONOS 1.02,
    ANDROID_VR 1.60.19 / 1.61.48, IOS 21.26.4 / 20.49.6 / 20.10.4, ANDROID 21.26.364 /
    20.10.35, TVHTML5_SIMPLY, WEB_EMBEDDED_PLAYER and WEB), with matching User-Agent and
    client headers. Every chosen URL is probed with the same headers the download uses.
    If the media server refuses the download (403/410), the app asks for a fresh link from
    the next client and retries up to 4 times. Formats with the "n" throttle parameter are
    skipped when a plain stream exists; muxed MP4 (itag 18) is the fallback. YouTube may
    still answer "Sign in to confirm you are not a bot" for some networks; then the card
    shows that reason and the Open in browser / Share link buttons.
  - Facebook: follows short links, finds the video id, opens the public embed player and
    reads the hd_src / sd_src / browser_native_*_url MP4 fields. A desktop User-Agent is
    used (the mobile page returns HTTP 400). Private, login-only, photo or age-restricted
    posts cannot be fetched.
  - TikTok: reads the post's web data JSON (webapp.reflow.video.detail / webapp.video-detail)
    for the original sound (music.playUrl), the clean video stream (playAddr) and
    downloadAddr, plus the description and author. The real file header decides the saved
    extension, so an MP3 sound is saved as .mp3 and an M4A sound as .m4a. Short links are
    followed first; expired short links get a clear message.
  - Instagram: reads the public embed page. Private or login-only posts cannot be fetched.
    Posts without audio-only streams save the post's media (m4a).
  - SoundCloud: takes the public API key from SoundCloud's own JavaScript bundle, resolves
    the track, and downloads its HLS stream (init.mp4 + all .m4s segments joined into one
    .m4a). Go+ only and private tracks cannot be fetched.
  - X (Twitter): best effort through the public embed data. Login-only posts cannot be
    fetched.
  - Direct links: any public `http/https` audio or video file URL. Your link can expire if
    the site uses short-lived signed URLs.
- YouTube / Facebook / Instagram / TikTok / X video sources can contain a video track in an
  MP4 or WebM container. The file is saved under an audio extension and plays as audio in the
  app.
- Downloaded files get their title and artist from the file name and MediaStore tags; the
  app does not rewrite tags inside the audio bytes.
- URL-encoded names (`%F0%9F...`) are decoded into readable text for downloads and for
  MediaStore titles, and the album of a downloaded file is `Music+` (never "Downloads").
- The update check needs the phone to be online. It tries the GitHub API first and the
  public Atom feed when the API is rate limited or blocked. Android asks once for
  permission to install apps from MUSIC PLAYER the first time you install an update; the
  app continues the waiting install when you return from that settings page. Every
  release APK must stay signed with the fixed debug key in `keystore/debug.keystore.b64`.
- ReplayGain only changes files that already carry ReplayGain tags. Loudness is not measured.
- `.lrc` lyric files next to songs can be blocked by Android 13+ storage rules; embedded
  lyrics are read when the file path is readable. No online lyrics lookup.
- Notification and lock-screen slider come from the MediaSession state, not a custom
  notification SeekBar.
- Android Auto browsing is basic (Songs, Albums, Artists, Playlists, Favorites). A full car
  interface needs the AndroidX car library, which this project does not use.
- Launcher shortcuts need Android 7.1 (API 25) or newer. Android 7.0 has no shortcut API
  in the framework.
- Listening stats, A-B repeat, resume memory and queue actions need the app to be open or
  playing in the foreground service. Shortcuts still need the audio permission before
  Play All / Shuffle All can start.
- The Downloads folder setting changes where new downloads are saved. A folder picker is
  not used: you type or rename the folder name (for example `Music/MySongs`). Files that
  are already downloaded stay in their old folder.
- The icon is now an adaptive icon on Android 8+. Some launchers show the monochrome
  themed icon only when the launcher supports themed icons.
- Pull-to-refresh is not used because it needs AndroidX; Library has a **Rescan** button and
  the library also rescans by itself when files change.
- Equalizer bands and effects depend on the phone's audio system. Unsupported effects are
  shown as unavailable instead of dead sliders.
- The debug APK is not Play Store signed. The signing key is public by design; see
  `SECURITY.md`. v5.0.0 keeps the same key so it installs over v4.0.0.
- v5.0.0 motion, the colour cycle, sheet detents, the shared element morph and the update
  SHA-256 check were built and checked with JVM + Robolectric tests only. They are
  NOT DEVICE-TESTED on a real phone, so real frame times and touch feel are not measured.
- Blur-behind on sheets needs Android 12 (API 31) or newer; older versions keep the dim.
- Edge-swipe back is installed on Guide, Song list, Queue, Update Center, Listening Stats,
  Search and Downloads. MainActivity (tabs) and Now Playing keep their own gestures.
- The row swipe is two-zone: release past 50% runs Play next (blue), past 85% runs Favorite
  (pink). A full tap-and-slide reveal with separate buttons is not used.
- The colour cycle updates the backdrop, aurora, Now Playing stage and nav pill live at
  30 fps; other accent-coloured widgets pick up the new accent on the next normal repaint.
- The Sound sheet scrim uses the window dim and does not animate its alpha with the drag.

### v7.0.0 limits and left-for-later

- **Termux bridge is NOT DEVICE-TESTED.** The intent extras, shell quoting, status JSON
  parsing, formatting and fallback messages are JVM-tested, and the Python server and status
  files are tested offline, but no real Termux app on a phone was driven in this build.
  Termux must be installed from F-Droid or GitHub with `allow-external-apps = true`; the
  setup helper shows the exact commands.
- **Full English/Bangla on every older screen is NOT finished.** v7 adds complete English
  and Bangla for the Termux card, live progress, fallbacks, setup helper, What's new and
  the new Guide entries. Home, Library, Playlist, Now Playing, Queue, Settings body, Guide
  chrome, older dialogs and toasts still use the older mixed text.
- **Aurora Glass is a token set plus the v7 surfaces.** The redesigned Home hero, mini
  player, Now Playing layout, tabs, empty states, dialogs and a per-theme v7 polish pass are
  left for later. The album-art bloom, cheap tab-bar blur, collapsing titles on Library and
  Settings, corner-radius/position morph, drag-following sheet scrim, open row action strip
  and extra edge-back screens from the v5/v6 leftovers are also left for later.
- **Smart playlist collage** has tested picking logic only; the cover widget in Playlists
  does not draw the four tiles yet.
- **Multiple Termux jobs:** each link sent gets its own job id, status file and progress
  card. Only one process can own port 8765 at a time; when the port is busy the new job
  retries in the background and the card shows "Running in Termux" until polling works.
- **Folder browse** already exists from v3 (Library > Folders) and is unchanged.
- **Sleep timer fade-out** already existed and is unchanged. The new listening streak is
  wired into Listening Stats.
- The app never claims measured frame rate or smoothness. No real-phone testing was done
  for v7.
- Album art colour bloom behind the disc and per-fragment collapsing titles on Library and
  Settings were left out of v5.0.0 (Home has the collapsing title).

## Credits

Built by **Masud** (MASUD STUDIO BUILDER) with the Android framework and Kotlin.
Thanks to everyone who tests the app on real phones and reports what breaks.

### v6.0.0 known limits (honest list)
- The Language switch applies to the new Download screen, consent dialog, download
  notification, v6 Guide entries and What's new card. Older Home, Library, Playlist, Now
  Playing, Settings rows and update texts still use their existing English/Bangla mix and
  were not all moved to the new `Lang` helper yet.
- SAF folder: files are written into the folder you pick with the system picker. The best
  effort media scan works for normal phone storage; on other providers the song may need one
  media scan or a restart before the library lists it. MediaStore `Music/Music+` and the app
  fallback are the main paths.
- App fallback folder is under Android/data (app private external storage). MediaScan is
  requested, but some Android 11+ phones hide Android/data from other apps.
- Vimeo and Dailymotion: the app recognises the links and tries to read a direct audio URL
  from the page. When the page does not offer one, the card says so and points to the
  downloader tool. Full support for those two sites is in the Python tool.
- Video (MP4) download quality picker is in the Python tool; the app's grid shows the three
  real audio formats only, and says so.
- No new visual polish pass (album-art bloom, tab-bar blur, row action strip, smart playlist
  cover) was completed in this build; the v5 motion and colour features are unchanged.
- Nothing in v6.0.0 was installed or run on a real phone: all new behaviour is NOT
  DEVICE-TESTED.
