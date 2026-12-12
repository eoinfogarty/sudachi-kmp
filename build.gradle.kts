plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.dokka) apply false
    alias(libs.plugins.vanniktech.maven.publish) apply false
    alias(libs.plugins.binary.compatibility.validator)
}

apiValidation {
    ignoredProjects += listOf(
        "macos-arm64",
        "macos-x64",
        "linux-x64",
        "linux-arm64",
        "windows-x64",
        "all",
    )
}

val requireNatives = providers.gradleProperty("sudachi.requireNatives")
    .map { it.toBoolean() }
    .getOrElse(false)

tasks.register("verifyPackaging") {
    group = "verification"
    description = "Verifies packaged Android AAR, Web WASM resources, and built JVM native JARs."

    val androidSoPresent = layout.buildDirectory.file("native/android/arm64-v8a/libsudachi_kmp.so").get().asFile.isFile
    val wasmPresent = layout.buildDirectory.file("sudachi-wasm/sudachi_kmp_wasm_bg.wasm").get().asFile.isFile
    if (requireNatives || (androidSoPresent && wasmPresent)) {
        dependsOn(":sudachi-kmp:verifyCorePackaging")
    }

    val nativeLibs = mapOf(
        "macos-arm64" to "libsudachi_kmp.dylib",
        "macos-x64" to "libsudachi_kmp.dylib",
        "linux-x64" to "libsudachi_kmp.so",
        "linux-arm64" to "libsudachi_kmp.so",
        "windows-x64" to "sudachi_kmp.dll",
    )
    nativeLibs.forEach { (platform, libName) ->
        val binary = layout.buildDirectory.file("native/jvm/$platform/$libName").get().asFile
        if (requireNatives || binary.isFile) {
            dependsOn(":natives:$platform:verifyNativeJar")
        }
    }
}
