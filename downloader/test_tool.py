#!/usr/bin/env python3
"""Small offline tests for the downloader tool. Run: python3 downloader/test_tool.py"""
import json
import sys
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
print(f"Python tool tests: PASS {passed} FAIL {failed}")
sys.exit(1 if failed else 0)
