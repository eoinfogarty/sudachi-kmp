plugins {
    `embedded-kotlin`
}

repositories {
    mavenCentral()
}

// Use the same plugin sources in local examples and the Maven publication.
kotlin.sourceSets.main { kotlin.srcDir("../sudachi-gradle-plugin/src/main/kotlin") }

tasks.processResources {
    from("../gradle/dictionary-manifest.json") { into("ie/redstar/sudachi/gradle") }
}
