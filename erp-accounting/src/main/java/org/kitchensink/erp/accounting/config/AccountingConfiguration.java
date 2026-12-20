// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.config;

import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.internal.JdbcAccountingService;
import org.kitchensink.erp.accounting.web.AccountingController;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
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
     * Registers Accounting pages in the shared application navigation.
     * @return Accounting navigation metadata
     */
    @Bean
    public ModuleNavigationContributor accountingNavigationContributor() {
        return () -> List.of(
                new NavigationEntry("accounting", "accounting", NavigationGroup.FINANCE, 2,
                        "General Ledger", "/accounting", "ledger",
                        List.of("/accounting", "/accounting/journal/{id}", "/accounting/batch/{id}",
                                "/accounting/source-journals", "/accounting/consolidation",
                                "/accounting/consolidation/{id}", "/accounting/periods/{id}/checklist",
                                "/accounting/accruals"),
                        Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("reports", "accounting", NavigationGroup.FINANCE, 3,
                        "Financial Statements", "/accounting/reports", "reports",
                        List.of("/accounting/reports"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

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
