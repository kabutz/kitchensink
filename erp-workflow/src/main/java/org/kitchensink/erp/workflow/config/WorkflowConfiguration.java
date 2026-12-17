// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.config;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.internal.JdbcShipmentPostingWorkflowService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit Workflow composition using public contracts of adjacent modules. */
@AutoConfiguration
public class WorkflowConfiguration {
    /** Creates the Workflow configuration. */
    public WorkflowConfiguration() {}

    /** Creates shipment posting orchestration on the shared transaction-aware JDBC connection.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity ownership and functional-currency reads
     * @param fulfillment owner of physical shipment confirmation and stock effects
     * @param accounting owner of journal posting and role-based accounts
     * @return public shipment posting operations
     */
    @Bean
    public ShipmentPostingWorkflowService shipmentPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, FulfillmentService fulfillment,
            AccountingService accounting) {
        return new JdbcShipmentPostingWorkflowService(jdbc, platform, fulfillment, accounting);
    }
}