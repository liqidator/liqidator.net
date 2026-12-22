dependencies {
 implementation(project(":shared:libs:liqidator-idempotency-spring-boot-starter"))
 implementation(project(":shared:contracts:users-v1"))
 implementation(libs.spring.context)
 implementation(libs.spring.modulith.api)
 implementation(libs.spring.data.jpa)
 implementation(libs.hibernate.core)
 compileOnly(platform(project(":platform")))
 compileOnly(libs.lombok)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.lombok)
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
