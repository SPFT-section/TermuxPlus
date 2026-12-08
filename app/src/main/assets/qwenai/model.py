"""Download the GGUF model, with resume."""
import shutil
import urllib.error
import urllib.request

from . import config


def is_installed():
    p = config.MODEL_PATH
    if not p.is_file():
        return False
    with p.open("rb") as f:
        return f.read(4) == b"GGUF"


def download(progress=print):
    if is_installed():
        progress("มีโมเดลอยู่แล้ว: %s" % config.MODEL_PATH)
        return
    dest = config.MODEL_PATH
    part = dest.with_name(dest.name + ".part")
    dest.parent.mkdir(parents=True, exist_ok=True)
    have = part.stat().st_size if part.exists() else 0

    req = urllib.request.Request(config.MODEL_URL, headers={"User-Agent": "qwenai"})
    if have:
        req.add_header("Range", "bytes=%d-" % have)
    try:
        res = urllib.request.urlopen(req, timeout=60)
    except urllib.error.HTTPError as e:
        if e.code == 416:  # stale or oversized partial file
            part.unlink()
            return download(progress)
        raise

    with res:
        if have and res.status != 206:  # server ignored Range
            have = 0
        length = int(res.headers.get("Content-Length") or 0)
        total = have + length if length else 0
        if length and shutil.disk_usage(dest.parent).free < length + 100 * 1024 * 1024:
            raise RuntimeError("พื้นที่เครื่องไม่พอ")
        done, last = have, -1
        with part.open("ab" if have else "wb") as f:
            while True:
                chunk = res.read(1 << 20)
                if not chunk:
                    break
                f.write(chunk)
                done += len(chunk)
                pct = done * 100 // total if total else done >> 20
                if pct != last:
                    progress("ดาวน์โหลด %d%s" % (pct, "%" if total else " MB"))
                    last = pct

    if total and done != total:
        raise RuntimeError("โหลดไม่ครบ ให้สั่ง pull ซ้ำเพื่อโหลดต่อ")
    with part.open("rb") as f:
        if f.read(4) != b"GGUF":
            part.unlink()
            raise RuntimeError("ไฟล์ที่ได้ไม่ใช่โมเดล GGUF")
    part.replace(dest)
    progress("เสร็จแล้ว: %s" % dest)
