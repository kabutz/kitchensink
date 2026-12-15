// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Verifies job failure migration and file database restart persistence. */
class JobFailurePersistenceTest {
    @TempDir Path temporary;

    /** Existing failures survive migration and new references survive restart. */
    @Test
    void upgradesLegacyFailureAndRetainsReferenceAcrossRestart() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        UUID reference = UUID.randomUUID();
        try (var legacy = start("--spring.flyway.target=01024")) {
            legacy.getBean(JdbcTemplate.class).update(
                    "INSERT INTO job_execution_failure (entity_id, actor_id, job_type, failed_at) "
                            + "VALUES (1, 'admin', 'CONFIGURATION_SNAPSHOT', CURRENT_TIMESTAMP)");
        }
        try (var upgraded = start()) {
            PlatformService platform = upgraded.getBean(PlatformService.class);
            assertNull(platform.jobExecutionFailures(admin, 1, 0, 10).entries().getFirst().reference());
            platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_READINESS, reference);
        }
        try (var restarted = start()) {
            PlatformService platform = restarted.getBean(PlatformService.class);
            var history = platform.jobExecutionFailures(admin, 1, 0, 10).entries();
            assertEquals(2, history.size());
            assertEquals(reference, history.getFirst().reference());
            assertNull(history.getLast().reference());
            assertEquals(1, platform.searchAudit(admin, reference.toString(), 0, 10).entries().size());
        }
    }

    private ConfigurableApplicationContext start(String... extraArguments) {
        var arguments = new java.util.ArrayList<String>();
        arguments.add("--spring.datasource.url=jdbc:h2:file:" + temporary.resolve("jobs").toAbsolutePath());
        arguments.addAll(java.util.List.of(extraArguments));
        return new SpringApplicationBuilder(KitchenSinkApplication.class)
                .web(WebApplicationType.NONE).run(arguments.toArray(String[]::new));
    }
}
