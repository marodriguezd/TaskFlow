plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
    alias(libs.plugins.openjfx.javafx)
}

// ui: every window, dialog, view, theme and i18n bundle. Goes through the
// service layer and the persistence interfaces only (AGENTS.md §3).

javafx {
    // libs.versions.javafx is a version GROUP (javafx-plugin shares its
    // prefix), so the version itself is read via asProvider().
    version = libs.versions.javafx.asProvider().get()
    modules("javafx.controls", "javafx.fxml", "javafx.media", "javafx.graphics")
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":persistence"))
    implementation(project(":service"))
    implementation(project(":util"))

    // Logging
    implementation(libs.slf4j.api)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.logback.classic)
    testImplementation(libs.assertj.core)
}
