#!/usr/bin/env python3
"""Small offline tests for the downloader tool. Run: python3 downloader/test_tool.py"""
import json
import sys
import tempfile
import threading
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import download as dl  # noqa: E402

passed = 0
failed = 0


def check(name, cond):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL:", name)


spec = dl.load_spec()
check("tool version", dl.VERSION == "7.1.0")
check("spec version", spec["specVersion"] == 1)
check("nine sites", len(spec["sites"]) == 9)
for key in ("YOUTUBE", "FACEBOOK", "INSTAGRAM", "TIKTOK", "X", "SOUNDCLOUD", "VIMEO", "DAILYMOTION", "DIRECT"):
    check("site " + key, any(s["key"] == key for s in spec["sites"]))
for u, want in [
    ("https://youtu.be/dQw4w9WgXcQ", "YOUTUBE"),
    ("https://www.youtube.com/shorts/abc12345678", "YOUTUBE"),
    ("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "YOUTUBE"),
    ("https://www.facebook.com/watch/?v=1234567890", "FACEBOOK"),
    ("https://fb.watch/abc/", "FACEBOOK"),
    ("https://www.instagram.com/reel/XYZ123/", "INSTAGRAM"),
    ("https://vm.tiktok.com/ZMabc/", "TIKTOK"),
    ("https://x.com/user/status/12345", "X"),
    ("https://soundcloud.com/artist/track", "SOUNDCLOUD"),
    ("https://vimeo.com/123456789", "VIMEO"),
    ("https://www.dailymotion.com/video/x8abcde", "DAILYMOTION"),
    ("https://example.com/song.mp3", "DIRECT"),
    ("https://example.com/page", "UNKNOWN"),
    ("not a link", "UNKNOWN"),
]:
    check("detect " + u, dl.detect_site(u, spec) == want)
check("audio qualities", [q["key"] for q in spec["audioQualities"]] == ["BEST", "AAC", "SMALL"])
check("video qualities", [q["key"] for q in spec["videoQualities"]] == ["144", "240", "360", "480", "720", "1080", "1440"])
check("filename basic", dl.sanitize_filename("Song", "Artist", "m4a", spec) == "Song - Artist.m4a")
check("filename illegal chars", "/" not in dl.sanitize_filename('a/b:c*d?e"f<g>h|i', "", "m4a", spec))
check("filename no artist", dl.sanitize_filename("Song", "Unknown artist", "mp3", spec) == "Song.mp3")
check("filename empty", dl.sanitize_filename("", "", "m4a", spec) == "Audio.m4a")
check("filename max 80 + ext", len(dl.sanitize_filename("x" * 200, "", "m4a", spec).split(".")[0]) <= 80)
for key in spec["errors"]:
    check("error en " + key, bool(spec["errors"][key].get("en")))
    check("error bn " + key, bool(spec["errors"][key].get("bn")))
args = dl.build_ytdlp_args("https://youtu.be/x", "audio", "AAC", "/tmp/out", spec)
check("audio args format", "-f" in args and "--audio-format" in args and "m4a" in args)
check("audio args bitrate", "128K" in args)
vargs = dl.build_ytdlp_args("https://youtu.be/x", "video", "720", "/tmp/out", spec)
check("video args height", any("height<=720" in a for a in vargs))
check("video args mp4", "--merge-output-format" in vargs and "mp4" in vargs)
check("unknown quality falls back", dl.audio_quality(spec, "NOPE")["key"] == "BEST")
check("video quality lookup", dl.video_quality(spec, "1080")["height"] == 1080)
check("no link error", "https://" in dl.download("not a link", spec=spec)["error"])

# ---- v7 Termux/job contract in sites.json
tm = spec.get("termux", {})
check("termux port 8765", tm.get("port") == 8765)
check("termux job pattern", tm.get("jobPattern") == dl.JOB_RE.pattern)
check("termux statusDir", tm.get("statusDir") == "$HOME/.music-player-status")
check("termux outDir", tm.get("outDir") == "$HOME/storage/shared/Music/Music+")
check("termux setup command", "allow-external-apps" in tm.get("setupCommand", "") and "termux-reload-settings" in tm.get("setupCommand", ""))
check("termux script", tm.get("script", "").endswith("downloader/download.py"))
for key in ("termux_not_installed", "termux_permission_denied", "termux_send_failed", "termux_running",
            "termux_done", "termux_failed", "termux_paused", "termux_stop_sent", "termux_sent", "termux_setup_note"):
    item = tm.get("messages", {}).get(key, {})
    check("termux msg en " + key, bool(item.get("en")))
    check("termux msg bn " + key, bool(item.get("bn")))
    check("termux msg differs " + key, item.get("en") != item.get("bn"))
check("no em dash in sites", "\u2014" not in json.dumps(spec, ensure_ascii=False))

# ---- job ids
check("job valid", dl.job_valid("job-abc-0"))
check("job invalid spaces", not dl.job_valid("job abc"))
check("job invalid short", not dl.job_valid("abc"))
check("job invalid long", not dl.job_valid("x" * 41))
check("job invalid slash", not dl.job_valid("job/../x"))
check("clean job trims", dl.clean_job(" job-abc-0 ") == "job-abc-0")
try:
    dl.clean_job("bad job!")
    check("clean job raises", False)
except ValueError:
    check("clean job raises", True)

# ---- status payload + file
tmp = tempfile.TemporaryDirectory()
sd = Path(tmp.name) / "status"
data = dl.status_payload("downloading", "job-abc-0", percent=45.6, speed=1258291.2, eta=65, title="Song", filename="Song.m4a")
check("status payload percent rounded", data["percent"] == 46)
check("status payload percent clamped", dl.status_payload("downloading", "job-abc-0", percent=140)["percent"] == 100)
check("status payload negative clamped", dl.status_payload("downloading", "job-abc-0", percent=-5)["percent"] == 0)
check("status payload fields", set(["state", "percent", "speed", "eta", "title", "filename", "filepath", "error", "job"]).issubset(data.keys()))
check("status payload defaults", dl.status_payload("done", "job-abc-0")["error"] == "")
path = dl.write_status(sd, "job-abc-0", data)
check("status file written", path is not None and Path(path).exists())
back = dl.read_status(sd, "job-abc-0")
check("status read back", back and back["state"] == "downloading" and back["percent"] == 46)
check("status missing job None", dl.read_status(sd, "job-nope-0") is None)
check("status bad job None", dl.read_status(sd, "bad job") is None)
check("status bad job no write", dl.write_status(sd, "bad job", data) is None)
(Path(sd) / "job-badf-0.json").write_text("{not json")
check("status corrupt file None", dl.read_status(sd, "job-badf-0") is None)
check("stop marker", dl.request_stop(sd, "job-abc-0") and dl.stop_file(sd, "job-abc-0").exists())
check("stop bad job", not dl.request_stop(sd, "x"))

# ---- progress server
server = dl.serve_status(sd, 0)
port = server.server_address[1]
base = f"http://127.0.0.1:{port}"


def get(path):
    try:
        with urllib.request.urlopen(base + path, timeout=5) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8"))


code, obj = get("/status?job=job-abc-0")
check("server status 200", code == 200 and obj["state"] == "downloading" and obj["percent"] == 46)
code, obj = get("/status?job=job-miss-0")
check("server status missing 404", code == 404 and obj["state"] == "missing")
code, obj = get("/status?job=bad%20job")
check("server bad job 400", code == 400 and obj["state"] == "error")
code, obj = get("/stop?job=job-new-0")
check("server stop 200", code == 200 and obj["ok"] and dl.stop_file(sd, "job-new-0").exists())
code, obj = get("/jobs")
check("server jobs list", code == 200 and any(j["job"] == "job-abc-0" for j in obj["jobs"]))
code, obj = get("/")
check("server root", code == 200 and obj["version"] == dl.VERSION)

# ---- progress hook (no yt-dlp needed)
base_data = {"title": "", "filename": "", "filepath": ""}
hook = dl.make_progress_hook(sd, "job-hook-0", base_data, "en", spec)
hook({"status": "downloading", "_percent_str": " 50.0%", "speed": 2048, "eta": 12, "filename": "/x/Song.m4a", "info_dict": {"title": "Song"}})
st = dl.read_status(sd, "job-hook-0")
check("hook writing state", st and st["state"] == "downloading" and st["percent"] == 50 and st["eta"] == 12)
check("hook speed", st and abs(st["speed"] - 2048.0) < 0.01)
check("hook filename", st and st["filename"] == "Song.m4a")
dl.request_stop(sd, "job-hook-0")
try:
    hook({"status": "downloading", "filename": "/x/Song.m4a", "info_dict": {"title": "Song"}})
    check("hook stop raises", False)
except dl.DownloadCancelled:
    check("hook stop raises", True)
st = dl.read_status(sd, "job-hook-0")
check("hook stop writes paused", st and st["state"] == "paused" and st["error"] == dl.termux_msg(spec, "termux_paused", "en"))
# ---- multi-job: two jobs on two ports at the same time (v7.1.0)
import socket


def free_port():
    s = socket.socket()
    s.bind(("127.0.0.1", 0))
    p = s.getsockname()[1]
    s.close()
    return p


p1, p2 = free_port(), free_port()
dl.write_status(sd, "job-one-0", dl.status_payload("downloading", "job-one-0", percent=20, title="One"))
dl.write_status(sd, "job-two-0", dl.status_payload("downloading", "job-two-0", percent=70, title="Two"))
srv1 = dl.serve_status(sd, p1)
srv2 = dl.serve_status(sd, p2)
check("two servers different ports", srv1.server_address[1] != srv2.server_address[1])
with urllib.request.urlopen(f"http://127.0.0.1:{p1}/status?job=job-one-0", timeout=5) as r:
    o1 = json.loads(r.read().decode("utf-8"))
with urllib.request.urlopen(f"http://127.0.0.1:{p2}/status?job=job-two-0", timeout=5) as r:
    o2 = json.loads(r.read().decode("utf-8"))
check("multi job one on port 1", o1["percent"] == 20 and o1["title"] == "One")
check("multi job two on port 2", o2["percent"] == 70 and o2["title"] == "Two")
with urllib.request.urlopen(f"http://127.0.0.1:{p2}/stop?job=job-two-0", timeout=5) as r:
    o3 = json.loads(r.read().decode("utf-8"))
check("multi job stop on port 2", o3["ok"] and dl.stop_file(sd, "job-two-0").exists())
with urllib.request.urlopen(f"http://127.0.0.1:{p1}/jobs", timeout=5) as r:
    jobs = json.loads(r.read().decode("utf-8"))["jobs"]
check("multi job shared registry lists all", {"job-one-0", "job-two-0", "job-abc-0"}.issubset({j["job"] for j in jobs}))
srv2.shutdown()
srv2.server_close()
# port 1 still answers after port 2 closed
code, obj = get(f"/status?job=job-one-0".replace(f":{port}", f":{p1}")) if False else (0, {})
with urllib.request.urlopen(f"http://127.0.0.1:{p1}/status?job=job-one-0", timeout=5) as r:
    check("port 1 alive after port 2 closed", json.loads(r.read().decode("utf-8"))["state"] == "downloading")
srv1.shutdown()
srv1.server_close()
server.shutdown()
server.server_close()
tmp.cleanup()

# ---- output folder fallback
tmp2 = tempfile.TemporaryDirectory()
out = dl.resolve_out_dir(str(Path(tmp2.name) / "Music+"))
check("resolve explicit out", out == str(Path(tmp2.name) / "Music+") and Path(out).is_dir())
tmp2.cleanup()

# ---- CLI argument parsing
check("usage text has termux flags", "--serve-port" in dl.USAGE and "--job" in dl.USAGE)

print(f"Python tool tests: PASS {passed} FAIL {failed}")
sys.exit(1 if failed else 0)
