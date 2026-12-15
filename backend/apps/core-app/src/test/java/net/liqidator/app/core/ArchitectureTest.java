package net.liqidator.app.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ArchitectureTest {
    // TECHNOLOGY-016: persistence stays behind the ports.
    @Test void domainAndApplicationStayFreeOfPersistence() {
        var production = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("net.liqidator.app.core");

        noClasses().that().resideInAnyPackage("..internal.domain..", "..internal.application..")
                .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.hibernate..",
                        "org.springframework.data..", "org.springframework.jdbc..", "org.springframework.orm..",
                        "java.sql..", "javax.sql..", "..internal.persistence..")
                .check(production);
        noClasses().that().resideInAPackage("..internal.domain..")
                .or().resideInAPackage("..internal.application..").and().areInterfaces()
                .should().dependOnClassesThat().resideInAPackage("org.springframework..")
                .check(production);
    }

    @Test void verify() { ApplicationModules.of(CoreApplication.class).verify(); }

    // verify() passes on zero modules; adding a BC must change this list (ARCHITECTURE-003: ask a human).
    @Test void detectsAllBoundedContexts() {
        var names = ApplicationModules.of(CoreApplication.class).stream()
                .map(m -> m.getIdentifier().toString())
                .collect(Collectors.toSet());
        assertThat(names).containsExactlyInAnyOrder("users", "identity", "authorization", "notifications");
    }
}
