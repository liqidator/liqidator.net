dependencies {
 api(project(":shared:libs:messaging-spring-boot-starter")) // the api package's messages carry its metadata
 implementation(project(":shared:libs:outbox-spring-boot-starter"))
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
