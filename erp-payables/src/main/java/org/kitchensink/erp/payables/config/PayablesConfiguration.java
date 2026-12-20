// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.config;

import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.internal.JdbcPayablesService;
import org.kitchensink.erp.payables.web.PayablesController;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Wires Payables use cases to public business contracts and transaction-aware JDBC. */
@Configuration(proxyBeanMethods = false)
@Import(PayablesController.class)
public class PayablesConfiguration {
    /** Creates the Payables module composition. */
    public PayablesConfiguration() {}

    /**
     * Registers Payables pages in the shared application navigation.
     * @return Payables navigation metadata
     */
    @Bean
    public ModuleNavigationContributor payablesNavigationContributor() {
        return () -> List.of(new NavigationEntry("payables", "payables", NavigationGroup.FINANCE, 1,
                "Accounts Payable", "/payables", "payables",
                List.of("/payables", "/payables/invoices/{id}", "/payables/payments",
                        "/payables/payments/{id}", "/payables/aging", "/payables/proposals",
                        "/payables/proposals/{id}", "/payables/statements"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

    /**
     * Creates the entity-scoped Payables service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm supplier identity
     * @param pricing tax rule resolution
     * @param accounting GL posting via role-mapped accounts
     * @param procurement PO and receipt quantities
     * @return public Payables operations
     */
    @Bean
    public PayablesService payablesService(JdbcTemplate jdbc, PlatformService platform,
                                           CrmService crm, PricingService pricing,
                                           AccountingService accounting, ProcurementService procurement) {
        return new JdbcPayablesService(jdbc, platform, crm, pricing, accounting, procurement);
    }
}
