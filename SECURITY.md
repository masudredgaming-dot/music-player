# Security notes for MUSIC PLAYER v7.4.0

## Signing key (important)

This personal app is signed with ONE fixed Android **debug** key, stored as base64 in
`keystore/debug.keystore.b64`. The key is public: it is in this repository and in every
source ZIP, so anyone can read it.

- Key alias: `androiddebugkey`, store and key password: `android`
- Certificate SHA-256: `06b7d29b9b3a9890f75edfb065b53c154124fae65cbfdb542ba705c57e5a9dda`
- Package: `com.masud.musicplayer`

The key is public on purpose. It lets every update install over the older version on the
owner's phone, because Android refuses an update signed with a different key.

**Do not treat this key as secret.** Do not use it for a Play Store release or for an app
that protects money, accounts or private data.

### Plan for a private release key (later version)

A later version (not v5.0.0) can move to a private release key:

1. Create a new keystore on the owner's computer, never commit it and never put it in a ZIP.
2. Keep the old public debug key for the update path until the owner is ready to do one
   clean install: Android cannot update an app across two different signing keys.
3. Store the private key password in a password manager, not in the repository.
4. Publish the new certificate SHA-256 in release notes and in `SECURITY.md`.

**In v5.0.0, v7.0.0, v7.1.0, v7.2.0, v7.3.0 and v7.4.0 the key is unchanged**, so v7.4.0 installs over every earlier version.
The certificate SHA-256 was re-checked on the v7.1.0 APK and matches the value above.

## App update safety (v5.0.0)

- **Allow-listed URL:** the APK download URL must equal the fixed GitHub release URL of
  `masudredgaming-dot/music-player` (`UpdateSecurity.isAllowedDownloadUrl`). Any other
  host, repository, scheme or file name is refused with a Bengali message.
- **SHA-256 check:** the release APK digest is read from the GitHub asset `digest` field or
  from a `SHA-256: <64 hex>` line in the release notes. The downloaded file is hashed before
  it can be installed; a missing or different hash cancels the update.
- **No downgrades:** a candidate version older than the installed version is refused
  (`UpdateSecurity.isDowngrade`).
- **APK checks:** package name, version code and name, ZIP header, size and the signing
  certificate must match the installed app before the installer opens.
- **One User-Agent:** all HTTP requests use `AppVersion.USER_AGENT`, built from one version
  constant in `V5Core.kt`.
- **Browser fallback:** the "browser" button opens the release page URL only; it does not
  download or install anything.

These are code-level protections, **NOT DEVICE-TESTED** on a phone in this build.

## Termux bridge (v7.0.0)

- The app declares `com.termux.permission.RUN_COMMAND` and a `<queries>` entry for
  `com.termux`. It only sends commands to the Termux app the user installed; no other app is
  targeted.
- Every Termux command is built from fixed paths, a validated job id (`[A-Za-z0-9_-]{4,40}`),
  a quality value checked against `sites.json`, and the user's link. Each argument is
  shell-quoted (`shellQuote`) so a link cannot inject extra shell commands.
- The progress server listens on `127.0.0.1:8765` only (loopback, not reachable from the
  network). It serves job status JSON and accepts a stop request; it does not execute
  anything from a request.
- Status files live in `~/.music-player-status` inside Termux. Job ids are validated before
  they are used in a file path or URL.
- The app stores only the active Termux job (id, link, type, quality, title, start time) in
  local SharedPreferences and removes it when the job finishes.
- The app still has no accounts, ads, analytics or server of its own. The link is sent only
  to the site you paste and to the local Termux tool.

## Privacy

- No accounts, no analytics, no ads, no crash upload, no tracking.
- Everything (favourites, playlists, stats, queue) stays in local app storage.
- `Download/appcrash.txt` is written only when something crashes and is meant to be sent
  to the owner by hand.
- The app reads the phone's audio files only after the user grants the audio permission.

## Downloader

- First run shows a consent screen that says the user must own or have the right to save
  what they download. The answer is stored as a local setting.
- v5.0.0 adds no new download sites and no bypass of any site's rules.
- v7.0.0 adds the optional Termux background path; the same sites, consent and rules apply.
- v6.0.0 and v7.0.0 keep the consent screen and the shared `sites.json`.
- In v7.1.0 each Termux job uses its own loopback port from 127.0.0.1:8765 to 127.0.0.1:8772
  (still loopback only, chosen from free slots 8765..8772, invalid ports fall back to 8765).
  The status folder is shared by all jobs, and the /jobs endpoint lists every job.
- v7.1.0 adds no new permissions, no new sites and no new network destination.
- The Termux bridge is code-reviewed and JVM/offline tested, **NOT DEVICE-TESTED** on a phone.

## Reporting

If something looks wrong, send `Download/appcrash.txt` to the owner. Do not post the
debug keystore anywhere expecting it to be private.

## Home screen widgets (v7.3.0)

- The four widget receivers are exported because Android requires `android:exported="true"`
  for widget providers and boot receivers. They accept only the system `APPWIDGET_UPDATE`
  action and the app's own `com.masud.musicplayer.WIDGET_*` broadcast actions.
- Widget controls (play/pause, next, previous, shuffle, like, quick play, seek) only call
  the existing player actions and read the existing library and favorites. They open no
  activity except the plain "open" tap, which starts Now Playing inside the app.
- Widget broadcasts come from `PendingIntent` objects created by the app with
  `FLAG_IMMUTABLE`; other apps cannot fill or change them.
- The only new permission is `android.permission.RECEIVE_BOOT_COMPLETED`, a normal
  permission used to refresh widgets after a reboot. No contacts, location, camera, mic,
  SMS or call permission was added.

## Automatic download setup (v7.4.0)

- No new Android permission was added in v7.4.0. The app still uses the existing
  `com.termux.permission.RUN_COMMAND` permission to send commands to Termux.
- Auto setup sends one fixed command (Python check, tool download when missing, allow
  external apps line, install.sh, start the status server). The command is built in
  `AutoSetupMath` with fixed absolute Termux paths and no user input.
- Link handoff reuses the existing validated job id, quality and URL arguments; the app still
  checks job ids and only reads the local status server on `127.0.0.1:8765`.
- If Termux refuses the command, the app copies the setup command to the clipboard only
  after the user taps Auto setup. It does not run anything outside Termux.
