// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.config;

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
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.internal.JdbcSalesService;
import org.kitchensink.erp.sales.web.SalesController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;

/** Wires Sales use cases to public business contracts and transaction-aware JDBC. */
@Configuration(proxyBeanMethods = false)
@Import(SalesController.class)
public class SalesConfiguration {
    /** Creates the Sales module composition. */
    public SalesConfiguration() {}

    /** Supplies a UTC clock for local order and reservation dates. */
    @Bean
    public Clock salesClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the entity-scoped Sales service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm customer and credit state
     * @param catalog SKU identity and unit data
     * @param pricing order-time price and tax snapshots
     * @param inventory order-linked stock reservations and issues
     * @param quotations accepted quotation conversion eligibility
     * @param clock deterministic order-date source
     * @return public Sales operations
     */
    @Bean
    public SalesService salesService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                     CatalogService catalog, PricingService pricing,
                                     InventoryService inventory, QuotationService quotations,
                                     @Qualifier("salesClock") Clock clock) {
        return new JdbcSalesService(jdbc, platform, crm, catalog, pricing, inventory, quotations, clock);
    }

    /**
     * Registers implemented Sales page routes in the shared navigation contract.
     * @return complete Sales navigation metadata
     */
    @Bean
    public ModuleNavigationContributor salesNavigationContributor() {
        return () -> List.of(new NavigationEntry("sales", "sales", NavigationGroup.CUSTOMERS_SALES, 5,
                "Sales Orders", "/sales", "orders", List.of(
                "/sales",
                "/sales/new",
                "/sales/orders/{id}",
                "/sales/returns/{id}",
                "/sales/backlog",
                "/sales/holds",
                "/sales/returns",
                "/sales/commissions",
                "/sales/billing"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
