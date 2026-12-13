pluginManagement { includeBuild("build-logic") }

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral() }
}

rootProject.name = "travel-platform"

// Every Java module is discovered automatically: any folder below these roots that has a
// build.gradle.kts becomes a Gradle project named after its folder (e.g. ":tenancy").
// Adding a service or a supplier connector therefore needs no edit here.
val moduleRoots = listOf("libs/java", "services", "connectors")
moduleRoots.map(::file).filter { it.isDirectory }.forEach { root ->
    root.walkTopDown()
        .maxDepth(3)
        .filter { it.isDirectory && File(it, "build.gradle.kts").isFile }
        .forEach { dir ->
            include(":${dir.name}")
            project(":${dir.name}").projectDir = dir
        }
}
