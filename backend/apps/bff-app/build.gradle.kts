plugins { id("org.springframework.boot") }
dependencies {
 implementation(project(":bff:gateway"))
 implementation(libs.spring.boot.webmvc)
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
