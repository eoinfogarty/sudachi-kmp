#!/usr/bin/env bash
# Resolve the published marker and plugin in a build that cannot see buildSrc.
set -euo pipefail

version=$(sed -n 's/^VERSION_NAME=//p' gradle.properties)
consumer=build/plugin-consumer
mkdir -p "$consumer"
cat > "$consumer/settings.gradle" <<'GRADLE'
pluginManagement {
    repositories { maven { url = uri('../smoke-maven-repo') } }
}
GRADLE
cat > "$consumer/build.gradle" <<GRADLE
plugins {
    id 'java'
    id 'io.github.eoinfogarty.sudachi' version '$version'
}
GRADLE

# The JVM tests have already populated the verified cache.
./gradlew -p "$consumer" --offline --configuration-cache processResources
gzip -dc "$consumer/build/resources/main/system.dic.gz" | cmp - build/test-dictionary/system.dic
