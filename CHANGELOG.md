# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - Unreleased

### Added
- Initial Kotlin Multiplatform `sudachi-kmp` library targeting Android (`minSdk = 24`), JVM (`17+`), iOS (`iosArm64`, `iosSimulatorArm64`), and Web (`wasmJs`).
- Bundled `sudachi.rs` `0.7.0` (`5de0410b6edfd428fc510cc9763440772e9619d5`) with auditable WASM and Android no-DSO patch.
- Public `ie.redstar.sudachi` API: `SudachiAnalyzer` (`AutoCloseable`), `SplitMode` (`A`, `B`, `C`), `Morpheme` with UTF-16 offsets, `SudachiMetadata`, `SudachiException`, `SudachiUnavailableException`, and `SudachiWebConfig`.
- Split JVM native artifacts (`sudachi-kmp-natives-{macos-arm64,macos-x64,linux-x64,linux-arm64,windows-x64}`) plus `sudachi-kmp-natives-all`.
- Thread-safe native handle management (`ReentrantReadWriteLock` on JVM/Android, `NSLock` on iOS) and instance-scoped Web Worker bridge (`fromUrl` with optional OPFS cache + chunked `fromBytes`).
- Detekt, Dokka Javadoc, Kotlin Binary Compatibility Validator (`apiCheck`), and 30-case `SudachiDict core` corpus parity tests.
