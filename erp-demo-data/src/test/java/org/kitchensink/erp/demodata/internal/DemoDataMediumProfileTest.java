// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002: verifies the Medium size's configured master volume and curated transactions. */
@SpringBootTest(properties = {
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,classpath:META-INF/kitchensink/projects/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration,classpath:META-INF/kitchensink/risk/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
                + "classpath:META-INF/kitchensink/service/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
                + "classpath:META-INF/kitchensink/workflow/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration,"
                + "classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@org.junit.jupiter.api.Tag("slow")
class DemoDataMediumProfileTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final String MEDIUM_DATABASE_URL_PROPERTY = "kitchensink.demo.medium.datasource-url";
    private static final String DEFAULT_MEDIUM_DATABASE_URL =
            "jdbc:h2:mem:demo-data-medium-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000";

    @DynamicPropertySource
    static void mediumDatabaseUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty(
                MEDIUM_DATABASE_URL_PROPERTY, DEFAULT_MEDIUM_DATABASE_URL));
    }
    @Autowired DemoDataService demo;
    @Autowired CrmService crm;
    @Autowired PlatformService platform;
    @Autowired AssetService assets;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired BomRevisionService bomRevisions;
    @Autowired RoutingService routings;
    @Autowired WorkCenterRateService rates;
    @Autowired ProcurementService procurement;
    @Autowired SalesService sales;
    @Autowired ReceivablesService receivables;
    @Autowired AccountingService accounting;
    @Autowired Clock clock;
    @Autowired WorkOrderService workOrders;
    @Autowired WorkOrderProductionService production;
    @Autowired PricingService pricing;
    @Autowired PayablesService payables;
    @Autowired TreasuryService treasury;
    @Autowired RiskService risk;
    @Autowired StorefrontService storefront;
    @Autowired FulfillmentService fulfillment;
    @Autowired CustomerReturnPostingWorkflowService customerReturnPosting;
    @Autowired SubscriptionService subscriptions;
    @Autowired SubscriptionBillingWorkflowService subscriptionBilling;
    @Autowired QualityInspectionPlanService qualityPlans;
    @Autowired QualityInspectionDispositionService qualityDispositions;
    @Autowired QualityService quality;
    @Autowired InstalledAssetService installedAssets;
    @Autowired ServiceTicketService serviceTickets;
    @Autowired ProjectsService projects;
    @Autowired WorkforceService workforce;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    /** DEMO-04: creates and counts the default volume in its own disposable database. */
    @Test
    void mediumProfileCreatesDeclaredVolumeAndCuratedTransactions(TestReporter reporter) throws Exception {
        Instant loadingStartedAt = Instant.now();
        long seedStartedAt = System.nanoTime();
        var run = demo.seed(ADMIN, DemoProfile.MEDIUM, DATE);
        long seedElapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - seedStartedAt);
        String configuredDatabaseUrl = System.getProperty(MEDIUM_DATABASE_URL_PROPERTY,
                DEFAULT_MEDIUM_DATABASE_URL);
        String actualDatabaseUrl;
        try (var connection = jdbc.getDataSource().getConnection()) {
            actualDatabaseUrl = connection.getMetaData().getURL();
        }
        assertEquals(configuredDatabaseUrl.startsWith("jdbc:h2:file:"),
                actualDatabaseUrl.startsWith("jdbc:h2:file:"), "Medium test H2 storage mode");
        ManufacturingProductionHistoryAssertions.assertHistory(ADMIN, run, platform, workOrders, production,
                inventory, accounting, clock);
        ManufacturingRecipeAssertions.assertRecipe(ADMIN, run, platform, catalog, bomRevisions, routings, rates,
                inventory, procurement);
        assertRiskCustomerLookupRequiresLaterPage();
        var purchaseHistory = PurchaseHistoryAssertions.assertHistory(ADMIN, run, platform, catalog, inventory,
                procurement, fulfillment, receivables, payables, customerReturnPosting, accounting);
        var supplierPayables = SupplierPayablesHistoryAssertions.assertHistory(ADMIN, run, platform, procurement,
                payables, treasury, accounting);
        var manufacturingSourceCost = ManufacturingSourceCostAssertions.assertHistory(ADMIN, run, platform,
                accounting, workforce, payables);
        var storySummaries = DemoStoriesAssertions.assertAll(ADMIN, run, platform, crm, inventory, procurement,
                sales, receivables);
        var qualitySummary = DemoQualityInspectionHistoryAssertions.assertHistory(ADMIN, run, loadingStartedAt,
                platform, inventory, procurement, catalog, qualityPlans, qualityDispositions, quality);
        var serialSalesSummary = SerialSalesHistoryAssertions.assertHistory(ADMIN, run, platform, sales, pricing,
                fulfillment, inventory, receivables, installedAssets, accounting);
        var serviceTicketSummary = ServiceTicketHistoryAssertions.assertHistory(ADMIN, run, platform,
                installedAssets, serviceTickets);
        FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform, assets, accounting);
        var subscriptionHistory = SubscriptionHistoryAssertions.assertHistory(ADMIN, run, platform,
                subscriptions, subscriptionBilling, receivables, accounting, false);
        var projectHistory = ProjectHistoryAssertions.assertHistory(ADMIN, run, platform, projects, workforce);
        var riskApprovalEvidence = RiskContentAssertions.assertContent(ADMIN, run, platform, risk, payables,
                procurement, sales);
        reporter.publishEntry("medium-fiscal-opening-summary", String.join("\n",
                FiscalOpeningAssertions.assertOpeningData(ADMIN, run, platform, accounting)));
        reporter.publishEntry("medium-purchase-ratios", String.join("\n", purchaseHistory.ratios()));
        reporter.publishEntry("medium-risk-and-approval-content", String.join("\n", riskApprovalEvidence));
        reporter.publishEntry("medium-supplier-payables", String.join("\n", supplierPayables));
        reporter.publishEntry("medium-manufacturing-source-cost", String.join("\n", manufacturingSourceCost));
        reporter.publishEntry("medium-operational-stories", String.join("\n", storySummaries));
        reporter.publishEntry("medium-quality-inspections", String.join("\n", qualitySummary));
        reporter.publishEntry("medium-serial-sales-assets", String.join("\n", serialSalesSummary));
        reporter.publishEntry("medium-service-ticket-history", String.join("\n", serviceTicketSummary));
        reporter.publishEntry("medium-subscription-history", String.join("\n", subscriptionHistory));
        reporter.publishEntry("medium-project-history", String.join("\n", projectHistory));
        reporter.publishEntry("medium-customer-return-counts", "Sales returns=" + run.salesReturns()
                + "; Fulfillment receipts=" + run.fulfillmentReturns()
                + "; posted dispositions=" + run.customerReturnDispositions()
                + "; credits=" + run.receivableCredits() + "; refunds=" + run.receivableRefunds()
                + "; Inventory movements=" + run.movements());

        assertEquals("loader-engine-v33", run.version());
        assertEquals(DemoProfile.MEDIUM, run.profile());
        assertEquals(300, run.productionOrders());
        DemoScenarioManifestAssertions.assertManifest(run, 34);
        assertEquals(3, run.entities());
        assertEquals(4_003, run.skus());
        assertEquals(2_500, run.customers());
        assertEquals(200, run.suppliers());
        assertEquals(7_525, run.salesOrders());
        assertEquals(7_402, run.receivableInvoices());
        assertEquals(304, run.payableInvoices());
        assertEquals(3, run.payablePayments());
        assertEquals(250, run.fixedAssets());
        assertEquals(250, run.subscriptions());
        assertTrue(run.subscriptionInvoices() > 0);
        assertEquals(run.subscriptionInvoices(), run.subscriptionPayments());
        assertEquals(6, run.warehouses());
        assertEquals(4, run.storeLocations());
        assertTrue(run.movements() > 7_743, "customer-return dispositions add Inventory movements");
        assertEquals(1_511, run.purchaseOrders());
        assertEquals(40, run.scenarios().size());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM quality_inspection_plan", Integer.class) > 0,
                "Medium Manufacturing has inspection plans");
        assertEquals(400, run.serviceTickets());
        assertEquals(run.serviceTickets(), jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket", Integer.class));
        assertTrue(run.salesReturns() > 0);
        assertEquals(run.salesReturns(), jdbc.queryForObject("SELECT COUNT(*) FROM sales_return_authorization", Integer.class));
        assertEquals(run.fulfillmentReturns(), jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_return_receipt", Integer.class));
        assertEquals(run.customerReturnDispositions(),
                jdbc.queryForObject("SELECT COUNT(*) FROM workflow_customer_return_posting", Integer.class));
        assertEquals(run.receivableCredits(), jdbc.queryForObject("SELECT COUNT(*) FROM receivables_credit_note", Integer.class));
        assertEquals(run.receivableRefunds(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_allocated_payment_refund", Integer.class));
        assertEquals(4_003, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
        assertEquals(18, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_category", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_product WHERE name LIKE '%model %'", Integer.class));
        var productCounts = DemoDataTestAssertions.countsByCompany(jdbc, "catalog_sku");
        var customerCounts = DemoDataTestAssertions.accountCountsByCompany(jdbc, true);
        var supplierCounts = DemoDataTestAssertions.accountCountsByCompany(jdbc, false);
        var employeeCounts = DemoDataTestAssertions.countsByCompany(jdbc, "workforce_employee");
        var categoryCounts = DemoDataTestAssertions.countsByCompany(jdbc, "catalog_category");
        var populatedCategories = DemoDataTestAssertions.populatedCategoriesByCompany(jdbc);
        var salesOrderCounts = DemoDataTestAssertions.salesOrderCountsByCompany(ADMIN, platform, sales);
        var invoiceCounts = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_invoice");
        var paymentCounts = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_payment");
        var agingSummary = DemoDataTestAssertions.assertReceivableAging(ADMIN, run, platform, receivables, accounting);
        var revenueByMonth = DemoDataTestAssertions.assertMonthlyB2bRevenue(ADMIN, run, platform, receivables);
        var retailHistory = DemoDataTestAssertions.assertRetailSalesHistory(ADMIN, run, platform, sales, receivables);
        var retailCatalog = DemoDataTestAssertions.assertRetailCatalogHasPricesAndStock(ADMIN, run, platform,
                storefront, pricing);
        DemoDataTestAssertions.assertWholesaleLatePayer(ADMIN, platform, crm, receivables, run.endDate());
        DemoDataTestAssertions.assertB2bSalesOrderDates(ADMIN, run, platform, sales);
        assertEquals(java.util.Map.of("DEMO-MFG", 1_337, "DEMO-WHOLESALE", 1_333, "DEMO-RETAIL", 1_333), productCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 834, "DEMO-WHOLESALE", 833, "DEMO-RETAIL", 833), customerCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 67, "DEMO-WHOLESALE", 67, "DEMO-RETAIL", 66), supplierCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 34, "DEMO-WHOLESALE", 33, "DEMO-RETAIL", 33), employeeCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 6, "DEMO-WHOLESALE", 6, "DEMO-RETAIL", 6), categoryCounts);
        assertEquals(categoryCounts, populatedCategories);
        assertEquals(DemoDataTestAssertions.expectedSalesOrderCounts(run.profile()), salesOrderCounts);
        assertEquals(DemoDataTestAssertions.expectedReceivableInvoiceCounts(ADMIN, run, platform, receivables),
                invoiceCounts);
        assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                paymentCounts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(3, supplierPayables.size());
        assertEquals(304, run.payableInvoices());
        assertEquals(3, run.payablePayments());
        reporter.publishEntry("medium-master-counts-by-company", "SKUs " + productCounts + "; customers "
                + customerCounts + "; suppliers " + supplierCounts + "; employees " + employeeCounts
                + "; categories " + categoryCounts);
        reporter.publishEntry("medium-sales-counts-by-company", "Sales orders " + salesOrderCounts
                + "; invoices " + invoiceCounts + "; payments " + paymentCounts + "; aging " + agingSummary);
        reporter.publishEntry("medium-b2b-revenue-by-month", String.join("\n", revenueByMonth));
        reporter.publishEntry("medium-retail-history", String.join("\n", retailHistory));
        reporter.publishEntry("medium-retail-storefront-catalog", String.join("\n", retailCatalog));
        for (var company : platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(e -> e.code())).toList()) {
            reporter.publishEntry("medium-first-pages-" + company.code(),
                    DemoDataTestAssertions.reviewFirstPages(mvc, company.code(), company.id()));
        }
        assertEquals(1_203, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku WHERE lifecycle = 'ACTIVE'", Integer.class));
        assertEquals(2_700, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account", Integer.class));
        assertEquals(360, jdbc.queryForObject("SELECT COUNT(*) FROM crm_contact", Integer.class));
        assertEquals(300, jdbc.queryForObject("SELECT COUNT(*) FROM crm_address", Integer.class));
        assertEquals(run.movements(), jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(21, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_quote", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-001'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-001' AND status = 'DRAFT'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-CREDIT-001'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-CREDIT-001' AND status = 'ON_HOLD'", Integer.class));
        assertEquals(7_402, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_reservation", Integer.class));
        assertEquals(run.receivableInvoices() - 6,
                jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation", Integer.class));
        assertEquals(run.receivableInvoices() + run.subscriptionInvoices(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
        assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment", Integer.class));
        assertEquals(DemoDataTestAssertions.activePaymentAllocationCount(ADMIN, platform, receivables),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment_allocation", Integer.class));
        assertEquals(103, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project", Integer.class));
        assertEquals(206, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM projects_milestone", Integer.class));
        assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM projects_milestone_task", Integer.class));
        assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM projects_milestone_task_snapshot", Integer.class));
        int supplementalTimeEntries = jdbc.queryForObject("SELECT COUNT(*) FROM workforce_time_entry "
                + "WHERE reference LIKE 'MFG-SC-TIME-%'", Integer.class);
        assertEquals(75 + supplementalTimeEntries,
                jdbc.queryForObject("SELECT COUNT(*) FROM workforce_time_entry", Integer.class));
        assertEquals(75, jdbc.queryForObject("SELECT COUNT(*) FROM projects_cost_snapshot", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM projects_change_request", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM projects_billing_preview", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_team", Integer.class));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee", Integer.class));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee WHERE active = TRUE", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project WHERE reference = 'DEMO-PROJECT-001'", Integer.class));
        assertEquals(200, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task WHERE reference LIKE 'DEMO-PROJECT-TASK-%'", Integer.class));
        assertEquals(40, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
        assertEquals(run, demo.seed(ADMIN, DemoProfile.MEDIUM, DATE));
        assertEquals(40, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
        long heapPoolPeakBytes = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getType() == MemoryType.HEAP)
                .mapToLong(pool -> pool.getPeakUsage().getUsed()).sum();
        reporter.publishEntry("medium-baseline", String.join("\n",
                "storage=" + (actualDatabaseUrl.startsWith("jdbc:h2:file:") ? "file-backed H2" : "in-memory H2"),
                "seedCallMillis=" + seedElapsedMillis,
                "seedVersion=" + run.version(),
                "fixedEndDate=" + run.endDate(),
                "java=" + System.getProperty("java.version"),
                "os=" + System.getProperty("os.name") + " " + System.getProperty("os.version")
                        + " " + System.getProperty("os.arch"),
                "availableProcessors=" + Runtime.getRuntime().availableProcessors(),
                "maxHeapBytes=" + Runtime.getRuntime().maxMemory(),
                "sumOfHeapPoolPeakBytes=" + heapPoolPeakBytes,
                "manifestCounts=entities:" + run.entities() + ", skus:" + run.skus() + ", customers:"
                        + run.customers() + ", suppliers:" + run.suppliers() + ", warehouses:"
                        + run.warehouses() + ", stores:" + run.storeLocations() + ", movements:"
                        + run.movements() + ", purchaseOrders:" + run.purchaseOrders() + ", salesOrders:"
                        + run.salesOrders() + ", receivableInvoices:" + run.receivableInvoices()
                        + ", receivablePayments:" + run.receivablePayments() + ", payableInvoices:"
                        + run.payableInvoices() + ", payablePayments:" + run.payablePayments()
                        + ", subscriptions:" + run.subscriptions() + ", subscriptionInvoices:"
                        + run.subscriptionInvoices() + ", subscriptionPayments:" + run.subscriptionPayments()
                        + ", fixedAssets:" + run.fixedAssets() + ", salesReturns:" + run.salesReturns()
                        + ", fulfillmentReturns:" + run.fulfillmentReturns() + ", customerReturnDispositions:"
                        + run.customerReturnDispositions() + ", receivableCredits:" + run.receivableCredits()
                        + ", receivableRefunds:" + run.receivableRefunds() + ", serviceTickets:"
                        + run.serviceTickets() + ", productionOrders:" + run.productionOrders(),
                "reconciliation=PASS; the existing Medium public-API regression assertions completed"));
    }

    private void assertRiskCustomerLookupRequiresLaterPage() {
        int laterPageMatches = 0;
        for (var entity : platform.legalEntities(ADMIN).stream().filter(row -> row.code().startsWith("DEMO-"))
                .toList()) {
            var firstPage = crm.searchAccounts(ADMIN, entity.id(), "DEMO-CUST-1", 0, 100);
            boolean exactOnFirstPage = firstPage.entries().stream().anyMatch(account ->
                    account.reference().equals("DEMO-CUST-1") && account.customerIdentifier() != null);
            if (exactOnFirstPage) continue;
            assertTrue(firstPage.hasNext(), entity.code() + " should have another page of DEMO-CUST-1 matches");
            boolean exactOnLaterPage = false;
            for (int pageNumber = 1; pageNumber <= 1000; pageNumber++) {
                var page = crm.searchAccounts(ADMIN, entity.id(), "DEMO-CUST-1", pageNumber, 100);
                if (page.entries().stream().anyMatch(account -> account.reference().equals("DEMO-CUST-1")
                        && account.customerIdentifier() != null)) {
                    exactOnLaterPage = true;
                    break;
                }
                if (!page.hasNext()) break;
            }
            assertTrue(exactOnLaterPage, entity.code() + " did not find DEMO-CUST-1 on a later page");
            laterPageMatches++;
        }
        assertTrue(laterPageMatches > 0, "at least one risk-content customer must be beyond page zero");
    }
}