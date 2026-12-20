plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
    alias(libs.plugins.openjfx.javafx)
}

// service: task/timer/platform/sound services over the persistence
// interfaces. JavaFX is limited to SoundService (AGENTS.md §3); the only
// JavaFX module needed here is media (Platform comes with graphics).

javafx {
    // libs.versions.javafx is a version GROUP (javafx-plugin shares its
    // prefix), so the version itself is read via asProvider().
    version = libs.versions.javafx.asProvider().get()
    modules("javafx.media")
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":persistence"))

    // Logging
    implementation(libs.slf4j.api)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.logback.classic)
    testImplementation(libs.assertj.core)
}
