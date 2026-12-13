import org.gradle.api.plugins.JavaPluginExtension

plugins { alias(libs.plugins.spring.boot) apply false }
allprojects { group = "net.liqidator.app"; version = "0.1.0-SNAPSHOT" }
val javaVersion = libs.versions.java.get().toInt()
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
