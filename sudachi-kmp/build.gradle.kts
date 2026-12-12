import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import java.util.Locale
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dokka)
    alias(libs.plugins.vanniktech.maven.publish)
}

abstract class StageAndroidJniLibsTask : DefaultTask() {
    @get:InputDirectory
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:Input
    abstract val requireNatives: Property<Boolean>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun stage() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()

        val src = sourceDir.orNull?.asFile
        val abis = listOf("arm64-v8a", "x86_64", "armeabi-v7a")
        for (abi in abis) {
            val so = src?.resolve("$abi/libsudachi_kmp.so")
            if (so != null && so.isFile) {
                val dest = out.resolve("$abi/libsudachi_kmp.so")
                dest.parentFile.mkdirs()
                so.copyTo(dest, overwrite = true)
            } else if (requireNatives.get()) {
                throw GradleException(
                    "Missing Android JNI binary for $abi at ${src?.resolve("$abi/libsudachi_kmp.so")?.absolutePath}"
                )
            }
        }
    }
}

val usePrebuilt = providers.gradleProperty("sudachi.usePrebuilt")
    .map { it.toBoolean() }
    .getOrElse(false)
val requireNatives = providers.gradleProperty("sudachi.requireNatives")
    .map { it.toBoolean() }
    .getOrElse(false)

fun detectHostJvmPlatform(): String? {
    val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
    val arch = System.getProperty("os.arch", "").lowercase(Locale.ROOT)
    val isArm64 = arch == "aarch64" || arch == "arm64"
    val isX64 = arch == "x86_64" || arch == "amd64"
    return when {
        os.contains("mac") || os.contains("darwin") -> if (isArm64) "macos-arm64" else if (isX64) "macos-x64" else null
        os.contains("linux") -> if (isX64) "linux-x64" else if (isArm64) "linux-arm64" else null
        os.contains("win") -> if (isX64) "windows-x64" else null
        else -> null
    }
}

val hostJvmPlatform = detectHostJvmPlatform()
val wasmResourcesOutput = layout.buildDirectory.dir("generated/sudachi/wasmResources")

val buildSudachiWasm = tasks.register<Exec>("buildSudachiWasm") {
    group = "sudachi"
    description = "Builds the Rust/WASM module with wasm-bindgen."
    workingDir = rootDir
    commandLine("bash", rootProject.file("scripts/build-wasm.sh").absolutePath)
    inputs.files(rootProject.fileTree("rust") { exclude("target/**") })
    inputs.file(rootProject.file("scripts/build-wasm.sh"))
    outputs.dir(rootProject.layout.buildDirectory.dir("sudachi-wasm"))
    onlyIf { !usePrebuilt }
}

val prepareWasmResources = tasks.register<Sync>("prepareWasmResources") {
    group = "sudachi"
    description = "Stages Sudachi WASM binaries and JS Worker bridge into wasmJsMain resources."
    if (!usePrebuilt) {
        dependsOn(buildSudachiWasm)
    }
    val wasmOutDir = rootProject.layout.buildDirectory.dir("sudachi-wasm")
    doFirst {
        if (requireNatives) {
            val wasmDir = wasmOutDir.get().asFile
            listOf("sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm").forEach { fileName ->
                val target = wasmDir.resolve(fileName)
                if (!target.isFile) {
                    throw GradleException("Missing WASM artifact: ${target.absolutePath}")
                }
            }
        }
    }
    into(wasmResourcesOutput.map { it.dir("ie/redstar/sudachi") })
    from(wasmOutDir) {
        include("sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm")
    }
    from(rootProject.file("wasm")) {
        include("bridge.mjs", "worker.mjs")
    }
}

val buildSudachiAndroid = tasks.register<Exec>("buildSudachiAndroid") {
    group = "sudachi"
    description = "Builds Android JNI shared libraries for arm64-v8a, x86_64, and armeabi-v7a."
    workingDir = rootDir
    commandLine("bash", rootProject.file("scripts/build-android.sh").absolutePath)
    inputs.files(rootProject.fileTree("rust") { exclude("target/**") })
    inputs.file(rootProject.file("scripts/build-android.sh"))
    outputs.dir(rootProject.layout.buildDirectory.dir("native/android"))
    onlyIf { !usePrebuilt }
}

val requireNativesFlag = requireNatives
val prepareAndroidJniLibs = tasks.register<StageAndroidJniLibsTask>("prepareAndroidJniLibs") {
    group = "sudachi"
    description = "Stages Android JNI shared libraries for AAR packaging."
    if (!usePrebuilt) {
        dependsOn(buildSudachiAndroid)
    }
    sourceDir.set(rootProject.layout.buildDirectory.dir("native/android"))
    requireNatives.set(requireNativesFlag)
    outputDir.set(layout.buildDirectory.dir("generated/sudachi/jniLibs"))
}

kotlin {
    applyDefaultHierarchyTemplate()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    android {
        namespace = "ie.redstar.sudachi"
        compileSdk = 36
        minSdk = 24
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        optimization {
            consumerKeepRules.publish = true
            consumerKeepRules.files.add(file("consumer-rules.pro"))
        }
        withHostTest {}
    }

    val iosArm64Target = iosArm64()
    val iosSimulatorArm64Target = iosSimulatorArm64()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        val nativeAndJvmMain by creating {
            dependsOn(commonMain.get())
        }
        val jvmAndAndroidMain by creating {
            dependsOn(nativeAndJvmMain)
        }
        jvmMain.get().dependsOn(jvmAndAndroidMain)
        androidMain.get().dependsOn(jvmAndAndroidMain)
        iosMain.get().dependsOn(nativeAndJvmMain)

        commonMain.dependencies {
            implementation(libs.kotlin.stdlib)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.kotlinx.serialization.json)
            if (hostJvmPlatform != null) {
                implementation(project(":natives:$hostJvmPlatform"))
            }
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.kotlin.test)
        }
        iosTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.kotlinx.serialization.json)
        }
        wasmJsMain {
            resources.srcDir(wasmResourcesOutput)
        }
        wasmJsTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }

    mapOf(
        iosArm64Target to "ios-arm64",
        iosSimulatorArm64Target to "ios-simulator-arm64",
    ).forEach { (nativeTarget: KotlinNativeTarget, artifactName) ->
        val capTarget = nativeTarget.name.replaceFirstChar { it.uppercaseChar() }
        val nativeBuild = tasks.register<Exec>("buildSudachi$capTarget") {
            group = "sudachi"
            workingDir = rootDir
            commandLine("bash", rootProject.file("scripts/build-ios.sh").absolutePath, artifactName)
            inputs.files(rootProject.fileTree("rust") { exclude("target/**") })
            inputs.file(rootProject.file("scripts/build-ios.sh"))
            outputs.file(rootProject.layout.buildDirectory.file("native/ios/$artifactName/libsudachi_kmp.a"))
            onlyIf { !usePrebuilt }
        }
        nativeTarget.compilations.getByName("main").cinterops.create("sudachi_kmp") {
            definitionFile.set(project.file("src/nativeInterop/cinterop/sudachi_kmp.def"))
            includeDirs(rootProject.file("rust"))
            extraOpts(
                "-libraryPath",
                rootProject.layout.buildDirectory.dir("native/ios/$artifactName").get().asFile.absolutePath,
                "-staticLibrary",
                "libsudachi_kmp.a",
            )
        }
        tasks.matching { it.name == "cinteropSudachi_kmp$capTarget" }.configureEach {
            if (!usePrebuilt) {
                dependsOn(nativeBuild)
            }
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            prepareAndroidJniLibs,
            StageAndroidJniLibsTask::outputDir,
        )
    }
}

tasks.matching { it.name == "wasmJsProcessResources" }.configureEach {
    dependsOn(prepareWasmResources)
}

tasks.withType<Test>().configureEach {
    val testDict = rootProject.file("build/test-dictionary/system.dic")
    if (testDict.isFile && System.getProperty("sudachi.test.dictionary") == null) {
        systemProperty("sudachi.test.dictionary", testDict.absolutePath)
    }
    val corpusFile = rootProject.file("test-fixtures/sudachi-corpus-reference.json")
    if (corpusFile.isFile) {
        systemProperty("sudachi.test.corpus", corpusFile.absolutePath)
    }
    listOf("sudachi.test.dictionary", "sudachi.kmp.native.path").forEach { prop ->
        System.getProperty(prop)?.let { systemProperty(prop, it) }
    }
}

tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_SUDACHI_TEST_ROOT", rootProject.projectDir.absolutePath)
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("config/detekt/detekt.yml")))
    buildUponDefaultConfig = true
    autoCorrect = false
    source.setFrom(
        files(
            "src/commonMain/kotlin",
            "src/nativeAndJvmMain/kotlin",
            "src/jvmAndAndroidMain/kotlin",
            "src/jvmMain/kotlin",
            "src/androidMain/kotlin",
            "src/iosMain/kotlin",
            "src/wasmJsMain/kotlin",
            "src/commonTest/kotlin",
            "src/jvmTest/kotlin",
            "src/iosTest/kotlin",
            "src/wasmJsTest/kotlin",
            "src/androidHostTest/kotlin",
        ),
    )
}

tasks.register("verifyCorePackaging") {
    group = "verification"
    description = "Verifies Android AAR JNI/Proguard contents and Web WASM resources."
    dependsOn("bundleAndroidMainAar", prepareWasmResources)
    val aarFile = layout.buildDirectory.file("outputs/aar/sudachi-kmp.aar")
    doLast {
        val aar = aarFile.get().asFile
        check(aar.isFile) { "Expected AAR at ${aar.absolutePath}" }
        ZipFile(aar).use { zip ->
            listOf(
                "jni/arm64-v8a/libsudachi_kmp.so",
                "jni/x86_64/libsudachi_kmp.so",
                "jni/armeabi-v7a/libsudachi_kmp.so",
                "proguard.txt",
            ).forEach { entry ->
                check(zip.getEntry(entry) != null) { "Missing $entry in ${aar.name}" }
            }
        }
        val wasmDir = wasmResourcesOutput.get().asFile.resolve("ie/redstar/sudachi")
        listOf("sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm", "bridge.mjs", "worker.mjs").forEach { name ->
            check(wasmDir.resolve(name).isFile) { "Missing WASM resource: $name" }
        }
    }
}

mavenPublishing {
    publishToMavenCentral()
    val hasSigningKey = providers.gradleProperty("signingInMemoryKey").isPresent ||
        providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey").isPresent ||
        providers.gradleProperty("signing.keyId").isPresent
    if (hasSigningKey) {
        signAllPublications()
    }
    configure(
        KotlinMultiplatform(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
        ),
    )
    pom {
        name.set("sudachi-kmp")
        description.set(
            "Kotlin Multiplatform Japanese morphological analyzer powered by Sudachi.rs " +
                "(Android, JVM, iOS, Web/Wasm)",
        )
    }
}
