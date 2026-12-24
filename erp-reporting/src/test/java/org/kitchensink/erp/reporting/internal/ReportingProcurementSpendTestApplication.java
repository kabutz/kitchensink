// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Isolated report test composition with real Procurement and Payables services and one unqualified test Clock. */
@SpringBootConfiguration
@EnableAutoConfiguration(excludeName = "org.kitchensink.erp.workflow.config.WorkflowConfiguration")
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ProcurementConfiguration.class, PayablesConfiguration.class,
        ReportingProcurementSpendTestSupportConfiguration.class, ReportingTestShellContextAdvice.class})
public class ReportingProcurementSpendTestApplication {
    /** Creates the procurement spend report test application. */
    public ReportingProcurementSpendTestApplication() {}
}