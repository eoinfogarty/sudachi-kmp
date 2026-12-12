# AGENTS.md

`sudachi-kmp` is a Kotlin Multiplatform library wrapping `sudachi.rs` (`v0.7.0`) for Android, JVM, iOS, and Web (`wasmJs`), published under `io.github.eoinfogarty`.

## Layout

- `rust/` — Rust crate (`sudachi-kmp`) with direct JNI exports (`jni` crate), C ABI (`sudachi_kmp.h`) for iOS cinterop, `wasm-bindgen` exports, and upstream patch (`rust/patches/sudachi-v0.7.0-wasm-android.patch`).
- `buildSrc/` — Gradle Kotlin build tasks for Rust/Android/iOS/WASM compilation and test dictionary fetching.
- `sudachi-kmp/` — Core KMP library (`ie.redstar.sudachi`), including `src/wasmJsMain/resources/ie/redstar/sudachi/worker.mjs`.
- `natives/` — Split JVM native JAR modules (`macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64`, `all`).
- `test-fixtures/` — Pinned `SudachiDict core` manifest and 30-case mode-B reference corpus for tests (never shipped in published artifacts).
- `scripts/verify-wasm-reference.mjs` — Node 30-case WASM parity check invoked via `./gradlew verifyWasmReference`.

## Validation

- Fetch dictionary & build host natives/WASM: `./gradlew fetchTestDictionary buildSudachiJvm buildSudachiAndroid buildSudachiIos buildSudachiWasm`
- Quality, parity tests & packaging: `./gradlew verifyWasmReference detekt apiCheck check verifyPackaging`
- Public API must never expose `kotlinx.serialization` types or global JS state (`apiCheck` enforces the public Kotlin ABI).
