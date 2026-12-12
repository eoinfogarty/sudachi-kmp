# sudachi-kmp

Kotlin Multiplatform Japanese morphological analyzer powered by [sudachi.rs](https://github.com/WorksApplications/sudachi.rs) (`v0.7.0`), with prebuilt native/WASM bindings for:

- **Android** (`minSdk = 24`): `arm64-v8a`, `x86_64`, `armeabi-v7a` (`jniLibs` bundled in AAR + ProGuard/R8 consumer rules)
- **JVM / Desktop** (JVM 17): `macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64` (split native artifacts or `sudachi-kmp-natives-all`)
- **iOS**: `iosArm64`, `iosSimulatorArm64` (static `.a` archives embedded inside cinterop klibs — zero manual Xcode linker flags)
- **Web (`wasmJs`)**: dedicated Web Worker + `wasm-bindgen` runtime (`sudachi_kmp_wasm.js`, `sudachi_kmp_wasm_bg.wasm`, `bridge.mjs`, `worker.mjs`) bundled as `wasmJsMain` resources

Dictionaries remain external to the library so host applications control dictionary flavor (`small` / `core` / `full`), delivery, caching, and updates independently.

## Installation

### Core KMP Dependency

```kotlin
// commonMain
implementation("io.github.eoinfogarty:sudachi-kmp:0.1.0")
```

### JVM / Desktop Native Binaries

The JVM artifact ships the Kotlin API and JNI loader without embedding native binaries. Add the native artifact(s) matching your target platform (or `sudachi-kmp-natives-all` during local development and tests):

```kotlin
// Local dev / multi-OS tests
implementation("io.github.eoinfogarty:sudachi-kmp-natives-all:0.1.0")

// Or target-specific artifacts for packaged desktop distributions:
// io.github.eoinfogarty:sudachi-kmp-natives-macos-arm64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-macos-x64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-linux-x64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-linux-arm64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-windows-x64:0.1.0
```

Android, iOS, and Web (`wasmJs`) artifacts are self-contained and require no additional native dependencies.

## Quickstart

### Android, JVM & iOS

```kotlin
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer

// Load from a filesystem path (memory-mapped via mmap on native/JVM):
SudachiAnalyzer.fromPath("/path/to/system.dic").use { analyzer ->
    val morphemes = analyzer.analyze("今日は学校に行きます。", SplitMode.B)
    morphemes.forEach { token ->
        println("${token.surface} [${token.start}..${token.endExclusive}] (${token.reading})")
    }
}

// Or load from an in-memory dictionary ByteArray:
val analyzer = SudachiAnalyzer.fromBytes(dictionaryBytes)
```

### Web (`wasmJs`)

```kotlin
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiWebConfig

// Lazy initialization: allocates 0 MiB until warmUp() or the first analyze() call.
val analyzer = SudachiAnalyzer.fromUrl(
    dictionaryUrl = "./system.dic.gz",
    config = SudachiWebConfig(
        expectedDictionaryBytes = 202_236_003L,
        opfsCacheName = "sudachi-system-core-20261015.dic",
        idleTimeoutMs = 60_000L,
    ),
)

analyzer.warmUp()
val morphemes = analyzer.analyze("寿司を食べました。", SplitMode.B)
analyzer.close()
```

You can also initialize a browser analyzer from an in-memory `ByteArray` via `SudachiAnalyzer.fromBytes(bytes, config)` (chunked transfer into the dedicated Web Worker).

## API Highlights

- **`Morpheme`**: `surface`, `dictionaryForm`, `reading`, `normalizedForm`, `partOfSpeech`, UTF-16 `start` / `endExclusive` offsets, and `isOov`.
- **`SplitMode`**: `A`, `B` (default), `C`.
- **`SudachiMetadata`**: Exposes bundled `sudachi.rs` `ENGINE_VERSION` (`0.7.0`), `ENGINE_REVISION`, and `OFFSET_CONVENTION` (`UTF-16 code-unit offsets`).
- **Concurrency & Lifecycle**:
  - `analyze()` runs on the caller's coroutine context (wrap in `withContext(Dispatchers.Default)` as needed).
  - JVM & Android guard native handles with a `ReentrantReadWriteLock` (parallel `analyze()` under read lock, exclusive `close()` under write lock).
  - iOS guards native calls and disposal with `NSLock`.
  - Web isolates each `SudachiAnalyzer` to its own Worker instance with no global singleton.
  - Calls after `close()` throw `SudachiUnavailableException`.

## Building & Testing Locally

Prerequisites: JDK 17+, Rust (`cargo`, `rustup`), `wasm-bindgen-cli`, Node.js 20+, Android NDK (for Android `.so` builds), and Xcode (on macOS for iOS builds).

```bash
# 1. Fetch pinned SudachiDict core for local parity tests (never packaged in artifacts)
./scripts/fetch-test-dictionary.sh

# 2. Build native / WASM binaries for your host
./scripts/build-jvm.sh macos-arm64
./scripts/build-android.sh
./scripts/build-ios.sh all
./scripts/build-wasm.sh

# 3. Run Node bridge tests, 30-case WASM corpus parity, Detekt, apiCheck, and KMP tests
node --test wasm/bridge.test.mjs
node scripts/verify-wasm-reference.mjs build/test-dictionary/system.dic
./gradlew detekt apiCheck check verifyPackaging
```

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) for upstream `sudachi.rs` attribution. External Sudachi dictionaries (`SudachiDict`) are distributed separately under the Apache License 2.0.
