// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.storefront.internal.JdbcStorefrontService;
import org.kitchensink.erp.storefront.web.StorefrontController;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition of the Storefront service and its rendered pages. */
@Configuration(proxyBeanMethods = false)
@Import(StorefrontController.class)
public class StorefrontConfiguration {
    /** Creates the Storefront configuration. */
    public StorefrontConfiguration() {}

    /** Supplies a UTC clock for checkout dates.
     * @return UTC system clock
     */
    @Bean
    @Qualifier("storefrontClock")
    public Clock storefrontClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the JDBC-backed cart and checkout service.
     * @param jdbc transaction-aware database access
     * @param platform entity validation and append-only audit
     * @param crm customer ownership validation
     * @param catalog current published item details
     * @param pricing authoritative quote simulation
     * @param inventory informational stock snapshots
     * @param clock deterministic checkout date source
     * @return public Storefront use cases
     */
    @Bean
    public StorefrontService storefrontService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                                CatalogService catalog, PricingService pricing,
                                                InventoryService inventory,
                                                @Qualifier("storefrontClock") Clock clock) {
        return new JdbcStorefrontService(jdbc, platform, crm, catalog, pricing, inventory, clock);
    }

    /**
     * Registers implemented Storefront page routes in the shared navigation contract.
     * @return complete Storefront navigation metadata
     */
    @Bean
    public ModuleNavigationContributor storefrontNavigationContributor() {
        return () -> List.of(new NavigationEntry("storefront", "storefront",
                NavigationGroup.CUSTOMERS_SALES, 6, "Online Store", "/storefront", "orders", List.of(
                "/storefront",
                "/storefront/products/{skuId}",
                "/storefront/checkout",
                "/storefront/orders"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
