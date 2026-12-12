import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import java.util.zip.ZipFile

plugins {
    `java-library`
    alias(libs.plugins.vanniktech.maven.publish)
}

val nativePlatform = "macos-arm64"
val nativeLibName = "libsudachi_kmp.dylib"
val nativeDir = rootProject.layout.buildDirectory.dir("native/jvm/$nativePlatform")
val requireNatives = providers.gradleProperty("sudachi.requireNatives")
    .map { it.toBoolean() }
    .getOrElse(false)

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.named<ProcessResources>("processResources") {
    val dirFile = nativeDir.get().asFile
    doFirst {
        if (requireNatives && !dirFile.resolve(nativeLibName).isFile) {
            throw GradleException(
                "Missing native library for $nativePlatform at ${dirFile.resolve(nativeLibName).absolutePath}"
            )
        }
    }
    from(nativeDir) {
        include(nativeLibName, "$nativeLibName.sha256")
        into("ie/redstar/sudachi/native/$nativePlatform")
    }
}

tasks.register("verifyNativeJar") {
    group = "verification"
    dependsOn(tasks.named("jar"))
    val jarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    doLast {
        val archive = jarFile.get().asFile
        check(archive.isFile) { "Missing JAR: ${archive.absolutePath}" }
        val libEntry = "ie/redstar/sudachi/native/$nativePlatform/$nativeLibName"
        val shaEntry = "$libEntry.sha256"
        ZipFile(archive).use { zip ->
            check(zip.getEntry(libEntry) != null) { "Missing $libEntry in ${archive.name}" }
            check(zip.getEntry(shaEntry) != null) { "Missing $shaEntry in ${archive.name}" }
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
    configure(JavaLibrary(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Empty()))
    pom {
        name.set("sudachi-kmp-natives-$nativePlatform")
        description.set("Native JNI binary for sudachi-kmp on $nativePlatform")
    }
}
