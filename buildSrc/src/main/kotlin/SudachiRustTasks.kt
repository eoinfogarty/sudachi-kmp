import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject

private const val SUDACHI_RS_REPO = "https://github.com/WorksApplications/sudachi.rs.git"
private const val SUDACHI_RS_REV = "5de0410b6edfd428fc510cc9763440772e9619d5"

object SudachiRustSupport {
    data class JvmTargetSpec(
        val platformKey: String,
        val rustTriple: String,
        val libraryFileName: String,
    )

    val jvmTargets = mapOf(
        "macos-arm64" to JvmTargetSpec("macos-arm64", "aarch64-apple-darwin", "libsudachi_kmp.dylib"),
        "macos-x64" to JvmTargetSpec("macos-x64", "x86_64-apple-darwin", "libsudachi_kmp.dylib"),
        "linux-x64" to JvmTargetSpec("linux-x64", "x86_64-unknown-linux-gnu", "libsudachi_kmp.so"),
        "linux-arm64" to JvmTargetSpec("linux-arm64", "aarch64-unknown-linux-gnu", "libsudachi_kmp.so"),
        "windows-x64" to JvmTargetSpec("windows-x64", "x86_64-pc-windows-msvc", "sudachi_kmp.dll"),
    )

    fun detectHostJvmPlatformOrNull(): String? {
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

    fun detectHostJvmPlatform(): String = detectHostJvmPlatformOrNull()
        ?: throw GradleException(
            "Unsupported host OS/arch: ${System.getProperty("os.name", "")} / ${System.getProperty("os.arch", "")}",
        )

    fun ensureRustTarget(execOps: ExecOperations, triple: String, workingDir: File) {
        if (isCommandAvailable("rustup")) {
            exec(execOps, workingDir, listOf("rustup", "target", "add", triple))
        }
    }

    fun preparePatchedSudachiRepo(execOps: ExecOperations, workDir: File, patchFile: File): File {
        val forkDir = File(workDir, "sudachi.rs")
        forkDir.parentFile.mkdirs()
        if (!File(forkDir, ".git").isDirectory) {
            exec(execOps, workDir, listOf("git", "clone", "--filter=blob:none", SUDACHI_RS_REPO, forkDir.absolutePath))
        } else {
            exec(execOps, forkDir, listOf("git", "remote", "set-url", "origin", SUDACHI_RS_REPO))
        }
        exec(execOps, forkDir, listOf("git", "fetch", "--depth", "1", "origin", SUDACHI_RS_REV))
        exec(execOps, forkDir, listOf("git", "checkout", "--force", "--detach", SUDACHI_RS_REV))
        exec(execOps, forkDir, listOf("git", "reset", "--hard", SUDACHI_RS_REV))
        exec(execOps, forkDir, listOf("git", "apply", patchFile.absolutePath))
        return forkDir
    }

    fun stageCrate(cargoToml: File, cargoLock: File, rustSrcDir: File, stagingParent: File): File {
        stagingParent.mkdirs()
        val crateDir = Files.createTempDirectory(stagingParent.toPath(), "rust.").toFile()
        cargoToml.copyTo(File(crateDir, "Cargo.toml"), overwrite = true)
        cargoLock.copyTo(File(crateDir, "Cargo.lock"), overwrite = true)
        rustSrcDir.copyRecursively(File(crateDir, "src"), overwrite = true)
        return crateDir
    }

    fun writeSha256(file: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        File(file.parentFile, "${file.name}.sha256").writeText("$hex\n")
    }

    fun exec(
        execOps: ExecOperations,
        workingDir: File,
        command: List<String>,
        extraEnv: Map<String, String> = emptyMap(),
    ) {
        val mergedEnv = buildMap {
            if (!extraEnv.containsKey("PATH")) {
                put("PATH", augmentedPath())
            }
            putAll(extraEnv)
        }
        execOps.exec { spec ->
            spec.workingDir = workingDir
            spec.commandLine(command)
            spec.environment(mergedEnv)
        }
    }

    private fun augmentedPath(): String {
        val currentPath = System.getenv("PATH").orEmpty()
        val cargoBin = File(System.getProperty("user.home"), ".cargo/bin")
        val pathEntries = currentPath.split(File.pathSeparatorChar).filter { it.isNotEmpty() }
        return if (cargoBin.isDirectory && cargoBin.absolutePath !in pathEntries) {
            (listOf(cargoBin.absolutePath) + pathEntries).joinToString(File.pathSeparator)
        } else {
            currentPath
        }
    }

    private fun isCommandAvailable(name: String): Boolean {
        val path = augmentedPath()
        if (path.isEmpty()) return false
        val isWin = System.getProperty("os.name", "").lowercase(Locale.ROOT).contains("win")
        val candidates = if (isWin) listOf("$name.exe", "$name.cmd", name) else listOf(name)
        return path.split(File.pathSeparatorChar).any { dir ->
            candidates.any { File(dir, it).let { f -> f.isFile && f.canExecute() } }
        }
    }
}

abstract class BuildSudachiJvmTask @Inject constructor(
    private val execOps: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoToml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoLock: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rustSrcDir: DirectoryProperty

    @get:Internal
    abstract val cargoTargetDir: DirectoryProperty

    @get:Input
    @get:Optional
    abstract val targetPlatform: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val platform = targetPlatform.orNull?.takeIf { it.isNotBlank() }
            ?: SudachiRustSupport.detectHostJvmPlatform()
        val spec = SudachiRustSupport.jvmTargets[platform]
            ?: throw GradleException("Unsupported JVM target platform: $platform")
        val manifest = cargoToml.get().asFile
        val rust = manifest.parentFile
        val targetDir = cargoTargetDir.get().asFile
        SudachiRustSupport.ensureRustTarget(execOps, spec.rustTriple, rust)
        SudachiRustSupport.exec(
            execOps,
            rust,
            listOf(
                "cargo",
                "rustc",
                "--crate-type",
                "cdylib",
                "--manifest-path",
                manifest.absolutePath,
                "--target-dir",
                targetDir.absolutePath,
                "--locked",
                "--release",
                "--target",
                spec.rustTriple,
            ),
        )
        val builtLib = File(targetDir, "${spec.rustTriple}/release/${spec.libraryFileName}")
        if (!builtLib.isFile) {
            throw GradleException("Cargo did not produce expected library: ${builtLib.absolutePath}")
        }
        val outDir = outputDir.get().asFile
        outDir.mkdirs()
        val outLib = File(outDir, spec.libraryFileName)
        builtLib.copyTo(outLib, overwrite = true)
        SudachiRustSupport.writeSha256(outLib)
    }
}

abstract class BuildSudachiAndroidTask @Inject constructor(
    private val execOps: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoToml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoLock: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rustSrcDir: DirectoryProperty

    @get:Internal
    abstract val cargoTargetDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val patchFile: RegularFileProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val manifest = cargoToml.get().asFile
        val rust = manifest.parentFile
        val targetDir = cargoTargetDir.get().asFile
        val work = workDir.get().asFile
        val out = outputDir.get().asFile
        val toolchainBin = resolveNdkLlvmBin()
        val isWin = System.getProperty("os.name", "").lowercase(Locale.ROOT).contains("win")
        val clangSuffix = if (isWin) ".cmd" else ""
        val arName = if (isWin) "llvm-ar.exe" else "llvm-ar"

        val abis = listOf(
            Triple("arm64-v8a", "aarch64-linux-android", "aarch64-linux-android24-clang$clangSuffix"),
            Triple("x86_64", "x86_64-linux-android", "x86_64-linux-android24-clang$clangSuffix"),
            Triple("armeabi-v7a", "armv7-linux-androideabi", "armv7a-linux-androideabi24-clang$clangSuffix"),
        )
        abis.forEach { (_, triple, _) -> SudachiRustSupport.ensureRustTarget(execOps, triple, rust) }

        val forkDir = SudachiRustSupport.preparePatchedSudachiRepo(execOps, work, patchFile.get().asFile)
        val crateDir = SudachiRustSupport.stageCrate(
            manifest,
            cargoLock.get().asFile,
            rustSrcDir.get().asFile,
            work,
        )
        val patchPath = File(forkDir, "sudachi").absolutePath.replace('\\', '/')
        val arPath = File(toolchainBin, arName).absolutePath

        try {
            for ((abi, triple, clangName) in abis) {
                val clangPath = File(toolchainBin, clangName).absolutePath
                val upperTriple = triple.uppercase(Locale.ROOT).replace('-', '_')
                val underscoreTriple = triple.replace('-', '_')
                val env = mapOf(
                    "CARGO_TARGET_${upperTriple}_LINKER" to clangPath,
                    "CC_$underscoreTriple" to clangPath,
                    "AR_$underscoreTriple" to arPath,
                    "CARGO_TARGET_${upperTriple}_RUSTFLAGS" to
                        "-C link-arg=-Wl,-soname,libsudachi_kmp.so -C link-arg=-Wl,-z,max-page-size=16384",
                )
                SudachiRustSupport.exec(
                    execOps,
                    rust,
                    listOf(
                        "cargo",
                        "rustc",
                        "--crate-type",
                        "cdylib",
                        "--manifest-path",
                        File(crateDir, "Cargo.toml").absolutePath,
                        "--target-dir",
                        targetDir.absolutePath,
                        "--release",
                        "--target",
                        triple,
                        "--config",
                        "patch.\"https://github.com/WorksApplications/sudachi.rs.git\".sudachi.path=\"$patchPath\"",
                    ),
                    env,
                )
                val builtSo = File(targetDir, "$triple/release/libsudachi_kmp.so")
                if (!builtSo.isFile) {
                    throw GradleException("Missing Android .so at ${builtSo.absolutePath}")
                }
                val abiOut = File(out, abi)
                abiOut.mkdirs()
                builtSo.copyTo(File(abiOut, "libsudachi_kmp.so"), overwrite = true)
            }
        } finally {
            crateDir.deleteRecursively()
        }
    }

    private fun resolveNdkLlvmBin(): File {
        val sdkCandidates = listOfNotNull(
            System.getenv("ANDROID_SDK_ROOT"),
            System.getenv("ANDROID_HOME"),
            "${System.getProperty("user.home")}/Library/Android/sdk",
            "${System.getProperty("user.home")}/Android/Sdk",
            "/opt/android-sdk",
            "/usr/local/lib/android/sdk",
        ).map(::File).firstOrNull { it.isDirectory }

        val ndkRoot = listOfNotNull(
            System.getenv("ANDROID_NDK_ROOT"),
            System.getenv("ANDROID_NDK_HOME"),
        ).map(::File).firstOrNull { it.isDirectory }
            ?: sdkCandidates?.let { File(it, "ndk") }?.takeIf { it.isDirectory }
                ?.listFiles()?.filter { it.isDirectory }?.maxByOrNull { it.name }
            ?: throw GradleException("Android NDK not found (set ANDROID_NDK_ROOT or install NDK under ANDROID_HOME)")

        val prebuiltDir = File(ndkRoot, "toolchains/llvm/prebuilt")
        val hostTags = listOf("darwin-arm64", "darwin-x86_64", "linux-x86_64", "linux-aarch64", "windows-x86_64")
        return hostTags.map { File(prebuiltDir, "$it/bin") }.firstOrNull { it.isDirectory }
            ?: throw GradleException("No LLVM prebuilt toolchain found under ${ndkRoot.absolutePath}")
    }
}

abstract class BuildSudachiIosTask @Inject constructor(
    private val execOps: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoToml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoLock: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rustSrcDir: DirectoryProperty

    @get:Internal
    abstract val cargoTargetDir: DirectoryProperty

    @get:Input
    abstract val requestedTarget: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
        if (!os.contains("mac") && !os.contains("darwin")) {
            throw GradleException("iOS builds require macOS and Xcode")
        }
        val manifest = cargoToml.get().asFile
        val rust = manifest.parentFile
        val targetDir = cargoTargetDir.get().asFile
        val out = outputDir.get().asFile
        val triple = when (requestedTarget.get()) {
            "ios-arm64" -> "aarch64-apple-ios"
            "ios-simulator-arm64" -> "aarch64-apple-ios-sim"
            else -> throw GradleException("Unsupported iOS target: ${requestedTarget.get()}")
        }
        SudachiRustSupport.ensureRustTarget(execOps, triple, rust)
        SudachiRustSupport.exec(
            execOps,
            rust,
            listOf(
                "cargo",
                "rustc",
                "--crate-type",
                "staticlib",
                "--manifest-path",
                manifest.absolutePath,
                "--target-dir",
                targetDir.absolutePath,
                "--locked",
                "--release",
                "--target",
                triple,
            ),
        )
        val builtArchive = File(targetDir, "$triple/release/libsudachi_kmp.a")
        if (!builtArchive.isFile) {
            throw GradleException("Missing iOS static archive: ${builtArchive.absolutePath}")
        }
        out.mkdirs()
        builtArchive.copyTo(File(out, "libsudachi_kmp.a"), overwrite = true)
    }
}

abstract class BuildSudachiWasmTask @Inject constructor(
    private val execOps: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoToml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoLock: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rustSrcDir: DirectoryProperty

    @get:Internal
    abstract val cargoTargetDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val patchFile: RegularFileProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val manifest = cargoToml.get().asFile
        val rust = manifest.parentFile
        val targetDir = cargoTargetDir.get().asFile
        val work = workDir.get().asFile
        val out = outputDir.get().asFile
        SudachiRustSupport.ensureRustTarget(execOps, "wasm32-unknown-unknown", rust)
        val forkDir = SudachiRustSupport.preparePatchedSudachiRepo(execOps, work, patchFile.get().asFile)
        val crateDir = SudachiRustSupport.stageCrate(
            manifest,
            cargoLock.get().asFile,
            rustSrcDir.get().asFile,
            work,
        )
        val patchPath = File(forkDir, "sudachi").absolutePath.replace('\\', '/')
        try {
            SudachiRustSupport.exec(
                execOps,
                rust,
                listOf(
                    "cargo",
                    "rustc",
                    "--crate-type",
                    "cdylib",
                    "--manifest-path",
                    File(crateDir, "Cargo.toml").absolutePath,
                    "--target-dir",
                    targetDir.absolutePath,
                    "--target",
                    "wasm32-unknown-unknown",
                    "--release",
                    "--config",
                    "patch.\"https://github.com/WorksApplications/sudachi.rs.git\".sudachi.path=\"$patchPath\"",
                ),
            )
            val wasmFile = File(targetDir, "wasm32-unknown-unknown/release/sudachi_kmp.wasm")
            if (!wasmFile.isFile) {
                throw GradleException("Missing compiled WASM binary: ${wasmFile.absolutePath}")
            }
            out.deleteRecursively()
            out.mkdirs()
            SudachiRustSupport.exec(
                execOps,
                rust,
                listOf(
                    "wasm-bindgen",
                    wasmFile.absolutePath,
                    "--target",
                    "web",
                    "--out-dir",
                    out.absolutePath,
                    "--out-name",
                    "sudachi_kmp_wasm",
                ),
            )
        } finally {
            crateDir.deleteRecursively()
        }
    }
}
