import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar

plugins {
    `java-library`
    alias(libs.plugins.vanniktech.maven.publish)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(project(":natives:macos-arm64"))
    api(project(":natives:macos-x64"))
    api(project(":natives:linux-x64"))
    api(project(":natives:linux-arm64"))
    api(project(":natives:windows-x64"))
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
        name.set("sudachi-kmp-natives-all")
        description.set("Convenience meta-artifact pulling all JVM native binaries for sudachi-kmp")
    }
}
