// Root build script: shared settings and conventions for the layer modules
// (AGENTS.md §3). The root project carries NO sources (gradle-best-practices:
// no_source_in_root); the modules are :util, :domain, :persistence, :service,
// :ui and :app, wired by project dependencies in that order.

plugins {
    jacoco
    // apply false: the plugins live in the modules; the root only needs their
    // types on its classpath to configure them in the subprojects block.
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.openjfx.javafx) apply false
}

subprojects {
    group = "com.marodriguezd.taskflow"
    version = "1.1.1"

    pluginManager.withPlugin("java") {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(21))
            }
        }
    }
    tasks.withType<JavaCompile> {
        options.encoding = "UTF-8"
        // Gauntlet standard (AGENTS.md): all lint warnings are errors. The two excluded
        // categories are pre-triaged noise (annotation processing; this-escape on the
        // JavaFX Application subclass pattern).
        options.compilerArgs.addAll(
            listOf("-Xlint:all", "-Xlint:-processing", "-Xlint:-this-escape", "-Werror")
        )
    }
    tasks.withType<Test> {
        useJUnitPlatform()
        testLogging {
            events("passed", "skipped", "failed")
        }
    }
    pluginManager.withPlugin("jacoco") {
        extensions.configure<JacocoPluginExtension> {
            toolVersion = libs.versions.jacoco.get()
        }
    }
    pluginManager.withPlugin("com.diffplug.spotless") {
        extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
            java {
                googleJavaFormat(libs.versions.google.java.format.get()).aosp()
                removeUnusedImports()
                trimTrailingWhitespace()
                endWithNewline()
            }
        }
    }
    // The gauntlet's order, enforced across modules: source guardrails and
    // manual references before formatting, formatting before tests. Wired
    // inside withPlugin: in this subprojects block the module's own plugins
    // have not been applied yet, so the tasks do not exist until then. Every
    // module applies java before spotless, so `test` exists at this point.
    pluginManager.withPlugin("com.diffplug.spotless") {
        tasks.named("spotlessCheck").configure {
            mustRunAfter(
                rootProject.tasks.named("verifyGuardrails"),
                rootProject.tasks.named("verifyManualRefs")
            )
        }
        tasks.named("test").configure {
            mustRunAfter(tasks.named("spotlessCheck"))
        }
    }
}

// ─────────────────────────────────────────────
// The Gauntlet (AGENTS.md): one verification command, identical locally and in CI.
// Order: source guardrails -> manual citations -> format -> compile (lint as
// errors, via the JavaCompile configuration above) -> full test suite -> coverage
// gate. CI runs `./gradlew gauntlet` on every PR (ci.yml) and before packaging a
// release (release.yml).
// ─────────────────────────────────────────────
tasks.register<Exec>("verifyGuardrails") {
    group = "verification"
    description = "Deterministic source guardrails: layering, OS confinement, dialog chrome, log privacy (tools/check_guardrails.py)."
    val python = if (System.getProperty("os.name").lowercase().startsWith("windows")) "python" else "python3"
    commandLine(python, file("tools/check_guardrails.py").absolutePath)
}

tasks.register<Exec>("verifyManualRefs") {
    group = "verification"
    description = "Every repository path cited in AGENTS.md/ABOUT.md must exist (tools/check_manual_refs.py)."
    val python = if (System.getProperty("os.name").lowercase().startsWith("windows")) "python" else "python3"
    commandLine(python, file("tools/check_manual_refs.py").absolutePath)
}

// Aggregated coverage over all modules, wired from their providers: each
// module's JaCoCo exec file and main class directory. (The
// jacoco-report-aggregation plugin's task is not visible at root evaluation
// time in this build, so the aggregation is explicit.)
val moduleTestExecFiles = subprojects.map { it.layout.buildDirectory.file("jacoco/test.exec") }
val moduleClassDirs = subprojects.map { it.layout.buildDirectory.dir("classes/java/main") }
val moduleSourceDirs = subprojects.map { it.layout.projectDirectory.dir("src/main/java") }

val jacocoAggregateReport = tasks.register<JacocoReport>("jacocoAggregateReport") {
    group = "verification"
    description = "Aggregated JaCoCo report over every module."
    dependsOn(subprojects.map { it.tasks.named("test") })
    executionData.setFrom(moduleTestExecFiles)
    classDirectories.setFrom(moduleClassDirs)
    sourceDirectories.setFrom(moduleSourceDirs)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// The coverage gate stays a single bundle rule over ALL modules' classes,
// exactly as it was over the single project before the decomposition.
val jacocoAggregateCoverageVerification =
    tasks.register<JacocoCoverageVerification>("jacocoAggregateCoverageVerification") {
        group = "verification"
        description = "Aggregated JaCoCo line-coverage gate over every module (bundle >= 0.45)."
        executionData.setFrom(jacocoAggregateReport.map { it.executionData })
        classDirectories.setFrom(jacocoAggregateReport.map { it.classDirectories })
        violationRules {
            rule {
                element = "BUNDLE"
                limit {
                    counter = "LINE"
                    value = "COVEREDRATIO"
                    minimum = "0.45".toBigDecimal()
                }
            }
        }
    }

tasks.register("gauntlet") {
    group = "verification"
    description = "The full verification gate (AGENTS.md): guardrails, manual refs, format, compile, tests, coverage."
    dependsOn(tasks.named("verifyGuardrails"), tasks.named("verifyManualRefs"))
    dependsOn(subprojects.map { it.tasks.named("spotlessCheck") })
    dependsOn(subprojects.map { it.tasks.named("test") })
    dependsOn(jacocoAggregateCoverageVerification)
}
