// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.config.FulfillmentConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition with real module services and one shared datasource. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({AccountingConfiguration.class, CatalogConfiguration.class, CrmConfiguration.class,
         FulfillmentConfiguration.class, InventoryConfiguration.class, PayablesConfiguration.class,
         PlatformConfiguration.class, PricingConfiguration.class, ProcurementConfiguration.class,
         QuotationConfiguration.class, ReceivablesConfiguration.class, SalesConfiguration.class,
         ServiceConfiguration.class, SubscriptionConfiguration.class, TreasuryConfiguration.class,
         ProjectsConfiguration.class, WorkflowConfiguration.class,
        AssetsConfiguration.class,
        ManufacturingConfiguration.class, WorkforceConfiguration.class})
public class ShipmentPostingWorkflowTestApplication {
    /** Creates the integration-test application configuration. */
    public ShipmentPostingWorkflowTestApplication() {}
}