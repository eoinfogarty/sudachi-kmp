# Developing sudachi-kmp

The [CLI](../example/cli/src/main/kotlin/ie/redstar/sudachi/cli/Main.kt) and
Playground use the library and [dictionary plugin](../sudachi-gradle-plugin)
from your checkout. You can try changes without publishing anything.

With JDK 21 and [Rust](https://rustup.rs/) installed, run the CLI from the project root.

```sh
./gradlew :example:cli:run --args="国家公務員"
```

Gradle builds the Rust library and downloads the dictionary (about 73 MiB)
on the first run. Each line shows a different split mode.

```text
A  国家  |  公務  |  員
B  国家  |  公務員
C  国家公務員
```

## Run the Playground

Open the project root in Android Studio, sync Gradle, and pick a platform.
In the Playground, enter `ご飯を食べました。` and select `食べ` to see its
dictionary form, `食べる`.

| Platform | How to run |
| --- | --- |
| Desktop | `./gradlew :example:composeApp:run` |
| Android | Run `androidApp` in Android Studio or install it with `./gradlew :example:androidApp:installDebug`. |
| iOS | Open [iosApp.xcodeproj](../example/iosApp/iosApp.xcodeproj) in Xcode and run on a device or Apple silicon simulator. |
| Web | `./gradlew :example:composeApp:wasmJsBrowserDevelopmentRun` |

**Android** needs SDK 36 for the library, SDK 37.1 for the Playground, and the
NDK. Install them in SDK Manager. If your SDK is in a custom location, set
`ANDROID_HOME` so both Gradle and the Rust build can find it.

**Web** needs `wasm-bindgen`. Install it once with Cargo, which comes with Rust.

```sh
cargo install --locked wasm-bindgen-cli --version 0.2.128 --bin wasm-bindgen
```

## Follow a call to `analyze()`

The [Playground ViewModel](../example/composeApp/src/commonMain/kotlin/ie/redstar/sudachi/playground/ui/AnalyzerViewModel.kt)
calls [SudachiAnalyzer](../sudachi-kmp/src/commonMain/kotlin/ie/redstar/sudachi/SudachiAnalyzer.kt)
in `commonMain`. Each platform has its own way to reach Rust.

- Android and JVM share a [JNI implementation](../sudachi-kmp/src/jvmAndAndroidMain/kotlin/ie/redstar/sudachi/internal/JniSudachiAnalyzer.kt).
- iOS calls [C functions](../rust/sudachi_kmp.h) through Kotlin/Native.
- The browser runs WebAssembly in a [Web Worker](../sudachi-kmp/src/wasmJsMain/resources/ie/redstar/sudachi/worker.mjs).

All three paths lead to `analyze_json_impl` in [lib.rs](../rust/src/lib.rs).
It splits the text and converts character positions to Kotlin string indices.
Back in `commonMain`, [decodeMorphemes](../sudachi-kmp/src/commonMain/kotlin/ie/redstar/sudachi/internal/MorphemeJsonDecoder.kt)
turns the result into a `List<Morpheme>`.

## Test your changes

For shared code, start with the JVM tests. They run the real engine against
the same [30 examples](../sudachi-kmp/src/commonTest/resources/sudachi-corpus-reference.json)
as the Android device, iOS simulator, and browser tests.

```sh
./gradlew :sudachi-kmp:jvmTest
```

| Test | Command |
| --- | --- |
| Playground | `./gradlew :example:composeApp:jvmTest` |
| Android API (no device needed) | `./gradlew :sudachi-kmp:testAndroidHostTest` |
| Android device or emulator | `./gradlew :sudachi-kmp:connectedAndroidDeviceTest` |
| iOS simulator (Apple silicon) | `./gradlew :sudachi-kmp:iosSimulatorArm64Test` |
| Web (Chrome) | `./gradlew :sudachi-kmp:wasmJsBrowserTest` |

## For maintainers

<details>
<summary>Check the public API and packages</summary>

`./gradlew detekt apiCheck` checks Kotlin code and the public API. The API
check builds the Web target, so install `wasm-bindgen` first.

Build the binaries before checking what ships in the Android, Web, and desktop packages.

```sh
./gradlew buildSudachiJvm buildSudachiAndroid buildSudachiWasm
./gradlew verifyPackaging
```

To check that Webpack can find the worker in the published library,
run the same two commands as [CI](../.github/workflows/ci.yml) using a local Maven repository.

```sh
./gradlew :sudachi-kmp:publishKotlinMultiplatformPublicationToSmokeRepoRepository \
  :sudachi-kmp:publishWasmJsPublicationToSmokeRepoRepository
./gradlew -Psudachi.testPublished :example:composeApp:wasmJsBrowserDistribution
```

</details>

<details>
<summary>Publish a release</summary>

Before the first release, sign in to the Central Portal with GitHub and check
that [`io.github.eoinfogarty` is verified](https://central.sonatype.org/register/namespace/).
In GitHub, set **Settings → Pages → Build and deployment → Source** to **GitHub Actions**.

1. Push a tag such as `v0.1.0`. The [release workflow](../.github/workflows/release.yml)
   runs CI, verifies the packages, stages signed artifacts on Maven Central,
   and drafts a GitHub release.
2. Release the deployment in the Central Portal and confirm the version is available.
3. Publish the GitHub draft. [Deploy Playground](../.github/workflows/pages.yml)
   builds the tagged app against that version and publishes the [Web Playground](https://eoinfogarty.github.io/sudachi-kmp/).

To redeploy, run **Deploy Playground** with the version number without the leading `v`.

</details>
