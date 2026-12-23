dependencies {
 implementation(project(":bc:users"))
 implementation(project(":bc:notifications"))
 implementation(project(":shared:contracts:identity-v1"))
 implementation(project(":shared:libs:liqidator-idempotency-spring-boot-starter"))
 implementation(libs.spring.context)
 implementation(libs.spring.modulith.api)
 implementation(libs.spring.data.jpa)
 implementation(libs.spring.security.oauth2.jose)
 implementation(libs.hibernate.core)
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
