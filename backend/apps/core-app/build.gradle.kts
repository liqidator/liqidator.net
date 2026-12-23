plugins { id("org.springframework.boot") }
dependencies {
 implementation(project(":shared:libs:liqidator-idempotency-spring-boot-starter"))
 implementation(project(":shared:libs:liqidator-outbox-spring-boot-starter"))
 implementation(project(":bc:users"))
 implementation(project(":bc:identity"))
 implementation(project(":bc:authorization"))
 implementation(project(":bc:notifications"))
 implementation(libs.spring.boot.starter)
 implementation(libs.spring.boot.grpc.server)
 implementation(libs.spring.boot.oauth2.resource.server)
 implementation(libs.spring.boot.validation)
 implementation(libs.micrometer.registry.otlp)
 runtimeOnly(libs.spring.boot.micrometer.metrics)
 runtimeOnly(libs.spring.boot.opentelemetry)
 implementation(libs.hikari)
 implementation(libs.spring.data.jpa)
 implementation(libs.hibernate.core)
 implementation(libs.flyway.core)
 runtimeOnly(libs.flyway.postgresql)
 runtimeOnly(libs.postgresql)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.spring.boot.configuration.processor)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.spring.modulith.test)
 testImplementation(libs.archunit)
 testImplementation(libs.spring.jdbc)
 testImplementation(libs.testcontainers.postgresql)
 testImplementation(libs.testcontainers)
 testImplementation(libs.spring.boot.mail)
 testImplementation(libs.grpc.inprocess)
 testImplementation(project(":shared:contracts:users-v1"))
 testImplementation(project(":shared:contracts:identity-v1"))
 testRuntimeOnly(libs.junit.launcher)
}
// The configuration processor reads descriptions from Javadoc in the source. An incremental compile hands it an
// unchanged properties record as bytecode, which drops the descriptions (ConfigurationMetadataTest), so compile fully.
tasks.named<Test>("test") { inputs.dir(rootDir.resolve("../infra/monitoring")) } // MetricsTest runs the alert rules
tasks.named<JavaCompile>("compileJava") { options.isIncremental = false }
