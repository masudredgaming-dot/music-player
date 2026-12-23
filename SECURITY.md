# Security notes for MUSIC PLAYER v5.0.0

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

**In v5.0.0 the key is unchanged**, so v5.0.0 installs over v4.0.0, v3.0.0 and older.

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
- Direct media URLs only; platform page links are refused.

## Reporting

If something looks wrong, send `Download/appcrash.txt` to the owner. Do not post the
debug keystore anywhere expecting it to be private.
