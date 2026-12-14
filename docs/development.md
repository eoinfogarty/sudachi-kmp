# Developing sudachi-kmp

Install JDK 21, Rust with Cargo and rustup, and Android SDK 36. Set
`ANDROID_HOME` or point `sdk.dir` in `local.properties` to your Android SDK.
The Android Playground also targets compile SDK 37.1.

Gradle builds the Rust library for the requested target and verifies the test
dictionary against the [manifest](../gradle/dictionary-manifest.json). The first run
downloads about 73 MiB. Only examples and tests bundle the dictionary.

## Run the examples

| Example | Command |
| --- | --- |
| CLI | `./gradlew :example:cli:run --args="国家公務員"` |
| Desktop Playground | `./gradlew :example:composeApp:run` |
| Web Playground | `./gradlew :example:composeApp:wasmJsBrowserDevelopmentRun` |
| Android Playground | `./gradlew :example:androidApp:installDebug` |
| iOS Playground | Open [iosApp.xcodeproj](../example/iosApp/iosApp.xcodeproj) in Xcode and run on a device or Apple silicon simulator. |

Android device builds need the Android NDK. For Web, install `wasm-bindgen-cli`
0.2.128 and use Chrome for browser tests.

## Test your changes

Run the checks for the platforms you changed. JVM, Android device, iOS Simulator,
and browser tests use the same [30 reference cases](../sudachi-kmp/src/commonTest/resources/sudachi-corpus-reference.json)
to check token fields and UTF-16 offsets.

| Check | Command |
| --- | --- |
| JVM | `./gradlew :sudachi-kmp:jvmTest` |
| Android host | `./gradlew :sudachi-kmp:testAndroidHostTest` |
| Android device or emulator | `./gradlew :sudachi-kmp:connectedAndroidDeviceTest` |
| iOS Simulator on Apple silicon | `./gradlew :sudachi-kmp:iosSimulatorArm64Test` |
| Browser | `./gradlew :sudachi-kmp:wasmJsBrowserTest` |
| Static analysis and public API | `./gradlew detekt apiCheck` |

`apiCheck` also builds the Web target, so it needs `wasm-bindgen-cli`.

## Check the dictionary plugin

The examples use the plugin sources through `buildSrc`. To test the published
plugin ID in a separate offline build, run these commands from the repository root.

```sh
./gradlew fetchTestDictionary :sudachi-gradle-plugin:validatePlugins :sudachi-gradle-plugin:publishAllPublicationsToSmokeRepoRepository
bash .github/check-plugin.sh
```

## Verify packaging

Build the binaries before inspecting the Android AAR, Web KLIB, and available desktop JARs.

```sh
./gradlew buildSudachiJvm buildSudachiAndroid buildSudachiWasm
./gradlew verifyPackaging
```

To test the Web Playground against locally published artifacts, run the two
Gradle commands separately so the second build can resolve the staged packages.

```sh
./gradlew :sudachi-kmp:publishKotlinMultiplatformPublicationToSmokeRepoRepository \
  :sudachi-kmp:publishWasmJsPublicationToSmokeRepoRepository
./gradlew -Psudachi.testPublished :example:composeApp:wasmJsBrowserDistribution
bash .github/check-playground.sh example/composeApp/build/dist/wasmJs/productionExecutable
```

## Publish a release

Before the first public release, choose **GitHub Actions** as the source under
**Settings → Pages → Build and deployment**.

1. Push a version tag such as `v0.1.0`. The [release workflow](../.github/workflows/release.yml)
   runs [CI](../.github/workflows/ci.yml), verifies the packages, stages signed artifacts
   on Maven Central, and creates a draft GitHub release.
2. Release the deployment in the Central Portal and confirm the version is available.
3. Publish the GitHub draft. [Deploy Playground](../.github/workflows/pages.yml)
   builds the tagged example against that version from Maven Central and deploys
   the [Web Playground](https://eoinfogarty.github.io/sudachi-kmp/).

To redeploy an existing release, run **Deploy Playground** with the version number
without the leading `v`.
