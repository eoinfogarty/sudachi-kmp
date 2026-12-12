# AGENTS.md

`sudachi-kmp` is a Kotlin Multiplatform library wrapping `sudachi.rs` (`v0.7.0`) for Android, JVM, iOS, and Web (`wasmJs`), published under `io.github.eoinfogarty`.

## Layout

- `rust/` — Rust C ABI & `wasm-bindgen` crate (`sudachi-kmp`), C header (`sudachi_kmp.h`), unified JNI shim (`jni_bridge.c`), and upstream patch (`rust/patches/sudachi-v0.7.0-wasm-android.patch`).
- `wasm/` — Instance-scoped browser/Worker ESM bridge (`bridge.mjs`, `worker.mjs`) and Node tests (`bridge.test.mjs`).
- `scripts/` — Native/WASM build scripts (`build-jvm.sh`, `build-android.sh`, `build-ios.sh`, `build-wasm.sh`), test dictionary fetcher (`fetch-test-dictionary.sh`), and WASM corpus parity verifier (`verify-wasm-reference.mjs`).
- `sudachi-kmp/` — Core KMP library (`ie.redstar.sudachi`).
- `natives/` — Split JVM native JAR modules (`macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64`, `all`).
- `test-fixtures/` — Pinned `SudachiDict core` manifest and 30-case mode-B reference corpus for tests (never shipped in published artifacts).

## Validation

- Rust / WASM / Native: run the relevant script in `scripts/` for your target.
- JS / WASM bridge: `node --test wasm/bridge.test.mjs` and `node scripts/verify-wasm-reference.mjs build/test-dictionary/system.dic`.
- Gradle quality & tests: `./gradlew detekt apiCheck check verifyPackaging`.
- Public API must never expose `kotlinx.serialization` types or global JS state (`apiCheck` enforces the public Kotlin ABI).
