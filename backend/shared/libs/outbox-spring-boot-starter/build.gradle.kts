dependencies {
 api(project(":shared:libs:messaging-spring-boot-starter"))
 api(libs.namastack.outbox.api) // @OutboxHandler, for the adapters in infrastructure.messaging
 implementation(libs.namastack.outbox.starter.jdbc)
 runtimeOnly(libs.namastack.outbox.observability) // the numbers behind the alerts (TECHNOLOGY-026)
 implementation(libs.spring.boot.starter)
 implementation(libs.spring.boot.validation)
 implementation(libs.spring.jdbc)
 implementation(libs.hikari)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.spring.boot.configuration.processor)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.testcontainers.postgresql)
 testRuntimeOnly(libs.postgresql)
 testRuntimeOnly(libs.junit.launcher)
}
