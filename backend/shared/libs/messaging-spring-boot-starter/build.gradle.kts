// ARCHITECTURE-015: message types a BC may use in its api package. JDK only, and no beans, so there is nothing to
// configure yet.
dependencies {
 testImplementation(libs.spring.boot.test)
 testRuntimeOnly(libs.junit.launcher)
}
