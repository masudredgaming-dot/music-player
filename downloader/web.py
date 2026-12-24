#!/usr/bin/env python3
"""Tiny local web page for the Music Player downloader tool (MIT).

Start it in Termux or on a computer:
    python3 downloader/web.py
Then open http://127.0.0.1:8765 in the browser, paste a link, pick Audio or
Video and a quality, and watch the progress log. It calls download.py.
"""
import html
import json
import threading
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import download as dl  # noqa: E402

PORT = 8765
SPEC = dl.load_spec()
LOG = []
LOCK = threading.Lock()


def page(body):
    return f"""<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Music Player Downloader</title>
<style>
body{{font-family:system-ui,sans-serif;background:#15121f;color:#eee;margin:0;padding:18px}}
.card{{background:#221c33;border-radius:18px;padding:16px;margin-bottom:14px}}
input,select,button{{font-size:16px;padding:10px;border-radius:12px;border:0;margin:4px 0;width:100%;box-sizing:border-box}}
button{{background:#9b7bff;color:#fff;font-weight:700}}
pre{{white-space:pre-wrap;font-size:12px;color:#cfc6e8}}
a{{color:#b9a4ff}}
</style></head><body>
<h2>Music Player Downloader</h2>
<div class="card">
<form method="post" action="/go">
<input name="url" placeholder="Paste a video or audio link" required>
<select name="kind"><option value="audio">Audio (M4A)</option><option value="video">Video (MP4)</option></select>
<select name="quality"><option value="BEST">Audio: Best M4A</option><option value="AAC">Audio: 128K M4A</option>
<option value="SMALL">Audio: 64K M4A</option><option value="720">Video: 720p HD</option>
<option value="1080">Video: 1080p HD</option><option value="480">Video: 480p</option>
<option value="360">Video: 360p</option><option value="240">Video: 240p</option>
<option value="144">Video: 144p</option></select>
<button type="submit">Download</button>
</form>
<p style="font-size:12px">Sites: YouTube, Facebook, Instagram, TikTok, X, SoundCloud, Vimeo, Dailymotion, direct links.</p>
</div>
{body}
<p style="font-size:12px"><a href="https://github.com/masudredgaming-dot/music-player/tree/main/downloader">Source on GitHub (MIT)</a>.
Only download what you have the right to save.</p>
</body></html>"""


class Handler(BaseHTTPRequestHandler):
    def send(self, code, text):
        data = text.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        with LOCK:
            log = "".join(LOG[-40:])
        self.send(200, page("<div class='card'><b>Progress</b><pre>" + html.escape(log or "No jobs yet.") + "</pre></div>"))

    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        form = urllib.parse.parse_qs(self.rfile.read(length).decode("utf-8"))
        url = (form.get("url") or [""])[0].strip()
        kind = (form.get("kind") or ["audio"])[0]
        quality = (form.get("quality") or ["BEST"])[0]
        site = dl.detect_site(url, SPEC)

        def run():
            with LOCK:
                LOG.append(f"Start {kind} {quality} {url}\n")
            res = dl.download(url, kind, quality)
            with LOCK:
                if res.get("ok"):
                    LOG.append(f"Saved: {res['dir']}/{res['file']} ({res['site']})\n")
                else:
                    LOG.append("Error: " + res.get("error", "unknown") + "\n")

        threading.Thread(target=run, daemon=True).start()
        self.send(200, page(f"<div class='card'><b>Job started</b><p>{html.escape(site)}: {html.escape(url)}</p>"
                            "<p>Reload this page to see progress.</p><p><a href='/'>Back</a></p></div>"))


if __name__ == "__main__":
    print(f"Music Player Downloader web page: http://127.0.0.1:{PORT}")
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
