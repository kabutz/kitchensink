// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.kitchensink.erp.demodata.config.DemoDataConfiguration;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quality.config.QualityConfiguration;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.config.FulfillmentConfiguration;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.config.RiskConfiguration;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.storefront.config.StorefrontConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Starts the local educational application.
 */
@SpringBootApplication
@Import({DemoDataConfiguration.class, PlatformConfiguration.class, CrmConfiguration.class,
        CatalogConfiguration.class, ManufacturingConfiguration.class, QualityConfiguration.class,
        PricingConfiguration.class,
        ProjectsConfiguration.class, AccountingConfiguration.class,
        WorkforceConfiguration.class, AssetsConfiguration.class, InventoryConfiguration.class,
        ProcurementConfiguration.class, QuotationConfiguration.class, SalesConfiguration.class,
        FulfillmentConfiguration.class, ServiceConfiguration.class, SubscriptionConfiguration.class,
        ReceivablesConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        RiskConfiguration.class, StorefrontConfiguration.class})
public class KitchenSinkApplication {
    /**
     * Constructs the application configuration.
     */
    public KitchenSinkApplication() {
    }

    /**
     * Starts Spring Boot.
     *
     * @param args command-line configuration overrides
     */
    public static void main(String[] args) {
        SpringApplication.run(KitchenSinkApplication.class, args);
    }

    /**
     * Loads a fictional dataset only when the launch command explicitly selects a profile.
     * @param environment resolved command-line options
     * @param demo transactional seed contract
     * @param platform registered local persona lookup
     * @return opt-in loader; ordinary startup does nothing
     */
    @Bean
    public ApplicationRunner loadDemoData(Environment environment, DemoDataService demo, PlatformService platform) {
        return args -> {
            String profile = environment.getProperty("erp.demo.profile");
            if (profile != null) {
                String endDate = environment.getProperty("erp.demo.end-date",
                        environment.getProperty("erp.demo.reference-date"));
                var run = demo.seed(platform.localActor("admin"),
                        org.kitchensink.erp.demodata.api.DemoProfile.valueOf(profile.toUpperCase(java.util.Locale.ROOT)),
                        endDate == null ? demo.defaultEndDate() : java.time.LocalDate.parse(endDate));
                System.out.println("DEMO_DATA_READY profile=" + run.profile() + " skus=" + run.skus()
                        + " customers=" + run.customers() + " suppliers=" + run.suppliers()
                        + " movements=" + run.movements() + " fingerprint=" + run.fingerprint());
            }
        };
    }

    /**
     * Checks first-party module identity and warns about non-loopback binding.
     * @param environment resolved application configuration
     * @return startup verification
     */
    @Bean
    public ApplicationRunner verifyRuntime(Environment environment) {
        return args -> {
            for (Class<?> type : new Class<?>[]{KitchenSinkApplication.class, DemoDataService.class, Actor.class,
                    PlatformService.class, CrmService.class, CatalogService.class, BomRevisionService.class,
                    QualityService.class,
                    PricingService.class, ProjectsService.class, AccountingService.class, ReportingService.class,
                    WorkforceService.class,
                    AssetService.class,
                    InventoryService.class, ProcurementService.class,
                    QuotationService.class, SalesService.class, FulfillmentService.class,
                    ShipmentPostingWorkflowService.class, InstalledAssetService.class, SubscriptionService.class,
                    ReceivablesService.class, PayablesService.class,
                    TreasuryService.class, RiskService.class, StorefrontService.class}) {
                if (!type.getModule().isNamed()) {
                    throw new IllegalStateException("Expected a named module for " + type.getName());
                }
                Module platform = PlatformService.class.getModule();
                Module crm = CrmService.class.getModule();
                Module catalog = CatalogService.class.getModule();
                Module manufacturing = BomRevisionService.class.getModule();
                Module quality = QualityService.class.getModule();
                Module pricing = PricingService.class.getModule();
                Module projects = ProjectsService.class.getModule();
                Module reporting = ReportingService.class.getModule();
                Module workforce = WorkforceService.class.getModule();
                Module assets = AssetService.class.getModule();
                Module accounting = AccountingService.class.getModule();
                Module inventory = InventoryService.class.getModule();
                Module procurement = ProcurementService.class.getModule();
                Module quotations = QuotationService.class.getModule();
                Module sales = SalesService.class.getModule();
                Module fulfillment = FulfillmentService.class.getModule();
                Module workflow = ShipmentPostingWorkflowService.class.getModule();
                Module service = InstalledAssetService.class.getModule();
                Module subscriptions = SubscriptionService.class.getModule();
                Module receivables = ReceivablesService.class.getModule();
                Module payables = PayablesService.class.getModule();
                Module treasury = TreasuryService.class.getModule();
                Module risk = RiskService.class.getModule();
                Module storefront = StorefrontService.class.getModule();
                if (!platform.canRead(Actor.class.getModule()) || platform.canRead(KitchenSinkApplication.class.getModule())
                        || !crm.canRead(PlatformService.class.getModule())
                        || !crm.canRead(Actor.class.getModule()) || crm.canRead(KitchenSinkApplication.class.getModule())
                        || !catalog.canRead(PlatformService.class.getModule())
                        || !catalog.canRead(Actor.class.getModule())
                        || catalog.canRead(KitchenSinkApplication.class.getModule())
                        || catalog.canRead(CrmService.class.getModule())
                        || !manufacturing.canRead(PlatformService.class.getModule())
                        || !manufacturing.canRead(CatalogService.class.getModule())
                        || !manufacturing.canRead(Actor.class.getModule())
                        || manufacturing.canRead(InventoryService.class.getModule())
                        || manufacturing.canRead(ProcurementService.class.getModule())
                        || manufacturing.canRead(KitchenSinkApplication.class.getModule())
                        || !quality.canRead(PlatformService.class.getModule())
                        || !quality.canRead(CatalogService.class.getModule())
                        || !quality.canRead(InventoryService.class.getModule())
                        || !quality.canRead(ProcurementService.class.getModule())
                        || !quality.canRead(Actor.class.getModule())
                        || quality.canRead(KitchenSinkApplication.class.getModule())
                        || !pricing.canRead(PlatformService.class.getModule())
                        || !pricing.canRead(CrmService.class.getModule())
                        || !pricing.canRead(CatalogService.class.getModule())
                        || !pricing.canRead(Actor.class.getModule())
                        || pricing.canRead(KitchenSinkApplication.class.getModule())
                        || !projects.canRead(PlatformService.class.getModule())
                        || !projects.canRead(CrmService.class.getModule())
                        || !projects.canRead(CatalogService.class.getModule())
                        || !projects.canRead(PricingService.class.getModule())
                        || !projects.canRead(Actor.class.getModule())
                        || projects.canRead(AccountingService.class.getModule())
                        || projects.canRead(KitchenSinkApplication.class.getModule())
                        || !workforce.canRead(PlatformService.class.getModule())
                        || !workforce.canRead(AccountingService.class.getModule())
                        || !workforce.canRead(Actor.class.getModule())
                        || workforce.canRead(ProjectsService.class.getModule())
                        || workforce.canRead(KitchenSinkApplication.class.getModule())
                        || !assets.canRead(PlatformService.class.getModule())
                        || !assets.canRead(CatalogService.class.getModule())
                        || !assets.canRead(AccountingService.class.getModule())
                        || !assets.canRead(Actor.class.getModule())
                        || assets.canRead(ProjectsService.class.getModule())
                        || assets.canRead(WorkforceService.class.getModule())
                        || assets.canRead(KitchenSinkApplication.class.getModule())
                        || !accounting.canRead(PlatformService.class.getModule())
                        || !accounting.canRead(Actor.class.getModule())
                        || accounting.canRead(CrmService.class.getModule())
                        || accounting.canRead(CatalogService.class.getModule())
                        || accounting.canRead(PricingService.class.getModule())
                        || accounting.canRead(KitchenSinkApplication.class.getModule())
                        || !reporting.canRead(PlatformService.class.getModule())
                        || !reporting.canRead(AccountingService.class.getModule())
                        || !reporting.canRead(Actor.class.getModule())
                        || reporting.canRead(CrmService.class.getModule())
                        || reporting.canRead(KitchenSinkApplication.class.getModule())
                        || !inventory.canRead(PlatformService.class.getModule())
                        || !inventory.canRead(CatalogService.class.getModule())
                        || !inventory.canRead(Actor.class.getModule())
                        || inventory.canRead(CrmService.class.getModule())
                        || inventory.canRead(PricingService.class.getModule())
                        || inventory.canRead(AccountingService.class.getModule())
                        || inventory.canRead(KitchenSinkApplication.class.getModule())
                        || !procurement.canRead(PlatformService.class.getModule())
                        || !procurement.canRead(CrmService.class.getModule())
                        || !procurement.canRead(CatalogService.class.getModule())
                        || !procurement.canRead(PricingService.class.getModule())
                        || !procurement.canRead(InventoryService.class.getModule())
                        || !procurement.canRead(Actor.class.getModule())
                        || procurement.canRead(AccountingService.class.getModule())
                        || procurement.canRead(KitchenSinkApplication.class.getModule())
                        || !quotations.canRead(PlatformService.class.getModule())
                        || !quotations.canRead(CrmService.class.getModule())
                        || !quotations.canRead(CatalogService.class.getModule())
                        || !quotations.canRead(PricingService.class.getModule())
                        || !quotations.canRead(InventoryService.class.getModule())
                        || !quotations.canRead(Actor.class.getModule())
                        || quotations.canRead(AccountingService.class.getModule())
                        || quotations.canRead(KitchenSinkApplication.class.getModule())
                        || !sales.canRead(PlatformService.class.getModule())
                        || !sales.canRead(CrmService.class.getModule())
                        || !sales.canRead(CatalogService.class.getModule())
                        || !sales.canRead(PricingService.class.getModule())
                        || !sales.canRead(InventoryService.class.getModule())
                        || !sales.canRead(QuotationService.class.getModule())
                        || !sales.canRead(Actor.class.getModule())
                        || sales.canRead(AccountingService.class.getModule())
                        || sales.canRead(KitchenSinkApplication.class.getModule())
                        || !fulfillment.canRead(PlatformService.class.getModule())
                        || !fulfillment.canRead(CatalogService.class.getModule())
                        || !fulfillment.canRead(InventoryService.class.getModule())
                        || !fulfillment.canRead(SalesService.class.getModule())
                        || !fulfillment.canRead(Actor.class.getModule())
                        || fulfillment.canRead(CrmService.class.getModule())
                        || fulfillment.canRead(PricingService.class.getModule())
                        || fulfillment.canRead(AccountingService.class.getModule())
                        || fulfillment.canRead(QuotationService.class.getModule())
                        || fulfillment.canRead(KitchenSinkApplication.class.getModule())
                        || !workflow.canRead(PlatformService.class.getModule())
                        || !workflow.canRead(FulfillmentService.class.getModule())
                        || !workflow.canRead(AccountingService.class.getModule())
                        || !workflow.canRead(Actor.class.getModule())
                        || !workflow.canRead(SalesService.class.getModule())
                        || !workflow.canRead(StorefrontService.class.getModule())
                        || workflow.canRead(CrmService.class.getModule())
                        || workflow.canRead(KitchenSinkApplication.class.getModule())
                        || !service.canRead(PlatformService.class.getModule())
                        || !service.canRead(CrmService.class.getModule())
                        || !service.canRead(CatalogService.class.getModule())
                        || !service.canRead(InventoryService.class.getModule())
                        || !service.canRead(SalesService.class.getModule())
                        || !service.canRead(FulfillmentService.class.getModule())
                        || !service.canRead(Actor.class.getModule())
                        || service.canRead(PricingService.class.getModule())
                        || service.canRead(AccountingService.class.getModule())
                        || service.canRead(KitchenSinkApplication.class.getModule())
                        || !subscriptions.canRead(PlatformService.class.getModule())
                        || !subscriptions.canRead(CrmService.class.getModule())
                        || !subscriptions.canRead(Actor.class.getModule())
                        || subscriptions.canRead(CatalogService.class.getModule())
                        || subscriptions.canRead(PricingService.class.getModule())
                        || subscriptions.canRead(SalesService.class.getModule())
                        || subscriptions.canRead(AccountingService.class.getModule())
                        || subscriptions.canRead(InventoryService.class.getModule())
                        || subscriptions.canRead(KitchenSinkApplication.class.getModule())
                        || !receivables.canRead(PlatformService.class.getModule())
                        || !receivables.canRead(CrmService.class.getModule())
                        || !receivables.canRead(CatalogService.class.getModule())
                        || !receivables.canRead(PricingService.class.getModule())
                        || !receivables.canRead(AccountingService.class.getModule())
                        || !receivables.canRead(SalesService.class.getModule())
                        || !receivables.canRead(FulfillmentService.class.getModule())
                        || !receivables.canRead(Actor.class.getModule())
                        || receivables.canRead(InventoryService.class.getModule())
                        || receivables.canRead(QuotationService.class.getModule())
                        || receivables.canRead(ProcurementService.class.getModule())
                        || receivables.canRead(KitchenSinkApplication.class.getModule())
                        || !payables.canRead(PlatformService.class.getModule())
                        || !payables.canRead(CrmService.class.getModule())
                        || !payables.canRead(PricingService.class.getModule())
                        || !payables.canRead(AccountingService.class.getModule())
                        || !payables.canRead(ProcurementService.class.getModule())
                        || !payables.canRead(Actor.class.getModule())
                        || payables.canRead(CatalogService.class.getModule())
                        || payables.canRead(InventoryService.class.getModule())
                        || payables.canRead(SalesService.class.getModule())
                        || payables.canRead(FulfillmentService.class.getModule())
                        || payables.canRead(QuotationService.class.getModule())
                        || payables.canRead(ReceivablesService.class.getModule())
                        || payables.canRead(KitchenSinkApplication.class.getModule())
                        || !treasury.canRead(PlatformService.class.getModule())
                        || !treasury.canRead(AccountingService.class.getModule())
                        || !treasury.canRead(ReceivablesService.class.getModule())
                        || !treasury.canRead(PayablesService.class.getModule())
                        || !treasury.canRead(Actor.class.getModule())
                        || treasury.canRead(CrmService.class.getModule())
                        || treasury.canRead(CatalogService.class.getModule())
                        || treasury.canRead(InventoryService.class.getModule())
                        || treasury.canRead(ProcurementService.class.getModule())
                        || treasury.canRead(SalesService.class.getModule())
                        || treasury.canRead(KitchenSinkApplication.class.getModule())
                        || !risk.canRead(PlatformService.class.getModule())
                        || !risk.canRead(CrmService.class.getModule())
                        || !risk.canRead(AccountingService.class.getModule())
                        || !risk.canRead(InventoryService.class.getModule())
                        || !risk.canRead(ProcurementService.class.getModule())
                        || !risk.canRead(SalesService.class.getModule())
                        || !risk.canRead(ReceivablesService.class.getModule())
                        || !risk.canRead(PayablesService.class.getModule())
                        || !risk.canRead(TreasuryService.class.getModule())
                        || !risk.canRead(PricingService.class.getModule())
                        || !risk.canRead(Actor.class.getModule())
                        || risk.canRead(CatalogService.class.getModule())
                        || risk.canRead(QuotationService.class.getModule())
                        || risk.canRead(FulfillmentService.class.getModule())
                        || !storefront.canRead(PlatformService.class.getModule())
                        || !storefront.canRead(CrmService.class.getModule())
                        || !storefront.canRead(CatalogService.class.getModule())
                        || !storefront.canRead(PricingService.class.getModule())
                        || !storefront.canRead(InventoryService.class.getModule())
                        || !storefront.canRead(Actor.class.getModule())
                        || storefront.canRead(AccountingService.class.getModule())
                        || storefront.canRead(ProcurementService.class.getModule())
                        || storefront.canRead(QuotationService.class.getModule())
                        || storefront.canRead(SalesService.class.getModule())
                        || storefront.canRead(FulfillmentService.class.getModule())
                        || storefront.canRead(SubscriptionService.class.getModule())
                        || storefront.canRead(ReceivablesService.class.getModule())
                        || storefront.canRead(PayablesService.class.getModule())
                        || storefront.canRead(TreasuryService.class.getModule())
                        || storefront.canRead(RiskService.class.getModule())
                        || storefront.canRead(KitchenSinkApplication.class.getModule())
                        || risk.canRead(KitchenSinkApplication.class.getModule())) {
                    throw new IllegalStateException("Platform module dependency boundaries are invalid");
                }
                System.getLogger(KitchenSinkApplication.class.getName()).log(System.Logger.Level.INFO,
                        "Verified named module: {0}", type.getModule().getName());
            }
            String address = environment.getProperty("server.address", "127.0.0.1");
            if (!"127.0.0.1".equals(address)) {
                System.getLogger(KitchenSinkApplication.class.getName()).log(System.Logger.Level.WARNING,
                        "Non-default bind address {0}: demo personas are not authentication.", address);
            }
        };
    }
}
