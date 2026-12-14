# Package the dictionary manually

Skip the Gradle plugin if you already manage the dictionary. `SudachiAnalyzer.open()` expects
[SudachiDict core 20261015](https://github.com/WorksApplications/SudachiDict/releases/tag/v20261015)
(about 73 MiB compressed, 193 MiB unpacked). Run these commands once to prepare both files.

```sh
curl -fsSLO https://github.com/WorksApplications/SudachiDict/releases/download/v20261015/sudachidict_core-20261015-py3-none-any.whl
unzip -p sudachidict_core-20261015-py3-none-any.whl sudachidict_core/resources/system.dic > system.dic
gzip -k -9 system.dic
```

| Target | Where to put the dictionary |
| --- | --- |
| Android (API 24+) | `src/androidMain/resources/system.dic.gz` |
| JVM (17+) | `src/jvmMain/resources/system.dic.gz` |
| iOS (ARM64 devices and simulators) | Add `system.dic` to **Copy Bundle Resources** in your Xcode app target. |
| Web (`wasmJs`) | Put `system.dic.gz` in `src/wasmJsMain/resources/` and serve it beside the page without `Content-Encoding: gzip`. |

For a standalone Android or JVM app, use `src/main/resources/system.dic.gz`.

The [manifest](../gradle/dictionary-manifest.json) records the expected version,
file sizes and SHA-256 checksums. The plugin uses the same files and locations
in the built app. On iOS it copies the uncompressed dictionary into the app
bundle when Xcode runs `embedAndSignAppleFrameworkForXcode`.

When distributing the dictionary with your app, include the [license and applicable
upstream notices](https://github.com/WorksApplications/SudachiDict#license).
