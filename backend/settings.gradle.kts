pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
dependencyResolutionManagement { repositories { mavenCentral() } }
rootProject.name = "backend"
include(":platform", ":apps:bff-app", ":apps:core-app", ":bff:gateway")
include(":keycloak:extension")
include(":bc:users", ":bc:identity", ":bc:authorization", ":bc:notifications")
include(":shared:contracts:users-v1", ":shared:contracts:identity-v1")
include(":shared:libs:idempotency-spring-boot-starter", ":shared:libs:messaging-spring-boot-starter", ":shared:libs:outbox-spring-boot-starter")
