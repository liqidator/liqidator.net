dependencies {
 implementation(libs.spring.boot.starter)
 implementation(libs.spring.boot.validation)
 implementation(libs.spring.jdbc)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.spring.boot.configuration.processor)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.testcontainers.postgresql)
 testRuntimeOnly(libs.postgresql)
 testRuntimeOnly(libs.junit.launcher)
}
