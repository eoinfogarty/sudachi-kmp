# sudachi-kmp

Kotlin Multiplatform Japanese morphological analyzer powered by [sudachi.rs](https://github.com/WorksApplications/sudachi.rs) (`v0.7.0`), with prebuilt native/WASM bindings for:

- **Android** (`minSdk = 24`): `arm64-v8a`, `x86_64`, `armeabi-v7a` (`jniLibs` bundled in AAR + ProGuard/R8 consumer rules)
- **JVM / Desktop** (JVM 17): `macos-arm64`, `macos-x64`, `linux-x64`, `linux-arm64`, `windows-x64` (split native artifacts or `sudachi-kmp-natives-all`)
- **iOS**: `iosArm64`, `iosSimulatorArm64` (static `.a` archives embedded inside cinterop klibs — zero manual Xcode linker flags)
- **Web (`wasmJs`)**: dedicated Web Worker + `wasm-bindgen` runtime (`sudachi_kmp_wasm.js`, `sudachi_kmp_wasm_bg.wasm`, `worker.mjs`) bundled as `wasmJsMain` resources

Apps supply the dictionary separately. The shared `open()` API uses SudachiDict core 20261015.

## Try it locally

Run the [Sudachi Playground and CLI examples](example/) locally.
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
// jvmMain only, for local development or multi-OS tests
runtimeOnly("io.github.eoinfogarty:sudachi-kmp-natives-all:0.1.0")

// Or target-specific artifacts for packaged desktop distributions:
// io.github.eoinfogarty:sudachi-kmp-natives-macos-arm64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-macos-x64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-linux-x64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-linux-arm64:0.1.0
// io.github.eoinfogarty:sudachi-kmp-natives-windows-x64:0.1.0
```

Android, iOS, and Web (`wasmJs`) artifacts are self-contained and require no additional native dependencies.

## Quickstart

### One API in `commonMain`

Package [SudachiDict core 20261015](#dictionary-acquisition) with your app.
The same Kotlin code works on Android, JVM, iOS and Web.

```kotlin
import ie.redstar.sudachi.SudachiAnalyzer

suspend fun example() {
    SudachiAnalyzer.open().use { analyzer ->
        val tokens = analyzer.analyze("国家公務員")
        println(tokens.map { it.surface }) // [国家, 公務員]
    }
}
```

`open()` suspends until the dictionary is ready, including Web Worker startup.
For interactive apps, open once, reuse the analyzer across requests and close it on disposal.
See the [shared Playground ViewModel](example/composeApp/src/commonMain/kotlin/ie/redstar/sudachi/playground/ui/AnalyzerViewModel.kt).

| Target | Default dictionary location |
| --- | --- |
| Android | `src/androidMain/resources/system.dic.gz` in a KMP module or `src/main/resources/system.dic.gz` in an Android app |
| JVM | `src/jvmMain/resources/system.dic.gz` or `src/main/resources/system.dic.gz` in a JVM app |
| iOS | Add uncompressed `system.dic` to the app target's Copy Bundle Resources phase in Xcode |
| Web | Serve `system.dic.gz` beside the page, e.g. via `src/wasmJsMain/resources/` |

The [Playground build](example/composeApp/build.gradle.kts) shares one generated gzip file
between Android, JVM and Web. Android and JVM stream it to disk for memory mapping.
iOS maps the bundle file directly. Web streams it into WASM in a dedicated worker.

The library derives the extracted file name and expected size from its [dictionary manifest](gradle/dictionary-manifest.json).
Android and JVM reuse the extracted dictionary. Web caches it in browser storage (OPFS)
when available and can restart its worker after an idle period. iOS reads directly
from the bundle. You do not need to configure caching or initialize the worker.

For a different dictionary, Android, JVM and iOS also support `fromPath` and `fromBytes`.
On Web, `fromUrl` loads a custom dictionary on first analysis.

## Dictionary Acquisition

Download a prebuilt dictionary from [SudachiDict](https://github.com/WorksApplications/SudachiDict) (`small`, `core`, or `full`). For example, to extract `system.dic` from the tested `SudachiDict core` `20261015` wheel and prepare its compressed copy:

```bash
curl -fsSLO https://github.com/WorksApplications/SudachiDict/releases/download/v20261015/sudachidict_core-20261015-py3-none-any.whl
unzip -p sudachidict_core-20261015-py3-none-any.whl sudachidict_core/resources/system.dic > system.dic

# Keep the original file for iOS and use the compressed copy on Android, JVM and Web.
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
The device test uses the shared loader to extract and cache the test APK dictionary.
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

## Releases and the Web Playground

Once the repository is public, select **GitHub Actions** under **Settings → Pages → Build and deployment → Source**.

1. Push a version tag such as `v0.1.0`. The [release workflow](.github/workflows/release.yml)
   runs [CI](.github/workflows/ci.yml) on that tag, packages the tested binaries,
   stages the signed artifacts on Maven Central and creates a draft GitHub release.
2. Release the deployment in the Central Portal and confirm the version is available.
3. Publish the GitHub draft. [Deploy Playground](.github/workflows/pages.yml) builds
   the tagged example against that version from Maven Central and deploys the
   [Web Playground](https://eoinfogarty.github.io/sudachi-kmp/).

To redeploy an existing release, run **Deploy Playground** with its version without the `v` prefix.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) for upstream `sudachi.rs` attribution. External Sudachi dictionaries (`SudachiDict`) are distributed separately under the Apache License 2.0.
