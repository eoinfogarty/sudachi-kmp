# sudachi-kmp

Kotlin Multiplatform Japanese morphological analyzer powered by [sudachi.rs](https://github.com/WorksApplications/sudachi.rs) (`v0.7.0`), with prebuilt native/WASM bindings for:

- **Android** (`minSdk = 24`): `arm64-v8a`, `x86_64`, `armeabi-v7a` (`jniLibs` bundled in AAR + ProGuard/R8 consumer rules)
- **JVM / Desktop** (JVM 17): `macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64` (split native artifacts or `sudachi-kmp-natives-all`)
- **iOS**: `iosArm64`, `iosSimulatorArm64` (static `.a` archives embedded inside cinterop klibs — zero manual Xcode linker flags)
- **Web (`wasmJs`)**: dedicated Web Worker + `wasm-bindgen` runtime (`sudachi_kmp_wasm.js`, `sudachi_kmp_wasm_bg.wasm`, `worker.mjs`) bundled as `wasmJsMain` resources

Dictionaries remain external to the library so host applications control dictionary flavor (`small` / `core` / `full`), delivery, caching, and updates independently.

## Try it locally

Try the live Web Playground at https://eoinfogarty.github.io/sudachi-kmp/ or run the [Sudachi Playground and CLI examples](example/) locally.
Use JDK 21, Rust with Cargo and rustup, and an Android SDK installation for Gradle.
The first run builds the host engine and downloads the pinned core dictionary
(about 73 MiB compressed, 193 MiB extracted). Gradle verifies its checksums.
Only the example and test builds include dictionary data.

- **CLI**:

```sh
./gradlew :example:cli:run --args="国家公務員"
```

```text
A  国家  |  公務  |  員
B  国家  |  公務員
C  国家公務員
```

- **Desktop Playground** (Compose Multiplatform on JVM):

```sh
./gradlew :example:composeApp:run
```

- **Web Playground** (`wasmJs`, requires `wasm-bindgen-cli` 0.2.128):

```sh
./gradlew :example:composeApp:wasmJsBrowserDevelopmentRun
```

- **Android Playground**:

```sh
./gradlew :example:androidApp:installDebug
```

- **iOS Playground**: open `example/iosApp/iosApp.xcodeproj` in Xcode and run on an Apple Silicon Simulator or iOS device.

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
import ie.redstar.sudachi.fromBytes
import ie.redstar.sudachi.fromPath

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
import ie.redstar.sudachi.fromUrl

// Lazy initialization: defers Web Worker startup and dictionary fetch/loading
// until warmUp() or the first analyze() call.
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

## Dictionary Acquisition

Download a prebuilt dictionary from [SudachiDict](https://github.com/WorksApplications/SudachiDict) (`small`, `core`, or `full`). For example, to extract `system.dic` from the tested `SudachiDict core` `20261015` wheel and optionally gzip it for Web hosting:

```bash
curl -fsSLO https://github.com/WorksApplications/SudachiDict/releases/download/v20261015/sudachidict_core-20261015-py3-none-any.whl
unzip -p sudachidict_core-20261015-py3-none-any.whl sudachidict_core/resources/system.dic > system.dic

# Optional: compress for Web (`fromUrl("./system.dic.gz")`, decompressed via DecompressionStream)
gzip -k -9 system.dic
```

Serve `.dic.gz` as raw bytes (`Content-Type: application/octet-stream` without `Content-Encoding: gzip`) so the worker's `DecompressionStream("gzip")` can stream-decompress it into OPFS/WASM memory.

## Tested Engine & Dictionary Versions

- **Engine**: `sudachi.rs` `0.7.0` (`5de0410b6edfd428fc510cc9763440772e9619d5`, with the auditable WASM and Android no-DSO patch in `rust/patches/sudachi-v0.7.0-wasm-android.patch`)
- **Dictionary**: `SudachiDict core` `20261015` (revision `830bf9e1313f6f75235ba87ee041e144dbcad8c1`, `202,236,003` raw bytes, SHA-256 `e815659f6ad6f6118725103d47d317d660276ff3a15f668f8fc123ec3c4e6646`)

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

## Building and testing

Run only the targets you need. Gradle builds the matching Rust binaries and
prepares the dictionary automatically. Install Android SDK 36 and set `ANDROID_HOME`
or `sdk.dir` in `local.properties`. Use the Android NDK for device builds, Xcode
for iOS, and Chrome plus `wasm-bindgen-cli` 0.2.128 for browser tests.

| Check | Command |
| --- | --- |
| JVM JNI, dictionary paths and bytes | `./gradlew :sudachi-kmp:jvmTest` |
| Android host contracts | `./gradlew :sudachi-kmp:testAndroidHostTest` |
| Android JNI on a connected device or emulator | `./gradlew :sudachi-kmp:connectedAndroidDeviceTest` |
| iOS Simulator on Apple silicon | `./gradlew :sudachi-kmp:iosSimulatorArm64Test` |
| Browser worker, gzip, WASM and lifecycle | `./gradlew :sudachi-kmp:wasmJsBrowserTest` |
| Static analysis and public API | `./gradlew detekt apiCheck` |

JVM, Android device, iOS Simulator and browser tests share the same
[30-case corpus](sudachi-kmp/src/commonTest/resources/sudachi-corpus-reference.json).
They check token fields, UTF-16 offsets, split modes and closed analyzers.
The device test unpacks the dictionary from its test APK into temporary storage.
No manual file transfer is needed.

To inspect the AAR, WASM KLIB and available desktop JARs, build them first.

```sh
./gradlew buildSudachiJvm buildSudachiAndroid buildSudachiWasm
./gradlew verifyPackaging
```

CI also bundles the example against the locally staged Maven package.
Run these commands separately so Gradle resolves the published metadata.

```sh
./gradlew :sudachi-kmp:publishKotlinMultiplatformPublicationToSmokeRepoRepository \
  :sudachi-kmp:publishWasmJsPublicationToSmokeRepoRepository
./gradlew -Psudachi.testPublished :example:composeApp:wasmJsBrowserDistribution
```

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) for upstream `sudachi.rs` attribution. External Sudachi dictionaries (`SudachiDict`) are distributed separately under the Apache License 2.0.
