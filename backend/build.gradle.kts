import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component
import org.gradle.api.plugins.JavaPluginExtension

buildscript {
    configurations.classpath { resolutionStrategy.activateDependencyLocking() }
    // Raise plugin-internal dependencies that have known advisories (versions in the catalog).
    dependencies { constraints { classpath(libs.guava); classpath(libs.commons.lang3) } }
}
plugins {
    base
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.cyclonedx) // TECHNOLOGY-010: direct SBOM per project, aggregate at root
}
allprojects { group = "net.liqidator.app"; version = "0.1.0-SNAPSHOT" }
val javaVersion = libs.versions.java.get().toInt()
allprojects {
    dependencyLocking { lockAllConfigurations() }
    // A lenient SBOM silently drops what did not resolve, e.g. a dependency missing from the lock state.
    tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
        failOnUnresolvedDependencies = true
        if (project.path.startsWith(":apps:")) projectType = Component.Type.APPLICATION // deployables (TECHNOLOGY-013)
    }
    tasks.register("resolveAndLockAll") {
        notCompatibleWithConfigurationCache("resolves configurations at execution time")
        doFirst { require(gradle.startParameter.isWriteDependencyLocks) { "run with --write-locks" } }
        doLast { configurations.filter { it.isCanBeResolved }.forEach { it.resolve() } }
    }
}
subprojects {
    if (path != ":platform") {
        apply(plugin = "java-library")
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
            toolchain.vendor.set(JvmVendorSpec.ADOPTIUM)
        }
        dependencies {
            add("implementation", platform(project(":platform")))
            add("testImplementation", platform(project(":platform")))
        }
        tasks.withType<Test>().configureEach { useJUnitPlatform() }
    }
}

// Lock state is a strict constraint, so a catalog downgrade is silently ignored without this check.
val catalog = the<VersionCatalogsExtension>().named("libs")
val verifyLocksMatchCatalog = tasks.register("verifyLocksMatchCatalog") {
    group = "verification"
    // Lock files are rewritten only after the build, so checking them during --write-locks always sees the old state.
    onlyIf { !gradle.startParameter.isWriteDependencyLocks }
    val pinned = catalog.libraryAliases.map { catalog.findLibrary(it).get().get() }
        .filter { !it.versionConstraint.requiredVersion.isEmpty() }
        .associate { it.module.toString() to it.versionConstraint.requiredVersion } +
        catalog.pluginAliases.map { catalog.findPlugin(it).get().get() }
            .associate { "${it.pluginId}:${it.pluginId}.gradle.plugin" to it.version.requiredVersion }
    val lockFiles = fileTree(rootDir) { include("**/*gradle.lockfile") }
    doLast {
        val stale = lockFiles.files.flatMap { file ->
            file.readLines().filter { !it.startsWith("#") && !it.startsWith("empty=") }.mapNotNull { line ->
                val gav = line.substringBefore('=')
                val expected = pinned[gav.substringBeforeLast(':')]
                if (expected == null || gav.substringAfterLast(':') == expected) null
                else "${file.relativeTo(rootDir)}: $gav, catalog says $expected"
            }
        }
        if (stale.isNotEmpty()) throw GradleException("Lock state does not match the catalog; re-lock:\n" + stale.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyLocksMatchCatalog) }
tasks.named("build") { dependsOn(tasks.named("cyclonedxBom")) }
