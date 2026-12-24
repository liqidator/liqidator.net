dependencies {
 api(project(":shared:libs:liqidator-messaging-spring-boot-starter")) // the api package's messages carry its metadata
 implementation(project(":shared:libs:liqidator-outbox-spring-boot-starter"))
 implementation(libs.spring.context)
 implementation(libs.spring.modulith.api)
 implementation(libs.spring.boot.mail)
 implementation(libs.angus.mail)
 implementation(libs.micrometer.core)
 implementation(libs.spring.boot.validation)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.testcontainers)
 testRuntimeOnly(libs.junit.launcher)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.spring.boot.configuration.processor)
}
// The configuration processor reads descriptions from Javadoc in the source. An incremental compile hands it an
// unchanged properties record as bytecode, which drops the descriptions (ConfigurationMetadataTest), so compile fully.
tasks.named<JavaCompile>("compileJava") { options.isIncremental = false }
