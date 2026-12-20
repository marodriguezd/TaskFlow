pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "taskflow"

// Layer modules (AGENTS.md §3): the root project carries shared settings and
// conventions only; all sources live in subprojects.
include("app", "domain", "persistence", "service", "ui", "util")
// The :app project keeps the product name: its JAR stays
// taskflow-<version>.jar, as the packaged-app tooling expects.
project(":app").name = "taskflow"
