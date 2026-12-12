#!/usr/bin/env bash
set -euo pipefail

# Fetch and verify the pinned SudachiDict wheel for local/CI corpus parity tests.
# The dictionary is an external test input and is never bundled in published artifacts.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MANIFEST="$ROOT_DIR/test-fixtures/dictionary-manifest.json"
OUTPUT_PATH="${1:-$ROOT_DIR/build/test-dictionary/system.dic}"
OUTPUT_PATH="${OUTPUT_PATH//\\//}"

command -v curl >/dev/null || { echo "curl is required" >&2; exit 2; }

to_native_path() {
    if command -v cygpath >/dev/null 2>&1; then
        cygpath -m "$1"
    else
        echo "$1"
    fi
}

is_python_working() {
    "$1" -c "import sys" >/dev/null 2>&1
}

PYTHON=""
if command -v python3 >/dev/null 2>&1 && is_python_working python3; then
    PYTHON="python3"
elif command -v python >/dev/null 2>&1 && is_python_working python; then
    PYTHON="python"
fi

if ! command -v unzip >/dev/null 2>&1 && [[ -z "$PYTHON" ]]; then
    echo "unzip or python is required" >&2
    exit 2
fi

get_manifest_val() {
    local key="$1"
    grep -o "\"$key\": *\"[^\"]*\"" "$MANIFEST" 2>/dev/null | cut -d'"' -f4 || \
    grep -o "\"$key\": *[0-9]*" "$MANIFEST" 2>/dev/null | grep -o '[0-9]*' || echo ""
}

verify_file() {
    local file_path="$1"
    local expected_hash="$2"
    local expected_size="$3"

    if [[ ! -f "$file_path" ]]; then
        return 1
    fi

    if [[ -n "$PYTHON" ]]; then
        "$PYTHON" - "$(to_native_path "$file_path")" "$expected_hash" "$expected_size" <<'PY'
import hashlib
import os
import sys

path, expected_hash, expected_size = sys.argv[1:]
actual_size = os.path.getsize(path)
with open(path, "rb") as dictionary_file:
    actual_hash = hashlib.sha256(dictionary_file.read()).hexdigest()
if actual_size != int(expected_size):
    raise SystemExit(f"size mismatch: {actual_size} != {expected_size}")
if actual_hash != expected_hash:
    raise SystemExit(f"SHA-256 mismatch: {actual_hash} != {expected_hash}")
PY
    else
        local actual_size
        if command -v wc >/dev/null 2>&1; then
            actual_size=$(wc -c < "$file_path" | tr -d ' \r\n')
        elif command -v stat >/dev/null 2>&1; then
            actual_size=$(stat -c %s "$file_path" 2>/dev/null || stat -f %z "$file_path" 2>/dev/null)
        else
            echo "Cannot determine file size for $file_path" >&2
            return 1
        fi

        if [[ "$actual_size" -ne "$expected_size" ]]; then
            echo "size mismatch for $file_path: $actual_size != $expected_size" >&2
            return 1
        fi

        local actual_hash=""
        if command -v sha256sum >/dev/null 2>&1; then
            actual_hash=$(sha256sum "$file_path" | awk '{print $1}')
        elif command -v shasum >/dev/null 2>&1; then
            actual_hash=$(shasum -a 256 "$file_path" | awk '{print $1}')
        elif command -v openssl >/dev/null 2>&1; then
            actual_hash=$(openssl dgst -sha256 "$file_path" | awk '{print $NF}')
        else
            echo "No sha256 tool available" >&2
            return 1
        fi

        if [[ "$actual_hash" != "$expected_hash" ]]; then
            echo "SHA-256 mismatch for $file_path: $actual_hash != $expected_hash" >&2
            return 1
        fi
    fi
}

if [[ -n "$PYTHON" ]]; then
    read -r URL SHA256 COMPRESSED_BYTES RAW_SHA256 RAW_BYTES < <("$PYTHON" - "$(to_native_path "$MANIFEST")" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as manifest_file:
    dictionary = json.load(manifest_file)["dictionary"]
print(
    dictionary["url"],
    dictionary["sha256"],
    dictionary["compressedBytes"],
    dictionary["rawSha256"],
    dictionary["rawBytes"],
)
PY
    )
else
    URL="$(get_manifest_val url)"
    SHA256="$(get_manifest_val sha256)"
    COMPRESSED_BYTES="$(get_manifest_val compressedBytes)"
    RAW_SHA256="$(get_manifest_val rawSha256)"
    RAW_BYTES="$(get_manifest_val rawBytes)"
fi

OUTPUT_DIR="$(dirname "$OUTPUT_PATH")"
mkdir -p "$OUTPUT_DIR"
if [[ -f "$OUTPUT_PATH" ]]; then
    if verify_file "$OUTPUT_PATH" "$RAW_SHA256" "$RAW_BYTES"; then
        echo "Sudachi test dictionary already present: $OUTPUT_PATH"
        exit 0
    fi
    echo "Existing dictionary failed verification; replacing it" >&2
fi

WHEEL_PATH="$OUTPUT_DIR/.sudachi-dict.whl.partial"
DICT_PATH="$OUTPUT_PATH.partial"
trap 'rm -f "$WHEEL_PATH" "$DICT_PATH"' EXIT
curl --fail --location --retry 2 --connect-timeout 15 --output "$WHEEL_PATH" "$URL"
if ! verify_file "$WHEEL_PATH" "$SHA256" "$COMPRESSED_BYTES"; then
    echo "Downloaded dictionary wheel failed verification" >&2
    exit 1
fi

if command -v unzip >/dev/null 2>&1; then
    unzip -p "$WHEEL_PATH" 'sudachidict_core/resources/system.dic' > "$DICT_PATH"
else
    "$PYTHON" - "$(to_native_path "$WHEEL_PATH")" "$(to_native_path "$DICT_PATH")" <<'PY'
import shutil
import sys
import zipfile

wheel_path, dict_path = sys.argv[1:]
with zipfile.ZipFile(wheel_path) as archive:
    with archive.open("sudachidict_core/resources/system.dic") as src, open(dict_path, "wb") as dst:
        shutil.copyfileobj(src, dst)
PY
fi
test -s "$DICT_PATH" || { echo "wheel did not contain system.dic" >&2; exit 1; }
if ! verify_file "$DICT_PATH" "$RAW_SHA256" "$RAW_BYTES"; then
    echo "Extracted raw dictionary failed verification" >&2
    exit 1
fi

mv "$DICT_PATH" "$OUTPUT_PATH"
trap - EXIT
echo "Sudachi test dictionary extracted and verified: $OUTPUT_PATH"
