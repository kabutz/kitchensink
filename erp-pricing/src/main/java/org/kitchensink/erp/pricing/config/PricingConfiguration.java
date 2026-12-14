// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.config;

import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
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
}
