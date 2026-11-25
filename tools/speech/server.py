"""Локальный сервер приложения и распознавания. Записи обрабатываются в памяти."""
import functools
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import sys
import webbrowser
from threading import Lock
from urllib.parse import urlsplit

from engine import Engine, MAX_SECONDS, RATE, ROOT, read_wav
from scoring import words

PATH = "/api/speech"
LIMIT = 2 * RATE * MAX_SECONDS + 4096


class Handler(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        redirects = {"/": "/index.html", "/practice/index.html": "/practice/index.html?mode=server"}
        if self.path in redirects:
            self.send_response(302)
            self.send_header("Location", redirects[self.path])
            self.end_headers()
            return
        if self.path == PATH:
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(b'{"ready":true}')
        else:
            super().do_GET()

    def do_POST(self):
        origin = self.headers.get("Origin")
        if self.path != PATH:
            self.send_error(404)
            return
        if origin and urlsplit(origin).netloc != self.headers.get("Host"):
            self.send_error(403)
            return
        if self.headers.get_content_type() != "audio/wav":
            self.send_error(415)
            return
        try:
            size = int(self.headers.get("Content-Length", 0))
        except ValueError:
            size = 0
        if not 0 < size <= LIMIT:
            self.send_error(413)
            return
        if not self.server.recognition_lock.acquire(blocking=False):
            self.send_error(429)
            return
        try:
            self.connection.settimeout(30)
            try:
                pcm = read_wav(self.rfile.read(size))
            except ValueError:
                self.send_error(400)
                return
            self.send_response(200)
            self.send_header("Content-Type", "application/x-ndjson; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            def emit(kind, text, alternatives=()):
                record = json.dumps({"type": kind, "text": text, "alternatives": alternatives}, ensure_ascii=False)
                self.wfile.write((record + "\n").encode("utf-8"))
                self.wfile.flush()
            try:
                result = self.server.engine.recognize(pcm, lambda text: emit("partial", text))
                options = {}
                for key in ("mbr", "whisper", "vosk"):
                    text = result.get(key, "")
                    tokens = tuple(words(text))
                    if tokens and list(tokens) != words(result["text"]):
                        options.setdefault(tokens, text)
                emit("final", result["text"], list(options.values())[:2])
            except (ConnectionError, TimeoutError):
                return
            except Exception:
                emit("error", "Не удалось завершить распознавание. Попробуйте ещё раз.")
        except (ConnectionError, TimeoutError):
            pass
        finally:
            self.server.recognition_lock.release()


if __name__ == "__main__":
    public = ROOT.parents[2] / "Мобильная версия"
    handler = functools.partial(Handler, directory=str(public))
    port = int(os.environ.get("PRO_SPEECH_PORT", 4174))
    with ThreadingHTTPServer(("127.0.0.1", port), handler) as server:
        print("Загружаются модели русского распознавания…", flush=True)
        server.engine = Engine()
        server.recognition_lock = Lock()
        print(f"Приложение готово. Откройте http://127.0.0.1:{server.server_port}", flush=True)
        if "--open" in sys.argv:
            webbrowser.open(f"http://127.0.0.1:{server.server_port}")
        server.serve_forever()
