#!/usr/bin/env bash
# Music Player Downloader Tool - install helper (MIT)
# Works in Termux on Android and on normal Linux / macOS.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
echo "Music Player Downloader Tool installer"
command -v python3 >/dev/null 2>&1 || { echo "python3 is missing. In Termux run: pkg install python"; exit 1; }
if ! command -v ffmpeg >/dev/null 2>&1; then
  echo "ffmpeg is missing. In Termux run: pkg install ffmpeg"
fi
if command -v pip >/dev/null 2>&1; then
  pip install --upgrade yt-dlp
elif command -v pip3 >/dev/null 2>&1; then
  pip3 install --upgrade yt-dlp
else
  echo "pip is missing. In Termux run: pkg install python"
  exit 1
fi
python3 - <<'PY'
try:
    import yt_dlp
    print("yt-dlp is ready:", getattr(yt_dlp.version, "__version__", "ok"))
except Exception as exc:
    print("yt-dlp check failed:", exc)
PY
echo "Done. Try: python3 \"$HERE/download.py\" \"https://youtu.be/VIDEO_ID\""
echo "Web page: python3 \"$HERE/web.py\"  then open http://127.0.0.1:8765"
