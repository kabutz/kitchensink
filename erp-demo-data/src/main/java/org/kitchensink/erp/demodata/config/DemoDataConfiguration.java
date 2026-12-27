// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.config;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.internal.DemoPart;
import org.kitchensink.erp.demodata.internal.FiscalOpeningPart;
import org.kitchensink.erp.demodata.internal.FixedAssetHistoryPart;
import org.kitchensink.erp.demodata.internal.SubscriptionHistoryPart;
import org.kitchensink.erp.demodata.internal.JdbcDemoDataService;
import org.kitchensink.erp.demodata.internal.MasterDataPart;
import org.kitchensink.erp.demodata.internal.QuotationHistoryPart;
import org.kitchensink.erp.demodata.internal.B2BSalesHistoryPart;
import org.kitchensink.erp.demodata.internal.PurchaseHistoryPart;
import org.kitchensink.erp.demodata.internal.RetailSalesHistoryPart;
import org.kitchensink.erp.demodata.internal.SupplierPayablesHistoryPart;
import org.kitchensink.erp.demodata.internal.RiskContentPart;
import org.kitchensink.erp.demodata.internal.CustomerReturnHistoryPart;
import org.kitchensink.erp.demodata.internal.RetailSupplyChainHistoryPart;
import org.kitchensink.erp.demodata.internal.SerialSalesAssetHistoryPart;
import org.kitchensink.erp.demodata.internal.ServiceTicketHistoryPart;
import org.kitchensink.erp.demodata.internal.ProjectHistoryPart;
import org.kitchensink.erp.demodata.internal.DemoQualityInspectionHistoryPart;
import org.kitchensink.erp.demodata.internal.ManufacturingRecipeSupplyPart;
import org.kitchensink.erp.demodata.internal.ManufacturingSourceCostPart;
import org.kitchensink.erp.demodata.internal.ManufacturingProductionHistoryPart;
import org.kitchensink.erp.demodata.internal.WholesaleStoppedPayingHistoryPart;
import org.kitchensink.erp.demodata.web.DemoDataController;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.loader.WorkOrderProductionLoaderService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.loader.QuotationLoaderService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.loader.ServiceTicketLoaderService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.time.Clock;
import java.util.List;
/** Explicit composition; importing this configuration never loads demo records. */
@Configuration(proxyBeanMethods = false)
@Import(DemoDataController.class)
public class DemoDataConfiguration {
    /** Creates the demo configuration. */
    public DemoDataConfiguration() {}

    /** Registers the administrator-only demo-data page in the Management group.
     * @return the demo-data navigation contributor
     */
    @Bean
    public ModuleNavigationContributor demoDataNavigationContributor() {
        return () -> List.of(new NavigationEntry("demo-data", "demo-data", NavigationGroup.MANAGEMENT,
                3, "Demo data", "/demo-data", "reports", List.of("/demo-data"),
                Actor.Role.ADMIN, NavigationAvailability.AVAILABLE));
    }
    /**
     * Registers the part for one company; later content packages add their own ordered {@code DemoPart} beans.
     * Order values below 1000 are reserved for the packages of REQ-0002; the three companies come first.
     */
    @Bean
    @Order(100)
    public DemoPart manufacturingMasterData(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            QuotationService quotations, SalesService sales, ProjectsService projects, WorkforceService workforce) {
        return new MasterDataPart(0, platform, crm, catalog, pricing, inventory, procurement, quotations, sales,
                projects, workforce);
    }

    /** Registers the wholesale company part. */
    @Bean
    @Order(101)
    public DemoPart wholesaleMasterData(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            QuotationService quotations, SalesService sales, ProjectsService projects, WorkforceService workforce) {
        return new MasterDataPart(1, platform, crm, catalog, pricing, inventory, procurement, quotations, sales,
                projects, workforce);
    }

    /** Registers the retail company part. */
    @Bean
    @Order(102)
    public DemoPart retailMasterData(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            QuotationService quotations, SalesService sales, ProjectsService projects, WorkforceService workforce) {
        return new MasterDataPart(2, platform, crm, catalog, pricing, inventory, procurement, quotations, sales,
                projects, workforce);
    }

    /** Registers the Manufacturing fiscal periods and opening balances after its master-data part. */
    @Bean
    @Order(200)
    public DemoPart manufacturingFiscalOpening(PlatformService platform, AccountingService accounting,
                                               InventoryService inventory) {
        return new FiscalOpeningPart(platform, accounting, inventory, "DEMO-MFG");
    }

    /** Registers the Wholesale fiscal periods and opening balances after its master-data part. */
    @Bean
    @Order(201)
    public DemoPart wholesaleFiscalOpening(PlatformService platform, AccountingService accounting,
                                          InventoryService inventory) {
        return new FiscalOpeningPart(platform, accounting, inventory, "DEMO-WHOLESALE");
    }

    /** Registers the Retail fiscal periods and opening balances after its master-data part. */
    @Bean
    @Order(202)
    public DemoPart retailFiscalOpening(PlatformService platform, AccountingService accounting,
                                       InventoryService inventory) {
        return new FiscalOpeningPart(platform, accounting, inventory, "DEMO-RETAIL");
    }

    /** Registers Manufacturing's date-bounded B2B Sales and Receivables history after its opening balances. */
    @Bean
    @Order(300)
    public DemoPart manufacturingB2BSalesHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, SalesService sales, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, ReceivablesService receivables,
            AccountingService accounting) {
        return new B2BSalesHistoryPart(0, "DEMO-MFG", "MFG", platform, crm, catalog, pricing, inventory, sales,
                fulfillment, shipmentPosting, receivables, accounting);
    }

    /** Registers Wholesale's date-bounded B2B Sales and Receivables history after its opening balances. */
    @Bean
    @Order(301)
    public DemoPart wholesaleB2BSalesHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, SalesService sales, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, ReceivablesService receivables,
            AccountingService accounting) {
        return new B2BSalesHistoryPart(1, "DEMO-WHOLESALE", "WHL", platform, crm, catalog, pricing, inventory, sales,
                fulfillment, shipmentPosting, receivables, accounting);
    }

    /** Registers Retail's Storefront-backed B2C Sales and Receivables history. */
    @Bean
    @Order(302)
    public DemoPart retailSalesHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, StorefrontService storefront, SalesService sales,
            FulfillmentService fulfillment, ShipmentPostingWorkflowService shipmentPosting,
            ReceivablesService receivables, AccountingService accounting) {
        return new RetailSalesHistoryPart(platform, crm, catalog, pricing, inventory, storefront, sales, fulfillment,
                shipmentPosting, receivables, accounting);
    }

    /** Registers Retail's high-frequency linked return, disposition, credit and refund history. */
    @Bean
    @Order(310)
    public DemoPart retailCustomerReturnHistory(PlatformService platform, SalesService sales,
            FulfillmentService fulfillment, InventoryService inventory, ReceivablesService receivables,
            CustomerReturnPostingWorkflowService returnPosting) {
        return new CustomerReturnHistoryPart("DEMO-RETAIL", "RTL", true, platform, sales, fulfillment, inventory,
                receivables, returnPosting);
    }

    /** Registers Wholesale's lower-frequency linked return, disposition, credit and refund history. */
    @Bean
    @Order(311)
    public DemoPart wholesaleCustomerReturnHistory(PlatformService platform, SalesService sales,
            FulfillmentService fulfillment, InventoryService inventory, ReceivablesService receivables,
            CustomerReturnPostingWorkflowService returnPosting) {
        return new CustomerReturnHistoryPart("DEMO-WHOLESALE", "WHL", false, platform, sales, fulfillment,
                inventory, receivables, returnPosting);
    }

    /** Registers Manufacturing's historical quotation lifecycles after Sales history. */
    @Bean
    @Order(320)
    public DemoPart manufacturingQuotationHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, QuotationService quotations, QuotationLoaderService quotationLoader) {
        return new QuotationHistoryPart(0, platform, crm, catalog, pricing, quotations, quotationLoader);
    }

    /** Registers Wholesale's historical quotation lifecycles after Sales history. */
    @Bean
    @Order(321)
    public DemoPart wholesaleQuotationHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, QuotationService quotations, QuotationLoaderService quotationLoader) {
        return new QuotationHistoryPart(1, platform, crm, catalog, pricing, quotations, quotationLoader);
    }

    /** Registers Retail's historical quotation lifecycles after Sales history. */
    @Bean
    @Order(322)
    public DemoPart retailQuotationHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, QuotationService quotations, QuotationLoaderService quotationLoader) {
        return new QuotationHistoryPart(2, platform, crm, catalog, pricing, quotations, quotationLoader);
    }

    /** Registers Manufacturing's purchase orders and physical supplier receipts after Sales history. */
    @Bean
    @Order(400)
    public DemoPart manufacturingPurchaseHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            PurchaseReceiptPostingWorkflowService receiptPosting, ReceivablesService receivables) {
        return new PurchaseHistoryPart(0, "DEMO-MFG", "MFG", platform, crm, catalog, pricing, inventory,
                procurement, receiptPosting, receivables);
    }

    /** Registers Wholesale's purchase orders and physical supplier receipts after Sales history. */
    @Bean
    @Order(401)
    public DemoPart wholesalePurchaseHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            PurchaseReceiptPostingWorkflowService receiptPosting, ReceivablesService receivables) {
        return new PurchaseHistoryPart(1, "DEMO-WHOLESALE", "WHL", platform, crm, catalog, pricing, inventory,
                procurement, receiptPosting, receivables);
    }

    /** Registers Retail's purchase orders and physical supplier receipts after Sales history. */
    @Bean
    @Order(402)
    public DemoPart retailPurchaseHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            PurchaseReceiptPostingWorkflowService receiptPosting, ReceivablesService receivables) {
        return new PurchaseHistoryPart(2, "DEMO-RETAIL", "RTL", platform, crm, catalog, pricing, inventory,
                procurement, receiptPosting, receivables);
    }

    /** Registers Retail's late-delivery and repeated-stockout history before receipt-matched payables. */
    @Bean
    @Order(403)
    public DemoPart retailSupplyChainHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, ProcurementService procurement,
            SalesService sales, FulfillmentService fulfillment,
            PurchaseReceiptPostingWorkflowService receiptPosting, ShipmentPostingWorkflowService shipmentPosting,
            ReceivablesService receivables) {
        return new RetailSupplyChainHistoryPart(platform, crm, catalog, pricing, inventory, procurement,
                sales, fulfillment, receiptPosting, shipmentPosting, receivables);
    }

    /** Registers Manufacturing's component receipt and receiving inspections after purchase history. */
    @Bean
    @Order(410)
    public DemoPart manufacturingQualityInspectionHistory(PlatformService platform, CrmService crm,
            InventoryService inventory, CatalogService catalog, ProcurementService procurement,
            PurchaseReceiptPostingWorkflowService receiptPosting, QualityInspectionPlanService plans,
            QualityInspectionDispositionService dispositions, QualityService quality) {
        return new DemoQualityInspectionHistoryPart(platform, crm, inventory, catalog, procurement, receiptPosting,
                plans, dispositions, quality);
    }

    /** Registers Manufacturing recipes and purchased component stock before receipt-matched supplier settlements. */
    @Bean
    @Order(420)
    public DemoPart manufacturingRecipeSupply(PlatformService platform, CrmService crm, CatalogService catalog,
            InventoryService inventory, ProcurementService procurement,
            PurchaseReceiptPostingWorkflowService receiptPosting, BomRevisionService bomRevisions,
            RoutingService routings, WorkCenterRateService rates) {
        return new ManufacturingRecipeSupplyPart(platform, crm, catalog, inventory, procurement, receiptPosting,
                bomRevisions, routings, rates);
    }

    /** Registers dated Manufacturing payroll and overhead sources before production outputs. */
    @Bean
    @Order(425)
    public ManufacturingSourceCostPart manufacturingSourceCostHistory(PlatformService platform,
            AccountingService accounting, CrmService crm, WorkforceService workforce,
            WorkforcePostingWorkflowService payrollPosting, PayablesService payables) {
        return new ManufacturingSourceCostPart(platform, accounting, crm, workforce, payrollPosting, payables);
    }

    /** Registers dated Manufacturing orders and Workflow-posted production output before supplier settlements. */
    @Bean
    @Order(430)
    public DemoPart manufacturingProductionHistory(PlatformService platform, CatalogService catalog,
            InventoryService inventory, WorkOrderService workOrders, WorkOrderProductionService production,
            WorkOrderProductionLoaderService productionLoader, RoutingService routings,
            ProductionRunWorkflowService productionRuns, OutputReportWorkflowService outputReports) {
        return new ManufacturingProductionHistoryPart(platform, catalog, inventory, workOrders, production,
                productionLoader, routings, productionRuns, outputReports);
    }

    /** Registers Manufacturing's receipt-matched supplier invoices and Treasury-settled payments. */
    @Bean
    @Order(480)
    public DemoPart manufacturingSupplierPayablesHistory(PlatformService platform, ProcurementService procurement,
            PayablesService payables, AccountingService accounting, TreasuryService treasury,
            WorkflowService workflow) {
        return new SupplierPayablesHistoryPart("DEMO-MFG", "MFG", platform, procurement, payables,
                accounting, treasury, workflow);
    }

    /** Registers Wholesale's receipt-matched supplier invoices and Treasury-settled payments. */
    @Bean
    @Order(481)
    public DemoPart wholesaleSupplierPayablesHistory(PlatformService platform, ProcurementService procurement,
            PayablesService payables, AccountingService accounting, TreasuryService treasury,
            WorkflowService workflow) {
        return new SupplierPayablesHistoryPart("DEMO-WHOLESALE", "WHL", platform, procurement, payables,
                accounting, treasury, workflow);
    }

    /** Registers Retail's receipt-matched supplier invoices and Treasury-settled payments. */
    @Bean
    @Order(482)
    public DemoPart retailSupplierPayablesHistory(PlatformService platform, ProcurementService procurement,
            PayablesService payables, AccountingService accounting, TreasuryService treasury,
            WorkflowService workflow) {
        return new SupplierPayablesHistoryPart("DEMO-RETAIL", "RTL", platform, procurement, payables,
                accounting, treasury, workflow);
    }

    /** Registers serial-tracked sales with delivered proof and installed assets in all three demo companies. */
    @Bean
    @Order(490)
    public DemoPart serialSalesAssetHistory(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, SalesService sales, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, ReceivablesService receivables,
            AccountingService accounting, TreasuryService treasury, InstalledAssetService installedAssets) {
        return new SerialSalesAssetHistoryPart(platform, crm, catalog, pricing, inventory, sales, fulfillment,
                shipmentPosting, receivables, accounting, treasury, installedAssets);
    }

    /** Registers dated Service ticket history after delivered serial assets exist. */
    @Bean
    @Order(491)
    public DemoPart serviceTicketHistory(PlatformService platform, InstalledAssetService installedAssets,
                                         ServiceTicketLoaderService tickets) {
        return new ServiceTicketHistoryPart(platform, installedAssets, tickets);
    }

    /** Registers dated Projects/Workforce history before the monthly payroll period locks are created. */
    @Bean
    @Order(415)
    public DemoPart projectHistory(PlatformService platform, ProjectsService projects, WorkforceService workforce) {
        return new ProjectHistoryPart(platform, projects, workforce);
    }

    /** Registers a Wholesale customer who paid older invoices and then stopped paying. */
    @Bean
    @Order(479)
    public DemoPart wholesaleStoppedPayingHistory(PlatformService platform, CrmService crm,
                                                  ReceivablesService receivables) {
        return new WholesaleStoppedPayingHistoryPart(platform, crm, receivables);
    }

    /** Registers Manufacturing's fixed-asset acquisition, depreciation and impairment history. */
    @Bean
    @Order(460)
    public DemoPart manufacturingFixedAssetHistory(PlatformService platform, AccountingService accounting,
            CrmService crm, CatalogService catalog, PayablesService payables,
            AssetService assets, FixedAssetPostingWorkflowService workflow) {
        return new FixedAssetHistoryPart("DEMO-MFG", "MFG", 0, platform, accounting, crm, catalog,
                payables, assets, workflow);
    }

    /** Registers Wholesale's fixed-asset acquisition, depreciation and impairment history. */
    @Bean
    @Order(461)
    public DemoPart wholesaleFixedAssetHistory(PlatformService platform, AccountingService accounting,
            CrmService crm, CatalogService catalog, PayablesService payables,
            AssetService assets, FixedAssetPostingWorkflowService workflow) {
        return new FixedAssetHistoryPart("DEMO-WHOLESALE", "WHL", 1, platform, accounting, crm, catalog,
                payables, assets, workflow);
    }

    /** Registers Retail's fixed-asset acquisition, depreciation and impairment history. */
    @Bean
    @Order(462)
    public DemoPart retailFixedAssetHistory(PlatformService platform, AccountingService accounting,
            CrmService crm, CatalogService catalog, PayablesService payables,
            AssetService assets, FixedAssetPostingWorkflowService workflow) {
        return new FixedAssetHistoryPart("DEMO-RETAIL", "RTL", 2, platform, accounting, crm, catalog,
                payables, assets, workflow);
    }

    /** Registers Manufacturing's contract, usage, catch-up and posted billing history after fixed assets. */
    @Bean
    @Order(470)
    public DemoPart manufacturingSubscriptionHistory(PlatformService platform, CrmService crm,
            SubscriptionService subscriptions, SubscriptionBillingWorkflowService billing,
            ReceivablesService receivables, @Qualifier("subscriptionClock") Clock clock) {
        return new SubscriptionHistoryPart("DEMO-MFG", "MFG", 0, clock, platform, crm, subscriptions,
                billing, receivables);
    }

    /** Registers Wholesale's contract, usage, catch-up and posted billing history after fixed assets. */
    @Bean
    @Order(471)
    public DemoPart wholesaleSubscriptionHistory(PlatformService platform, CrmService crm,
            SubscriptionService subscriptions, SubscriptionBillingWorkflowService billing,
            ReceivablesService receivables, @Qualifier("subscriptionClock") Clock clock) {
        return new SubscriptionHistoryPart("DEMO-WHOLESALE", "WHL", 1, clock, platform, crm, subscriptions,
                billing, receivables);
    }

    /** Registers Retail's contract, usage, catch-up and posted billing history after fixed assets. */
    @Bean
    @Order(472)
    public DemoPart retailSubscriptionHistory(PlatformService platform, CrmService crm,
            SubscriptionService subscriptions, SubscriptionBillingWorkflowService billing,
            ReceivablesService receivables, @Qualifier("subscriptionClock") Clock clock) {
        return new SubscriptionHistoryPart("DEMO-RETAIL", "RTL", 2, clock, platform, crm, subscriptions,
                billing, receivables);
    }

    /** Registers Manufacturing's risks, incidents and items awaiting approval. */
    @Bean
    @Order(350)
    public DemoPart manufacturingRiskContent(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, ProcurementService procurement, SalesService sales,
            PayablesService payables, RiskService risk) {
        return new RiskContentPart(0, platform, crm, catalog, pricing, procurement, sales, payables, risk);
    }

    /** Registers Wholesale's risks, incidents and items awaiting approval. */
    @Bean
    @Order(351)
    public DemoPart wholesaleRiskContent(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, ProcurementService procurement, SalesService sales,
            PayablesService payables, RiskService risk) {
        return new RiskContentPart(1, platform, crm, catalog, pricing, procurement, sales, payables, risk);
    }

    /** Registers Retail's risks, incidents and items awaiting approval. */
    @Bean
    @Order(352)
    public DemoPart retailRiskContent(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, ProcurementService procurement, SalesService sales,
            PayablesService payables, RiskService risk) {
        return new RiskContentPart(2, platform, crm, catalog, pricing, procurement, sales, payables, risk);
    }

    /** Wires the load engine to every registered part, in order. */
    @Bean
    public DemoDataService demoDataService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
            PlatformService platform, ObjectProvider<DemoPart> parts, Clock clock,
            @Value("${kitchensink.demo.allow-tiny:false}") boolean allowTiny,
            @Value("${kitchensink.demo.allow-large-profile-run:false}") boolean allowManualLargeProfileRun) {
        return new JdbcDemoDataService(jdbc, transactionManager, platform, parts.orderedStream().toList(), clock,
                allowTiny, allowManualLargeProfileRun);
    }
}
