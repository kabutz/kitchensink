// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Test composition using the actual public Accounting, Platform and Workforce configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({AccountingConfiguration.class, PlatformConfiguration.class, WorkforceConfiguration.class,
        WorkforceTestShellContextAdvice.class})
public class WorkforceTestApplication {
    /** Creates the integration-test application configuration. */
    public WorkforceTestApplication() {}

    /** Supplies a fixed UTC instant for deterministic shift, leave and payroll checks. */
    @Bean
    @Primary
    @Qualifier("workforceClock")
    public Clock testWorkforceClock() {
        return Clock.fixed(Instant.parse("2028-12-15T12:00:00Z"), ZoneOffset.UTC);
    }
}