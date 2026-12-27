import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.SourceTask

buildscript {
    configurations.classpath { resolutionStrategy.activateDependencyLocking() }
    // Raise plugin-internal dependencies that have known advisories (versions in the catalog).
    dependencies { constraints { classpath(libs.commons.lang3) } }
}
plugins {
    base
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.protobuf) apply false // on the locked, verified root classpath; applied by :shared:contracts:*
    alias(libs.plugins.spring.javaformat) apply false // TECHNOLOGY-020; applied to every Java subproject below
}
allprojects { group = "app"; version = "0.1.0-SNAPSHOT" }
val javaVersion = libs.versions.java.get().toInt()
allprojects {
    dependencyLocking { lockAllConfigurations() }
    tasks.register("resolveAndLockAll") {
        notCompatibleWithConfigurationCache("resolves configurations at execution time")
        doFirst { require(gradle.startParameter.isWriteDependencyLocks) { "run with --write-locks" } }
        doLast { configurations.filter { it.isCanBeResolved }.forEach { it.resolve() } }
    }
}
subprojects {
    if (path != ":platform") {
        apply(plugin = "java-library")
        apply(plugin = "io.spring.javaformat")
        // Generated sources (protobuf) are not ours to format.
        tasks.withType<SourceTask>().matching { it.name.matches(Regex("(check)?[Ff]ormat(Main|Test)")) }.configureEach {
            exclude { it.file.invariantSeparatorsPath.contains("/build/generated/") }
        }
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
            toolchain.vendor.set(JvmVendorSpec.ADOPTIUM)
        }
        dependencies {
            add("implementation", platform(project(":platform")))
            add("testImplementation", platform(project(":platform")))
        }
        tasks.withType<Test>().configureEach { useJUnitPlatform() }
        // The configuration processor reads descriptions from Javadoc in the source. An incremental compile hands it an
        // unchanged properties record as bytecode, which drops them (ConfigurationMetadataTest), so compile fully.
        tasks.named<JavaCompile>("compileJava") { options.isIncremental = false }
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
// ARCHITECTURE-015: the BFF has no database, so it may not use the starters that need one.
val databaseStarters = setOf(":shared:libs:outbox-spring-boot-starter", ":shared:libs:idempotency-spring-boot-starter")
fun isBff(project: String) = project.startsWith(":bff:") || project == ":apps:bff-app"
fun edgeAllowed(from: String, to: String) = when {
    to == ":platform" -> true                                            // TECHNOLOGY-002
    to.startsWith(":apps:") -> false                                     // deployables are never libraries
    from == ":keycloak:extension" || to == ":keycloak:extension" -> false // TECHNOLOGY-027
    from.startsWith(":shared:contracts:") -> false                       // ARCHITECTURE-015
    from.startsWith(":shared:libs:") -> to.startsWith(":shared:libs:")   // ARCHITECTURE-015
    isBff(from) && to in databaseStarters -> false                       // ARCHITECTURE-015
    to.startsWith(":shared:contracts:") || to.startsWith(":shared:libs:") ->
        from.startsWith(":bc:") || isBff(from) || from == ":apps:core-app" // ARCHITECTURE-015
    from.startsWith(":bc:") -> to.startsWith(":bc:") && (from to to) !in forbiddenBcEdges // ARCHITECTURE-006
    isBff(from) -> to.startsWith(":bff:")                                // ARCHITECTURE-006
    from == ":apps:core-app" -> to.startsWith(":bc:")                    // ARCHITECTURE-007
    else -> false                                                        // new project kinds need a rule first
}
fun edgeAdr(from: String, to: String) = when {
    from == ":keycloak:extension" || to == ":keycloak:extension" -> "TECHNOLOGY-027"
    (from to to) in forbiddenBcEdges -> "IDENTITY-005"
    from.startsWith(":shared:") || to.startsWith(":shared:") -> "ARCHITECTURE-015"
    from == ":apps:core-app" || to.startsWith(":apps:") -> "ARCHITECTURE-007"
    else -> "ARCHITECTURE-006"
}
val verifyProjectGraph = tasks.register("verifyProjectGraph") {
    group = "verification"
    notCompatibleWithConfigurationCache("reads every project's declared dependencies")
    doLast {
        // Root is excluded: it holds no code.
        val edges = rootProject.subprojects.flatMap { p ->
            p.configurations.flatMap { it.dependencies.withType<ProjectDependency>() }.map { p.path to it.path }
        }.toSet()
        val problems = edges.filterNot { (from, to) -> edgeAllowed(from, to) }.map { (from, to) -> "$from -> $to (${edgeAdr(from, to)})" } +
            rootProject.allprojects.filterNot { it.projectDir.startsWith(rootDir) }.map { "${it.path} lies outside ${rootDir} (ARCHITECTURE-008)" }
        if (problems.isNotEmpty()) throw GradleException("Forbidden project structure:\n" + problems.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyProjectGraph) }

// ARCHITECTURE-004, -015: each project's Java sources stay in its own package root.
val starterName = Regex(":shared:libs:([a-z]+)-spring-boot-starter")
fun packageAllowed(project: String, file: String, bcs: List<String>) = when {
    project.startsWith(":bc:") -> file.startsWith("app/core/${project.removePrefix(":bc:")}/")
    project.startsWith(":bff:") || project == ":apps:bff-app" -> file.startsWith("app/bff/")
    project == ":apps:core-app" -> file.startsWith("app/core/") && bcs.none { file.startsWith("app/core/$it/") }
    project == ":keycloak:extension" -> file.startsWith("app/keycloak/")
    starterName.matches(project) -> file.startsWith("app/shared/${starterName.matchEntire(project)!!.groupValues[1]}/")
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

// TECHNOLOGY-019: prohibited Lombok usage. Lombok annotations have source retention, so this scans sources, not bytecode.
// shortcut: regex on source text (no comment/string parsing, fully qualified names not caught outside imports); upgrade if false hits or misses appear
val verifyLombokUsage = tasks.register("verifyLombokUsage") {
    group = "verification"
    notCompatibleWithConfigurationCache("reads every project's source tree")
    doLast {
        val everywhere = Regex("""@(lombok\.)?(SneakyThrows|Cleanup|Synchronized|UtilityClass)\b|\bimport\s+lombok\.(val|var|experimental\.var)\s*;""")
        val domain = Regex("""@(lombok\.)?(Data|Setter|Value|EqualsAndHashCode)\b""")
        val entity = Regex("""@(lombok\.)?(Data|EqualsAndHashCode)\b""")
        val violations = rootProject.allprojects.flatMap { p ->
            p.fileTree(p.file("src")) { include("**/*.java") }.files.flatMap { f ->
                val text = f.readText()
                val path = f.relativeTo(rootDir).invariantSeparatorsPath
                listOfNotNull(
                    "$path: SneakyThrows, Cleanup, Synchronized, UtilityClass and val/var are prohibited".takeIf { everywhere.containsMatchIn(text) },
                    "$path: Data, Setter, Value and EqualsAndHashCode are prohibited in ..domain..".takeIf { Regex("/app/core/[^/]+/domain/").containsMatchIn(path) && domain.containsMatchIn(text) },
                    "$path: Data and EqualsAndHashCode are prohibited on JPA entities".takeIf { Regex("""@(jakarta\.persistence\.)?Entity\b""").containsMatchIn(text) && entity.containsMatchIn(text) },
                )
            }
        }
        if (violations.isNotEmpty()) throw GradleException("Prohibited Lombok usage (TECHNOLOGY-019):\n" + violations.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyLombokUsage) }

// ARCHITECTURE-004: the name people see is written in gradle.properties only, so that renaming the product is one edit.
val verifyProductName = tasks.register("verifyProductName") {
    group = "verification"
    notCompatibleWithConfigurationCache("runs git")
    val name = providers.gradleProperty("productName").get()
    val repo = rootDir.parentFile
    doLast {
        // Finished plans and reviews keep the words of their time.
        val process = ProcessBuilder("git", "-C", repo.path, "grep", "--untracked", "-nIiF", name, "--", ".", ":!backend/gradle.properties",
            ":!docs/superpowers", ":!.claude/reviews", ":!.claude/retired").redirectErrorStream(true).start()
        val lines = process.inputStream.bufferedReader().readLines()
        if (process.waitFor() > 1) throw GradleException("git grep failed:\n" + lines.joinToString("\n")) // 1 means no match
        // The repository's address may contain the name: links have to open.
        val address = Regex("""https://github\.com/[\w.-]+/[\w.-]+""")
        val found = lines.filter { it.replace(address, "").contains(name, ignoreCase = true) }
        if (found.isNotEmpty()) throw GradleException("The product's name belongs only into gradle.properties (ARCHITECTURE-004):\n" + found.joinToString("\n"))
    }
}
tasks.named("check") { dependsOn(verifyProductName) }

// TECHNOLOGY-008, ARCHITECTURE-011: buf lint and breaking-change check of the proto contracts against main.
// buf 1.76.0, pinned by digest; needs Docker. Repo mounted read-only.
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

// TECHNOLOGY-026: the alert rules against made-up histories. Prometheus v3.17.0, pinned by digest like buf; same image as MetricsTest.
val prometheusImage = "prom/prometheus@sha256:a6f2ddb4d32d78318cb4b13444db5bc15121785be19b74599ae1067a9a20761c"
val verifyAlertRules = tasks.register<Exec>("verifyAlertRules") {
    group = "verification"
    description = "promtool tests of infra/monitoring"
    commandLine("docker", "run", "--rm", "-v", "${rootDir.parentFile.resolve("infra/monitoring").absolutePath}:/rules:ro", "-w", "/rules",
        "--entrypoint", "promtool", prometheusImage, "test", "rules", "outbox-alerts-test.yml")
}
tasks.named("check") { dependsOn(verifyAlertRules) }

// ARCHITECTURE-011: lint and breaking-change check of the public HTTP contracts in contracts/external against main.
// Redocly CLI 2.93.0 (MIT) and oasdiff v1.45.0 (Apache-2.0), pinned by digest; need Docker and git (like buf above).
val redoclyImage = "redocly/cli@sha256:2c27fb71165caf9d6d5ccbe85e04b25369da51adc44f41759f9e11259e8f6667"
val oasdiffImage = "tufin/oasdiff@sha256:735f2507ec8d680b28d4d156b1d6597165b7100bbad077c01e3c2bc8f39c4831"
val verifyHttpContracts = tasks.register("verifyHttpContracts") {
    group = "verification"
    description = "Redocly lint and oasdiff breaking-change check against main for contracts/external"
    notCompatibleWithConfigurationCache("runs docker and git")
    val repo = rootDir.parentFile
    val external = repo.resolve("contracts/external")
    doLast {
        fun run(vararg command: String): Pair<Int, String> {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            return process.waitFor() to output
        }
        fun runOrFail(what: String, vararg command: String) {
            val (code, output) = run(*command)
            logger.lifecycle(output.trimEnd())
            if (code != 0) throw GradleException("$what failed (exit $code)")
        }
        val specs = external.listFiles { f -> f.extension == "yaml" && !f.name.startsWith(".") && f.name != "redocly.yaml" }!!
            .sortedBy { it.name }
        specs.forEach { spec ->
            runOrFail("Redocly lint of ${spec.name}", "docker", "run", "--rm", "-v", "${external.absolutePath}:/spec:ro",
                "-w", "/spec", redoclyImage, "lint", "--config", "redocly.yaml", spec.name)
        }
        if (run("git", "-C", repo.path, "rev-parse", "--verify", "--quiet", "main").first != 0) {
            throw GradleException("Branch main not found: create it from origin/main (the CI workflow does)")
        }
        specs.forEach { spec ->
            val path = "contracts/external/${spec.name}"
            if (run("git", "-C", repo.path, "cat-file", "-e", "main:$path").first != 0) {
                logger.lifecycle("$path is not on main, breaking-change check skipped")
                return@forEach
            }
            val base = java.nio.file.Files.createTempDirectory("oasdiff-base").toFile()
            try {
                base.setReadable(true, false); base.setExecutable(true, false) // the container user is not ours
                val (code, content) = run("git", "-C", repo.path, "show", "main:$path")
                if (code != 0) throw GradleException("git show main:$path failed:\n$content")
                base.resolve(spec.name).apply { writeText(content); setReadable(true, false) }
                // Reviewed exceptions for an intended break; delete the file once the change is on main.
                val exceptions = if (external.resolve(".oasdiff-err-ignore.txt").exists())
                    arrayOf("--err-ignore", "/spec/.oasdiff-err-ignore.txt") else emptyArray()
                runOrFail("oasdiff breaking changes in ${spec.name}", "docker", "run", "--rm",
                    "-v", "${base.absolutePath}:/base:ro", "-v", "${external.absolutePath}:/spec:ro", oasdiffImage,
                    "breaking", "--fail-on", "ERR", *exceptions, "/base/${spec.name}", "/spec/${spec.name}")
            } finally {
                base.deleteRecursively()
            }
        }
    }
}
tasks.named("check") { dependsOn(verifyHttpContracts) }
