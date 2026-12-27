dependencies {
 implementation(project(":shared:libs:idempotency-spring-boot-starter"))
 implementation(project(":shared:contracts:users-v1"))
 implementation(libs.spring.context)
 implementation(libs.spring.modulith.api)
 implementation(libs.spring.data.jpa)
 implementation(libs.spring.security.oauth2.jose)
 implementation(libs.hibernate.core)
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
