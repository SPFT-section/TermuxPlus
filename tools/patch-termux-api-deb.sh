#!/usr/bin/env bash
#
# Fetch the official arm64 Termux:API apt package and re-target its shell client at the
# receiver that ships inside the TermuxPlus APK (com.termux/.ApiReceiver).
#
# Upstream hard-codes the component "com.termux.api/.TermuxApiReceiver" in the client
# (termux-api-broadcast + libtermux-api.so). TermuxPlus keeps the same applicationId as
# Termux, so the component must point at com.termux instead. The replacement is padded
# with NUL bytes to keep the exact same byte length, which lets us patch the prebuilt
# binaries without recompiling the client or rebuilding the bootstrap.
#
# Usage: tools/patch-termux-api-deb.sh
# Output: app/src/main/assets/termuxplus/termux-api.deb
set -euo pipefail

PKG_VERSION="${PKG_VERSION:-0.60.1}"
ARCH="${ARCH:-aarch64}"
DEB_NAME="termux-api_${PKG_VERSION}_${ARCH}.deb"
URL="https://packages.termux.dev/apt/termux-main/pool/main/t/termux-api/${DEB_NAME}"

OLD="com.termux.api/.TermuxApiReceiver"
NEW="com.termux/.ApiReceiver"
# The helper scripts hard-code the upstream package too. These files are plain text, so a normal
# (unpadded) replacement is used.
KEEP_OLD="com.termux.api/.KeepAliveService"
KEEP_NEW="com.termux/com.termux.api.KeepAliveService"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
OUT_DIR="$ROOT_DIR/app/src/main/assets/termuxplus"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

echo "Downloading $URL"
curl -fsSL -o "$WORK_DIR/$DEB_NAME" "$URL"

echo "Extracting package"
dpkg-deb -R "$WORK_DIR/$DEB_NAME" "$WORK_DIR/pkg"

echo "Patching Termux:API client component -> $NEW"
find "$WORK_DIR/pkg" -path "$WORK_DIR/pkg/DEBIAN" -prune -o -type f -print0 > "$WORK_DIR/files.list"
PATCHED=0
PATCHED_KEEP=0
while IFS= read -r -d '' file; do
    if grep -q --binary-files=text -- "$KEEP_OLD" "$file"; then
        python3 - "$file" "$KEEP_OLD" "$KEEP_NEW" <<'PY'
import sys
path, old, new = sys.argv[1], sys.argv[2].encode(), sys.argv[3].encode()
with open(path, "rb") as f:
    data = f.read()
count = data.count(old)
if count != 1:
    raise SystemExit(f"{path}: expected exactly 1 occurrence of {old!r}, found {count}")
with open(path, "wb") as f:
    f.write(data.replace(old, new))
print(f"  patched {path}")
PY
        PATCHED_KEEP=$((PATCHED_KEEP + 1))
    fi
    if ! grep -q --binary-files=text -- "$OLD" "$file"; then
        continue
    fi
    python3 - "$file" "$OLD" "$NEW" <<'PY'
import sys
path, old, new = sys.argv[1], sys.argv[2].encode(), sys.argv[3].encode()
with open(path, "rb") as f:
    data = f.read()
count = data.count(old)
if count != 1:
    raise SystemExit(f"{path}: expected exactly 1 occurrence of {old!r}, found {count}")
if len(new) > len(old):
    raise SystemExit("replacement must not be longer than the original string")
data = data.replace(old, new + b"\0" * (len(old) - len(new)))
with open(path, "wb") as f:
    f.write(data)
print(f"  patched {path}")
PY
    PATCHED=$((PATCHED + 1))
done < "$WORK_DIR/files.list"

if [ "$PATCHED" -eq 0 ]; then
    echo "ERROR: no Termux:API client binary contained $OLD" >&2
    exit 1
fi
if [ "$PATCHED_KEEP" -eq 0 ]; then
    echo "WARNING: no termux-api-start/stop script contained $KEEP_OLD" >&2
fi

echo "Regenerating DEBIAN/md5sums"
(
    cd "$WORK_DIR/pkg"
    find . -path ./DEBIAN -prune -o -type f -print | sed 's|^\./||' | sort | while IFS= read -r f; do
        md5sum "$f"
    done > DEBIAN/md5sums
)

echo "Building patched package"
PATCHED_DEB="$WORK_DIR/termux-api_${PKG_VERSION}_${ARCH}-termuxplus.deb"
dpkg-deb --root-owner-group -b "$WORK_DIR/pkg" "$PATCHED_DEB"

mkdir -p "$OUT_DIR"
install -m 0644 "$PATCHED_DEB" "$OUT_DIR/termux-api.deb"
echo "Wrote $OUT_DIR/termux-api.deb"
