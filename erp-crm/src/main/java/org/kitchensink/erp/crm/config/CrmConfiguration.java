// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.config;

import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.internal.JdbcCrmService;
import org.kitchensink.erp.crm.internal.JdbcCrmWorkflowService;
import org.kitchensink.erp.crm.web.CrmController;
import org.kitchensink.erp.crm.web.CrmWorkflowController;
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

/** Explicitly wires CRM use cases and routes into the application context. */
@Configuration(proxyBeanMethods = false)
@Import({CrmController.class, CrmWorkflowController.class})
public class CrmConfiguration {
    /** Creates CRM configuration. */
    public CrmConfiguration() {}

    /**
     * Creates the entity-scoped CRM service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access and shared audit operations
     * @return CRM public use-case contract
     */
    @Bean
    public CrmService crmService(JdbcTemplate jdbc, PlatformService platform) {
        return new JdbcCrmService(jdbc, platform);
    }

    /**
     * Creates the entity-scoped pipeline and engagement service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access and shared audit operations
     * @param crm account and contact API for lead conversion
     * @return CRM workflow contract
     */
    @Bean
    public CrmWorkflowService crmWorkflowService(JdbcTemplate jdbc, PlatformService platform, CrmService crm) {
        return new JdbcCrmWorkflowService(jdbc, platform, crm);
    }

    /**
     * Registers implemented CRM page routes in the shared navigation contract.
     * @return complete CRM navigation metadata
     */
    @Bean
    public ModuleNavigationContributor crmNavigationContributor() {
        return () -> List.of(new NavigationEntry("crm", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "CRM", "/crm/accounts", "customers", List.of(
                "/crm/accounts",
                "/crm/accounts/{id}",
                "/crm/accounts/merge-preview",
                "/crm/leads",
                "/crm/leads/{id}",
                "/crm/leads/{id}/convert",
                "/crm/opportunities",
                "/crm/activities",
                "/crm/territories",
                "/crm/campaigns",
                "/crm/campaigns/{id}"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

}
