plugins {
    application
    java
    jacoco
    alias(libs.plugins.openjfx.javafx)
    alias(libs.plugins.spotless)
}

group = "com.marodriguezd.taskflow"
version = "1.1.1"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

// libs.versions.javafx is a version GROUP (the javafx-plugin version shares its
// prefix), so the javafx version itself is reached via asProvider().
val javafxVersion = libs.versions.javafx.asProvider().get()

javafx {
    version = javafxVersion
    modules("javafx.controls", "javafx.fxml", "javafx.media", "javafx.graphics")
}

dependencies {
    // SQLite local persistence
    implementation(libs.sqlite.jdbc)

    // Logging: SLF4J + Logback
    implementation(libs.slf4j.api)
    implementation(libs.logback.classic)

    // Jackson for legacy JSON migration & config
    implementation(libs.jackson.databind)
    implementation(libs.jackson.datatype.jsr310)

    // Testing
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.assertj.core)
}

application {
    // Non-modular project (no module-info.java): intentionally no mainModule — setting an
    // empty/invalid module name makes the :run task fail with "Module  not found".
    // TaskFlowLauncher (a plain class, not an Application subclass) starts JavaFX reliably
    // from the classpath; jpackage passes --main-class explicitly.
    mainClass.set("com.marodriguezd.taskflow.TaskFlowLauncher")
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
    finalizedBy(tasks.jacocoTestReport)
    testLogging {
        events("passed", "skipped", "failed")
    }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jacocoTestCoverageVerification {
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

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.named("build") {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

spotless {
    java {
        googleJavaFormat(libs.versions.google.java.format.get()).aosp()
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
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

tasks.named("spotlessCheck").configure {
    mustRunAfter(tasks.named("verifyGuardrails"), tasks.named("verifyManualRefs"))
}

tasks.named("test").configure {
    mustRunAfter(tasks.named("spotlessCheck"))
}

tasks.register("gauntlet") {
    group = "verification"
    description = "The full verification gauntlet (AGENTS.md): guardrails, manual refs, Spotless, lint-as-errors compile, full test suite, coverage gate."
    dependsOn(
        tasks.named("verifyGuardrails"),
        tasks.named("verifyManualRefs"),
        tasks.named("spotlessCheck"),
        tasks.named("test"),
        tasks.jacocoTestCoverageVerification
    )
}

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to "com.marodriguezd.taskflow.TaskFlowLauncher",
            "Implementation-Title" to "TaskFlow",
            "Implementation-Version" to project.version,
            "Implementation-License" to "GPL-3.0-only"
        )
    }
}
// ─────────────────────────────────────────────
// Native Packaging via jpackage
// ─────────────────────────────────────────────
//
// Configuration-cache discipline (skills/gradle-best-practices:
// use_configuration_cache + avoid_provider_get_outside_task_action): the
// packaging tasks resolve NOTHING at configuration time. Providers are
// captured as values during configuration and only resolved (.get())
// inside doFirst, i.e. inside the task action, and the Exec command line
// is assembled there too. Only plain values (String, File, Boolean) and
// providers cross into the actions — never Project, layout or tasks.

// OS detection on the public Java API only (org.gradle.internal.os.OperatingSystem is an
// internal Gradle API; skills/gradle-best-practices: do_not_use_internal_apis).
val osName = System.getProperty("os.name").lowercase()
val isWindowsOs = osName.startsWith("windows")
val isMacOs = osName.contains("mac")
val isLinuxOs = osName.contains("linux")

tasks.register<Exec>("jpackageImage") {
    group = "distribution"
    description = "Builds a standalone application image using jpackage with bundled Java runtime."
    dependsOn(tasks.installDist)

    val inputDir = layout.buildDirectory.dir("install/${project.name}/lib")
    val outputDir = layout.buildDirectory.dir("dist")
    val launcher = javaToolchains.launcherFor(java.toolchain)
    val jarFileName = tasks.jar.flatMap { it.archiveFileName }
    val appVersion = project.version.toString()
    // Task-local copy: referencing the script-level val from inside doFirst would
    // capture the script object, which the configuration cache cannot serialize.
    val winOs = isWindowsOs
    val iconPath = when {
        isWindowsOs -> file("assets/taskflow.ico").absolutePath
        isMacOs -> file("assets/taskflow.icns").absolutePath
        else -> file("assets/TaskFlow.png").absolutePath
    }

    doFirst {
        val javaHome = launcher.get().metadata.installationPath.asFile.absolutePath
        val jpackageBin = if (winOs) "$javaHome/bin/jpackage.exe" else "$javaHome/bin/jpackage"
        outputDir.get().asFile.mkdirs()
        outputDir.get().dir("TaskFlow").asFile.deleteRecursively()
        commandLine(
            jpackageBin,
            "--type", "app-image",
            "--name", "TaskFlow",
            "--app-version", appVersion,
            "--vendor", "TaskFlow",
            "--input", inputDir.get().asFile.absolutePath,
            "--main-jar", jarFileName.get(),
            "--main-class", "com.marodriguezd.taskflow.TaskFlowLauncher",
            "--dest", outputDir.get().asFile.absolutePath,
            "--icon", iconPath,
            "--java-options", "-Dfile.encoding=UTF-8"
        )
    }
}

val releaseStamp = tasks.register("releaseStamp") {
    group = "distribution"
    description =
            "Writes a RELEASE_VERSION stamp into build/dist so packaged artifacts carry verifiable provenance."
    // Capture at configuration time: resolving Task.project at execution time is deprecated
    // in Gradle 9 and will fail in Gradle 10.
    val stampedVersion = project.version.toString()
    val distDir = layout.buildDirectory.dir("dist")
    doLast {
        val distFile = distDir.get().asFile
        distFile.mkdirs()
        distFile.resolve("RELEASE_VERSION").writeText(stampedVersion + "\n")
        println("RELEASE_VERSION stamp written: $stampedVersion")
    }
}

// Linux: jpackage builds a plain app image, then tools/build-appimage.sh turns
// it into an x86_64 AppImage. The bundled runtime still relies on compatible Linux userspace
// and desktop/runtime libraries (no dpkg package integration is required).
if (isLinuxOs) {
    val appImageStagingDir = layout.buildDirectory.dir("dist/appimage-staging")
    val linuxInputDir = layout.buildDirectory.dir("install/${project.name}/lib")
    val distDir = layout.buildDirectory.dir("dist")
    val appVersion = project.version.toString()
    val appImageScript = file("tools/build-appimage.sh").absolutePath
    val appIcon = file("assets/TaskFlow.png").absolutePath

    val jpackageLinuxAppImage = tasks.register<Exec>("jpackageLinuxAppImage") {
        group = "distribution"
        description = "Builds the jpackage app image used as the source for the Linux AppImage package."
        dependsOn(tasks.installDist)

        val launcher = javaToolchains.launcherFor(java.toolchain)
        val jarFileName = tasks.jar.flatMap { it.archiveFileName }

        doFirst {
            appImageStagingDir.get().asFile.deleteRecursively()
            appImageStagingDir.get().asFile.mkdirs()
            val linuxJavaHome =
                    launcher.get().metadata.installationPath.asFile.absolutePath
            commandLine(
                "$linuxJavaHome/bin/jpackage",
                "--type", "app-image",
                "--name", "TaskFlow",
                "--app-version", appVersion,
                "--vendor", "TaskFlow",
                "--input", linuxInputDir.get().asFile.absolutePath,
                "--main-jar", jarFileName.get(),
                "--main-class", "com.marodriguezd.taskflow.TaskFlowLauncher",
                "--dest", appImageStagingDir.get().asFile.absolutePath,
                "--icon", appIcon,
                "--java-options", "-Dfile.encoding=UTF-8"
            )
        }
    }

    tasks.register<Exec>("jpackagePackage") {
        group = "distribution"
        description = "Builds the native Linux package: a portable .AppImage with a bundled Java runtime."
        dependsOn(tasks.installDist)
        dependsOn(jpackageLinuxAppImage)
        finalizedBy(releaseStamp)

        doFirst {
            distDir.get().asFile.mkdirs()
            commandLine(
                "bash",
                appImageScript,
                appImageStagingDir.get().dir("TaskFlow").asFile.absolutePath,
                distDir
                    .get()
                    .asFile
                    .resolve("TaskFlow-$appVersion-x86_64.AppImage")
                    .absolutePath
            )
        }
    }
} else {
    tasks.register<Exec>("jpackagePackage") {
        group = "distribution"
        description = "Builds native package (exe/msi on Windows, dmg on macOS)."
        dependsOn(tasks.installDist)
        finalizedBy(releaseStamp)

        val inputDir = layout.buildDirectory.dir("install/${project.name}/lib")
        val outputDir = layout.buildDirectory.dir("dist")
        val launcher = javaToolchains.launcherFor(java.toolchain)
        val jarFileName = tasks.jar.flatMap { it.archiveFileName }
        val appVersion = project.version.toString()
        // Task-local copy, as in jpackageImage above: no script-object capture in doFirst.
        val winOs = isWindowsOs
        val licensePath = file("LICENSE").absolutePath
        val iconPath = when {
            isWindowsOs -> file("assets/taskflow.ico").absolutePath
            else -> file("assets/taskflow.icns").absolutePath
        }

        doFirst {
            val javaHome = launcher.get().metadata.installationPath.asFile.absolutePath
            val jpackageBin = if (winOs) "$javaHome/bin/jpackage.exe" else "$javaHome/bin/jpackage"
            outputDir.get().asFile.mkdirs()

            val argsList = mutableListOf(
                jpackageBin,
                "--type", if (winOs) "msi" else "dmg",
                "--name", "TaskFlow",
                "--app-version", appVersion,
                "--vendor", "TaskFlow",
                "--input", inputDir.get().asFile.absolutePath,
                "--main-jar", jarFileName.get(),
                "--main-class", "com.marodriguezd.taskflow.TaskFlowLauncher",
                "--dest", outputDir.get().asFile.absolutePath,
                "--icon", iconPath,
                "--license-file", licensePath,
                "--java-options", "-Dfile.encoding=UTF-8"
            )

            if (winOs) {
                argsList.addAll(listOf(
                    "--win-shortcut",
                    "--win-menu"
                ))
            }

            commandLine(argsList)
        }
    }
}
