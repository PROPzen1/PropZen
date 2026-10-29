package com.propzen;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Fails the build if any module uses another module's internal code,
 * or if modules depend on each other in a cycle.
 */
class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(PropzenApplication.class);

    @Test
    void moduleBoundariesAreRespected() {
        modules.verify();
    }
}
