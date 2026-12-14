# AGENTS.md

`sudachi-kmp` is a Kotlin Multiplatform library wrapping `sudachi.rs` (`v0.7.0`) for Android, JVM, iOS, and Web (`wasmJs`), published under `io.github.eoinfogarty`.

## Layout

- `rust/` — Rust crate (`sudachi-kmp`) with direct JNI exports (`jni` crate), C ABI (`sudachi_kmp.h`) for iOS cinterop, `wasm-bindgen` exports, and upstream patch (`rust/patches/sudachi-v0.7.0-wasm-android.patch`).
- `buildSrc/` — Gradle Kotlin build tasks for Rust/Android/iOS/WASM compilation. Makes the local plugin available to the examples.
- `sudachi-gradle-plugin/` — `io.github.eoinfogarty.sudachi` downloads, verifies and packages the pinned dictionary.
- `sudachi-kmp/` — Core KMP library (`ie.redstar.sudachi`), including `src/wasmJsMain/resources/ie/redstar/sudachi/worker.mjs`.
- `natives/` — Split JVM native JAR modules (`macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64`, `all`).
- `gradle/dictionary-manifest.json` — Pinned `SudachiDict core` manifest. The 30-case mode-B reference corpus lives in `sudachi-kmp/src/commonTest/resources/` for tests (never shipped in published artifacts).
- `example/` — JVM and browser demo. The production Web build in CI uses the staged Maven package.

## Validation

- Fetch dictionary & build host natives/WASM: `./gradlew fetchTestDictionary buildSudachiJvm buildSudachiAndroid buildSudachiIos buildSudachiWasm`
- Run the relevant `:sudachi-kmp:` test tasks from docs/development.md. Real-engine coverage lives in `jvmTest`, `androidDeviceTest`, `iosTest` and `wasmJsTest`, with shared assertions in `commonTest`.
- Quality and packaging checks: `./gradlew detekt apiCheck verifyPackaging` after building the intended targets.
- Public API must never expose `kotlinx.serialization` types or global JS state (`apiCheck` enforces the public Kotlin ABI).
