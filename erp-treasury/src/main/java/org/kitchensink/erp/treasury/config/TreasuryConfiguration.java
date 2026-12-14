// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.config;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.treasury.internal.JdbcTreasuryService;
import org.kitchensink.erp.treasury.web.TreasuryController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Wires Treasury use cases to Accounting, Receivables and Payables public contracts. */
@Configuration(proxyBeanMethods = false)
@Import(TreasuryController.class)
public class TreasuryConfiguration {
    /** Creates the Treasury module composition. */
    public TreasuryConfiguration() {}

    /**
     * Creates the entity-scoped Treasury service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit
     * @param accounting role-mapped GL posting and trial balance
     * @param receivables customer payments and open invoices
     * @param payables supplier payments and open invoices
     * @return public Treasury operations
     */
    @Bean
    public TreasuryService treasuryService(JdbcTemplate jdbc, PlatformService platform,
                                           AccountingService accounting,
                                           ReceivablesService receivables,
                                           PayablesService payables) {
        return new JdbcTreasuryService(jdbc, platform, accounting, receivables, payables);
    }
}
