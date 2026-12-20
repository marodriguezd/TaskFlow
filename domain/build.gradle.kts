plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
}

// domain: the task/history model and user preferences. May only use java.*
// and taskflow.util (AGENTS.md §3).

dependencies {
    implementation(project(":util"))

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.assertj.core)
}
