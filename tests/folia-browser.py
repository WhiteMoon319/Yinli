"""Serve the pinned Folia archive and a silent, synthetic lifecycle test on loopback."""
from hashlib import sha256
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import re
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1]
spec = (root/'src/main/kotlin/io/github/whitemoon319/yinli/FoliaPackSpec.kt').read_text()
digest = re.search(r'SHA256 = "([0-9a-f]{64})"', spec)[1]
pack = root/'build/folia'/f'Yinli-Folia-{digest[:16]}.zip'
if sha256(pack.read_bytes()).hexdigest() != digest:
    raise SystemExit('Folia archive does not match FoliaPackSpec')
page = b'''<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Yinli Folia test</title><div id="mount"></div><pre id="results"></pre>
<script src="/test.js"></script>'''
driver = Path(__file__).with_suffix('.js').read_bytes()


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        name = self.path[1:]
        if not name:
            body, mime = page, 'text/html'
        elif name == 'test.js':
            body, mime = driver, 'text/javascript'
        elif name in assets:
            body = archive.read(name)
            mime = {'html': 'text/html', 'js': 'text/javascript', 'png': 'image/png'}.get(
                name.rsplit('.', 1)[-1], 'application/octet-stream')
        else:
            return self.send_error(404)
        self.send_response(200)
        self.send_header('Content-Type', mime)
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == '__main__':
    with ZipFile(pack) as archive, ThreadingHTTPServer(('127.0.0.1', 0), Handler) as server:
        assets = set(archive.namelist())
        print(f'http://127.0.0.1:{server.server_port}/', flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
