// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.fulfillment.config.FulfillmentConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.kitchensink.erp.storefront.config.StorefrontConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.risk.config.RiskConfiguration;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.demodata.config.DemoDataConfiguration;
import org.kitchensink.erp.quality.config.QualityConfiguration;
/** Real public-service wiring with disposable migrated H2. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        AccountingConfiguration.class, PricingConfiguration.class, InventoryConfiguration.class,
        FulfillmentConfiguration.class, ReceivablesConfiguration.class, ProcurementConfiguration.class,
        QuotationConfiguration.class, SalesConfiguration.class, ProjectsConfiguration.class,
        WorkforceConfiguration.class, StorefrontConfiguration.class, PayablesConfiguration.class,
        RiskConfiguration.class, AssetsConfiguration.class, ManufacturingConfiguration.class,
        ServiceConfiguration.class, SubscriptionConfiguration.class, TreasuryConfiguration.class,
        QualityConfiguration.class,
        DemoDataConfiguration.class, DemoDataTestShellContextAdvice.class})
public class DemoDataTestApplication {
    /** Creates the test configuration. */
    public DemoDataTestApplication() {}
}
