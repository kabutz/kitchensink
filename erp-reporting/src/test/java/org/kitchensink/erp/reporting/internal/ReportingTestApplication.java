// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Test composition using actual public owner services and deterministic report clocks. */
@SpringBootConfiguration
@EnableAutoConfiguration(excludeName = "org.kitchensink.erp.workflow.config.WorkflowConfiguration")
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, InventoryConfiguration.class, QuotationConfiguration.class,
        SalesConfiguration.class, AccountingConfiguration.class, ProjectsConfiguration.class,
        WorkforceConfiguration.class, ReportingTestSupportConfiguration.class,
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

    /** Supplies one controllable instant to quote source and report test owners.
     * @return the shared test clock
     */
    @Bean
    public ReportingTestClock reportingTestClock() {
        return new ReportingTestClock(Instant.parse("2032-01-01T00:00:00Z"));
    }

    /** Leaves the controllable quotation clock as the sole primary quotation-clock candidate. */
    @Bean
    public static BeanFactoryPostProcessor quotationClockPrimaryOverride() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("quotationClock")) {
                beanFactory.getBeanDefinition("quotationClock").setPrimary(false);
            }
        };
    }

    /** Supplies the deterministic accepted-quote lifecycle clock. */
    @Bean
    @Primary
    @Qualifier("quotationClock")
    public Clock reportingQuotationClock(@Qualifier("reportingTestClock") ReportingTestClock clock) {
        return clock;
    }

    /** Supplies the deterministic Sales order creation clock. */
    @Bean
    @Primary
    @Qualifier("salesClock")
    public Clock reportingSalesClock(@Qualifier("reportingTestClock") ReportingTestClock clock) {
        return clock;
    }

    /** Supplies the deterministic Pricing clock for quotation creation. */
    @Bean
    @Primary
    @Qualifier("pricingClock")
    public Clock reportingPricingClock(@Qualifier("reportingTestClock") ReportingTestClock clock) {
        return clock;
    }

    /** Supplies the generatedAt clock for quote conversion reports. */
    @Bean
    @Primary
    @Qualifier("reportingClock")
    public Clock reportingClock(@Qualifier("reportingTestClock") ReportingTestClock clock) {
        return clock;
    }
}