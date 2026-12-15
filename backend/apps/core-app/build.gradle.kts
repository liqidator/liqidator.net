plugins { id("org.springframework.boot") }
dependencies {
 implementation(project(":bc:users"))
 implementation(project(":bc:identity"))
 implementation(project(":bc:authorization"))
 implementation(project(":bc:notifications"))
 implementation(libs.spring.boot.starter)
 implementation(libs.hikari)
 implementation(libs.spring.data.jpa)
 implementation(libs.hibernate.core)
 implementation(libs.flyway.core)
 runtimeOnly(libs.flyway.postgresql)
 runtimeOnly(libs.postgresql)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.spring.modulith.test)
 testImplementation(libs.spring.jdbc)
 testImplementation(libs.testcontainers.postgresql)
 testRuntimeOnly(libs.junit.launcher)
}
