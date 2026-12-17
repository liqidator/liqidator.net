package net.liqidator.app.bff;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * TECHNOLOGY-021 Section 4 for the BFF's production code (bff-app and bff/gateway):
 * configuration is read through typed {@code @ConfigurationProperties}, never through
 * {@code @Value} or the process environment. The core checks the same rules in its own
 * {@code ArchitectureTest}.
 */
class ArchitectureTest {

	private static final JavaClasses PRODUCTION = new ClassFileImporter()
		.withImportOption(new ImportOption.DoNotIncludeTests())
		.importPackages("net.liqidator.app.bff");

	/**
	 * JDK methods that read the process environment or system properties, any overload.
	 */
	private static final Set<String> CONFIGURATION_READS = Set.of("java.lang.System.getenv",
			"java.lang.System.getProperty", "java.lang.System.getProperties", "java.lang.Integer.getInteger",
			"java.lang.Long.getLong", "java.lang.Boolean.getBoolean");

	@Test
	void configurationIsReadThroughTypedProperties() {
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

}
