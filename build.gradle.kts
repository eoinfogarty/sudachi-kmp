import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.tasks.Exec
import java.util.zip.ZipFile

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

val nativeBinaries = mapOf(
    "macos-arm64" to "libsudachi_kmp.dylib",
    "macos-x64" to "libsudachi_kmp.dylib",
    "linux-x64" to "libsudachi_kmp.so",
    "linux-arm64" to "libsudachi_kmp.so",
    "windows-x64" to "sudachi_kmp.dll",
)

val fetchTestDictionary = tasks.register<FetchTestDictionaryTask>("fetchTestDictionary") {
    group = "sudachi"
    description = "Downloads and verifies the pinned SudachiDict core dictionary for tests."
    manifestFile.set(layout.projectDirectory.file("test-fixtures/dictionary-manifest.json"))
    outputFile.set(layout.buildDirectory.file("test-dictionary/system.dic"))
}

val buildSudachiJvm = tasks.register<BuildSudachiJvmTask>("buildSudachiJvm") {
    group = "sudachi"
    description = "Builds the Rust JNI library for the host or -Psudachi.jvmTarget=<platform>."
    rustDir.set(layout.projectDirectory.dir("rust"))
    targetPlatform.set(providers.gradleProperty("sudachi.jvmTarget"))
    outputDir.set(layout.buildDirectory.dir("native/jvm"))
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

    tasks.named<ProcessResources>("processResources") {
        mustRunAfter(buildSudachiJvm)
        val dirFile = nativeDir.get().asFile
        val mustExist = requireNatives
        doFirst {
            if (mustExist && !dirFile.resolve(libName).isFile) {
                throw GradleException(
                    "Missing native library for $platform at ${dirFile.resolve(libName).absolutePath}",
                )
            }
        }
        from(nativeDir) {
            include(libName, "$libName.sha256")
            into("ie/redstar/sudachi/native/$platform")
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

tasks.register<BuildSudachiAndroidTask>("buildSudachiAndroid") {
    group = "sudachi"
    description = "Builds Android JNI shared libraries for arm64-v8a, x86_64, and armeabi-v7a."
    rustDir.set(layout.projectDirectory.dir("rust"))
    patchFile.set(layout.projectDirectory.file("rust/patches/sudachi-v0.7.0-wasm-android.patch"))
    workDir.set(layout.buildDirectory.dir("android-work"))
    outputDir.set(layout.buildDirectory.dir("native/android"))
}

tasks.register<BuildSudachiIosTask>("buildSudachiIos") {
    group = "sudachi"
    description = "Builds iOS static archives for ios-arm64 and ios-simulator-arm64."
    rustDir.set(layout.projectDirectory.dir("rust"))
    requestedTarget.set(providers.gradleProperty("sudachi.iosTarget").orElse("all"))
    outputDir.set(layout.buildDirectory.dir("native/ios"))
}

val buildSudachiWasm = tasks.register<BuildSudachiWasmTask>("buildSudachiWasm") {
    group = "sudachi"
    description = "Builds the Rust/WASM module with wasm-bindgen."
    rustDir.set(layout.projectDirectory.dir("rust"))
    patchFile.set(layout.projectDirectory.file("rust/patches/sudachi-v0.7.0-wasm-android.patch"))
    workDir.set(layout.buildDirectory.dir("wasm-work"))
    outputDir.set(layout.buildDirectory.dir("sudachi-wasm"))
}

tasks.register<Exec>("verifyWasmReference") {
    group = "verification"
    description = "Verifies 30-case mode-B corpus parity against the built WASM module in Node."
    dependsOn(fetchTestDictionary, buildSudachiWasm)
    commandLine(
        "node",
        file("scripts/verify-wasm-reference.mjs").absolutePath,
        layout.buildDirectory.file("test-dictionary/system.dic").get().asFile.absolutePath,
    )
}

tasks.register("verifyPackaging") {
    group = "verification"
    description = "Verifies packaged Android AAR, Web WASM resources, and built JVM native JARs."

    val androidSoPresent = layout.buildDirectory.file("native/android/arm64-v8a/libsudachi_kmp.so").get().asFile.isFile
    val wasmPresent = layout.buildDirectory.file("sudachi-wasm/sudachi_kmp_wasm_bg.wasm").get().asFile.isFile
    if (requireNatives || (androidSoPresent && wasmPresent)) {
        dependsOn(":sudachi-kmp:verifyCorePackaging")
    }

    nativeBinaries.forEach { (platform, libName) ->
        val binary = layout.buildDirectory.file("native/jvm/$platform/$libName").get().asFile
        if (requireNatives || binary.isFile) {
            dependsOn(":natives:$platform:verifyNativeJar")
        }
    }
}
