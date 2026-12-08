#!/usr/bin/env sh
set -eu
SRC=$(cd "$(dirname "$0")/../../app/src/main/assets" && pwd)
PREFIX=${PREFIX:-$HOME/.local}
command -v python3 >/dev/null || pkg install -y python
command -v git >/dev/null || pkg install -y git
command -v llama-server >/dev/null || pkg install -y llama-cpp
mkdir -p "$PREFIX/lib/qwenai" "$PREFIX/bin"
cp "$SRC"/qwenai/*.py "$PREFIX/lib/qwenai/"
cat > "$PREFIX/bin/qwenai" <<EOT
#!/usr/bin/env sh
PYTHONPATH="$PREFIX/lib" exec python3 -m qwenai "\$@"
EOT
chmod +x "$PREFIX/bin/qwenai"
echo "ติดตั้งแล้ว ต่อไปสั่ง: qwenai pull"
