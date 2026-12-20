// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.config;

import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.internal.JdbcRiskService;
import org.kitchensink.erp.risk.web.RiskController;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Wires Risk use cases to CRM, Sales, AR/AP, Procurement, Inventory and Pricing. */
@Configuration(proxyBeanMethods = false)
@Import(RiskController.class)
public class RiskConfiguration {
    /** Creates the Risk module composition. */
    public RiskConfiguration() {}

    /**
     * Registers Risk pages in the shared application navigation.
     * @return Risk navigation metadata
     */
    @Bean
    public ModuleNavigationContributor riskNavigationContributor() {
        return () -> List.of(new NavigationEntry("risk", "risk", NavigationGroup.MANAGEMENT, 0,
                "Risk", "/risk", "reports",
                List.of("/risk", "/risk/items/{id}", "/risk/exposure", "/risk/concentration",
                        "/risk/overdue", "/risk/fx", "/risk/obsolete", "/risk/incidents",
                        "/risk/scenarios", "/risk/scenarios/{id}", "/risk/scenario-comparisons",
                        "/risk/scenario-comparisons/{id}"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

    /**
     * Creates the entity-scoped Risk service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm credit status and accounts
     * @param sales open order uninvoiced quantities
     * @param receivables open AR and aging
     * @param payables open AP and aging
     * @param procurement open purchase orders
     * @param inventory valuation and movements
     * @param pricing FX observations
     * @return public Risk operations
     */
    @Bean
    public RiskService riskService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                   SalesService sales, ReceivablesService receivables,
                                   PayablesService payables, ProcurementService procurement,
                                   InventoryService inventory, PricingService pricing) {
        return new JdbcRiskService(jdbc, platform, crm, sales, receivables, payables,
                procurement, inventory, pricing);
    }
}
