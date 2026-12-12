#!/usr/bin/env bash
set -euo pipefail

# Build Android JNI shared libraries for arm64-v8a, x86_64, and armeabi-v7a (API 24).
# Upstream sudachi.rs v0.7.0 omits Android from its no-DSO plugin cfg, so apply
# rust/patches/sudachi-v0.7.0-wasm-android.patch in an isolated build checkout.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"
PATCH_FILE="$RUST_DIR/patches/sudachi-v0.7.0-wasm-android.patch"
WORK_DIR="$ROOT_DIR/build/android-work"
FORK_DIR="$WORK_DIR/sudachi.rs"
FORK_REV="5de0410b6edfd428fc510cc9763440772e9619d5"
OUT_DIR="${1:-$ROOT_DIR/build/native/android}"
OUT_DIR="${OUT_DIR//\\//}"

NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_NDK_HOME:-}}"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$SDK_ROOT" ]]; then
    for candidate in \
        "$HOME/Library/Android/sdk" \
        "$HOME/Android/Sdk" \
        "/opt/android-sdk" \
        "/usr/local/lib/android/sdk"; do
        if [[ -d "$candidate" ]]; then
            SDK_ROOT="$candidate"
            break
        fi
    done
fi
if [[ -z "$SDK_ROOT" ]]; then
    ADB_PATH="$(command -v adb || true)"
    if [[ -n "$ADB_PATH" ]]; then
        SDK_ROOT="$(cd "$(dirname "$ADB_PATH")/.." && pwd)"
    fi
fi
if [[ -z "$NDK_ROOT" && -n "$SDK_ROOT" && -d "$SDK_ROOT/ndk" ]]; then
    NDK_ROOT="$(find "$SDK_ROOT/ndk" -mindepth 1 -maxdepth 1 -type d | sort | tail -n 1)"
fi
if [[ -z "$NDK_ROOT" || ! -d "$NDK_ROOT" ]]; then
    echo "Android NDK not found (set ANDROID_NDK_ROOT or install NDK under ANDROID_SDK_ROOT)" >&2
    exit 2
fi

case "$(uname -s):$(uname -m)" in
    Darwin:arm64) PREBUILT_CANDIDATES=(darwin-arm64 darwin-x86_64) ;;
    Darwin:*) PREBUILT_CANDIDATES=(darwin-x86_64 darwin-arm64) ;;
    Linux:x86_64) PREBUILT_CANDIDATES=(linux-x86_64) ;;
    Linux:aarch64|Linux:arm64) PREBUILT_CANDIDATES=(linux-aarch64 linux-x86_64) ;;
    *) PREBUILT_CANDIDATES=() ;;
esac

TOOLCHAIN=""
for candidate in "${PREBUILT_CANDIDATES[@]}"; do
    if [[ -d "$NDK_ROOT/toolchains/llvm/prebuilt/$candidate" ]]; then
        TOOLCHAIN="$NDK_ROOT/toolchains/llvm/prebuilt/$candidate/bin"
        break
    fi
done
if [[ -z "$TOOLCHAIN" ]]; then
    echo "No LLVM prebuilt toolchain found under $NDK_ROOT" >&2
    exit 2
fi
TOOLCHAIN_ROOT="${TOOLCHAIN%/bin}"

command -v cargo >/dev/null || { echo "cargo is required" >&2; exit 2; }
command -v git >/dev/null || { echo "git is required" >&2; exit 2; }
test -x "$TOOLCHAIN/llvm-ar" || {
    echo "Android NDK llvm-ar not found under $NDK_ROOT" >&2
    exit 2
}

if command -v rustup >/dev/null 2>&1; then
    rustup target add aarch64-linux-android x86_64-linux-android armv7-linux-androideabi
fi

mkdir -p "$WORK_DIR" "$OUT_DIR"
if [[ ! -d "$FORK_DIR/.git" ]]; then
    git clone --filter=blob:none https://github.com/WorksApplications/sudachi.rs.git "$FORK_DIR"
else
    git -C "$FORK_DIR" remote set-url origin https://github.com/WorksApplications/sudachi.rs.git
fi
git -C "$FORK_DIR" fetch --depth 1 origin "$FORK_REV"
git -C "$FORK_DIR" checkout --force --detach "$FORK_REV"
git -C "$FORK_DIR" reset --hard "$FORK_REV"
git -C "$FORK_DIR" apply "$PATCH_FILE"

BUILD_CRATE="$(mktemp -d "$WORK_DIR/rust.XXXXXX")"
trap 'rm -rf "$BUILD_CRATE"' EXIT
cp "$RUST_DIR/Cargo.toml" "$RUST_DIR/Cargo.lock" "$BUILD_CRATE/"
cp -R "$RUST_DIR/src" "$RUST_DIR/resources" "$BUILD_CRATE/"

build_abi() {
    local abi="$1"
    local target="$2"
    local clang_name="$3"
    local linker_var="$4"
    local cc_var="$5"
    local ar_var="$6"

    env \
        "$linker_var=$TOOLCHAIN/$clang_name" \
        "$cc_var=$TOOLCHAIN/$clang_name" \
        "$ar_var=$TOOLCHAIN/llvm-ar" \
        cargo build --manifest-path "$BUILD_CRATE/Cargo.toml" --target-dir "$RUST_DIR/target" \
        --release --target "$target" \
        --config "patch.\"https://github.com/WorksApplications/sudachi.rs.git\".sudachi.path=\"$FORK_DIR/sudachi\""

    local target_root="$RUST_DIR/target/$target/release"
    local jni_object="$WORK_DIR/jni_bridge-$abi.o"
    local abi_out="$OUT_DIR/$abi"
    mkdir -p "$abi_out"

    "$TOOLCHAIN/$clang_name" -fPIC -Wno-nullability-completeness \
        -I"$RUST_DIR" -I"$TOOLCHAIN_ROOT/sysroot/usr/include" \
        -c "$RUST_DIR/jni_bridge.c" -o "$jni_object"
    "$TOOLCHAIN/$clang_name" -shared -fPIC \
        -Wl,-soname,libsudachi_kmp.so \
        -Wl,-z,max-page-size=16384 \
        -o "$abi_out/libsudachi_kmp.so" \
        "$jni_object" "$target_root/libsudachi_kmp.a" -ldl -llog -lm -lz
    rm -f "$jni_object"
}

build_abi arm64-v8a aarch64-linux-android aarch64-linux-android24-clang \
    CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER CC_aarch64_linux_android AR_aarch64_linux_android
build_abi x86_64 x86_64-linux-android x86_64-linux-android24-clang \
    CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER CC_x86_64_linux_android AR_x86_64_linux_android
build_abi armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi24-clang \
    CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER CC_armv7_linux_androideabi AR_armv7_linux_androideabi

echo "Android Sudachi libraries built under $OUT_DIR/{arm64-v8a,x86_64,armeabi-v7a}"
