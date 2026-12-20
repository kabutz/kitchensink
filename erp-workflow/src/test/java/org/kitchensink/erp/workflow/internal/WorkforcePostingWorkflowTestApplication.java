// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Focused composition with a controlled Workforce clock and real posting owners. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ServiceConfiguration.class, ReceivablesConfiguration.class, WorkforceConfiguration.class,
        ProcurementConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        SubscriptionConfiguration.class, ProjectsConfiguration.class, WorkflowConfiguration.class,
        AssetsConfiguration.class,
        ManufacturingConfiguration.class})
public class WorkforcePostingWorkflowTestApplication {
    /** Creates the integration-test application configuration. */
    public WorkforcePostingWorkflowTestApplication() {}

    /** Supplies a fixed UTC time for deterministic Workforce source snapshots.
     * @return fixed Workforce clock
     */
    @Bean
    @Primary
    @Qualifier("workforceClock")
    public Clock fixedWorkforceClock() {
        return Clock.fixed(Instant.parse("2030-07-01T10:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies unrelated Sales and Fulfillment boundaries not exercised by this posting slice. */
    @Bean
    @Primary
    public SalesService workflowTestSalesService() {
        return Mockito.mock(SalesService.class);
    }

    /** Supplies the unrelated Fulfillment API boundary for Workflow's shipment slice. */
    @Bean
    @Primary
    public FulfillmentService workflowTestFulfillmentService() {
        return Mockito.mock(FulfillmentService.class);
    }
}