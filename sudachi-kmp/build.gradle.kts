import ie.redstar.sudachi.gradle.PrepareDictionary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import java.io.File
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
        for (abi in listOf("arm64-v8a", "x86_64", "armeabi-v7a")) {
            val so = src?.resolve("$abi/libsudachi_kmp.so")
            if (so != null && so.isFile) {
                val dest = out.resolve("$abi/libsudachi_kmp.so")
                dest.parentFile.mkdirs()
                so.copyTo(dest, overwrite = true)
            } else if (requireNatives.get()) {
                throw GradleException(
                    "Missing Android JNI binary for $abi at ${src?.resolve("$abi/libsudachi_kmp.so")?.absolutePath}",
                )
            }
        }
    }
}

abstract class SudachiTestFixtureArgs : CommandLineArgumentProvider {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val dictionaryFile: RegularFileProperty

    override fun asArguments(): Iterable<String> = listOf(
        "-Dsudachi.test.dictionary=${dictionaryFile.get().asFile.absolutePath}",
    )
}

val usePrebuilt = providers.gradleProperty("sudachi.usePrebuilt")
    .map { it.toBoolean() }
    .getOrElse(false)
val requireNatives = providers.gradleProperty("sudachi.requireNatives")
    .map { it.toBoolean() }
    .getOrElse(false)

val hostJvmPlatform = SudachiRustSupport.detectHostJvmPlatformOrNull()
val wasmBinaryOutput = layout.buildDirectory.dir("generated/sudachi/wasmBinaries")

val wasmSourceDir: Provider<Directory> = if (usePrebuilt) {
    rootProject.layout.buildDirectory.dir("sudachi-wasm")
} else {
    rootProject.tasks.named<BuildSudachiWasmTask>("buildSudachiWasm").flatMap { it.outputDir }
}

val prepareWasmBinaries = tasks.register<Sync>("prepareWasmBinaries") {
    group = "sudachi"
    description = "Stages compiled Sudachi WASM binaries into wasmJsMain resources."
    val mustExist = requireNatives
    val sourceDirectory = wasmSourceDir
    doFirst {
        if (mustExist) {
            val wasmDir = sourceDirectory.get().asFile
            listOf("sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm").forEach { fileName ->
                val target = wasmDir.resolve(fileName)
                if (!target.isFile) {
                    throw GradleException("Missing WASM artifact: ${target.absolutePath}")
                }
            }
        }
    }
    into(wasmBinaryOutput.map { it.dir("ie/redstar/sudachi") })
    from(wasmSourceDir) {
        include("sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm")
    }
}

val requireNativesFlag = requireNatives
val androidSourceDir: Provider<Directory> = if (usePrebuilt) {
    rootProject.layout.buildDirectory.dir("native/android")
} else {
    rootProject.tasks.named<BuildSudachiAndroidTask>("buildSudachiAndroid").flatMap { it.outputDir }
}

val prepareAndroidJniLibs = tasks.register<StageAndroidJniLibsTask>("prepareAndroidJniLibs") {
    group = "sudachi"
    description = "Stages Android JNI shared libraries for AAR packaging."
    sourceDir.set(androidSourceDir)
    requireNatives.set(requireNativesFlag)
    outputDir.set(layout.buildDirectory.dir("generated/sudachi/jniLibs"))
}

val generateManifest = tasks.register<GenerateDictionaryManifestTask>("generateDictionaryManifest") {
    group = "sudachi"
    description = "Generates DictionaryManifest.kt from gradle/dictionary-manifest.json."
    manifestFile.set(rootProject.layout.projectDirectory.file("gradle/dictionary-manifest.json"))
    outputDir.set(layout.buildDirectory.dir("generated/sudachi/manifest/kotlin"))
}

val fetchDictTask = rootProject.tasks.named<PrepareDictionary>("fetchTestDictionary")

val testResources = rootProject.tasks.named<PrepareDictionary>("compressTestDictionary")
    .map { it.outputFile.get().asFile.parentFile }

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
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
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

        commonMain.get().kotlin.srcDir(generateManifest.flatMap { it.outputDir })
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.get().resources.srcDir(testResources)
        jvmTest.dependencies {
            if (hostJvmPlatform != null) {
                implementation(project(":natives:$hostJvmPlatform"))
            }
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.kotlin.test)
        }
        getByName("androidDeviceTest") {
            resources.srcDir(testResources)
            dependencies {
                implementation(libs.androidx.test.runner)
                implementation(libs.junit)
            }
        }
        wasmJsMain {
            resources.srcDir(wasmBinaryOutput)
        }
        wasmJsTest {
            resources.srcDir(testResources)
        }
    }

    val isMacOs = System.getProperty("os.name", "").contains("Mac", ignoreCase = true)
    mapOf(
        iosArm64Target to "ios-arm64",
        iosSimulatorArm64Target to "ios-simulator-arm64",
    ).forEach { (nativeTarget: KotlinNativeTarget, artifactName) ->
        val capTarget = nativeTarget.name.replaceFirstChar { it.uppercaseChar() }
        val rootBuildTask = rootProject.tasks.named("buildSudachi$capTarget")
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
            if (!usePrebuilt && isMacOs) {
                dependsOn(rootBuildTask)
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
    dependsOn(prepareWasmBinaries)
}

tasks.named<Test>("jvmTest") {
    val explicitDictProp = providers.systemProperty("sudachi.test.dictionary")
    val fixtureArgs = objects.newInstance<SudachiTestFixtureArgs>().apply {
        if (explicitDictProp.isPresent) {
            dictionaryFile.set(layout.file(explicitDictProp.map { File(it) }))
        } else {
            dictionaryFile.set(fetchDictTask.flatMap { it.outputFile })
        }
    }
    jvmArgumentProviders.add(fixtureArgs)
    providers.systemProperty("sudachi.kmp.native.path").orNull?.let {
        systemProperty("sudachi.kmp.native.path", it)
    }
}

tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    val dictionary = fetchDictTask.flatMap { it.outputFile }
    val corpus = layout.projectDirectory.file("src/commonTest/resources/sudachi-corpus-reference.json")
    inputs.files(dictionary, corpus).withPathSensitivity(PathSensitivity.NONE)
    environment("SIMCTL_CHILD_SUDACHI_TEST_DICTIONARY", dictionary.get().asFile.absolutePath)
    environment("SIMCTL_CHILD_SUDACHI_TEST_CORPUS", corpus.asFile.absolutePath)
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("gradle/detekt.yml")))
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
            "src/androidDeviceTest/kotlin",
        ),
    )
}

fun registerPackagingCheck(name: String, archive: Provider<RegularFile>, required: List<String>) =
    tasks.register(name) {
        group = "verification"
        inputs.file(archive)
        doLast {
            val fixtures = setOf("system.dic", "system.dic.gz", "sudachi-corpus-reference.json")
            ZipFile(archive.get().asFile).use { zip ->
                check(zip.entries().asSequence().none { it.name.substringAfterLast('/') in fixtures }) {
                    "Test data leaked into ${zip.name}"
                }
                required.forEach { entry ->
                    check(zip.getEntry(entry) != null) { "Missing $entry in ${zip.name}" }
                }
            }
        }
    }

val verifyAndroidPackaging = registerPackagingCheck(
    "verifyAndroidPackaging",
    layout.buildDirectory.file("outputs/aar/sudachi-kmp.aar"),
    listOf(
        "jni/arm64-v8a/libsudachi_kmp.so",
        "jni/x86_64/libsudachi_kmp.so",
        "jni/armeabi-v7a/libsudachi_kmp.so",
        "proguard.txt",
    ),
)
verifyAndroidPackaging.configure { dependsOn("bundleAndroidMainAar") }

val verifyWasmPackaging = registerPackagingCheck(
    "verifyWasmPackaging",
    tasks.named<Jar>("wasmJsJar").flatMap { it.archiveFile },
    listOf("worker.mjs", "sudachi_kmp_wasm.js", "sudachi_kmp_wasm_bg.wasm").map { "ie/redstar/sudachi/$it" },
)

tasks.register("verifyCorePackaging") {
    group = "verification"
    description = "Verifies Android AAR JNI/Proguard contents and Web WASM resources."
    dependsOn(verifyAndroidPackaging, verifyWasmPackaging)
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

publishing {
    repositories {
        maven {
            name = "smokeRepo"
            url = rootProject.layout.buildDirectory.dir("smoke-maven-repo").get().asFile.toURI()
        }
    }
}
