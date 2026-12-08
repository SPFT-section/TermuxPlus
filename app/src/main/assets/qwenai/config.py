import os
from pathlib import Path

HOME = Path(os.environ.get("QWENAI_HOME", Path.home() / ".qwenai"))
MODEL_FILE = "qwen2.5-coder-1.5b-instruct-q4_k_m.gguf"
MODEL_URL = os.environ.get(
    "QWENAI_MODEL_URL",
    "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/" + MODEL_FILE,
)
MODEL_PATH = HOME / "models" / MODEL_FILE
PID_FILE = HOME / "server.pid"
LOG_FILE = HOME / "server.log"

HOST = "127.0.0.1"  # local only, never exposed to the network
PORT = int(os.environ.get("QWENAI_PORT", "8089"))
CTX = int(os.environ.get("QWENAI_CTX", "4096"))
THREADS = int(os.environ.get("QWENAI_THREADS", str(min(4, os.cpu_count() or 4))))
SERVER_BIN = os.environ.get("QWENAI_SERVER_BIN", "llama-server")
MAX_DIFF_CHARS = int(os.environ.get("QWENAI_MAX_DIFF", "6000"))
