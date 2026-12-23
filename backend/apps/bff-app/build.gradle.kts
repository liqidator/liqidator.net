plugins { id("org.springframework.boot") }
dependencies {
 implementation(project(":bff:gateway"))
 implementation(libs.spring.boot.webmvc)
 testImplementation(project(":shared:contracts:users-v1"))
 testImplementation(project(":shared:contracts:identity-v1"))
 testImplementation(libs.spring.boot.oauth2.client) // the tests build real sessions with authorized clients
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.spring.boot.webmvc.test)
 testImplementation(libs.spring.boot.security.test)
 testImplementation(libs.openapi.validator.mockmvc)
 testImplementation(libs.archunit)
 testRuntimeOnly(libs.junit.launcher)
}
