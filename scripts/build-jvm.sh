#!/usr/bin/env bash
set -euo pipefail

# Build the native JVM JNI library for a target platform.
# Usage: scripts/build-jvm.sh [target] [dict_path] [out_dir]
#   target: macos-arm64 | macos-x64 | linux-x64 | linux-arm64 | windows-x64 (defaults to host)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"

OS="$(uname -s)"
ARCH="$(uname -m)"

detect_host_target() {
    case "$OS" in
        Darwin)
            if [[ "$ARCH" == "arm64" || "$ARCH" == "aarch64" ]]; then
                echo "macos-arm64"
            elif [[ "$ARCH" == "x86_64" || "$ARCH" == "amd64" ]]; then
                echo "macos-x64"
            else
                echo "unsupported macOS architecture: $ARCH" >&2
                exit 2
            fi
            ;;
        Linux)
            if [[ "$ARCH" == "x86_64" || "$ARCH" == "amd64" ]]; then
                echo "linux-x64"
            elif [[ "$ARCH" == "aarch64" || "$ARCH" == "arm64" ]]; then
                echo "linux-arm64"
            else
                echo "unsupported Linux architecture: $ARCH" >&2
                exit 2
            fi
            ;;
        MINGW*|MSYS*|CYGWIN*|Windows_NT)
            if [[ "$ARCH" == "x86_64" || "$ARCH" == "amd64" ]]; then
                echo "windows-x64"
            else
                echo "unsupported Windows architecture: $ARCH" >&2
                exit 2
            fi
            ;;
        *)
            echo "unsupported OS: $OS" >&2
            exit 2
            ;;
    esac
}

HOST_TARGET="$(detect_host_target)"
TARGET_PLATFORM="${1:-$HOST_TARGET}"
DICT_PATH="${2:-$ROOT_DIR/build/test-dictionary/system.dic}"
DICT_PATH="${DICT_PATH//\\//}"
OUT_DIR="${3:-$ROOT_DIR/build/native/jvm/$TARGET_PLATFORM}"
OUT_DIR="${OUT_DIR//\\//}"

case "$TARGET_PLATFORM" in
    macos-arm64)
        RUST_TARGET_TRIPLE="aarch64-apple-darwin"
        LIB_NAME="libsudachi_kmp.dylib"
        ;;
    macos-x64)
        RUST_TARGET_TRIPLE="x86_64-apple-darwin"
        LIB_NAME="libsudachi_kmp.dylib"
        ;;
    linux-x64)
        RUST_TARGET_TRIPLE="x86_64-unknown-linux-gnu"
        LIB_NAME="libsudachi_kmp.so"
        ;;
    linux-arm64)
        RUST_TARGET_TRIPLE="aarch64-unknown-linux-gnu"
        LIB_NAME="libsudachi_kmp.so"
        ;;
    windows-x64)
        RUST_TARGET_TRIPLE="x86_64-pc-windows-msvc"
        LIB_NAME="sudachi_kmp.dll"
        ;;
    *)
        echo "unsupported target platform: $TARGET_PLATFORM" >&2
        exit 2
        ;;
esac

command -v cargo >/dev/null || { echo "cargo is required" >&2; exit 2; }
if command -v rustup >/dev/null 2>&1; then
    rustup target add "$RUST_TARGET_TRIPLE"
fi

JDK_HOME="${JAVA_HOME:-}"
JDK_HOME="${JDK_HOME//\\//}"
if [[ -z "$JDK_HOME" || ! -f "$JDK_HOME/include/jni.h" ]]; then
    JDK_HOME=""
    if [[ "$OS" == "Darwin" ]]; then
        while IFS= read -r candidate; do
            candidate="${candidate//\\//}"
            if [[ -f "$candidate/include/jni.h" ]]; then
                JDK_HOME="$candidate"
                break
            fi
        done < <(find /Library/Java/JavaVirtualMachines /Users/"$USER"/Library/Java/JavaVirtualMachines \
            -path '*/Contents/Home' -type d 2>/dev/null | sort -r)
    elif [[ "$OS" == "Linux" ]]; then
        for candidate in /usr/lib/jvm/*; do
            candidate="${candidate//\\//}"
            if [[ -f "$candidate/include/jni.h" ]]; then
                JDK_HOME="$candidate"
                break
            fi
        done
    elif [[ "$TARGET_PLATFORM" == "windows-x64" ]]; then
        for candidate in /c/Program\ Files/Java/* /c/hostedtoolcache/windows/Java*/*; do
            candidate="${candidate//\\//}"
            if [[ -f "$candidate/include/jni.h" ]]; then
                JDK_HOME="$candidate"
                break
            fi
        done
    fi
fi
if [[ -z "$JDK_HOME" || ! -f "$JDK_HOME/include/jni.h" ]]; then
    echo "a JDK with JNI headers is required (set JAVA_HOME)" >&2
    exit 2
fi

write_sha256() {
    local file_path="$1"
    local sha_file="${file_path}.sha256"
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$file_path" | awk '{print $1}' > "$sha_file"
    elif command -v shasum >/dev/null 2>&1; then
        shasum -a 256 "$file_path" | awk '{print $1}' > "$sha_file"
    elif command -v openssl >/dev/null 2>&1; then
        openssl dgst -sha256 "$file_path" | awk '{print $NF}' > "$sha_file"
    else
        echo "No sha256 tool available" >&2
        exit 2
    fi
}

mkdir -p "$OUT_DIR"

if [[ "$TARGET_PLATFORM" == "macos-arm64" || "$TARGET_PLATFORM" == "macos-x64" ]]; then
    command -v clang >/dev/null || { echo "clang is required" >&2; exit 2; }
    CLANG_ARCH=$([[ "$TARGET_PLATFORM" == "macos-arm64" ]] && echo "arm64" || echo "x86_64")
    cargo build --manifest-path "$RUST_DIR/Cargo.toml" --locked --release --target "$RUST_TARGET_TRIPLE"
    RUST_TARGET="$RUST_DIR/target/$RUST_TARGET_TRIPLE/release"
    clang -arch "$CLANG_ARCH" -mmacosx-version-min=11.0 -fPIC \
        -I"$RUST_DIR" -I"$JDK_HOME/include" -I"$JDK_HOME/include/darwin" \
        -c "$RUST_DIR/jni_bridge.c" -o "$OUT_DIR/jni_bridge.o"
    clang -arch "$CLANG_ARCH" -mmacosx-version-min=11.0 -dynamiclib \
        -Wl,-install_name,@rpath/"$LIB_NAME" \
        -o "$OUT_DIR/$LIB_NAME" \
        "$OUT_DIR/jni_bridge.o" "$RUST_TARGET/libsudachi_kmp.a" \
        -ldl -lm -lz -lpthread
    rm -f "$OUT_DIR/jni_bridge.o"
    if [[ "$TARGET_PLATFORM" == "$HOST_TARGET" && -f "$DICT_PATH" ]]; then
        clang -arch "$CLANG_ARCH" -I"$RUST_DIR" "$RUST_DIR/desktop_smoke.c" "$OUT_DIR/$LIB_NAME" \
            -Wl,-rpath,"$OUT_DIR" -o "$OUT_DIR/sudachi-desktop-smoke"
        "$OUT_DIR/sudachi-desktop-smoke" "$DICT_PATH"
        rm -f "$OUT_DIR/sudachi-desktop-smoke"
    fi
elif [[ "$TARGET_PLATFORM" == "linux-x64" || "$TARGET_PLATFORM" == "linux-arm64" ]]; then
    if command -v clang >/dev/null 2>&1; then
        CC="clang"
    elif command -v gcc >/dev/null 2>&1; then
        CC="gcc"
    else
        echo "clang or gcc is required" >&2
        exit 2
    fi
    cargo build --manifest-path "$RUST_DIR/Cargo.toml" --locked --release --target "$RUST_TARGET_TRIPLE"
    RUST_TARGET="$RUST_DIR/target/$RUST_TARGET_TRIPLE/release"
    "$CC" -fPIC -I"$RUST_DIR" -I"$JDK_HOME/include" -I"$JDK_HOME/include/linux" \
        -c "$RUST_DIR/jni_bridge.c" -o "$OUT_DIR/jni_bridge.o"
    "$CC" -shared -fPIC -Wl,-soname,"$LIB_NAME" -o "$OUT_DIR/$LIB_NAME" \
        "$OUT_DIR/jni_bridge.o" "$RUST_TARGET/libsudachi_kmp.a" \
        -ldl -lm -lz -lpthread
    rm -f "$OUT_DIR/jni_bridge.o"
    if [[ "$TARGET_PLATFORM" == "$HOST_TARGET" && -f "$DICT_PATH" ]]; then
        "$CC" -I"$RUST_DIR" "$RUST_DIR/desktop_smoke.c" "$OUT_DIR/$LIB_NAME" \
            -Wl,-rpath,"$OUT_DIR" -o "$OUT_DIR/sudachi-desktop-smoke"
        "$OUT_DIR/sudachi-desktop-smoke" "$DICT_PATH"
        rm -f "$OUT_DIR/sudachi-desktop-smoke"
    fi
elif [[ "$TARGET_PLATFORM" == "windows-x64" ]]; then
    to_win_path() {
        if command -v cygpath >/dev/null 2>&1; then
            cygpath -m "$1"
        else
            echo "${1//\\//}"
        fi
    }

    CL_BIN="$(command -v cl.exe || command -v cl || true)"
    if [[ -z "$CL_BIN" ]]; then
        echo "MSVC cl.exe is required (run via ilammy/msvc-dev-cmd or Developer Command Prompt)" >&2
        exit 2
    fi

    MSVC_BIN_DIR="$(dirname "$CL_BIN")"
    export PATH="$MSVC_BIN_DIR:$PATH"

    MSVC_LINK="$MSVC_BIN_DIR/link.exe"
    if [[ ! -f "$MSVC_LINK" ]]; then
        MSVC_LINK="$(command -v link.exe || command -v link || true)"
    fi
    if [[ -z "$MSVC_LINK" || ! -f "$MSVC_LINK" ]]; then
        echo "MSVC link.exe is required" >&2
        exit 2
    fi

    WIN_MSVC_LINK="$(to_win_path "$MSVC_LINK")"
    export CARGO_TARGET_X86_64_PC_WINDOWS_MSVC_LINKER="$WIN_MSVC_LINK"

    cargo build --manifest-path "$RUST_DIR/Cargo.toml" --locked --release --target "$RUST_TARGET_TRIPLE"
    RUST_TARGET="$RUST_DIR/target/$RUST_TARGET_TRIPLE/release"

    WIN_JDK="$(to_win_path "$JDK_HOME")"
    WIN_OUT="$(to_win_path "$OUT_DIR")"
    WIN_RUST_DIR="$(to_win_path "$RUST_DIR")"
    WIN_RUST_TARGET="$(to_win_path "$RUST_TARGET")"
    WIN_DICT="$(to_win_path "$DICT_PATH")"

    STATIC_LIB="$WIN_RUST_TARGET/sudachi_kmp.lib"
    if [[ ! -f "$RUST_TARGET/sudachi_kmp.lib" && -f "$RUST_TARGET/libsudachi_kmp.a" ]]; then
        STATIC_LIB="$WIN_RUST_TARGET/libsudachi_kmp.a"
    fi

    export MSYS2_ARG_CONV_EXCL="*"
    export MSYS_NO_PATHCONV=1

    "$CL_BIN" -c -O2 -utf-8 -nologo \
        -I"$WIN_RUST_DIR" -I"$WIN_JDK/include" -I"$WIN_JDK/include/win32" \
        "$WIN_RUST_DIR/jni_bridge.c" -Fo"$WIN_OUT/jni_bridge.obj"

    "$MSVC_LINK" -DLL -nologo -OUT:"$WIN_OUT/$LIB_NAME" \
        "$WIN_OUT/jni_bridge.obj" "$STATIC_LIB" \
        ws2_32.lib userenv.lib bcrypt.lib ntdll.lib advapi32.lib synchronization.lib \
        -EXPORT:sudachi_engine_new \
        -EXPORT:sudachi_engine_from_path \
        -EXPORT:sudachi_engine_analyze \
        -EXPORT:sudachi_engine_analyze_mode \
        -EXPORT:sudachi_engine_free \
        -EXPORT:sudachi_buffer_free

    if [[ -f "$DICT_PATH" ]]; then
        "$CL_BIN" -nologo -utf-8 -I"$WIN_RUST_DIR" "$WIN_RUST_DIR/desktop_smoke.c" \
            "$WIN_OUT/sudachi_kmp.lib" \
            -Fo"$WIN_OUT/desktop_smoke.obj" \
            -Fe"$WIN_OUT/sudachi-desktop-smoke.exe"
        "$OUT_DIR/sudachi-desktop-smoke.exe" "$WIN_DICT"
        rm -f "$OUT_DIR/desktop_smoke.obj" "$OUT_DIR/sudachi-desktop-smoke.exe"
    fi
    rm -f "$OUT_DIR/jni_bridge.obj" "$OUT_DIR/sudachi_kmp.lib" "$OUT_DIR/sudachi_kmp.exp"
fi

write_sha256 "$OUT_DIR/$LIB_NAME"
echo "Built JVM Sudachi native binary: $OUT_DIR/$LIB_NAME"
