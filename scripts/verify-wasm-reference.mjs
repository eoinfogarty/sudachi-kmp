#!/usr/bin/env node

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const projectDir = path.resolve(scriptDir, "..");
const wasmDir = process.env.SUDACHI_WASM_DIR ?? path.join(projectDir, "build", "sudachi-wasm");
const dictionaryPath = process.argv[2] ?? process.env.SUDACHI_DICTIONARY ??
  path.join(projectDir, "build", "test-dictionary", "system.dic");

if (!fs.existsSync(dictionaryPath)) {
  console.error(`Dictionary not found: ${dictionaryPath}`);
  process.exit(2);
}

const { initSync, SudachiTokenizer } = await import(path.join(wasmDir, "sudachi_kmp_wasm.js"));
initSync({ module: fs.readFileSync(path.join(wasmDir, "sudachi_kmp_wasm_bg.wasm")) });

const reference = JSON.parse(
  fs.readFileSync(path.join(projectDir, "test-fixtures", "sudachi-corpus-reference.json"), "utf8"),
);
const tokenizer = new SudachiTokenizer(fs.readFileSync(dictionaryPath));

try {
  for (const [index, testCase] of reference.entries()) {
    const actual = JSON.parse(tokenizer.analyzeJson(testCase.text));
    const expectedJson = JSON.stringify(testCase.tokens);
    const actualJson = JSON.stringify(actual);
    if (actualJson !== expectedJson) {
      console.error(`case ${index + 1} mismatch: ${testCase.text}`);
      console.error(`expected: ${expectedJson}`);
      console.error(`actual:   ${actualJson}`);
      process.exitCode = 1;
      break;
    }

    for (const token of actual) {
      if (
        token.start < 0 ||
        token.endExclusive < token.start ||
        token.endExclusive > testCase.text.length
      ) {
        console.error(`case ${index + 1} has an out-of-bounds UTF-16 span`);
        process.exitCode = 1;
        break;
      }
      if (testCase.text.slice(token.start, token.endExclusive) !== token.surface) {
        console.error(`case ${index + 1} has an invalid UTF-16 span for ${token.surface}`);
        process.exitCode = 1;
        break;
      }
      if (token.partOfSpeech.length !== 6) {
        console.error(`case ${index + 1} has an invalid POS feature width`);
        process.exitCode = 1;
        break;
      }
    }
    if (process.exitCode) break;
  }
} finally {
  tokenizer.free();
}

if (!process.exitCode) {
  console.log(`Verified ${reference.length} mode-B reference cases via WASM.`);
}
