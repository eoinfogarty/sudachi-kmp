#!/usr/bin/env bash
set -eu

cd "$1"
for file in index.html playground.js system.dic.gz *.wasm; do
  test -s "$file" || { echo "::error::Missing or empty $file"; exit 1; }
done
# Webpack assigns the worker chunk a numeric filename in production.
grep -q 'Sudachi dictionary fetch failed' ./*.js || { echo "::error::Missing Sudachi worker"; exit 1; }
