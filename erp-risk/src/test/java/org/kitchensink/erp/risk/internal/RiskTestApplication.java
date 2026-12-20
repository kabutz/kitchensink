// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.config.FulfillmentConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.risk.config.RiskConfiguration;
import org.kitchensink.erp.risk.web.RiskTestCsrfAdvice;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition with real module APIs, Flyway migrations and shared transactions. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ProcurementConfiguration.class, QuotationConfiguration.class, SalesConfiguration.class,
        FulfillmentConfiguration.class, ReceivablesConfiguration.class, PayablesConfiguration.class,
        TreasuryConfiguration.class, RiskConfiguration.class, RiskTestCsrfAdvice.class})
public class RiskTestApplication {
    /** Creates the risk integration-test application. */
    public RiskTestApplication() {}
}
