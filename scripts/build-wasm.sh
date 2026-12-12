#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"
PATCH_FILE="$RUST_DIR/patches/sudachi-v0.7.0-wasm-android.patch"
SRC_DIR="$ROOT_DIR/build/wasm-work/sudachi.rs"
FORK_REV="5de0410b6edfd428fc510cc9763440772e9619d5"
OUT_DIR="${1:-$ROOT_DIR/build/sudachi-wasm}"

command -v cargo >/dev/null || { echo "cargo is required to build Sudachi WASM" >&2; exit 2; }
command -v git >/dev/null || { echo "git is required to patch Sudachi.rs for WASM" >&2; exit 2; }
command -v wasm-bindgen >/dev/null || {
    echo "wasm-bindgen CLI is required (cargo install wasm-bindgen-cli)" >&2
    exit 2
}

if command -v rustup >/dev/null 2>&1; then
    rustup target add wasm32-unknown-unknown
fi

mkdir -p "$(dirname "$SRC_DIR")"
if [[ ! -d "$SRC_DIR/.git" ]]; then
    git clone --filter=blob:none https://github.com/WorksApplications/sudachi.rs.git "$SRC_DIR"
else
    git -C "$SRC_DIR" remote set-url origin https://github.com/WorksApplications/sudachi.rs.git
fi
git -C "$SRC_DIR" fetch --depth 1 origin "$FORK_REV"
git -C "$SRC_DIR" checkout --force --detach "$FORK_REV"
git -C "$SRC_DIR" reset --hard "$FORK_REV"
git -C "$SRC_DIR" apply "$PATCH_FILE"

BUILD_CRATE="$(mktemp -d "$ROOT_DIR/build/wasm-work/rust.XXXXXX")"
trap 'rm -rf "$BUILD_CRATE"' EXIT
cp "$RUST_DIR/Cargo.toml" "$RUST_DIR/Cargo.lock" "$BUILD_CRATE/"
cp -R "$RUST_DIR/src" "$RUST_DIR/resources" "$BUILD_CRATE/"

cargo build --manifest-path "$BUILD_CRATE/Cargo.toml" --target-dir "$RUST_DIR/target" \
    --target wasm32-unknown-unknown --release \
    --config "patch.\"https://github.com/WorksApplications/sudachi.rs.git\".sudachi.path=\"$SRC_DIR/sudachi\""
WASM="$RUST_DIR/target/wasm32-unknown-unknown/release/sudachi_kmp.wasm"
test -f "$WASM" || { echo "cargo did not produce $WASM" >&2; exit 1; }

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"
wasm-bindgen "$WASM" --target web --out-dir "$OUT_DIR" --out-name sudachi_kmp_wasm
echo "Sudachi WASM written to $OUT_DIR"
