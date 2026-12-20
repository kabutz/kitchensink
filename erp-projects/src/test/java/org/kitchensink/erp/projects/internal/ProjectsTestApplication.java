// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Test composition using the actual public platform, CRM and Projects configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, ProjectsConfiguration.class,
        ProjectsTestShellContextAdvice.class})
public class ProjectsTestApplication {
    /** Creates the integration-test application configuration. */
    public ProjectsTestApplication() {}

    /** Supplies a fixed UTC instant for deterministic history and audit checks. */
    @Bean
    @Primary
    @Qualifier("projectsClock")
    public Clock testProjectsClock() {
        return Clock.fixed(Instant.parse("2028-12-15T12:00:00Z"), ZoneOffset.UTC);
    }
}
