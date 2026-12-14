package ie.redstar.sudachi

import ie.redstar.sudachi.internal.SudachiNativeLoader
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JvmNativeLoaderTest {
    @Test
    fun resolvesAllSupportedJvmPlatforms() {
        assertEquals("macos-arm64", SudachiNativeLoader.resolvePlatform("Mac OS X", "aarch64")?.platformKey)
        assertEquals("macos-x64", SudachiNativeLoader.resolvePlatform("Mac OS X", "x86_64")?.platformKey)
        assertEquals("linux-x64", SudachiNativeLoader.resolvePlatform("Linux", "amd64")?.platformKey)
        assertEquals("linux-arm64", SudachiNativeLoader.resolvePlatform("Linux", "aarch64")?.platformKey)
        assertEquals("windows-x64", SudachiNativeLoader.resolvePlatform("Windows 11", "amd64")?.platformKey)
        assertNull(SudachiNativeLoader.resolvePlatform("Solaris", "sparc"))
    }

    @Test
    fun missingArtifactErrorNamesExpectedMavenModule() {
        val spec = SudachiNativeLoader.PlatformSpec("linux-arm64", "libsudachi_kmp.so")
        val error = SudachiNativeLoader.buildMissingArtifactException(spec)
        val message = error.message.orEmpty()
        assertTrue(message.contains("io.github.eoinfogarty:sudachi-kmp-natives-linux-arm64"))
        assertTrue(message.contains("sudachi-kmp-natives-all"))
        assertTrue(message.contains(SudachiNativeLoader.NATIVE_PATH_PROPERTY))
    }

    @Test
    fun extractsClasspathNativeResourceToHashKeyedCacheAndValidatesChecksum() {
        val spec = SudachiNativeLoader.PlatformSpec("linux-x64", "libsudachi_kmp.so")
        val payload = "mock-native-binary-content".encodeToByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(payload)
            .joinToString("") { "%02x".format(it) }

        val hitCount = intArrayOf(0)
        val loader = object : ClassLoader(null) {
            override fun getResourceAsStream(name: String): InputStream? = when (name) {
                spec.resourcePath -> {
                    hitCount[0] += 1
                    ByteArrayInputStream(payload)
                }
                "${spec.resourcePath}.sha256" -> ByteArrayInputStream("$sha\n".encodeToByteArray())
                else -> null
            }
        }

        val cacheDir = Files.createTempDirectory("sudachi-loader-test")
        try {
            val extracted = SudachiNativeLoader.extractFromClasspathIfPresent(spec, loader, cacheDir)
            assertNotNull(extracted)
            assertTrue(Files.isRegularFile(extracted))
            assertContentEquals(payload, Files.readAllBytes(extracted))
            assertEquals(1, hitCount[0])

            // Warm lookup must hit the cached file via .sha256 without reading the binary stream again.
            val cachedAgain = SudachiNativeLoader.extractFromClasspathIfPresent(spec, loader, cacheDir)
            assertEquals(extracted, cachedAgain)
            assertEquals(1, hitCount[0])

            // Truncated cache entry must be rejected and re-extracted atomically.
            Files.write(extracted, byteArrayOf(payload[0]))
            val repairedTruncated = SudachiNativeLoader.extractFromClasspathIfPresent(spec, loader, cacheDir)
            assertEquals(extracted, repairedTruncated)
            assertContentEquals(payload, Files.readAllBytes(repairedTruncated))
            assertEquals(2, hitCount[0])

            // Same-size corrupted cache entry must also be rejected and re-extracted atomically.
            val tampered = payload.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
            Files.write(extracted, tampered)
            val repairedCorrupt = SudachiNativeLoader.extractFromClasspathIfPresent(spec, loader, cacheDir)
            assertEquals(extracted, repairedCorrupt)
            assertContentEquals(payload, Files.readAllBytes(repairedCorrupt))
            assertEquals(3, hitCount[0])

            val corruptLoader = object : ClassLoader(null) {
                override fun getResourceAsStream(name: String): InputStream? = when (name) {
                    spec.resourcePath -> ByteArrayInputStream(payload)
                    "${spec.resourcePath}.sha256" -> ByteArrayInputStream("0".repeat(64).encodeToByteArray())
                    else -> null
                }
            }
            assertFailsWith<SudachiException> {
                SudachiNativeLoader.extractFromClasspathIfPresent(spec, corruptLoader, cacheDir)
            }
        } finally {
            cacheDir.toFile().deleteRecursively()
        }
    }
}
