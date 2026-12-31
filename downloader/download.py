#!/usr/bin/env python3
"""Music Player open-source downloader tool (MIT), v7.0.0.

Downloads video (MP4) or audio (M4A / MP3) from YouTube, Facebook, Instagram,
TikTok, X/Twitter, SoundCloud, Vimeo, Dailymotion and direct media links.
The optional backend is the third-party `yt-dlp` program (see install.sh).
This tool is separate from the Android app: the app never bundles Python.

Termux background mode (v7):
    download.py --job <id> --serve-port 8765 --status-dir DIR --video 720 --out DIR <url>
starts a small progress server on 127.0.0.1:8765 and writes one JSON status file
per job id on every tick:
    {state, percent, speed, eta, title, filename, filepath, error, job, ...}
GET /status?job=<id> returns that JSON. GET /stop?job=<id> asks the job to stop
(the job then reports state "paused" and keeps its .part file).

Shared rules live in sites.json: supported hosts, quality mapping, file-name
sanitizer, the Termux/job contract and the English / Bangla error texts. The app
ships the same file byte for byte in app/src/main/res/raw/sites.json.
"""
import json
import os
import re
import sys
import threading
import time
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

VERSION = "7.1.0"
HERE = Path(__file__).resolve().parent
SITES_FILE = HERE / "sites.json"
DEFAULT_OUT = os.environ.get("DOWNLOADER_OUT", str(Path.home() / "Music+"))
DEFAULT_STATUS_DIR = os.environ.get("DOWNLOADER_STATUS_DIR", str(Path.home() / ".music-player-status"))
DEFAULT_JOB = "job-cli-0"
DIRECT_EXTS = {"mp3", "m4a", "aac", "mp4", "webm", "opus", "ogg", "wav", "flac", "m4b", "3gp"}
JOB_RE = re.compile(r"^[A-Za-z0-9_-]{4,40}$")


class DownloadCancelled(Exception):
    """Raised from the progress hook when the user asks the job to stop."""


def load_spec():
    with open(SITES_FILE, "r", encoding="utf-8") as f:
        return json.load(f)


def msg(spec, key, lang="en"):
    item = spec.get("errors", {}).get(key, {})
    return item.get(lang) or item.get("en") or key


def termux_msg(spec, key, lang="en"):
    item = spec.get("termux", {}).get("messages", {}).get(key, {})
    return item.get(lang) or item.get("en") or key


# ---------------------------------------------------------------- Termux/job status

def job_valid(job):
    return bool(job) and bool(JOB_RE.match(str(job)))


def clean_job(job):
    """Returns a valid job id or raises ValueError."""
    text = str(job or "").strip()
    if job_valid(text):
        return text
    raise ValueError("job id must be 4 to 40 letters, digits, _ or -")


def status_dir_of(status_dir=None):
    return Path(status_dir or DEFAULT_STATUS_DIR).expanduser()


def status_file(status_dir, job):
    return status_dir_of(status_dir) / f"{job}.json"


def stop_file(status_dir, job):
    return status_dir_of(status_dir) / f"{job}.stop"


def status_payload(state, job="", percent=0, speed=0, eta=0, title="", filename="", filepath="", error="", **extra):
    data = {
        "job": job,
        "state": state,
        "percent": max(0, min(100, int(round(float(percent or 0))))),
        "speed": max(0, float(speed or 0)),
        "eta": max(0, int(eta or 0)),
        "title": title or "",
        "filename": filename or "",
        "filepath": filepath or "",
        "error": error or "",
        "updated": int(time.time()),
    }
    data.update(extra)
    return data


def write_status(status_dir, job, data):
    """Atomic write of one job status file so a poller never reads half of it."""
    if not job_valid(job):
        return None
    folder = status_dir_of(status_dir)
    folder.mkdir(parents=True, exist_ok=True)
    target = folder / f"{job}.json"
    tmp = folder / f"{job}.json.tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False)
    os.replace(tmp, target)
    return target


def read_status(status_dir, job):
    if not job_valid(job or ""):
        return None
    path = status_file(status_dir, job)
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        return data if isinstance(data, dict) else None
    except Exception:
        return None


def request_stop(status_dir, job):
    """Creates the stop marker for a job. Returns True when the job is valid."""
    if not job_valid(job):
        return False
    folder = status_dir_of(status_dir)
    folder.mkdir(parents=True, exist_ok=True)
    with open(stop_file(status_dir, job), "w", encoding="utf-8") as f:
        f.write(str(int(time.time())))
    return True


def resolve_out_dir(explicit=None):
    """Same folders the app uses: shared Music/Music+ first, app folder as fallback."""
    candidates = []
    if explicit:
        candidates.append(Path(explicit).expanduser())
    else:
        env = os.environ.get("DOWNLOADER_OUT")
        if env:
            candidates.append(Path(env).expanduser())
        shared = Path.home() / "storage" / "shared"
        if shared.exists():
            candidates.append(shared / "Music" / "Music+")
            candidates.append(shared / "Android" / "data" / "com.masud.musicplayer" / "files" / "Music" / "Music+")
        candidates.append(DEFAULT_OUT)
    for c in candidates:
        try:
            c.mkdir(parents=True, exist_ok=True)
            probe = c / ".write-test"
            probe.write_text("ok", encoding="utf-8")
            probe.unlink()
            return str(c)
        except Exception:
            continue
    return str(candidates[-1])


def _percent_of(d):
    raw = d.get("_percent_str")
    if raw:
        try:
            return float(str(raw).replace("%", "").strip())
        except Exception:
            pass
    done = d.get("downloaded_bytes") or 0
    total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
    if total:
        return max(0.0, min(100.0, done * 100.0 / total))
    return 0.0


def _base_name(d):
    name = d.get("filename") or d.get("tmpfilename") or ""
    if not name:
        info = d.get("info_dict") or {}
        name = info.get("title") or ""
    return os.path.basename(str(name))


def make_progress_hook(status_dir, job, base=None, lang="en", spec=None):
    """Returns a yt-dlp progress hook that writes the live status JSON on every tick."""
    state = {"last": 0.0}

    def hook(d):
        if job and stop_file(status_dir, job).exists():
            if spec is not None:
                write_status(status_dir, job, status_payload(
                    "paused", job, percent=_percent_of(d), title=(d.get("info_dict") or {}).get("title", ""),
                    filename=_base_name(d), error=termux_msg(spec, "termux_paused", lang)))
            raise DownloadCancelled()
        now = time.time()
        if d.get("status") == "downloading" and now - state["last"] < 0.2:
            return
        state["last"] = now
        info = d.get("info_dict") or {}
        base.update({
            "state": "downloading",
            "percent": _percent_of(d),
            "speed": d.get("speed") or 0,
            "eta": d.get("eta") or 0,
            "title": info.get("title") or base.get("title", ""),
            "filename": _base_name(d),
            "error": "",
        })
        write_status(status_dir, job, status_payload(job=job, **base))

    return hook


def serve_status(status_dir, port=8765):
    """Starts the localhost progress server in a background thread. Returns the server."""
    folder = status_dir_of(status_dir)
    folder.mkdir(parents=True, exist_ok=True)

    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, obj):
            data = json.dumps(obj, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            parsed = urllib.parse.urlparse(self.path)
            query = urllib.parse.parse_qs(parsed.query)
            job = (query.get("job") or [""])[0]
            if parsed.path == "/status":
                if not job_valid(job):
                    self._send(400, {"state": "error", "error": "bad job id", "job": job})
                    return
                data = read_status(folder, job)
                if data is None:
                    self._send(404, {"state": "missing", "error": "job not found", "job": job})
                else:
                    self._send(200, data)
                return
            if parsed.path == "/stop":
                if not request_stop(folder, job):
                    self._send(400, {"ok": False, "error": "bad job id", "job": job})
                    return
                self._send(200, {"ok": True, "job": job, "state": "stop-requested"})
                return
            if parsed.path == "/jobs":
                jobs = []
                for p in sorted(folder.glob("*.json")):
                    try:
                        with open(p, "r", encoding="utf-8") as f:
                            obj = json.load(f)
                        jobs.append({"job": p.stem, "state": obj.get("state", ""), "percent": obj.get("percent", 0)})
                    except Exception:
                        continue
                self._send(200, {"jobs": jobs})
                return
            self._send(200, {"name": "Music Player Downloader", "version": VERSION, "port": port})

        def log_message(self, fmt, *args):  # keep the Termux terminal quiet
            return

    server = ThreadingHTTPServer(("127.0.0.1", int(port)), Handler)
    server.daemon_threads = True
    threading.Thread(target=server.serve_forever, name="status-server", daemon=True).start()
    return server


def ensure_status_server(status_dir, port=8765, retry_seconds=3.0):
    """Binds the progress server. If the port is busy (another job owns it), retry in the
    background so this job's status is served as soon as the port is free."""
    try:
        return serve_status(status_dir, port)
    except OSError:
        def retry():
            while True:
                time.sleep(retry_seconds)
                try:
                    serve_status(status_dir, port)
                    return
                except OSError:
                    continue
        threading.Thread(target=retry, name="status-retry", daemon=True).start()
        return None


# ---------------------------------------------------------------- site helpers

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


def _record(job, status_dir, data):
    if job and status_dir is not None:
        write_status(status_dir, job, data)


# ---------------------------------------------------------------- download

def download(url, kind="audio", quality="BEST", out_dir=None, lang="en", spec=None, job=None, status_dir=None):
    """Downloads one link. When job + status_dir are given, writes live status JSON."""
    spec = spec or load_spec()
    track = bool(job)
    if track and not job_valid(job):
        return {"ok": False, "error": "bad job id"}
    folder = status_dir_of(status_dir) if track else None

    def fail(key, extra=""):
        text = msg(spec, key, lang) + extra
        _record(job, folder, status_payload("error", job, error=text, title="", filename="", filepath=""))
        return {"ok": False, "error": text}

    if not url.startswith(("http://", "https://")):
        return fail("no_link")
    site = detect_site(url, spec)
    if site == "UNKNOWN":
        return fail("unsupported_site")
    problem = ensure_ytdlp()
    if problem:
        _record(job, folder, status_payload("error", job, error=problem))
        return {"ok": False, "error": problem}
    import yt_dlp  # type: ignore

    resolved = resolve_out_dir(out_dir)
    os.makedirs(resolved, exist_ok=True)
    if folder is not None:
        try:
            stop_file(folder, job).unlink()
        except OSError:
            pass
    _record(job, folder, status_payload("starting", job, percent=0, error=""))

    is_audio = kind != "video"
    if is_audio:
        q = audio_quality(spec, quality)
        fmt = q["ytdlp"]
    else:
        vq = video_quality(spec, quality) or spec["videoQualities"][-1]
        h = int(vq["height"])
        fmt = f"bestvideo[height<={h}][ext=mp4]+bestaudio[ext=m4a]/best[height<={h}][ext=mp4]/best[height<={h}]/best"

    base = {"title": "", "filename": "", "filepath": ""}
    hook = make_progress_hook(folder, job, base, lang, spec) if folder is not None else None
    opts = {
        "quiet": True,
        "no_warnings": True,
        "noplaylist": True,
        "restrictfilenames": False,
        "windowsfilenames": False,
        "format": fmt,
        "outtmpl": {"default": os.path.join(resolved, "%(title).80s - %(uploader).60s.%(ext)s")},
    }
    if is_audio:
        opts["extractaudio"] = True
        opts["audioformat"] = q["format"]
        if int(q.get("bitrateKbps", 0)) > 0:
            opts["audioquality"] = f'{q["bitrateKbps"]}K'
    if hook is not None:
        opts["progress_hooks"] = [hook]
    title, artist = "", ""
    try:
        with yt_dlp.YoutubeDL(opts) as ydl:
            info = ydl.extract_info(url, download=False)
            title = (info or {}).get("title") or ""
            artist = (info or {}).get("uploader") or (info or {}).get("artist") or ""
            base["title"] = title
            if hook is not None:
                _record(job, folder, status_payload("starting", job, percent=0, title=title))
            ydl.download([url])
    except DownloadCancelled:
        text = termux_msg(spec, "termux_paused", lang)
        _record(job, folder, status_payload("paused", job, title=title, error=text))
        return {"ok": False, "paused": True, "error": text}
    except Exception as exc:  # network or site change
        text = str(exc).lower()
        key = "network" if ("network" in text or "timed out" in text or "resolve" in text or "connection" in text) else "expired"
        return fail(key, f" [{exc}]")

    ext = audio_quality(spec, quality)["format"] if is_audio else "mp4"
    file_name = sanitize_filename(title, artist, ext, spec)
    path = os.path.join(resolved, file_name)
    _record(job, folder, status_payload("downloading", job, percent=99, title=title, filename=file_name))
    _record(job, folder, status_payload("done", job, percent=100, title=title, filename=file_name,
                                        filepath=path if os.path.exists(path) else "", site=site, kind="audio" if is_audio else "video",
                                        quality=quality))
    return {"ok": True, "file": file_name, "site": site, "dir": resolved, "path": path if os.path.exists(path) else ""}


USAGE = (
    "Usage: download.py <url> [--audio BEST|AAC|SMALL | --video 144|240|360|480|720|1080|1440]\n"
    "       [--out DIR] [--lang en|bn] [--job ID] [--status-dir DIR] [--serve-port 8765]\n"
    "       download.py --serve-port 8765   (progress server only)\n"
)


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    spec = load_spec()
    if not argv:
        print(__doc__.strip())
        print("\n" + USAGE)
        return 1
    url = ""
    kind, quality, out_dir, lang = "audio", "BEST", None, "en"
    job, status_dir, serve_port = None, None, None
    i = 0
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
        elif a == "--job" and i + 1 < len(argv):
            job = argv[i + 1]; i += 2
        elif a == "--status-dir" and i + 1 < len(argv):
            status_dir = argv[i + 1]; i += 2
        elif a == "--serve-port" and i + 1 < len(argv):
            try:
                serve_port = int(argv[i + 1])
            except ValueError:
                print("Error: --serve-port needs a number")
                return 2
            i += 2
        elif a in ("-h", "--help"):
            print(USAGE)
            return 0
        elif not url and not a.startswith("--"):
            url = a; i += 1
        else:
            i += 1
    if job is not None and not job_valid(job):
        print("Error: " + "job id must be 4 to 40 letters, digits, _ or -")
        return 2
    if not url and job is not None:
        job = None
    if serve_port is not None:
        srv = ensure_status_server(status_dir, serve_port)
        if srv is not None:
            print(f"Progress server: http://127.0.0.1:{serve_port}/status?job=<id>")
        else:
            print(f"Progress server port {serve_port} is busy, will retry in the background")
    if not url:
        if serve_port is None:
            print(USAGE)
            return 1
        try:
            while True:
                time.sleep(3600)
        except KeyboardInterrupt:
            return 0
    if job is None and serve_port is not None:
        job = "job-" + str(int(time.time() * 1000)) + "-0"
    res = download(url, kind, quality, out_dir, lang, spec, job=job, status_dir=status_dir)
    if res.get("ok"):
        print(f"Saved: {res['dir']}/{res['file']} ({res['site']})")
        return 0
    if res.get("paused"):
        print("Paused: " + res.get("error", "paused"))
        return 3
    print("Error: " + res.get("error", "unknown"))
    return 2


if __name__ == "__main__":
    sys.exit(main())
