plugins { id("org.springframework.boot") }
dependencies {
 implementation(project(":bc:users"))
 implementation(project(":bc:identity"))
 implementation(project(":bc:authorization"))
 implementation(project(":bc:notifications"))
 implementation(libs.spring.boot.starter)
 testImplementation(libs.spring.boot.test)
 testImplementation(libs.spring.modulith.test)
 testRuntimeOnly(libs.junit.launcher)
}
