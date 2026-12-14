# sudachi-kmp

Split Japanese text into words, look up their readings, and find their dictionary forms.
sudachi-kmp brings [sudachi.rs](https://github.com/WorksApplications/sudachi.rs) to
Kotlin Multiplatform, with one API for Android, JVM, iOS, and Web (`wasmJs`).

```kotlin
import ie.redstar.sudachi.SudachiAnalyzer

suspend fun main() {
    SudachiAnalyzer.open().use { analyzer ->
        val tokens = analyzer.analyze("ご飯を食べました。")

        println(tokens.map { it.surface })        // [ご飯, を, 食べ, まし, た, 。]
        println(tokens.map { it.dictionaryForm }) // [ご飯, を, 食べる, ます, た, 。]
    }
}
```

In a reading app, you could highlight `食べ` in the sentence and look up `食べる`
when the reader taps it. Each [token](sudachi-kmp/src/commonMain/kotlin/ie/redstar/sudachi/Morpheme.kt)
includes `start` and `endExclusive` offsets you can pass directly to Kotlin’s `substring`.

## Add it to your app

Apply the optional dictionary plugin in the app’s shared module and add the
library to `commonMain`. Use the same version for both. Make sure `mavenCentral()`
is in `pluginManagement.repositories` in `settings.gradle.kts`.

```kotlin
// build.gradle.kts
plugins {
    id("io.github.eoinfogarty.sudachi") version "0.1.0"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.eoinfogarty:sudachi-kmp:0.1.0")
        }

        // Include this block only if you have a JVM target.
        jvmMain.dependencies {
            runtimeOnly("io.github.eoinfogarty:sudachi-kmp-natives-all:0.1.0")
        }
    }
}
```

In a standalone project, copy the `implementation` line into `dependencies { }`.
For JVM, include the `runtimeOnly` line too.
For a single desktop platform, replace `all` with `macos-arm64`, `macos-x64`,
`linux-arm64`, `linux-x64`, or `windows-x64`.

The plugin downloads and verifies [SudachiDict core](https://github.com/WorksApplications/SudachiDict)
on the first build, then reuses it offline. It adds about 73 MiB compressed
(193 MiB unpacked) to your app. It supports Android (API 24+), JVM (17+),
browser Wasm, and iOS via [direct Xcode integration](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html).

Prefer to [package the dictionary yourself](docs/dictionary.md)? Omit the plugin.
For a custom dictionary, Android, JVM, and iOS support [`fromPath` and `fromBytes`](sudachi-kmp/src/nativeAndJvmMain/kotlin/ie/redstar/sudachi/SudachiAnalyzerFactories.kt).
On Web, use [`fromUrl`](sudachi-kmp/src/wasmJsMain/kotlin/ie/redstar/sudachi/SudachiAnalyzerFactories.wasmJs.kt).

## Using the analyzer

For repeated calls, open the analyzer once, reuse it, and call `close()` when
you’re done. The [Playground ViewModel](example/composeApp/src/commonMain/kotlin/ie/redstar/sudachi/playground/ui/AnalyzerViewModel.kt)
shows how to run `analyze()` off the UI thread with `Dispatchers.Default`.

Sudachi uses [`SplitMode.B`](sudachi-kmp/src/commonMain/kotlin/ie/redstar/sudachi/SplitMode.kt) by default. Pass a second argument to `analyze()` to
break compounds into smaller parts or keep them together.

| Call | Tokens |
| --- | --- |
| `analyzer.analyze("国家公務員", SplitMode.A)` | 国家 · 公務 · 員 |
| `analyzer.analyze("国家公務員")` | 国家 · 公務員 |
| `analyzer.analyze("国家公務員", SplitMode.C)` | 国家公務員 |

## Library development

From a checkout, run the CLI to compare all three modes. Gradle builds the
native library and downloads the dictionary for you.

```sh
./gradlew :example:cli:run --args="国家公務員"
./gradlew :sudachi-kmp:jvmTest
```

See the [development guide](docs/development.md) for prerequisites, the Playground,
platform tests, and releases.

## License

[Apache 2.0](LICENSE) · [Upstream notices](NOTICE). SudachiDict is distributed separately under Apache 2.0.
