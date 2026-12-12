#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"
REQUESTED="${1:-all}"
OUT_BASE="${2:-$ROOT_DIR/build/native/ios}"

if [[ "$(uname -s)" != "Darwin" ]]; then
    echo "iOS Sudachi libraries require macOS and Xcode" >&2
    exit 2
fi
command -v cargo >/dev/null || { echo "cargo is required" >&2; exit 2; }
command -v rustup >/dev/null || { echo "rustup is required" >&2; exit 2; }

build_target() {
    local name="$1"
    local triple="$2"
    local sdk="$3"
    local minimum="$4"
    rustup target add "$triple"
    cargo build --manifest-path "$RUST_DIR/Cargo.toml" --locked --release --target "$triple"
    local source="$RUST_DIR/target/$triple/release/libsudachi_kmp.a"
    local output="$OUT_BASE/$name"
    mkdir -p "$output"
    cp "$source" "$output/libsudachi_kmp.a"

    # Link a real C caller to verify exported ABI and Apple dependencies.
    xcrun --sdk "$sdk" clang -arch arm64 "$minimum" \
        -I"$RUST_DIR" "$RUST_DIR/ios_smoke.c" \
        "$output/libsudachi_kmp.a" -framework Foundation \
        -o "$output/sudachi-link-smoke"
    rm -f "$output/sudachi-link-smoke"
    echo "Built iOS Sudachi archive: $output/libsudachi_kmp.a"
}

case "$REQUESTED" in
    ios-arm64) build_target ios-arm64 aarch64-apple-ios iphoneos -miphoneos-version-min=16.0 ;;
    ios-simulator-arm64) build_target ios-simulator-arm64 aarch64-apple-ios-sim iphonesimulator -mios-simulator-version-min=16.0 ;;
    all)
        build_target ios-arm64 aarch64-apple-ios iphoneos -miphoneos-version-min=16.0
        build_target ios-simulator-arm64 aarch64-apple-ios-sim iphonesimulator -mios-simulator-version-min=16.0
        ;;
    *)
        echo "usage: $0 [ios-arm64|ios-simulator-arm64|all] [out_base]" >&2
        exit 2
        ;;
esac
