#!/usr/bin/env bash
# end-to-end test with a fake model file and fake llama-server
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../../../app/src/main/assets" && pwd); T=$(mktemp -d)
export PYTHONPATH="$ROOT" QWENAI_HOME="$T/home" QWENAI_PORT=18089
cat > "$T/llama-server" <<'PY'
#!/usr/bin/env python3
import json, sys
from http.server import BaseHTTPRequestHandler, HTTPServer
class H(BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def send(self,o):
        self.send_response(200); self.end_headers(); self.wfile.write(json.dumps(o).encode())
    def do_GET(self): self.send({"status":"ok"})
    def do_POST(self):
        self.rfile.read(int(self.headers["Content-Length"]))
        self.send({"choices":[{"message":{"content":"```\nAdd hello file\n```"}}]})
HTTPServer(("127.0.0.1",int(sys.argv[sys.argv.index("--port")+1])),H).serve_forever()
PY
chmod +x "$T/llama-server"; export QWENAI_SERVER_BIN="$T/llama-server"
trap 'python3 -m qwenai stop >/dev/null; rm -rf "$T"' EXIT
mkdir "$T/repo"; cd "$T/repo"; git init -q; git config user.email a@b; git config user.name t
python3 - <<'PY'
# real HTTP download, resuming from a partial file
import os, threading
from http.server import BaseHTTPRequestHandler, HTTPServer
data = b"GGUF" + b"x" * 3000000
class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        start = int(self.headers.get("Range", "bytes=0-")[6:-1])
        self.send_response(206 if start else 200)
        self.send_header("Content-Length", str(len(data) - start)); self.end_headers()
        self.wfile.write(data[start:])
s = HTTPServer(("127.0.0.1", 0), H)
threading.Thread(target=s.serve_forever, daemon=True).start()
os.environ["no_proxy"] = "127.0.0.1"
from qwenai import config, model
config.MODEL_URL = "http://127.0.0.1:%d/m" % s.server_port
config.MODEL_PATH.parent.mkdir(parents=True)
config.MODEL_PATH.with_name(config.MODEL_FILE + ".part").write_bytes(data[:1000])
model.download(lambda m: None)
assert config.MODEL_PATH.read_bytes() == data
s.shutdown()
PY
echo hi > hello.txt; git add hello.txt
python3 -m qwenai review >/dev/null
echo y | python3 -m qwenai commit >/dev/null
test "$(git log -1 --format=%s)" = "Add hello file"
python3 -m qwenai status
echo PASS
