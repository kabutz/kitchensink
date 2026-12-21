// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Test composition using actual public Platform, CRM, Projects, Accounting, and Workforce services. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, AccountingConfiguration.class,
        ProjectsConfiguration.class, WorkforceConfiguration.class, ReportingTestSupportConfiguration.class,
        ReportingTestShellContextAdvice.class})
public class ReportingTestApplication {
    /** Creates the reporting integration-test application. */
    public ReportingTestApplication() {}

    /** Supplies a fixed Projects clock for deterministic milestone acceptance dates. */
    @Bean
    @Primary
    @Qualifier("projectsClock")
    public Clock reportingProjectsClock() {
        return Clock.fixed(Instant.parse("2028-12-15T12:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies a fixed Workforce snapshot instant for utilization report regressions.
     * @return UTC Workforce clock
     */
    @Bean
    @Primary
    @Qualifier("workforceClock")
    public Clock reportingWorkforceClock() {
        return Clock.fixed(Instant.parse("2028-12-15T12:00:00Z"), ZoneOffset.UTC);
    }
}