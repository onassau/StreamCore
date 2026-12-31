import java.io.File
val bench = File(System.getProperty("bench.dir")!!)
val mirror = "https://maven-central.storage-download.googleapis.com/maven2"
gradle.beforeSettings {
    pluginManagement.repositories.clear()
    pluginManagement.repositories { maven(mirror); google(); gradlePluginPortal() }
}
gradle.settingsEvaluated {
    dependencyResolutionManagement.repositories.clear()
    dependencyResolutionManagement.repositories { maven(mirror); google() }
}
gradle.beforeProject {
    if (path != ":app") return@beforeProject
    val project = this
    val sandbox = configurations.create("benchSandbox") { isTransitive = false }
    val files = tasks.register("benchSandboxFiles", Sync::class.java) { from(sandbox); into(layout.buildDirectory.dir("robolectric")) }
    afterEvaluate {
        tasks.withType(Test::class.java).configureEach {
            dependsOn(files); outputs.upToDateWhen { false }; maxHeapSize = "3g"; forkEvery = 1; maxParallelForks = 1
            testLogging.showStandardStreams = true
            for (k in listOf("bench.scale","bench.db")) System.getProperty(k)?.let { systemProperty(k, it) }
            systemProperty("robolectric.offline", "true")
            systemProperty("robolectric.dependency.dir", project.layout.buildDirectory.dir("robolectric").get().asFile.path)
        }
    }
    apply(mapOf("from" to "$bench/android.gradle"))
}
