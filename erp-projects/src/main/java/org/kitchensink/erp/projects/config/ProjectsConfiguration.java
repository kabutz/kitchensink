// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.projects.internal.JdbcProjectsService;
import org.kitchensink.erp.projects.web.ProjectsController;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition of project persistence, services and server-rendered screens. */
@Configuration(proxyBeanMethods = false)
@Import(ProjectsController.class)
public class ProjectsConfiguration {
    /** Creates the Projects configuration. */
    public ProjectsConfiguration() {}

    /** Supplies a UTC clock for reproducible project event timestamps. */
    @Bean
    @Qualifier("projectsClock")
    public Clock projectsClock() {
        return Clock.systemUTC();
    }

    /** Creates the JDBC-backed project use cases. */
    @Bean
    public ProjectsService projectsService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                           @Qualifier("projectsClock") Clock clock) {
        return new JdbcProjectsService(jdbc, platform, crm, clock);
    }

    /**
     * Registers the implemented Projects pages in the shared application navigation.
     * @return the Projects navigation contributor
     */
    @Bean
    public ModuleNavigationContributor projectsNavigationContributor() {
        return () -> List.of(new NavigationEntry("projects", "projects", NavigationGroup.PEOPLE_PROJECTS, 2,
                "Projects", "/projects", "document", List.of("/projects", "/projects/{projectId}"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
