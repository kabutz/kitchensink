// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.config;

import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.internal.JdbcInventoryService;
import org.kitchensink.erp.inventory.web.InventoryController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.ObjectProvider;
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
     * @param verifier optional trusted Workflow source-link verifier
     * @return public inventory use cases
     */
    @Bean
    public InventoryService inventoryService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                             ObjectProvider<InventoryWipSourceVerifier> verifier) {
        return new JdbcInventoryService(jdbc, platform, catalog, verifier.getIfAvailable());
    }

    /**
     * Contributes the inventory landing page and its implemented page routes to the shared shell.
     * @return inventory navigation metadata
     */
    @Bean
    public ModuleNavigationContributor inventoryNavigationContributor() {
        return () -> List.of(new NavigationEntry("inventory", "inventory", NavigationGroup.OPERATIONS,
                0, "Inventory", "/inventory", "inventory", List.of(
                "/inventory", "/inventory/receipts/{id}", "/inventory/reservations",
                "/inventory/reservations/{id}", "/inventory/transfers/{id}", "/inventory/counts/{id}",
                "/inventory/trace", "/inventory/movements", "/inventory/lots", "/inventory/serials",
                "/inventory/valuation"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
