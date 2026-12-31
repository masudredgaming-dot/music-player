# Music Player Downloader Tool (MIT)

An open-source command line and small local web tool that downloads **video (MP4)**
or **audio (M4A / MP3)** from YouTube, Facebook, Instagram, TikTok, X (Twitter),
SoundCloud, Vimeo, Dailymotion and direct media links.

The tool uses Python 3 and the third-party `yt-dlp` program. It lives in this
`downloader/` folder only. The Android app does **not** bundle Python or yt-dlp.

## Install in Termux (Android)

```bash
pkg update && pkg install python ffmpeg git -y
git clone https://github.com/masudredgaming-dot/music-player.git
cd music-player
bash downloader/install.sh
```

`install.sh` installs `yt-dlp` with pip and checks that `ffmpeg` is there.

## Termux background mode (v7.0.0)

The Music Player app can send a link to this tool through the Termux RUN_COMMAND
service. The download then runs in Termux (also after you leave the app) and the app
shows live progress.

One-time setup (the app's **Connect and setup** dialog copies this line):

```bash
pkg install -y python git && termux-setup-storage && git clone --depth 1 https://github.com/masudredgaming-dot/music-player $HOME/music-player-downloader && bash $HOME/music-player-downloader/downloader/install.sh && grep -q 'allow-external-apps' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings
```

Termux must allow external apps: the line `allow-external-apps = true` in
`~/.termux/termux.properties`, then `termux-reload-settings`.

What the app runs for one job:

```bash
python3 ~/music-player-downloader/downloader/download.py --job <id> --serve-port 8765 \
  --status-dir ~/.music-player-status --lang en --audio BEST \
  --out ~/storage/shared/Music/Music+ "https://youtu.be/VIDEO_ID"
```

- `--job <id>`: 4 to 40 letters, digits, `_` or `-`. One status file per job.
- `--status-dir DIR`: default `~/.music-player-status`.
- `--serve-port PORT`: starts a localhost progress server on `127.0.0.1:8765`.
  If the port is busy (another job owns it) the job retries in the background.
- Output folder: `--out` if given; else `DOWNLOADER_OUT`; else
  `~/storage/shared/Music/Music+` when `~/storage/shared` exists; else the app folder
  `~/storage/shared/Android/data/com.masud.musicplayer/files/Music/Music+`; else `~/Music+`.

Progress server endpoints (localhost only):

| Request | Answer |
|---|---|
| `GET /status?job=<id>` | The job's JSON status, or 404 `{"state":"missing"}` |
| `GET /stop?job=<id>` | Writes the stop marker so the job pauses and keeps its `.part` file |
| `GET /jobs` | List of known job ids with state and percent |

Status JSON fields (written atomically on every tick):

```json
{"job":"job-abc-0","state":"downloading","percent":46,"speed":1258291.2,"eta":65,
 "title":"Song","filename":"Song.m4a","filepath":"","error":"","updated":1700000000}
```

`state` is one of `starting`, `downloading`, `done`, `error`, `paused`.
`speed` is bytes per second and `eta` is seconds; the app formats them.
Serve only (no download):

```bash
python3 downloader/download.py --serve-port 8765
```

`downloader/sites.json` holds the shared Termux values under `"termux"`: port, job
pattern, paths, setup command and ten messages in English and Bangla.

## Command line

```bash
# Best audio (M4A) into ~/Music+
python3 downloader/download.py "https://youtu.be/VIDEO_ID"

# 128K M4A into a folder you choose
python3 downloader/download.py "https://www.instagram.com/reel/XYZ/" --audio AAC --out /sdcard/Music/Music+

# 720p MP4 video
python3 downloader/download.py "https://vimeo.com/123456789" --video 720

# Bangla error messages
python3 downloader/download.py "https://x.com/user/status/123" --lang bn

# Short command
bash downloader/dl "https://soundcloud.com/artist/track"
```

Audio qualities: `BEST` (Best M4A), `AAC` (128K M4A), `SMALL` (64K M4A).
Video qualities: `144`, `240`, `360`, `480`, `720`, `1080`, `1440` (2K, when the source has it).

## Local web page

```bash
python3 downloader/web.py
# open http://127.0.0.1:8765 in your browser
```

Paste a link, pick Audio or Video and a quality, press Download, then reload the page
to see the progress log.

## Tests

```bash
python3 downloader/test_tool.py
```

The tests are offline: they check the site list, link detection, quality mapping,
file-name sanitizer, both language error texts, the Termux block in `sites.json`, job id
validation, status JSON write/read, the progress server (`/status`, `/stop`, `/jobs`),
the progress hook including stop/paused, and the output folder fallback. 124 checks.

## How it connects to the app

`downloader/sites.json` is the **one shared spec**:

- supported hosts per site,
- audio and video quality mapping (including the yt-dlp format selectors),
- file-name sanitizer rules,
- English and Bangla error texts.

The Android app ships the same file byte for byte as
`app/src/main/res/raw/sites.json`. The JVM test `jvm-tests/Test60.kt` fails if the two
files differ. In the app, the **Download music** screen has a row
"Open-source downloader tool / ওপেন সোর্স ডাউনলোডার টুল" that opens this folder on GitHub:
https://github.com/masudredgaming-dot/music-player/tree/main/downloader

## Legal note

Only download audio or video that you own or have the right to save. Respect copyright
and the terms of each site. You are responsible for what you download and how you use it.

## License

MIT. See `LICENSE` in this folder.

## v7.1.0 multi-job note

Each job can run its own status server with `--serve-port <port>`. The app gives the first
job port 8765 and the next free slot up to 8772, and polls each card on that job's port. All
jobs share the same `--status-dir`, so `/jobs` on any port lists every active job. The tool
version is 7.1.0; the CLI flags are unchanged from 7.0.0.
