# sudachi-kmp

Kotlin Multiplatform Japanese morphological analyzer powered by [sudachi.rs](https://github.com/WorksApplications/sudachi.rs) (`v0.7.0`), with prebuilt native/WASM bindings for:

- **Android** (`minSdk = 24`): `arm64-v8a`, `x86_64`, `armeabi-v7a` (`jniLibs` bundled in AAR + ProGuard/R8 consumer rules)
- **JVM / Desktop** (JVM 17): `macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64` (split native artifacts or `sudachi-kmp-natives-all`)
- **iOS**: `iosArm64`, `iosSimulatorArm64` (static `.a` archives embedded inside cinterop klibs — zero manual Xcode linker flags)
- **Web (`wasmJs`)**: dedicated Web Worker + `wasm-bindgen` runtime (`sudachi_kmp_wasm.js`, `sudachi_kmp_wasm_bg.wasm`, `worker.mjs`) bundled as `wasmJsMain` resources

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

## API Highlights

- **`Morpheme`**: `surface`, `dictionaryForm`, `reading`, `normalizedForm`, `partOfSpeech`, UTF-16 `start` / `endExclusive` offsets, and `isOov`.
- **`SplitMode`**: `A`, `B` (default), `C`.
- **`SudachiMetadata`**: Exposes bundled `sudachi.rs` `ENGINE_VERSION` (`0.7.0`), `ENGINE_REVISION`, and `OFFSET_CONVENTION` (`UTF-16 code-unit offsets`).
- **`SudachiException`**: Raised when the engine, native binary, dictionary, or Web Worker cannot load, fails analysis, or has already been closed.
- **Concurrency & Lifecycle**:
  - `analyze()` runs on the caller's coroutine context (wrap in `withContext(Dispatchers.Default)` as needed).
  - JVM & Android guard native handles with a `ReentrantReadWriteLock` (parallel `analyze()` under read lock, exclusive `close()` under write lock).
  - iOS guards native calls and disposal with `NSLock`.
  - Web isolates each `SudachiAnalyzer` to its own Worker instance managed directly from Kotlin (`wasmJsMain`).

## Building & Testing Locally

Prerequisites: JDK 17+, Rust (`cargo`, `rustup`), `wasm-bindgen-cli` (`0.2.128`), Node.js 20+, Android NDK (for Android `.so` builds), and Xcode (on macOS for iOS builds).

```bash
# 1. Fetch pinned SudachiDict core for local parity tests (never packaged in artifacts)
./gradlew fetchTestDictionary

# 2. Build native / WASM binaries for your host
./gradlew buildSudachiJvm buildSudachiAndroid buildSudachiIos buildSudachiWasm

# 3. Run 30-case WASM corpus parity, Detekt, apiCheck, KMP tests, and packaging checks
./gradlew verifyWasmReference detekt apiCheck check verifyPackaging
```

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) for upstream `sudachi.rs` attribution. External Sudachi dictionaries (`SudachiDict`) are distributed separately under the Apache License 2.0.
