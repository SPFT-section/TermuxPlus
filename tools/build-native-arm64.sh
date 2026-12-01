#!/usr/bin/env bash
#
# Build the three TermuxPlus JNI libraries with the *host* clang and install them into
# */src/main/jniLibs/arm64-v8a. Needed when building on an arm64 machine (e.g. Termux/proot),
# because the official Android NDK only ships a linux-x86_64 toolchain and cannot run ndk-build
# or llvm-strip there.
#
# After running this script build with:
#   TERMUXPLUS_PREBUILT_NATIVE=1 ./gradlew :app:assembleDebug
#
# On x86_64 CI/desktop this script is not used: the normal ndk-build path is used instead.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
API=21
TARGET="aarch64-linux-android$API"

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
    echo "ANDROID_NDK_HOME must point at the NDK (for the liblog stub)." >&2
    exit 1
fi
LIBLOG="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/$API/liblog.so"
if [ ! -f "$LIBLOG" ]; then
    echo "liblog stub not found: $LIBLOG" >&2
    exit 1
fi

CLANG="$(command -v clang)"
CLANGXX="$(command -v clang++)"
if [ -z "$CLANG" ] || [ -z "$CLANGXX" ]; then
    echo "clang/clang++ not found in PATH" >&2
    exit 1
fi

# Inside Termux/proot, termux-exec rewrites self-exec calls and breaks clang's driver.
run() { env -u TERMUX_EXEC__PROC_SELF_EXE -u PROOT_L2S_DIR "$@"; }

BOOTSTRAP_ZIP="$ROOT_DIR/app/src/main/cpp/bootstrap-aarch64.zip"
if [ ! -f "$BOOTSTRAP_ZIP" ]; then
    echo "Missing $BOOTSTRAP_ZIP — run ./gradlew :app:downloadBootstraps first." >&2
    exit 1
fi

APP_JNI="$ROOT_DIR/app/src/main/jniLibs/arm64-v8a"
EMU_JNI="$ROOT_DIR/terminal-emulator/src/main/jniLibs/arm64-v8a"
SHARED_JNI="$ROOT_DIR/termux-shared/src/main/jniLibs/arm64-v8a"
mkdir -p "$APP_JNI" "$EMU_JNI" "$SHARED_JNI"

echo "Building libtermux-bootstrap.so"
(cd "$ROOT_DIR/app/src/main/cpp" && run "$CLANG" --target="$TARGET" -shared -fPIC -O2 \
    -Wl,-z,max-page-size=16384 -o "$APP_JNI/libtermux-bootstrap.so" \
    termux-bootstrap.c termux-bootstrap-zip.S)

echo "Building libtermux.so"
run "$CLANG" --target="$TARGET" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 \
    -o "$EMU_JNI/libtermux.so" "$ROOT_DIR/terminal-emulator/src/main/jni/termux.c"

echo "Building liblocal-socket.so"
run "$CLANGXX" --target="$TARGET" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 \
    -o "$SHARED_JNI/liblocal-socket.so" "$ROOT_DIR/termux-shared/src/main/cpp/local-socket.cpp" "$LIBLOG"

# liblocal-socket links against the shared C++ runtime, which must ship in the APK.
CXX_SHARED="$(dirname "$CLANG")/../lib/libc++_shared.so"
if [ -f "$CXX_SHARED" ]; then
    cp "$CXX_SHARED" "$SHARED_JNI/libc++_shared.so"
else
    echo "WARNING: libc++_shared.so not found next to clang; it must be provided some other way." >&2
fi

echo "Done. Build with: TERMUXPLUS_PREBUILT_NATIVE=1 ./gradlew :app:assembleDebug"
