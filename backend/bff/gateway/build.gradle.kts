dependencies {
 implementation(project(":shared:contracts:users-v1"))
 implementation(project(":shared:contracts:identity-v1"))
 implementation(libs.spring.context)
 implementation(libs.spring.boot.webmvc)
 implementation(libs.spring.boot.validation)
 implementation(libs.spring.boot.oauth2.client)
 implementation(libs.spring.boot.grpc.client)
 annotationProcessor(platform(project(":platform")))
 annotationProcessor(libs.spring.boot.configuration.processor)
}
