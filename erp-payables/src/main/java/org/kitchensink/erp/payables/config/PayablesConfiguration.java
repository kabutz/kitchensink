// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.config;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.CrmService;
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
