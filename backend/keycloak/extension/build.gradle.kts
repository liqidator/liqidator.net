// TECHNOLOGY-027: runs inside Keycloak, so it is compiled for Keycloak's Java and brings no library of its own.
dependencies {
 compileOnly(libs.keycloak.core)
 compileOnly(libs.keycloak.common)
 compileOnly(libs.keycloak.server.spi)
 compileOnly(libs.keycloak.server.spi.private)
 compileOnly(libs.keycloak.services)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.testcontainers)
 testRuntimeOnly(libs.junit.launcher)
}
tasks.named<JavaCompile>("compileJava") { options.release.set(libs.versions.keycloak.java.get().toInt()) }

// Everything our Keycloak image consists of. compose.yaml and the tests build the image from this folder.
val productName = providers.gradleProperty("productName").get()
val image = tasks.register<Sync>("image") {
 inputs.property("productName", productName)
 description = "Collects the files of the Keycloak image in build/image"
 from(rootDir.parentFile.resolve("infra/keycloak")) {
  include("Dockerfile", "common-passwords.txt")
  filesMatching("Dockerfile") { filter<org.apache.tools.ant.filters.ReplaceTokens>("tokens" to mapOf("productName" to productName)) }
 }
 from(tasks.named("jar")) { rename { "extension.jar" } }
 into(layout.buildDirectory.dir("image"))
}
val testImage = "keycloak-extension-test"
val buildTestImage = tasks.register<Exec>("buildTestImage") {
 dependsOn(image)
 commandLine("docker", "build", "-q", "-t", testImage, layout.buildDirectory.dir("image").get().asFile.path)
}
tasks.named<Test>("test") {
 dependsOn(buildTestImage)
 val realm = rootDir.parentFile.resolve("infra/keycloak/realm.json")
 inputs.files(image, realm)
 systemProperty("keycloak.image", testImage)
 systemProperty("keycloak.version", libs.versions.keycloak.asProvider().get())
 systemProperty("keycloak.realm", realm.path)
}
