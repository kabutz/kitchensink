// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.internal.JdbcFulfillmentService;
import org.kitchensink.erp.fulfillment.web.FulfillmentController;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit module composition using only public contracts of adjacent modules. */
@Configuration(proxyBeanMethods = false)
@Import(FulfillmentController.class)
public class FulfillmentConfiguration {
    /** Creates the Fulfillment composition. */
    public FulfillmentConfiguration() {}

    /** Supplies a UTC clock for local tracking and receipt events.
     * @return UTC system clock
     */
    @Bean
    @Qualifier("fulfillmentClock")
    public Clock fulfillmentClock() {
        return Clock.systemUTC();
    }

    /** Creates the entity-scoped Fulfillment service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access and audit contract
     * @param inventory owner of physical stock effects
     * @param sales order and reservation lifecycle
     * @param clock deterministic event time source
     * @return public Fulfillment operations
     */
    @Bean
    public FulfillmentService fulfillmentService(JdbcTemplate jdbc, PlatformService platform,
                                                  InventoryService inventory, SalesService sales,
                                                  @Qualifier("fulfillmentClock") Clock clock) {
        return new JdbcFulfillmentService(jdbc, platform, inventory, sales, clock);
    }

    /**
     * Contributes the fulfillment landing page and its implemented page routes to the shared shell.
     * @return fulfillment navigation metadata
     */
    @Bean
    public ModuleNavigationContributor fulfillmentNavigationContributor() {
        return () -> List.of(new NavigationEntry("fulfillment", "fulfillment", NavigationGroup.OPERATIONS,
                2, "Fulfillment", "/fulfillment", "fulfillment", List.of(
                "/fulfillment", "/fulfillment/waves/{id}", "/fulfillment/shipments/{id}",
                "/fulfillment/packing-slips/{id}", "/fulfillment/returns/{id}"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
