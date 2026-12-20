// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.subscriptions.internal.JdbcSubscriptionService;
import org.kitchensink.erp.subscriptions.web.SubscriptionController;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition of the subscription contract and its server-rendered operations. */
@Configuration(proxyBeanMethods = false)
@Import(SubscriptionController.class)
public class SubscriptionConfiguration {
    /** Creates the Subscriptions configuration. */
    public SubscriptionConfiguration() {}

    /** Supplies a UTC clock for date validation.
     * @return UTC system clock
     */
    @Bean
    @Qualifier("subscriptionClock")
    public Clock subscriptionClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the JDBC subscription service.
     *
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access, audit and local notices
     * @param crm customer ownership validation
     * @param clock deterministic date source
     * @return public subscription use cases
     */
    @Bean
    public SubscriptionService subscriptionService(JdbcTemplate jdbc, PlatformService platform,
                                                     CrmService crm,
                                                     @Qualifier("subscriptionClock") Clock clock) {
        return new JdbcSubscriptionService(jdbc, platform, crm, clock);
    }

    /**
     * Registers implemented subscription page routes in the shared navigation contract.
     * @return complete subscription navigation metadata
     */
    @Bean
    public ModuleNavigationContributor subscriptionNavigationContributor() {
        return () -> List.of(new NavigationEntry("subscriptions", "subscriptions",
                NavigationGroup.CUSTOMERS_SALES, 7, "Subscriptions", "/subscriptions", "document", List.of(
                "/subscriptions",
                "/subscriptions/contracts/{contractId}"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
