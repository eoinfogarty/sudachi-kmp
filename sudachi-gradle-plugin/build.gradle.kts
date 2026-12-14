import com.vanniktech.maven.publish.GradlePlugin

plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-gradle-plugin`
    alias(libs.plugins.vanniktech.maven.publish)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

dependencies {
    compileOnly(kotlin("stdlib"))
}

gradlePlugin {
    plugins.create("sudachi") {
        id = "io.github.eoinfogarty.sudachi"
        implementationClass = "ie.redstar.sudachi.gradle.SudachiPlugin"
        displayName = "Sudachi dictionary"
        description = "Prepares SudachiDict core for sudachi-kmp applications."
    }
}

tasks.processResources {
    from(rootProject.file("gradle/dictionary-manifest.json")) { into("ie/redstar/sudachi/gradle") }
}

mavenPublishing {
    publishToMavenCentral()
    if (providers.gradleProperty("signingInMemoryKey").isPresent ||
        providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey").isPresent ||
        providers.gradleProperty("signing.keyId").isPresent
    ) {
        signAllPublications()
    }
    configure(GradlePlugin())
    pom {
        name.set("Sudachi dictionary Gradle plugin")
        description.set("Prepares SudachiDict core for sudachi-kmp applications.")
    }
}

publishing.repositories.maven {
    name = "smokeRepo"
    url = rootProject.layout.buildDirectory.dir("smoke-maven-repo").get().asFile.toURI()
}
