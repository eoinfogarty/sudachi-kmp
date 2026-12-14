package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.SudachiMetadata
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

internal actual object SudachiNativeLoader {
    internal const val NATIVE_PATH_PROPERTY: String = "sudachi.kmp.native.path"
    private const val LIB_BASE_NAME: String = "sudachi_kmp"
    private const val RESOURCE_PREFIX: String = "ie/redstar/sudachi/native"
    private const val HEX_CHARS_FOR_CACHE: Int = 16

    internal data class PlatformSpec(
        val platformKey: String,
        val libraryFileName: String,
    ) {
        val resourcePath: String
            get() = "$RESOURCE_PREFIX/$platformKey/$libraryFileName"

        val mavenArtifact: String
            get() = "io.github.eoinfogarty:sudachi-kmp-natives-$platformKey"
    }

    private val SUPPORTED_PLATFORMS: Map<String, PlatformSpec> = mapOf(
        "macos-arm64" to PlatformSpec("macos-arm64", "libsudachi_kmp.dylib"),
        "macos-x64" to PlatformSpec("macos-x64", "libsudachi_kmp.dylib"),
        "linux-x64" to PlatformSpec("linux-x64", "libsudachi_kmp.so"),
        "linux-arm64" to PlatformSpec("linux-arm64", "libsudachi_kmp.so"),
        "windows-x64" to PlatformSpec("windows-x64", "sudachi_kmp.dll"),
    )

    private val loadError: Throwable? by lazy {
        runCatching { loadNativeLibrary() }.exceptionOrNull()
    }

    actual fun ensureLoaded() {
        loadError?.let { error ->
            if (error is SudachiException) {
                throw error
            }
            throw SudachiException(
                error.message ?: "Sudachi native library is unavailable",
                error,
            )
        }
    }

    internal fun resolvePlatform(
        osName: String = System.getProperty("os.name", ""),
        osArch: String = System.getProperty("os.arch", ""),
    ): PlatformSpec? {
        val os = osName.lowercase(Locale.ROOT)
        val arch = osArch.lowercase(Locale.ROOT)
        val osFamily = when {
            os.contains("mac") || os.contains("darwin") -> "macos"
            os.contains("linux") -> "linux"
            os.contains("win") -> "windows"
            else -> return null
        }
        val archFamily = when (arch) {
            "aarch64", "arm64" -> "arm64"
            "x86_64", "amd64" -> "x64"
            else -> return null
        }
        return SUPPORTED_PLATFORMS["$osFamily-$archFamily"]
    }

    private fun loadNativeLibrary() {
        val explicitPath = System.getProperty(NATIVE_PATH_PROPERTY)
        if (!explicitPath.isNullOrBlank()) {
            loadConfiguredPath(explicitPath)
            return
        }

        val spec = resolvePlatform()
        val extracted = spec?.let { extractFromClasspathIfPresent(it) }
        if (extracted != null) {
            System.load(extracted.toAbsolutePath().toString())
            return
        }

        try {
            System.loadLibrary(LIB_BASE_NAME)
        } catch (error: UnsatisfiedLinkError) {
            throw buildMissingArtifactException(spec, error)
        } catch (error: SecurityException) {
            throw buildMissingArtifactException(spec, error)
        }
    }

    private fun loadConfiguredPath(explicitPath: String) {
        val file = File(explicitPath)
        if (!file.isFile) {
            throw SudachiException(
                "Configured native library at -D$NATIVE_PATH_PROPERTY='$explicitPath' does not exist",
            )
        }
        System.load(file.absolutePath)
    }

    internal fun extractFromClasspathIfPresent(
        spec: PlatformSpec,
        classLoader: ClassLoader = SudachiNativeLoader::class.java.classLoader,
        cacheBaseDir: Path = Path.of(System.getProperty("java.io.tmpdir"), "sudachi-kmp"),
    ): Path? {
        val shaHint = classLoader.getResourceAsStream("${spec.resourcePath}.sha256")
            ?.use { it.readBytes().decodeToString().trim().lowercase(Locale.ROOT) }
            ?.takeIf { it.isNotEmpty() }

        if (shaHint != null) {
            val cached = cacheTargetPath(cacheBaseDir, spec, shaHint)
            if (matchesSha256(cached, shaHint)) {
                return cached
            }
        }

        val stream = classLoader.getResourceAsStream(spec.resourcePath) ?: return null
        val bytes = stream.use { it.readBytes() }
        val actualSha = sha256Hex(bytes)
        if (shaHint != null && shaHint != actualSha) {
            throw SudachiException(
                "Checksum mismatch for classpath resource ${spec.resourcePath}",
            )
        }
        val targetFile = cacheTargetPath(cacheBaseDir, spec, actualSha)
        Files.createDirectories(targetFile.parent)
        if (matchesSha256(targetFile, actualSha)) {
            return targetFile
        }
        val tempFile = Files.createTempFile(targetFile.parent, spec.libraryFileName, ".tmp")
        try {
            Files.write(tempFile, bytes)
            try {
                Files.move(
                    tempFile,
                    targetFile,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(tempFile)
        }
        return targetFile
    }

    internal fun buildMissingArtifactException(
        spec: PlatformSpec?,
        cause: Throwable? = null,
    ): SudachiException {
        val message = if (spec != null) {
            "Sudachi native library is unavailable for ${spec.platformKey}. " +
                "Add '${spec.mavenArtifact}' (or 'io.github.eoinfogarty:sudachi-kmp-natives-all') " +
                "to your dependencies, or set -D$NATIVE_PATH_PROPERTY=/path/to/${spec.libraryFileName}."
        } else {
            val os = System.getProperty("os.name", "unknown")
            val arch = System.getProperty("os.arch", "unknown")
            "Sudachi native library is unavailable for unsupported platform $os ($arch). " +
                "Set -D$NATIVE_PATH_PROPERTY to supply a compatible native library."
        }
        return SudachiException(message, cause)
    }

    private fun cacheTargetPath(cacheBaseDir: Path, spec: PlatformSpec, shaHex: String): Path {
        val cacheKey = "${SudachiMetadata.ENGINE_VERSION}-${shaHex.take(HEX_CHARS_FOR_CACHE)}"
        return cacheBaseDir.resolve(cacheKey).resolve(spec.platformKey).resolve(spec.libraryFileName)
    }

    private fun matchesSha256(path: Path, expectedSha: String): Boolean {
        if (!Files.isRegularFile(path)) {
            return false
        }
        return try {
            sha256Hex(path).equals(expectedSha, ignoreCase = true)
        } catch (_: IOException) {
            false
        }
    }

    private fun sha256Hex(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8 * 1024)
        Files.newInputStream(path).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return toHex(digest.digest())
    }

    private fun sha256Hex(bytes: ByteArray): String =
        toHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun toHex(digest: ByteArray): String =
        digest.joinToString("") { byte ->
            ((byte.toInt() and 0xff) + 0x100).toString(16).substring(1)
        }
}
