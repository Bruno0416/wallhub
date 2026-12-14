pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// Technical root name: product-agnostic (ADR-0023).
rootProject.name = "android"

include(":app")

// Extracted libraries, consumed from git submodules pinned to an exact commit (ADR-0028,
// docs/architecture/library-integration.md). Gradle substitutes their coordinates with these builds.
val libraryBuilds = listOf("fluent-icons-compose", "expressive-motion-compose")

// An included Android build reads the SDK location from its own local.properties (or ANDROID_HOME).
// Mirror this build's sdk.dir there; both repositories ignore local.properties.
val sdkDir: String? = file("local.properties").takeIf { it.isFile }
    ?.readLines()?.firstOrNull { it.startsWith("sdk.dir=") }?.removePrefix("sdk.dir=")

for (name in libraryBuilds) {
    val dir = file("../external/$name")
    require(dir.resolve("settings.gradle.kts").isFile) {
        "Submodule external/$name is missing: run `git submodule update --init --recursive`."
    }
    val props = dir.resolve("local.properties")
    if (sdkDir != null && System.getenv("ANDROID_HOME") == null) {
        val line = "sdk.dir=$sdkDir"
        if (!props.isFile || props.readText().trim() != line) props.writeText(line + "\n")
    }
    includeBuild(dir)
}
