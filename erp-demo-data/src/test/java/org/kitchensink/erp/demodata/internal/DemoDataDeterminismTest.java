// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R3 and R2: two fresh databases give the same content, and nothing is dated after the end date. */
@org.junit.jupiter.api.Tag("slow")
class DemoDataDeterminismTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    private static final String LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/receivables/db/migration,"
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
            "service_asset_entity_write_lock", "service_installed_asset", "service_installed_asset_exclusion",
            "service_installed_asset_event",
            "receivables_credit_note", "receivables_allocated_payment_refund", "receivables_payment_refund",
            "fulfillment_document_history", "projects_project", "projects_task", "projects_history",
            "projects_milestone", "projects_milestone_task", "projects_milestone_task_snapshot",
            "projects_billing_preview", "projects_cost_snapshot", "projects_change_request",
            "workforce_employee", "workforce_time_entry", "workforce_history",
            "assets_asset", "assets_depreciation_preview", "assets_impairment_preview",
            "assets_ledger_posting_evidence", "assets_history", "subscription_plan", "subscription_contract",
            "subscription_contract_rate", "subscription_usage", "subscription_billing_preview",
            "subscription_history", "workflow_subscription_billing", "demo_seed_scenario", "demo_load_part",
            "fiscal_period", "accounting_account",
            "accounting_journal", "accounting_journal_line", "receivables_invoice", "receivables_invoice_line",
            "receivables_payment", "receivables_payment_allocation", "payables_invoice",
            "payables_invoice_receipt_allocation", "payables_payment", "payables_payment_allocation",
            "payables_payment_proposal", "payables_payment_proposal_line", "treasury_bank_account",
            "treasury_statement", "treasury_statement_line", "treasury_match_group",
            "treasury_executable_payment_batch", "treasury_executable_payment_batch_line");

    private record Snapshot(DemoRun run, Map<String, Integer> counts, LocalDate lastMovement, String partStatuses,
                            List<String> openingSummary, List<String> salesOrderDateSummary,
                            PurchaseHistoryAssertions.Evidence purchaseHistory,
                            List<String> riskApprovalSummary, List<String> supplierPayablesSummary,
                            List<String> fixedAssetSummary, List<String> subscriptionSummary,
                            List<String> quotationHistory, List<String> storySummaries,
                            List<String> projectHistorySummary) {}

    private static Snapshot load(String name) {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false").run()) {
            Instant loadingStartedAt = Instant.now();
            DemoRun run = context.getBean(DemoDataService.class).seed(ADMIN, DemoProfile.SMALL, END);
            PlatformService platform = context.getBean(PlatformService.class);
            ManufacturingRecipeAssertions.assertRecipe(ADMIN, run, platform,
                    context.getBean(CatalogService.class),
                    context.getBean(org.kitchensink.erp.manufacturing.api.BomRevisionService.class),
                    context.getBean(org.kitchensink.erp.manufacturing.api.RoutingService.class),
                    context.getBean(org.kitchensink.erp.manufacturing.api.WorkCenterRateService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class));
            List<String> quotationHistory = QuotationHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(QuotationService.class));
            List<String> openingSummary = FiscalOpeningAssertions.assertOpeningData(ADMIN, run,
                    platform, context.getBean(AccountingService.class));
            List<String> salesOrderDateSummary = DemoDataTestAssertions.assertB2bSalesOrderDates(ADMIN, run,
                    platform, context.getBean(SalesService.class));
            PurchaseHistoryAssertions.Evidence purchaseHistory = PurchaseHistoryAssertions.assertHistory(ADMIN, run,
                    platform, context.getBean(CatalogService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(org.kitchensink.erp.fulfillment.api.FulfillmentService.class),
                    context.getBean(ReceivablesService.class), context.getBean(PayablesService.class),
                    context.getBean(org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService.class),
                    context.getBean(AccountingService.class));
            List<String> supplierPayablesSummary = SupplierPayablesHistoryAssertions.assertHistory(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(ProcurementService.class),
                    context.getBean(PayablesService.class), context.getBean(TreasuryService.class),
                    context.getBean(AccountingService.class));
            List<String> fixedAssetSummary = FixedAssetHistoryAssertions.assertHistory(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(AssetService.class),
                    context.getBean(AccountingService.class));
            List<String> subscriptionSummary = SubscriptionHistoryAssertions.assertHistory(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(SubscriptionService.class),
                    context.getBean(SubscriptionBillingWorkflowService.class), context.getBean(ReceivablesService.class),
                    context.getBean(AccountingService.class), false);
            List<String> riskApprovalSummary = RiskContentAssertions.assertContent(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(RiskService.class),
                    context.getBean(PayablesService.class), context.getBean(ProcurementService.class),
                    context.getBean(SalesService.class));
            List<String> storySummaries = DemoStoriesAssertions.assertAll(ADMIN, run, platform,
                    context.getBean(org.kitchensink.erp.crm.api.CrmService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(SalesService.class), context.getBean(ReceivablesService.class));
            storySummaries = java.util.stream.Stream.concat(storySummaries.stream(),
                    DemoQualityInspectionHistoryAssertions.assertHistory(ADMIN, run, loadingStartedAt, platform,
                            context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                            context.getBean(CatalogService.class),
                            context.getBean(org.kitchensink.erp.quality.api.QualityInspectionPlanService.class),
                            context.getBean(org.kitchensink.erp.quality.api.QualityInspectionDispositionService.class),
                            context.getBean(org.kitchensink.erp.quality.api.QualityService.class)).stream()).toList();
            List<String> projectHistorySummary = ProjectHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(org.kitchensink.erp.projects.api.ProjectsService.class),
                    context.getBean(org.kitchensink.erp.workforce.api.WorkforceService.class));
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            Map<String, Integer> counts = new java.util.TreeMap<>();
            for (String table : TABLES) {
                counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
            }
            LocalDate last = jdbc.queryForObject("SELECT MAX(movement_date) FROM inventory_movement", LocalDate.class);
            String statuses = String.join(",", jdbc.queryForList(
                    "SELECT part_key || ':' || status FROM demo_load_part ORDER BY ordinal", String.class));
            return new Snapshot(run, counts, last, statuses, openingSummary, salesOrderDateSummary, purchaseHistory,
                    riskApprovalSummary, supplierPayablesSummary, fixedAssetSummary, subscriptionSummary,
                    quotationHistory, storySummaries, projectHistorySummary);
        }
    }

    /** Same version, size and end date on two fresh databases give the same counts, manifest and parts. */
    @Test
    void sameInputsGiveTheSameContentAndNothingIsDatedAfterTheEndDate() {
        Snapshot first = load("determinism-a");
        Snapshot second = load("determinism-b");
        assertEquals(first.run(), second.run());
        assertEquals(first.counts(), second.counts());
        assertEquals(first.partStatuses(), second.partStatuses());
        assertEquals(first.openingSummary(), second.openingSummary());
        assertEquals(first.salesOrderDateSummary(), second.salesOrderDateSummary());
        assertEquals(first.purchaseHistory(), second.purchaseHistory());
        assertEquals(first.riskApprovalSummary(), second.riskApprovalSummary());
        assertEquals(first.supplierPayablesSummary(), second.supplierPayablesSummary());
        assertEquals(first.fixedAssetSummary(), second.fixedAssetSummary());
        assertEquals(first.subscriptionSummary(), second.subscriptionSummary());
        assertEquals(first.quotationHistory(), second.quotationHistory());
        assertEquals(first.storySummaries(), second.storySummaries());
        assertEquals(first.projectHistorySummary(), second.projectHistorySummary());
        assertEquals("loader-engine-v33", first.run().version());
        assertEquals(64, first.run().payableInvoices());
        assertEquals(3, first.run().payablePayments());
        assertEquals(50, first.run().fixedAssets());
        assertEquals(50, first.run().subscriptions());
        assertEquals(first.run().subscriptionInvoices(), first.run().subscriptionPayments());
        assertTrue(first.run().subscriptionInvoices() > 0);
        assertEquals(1_203, first.counts().get("catalog_sku"));
        assertEquals(21, first.counts().get("quotation_quote"));
        assertEquals(first.run().subscriptions(), first.counts().get("subscription_contract"));
        assertEquals(first.run().subscriptionInvoices(), first.counts().get("workflow_subscription_billing"));
        assertEquals(first.run().receivableInvoices() + first.run().subscriptionInvoices(),
                first.counts().get("receivables_invoice"));
        assertEquals(first.run().receivablePayments() + first.run().subscriptionPayments(),
                first.counts().get("receivables_payment"));
        assertEquals(END, first.run().endDate());
        assertEquals(DemoProfile.SMALL.targets().purchaseOrders() + 11, first.run().purchaseOrders());
        assertEquals(2, first.counts().get("manufacturing_work_center"));
        assertEquals(2, first.counts().get("manufacturing_work_center_rate"));
        assertEquals(1, first.counts().get("manufacturing_bom_revision"));
        assertEquals(2, first.counts().get("manufacturing_bom_component"));
        assertEquals(1, first.counts().get("manufacturing_routing_revision"));
        assertEquals(2, first.counts().get("manufacturing_routing_operation"));
        assertEquals(60, first.run().productionOrders());
        assertEquals(first.run().productionOrders(), first.counts().get("manufacturing_work_order"));
        assertEquals(first.run().productionOrders(), first.counts().get("manufacturing_production_run"));
        assertEquals(first.run().productionOrders(), first.counts().get("manufacturing_output_report"));
        assertEquals(first.run().productionOrders(), first.counts().get("workflow_output_report_link"));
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
}
