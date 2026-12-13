package net.liqidator.app.core;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
class ArchitectureTest { @Test void verify() { ApplicationModules.of(CoreApplication.class).verify(); } }
