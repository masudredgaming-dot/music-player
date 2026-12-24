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
file-name sanitizer and both language error texts.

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
