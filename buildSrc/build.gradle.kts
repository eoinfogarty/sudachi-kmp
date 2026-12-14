plugins {
    `embedded-kotlin`
    `java-gradle-plugin`
}

repositories {
    mavenCentral()
}

// Use the same plugin sources in local examples and the Maven publication.
kotlin.sourceSets.main { kotlin.srcDir("../sudachi-gradle-plugin/src/main/kotlin") }

gradlePlugin {
    plugins.create("sudachi") {
        id = "io.github.eoinfogarty.sudachi"
        implementationClass = "ie.redstar.sudachi.gradle.SudachiPlugin"
    }
}

tasks.processResources {
    from("../gradle/dictionary-manifest.json") { into("ie/redstar/sudachi/gradle") }
}
