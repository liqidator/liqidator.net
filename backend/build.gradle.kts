import com.github.jk1.license.License
import com.github.jk1.license.LicenseReportExtension
import com.github.jk1.license.ProjectData
import com.github.jk1.license.filter.DependencyFilter
import com.github.jk1.license.filter.LicenseBundleNormalizer
import com.github.jk1.license.render.CsvReportRenderer
import com.github.jk1.license.render.ReportRenderer
import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component
import org.gradle.api.plugins.JavaPluginExtension
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

buildscript {
    configurations.classpath { resolutionStrategy.activateDependencyLocking() }
    // Raise plugin-internal dependencies that have known advisories (versions in the catalog).
    dependencies { constraints { classpath(libs.guava); classpath(libs.commons.lang3) } }
}
plugins {
    base
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.cyclonedx) // TECHNOLOGY-010: direct SBOM per project, aggregate at root
    alias(libs.plugins.license.report) // ARCHITECTURE-010, TECHNOLOGY-015: license gate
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

// Allowed Gradle project edges, encoding only what the ADRs state.
val forbiddenBcEdges = setOf(":bc:users" to ":bc:identity")              // IDENTITY-005
fun edgeAllowed(from: String, to: String) = when {
    to == ":platform" || to.startsWith(":contracts:") -> true            // TECHNOLOGY-002, -008
    to.startsWith(":apps:") -> false                                     // deployables are never libraries
    from.startsWith(":bc:") -> to.startsWith(":bc:") && (from to to) !in forbiddenBcEdges // ARCHITECTURE-006
    from.startsWith(":bff:") || from == ":apps:bff-app" -> to.startsWith(":bff:")         // ARCHITECTURE-006
    from == ":apps:core-app" -> to.startsWith(":bc:")                    // ARCHITECTURE-007
    else -> false                                                        // new project kinds need a rule first
}
fun edgeAdr(from: String, to: String) = when {
    (from to to) in forbiddenBcEdges -> "IDENTITY-005"
    from == ":apps:core-app" || to.startsWith(":apps:") -> "ARCHITECTURE-007"
    else -> "ARCHITECTURE-006"
}
val verifyProjectGraph = tasks.register("verifyProjectGraph") {
    group = "verification"
    notCompatibleWithConfigurationCache("reads every project's declared dependencies")
    doLast {
        // Root is excluded: it holds no code, and the CycloneDX aggregate depends on every project from there.
        val edges = rootProject.subprojects.flatMap { p ->
            p.configurations.flatMap { it.dependencies.withType<ProjectDependency>() }.map { p.path to it.path }
        }.toSet()
        val problems = edges.filterNot { (from, to) -> edgeAllowed(from, to) }.map { (from, to) -> "$from -> $to (${edgeAdr(from, to)})" } +
            rootProject.allprojects.filterNot { it.projectDir.startsWith(rootDir) }.map { "${it.path} lies outside ${rootDir} (ARCHITECTURE-008)" }
        if (problems.isNotEmpty()) throw GradleException("Forbidden project structure:\n" + problems.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyProjectGraph) }

// ARCHITECTURE-004: each project's Java sources stay in its own package root.
fun packageAllowed(project: String, file: String, bcs: List<String>) = when {
    project.startsWith(":bc:") -> file.startsWith("net/liqidator/app/core/${project.removePrefix(":bc:")}/")
    project.startsWith(":bff:") || project == ":apps:bff-app" -> file.startsWith("net/liqidator/app/bff/")
    project == ":apps:core-app" -> file.startsWith("net/liqidator/app/core/") && bcs.none { file.startsWith("net/liqidator/app/core/$it/") }
    else -> false                                                        // no Java sources expected elsewhere
}
val verifyPackageLayout = tasks.register("verifyPackageLayout") {
    group = "verification"
    notCompatibleWithConfigurationCache("reads every project's source tree")
    doLast {
        val bcs = rootProject.allprojects.map { it.path }.filter { it.startsWith(":bc:") }.map { it.removePrefix(":bc:") }
        val misplaced = rootProject.allprojects.flatMap { p ->
            val src = p.file("src")
            p.fileTree(src) { include("*/java/**/*.java") }.files.mapNotNull { f ->
                val rel = f.relativeTo(src).invariantSeparatorsPath
                val dir = rel.split('/').drop(2).dropLast(1).joinToString("/") + "/"
                // shortcut: first package line by regex, no comment or string parsing; upgrade if a source embeds one before it
                val declared = Regex("""(?m)^\s*package\s+([\w.]+)\s*;""").find(f.readText())?.groupValues?.get(1)?.replace('.', '/')?.plus("/")
                when {
                    !packageAllowed(p.path, dir, bcs) -> "${p.path}: src/$rel"
                    declared == null -> "${p.path}: src/$rel (no package declaration)"
                    declared != dir -> "${p.path}: src/$rel (declares package ${declared.removeSuffix("/").replace('/', '.')}, folder is ${dir.removeSuffix("/").replace('/', '.')})"
                    else -> null
                }
            }
        }
        if (misplaced.isNotEmpty()) throw GradleException("Java sources outside their package root (ARCHITECTURE-004):\n" + misplaced.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyPackageLayout) }
tasks.named("build") { dependsOn(tasks.named("cyclonedxBom")) }

// ARCHITECTURE-010, TECHNOLOGY-015: every configuration of every project, plus the plugin classpath, must carry
// an allowlisted license or a human approval. Only our bundle normalizes names: an unknown name fails closed.
// Policy: only licenses declared in a POM count: the module's own POM, else the NEAREST ancestor POM that declares any.
// Jar manifests and bundled LICENSE/NOTICE/README files are ignored: they may merely mention another license.
// jk1 3.1.6 merges the POM chain (all ancestors when the own POM declares none), so the chain is re-read here.
class DeclaredPomLicensesOnly(private val gradleUserHome: File) : DependencyFilter {
    private val cache = HashMap<String, List<License>?>()
    // Reads the Gradle cache directly: a resolution query would hit POMs missing from verification-metadata.xml.
    // shortcut: jk1 has already fetched every POM it needed; a POM absent from the cache leaves jk1's result untouched
    private fun pomFile(g: String, a: String, v: String) =
        File(gradleUserHome, "caches/modules-2/files-2.1/$g/$a/$v").walk().firstOrNull { it.name == "$a-$v.pom" }
    private fun child(e: Element, tag: String) = (0 until e.childNodes.length).map { e.childNodes.item(it) }
        .filterIsInstance<Element>().filter { it.tagName == tag }
    private fun text(e: Element, tag: String) = child(e, tag).firstOrNull()?.textContent?.trim()
    // null: POM not resolvable. An unresolvable parent ends the chain with no licenses (fails closed).
    private fun declared(g: String, a: String, v: String): List<License>? = cache.getOrPut("$g:$a:$v") {
        val file = pomFile(g, a, v) ?: return@getOrPut null
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val own = child(root, "licenses").flatMap { child(it, "license") }
            .map { License(text(it, "name"), text(it, "url")) }
        val parent = child(root, "parent").firstOrNull()
        if (own.isNotEmpty() || parent == null) own
        else declared(text(parent, "groupId")!!, text(parent, "artifactId")!!, text(parent, "version")!!) ?: emptyList()
    }
    override fun filter(data: ProjectData): ProjectData {
        data.configurations.forEach { c -> c.dependencies.forEach { m ->
            m.manifests.clear(); m.licenseFiles.clear()
            val licenses = declared(m.group, m.name, m.version) ?: return@forEach
            val poms = m.poms.toList()
            m.poms.clear()
            poms.forEach { it.licenses = licenses.toMutableSet() }
            m.poms.addAll(poms)
        } }
        return data
    }
}
licenseReport {
    projects = allprojects.toTypedArray()
    buildScriptProjects = arrayOf(project)
    configurations = LicenseReportExtension.ALL
    unionParentPomLicenses = false // jk1's own union is off; DeclaredPomLicensesOnly applies the nearest-declaring-POM rule
    filters = arrayOf<DependencyFilter>(
        DeclaredPomLicensesOnly(gradle.gradleUserHomeDir), // before the normalizer
        LicenseBundleNormalizer(file("config/licenses/license-normalizer-bundle.json").path, false))
    renderers = arrayOf<ReportRenderer>(CsvReportRenderer()) // typed: checkLicense appends its JSON renderer
    allowedLicensesFile = file("config/licenses/allowed-licenses.json")
}
// Gradle fingerprints filters by class name only, not their code: bump this when DeclaredPomLicensesOnly or the filters change.
tasks.named("generateLicenseReport") { inputs.property("licensePolicyVersion", "3") }
// Every module on the locked plugin classpath must appear in the license report (ARCHITECTURE-010: plugins too).
val verifyPluginLicenseCoverage = tasks.register("verifyPluginLicenseCoverage") {
    group = "verification"
    dependsOn("generateLicenseReport")
    val lock = file("buildscript-gradle.lockfile")
    val report = file("${licenseReport.absoluteOutputDir}/licenses.csv")
    doLast {
        val reported = report.readLines().drop(1).map { it.substringBefore(',').trim('"') }.toSet()
        val missing = lock.readLines().filter { !it.startsWith("#") && !it.startsWith("empty=") }
            .map { it.substringBefore('=') }.filter { it !in reported }
        if (missing.isNotEmpty()) throw GradleException("Plugin classpath modules missing from the license report:\n" + missing.joinToString("\n"))
    }
}

// ARCHITECTURE-010 "Record license evidence": the report is kept in docs and must match the resolved graph.
val licenseCsv = file("${licenseReport.absoluteOutputDir}/licenses.csv")
val licenseInventory = file("../docs/licenses/inventory.csv")
tasks.register("updateLicenseInventory") {
    dependsOn("generateLicenseReport")
    doLast { licenseCsv.copyTo(licenseInventory, overwrite = true) }
}
val verifyLicenseInventory = tasks.register("verifyLicenseInventory") {
    group = "verification"
    dependsOn("generateLicenseReport")
    mustRunAfter("updateLicenseInventory")
    doLast {
        if (!licenseInventory.exists() || licenseInventory.readText() != licenseCsv.readText())
            throw GradleException("docs/licenses/inventory.csv does not match the license report; run ./gradlew updateLicenseInventory")
    }
}
// ARCHITECTURE-010, TECHNOLOGY-015: on demand, never part of check/build. Run before dependency changes land and before a release.
tasks.register("licenseGate") {
    group = "verification"
    description = "Verifies licenses, plugin license coverage and the license inventory (not part of build)"
    dependsOn("checkLicense", verifyPluginLicenseCoverage, verifyLicenseInventory)
}

// TECHNOLOGY-008, ARCHITECTURE-011: buf lint and breaking-change check of the proto contracts against main.
// buf 1.76.0 (Apache-2.0), pinned by digest (TECHNOLOGY-010); needs Docker. Repo mounted read-only.
val bufImage = "bufbuild/buf@sha256:d81ef436d89faaffda2f5241ebccc9e4a5a9c3aed626a2dab1a54086b01487ed"
fun bufCommand(vararg args: String) = listOf("docker", "run", "--rm", "-e", "BUF_CACHE_DIR=/tmp/buf",
    "-v", "${rootDir.parentFile.absolutePath}:/w:ro", "-w", "/w/contracts/integration/proto", bufImage) + args
val verifyProtoLint = tasks.register<Exec>("verifyProtoLint") { commandLine(bufCommand("lint")) }
val verifyProtoBreaking = tasks.register<Exec>("verifyProtoBreaking") {
    commandLine(bufCommand("breaking", "--against", "/w/.git#branch=main,subdir=contracts/integration/proto"))
}
val verifyProtoContracts = tasks.register("verifyProtoContracts") {
    group = "verification"
    description = "buf lint and buf breaking against main for contracts/integration/proto"
    dependsOn(verifyProtoLint, verifyProtoBreaking)
}
tasks.named("check") { dependsOn(verifyProtoContracts) }
