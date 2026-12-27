// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002 normal build: the test-only TINY size checks determinism, the end-date boundary, the guided scenarios and the
 * rule that a packaged application cannot load it. */
class DemoDataTinyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    static final String LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/risk/db/migration,classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration,"
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";
    private static final List<String> TABLES = List.of("catalog_sku", "crm_account", "crm_contact", "crm_address",
            "inventory_movement", "quotation_quote", "quotation_revision", "quotation_line",
            "inventory_quality_hold", "inventory_quality_hold_event",
            "quality_record", "quality_record_history", "quality_inspection_plan", "quality_inspection_result",
            "quality_inspection_disposition", "quality_disposition_hold_effect",
            "manufacturing_work_center", "manufacturing_work_center_rate", "manufacturing_bom_revision",
            "manufacturing_bom_component", "manufacturing_routing_revision", "manufacturing_routing_operation",
            "manufacturing_work_order", "manufacturing_work_order_material", "manufacturing_work_order_material_path",
            "manufacturing_work_order_event", "manufacturing_work_order_operation", "manufacturing_production_run",
            "manufacturing_production_run_line", "manufacturing_operation_confirmation",
            "manufacturing_operation_cost_allocation", "manufacturing_output_report",
            "manufacturing_output_report_line", "manufacturing_output_report_input_allocation",
            "manufacturing_output_report_operation_allocation", "manufacturing_output_report_receipt_link",
            "manufacturing_output_report_material_evidence", "manufacturing_output_report_operation_cost_share",
            "manufacturing_output_report_residual_operation_cost_share", "manufacturing_output_report_serial_identity",
            "workflow_output_report_link",
            "quotation_alternative", "quotation_acceptance", "quotation_acceptance_line", "quotation_conversion",
            "quotation_conversion_line", "quotation_history", "sales_order", "sales_order_line",
            "sales_order_reservation",
            "procurement_supplier_catalog", "procurement_purchase_order", "procurement_purchase_order_line",
            "procurement_supplier_acknowledgment", "procurement_receipt", "procurement_receipt_line",
            "sales_order_history", "sales_invoice_allocation", "fulfillment_pick_wave", "fulfillment_pick_wave_line", "fulfillment_shipment",
            "fulfillment_shipment_line", "fulfillment_parcel", "fulfillment_parcel_line", "fulfillment_rate_quote",
            "sales_return_authorization", "fulfillment_return_receipt", "workflow_customer_return_posting",
            "receivables_credit_note", "receivables_allocated_payment_refund", "receivables_payment_refund",
            "fulfillment_document_history", "storefront_cart_line", "storefront_checkout", "storefront_checkout_line",
            "storefront_checkout_source", "storefront_checkout_source_line", "projects_project", "projects_task",
            "projects_history", "projects_milestone", "projects_milestone_task", "projects_milestone_task_snapshot",
            "projects_billing_preview", "projects_cost_snapshot", "projects_change_request",
            "workforce_employee", "workforce_time_entry", "workforce_history",
            "assets_asset", "assets_depreciation_preview", "assets_impairment_preview",
            "assets_ledger_posting_evidence", "assets_history", "service_asset_entity_write_lock",
            "service_installed_asset", "service_installed_asset_exclusion", "service_installed_asset_event",
            "service_ticket", "service_ticket_event", "service_ticket_skill_snapshot",
            "service_ticket_skill_snapshot_requirement", "service_ticket_working_day", "service_ticket_holiday",
            "demo_seed_scenario", "demo_load_part",
            "subscription_plan", "subscription_contract", "subscription_contract_rate", "subscription_usage",
            "subscription_billing_preview", "subscription_history", "workflow_subscription_billing",
            "fiscal_period", "accounting_account",
            "accounting_journal", "accounting_journal_line", "receivables_invoice", "receivables_invoice_line",
            "receivables_payment", "receivables_payment_allocation", "payables_invoice",
            "payables_invoice_receipt_allocation", "payables_payment", "payables_payment_allocation",
            "payables_payment_proposal", "payables_payment_proposal_line", "treasury_bank_account",
            "treasury_statement", "treasury_statement_line", "treasury_match_group",
            "treasury_executable_payment_batch", "treasury_executable_payment_batch_line");

    private record Snapshot(DemoRun run, Map<String, Integer> counts, LocalDate lastMovement, String partStatuses,
                            List<String> content, List<String> openingSummary, List<String> agingSummary,
                            List<String> revenueByMonth, List<String> retailHistory, List<String> retailCatalog,
                            List<String> riskApprovalSummary, List<String> supplierPayablesSummary,
                            List<String> manufacturingSourceCostSummary,
                            List<String> fixedAssetSummary, List<String> subscriptionSummary,
                            List<String> quotationHistory, List<String> storySummaries) {}

    private static Snapshot load(String name) {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            Instant loadingStartedAt = Instant.now();
            DemoRun run = demo.seed(ADMIN, DemoProfile.TINY, END);
            assertEquals(run, demo.seed(ADMIN, DemoProfile.TINY, END));
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            List<String> openingSummary = FiscalOpeningAssertions.assertOpeningData(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(AccountingService.class));
            PlatformService platform = context.getBean(PlatformService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            ManufacturingProductionHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(WorkOrderService.class), context.getBean(WorkOrderProductionService.class),
                    context.getBean(InventoryService.class), accounting, context.getBean(Clock.class));
            List<String> quotationHistory = QuotationHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(QuotationService.class));
            SalesService sales = context.getBean(SalesService.class);
            FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
            assertFrequentReturner(run, platform, sales, fulfillment);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            StorefrontService storefront = context.getBean(StorefrontService.class);
            PricingService pricing = context.getBean(PricingService.class);
            List<String> riskApprovalSummary = RiskContentAssertions.assertContent(ADMIN, run, platform,
                    context.getBean(RiskService.class), context.getBean(PayablesService.class),
                    context.getBean(ProcurementService.class), sales);
            List<String> supplierPayablesSummary = SupplierPayablesHistoryAssertions.assertHistory(ADMIN, run,
                    platform, context.getBean(ProcurementService.class), context.getBean(PayablesService.class),
                    context.getBean(TreasuryService.class), accounting);
            List<String> manufacturingSourceCostSummary = ManufacturingSourceCostAssertions.assertHistory(ADMIN,
                    run, platform, accounting, context.getBean(WorkforceService.class),
                    context.getBean(PayablesService.class));
            List<String> fixedAssetSummary = FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(AssetService.class), accounting);
            List<String> subscriptionSummary = SubscriptionHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(SubscriptionService.class),
                    context.getBean(SubscriptionBillingWorkflowService.class),
                    context.getBean(ReceivablesService.class), accounting, false);
            PurchaseHistoryAssertions.assertHistory(ADMIN, run, platform, context.getBean(CatalogService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(org.kitchensink.erp.fulfillment.api.FulfillmentService.class), receivables,
                    context.getBean(PayablesService.class),
                    context.getBean(org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService.class),
                    accounting);
            assertEquals(DemoDataTestAssertions.expectedSalesOrderCounts(run.profile()),
                    DemoDataTestAssertions.salesOrderCountsByCompany(ADMIN, platform, sales));
            List<String> agingSummary = DemoDataTestAssertions.assertReceivableAging(ADMIN, run, platform, receivables,
                    context.getBean(AccountingService.class));
            List<String> revenueByMonth = DemoDataTestAssertions.assertMonthlyB2bRevenue(ADMIN, run, platform, receivables);
            List<String> retailHistory = DemoDataTestAssertions.assertRetailSalesHistory(ADMIN, run, platform, sales,
                    receivables);
            List<String> retailCatalog = DemoDataTestAssertions.assertRetailCatalogHasPricesAndStock(ADMIN, run,
                    platform, storefront, pricing);
            List<String> storySummaries = new ArrayList<>(DemoStoriesAssertions.assertAll(ADMIN, run, platform,
                    context.getBean(org.kitchensink.erp.crm.api.CrmService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    sales, receivables));
            storySummaries.addAll(SerialSalesHistoryAssertions.assertHistory(ADMIN, run, platform, sales, pricing,
                    fulfillment, context.getBean(InventoryService.class), receivables,
                    context.getBean(InstalledAssetService.class), accounting));
            storySummaries.addAll(ServiceTicketHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(InstalledAssetService.class), context.getBean(
                            org.kitchensink.erp.service.api.ServiceTicketService.class)));
            storySummaries.addAll(ProjectHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(ProjectsService.class), context.getBean(WorkforceService.class)));
            storySummaries.addAll(DemoQualityInspectionHistoryAssertions.assertHistory(ADMIN, run, loadingStartedAt, platform,
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(CatalogService.class),
                    context.getBean(QualityInspectionPlanService.class),
                    context.getBean(QualityInspectionDispositionService.class), context.getBean(QualityService.class)));
            DemoDataTestAssertions.assertB2bSalesOrderDates(ADMIN, run, platform, sales);
            assertEquals(DemoDataTestAssertions.expectedReceivableInvoiceCounts(ADMIN, run, platform, receivables),
                    DemoDataTestAssertions.countsByCompany(jdbc, "receivables_invoice"));
            Map<String, Integer> counts = new java.util.TreeMap<>();
            for (String table : TABLES) {
                counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
            }
            assertEquals(run.receivablePayments() + run.subscriptionPayments(), counts.get("receivables_payment"));
            assertEquals(19, counts.get("payables_invoice"));
            assertEquals(8, counts.get("payables_invoice_receipt_allocation"));
            assertEquals(2, counts.get("manufacturing_work_center"));
            assertEquals(2, counts.get("manufacturing_work_center_rate"));
            assertEquals(1, counts.get("manufacturing_bom_revision"));
            assertEquals(2, counts.get("manufacturing_bom_component"));
            assertEquals(1, counts.get("manufacturing_routing_revision"));
            assertEquals(2, counts.get("manufacturing_routing_operation"));
            assertEquals(run.productionOrders(), counts.get("manufacturing_work_order"));
            assertEquals(2 * run.productionOrders(), counts.get("manufacturing_work_order_material"));
            assertEquals(2 * run.productionOrders(), counts.get("manufacturing_work_order_operation"));
            assertEquals(3 * run.productionOrders(), counts.get("manufacturing_work_order_event"));
            assertEquals(run.productionOrders(), counts.get("manufacturing_production_run"));
            assertEquals(2 * run.productionOrders(), counts.get("manufacturing_production_run_line"));
            assertEquals(2 * run.productionOrders(), counts.get("manufacturing_operation_confirmation"));
            assertEquals(4 * run.productionOrders(), counts.get("manufacturing_operation_cost_allocation"));
            assertEquals(run.productionOrders(), counts.get("manufacturing_output_report"));
            assertEquals(run.productionOrders(), counts.get("manufacturing_output_report_line"));
            assertEquals(2 * run.productionOrders(), counts.get("manufacturing_output_report_input_allocation"));
            assertEquals(4 * run.productionOrders(), counts.get("manufacturing_output_report_operation_allocation"));
            assertEquals(run.productionOrders(), counts.get("workflow_output_report_link"));
            assertEquals(run.fixedAssets(), counts.get("assets_asset"));
            assertEquals(run.serviceTickets(), counts.get("service_ticket"));
            assertEquals(4, run.serviceTickets());
            assertEquals(0, counts.get("service_ticket_skill_snapshot_requirement"));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM service_part_consumption", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM service_billable_work", Integer.class));
            assertEquals(3, counts.get("service_installed_asset"));
            assertEquals(3, counts.get("service_installed_asset_event"));
            assertEquals(run.salesReturns(), counts.get("sales_return_authorization"));
            assertEquals(run.fulfillmentReturns(), counts.get("fulfillment_return_receipt"));
            assertEquals(run.customerReturnDispositions(), counts.get("workflow_customer_return_posting"));
            assertEquals(run.receivableCredits(), counts.get("receivables_credit_note"));
            assertEquals(run.receivableRefunds(), counts.get("receivables_allocated_payment_refund"));
            assertEquals(run.receivableRefunds(), counts.get("receivables_payment_refund"));
            assertTrue(run.salesReturns() > run.customerReturnDispositions());
            assertEquals(run.customerReturnDispositions(), run.receivableCredits());
            assertEquals(run.receivableCredits(), run.receivableRefunds());
            assertEquals(7, run.salesReturns());
            assertEquals(7, run.fulfillmentReturns());
            assertEquals(5, run.customerReturnDispositions());
            assertEquals(5, run.receivableCredits());
            assertEquals(5, run.receivableRefunds());
            assertEquals(3, run.subscriptions());
            assertEquals(0, run.subscriptionPayments());
            assertEquals(9, counts.get("subscription_plan"));
            assertEquals(run.subscriptions(), counts.get("subscription_contract"));
            assertEquals(run.subscriptions(), counts.get("subscription_contract_rate"));
            assertTrue(counts.get("subscription_billing_preview") > 0);
            assertEquals(run.subscriptionInvoices(), counts.get("workflow_subscription_billing"));
            assertEquals(3, counts.get("assets_impairment_preview"));
            assertEquals(run.fixedAssets() + counts.get("assets_depreciation_preview") + 3,
                    counts.get("assets_ledger_posting_evidence"));
            assertEquals(run.payablePayments(), counts.get("payables_payment"));
            assertEquals(4, counts.get("payables_payment_allocation"));
            assertEquals(3, counts.get("payables_payment_proposal"));
            assertEquals(4, counts.get("payables_payment_proposal_line"));
            assertEquals(3, counts.get("treasury_bank_account"));
            assertEquals(6, counts.get("treasury_statement"));
            assertEquals(6, counts.get("treasury_statement_line"));
            assertEquals(6, counts.get("treasury_match_group"));
            assertEquals(3, counts.get("treasury_executable_payment_batch"));
            assertEquals(3, counts.get("treasury_executable_payment_batch_line"));
            assertEquals(run.receivableInvoices(), counts.get("sales_invoice_allocation"));
            assertEquals(6, counts.get("projects_project"));
            assertEquals(12, counts.get("projects_task"));
            assertEquals(3, counts.get("projects_milestone"));
            assertEquals(6, counts.get("projects_milestone_task"));
            assertEquals(6, counts.get("projects_milestone_task_snapshot"));
            int supplementalTimeEntries = jdbc.queryForObject("SELECT COUNT(*) FROM workforce_time_entry "
                    + "WHERE reference LIKE 'MFG-SC-TIME-%'", Integer.class);
            assertEquals(72 + supplementalTimeEntries, counts.get("workforce_time_entry"));
            assertEquals(72, counts.get("projects_cost_snapshot"));
            assertEquals(1, counts.get("projects_change_request"));
            assertEquals(0, counts.get("projects_billing_preview"));
            LocalDate last = jdbc.queryForObject("SELECT MAX(movement_date) FROM inventory_movement", LocalDate.class);
            String statuses = String.join(",", jdbc.queryForList(
                    "SELECT part_key || ':' || status FROM demo_load_part ORDER BY ordinal", String.class));
            List<String> content = new java.util.ArrayList<>();
            content.addAll(jdbc.queryForList("SELECT 'ACCOUNT ' || name FROM crm_account ORDER BY id", String.class));
            content.addAll(jdbc.queryForList("SELECT 'SKU ' || p.name || ' / ' || c.code || ' / ' || u.code "
                    + "FROM catalog_sku s JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                    + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
                    + "JOIN catalog_unit u ON u.entity_id = s.entity_id AND u.id = s.unit_id ORDER BY s.id", String.class));
            content.addAll(jdbc.queryForList("SELECT 'EMPLOYEE ' || display_name FROM workforce_employee ORDER BY id",
                    String.class));
            content.addAll(jdbc.queryForList("SELECT 'EMAIL ' || email FROM crm_contact ORDER BY id", String.class));
            content.add("CATEGORIES " + jdbc.queryForObject("SELECT COUNT(*) FROM catalog_category", Integer.class));
            return new Snapshot(run, counts, last, statuses, content, openingSummary, agingSummary, revenueByMonth,
                    retailHistory, retailCatalog, riskApprovalSummary, supplierPayablesSummary,
                    manufacturingSourceCostSummary, fixedAssetSummary, subscriptionSummary, quotationHistory,
                    storySummaries);
        }
    }

    private static void assertFrequentReturner(DemoRun run, PlatformService platform, SalesService sales,
                                               org.kitchensink.erp.fulfillment.api.FulfillmentService fulfillment) {
        var retail = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals("DEMO-RETAIL"))
                .findFirst().orElseThrow();
        var story = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A customer who returns goods unusually often"))
                .findFirst().orElseThrow();
        long featuredReturnId = Long.parseLong(story.path().substring(story.path().lastIndexOf('/') + 1));
        Map<Long, org.kitchensink.erp.sales.api.SalesReturnAuthorization> authorizations = new java.util.TreeMap<>();
        for (int page = 0; ; page++) {
            var results = sales.searchReturns(ADMIN, retail.id(), "DEMO-RET-SALES-RTL-",
                    SalesReturnStatus.APPROVED, page, 100);
            results.entries().forEach(authorization -> authorizations.put(authorization.id(), authorization));
            if (!results.hasNext()) break;
        }
        var featuredAuthorization = authorizations.get(featuredReturnId);
        assertNotNull(featuredAuthorization);
        var featuredOrder = sales.order(ADMIN, retail.id(), featuredAuthorization.orderId());
        String prefix = featuredOrder.accountName() + " has ";
        String suffix = " posted return credits; other Retail customers each have at most one.";
        assertTrue(story.expected().startsWith(prefix));
        assertTrue(story.expected().endsWith(suffix));
        int declaredCount = Integer.parseInt(
                story.expected().substring(prefix.length(), story.expected().length() - suffix.length()));

        Map<Long, Integer> postedReturnsByCustomer = new java.util.TreeMap<>();
        for (int page = 0; ; page++) {
            var receipts = fulfillment.searchReturns(ADMIN, retail.id(), "DEMO-RET-FUL-RTL-", "POSTED", page, 100);
            for (var receipt : receipts.entries()) {
                var authorization = authorizations.get(receipt.salesReturnId());
                assertNotNull(authorization);
                var order = sales.order(ADMIN, retail.id(), authorization.orderId());
                postedReturnsByCustomer.merge(order.accountId(), 1, Integer::sum);
            }
            if (!receipts.hasNext()) break;
        }
        assertTrue(declaredCount >= 3);
        assertEquals(declaredCount, postedReturnsByCustomer.getOrDefault(featuredOrder.accountId(), 0));
        assertTrue(postedReturnsByCustomer.entrySet().stream()
                .filter(entry -> entry.getKey() != featuredOrder.accountId())
                .allMatch(entry -> entry.getValue() <= 1));
    }

    /** Same version, size and end date on two fresh databases give the same counts, manifest and parts. */
    @Test
    void sameInputsGiveTheSameContentAndNothingIsDatedAfterTheEndDate(TestReporter reporter) {
        Snapshot first = load("tiny-determinism-a");
        Snapshot second = load("tiny-determinism-b");
        assertEquals(first.run(), second.run());
        assertEquals(first.counts(), second.counts());
        assertEquals(first.content(), second.content());
        assertEquals(first.partStatuses(), second.partStatuses());
        assertEquals(first.openingSummary(), second.openingSummary());
        assertEquals(first.agingSummary(), second.agingSummary());
        assertEquals(first.revenueByMonth(), second.revenueByMonth());
        assertEquals(first.retailHistory(), second.retailHistory());
        assertEquals(first.retailCatalog(), second.retailCatalog());
        assertEquals(first.riskApprovalSummary(), second.riskApprovalSummary());
        assertEquals(first.supplierPayablesSummary(), second.supplierPayablesSummary());
        assertEquals(first.manufacturingSourceCostSummary(), second.manufacturingSourceCostSummary());
        assertEquals(first.fixedAssetSummary(), second.fixedAssetSummary());
        assertEquals(first.subscriptionSummary(), second.subscriptionSummary());
        assertEquals(first.quotationHistory(), second.quotationHistory());
        assertEquals(first.storySummaries(), second.storySummaries());
        assertEquals("loader-engine-v34", first.run().version());
        assertNotEquals(DemoDataLegacyRecipeTest.legacyFingerprint("loader-engine-v11", DemoProfile.TINY, END),
                first.run().fingerprint());
        assertEquals(69, first.counts().get("catalog_sku"));
        assertEquals(21, first.counts().get("quotation_quote"));
        assertEquals(55, first.run().salesOrders());
        assertEquals(43, first.run().receivableInvoices());
        assertEquals(43, first.run().receivablePayments());
        assertEquals(7, first.run().payableInvoices());
        assertEquals(3, first.run().payablePayments());
        assertEquals(3, first.run().fixedAssets());
        assertEquals(3, first.run().subscriptions());
        assertEquals(first.run().subscriptionInvoices(), second.run().subscriptionInvoices());
        assertEquals(0, first.run().subscriptionPayments());
        assertTrue(first.run().movements() > 106, "restockable returns add Inventory movements");
        assertEquals(20, first.run().purchaseOrders());
        assertEquals(first.run().salesOrders(), first.counts().get("sales_order"));
        assertEquals(first.run().receivableInvoices() + first.run().subscriptionInvoices(),
                first.counts().get("receivables_invoice"));
        assertEquals(first.run().receivablePayments() + first.run().subscriptionPayments(),
                first.counts().get("receivables_payment"));
        assertEquals(first.run().movements(), first.counts().get("inventory_movement"));
        assertEquals(first.run().purchaseOrders(), first.counts().get("procurement_purchase_order"));
        assertTrue(first.counts().get("quality_inspection_plan") > 0);
        assertEquals(first.counts().get("quality_inspection_plan"), first.counts().get("quality_inspection_result"));
        assertEquals(1, first.counts().get("quality_inspection_disposition"));
        assertEquals(1, first.counts().get("quality_disposition_hold_effect"));
        assertEquals(1, first.counts().get("inventory_quality_hold"));
        assertEquals(1, first.counts().get("inventory_quality_hold_event"));
        assertEquals(1, first.counts().get("quality_record"));
        assertEquals(3, first.counts().get("quality_record_history"));
        assertEquals(39, first.run().scenarios().size());
        DemoScenarioManifestAssertions.assertManifest(first.run(), 2);
        reporter.publishEntry("tiny-operational-stories", String.join("\n", first.storySummaries()));
        reporter.publishEntry("tiny-customer-return-counts", "Sales returns=" + first.run().salesReturns()
                + "; Fulfillment receipts=" + first.run().fulfillmentReturns()
                + "; posted dispositions=" + first.run().customerReturnDispositions()
                + "; credits=" + first.run().receivableCredits() + "; refunds=" + first.run().receivableRefunds()
                + "; Inventory movements=" + first.run().movements());
        assertEquals(36, first.counts().get("crm_account"));
        assertEquals(END, first.run().endDate());
        assertFalse(first.lastMovement().isAfter(END), "no movement after the end date: " + first.lastMovement());
        assertFalse(second.lastMovement().isAfter(END));
        assertEquals("MASTER-DEMO-MFG:COMPLETE,MASTER-DEMO-WHOLESALE:COMPLETE,MASTER-DEMO-RETAIL:COMPLETE,"
                        + "FISCAL-OPEN-DEMO-MFG:COMPLETE,FISCAL-OPEN-DEMO-WHOLESALE:COMPLETE,"
                        + "FISCAL-OPEN-DEMO-RETAIL:COMPLETE,B2B-HISTORY-DEMO-MFG:COMPLETE,"
                        + "B2B-HISTORY-DEMO-WHOLESALE:COMPLETE,RETAIL-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "CUSTOMER-RETURNS-RTL:COMPLETE,CUSTOMER-RETURNS-WHL:COMPLETE,"
                        + "QUOTATION-HISTORY-DEMO-MFG:COMPLETE,QUOTATION-HISTORY-DEMO-WHOLESALE:COMPLETE,"
                        + "QUOTATION-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "RISK-APPROVALS-DEMO-MFG:COMPLETE,RISK-APPROVALS-DEMO-WHOLESALE:COMPLETE,"
                        + "RISK-APPROVALS-DEMO-RETAIL:COMPLETE,"
                        + "PURCHASE-HISTORY-DEMO-MFG:COMPLETE,PURCHASE-HISTORY-DEMO-WHOLESALE:COMPLETE,"
                        + "PURCHASE-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "SUPPLY-CHAIN-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "QUALITY-INSPECTION-HISTORY:COMPLETE,PROJECT-HISTORY:COMPLETE,"
                        + "MANUFACTURING-RECIPE-SUPPLY:COMPLETE,MANUFACTURING-SOURCE-COST:COMPLETE,"
                        + "MANUFACTURING-PRODUCTION-HISTORY:COMPLETE,"
                        + "ASSET-HISTORY-DEMO-MFG:COMPLETE,ASSET-HISTORY-DEMO-WHOLESALE:COMPLETE,"
                        + "ASSET-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "SUBSCRIPTION-HISTORY-DEMO-MFG:COMPLETE,SUBSCRIPTION-HISTORY-DEMO-WHOLESALE:COMPLETE,"
                        + "SUBSCRIPTION-HISTORY-DEMO-RETAIL:COMPLETE,"
                        + "WHOLESALE-STOPPED-PAYER:COMPLETE,"
                        + "SUPPLIER-PAYABLES-DEMO-MFG:COMPLETE,SUPPLIER-PAYABLES-DEMO-WHOLESALE:COMPLETE,"
                        + "SUPPLIER-PAYABLES-DEMO-RETAIL:COMPLETE,SERIAL-SALES-ASSETS:COMPLETE,"
                        + "service-ticket-history:COMPLETE",
                first.partStatuses());
    }

    /** Without the test property the size is rejected, as in a packaged application, and nothing is created. */
    @Test
    void tinyIsRejectedUnlessTestsAllowIt() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:tiny-rejected;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));
            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals(0, context.getBean(JdbcTemplate.class).queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class));
        }
    }

    /** REQ-0002-R6, R8, R15: believable names, six categories per company, suitable units, no filler, no real addresses. */
    @Test
    void firstPagesShowBelievableContentInEveryCompany() {
        List<String> content = load("tiny-content").content();
        List<String> accounts = content.stream().filter(c -> c.startsWith("ACCOUNT ")).toList();
        List<String> skus = content.stream().filter(c -> c.startsWith("SKU ")).toList();
        List<String> employees = content.stream().filter(c -> c.startsWith("EMPLOYEE ")).toList();
        assertEquals(36, accounts.size());
        assertEquals(69, skus.size());
        assertTrue(accounts.stream().noneMatch(a -> a.matches(".*\\d.*") || a.contains("Fictional")), accounts.toString());
        assertTrue(skus.stream().noneMatch(a -> a.contains("model ") || a.contains("Fictional")), skus.toString());
        assertTrue(employees.stream().noneMatch(a -> a.contains("Fictional employee")), employees.toString());
        assertTrue(employees.stream().allMatch(a -> a.contains(" — ")), employees.toString());
        assertEquals(18, Integer.parseInt(content.stream().filter(c -> c.startsWith("CATEGORIES ")).findFirst()
                .orElseThrow().substring("CATEGORIES ".length())));
        assertEquals(69, skus.stream().map(c -> c.substring(0, c.indexOf(" / "))).distinct().count());
        assertTrue(content.stream().filter(c -> c.startsWith("EMAIL ")).allMatch(c -> c.endsWith(".example.invalid")));
    }
}
