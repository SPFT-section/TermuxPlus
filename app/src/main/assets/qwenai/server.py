"""Manage llama-server and talk to it."""
import json
import os
import shutil
import signal
import subprocess
import time
import urllib.request
from pathlib import Path

from . import config, model

BASE = "http://%s:%d" % (config.HOST, config.PORT)
# ignore http_proxy for localhost
_opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def healthy():
    try:
        with _opener.open(BASE + "/health", timeout=2) as r:
            return r.status == 200
    except OSError:
        return False


def _pid():
    """PID of the server we started, or None."""
    try:
        pid = int(config.PID_FILE.read_text())
        cmd = Path("/proc/%d/cmdline" % pid).read_bytes()
    except (OSError, ValueError):
        return None
    return pid if str(config.MODEL_PATH).encode() in cmd else None


def _available_mb():
    """MemAvailable in MB, or None when /proc/meminfo cannot be read."""
    try:
        for line in open("/proc/meminfo"):
            if line.startswith("MemAvailable:"):
                return int(line.split()[1]) // 1024
    except (OSError, ValueError, IndexError):
        pass
    return None


def start(progress=print, timeout=180):
    if healthy():
        if _pid() is None:
            raise RuntimeError("พอร์ต %d มีเซิร์ฟเวอร์อื่นใช้อยู่ ตั้ง QWENAI_PORT ใหม่" % config.PORT)
        return
    if not model.is_installed():
        raise RuntimeError("ยังไม่มีโมเดล สั่ง: qwenai pull")
    if not shutil.which(config.SERVER_BIN):
        raise RuntimeError("ไม่พบ llama-server สั่ง: pkg install llama-cpp")
    if _pid() is None:
        config.HOME.mkdir(parents=True, exist_ok=True)
        with config.LOG_FILE.open("wb") as log:
            proc = subprocess.Popen(
                [config.SERVER_BIN, "-m", str(config.MODEL_PATH),
                 "--host", config.HOST, "--port", str(config.PORT),
                 "-c", str(config.CTX), "-t", str(config.THREADS)],
                stdout=log, stderr=log, start_new_session=True)
        config.PID_FILE.write_text(str(proc.pid))
    else:
        proc = None
    free = _available_mb()
    if free is not None and free < 2000:
        progress("⚠ RAM ว่างเหลือ %d MB (โมเดลใช้ราว 1.5-2 GB) ปิดแอปอื่นก่อนถ้าค้าง" % free)
    progress("กำลังโหลดโมเดลเข้า RAM...")
    end = time.time() + timeout
    while time.time() < end:
        if healthy():
            return
        if proc and proc.poll() is not None:
            break
        time.sleep(1)
    stop()
    raise RuntimeError("เซิร์ฟเวอร์เริ่มไม่สำเร็จ ดู log: %s" % config.LOG_FILE)


def stop():
    pid = _pid()
    if pid:
        os.kill(pid, signal.SIGTERM)
    if config.PID_FILE.exists():
        config.PID_FILE.unlink()
    return bool(pid)


def chat_history(system, messages, max_tokens=400):
    body = json.dumps({
        "messages": [{"role": "system", "content": system}] + messages,
        "temperature": 0.2,
        "max_tokens": max_tokens,
    }).encode()
    req = urllib.request.Request(BASE + "/v1/chat/completions", body,
                                 {"Content-Type": "application/json"})
    with _opener.open(req, timeout=600) as r:
        return json.load(r)["choices"][0]["message"]["content"].strip()


def chat(system, user, max_tokens=400):
    return chat_history(system, [{"role": "user", "content": user}], max_tokens)
