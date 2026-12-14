// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.config;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.internal.JdbcAccountingService;
import org.kitchensink.erp.accounting.web.AccountingController;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for ledger services and operator screens. */
@Configuration(proxyBeanMethods = false)
@Import(AccountingController.class)
public class AccountingConfiguration {
    /** Creates the accounting module configuration. */
    public AccountingConfiguration() {}

    /**
     * Creates the entity-scoped accounting service.
     * @param jdbc transaction-aware database access
     * @param platform entity access, fiscal-period guard and audit contract
     * @return public accounting commands and queries
     */
    @Bean
    public AccountingService accountingService(JdbcTemplate jdbc, PlatformService platform) {
        return new JdbcAccountingService(jdbc, platform);
    }
}
