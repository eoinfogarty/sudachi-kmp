import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.SourcesJar
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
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
        "cli",
        "composeApp",
        "androidApp",
    )
}

// Kotlin's generated Yarn workspace changes when the example uses the staged KLIB.
tasks.matching { it.name == "wasmRootPackageJson" }.configureEach {
    inputs.property(
        "exampleVersion",
        providers.gradleProperty("sudachi.publishedVersion")
            .orElse(providers.gradleProperty("sudachi.testPublished").flatMap { providers.gradleProperty("VERSION_NAME") })
            .orElse("local"),
    )
}

val usePrebuilt = providers.gradleProperty("sudachi.usePrebuilt")
    .map { it.toBoolean() }
    .getOrElse(false)
val requireNatives = providers.gradleProperty("sudachi.requireNatives")
    .map { it.toBoolean() }
    .getOrElse(false)

val nativeBinaries = mapOf(
    "macos-arm64" to "libsudachi_kmp.dylib",
    "macos-x64" to "libsudachi_kmp.dylib",
    "linux-x64" to "libsudachi_kmp.so",
    "linux-arm64" to "libsudachi_kmp.so",
    "windows-x64" to "sudachi_kmp.dll",
)

val rustCargoToml = layout.projectDirectory.file("rust/Cargo.toml")
val rustCargoLock = layout.projectDirectory.file("rust/Cargo.lock")
val rustSourceDir = layout.projectDirectory.dir("rust/src")
val rustTargetDir = layout.projectDirectory.dir("rust/target")

val fetchTestDictionary = tasks.register<FetchTestDictionaryTask>("fetchTestDictionary") {
    group = "sudachi"
    description = "Downloads and verifies the pinned SudachiDict core dictionary for tests."
    manifestFile.set(layout.projectDirectory.file("gradle/dictionary-manifest.json"))
    outputFile.set(layout.buildDirectory.file("test-dictionary/system.dic"))
}

// Shared by the browser example and tests. Never added to library main resources.
tasks.register("compressTestDictionary") {
    val dictionary = fetchTestDictionary.flatMap { it.outputFile }
    val resources = layout.buildDirectory.dir("test-resources")
    inputs.file(dictionary).withPathSensitivity(PathSensitivity.NONE)
    outputs.dir(resources)
    doLast {
        GZIPOutputStream(resources.get().file("system.dic.gz").asFile.outputStream().buffered()).use { output ->
            dictionary.get().asFile.inputStream().use { it.copyTo(output) }
        }
    }
}

subprojects {
    val libName = nativeBinaries[project.name] ?: return@subprojects
    val platform = project.name
    val nativeDir = rootProject.layout.buildDirectory.dir("native/jvm/$platform")

    pluginManager.apply("java-library")
    pluginManager.apply("com.vanniktech.maven.publish")

    extensions.configure<JavaPluginExtension> {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    val buildNative = tasks.register<BuildSudachiJvmTask>("buildNative") {
        group = "sudachi"
        description = "Builds the Rust JNI library for $platform."
        cargoToml.set(rustCargoToml)
        cargoLock.set(rustCargoLock)
        rustSrcDir.set(rustSourceDir)
        cargoTargetDir.set(rustTargetDir)
        targetPlatform.set(platform)
        outputDir.set(nativeDir)
    }

    tasks.named<ProcessResources>("processResources") {
        if (usePrebuilt) {
            val dirFile = nativeDir.get().asFile
            val mustExist = requireNatives
            doFirst {
                if (mustExist) {
                    listOf(libName, "$libName.sha256").forEach { fileName ->
                        val target = dirFile.resolve(fileName)
                        if (!target.isFile) {
                            throw GradleException("Missing native library file for $platform at ${target.absolutePath}")
                        }
                    }
                }
            }
            from(nativeDir) {
                include(libName, "$libName.sha256")
                into("ie/redstar/sudachi/native/$platform")
            }
        } else {
            from(buildNative.flatMap { it.outputDir }) {
                include(libName, "$libName.sha256")
                into("ie/redstar/sudachi/native/$platform")
            }
        }
    }

    tasks.register("verifyNativeJar") {
        group = "verification"
        dependsOn(tasks.named("jar"))
        val jarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }
        doLast {
            val archive = jarFile.get().asFile
            check(archive.isFile) { "Missing JAR: ${archive.absolutePath}" }
            val libEntry = "ie/redstar/sudachi/native/$platform/$libName"
            val shaEntry = "$libEntry.sha256"
            ZipFile(archive).use { zip ->
                check(zip.getEntry(libEntry) != null) { "Missing $libEntry in ${archive.name}" }
                check(zip.getEntry(shaEntry) != null) { "Missing $shaEntry in ${archive.name}" }
            }
        }
    }

    extensions.configure<MavenPublishBaseExtension> {
        publishToMavenCentral()
        val hasSigningKey = providers.gradleProperty("signingInMemoryKey").isPresent ||
            providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey").isPresent ||
            providers.gradleProperty("signing.keyId").isPresent
        if (hasSigningKey) {
            signAllPublications()
        }
        configure(JavaLibrary(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Empty()))
        pom {
            name.set("sudachi-kmp-natives-$platform")
            description.set("Native JNI binary for sudachi-kmp on $platform")
        }
    }
}

val requestedJvmPlatform = providers.gradleProperty("sudachi.jvmTarget")
    .orElse(provider { SudachiRustSupport.detectHostJvmPlatform() })

tasks.register("buildSudachiJvm") {
    group = "sudachi"
    description = "Builds the Rust JNI library for the host or -Psudachi.jvmTarget=<platform>."
    dependsOn(requestedJvmPlatform.map { platform -> ":natives:$platform:buildNative" })
}

tasks.register<BuildSudachiAndroidTask>("buildSudachiAndroid") {
    group = "sudachi"
    description = "Builds Android JNI shared libraries for arm64-v8a, x86_64, and armeabi-v7a."
    cargoToml.set(rustCargoToml)
    cargoLock.set(rustCargoLock)
    rustSrcDir.set(rustSourceDir)
    cargoTargetDir.set(rustTargetDir)
    patchFile.set(layout.projectDirectory.file("rust/patches/sudachi-v0.7.0-wasm-android.patch"))
    workDir.set(layout.buildDirectory.dir("android-work"))
    outputDir.set(layout.buildDirectory.dir("native/android"))
}

val buildSudachiIosArm64 = tasks.register<BuildSudachiIosTask>("buildSudachiIosArm64") {
    group = "sudachi"
    description = "Builds the iOS arm64 static archive."
    cargoToml.set(rustCargoToml)
    cargoLock.set(rustCargoLock)
    rustSrcDir.set(rustSourceDir)
    cargoTargetDir.set(rustTargetDir)
    requestedTarget.set("ios-arm64")
    outputDir.set(layout.buildDirectory.dir("native/ios/ios-arm64"))
}

val buildSudachiIosSimulatorArm64 = tasks.register<BuildSudachiIosTask>("buildSudachiIosSimulatorArm64") {
    group = "sudachi"
    description = "Builds the iOS simulator arm64 static archive."
    cargoToml.set(rustCargoToml)
    cargoLock.set(rustCargoLock)
    rustSrcDir.set(rustSourceDir)
    cargoTargetDir.set(rustTargetDir)
    requestedTarget.set("ios-simulator-arm64")
    outputDir.set(layout.buildDirectory.dir("native/ios/ios-simulator-arm64"))
}

val requestedIosTarget = providers.gradleProperty("sudachi.iosTarget").orElse("all")

tasks.register("buildSudachiIos") {
    group = "sudachi"
    description = "Builds iOS static archives for ios-arm64 and ios-simulator-arm64."
    dependsOn(
        requestedIosTarget.map { target ->
            when (target) {
                "ios-arm64" -> listOf(buildSudachiIosArm64)
                "ios-simulator-arm64" -> listOf(buildSudachiIosSimulatorArm64)
                "all" -> listOf(buildSudachiIosArm64, buildSudachiIosSimulatorArm64)
                else -> throw GradleException("Unsupported iOS target: $target")
            }
        },
    )
}

val buildSudachiWasm = tasks.register<BuildSudachiWasmTask>("buildSudachiWasm") {
    group = "sudachi"
    description = "Builds the Rust/WASM module with wasm-bindgen."
    cargoToml.set(rustCargoToml)
    cargoLock.set(rustCargoLock)
    rustSrcDir.set(rustSourceDir)
    cargoTargetDir.set(rustTargetDir)
    patchFile.set(layout.projectDirectory.file("rust/patches/sudachi-v0.7.0-wasm-android.patch"))
    workDir.set(layout.buildDirectory.dir("wasm-work"))
    outputDir.set(layout.buildDirectory.dir("sudachi-wasm"))
}

tasks.register("verifyPackaging") {
    group = "verification"
    description = "Verifies packaged Android AAR, Web WASM resources, and built JVM native JARs."

    val androidSoPresent = layout.buildDirectory.file("native/android/arm64-v8a/libsudachi_kmp.so").get().asFile.isFile
    val wasmPresent = layout.buildDirectory.file("sudachi-wasm/sudachi_kmp_wasm_bg.wasm").get().asFile.isFile
    if (requireNatives || androidSoPresent) dependsOn(":sudachi-kmp:verifyAndroidPackaging")
    if (requireNatives || wasmPresent) dependsOn(":sudachi-kmp:verifyWasmPackaging")

    nativeBinaries.forEach { (platform, libName) ->
        val binary = layout.buildDirectory.file("native/jvm/$platform/$libName").get().asFile
        if (requireNatives || binary.isFile) {
            dependsOn(":natives:$platform:verifyNativeJar")
        }
    }
}
