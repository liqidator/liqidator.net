import org.gradle.api.plugins.JavaPluginExtension

plugins { id("org.springframework.boot") version "4.2.0" apply false }
allprojects { group = "net.liqidator.app"; version = "0.1.0-SNAPSHOT" }
subprojects {
    if (path != ":platform") {
        apply(plugin = "java-library")
        extensions.configure<JavaPluginExtension> { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
        dependencies {
            add("implementation", platform(project(":platform")))
            add("testImplementation", platform(project(":platform")))
        }
        tasks.withType<Test>().configureEach { useJUnitPlatform() }
    }
}
