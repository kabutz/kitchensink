// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.internal.JdbcWorkforceService;
import org.kitchensink.erp.workforce.web.WorkforceController;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition of Workforce persistence, service and server-rendered screens. */
@Configuration(proxyBeanMethods = false)
@Import({AccountingConfiguration.class, WorkforceController.class})
public class WorkforceConfiguration {
    /** Creates the Workforce configuration. */
    public WorkforceConfiguration() {}

    /**
     * Supplies a UTC clock for reproducible approvals and payroll snapshots.
     * @return UTC clock
     */
    @Bean
    @Qualifier("workforceClock")
    public Clock workforceClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the JDBC-backed Workforce use cases.
     * @param jdbc transaction-aware JDBC template
     * @param platform public Platform collaborator
     * @param accounting public Accounting journal query collaborator
     * @param clock deterministic Workforce clock
     * @return configured public service
     */
    @Bean
    public WorkforceService workforceService(JdbcTemplate jdbc, PlatformService platform, AccountingService accounting,
                                              @Qualifier("workforceClock") Clock clock) {
        return new JdbcWorkforceService(jdbc, platform, accounting, clock);
    }

    /**
     * Registers the implemented Workforce page in the shared application navigation.
     * @return the Workforce navigation contributor
     */
    @Bean
    public ModuleNavigationContributor workforceNavigationContributor() {
        return () -> List.of(new NavigationEntry("workforce", "workforce", NavigationGroup.PEOPLE_PROJECTS, 1,
                "Workforce", "/workforce", "customers", List.of("/workforce"), Actor.Role.VIEWER,
                NavigationAvailability.AVAILABLE));
    }
}