plugins {
    java
    jacoco
    alias(libs.plugins.spotless)
}

// util: framework-free helpers (java.* only — AGENTS.md §3, enforced by the
// guardrails and now by this module's empty dependency list).

dependencies {
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.assertj.core)
}
