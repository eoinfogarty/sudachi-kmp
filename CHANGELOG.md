# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-12-12

### Added
- Optional `io.github.eoinfogarty.sudachi` Gradle plugin to fetch, verify, cache and package SudachiDict core on Android, JVM, Web and directly integrated Xcode builds.
- Shared `SudachiAnalyzer.open()` opens the pinned SudachiDict core on Android, JVM, iOS and Web with automatic dictionary reuse. The CLI and Playground use this API.
- Initial Kotlin Multiplatform `sudachi-kmp` library targeting Android (`minSdk = 24`), JVM (`17+`), iOS (`iosArm64`, `iosSimulatorArm64`), and Web (`wasmJs`).
- Bundled `sudachi.rs` `0.7.0` (`5de0410b6edfd428fc510cc9763440772e9619d5`) with auditable WASM and Android no-DSO patch and direct Rust JNI bindings (`jni` crate) propagating load and analysis errors to `SudachiException`.
- Public `ie.redstar.sudachi` API: `SudachiAnalyzer` (`AutoCloseable`), `fromPath` / `fromBytes` (`nativeAndJvmMain`), `fromUrl` (`wasmJsMain`), `SplitMode` (`A`, `B`, `C`), `Morpheme` with UTF-16 offsets, `SudachiMetadata` and `SudachiException`.
- Split JVM native artifacts (`sudachi-kmp-natives-{macos-arm64,macos-x64,linux-x64,linux-arm64,windows-x64}`) plus `sudachi-kmp-natives-all`, with SHA-256 verification and automatic native cache repair on extraction.
- Thread-safe native handle management (`ReentrantReadWriteLock` on JVM/Android, `NSLock` on iOS) and instance-scoped Kotlin-managed Web Worker (document-relative URL resolution, coroutine cancellation safety, and automatic OPFS caching for the pinned dictionary).
- Detekt, Dokka Javadoc, Kotlin Binary Compatibility Validator (`apiCheck`), 30-case `SudachiDict core` (`20261015`) corpus parity tests on JVM, Android devices, iOS Simulator and Web.
- A JVM and browser example comparing the three split modes, with a production Web build against staged Maven artifacts.
