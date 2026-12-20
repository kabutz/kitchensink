// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.config;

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
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.internal.JdbcProcurementService;
import org.kitchensink.erp.procurement.web.ProcurementController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for Procurement commands, queries and local operator screens. */
@Configuration(proxyBeanMethods = false)
@Import(ProcurementController.class)
public class ProcurementConfiguration {
    /** Creates the procurement module configuration. */
    public ProcurementConfiguration() {}

    /** Supplies the UTC business clock used for RFQ and bid date checks. */
    @Bean
    public Clock procurementClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the entity-scoped procurement use cases.
     * @param jdbc transaction-aware database access
     * @param platform entity authorization, functional currency and shared audit
     * @param crm supplier account validation
     * @param catalog SKU identity and unit conversion
     * @param pricing explicit FX observations for approval snapshots
     * @return public procurement commands and queries
     */
    @Bean
    public ProcurementService procurementService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                                   CatalogService catalog, PricingService pricing, Clock clock) {
        return new JdbcProcurementService(jdbc, platform, crm, catalog, pricing, clock);
    }

    /**
     * Contributes the procurement landing page and its implemented page routes to the shared shell.
     * @return procurement navigation metadata
     */
    @Bean
    public ModuleNavigationContributor procurementNavigationContributor() {
        return () -> List.of(new NavigationEntry("procurement", "procurement", NavigationGroup.OPERATIONS,
                1, "Procurement", "/procurement", "procurement", List.of(
                "/procurement", "/procurement/requisitions/{id}", "/procurement/rfqs/{id}",
                "/procurement/orders/{id}", "/procurement/receipts/{id}"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
