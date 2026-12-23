package net.liqidator.app.core;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.namastack.outbox.annotation.OutboxHandler;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * ARCHITECTURE-013: every BC is split into api, application, domain and infrastructure.
 * Spring Modulith checks the boundaries between BCs; the rules here check the layers
 * inside each BC. Package patterns use {@code core.*}, so a new BC is covered without
 * changes here. ArchUnit fails a rule that matches no class, so no rule passes by
 * accident. TECHNOLOGY-021 Section 4: production code reads configuration only through
 * typed {@code @ConfigurationProperties}, never through {@code @Value} or the process
 * environment; the BFF checks the same in its own {@code ArchitectureTest}.
 */
class ArchitectureTest {

	private static final JavaClasses PRODUCTION = new ClassFileImporter()
		.withImportOption(new ImportOption.DoNotIncludeTests())
		.importPackages("net.liqidator.app.core");

	private static final String BC = "net.liqidator.app.core.*";

	private static final String API = BC + ".api..";

	private static final String APPLICATION = BC + ".application..";

	private static final String DOMAIN = BC + ".domain..";

	private static final String INFRASTRUCTURE = BC + ".infrastructure..";

	private static final String[] PERSISTENCE_FRAMEWORKS = { "jakarta.persistence..", "org.hibernate..",
			"org.springframework.data..", "org.springframework.jdbc..", "org.springframework.orm..", "java.sql..",
			"javax.sql.." };

	private static final String[] TRANSPORT = { "io.grpc..", "com.google.protobuf..", "net.liqidator.app.contracts.." };

	/**
	 * JDK methods that read the process environment or system properties, any overload.
	 */
	private static final Set<String> CONFIGURATION_READS = Set.of("java.lang.System.getenv",
			"java.lang.System.getProperty", "java.lang.System.getProperties", "java.lang.Integer.getInteger",
			"java.lang.Long.getLong", "java.lang.Boolean.getBoolean");

	@Test
	void configurationIsReadThroughTypedProperties() {
		// Properties records need Spring, which the rules below keep out of domain and
		// api.
		noClasses().should()
			.dependOnClassesThat()
			.haveFullyQualifiedName("org.springframework.beans.factory.annotation.Value")
			.check(PRODUCTION);
	}

	@Test
	void noDirectEnvironmentAccess() {
		noClasses().should()
			.callMethodWhere(DescribedPredicate.describe("read the environment or system properties",
					(JavaMethodCall call) -> CONFIGURATION_READS
						.contains(call.getTargetOwner().getName() + "." + call.getName())))
			.check(PRODUCTION);
	}

	@Test
	void everyBcClassIsInALayer() {
		classes().that()
			.resideInAPackage(BC + "..")
			.should()
			.resideInAnyPackage(API, APPLICATION, BC + ".domain.model..", BC + ".domain.repository..",
					BC + ".domain.event..", BC + ".domain.exception..", BC + ".infrastructure.*..")
			.check(PRODUCTION);
	}

	@Test
	void layersDependOnlyInward() {
		layeredArchitecture().consideringOnlyDependenciesInLayers()
			.layer("Api")
			.definedBy(API)
			.layer("Application")
			.definedBy(APPLICATION)
			.layer("Domain")
			.definedBy(DOMAIN)
			.layer("Infrastructure")
			.definedBy(INFRASTRUCTURE)
			.whereLayer("Infrastructure")
			.mayNotBeAccessedByAnyLayer()
			.whereLayer("Application")
			.mayOnlyBeAccessedByLayers("Infrastructure")
			.whereLayer("Domain")
			.mayOnlyBeAccessedByLayers("Application", "Infrastructure")
			.whereLayer("Api")
			.mayOnlyBeAccessedByLayers("Application", "Infrastructure")
			.check(PRODUCTION);
	}

	@Test
	void domainIsPlainJava() {
		noClasses().that()
			.resideInAPackage(DOMAIN)
			.should()
			.dependOnClassesThat()
			.resideInAnyPackage(concat(PERSISTENCE_FRAMEWORKS, TRANSPORT, "org.springframework.."))
			.check(PRODUCTION);
	}

	@Test
	void applicationKnowsNoPersistenceOrTransport() {
		// Spring itself is allowed here (@Service, @Transactional).
		noClasses().that()
			.resideInAPackage(APPLICATION)
			.should()
			.dependOnClassesThat()
			.resideInAnyPackage(concat(PERSISTENCE_FRAMEWORKS, TRANSPORT))
			.check(PRODUCTION);
	}

	@Test
	void apiIsTechnologyIndependent() {
		// The only framework type allowed is the @NamedInterface on package-info.
		noClasses().that()
			.resideInAPackage(API)
			.should()
			.dependOnClassesThat(resideInAPackage("org.springframework..")
				.and(not(resideInAPackage("org.springframework.modulith.."))))
			.orShould()
			.dependOnClassesThat()
			.resideInAnyPackage(concat(PERSISTENCE_FRAMEWORKS, TRANSPORT))
			.check(PRODUCTION);
	}

	@Test
	void jpaTypesLiveInPersistenceWithTheirSuffix() {
		classes().that()
			.areAnnotatedWith("jakarta.persistence.Entity")
			.should()
			.resideInAPackage(BC + ".infrastructure.persistence..")
			.andShould()
			.haveSimpleNameEndingWith("JpaEntity")
			.check(PRODUCTION);
		classes().that()
			.areAssignableTo("org.springframework.data.repository.Repository")
			.and()
			.areInterfaces()
			.should()
			.resideInAPackage(BC + ".infrastructure.persistence..")
			.andShould()
			.haveSimpleNameEndingWith("JpaRepository")
			.check(PRODUCTION);
		classes().that()
			.resideInAPackage(BC + ".infrastructure.persistence..")
			.and()
			.implement(resideInAPackage(BC + ".domain.repository.."))
			.should()
			.haveSimpleNameEndingWith("RepositoryAdapter")
			.check(PRODUCTION);
	}

	@Test
	void grpcServicesLiveInInfrastructureGrpc() {
		classes().that()
			.areAssignableTo("io.grpc.BindableService")
			.and()
			.areNotInterfaces()
			.should()
			.resideInAPackage(BC + ".infrastructure.grpc..")
			.andShould()
			.haveSimpleNameEndingWith("GrpcService")
			.check(PRODUCTION);
	}

	@Test
	void grpcGoesThroughTheApiNotTheDatabase() {
		// layersDependOnlyInward() lets infrastructure use application, domain and the
		// rest of infrastructure; a gRPC service may use only the api facade.
		noClasses().that()
			.resideInAPackage(BC + ".infrastructure.grpc..")
			.should()
			.dependOnClassesThat()
			.resideInAnyPackage(concat(PERSISTENCE_FRAMEWORKS,
					new String[] { BC + ".infrastructure.persistence..", APPLICATION, DOMAIN }))
			.check(PRODUCTION);
		noClasses().that()
			.resideInAPackage(BC + "..")
			.and()
			.resideOutsideOfPackage(BC + ".infrastructure.grpc..")
			.should()
			.dependOnClassesThat()
			.resideInAnyPackage(TRANSPORT)
			.check(PRODUCTION);
	}

	/**
	 * Both names are stored with undelivered messages (TECHNOLOGY-023). Changing one here
	 * means such messages can no longer be delivered: keep the old id as an alias, or
	 * check that none are left.
	 */
	@Test
	void theStoredNamesOfHandlersAndMessagesDoNotChange() {
		var handlers = PRODUCTION.stream()
			.flatMap(type -> type.getMethods().stream())
			.filter(method -> method.isAnnotatedWith(OutboxHandler.class))
			.map(method -> method.getAnnotationOfType(OutboxHandler.class).id() + " <- "
					+ method.getRawParameterTypes().getFirst().getName());

		assertThat(handlers).containsExactlyInAnyOrder(
				"notifications.email-verification-code <- net.liqidator.app.core.notifications.api.SendEmailVerificationCodeV1");
	}

	@Test
	void messageHandlersLiveInInfrastructureMessaging() {
		methods().that()
			.areAnnotatedWith(OutboxHandler.class)
			.should()
			.beDeclaredInClassesThat()
			.resideInAPackage(BC + ".infrastructure.messaging..")
			.check(PRODUCTION);
		noClasses().that()
			.resideOutsideOfPackages(BC + ".infrastructure.messaging..", "net.liqidator.app.core")
			.should()
			.dependOnClassesThat()
			.resideInAnyPackage("io.namastack..", "net.liqidator.app.shared.outbox..")
			.check(PRODUCTION);
	}

	@Test
	void sharedLibrariesKnowNoBcAndMessagesArePlainJava() {
		var libraries = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
			.importPackages("net.liqidator.app.shared");
		noClasses().should()
			.dependOnClassesThat()
			.resideInAnyPackage("net.liqidator.app.core..", "net.liqidator.app.bff..", "net.liqidator.app.contracts..")
			.check(libraries);
		classes().that()
			.resideInAPackage("net.liqidator.app.shared.messaging")
			.should()
			.onlyDependOnClassesThat()
			.resideInAnyPackage("java..", "net.liqidator.app.shared.messaging")
			.check(libraries);
	}

	@Test
	void noCyclesBetweenLayers() {
		slices().matching("net.liqidator.app.core.(*).(*)..").should().beFreeOfCycles().check(PRODUCTION);
	}

	@Test
	void verify() {
		ApplicationModules.of(CoreApplication.class).verify();
	}

	// verify() passes on zero modules; adding a BC must change this list
	// (ARCHITECTURE-003: ask a human).
	@Test
	void detectsAllBoundedContexts() {
		var names = ApplicationModules.of(CoreApplication.class)
			.stream()
			.map(m -> m.getIdentifier().toString())
			.collect(Collectors.toSet());
		assertThat(names).containsExactlyInAnyOrder("users", "identity", "authorization", "notifications");
	}

	private static String[] concat(String[] first, String[] second, String... more) {
		return Stream.of(first, second, more).flatMap(Arrays::stream).toArray(String[]::new);
	}

}
