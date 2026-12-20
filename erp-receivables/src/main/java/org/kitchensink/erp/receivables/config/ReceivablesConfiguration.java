// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.receivables.internal.JdbcReceivablesService;
import org.kitchensink.erp.receivables.web.ReceivablesController;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Wires Receivables use cases to public business contracts and transaction-aware JDBC. */
@Configuration(proxyBeanMethods = false)
@Import(ReceivablesController.class)
public class ReceivablesConfiguration {
    /** Creates the Receivables module composition. */
    public ReceivablesConfiguration() {}

    /**
     * Registers Receivables pages in the shared application navigation.
     * @return Receivables navigation metadata
     */
    @Bean
    public ModuleNavigationContributor receivablesNavigationContributor() {
        return () -> List.of(new NavigationEntry("receivables", "receivables", NavigationGroup.FINANCE, 0,
                "Accounts Receivable", "/receivables", "receivables",
                List.of("/receivables", "/receivables/invoices/{id}", "/receivables/debits/{id}",
                        "/receivables/credits/{id}", "/receivables/payments", "/receivables/payments/{id}",
                        "/receivables/aging", "/receivables/collections", "/receivables/statements",
                        "/receivables/dunning"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

    /** Supplies a UTC clock for invoice, credit and payment dates. */
    @Bean
    public Clock receivablesClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the entity-scoped Receivables service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param crm customer identity
     * @param catalog optional SKU validation for customer invoices
     * @param pricing tax rule resolution for manual and subscription invoices
     * @param accounting GL posting via role-mapped accounts
     * @param sales billable quantities and invoiced allocation
     * @param fulfillment optional shipment reference validation
     * @param clock deterministic business-date source
     * @return public Receivables operations
     */
    @Bean
    public ReceivablesService receivablesService(JdbcTemplate jdbc, PlatformService platform,
                                                 CrmService crm, CatalogService catalog,
                                                 PricingService pricing, AccountingService accounting,
                                                 SalesService sales, FulfillmentService fulfillment,
                                                 @Qualifier("receivablesClock") Clock clock) {
        return new JdbcReceivablesService(jdbc, platform, crm, catalog, pricing, accounting,
                sales, fulfillment, clock);
    }
}
