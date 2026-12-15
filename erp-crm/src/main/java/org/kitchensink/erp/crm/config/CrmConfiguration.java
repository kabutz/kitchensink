// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.config;

import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.internal.JdbcCrmService;
import org.kitchensink.erp.crm.internal.JdbcCrmWorkflowService;
import org.kitchensink.erp.crm.web.CrmController;
import org.kitchensink.erp.crm.web.CrmWorkflowController;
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

}
