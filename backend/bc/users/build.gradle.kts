dependencies {
 implementation(project(":contracts:users-v1"))
 implementation(libs.spring.context)
 implementation(libs.spring.data.jpa)
 implementation(libs.hibernate.core)
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
