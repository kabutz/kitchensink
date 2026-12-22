// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.config;

import java.time.Clock;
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
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.internal.JdbcQuotationLoaderService;
import org.kitchensink.erp.quotations.internal.JdbcQuotationService;
import org.kitchensink.erp.quotations.loader.QuotationLoaderService;
import org.kitchensink.erp.quotations.web.QuotationController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;

/** Explicit composition for quotation persistence and local operator screens. */
@Configuration(proxyBeanMethods = false)
@Import(QuotationController.class)
public class QuotationConfiguration {
    /** Creates quotation configuration. */
    public QuotationConfiguration() {}

    /** Supplies a UTC business clock for quote validity decisions. */
    @Bean
    @Primary
    public Clock quotationClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the entity-scoped quotation service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm customer identity and credit review
     * @param catalog SKU master
     * @param pricing quote simulation
     * @param clock deterministic validity boundary
     * @return public quotation operations
     */
    @Bean
    public QuotationService quotationService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                               CatalogService catalog, PricingService pricing,
                                               @Qualifier("quotationClock") Clock clock) {
        return new JdbcQuotationService(jdbc, platform, crm, catalog, pricing, clock);
    }

    /**
     * Creates the restricted business-date quotation operations for the Demo Data module.
     * This service is not injected into quotation web routes.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm customer identity and credit review
     * @param catalog SKU master
     * @param pricing quote simulation
     * @param clock deterministic validity boundary
     * @return loader-only quotation operations
     */
    @Bean
    public QuotationLoaderService quotationLoaderService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                                          CatalogService catalog, PricingService pricing,
                                                          @Qualifier("quotationClock") Clock clock) {
        return new JdbcQuotationLoaderService(new JdbcQuotationService(jdbc, platform, crm, catalog, pricing, clock));
    }

    /**
     * Registers implemented quotation page routes in the shared navigation contract.
     * The standalone printable proposal is intentionally not a shell page route.
     * @return complete quotation navigation metadata
     */
    @Bean
    public ModuleNavigationContributor quotationNavigationContributor() {
        return () -> List.of(new NavigationEntry("quotations", "quotations", NavigationGroup.CUSTOMERS_SALES, 4,
                "Quotations", "/quotations", "document", List.of(
                "/quotations",
                "/quotations/{id}",
                "/quotations/{id}/revise"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
