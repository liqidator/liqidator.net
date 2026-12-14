package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ArchitectureTest {
    @Test void verify() { ApplicationModules.of(CoreApplication.class).verify(); }

    // verify() passes on zero modules; adding a BC must change this list (ARCHITECTURE-003: ask a human).
    @Test void detectsAllBoundedContexts() {
        var names = ApplicationModules.of(CoreApplication.class).stream()
                .map(m -> m.getIdentifier().toString())
                .collect(Collectors.toSet());
        assertThat(names).containsExactlyInAnyOrder("users", "identity", "authorization", "notifications");
    }
}
