// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.config;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.internal.JdbcPlatformService;
import org.kitchensink.erp.platform.internal.StandalonePlatformJobRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** Wires platform operations into the composition root. */
@Configuration(proxyBeanMethods = false)
@EnableTransactionManagement
public class PlatformConfiguration {
    /** Creates platform configuration. */
    public PlatformConfiguration() {}

    /**
     * Creates the platform service.
     * @param jdbc transactional JDBC access
     * @return platform use-case service
     */
    @Bean
    public PlatformService platformService(JdbcTemplate jdbc) {
        return new JdbcPlatformService(jdbc);
    }

    /**
     * Creates the standalone monitored job runner.
     * @param platform transactional platform service
     * @return monitored job entry point
     */
    @Bean
    public PlatformJobRunner platformJobRunner(PlatformService platform) {
        return new StandalonePlatformJobRunner(platform);
    }

    /**
     * Registers implemented Platform and application-context page routes in the shared navigation contract.
     * @return complete Platform navigation metadata
     */
    @Bean
    public ModuleNavigationContributor platformNavigationContributor() {
        return () -> List.of(
                new NavigationEntry("dashboard", "platform", NavigationGroup.OVERVIEW, 1,
                        "Executive Dashboard", "/dashboard", "dashboard", List.of(
                        "/dashboard", "/notifications"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("settings", "platform", NavigationGroup.ADMINISTRATION, 1,
                        "Platform Workspace", "/", "settings", List.of(
                        "/", "/notifications/compose", "/locations/search", "/units/search",
                        "/fiscal-period/search", "/number-series/search", "/jobs", "/jobs/readiness",
                        "/jobs/failures", "/fiscal-period/lookup"),
                        Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("entities", "platform", NavigationGroup.ADMINISTRATION, 2,
                        "Legal Entities", "/entities/search", "entity", List.of("/entities/search"),
                        Actor.Role.ADMIN, NavigationAvailability.AVAILABLE),
                new NavigationEntry("personas", "platform", NavigationGroup.ADMINISTRATION, 3,
                        "Personas", "/personas/search", "customers", List.of(
                        "/personas/search", "/personas/select"), Actor.Role.ADMIN,
                        NavigationAvailability.AVAILABLE),
                new NavigationEntry("audit", "platform", NavigationGroup.ADMINISTRATION, 4,
                        "Audit History", "/audit", "audit", List.of("/audit"),
                        Actor.Role.ADMIN, NavigationAvailability.AVAILABLE),
                new NavigationEntry("attachments", "platform", NavigationGroup.ADMINISTRATION, 5,
                        "Attachments", "/attachments", "document", List.of(
                        "/attachments", "/locations/attachments"), Actor.Role.VIEWER,
                        NavigationAvailability.AVAILABLE),
                new NavigationEntry("about", "platform", NavigationGroup.ADMINISTRATION, 6,
                        "About", "/about", "help", List.of("/about", "/ui-gallery"), Actor.Role.VIEWER,
                        NavigationAvailability.AVAILABLE));
    }
}
