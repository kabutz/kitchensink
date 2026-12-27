// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.*;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.kitchensink.erp.crm.api.CrmService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.kitchensink.erp.demodata.api.*;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityService;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** DEMO-01/02/03: real fresh seed, concurrent retry, rollback recovery and operator routes. */
@SpringBootTest(properties = {
 "spring.datasource.url=jdbc:h2:mem:demo-data-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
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
class DemoDataServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    @Autowired DemoDataService demo;
    @Autowired AccountingService accounting;
    @Autowired AssetService assets;
    @Autowired CrmService crm;
    @Autowired PlatformService platform;
    @Autowired InventoryService inventory;
    @Autowired WorkOrderService workOrders;
    @Autowired WorkOrderProductionService production;
    @Autowired Clock clock;
    @Autowired FulfillmentService fulfillment;
    @Autowired InstalledAssetService installedAssets;
    @Autowired ServiceTicketService serviceTickets;
    @Autowired QuotationService quotations;
    @Autowired SalesService sales;
    @Autowired ReceivablesService receivables;
    @Autowired ProjectsService projects;
    @Autowired WorkforceService workforce;
    @Autowired PricingService pricing;
    @Autowired PayablesService payables;
    @Autowired TreasuryService treasury;
    @Autowired ProcurementService procurement;
    @Autowired RiskService risk;
    @Autowired StorefrontService storefront;
    @Autowired SubscriptionService subscriptions;
    @Autowired SubscriptionBillingWorkflowService subscriptionBilling;
    @Autowired QualityInspectionPlanService qualityPlans;
    @Autowired QualityInspectionDispositionService qualityDispositions;
    @Autowired QualityService quality;
    @Autowired org.kitchensink.erp.catalog.api.CatalogService catalog;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired MockMvc mvc;

    /** Exercises the same public APIs an operator invokes; no full seed loads into unrelated unit tests. */
    @Test
    void seedRollbackRecoveryConcurrentRetryAndRealPages(TestReporter reporter) throws Exception {
        assertTrue(demo.current(ADMIN).isEmpty());
        assertThrows(SecurityException.class, () -> demo.seed(VIEWER, DemoProfile.SMALL, DATE));
        assertThrows(SecurityException.class, () -> demo.current(new Actor("viewer", Actor.Role.ADMIN)));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, null, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, null));
        for (DemoProfile profile : new DemoProfile[]{DemoProfile.BIG, DemoProfile.HUGE}) {
            assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, profile, DATE), profile.name());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class), profile.name());
        }
        mvc.perform(get("/demo-data")).andExpect(status().isForbidden());
        mvc.perform(get("/demo-data").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("NOT SEEDED")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "No completed demo seed is recorded in this database")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Load fictional demo data")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Small (default)")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("value=\"BIG\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("value=\"HUGE\""))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("End date")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("scripts/reset-demo.sh --confirm")));
        int before = platform.legalEntities(ADMIN).size();
        Instant loadingStartedAt = Instant.now();
        DemoRun run;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<DemoRun> load = () -> {
                ready.countDown(); assertTrue(start.await(5, TimeUnit.SECONDS));
                return demo.seed(ADMIN, DemoProfile.SMALL, DATE);
            };
            var first = pool.submit(load); var second = pool.submit(load);
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            run = first.get(180, TimeUnit.SECONDS);
            assertEquals(run, second.get(180, TimeUnit.SECONDS));
        }
        assertEquals(1203, run.skus()); assertEquals(800, run.customers()); assertEquals(60, run.suppliers());
        assertEquals(40, run.scenarios().size()); assertEquals(64, run.fingerprint().length());
        assertEquals(DemoProfile.SMALL.targets().purchaseOrders() + 11, run.purchaseOrders());
        assertEquals(before + 3, platform.legalEntities(ADMIN).size());
        assertEquals(1516, run.salesOrders());
        assertEquals(1489, run.receivableInvoices());
        assertEquals(64, run.payableInvoices());
        assertEquals(3, run.payablePayments());
        assertEquals(50, run.fixedAssets());
        assertEquals(50, run.subscriptions());
        assertEquals(run.subscriptionInvoices(), run.subscriptionPayments());
        assertEquals("loader-engine-v34", run.version());
        assertEquals(100, run.serviceTickets());
        assertEquals(60, run.productionOrders());
        ManufacturingProductionHistoryAssertions.assertHistory(ADMIN, run, platform, workOrders, production,
                inventory, accounting, clock);
        reporter.publishEntry("small-customer-return-counts", "Sales returns=" + run.salesReturns()
                + "; Fulfillment receipts=" + run.fulfillmentReturns()
                + "; posted dispositions=" + run.customerReturnDispositions()
                + "; credits=" + run.receivableCredits() + "; refunds=" + run.receivableRefunds()
                + "; Inventory movements=" + run.movements());
        reporter.publishEntry("small-fiscal-opening-summary", String.join("\n",
                FiscalOpeningAssertions.assertOpeningData(ADMIN, run, platform, accounting)));
        assertEquals(1203, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
        assertEquals(860, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account", Integer.class));
        assertEquals(run.movements(), jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(run.receivableInvoices() + run.subscriptionInvoices(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
        assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment", Integer.class));
        assertEquals(run.salesReturns(),
                jdbc.queryForObject("SELECT COUNT(*) FROM sales_return_authorization", Integer.class));
        assertEquals(run.fulfillmentReturns(),
                jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_return_receipt", Integer.class));
        assertEquals(run.customerReturnDispositions(),
                jdbc.queryForObject("SELECT COUNT(*) FROM workflow_customer_return_posting", Integer.class));
        assertEquals(run.receivableCredits(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_credit_note", Integer.class));
        assertEquals(run.receivableRefunds(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_allocated_payment_refund", Integer.class));
        assertEquals(run.receivableRefunds(),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment_refund", Integer.class));
        assertTrue(run.salesReturns() > run.customerReturnDispositions());
        assertEquals(run.customerReturnDispositions(), run.receivableCredits());
        assertEquals(run.receivableCredits(), run.receivableRefunds());
        assertEquals(DemoDataTestAssertions.activePaymentAllocationCount(ADMIN, platform, receivables),
                jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment_allocation", Integer.class));
        assertEquals(33, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project", Integer.class));
        assertEquals(66, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task", Integer.class));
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
        assertEquals(30, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee", Integer.class));
        var productCounts = DemoDataTestAssertions.countsByCompany(jdbc, "catalog_sku");
        var customerCounts = DemoDataTestAssertions.accountCountsByCompany(jdbc, true);
        var supplierCounts = DemoDataTestAssertions.accountCountsByCompany(jdbc, false);
        var employeeCounts = DemoDataTestAssertions.countsByCompany(jdbc, "workforce_employee");
        var categoryCounts = DemoDataTestAssertions.countsByCompany(jdbc, "catalog_category");
        var salesOrderCounts = DemoDataTestAssertions.salesOrderCountsByCompany(ADMIN, platform, sales);
        var riskApprovalEvidence = RiskContentAssertions.assertContent(ADMIN, run, platform, risk, payables,
                procurement, sales);
        var supplierPayables = SupplierPayablesHistoryAssertions.assertHistory(ADMIN, run, platform, procurement,
                payables, treasury, accounting);
        var manufacturingSourceCost = ManufacturingSourceCostAssertions.assertHistory(ADMIN, run, platform,
                accounting, workforce, payables);
        var fixedAssetSummary = FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform, assets, accounting);
        reporter.publishEntry("small-fixed-asset-history", String.join("\n", fixedAssetSummary));
        reporter.publishEntry("small-manufacturing-source-cost", String.join("\n", manufacturingSourceCost));
        var subscriptionSummary = SubscriptionHistoryAssertions.assertHistory(ADMIN, run, platform,
                subscriptions, subscriptionBilling, receivables, accounting, false);
        reporter.publishEntry("small-subscription-history", String.join("\n", subscriptionSummary));
        var invoiceCounts = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_invoice");
        var paymentCounts = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_payment");
        var agingSummary = DemoDataTestAssertions.assertReceivableAging(ADMIN, run, platform, receivables, accounting);
        var revenueByMonth = DemoDataTestAssertions.assertMonthlyB2bRevenue(ADMIN, run, platform, receivables);
        var retailHistory = DemoDataTestAssertions.assertRetailSalesHistory(ADMIN, run, platform, sales, receivables);
        var retailCatalog = DemoDataTestAssertions.assertRetailCatalogHasPricesAndStock(ADMIN, run, platform,
                storefront, pricing);
        var storySummaries = DemoStoriesAssertions.assertAll(ADMIN, run, platform, crm, inventory, procurement,
                sales, receivables);
        reporter.publishEntry("small-quality-inspection-history", String.join("\n",
                DemoQualityInspectionHistoryAssertions.assertHistory(ADMIN, run, loadingStartedAt, platform,
                        inventory, procurement, catalog,
                        qualityPlans, qualityDispositions, quality)));
        var serialSalesSummary = SerialSalesHistoryAssertions.assertHistory(ADMIN, run, platform, sales, pricing,
                fulfillment, inventory, receivables, installedAssets, accounting);
        var serviceTicketSummary = ServiceTicketHistoryAssertions.assertHistory(ADMIN, run, platform,
                installedAssets, serviceTickets);
        reporter.publishEntry("small-service-ticket-history", String.join("\n", serviceTicketSummary));
        var projectHistorySummary = ProjectHistoryAssertions.assertHistory(ADMIN, run, platform, projects, workforce);
        reporter.publishEntry("small-project-history", String.join("\n", projectHistorySummary));
        DemoDataTestAssertions.assertWholesaleLatePayer(ADMIN, platform, crm, receivables, run.endDate());
        DemoDataTestAssertions.assertB2bSalesOrderDates(ADMIN, run, platform, sales);
        assertEquals(java.util.Map.of("DEMO-MFG", 403, "DEMO-WHOLESALE", 400, "DEMO-RETAIL", 400), productCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 267, "DEMO-WHOLESALE", 267, "DEMO-RETAIL", 266), customerCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 20, "DEMO-WHOLESALE", 20, "DEMO-RETAIL", 20), supplierCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 10, "DEMO-WHOLESALE", 10, "DEMO-RETAIL", 10), employeeCounts);
        assertEquals(java.util.Map.of("DEMO-MFG", 6, "DEMO-WHOLESALE", 6, "DEMO-RETAIL", 6), categoryCounts);
        assertEquals(categoryCounts, DemoDataTestAssertions.populatedCategoriesByCompany(jdbc));
        assertEquals(DemoDataTestAssertions.expectedSalesOrderCounts(run.profile()), salesOrderCounts);
        assertEquals(DemoDataTestAssertions.expectedReceivableInvoiceCounts(ADMIN, run, platform, receivables),
                invoiceCounts);
        assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                paymentCounts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(run.receivableInvoices() + run.subscriptionInvoices(),
                invoiceCounts.values().stream().mapToInt(Integer::intValue).sum());
        reporter.publishEntry("small-master-counts-by-company", "SKUs " + productCounts + "; customers "
                + customerCounts + "; suppliers " + supplierCounts + "; employees " + employeeCounts
                + "; categories " + categoryCounts);
        reporter.publishEntry("small-operational-stories", String.join("\n", storySummaries));
        reporter.publishEntry("small-serial-sales-assets", String.join("\n", serialSalesSummary));
        reporter.publishEntry("small-sales-counts-by-company", "Sales orders " + salesOrderCounts
                + "; invoices " + invoiceCounts + "; payments " + paymentCounts + "; aging " + agingSummary);
        reporter.publishEntry("small-risk-and-approval-content", String.join("\n", riskApprovalEvidence));
        reporter.publishEntry("small-supplier-payables", String.join("\n", supplierPayables));
        reporter.publishEntry("small-b2b-revenue-by-month", String.join("\n", revenueByMonth));
        reporter.publishEntry("small-retail-history", String.join("\n", retailHistory));
        reporter.publishEntry("small-retail-storefront-catalog", String.join("\n", retailCatalog));
        for (var company : platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(e -> e.code())).toList()) {
            reporter.publishEntry("small-first-pages-" + company.code(),
                    DemoDataTestAssertions.reviewFirstPages(mvc, company.code(), company.id()));
        }
        long entity = run.scenarios().getFirst().entityId();
        var balance = inventory.searchStock(ADMIN, entity, "DEMO-SKU-00001", null, null, 0, 10).entries().getFirst();
        assertEquals(new BigDecimal("20.000000"), balance.onHand());
        assertEquals(new BigDecimal("5.000000"), balance.reserved());
        assertEquals(new BigDecimal("15.000000"), balance.available());
        assertTrue(inventory.valuation(ADMIN, entity, null).totalValue().compareTo(new BigDecimal("579.00")) > 0,
                "B2B trade stock remains valued after shipment COGS is posted.");
        assertEquals(100, catalog.searchChannelSkus(ADMIN, entity,
                org.kitchensink.erp.catalog.api.CatalogChannel.B2C, "", 0, 100).entries().size());
        var quotes = quotations.searchQuotes(ADMIN, entity, "DEMO-QUOTE-001", null, 0, 10);
        assertEquals(1, quotes.total());
        var quote = quotes.entries().getFirst();
        var revision = quotations.revision(ADMIN, entity, quote.id(), quote.currentRevision());
        assertEquals(QuotationStatus.DRAFT, revision.status());
        assertEquals(new BigDecimal("453.60"), revision.requiredTotal());
        var quoteLine = quotations.lines(ADMIN, entity, quote.id(), quote.currentRevision()).getFirst();
        assertEquals(0, new BigDecimal("2").compareTo(quoteLine.quantity()));
        assertEquals(new BigDecimal("378.00"), quoteLine.subtotal());
        assertEquals(new BigDecimal("75.60"), quoteLine.taxAmount());
        var submittedQuotes = quotations.searchQuotes(ADMIN, entity, "DEMO-QUOTE-REVIEW-001", null, 0, 10);
        assertEquals(1, submittedQuotes.total());
        var submittedQuote = submittedQuotes.entries().getFirst();
        assertEquals(QuotationStatus.SUBMITTED, quotations.revision(ADMIN, entity, submittedQuote.id(),
                submittedQuote.currentRevision()).status());
        assertEquals(1, quotations.history(ADMIN, entity, submittedQuote.id()).stream()
                .filter(event -> event.status() == QuotationStatus.SUBMITTED).count());
        var draftOrders = sales.searchOrders(ADMIN, entity, "DEMO-SO-001", null, 0, 10);
        assertEquals(1, draftOrders.total());
        var draftOrder = draftOrders.entries().getFirst();
        assertEquals(SalesOrderStatus.DRAFT, draftOrder.status());
        assertEquals(new BigDecimal("226.80"), draftOrder.grossAmount());
        assertEquals(0, draftOrder.lines().getFirst().reservedQuantity().compareTo(BigDecimal.ZERO));
        assertTrue(sales.reservations(ADMIN, entity, draftOrder.id()).isEmpty());
        var heldOrders = sales.searchOrders(ADMIN, entity, "DEMO-SO-CREDIT-001", null, 0, 10);
        assertEquals(1, heldOrders.total());
        var heldOrder = heldOrders.entries().getFirst();
        assertEquals(SalesOrderStatus.ON_HOLD, heldOrder.status());
        assertEquals("UNASSESSED", heldOrder.creditStatus());
        assertEquals(1, sales.holdQueue(ADMIN, entity, "DEMO-SO-CREDIT-001", 0, 10).total());
        assertTrue(sales.reservations(ADMIN, entity, heldOrder.id()).isEmpty());
        assertTrue(sales.history(ADMIN, entity, heldOrder.id()).stream()
                .anyMatch(event -> "ON_HOLD".equals(event.toStatus())));
        var projectPage = projects.searchProjects(ADMIN, entity, "DEMO-PROJECT-001", null, 0, 10);
        assertEquals(1, projectPage.entries().size());
        var project = projectPage.entries().getFirst();
        assertEquals("ACTIVE", project.status().name());
        assertEquals(new BigDecimal("1500.00"), project.budgetAmount());
        assertEquals(DATE, project.startsOn());
        assertEquals(DATE.plusDays(60), project.endsOn());
        var plannedTasks = projects.searchTasks(ADMIN, entity, project.id(), "DEMO-PROJECT-TASK", 0, 10);
        assertEquals(2, plannedTasks.entries().size());
        assertEquals(new BigDecimal("8.00"), plannedTasks.entries().getFirst().plannedHours());
        assertTrue(projects.billingPreviews(ADMIN, entity, project.id(), 0, 10).entries().isEmpty());
        assertTrue(projects.searchCostSnapshots(ADMIN, entity, project.id(), 0, 10).entries().isEmpty());
        var employees = workforce.employees(ADMIN, entity);
        assertEquals(10, employees.size());
        assertEquals("DEMO-EMP-00001", employees.getFirst().reference());
        assertEquals("EUR", employees.getFirst().currency());
        assertEquals(new BigDecimal("18.0000"), employees.getFirst().hourlyRate());
        assertTrue(employees.stream().allMatch(employee -> employee.active() && employee.annualLeaveDays() == 25));
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> sales.searchOrders(ADMIN, e.id(), "DEMO-SO-001", null, 0, 10).total()).sum());
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> sales.searchOrders(ADMIN, e.id(), "DEMO-SO-CREDIT-001", null, 0, 10).total()).sum());
        mvc.perform(get("/sales/orders/" + draftOrder.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-SO-001")));
        mvc.perform(get("/sales/orders/" + heldOrder.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-SO-CREDIT-001")));
        mvc.perform(get("/projects/" + project.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-PROJECT-001")));
        mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-EMP-00001")));
        assertEquals(run.movements(), jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(run.serviceTickets(), jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket", Integer.class));
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> quotations.searchQuotes(ADMIN, e.id(), "DEMO-QUOTE-001", null, 0, 10).total()).sum());
        mvc.perform(get("/quotations/" + quote.id()).sessionAttr("persona", "admin").sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("DEMO-QUOTE-001")));
        assertEquals(run, demo.seed(ADMIN, DemoProfile.SMALL, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.MEDIUM, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, DATE.plusDays(1)));
        String seededHtml = mvc.perform(get("/demo-data").sessionAttr("persona", "admin"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String seededText = visibleText(seededHtml);
        assertTrue(seededText.contains("COMPLETED"), seededText);
        assertTrue(seededText.contains(run.version()), seededText);
        assertTrue(seededText.contains(run.fingerprint()), seededText);
        assertTrue(seededText.contains(run.entities() + " entities"), seededText);
        assertTrue(seededText.contains(run.warehouses() + " warehouses"), seededText);
        assertTrue(seededText.contains(run.storeLocations() + " showroom locations"), seededText);
        assertTrue(seededText.contains(run.skus() + " SKUs"), seededText);
        assertTrue(seededText.contains(run.customers() + " customers"), seededText);
        assertTrue(seededText.contains(run.suppliers() + " suppliers"), seededText);
        assertTrue(seededText.contains(run.movements() + " physical movements"), seededText);
        assertTrue(seededText.contains(run.purchaseOrders() + " purchase orders"), seededText);
        assertTrue(seededText.contains(run.salesOrders() + " Sales orders"), seededText);
        assertTrue(seededText.contains(run.receivableInvoices() + " posted customer invoices"), seededText);
        assertTrue(seededText.contains(run.subscriptionInvoices() + " posted subscription invoices"), seededText);
        assertTrue(seededText.contains(run.subscriptionPayments() + " allocated Subscription payments"), seededText);
        assertTrue(seededText.contains(run.receivablePayments() + " allocated customer payments"), seededText);
        assertTrue(seededText.contains(run.scenarios().size() + " guided scenarios"), seededText);
        assertTrue(seededText.contains("scripts/reset-demo.sh --confirm"), seededText);
        assertTrue(seededText.contains("Reserved sink demand"), seededText);
        assertTrue(seededText.contains("Customer quotation draft"), seededText);
        assertTrue(seededText.contains("Customer quotation awaiting review"), seededText);
        assertTrue(seededText.contains("Customer sales-order draft"), seededText);
        assertTrue(seededText.contains("Sales order awaiting credit review"), seededText);
        assertTrue(seededText.contains("Customer showroom planning project"), seededText);
        assertTrue(seededText.contains("Fictional employee directory"), seededText);
        mvc.perform(get("/demo-data").sessionAttr("persona", "viewer"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/demo-data/reset").sessionAttr("persona", "admin"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/demo-data").sessionAttr("persona", "admin")
                .param("profile", "SMALL").param("endDate", "2026-01-01"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/demo-data"));
        assertEquals(run, demo.current(ADMIN).orElseThrow());
    }

    private static String visibleText(String html) {
        return html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }
}
