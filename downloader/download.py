#!/usr/bin/env python3
"""Music Player open-source downloader tool (MIT).

Downloads video (MP4) or audio (M4A / MP3) from YouTube, Facebook, Instagram,
TikTok, X/Twitter, SoundCloud, Vimeo, Dailymotion and direct media links.
The optional backend is the third-party `yt-dlp` program (see install.sh).
This tool is separate from the Android app: the app never bundles Python.

Shared rules live in sites.json: supported hosts, quality mapping, file-name
sanitizer and the English / Bangla error texts. The app ships the same file
byte for byte in app/src/main/res/raw/sites.json.
"""
import json
import os
import re
import sys
from pathlib import Path

VERSION = "6.0.0"
HERE = Path(__file__).resolve().parent
SITES_FILE = HERE / "sites.json"
DEFAULT_OUT = os.environ.get("DOWNLOADER_OUT", str(Path.home() / "Music+"))
DIRECT_EXTS = {"mp3", "m4a", "aac", "mp4", "webm", "opus", "ogg", "wav", "flac", "m4b", "3gp"}


def load_spec():
    with open(SITES_FILE, "r", encoding="utf-8") as f:
        return json.load(f)


def msg(spec, key, lang="en"):
    item = spec.get("errors", {}).get(key, {})
    return item.get(lang) or item.get("en") or key


def host_of(url):
    rest = url.split("://", 1)[-1] if "://" in url else url
    auth = rest.split("/", 1)[0].split("?", 1)[0].split("#", 1)[0]
    return auth.rsplit("@", 1)[-1].split(":", 1)[0].lower()


def path_ext(url):
    path = url.split("://", 1)[-1] if "://" in url else url
    path = path.split("#", 1)[0].split("?", 1)[0]
    last = path.rsplit("/", 1)[-1]
    return last.rsplit(".", 1)[-1].lower() if "." in last else ""


def detect_site(url, spec):
    """Returns the site key (YOUTUBE, FACEBOOK, ...) or UNKNOWN."""
    h = host_of(url.strip())
    if not h:
        return "UNKNOWN"
    for site in spec["sites"]:
        if site["key"] == "DIRECT":
            continue
        for host in site["hosts"]:
            if h == host or h.endswith("." + host):
                return site["key"]
    return "DIRECT" if path_ext(url) in DIRECT_EXTS else "UNKNOWN"


def sanitize_part(value, spec):
    fn = spec["filename"]
    value = re.sub(r'[\\/:*?"<>|\x00-\x1f]', " ", value)
    value = re.sub(r"\s+", " ", value).strip(" .-")
    return value[: int(fn["maxPart"])].strip()


def sanitize_filename(title, artist, ext, spec):
    fn = spec["filename"]
    t = sanitize_part(title or "", spec) or fn["defaultTitle"]
    a = sanitize_part(artist or "", spec)
    if a.lower() in ("", "unknown", "<unknown>", "unknown artist"):
        base = t
    else:
        base = f"{t} - {a}"
    if len(base) > int(fn["maxBase"]):
        base = base[: int(fn["maxBase"])].strip()
    ext = (ext or fn["audioExt"]).lower().lstrip(".")
    return f"{base}.{ext}"


def audio_quality(spec, key):
    for q in spec["audioQualities"]:
        if q["key"] == key.upper():
            return q
    return spec["audioQualities"][0]


def video_quality(spec, key):
    for q in spec["videoQualities"]:
        if q["key"] == str(key):
            return q
    return None


def build_ytdlp_args(url, kind, quality_key, out_dir, spec):
    """Returns the yt-dlp argument list for one download. Pure, easy to test."""
    out_dir = str(out_dir)
    if kind == "audio":
        q = audio_quality(spec, quality_key)
        args = ["-f", q["ytdlp"], "-x", "--audio-format", q["format"]]
        if int(q.get("bitrateKbps", 0)) > 0:
            args += ["--audio-quality", f'{q["bitrateKbps"]}K']
        args += ["-o", os.path.join(out_dir, "%(title).80s - %(uploader).60s.%(ext)s")]
        return args + [url]
    vq = video_quality(spec, quality_key) or spec["videoQualities"][-1]
    h = int(vq["height"])
    fmt = f"bestvideo[height<={h}][ext=mp4]+bestaudio[ext=m4a]/best[height<={h}][ext=mp4]/best[height<={h}]/best"
    args = ["-f", fmt, "--merge-output-format", "mp4", "--recode-video", "mp4"]
    args += ["-o", os.path.join(out_dir, "%(title).80s - %(uploader).60s.%(ext)s")]
    return args + [url]


def ensure_ytdlp():
    try:
        import yt_dlp  # noqa: F401
        return None
    except Exception as exc:  # pragma: no cover - depends on the machine
        return (
            "yt-dlp is not installed. Run: bash downloader/install.sh\n"
            "অথবা Termux-এ: pkg install python ffmpeg && pip install yt-dlp\n"
            f"({exc})"
        )


def download(url, kind="audio", quality="BEST", out_dir=DEFAULT_OUT, lang="en", spec=None):
    spec = spec or load_spec()
    if not url.startswith(("http://", "https://")):
        return {"ok": False, "error": msg(spec, "no_link", lang)}
    site = detect_site(url, spec)
    if site == "UNKNOWN":
        return {"ok": False, "error": msg(spec, "unsupported_site", lang)}
    problem = ensure_ytdlp()
    if problem:
        return {"ok": False, "error": problem}
    import yt_dlp  # type: ignore

    os.makedirs(out_dir, exist_ok=True)
    args = build_ytdlp_args(url, kind, quality, out_dir, spec)
    opts = {"quiet": False, "no_warnings": False, "noplaylist": True, "restrictfilenames": False,
            "windowsfilenames": False, "outtmpl": {"default": os.path.join(out_dir, "%(title).80s - %(uploader).60s.%(ext)s")}}
    try:
        with yt_dlp.YoutubeDL(opts) as ydl:
            info = ydl.extract_info(url, download=False)
            title = (info or {}).get("title") or ""
            artist = (info or {}).get("uploader") or (info or {}).get("artist") or ""
            # yt-dlp options carry the format / audio settings selected above.
            ydl.params["format"] = args[args.index("-f") + 1]
            if kind == "audio":
                q = audio_quality(spec, quality)
                ydl.params["extractaudio"] = True
                ydl.params["audioformat"] = q["format"]
            ydl.download([url])
    except Exception as exc:  # network or site change
        text = str(exc).lower()
        key = "network" if ("network" in text or "timed out" in text or "resolve" in text) else "expired"
        return {"ok": False, "error": msg(spec, key, lang) + f" [{exc}]"}
    ext = (audio_quality(spec, quality)["format"] if kind == "audio" else "mp4")
    return {"ok": True, "file": sanitize_filename(title, artist, ext, spec), "site": site, "dir": out_dir}


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    spec = load_spec()
    if not argv:
        print(__doc__.strip())
        print("\nUsage: download.py <url> [--audio BEST|AAC|SMALL | --video 144|240|360|480|720|1080|1440] [--out DIR] [--lang en|bn]")
        return 1
    url = argv[0]
    kind, quality, out_dir, lang = "audio", "BEST", DEFAULT_OUT, "en"
    i = 1
    while i < len(argv):
        a = argv[i]
        if a == "--video" and i + 1 < len(argv):
            kind, quality = "video", argv[i + 1]; i += 2
        elif a == "--audio" and i + 1 < len(argv):
            kind, quality = "audio", argv[i + 1]; i += 2
        elif a == "--out" and i + 1 < len(argv):
            out_dir = argv[i + 1]; i += 2
        elif a == "--lang" and i + 1 < len(argv):
            lang = argv[i + 1]; i += 2
        else:
            i += 1
    res = download(url, kind, quality, out_dir, lang, spec)
    if res.get("ok"):
        print(f"Saved: {res['dir']}/{res['file']} ({res['site']})")
        return 0
    print("Error: " + res.get("error", "unknown"))
    return 2


if __name__ == "__main__":
    sys.exit(main())
