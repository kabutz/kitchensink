// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.config;

import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.internal.JdbcPricingService;
import org.kitchensink.erp.pricing.web.PricingController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition configuration for price use cases and local operator screens. */
@Configuration(proxyBeanMethods = false)
@Import(PricingController.class)
public class PricingConfiguration {
    /** Creates pricing configuration. */
    public PricingConfiguration() {}

    /**
     * Creates the entity-scoped pricing service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and audit contract
     * @param crm customer account contract
     * @param catalog product and SKU contract
     * @return public pricing use-case contract
     */
    @Bean
    public PricingService pricingService(JdbcTemplate jdbc, PlatformService platform,
                                          CrmService crm, CatalogService catalog) {
        return new JdbcPricingService(jdbc, platform, crm, catalog);
    }

    /**
     * Registers implemented Pricing page routes in the shared navigation contract.
     * @return complete Pricing navigation metadata
     */
    @Bean
    public ModuleNavigationContributor pricingNavigationContributor() {
        return () -> List.of(new NavigationEntry("pricing", "pricing", NavigationGroup.CUSTOMERS_SALES, 3,
                "Pricing", "/pricing", "pricing", List.of(
                "/pricing",
                "/pricing/contract",
                "/pricing/book",
                "/pricing/history",
                "/pricing/simulate"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
