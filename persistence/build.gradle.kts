plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
}

// persistence: SQLite repositories and DatabaseManager. No JavaFX dependency
// exists here — the §3 boundary is now a compile boundary.

dependencies {
    implementation(project(":domain"))
    implementation(project(":util"))

    // SQLite local persistence
    implementation(libs.sqlite.jdbc)

    // Logging: SLF4J + Logback
    implementation(libs.slf4j.api)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.logback.classic)
    testImplementation(libs.assertj.core)
}
