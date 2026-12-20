plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
}

// persistence: SQLite repositories, DatabaseManager and the legacy-data
// migrator. No JavaFX dependency exists here — the §3 boundary is now a
// compile boundary.

dependencies {
    implementation(project(":domain"))
    implementation(project(":util"))

    // SQLite local persistence
    implementation(libs.sqlite.jdbc)

    // Logging: SLF4J + Logback
    implementation(libs.slf4j.api)

    // Jackson for legacy JSON migration & config
    implementation(libs.jackson.databind)
    implementation(libs.jackson.datatype.jsr310)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.logback.classic)
    testImplementation(libs.assertj.core)
}
