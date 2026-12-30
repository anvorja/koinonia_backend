package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Modules are packages spread over the Gradle projects of the scaffold; this test keeps their limits. */
class ModularityTest {
    private final ApplicationModules modules = ApplicationModules.of(MainApplication.class);

    @Test
    void everyBusinessModuleIsSeenWithAllItsLayers() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .contains("access", "assistant", "care", "emergency", "events", "family", "groups", "learning",
                        "market",
                        "nearby", "newcomers", "notices", "overview", "people",
                        "planner", "prayer", "privacy", "safety",
                        "shared", "sharing", "talents", "territory", "trips", "visits", "volunteers", "welcome");
        assertThat(modules.getModuleByName("access").orElseThrow()
                .contains("com.koinonia.access.persistence.JdbcAccountRepository")).isTrue();
    }

    @Test
    void modulesHaveNoCyclesAndUseOnlyThePublicApiOfOthers() {
        modules.verify();
    }
}
