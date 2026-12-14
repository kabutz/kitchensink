// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.config;

import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.internal.JdbcInventoryService;
import org.kitchensink.erp.inventory.web.InventoryController;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for inventory stock commands, queries and screens. */
@Configuration(proxyBeanMethods = false)
@Import(InventoryController.class)
public class InventoryConfiguration {
    /** Creates the inventory module configuration. */
    public InventoryConfiguration() {}

    /**
     * Creates the entity-scoped inventory service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit contract
     * @param catalog public product identity and unit-conversion contract
     * @return public inventory use cases
     */
    @Bean
    public InventoryService inventoryService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        return new JdbcInventoryService(jdbc, platform, catalog);
    }
}
