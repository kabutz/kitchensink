// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.config;

import java.time.Clock;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.internal.JdbcFulfillmentService;
import org.kitchensink.erp.fulfillment.web.FulfillmentController;
import org.kitchensink.erp.inventory.api.InventoryService;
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
}
