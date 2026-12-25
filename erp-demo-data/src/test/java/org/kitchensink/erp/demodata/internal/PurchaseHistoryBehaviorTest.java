// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R7/R9/R10/R13: purchase history and supplier settlement remain fully reconciled. */
class PurchaseHistoryBehaviorTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    private static final String LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,classpath:META-INF/kitchensink/risk/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration,"
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    /** The lightweight test profile still executes the real purchase-order creation path. */
    @Test
    void tinyProfileCreatesItsDeclaredPurchaseOrderCount() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:purchase-history-volume;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false",
                        "kitchensink.demo.allow-tiny=true").run()) {
            var run = context.getBean(DemoDataService.class).seed(ADMIN, DemoProfile.TINY, END);
            assertEquals(DemoProfile.TINY.targets().purchaseOrders() + 11, run.purchaseOrders());
            ManufacturingRecipeAssertions.assertRecipe(ADMIN, run, context.getBean(PlatformService.class),
                    context.getBean(CatalogService.class), context.getBean(BomRevisionService.class),
                    context.getBean(RoutingService.class), context.getBean(WorkCenterRateService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class));
            var evidence = PurchaseHistoryAssertions.assertHistory(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(CatalogService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(org.kitchensink.erp.fulfillment.api.FulfillmentService.class),
                    context.getBean(ReceivablesService.class), context.getBean(PayablesService.class),
                    context.getBean(org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService.class),
                    context.getBean(AccountingService.class));
            assertEquals(7, run.payableInvoices());
            assertEquals(3, run.payablePayments());
            assertEquals(3, SupplierPayablesHistoryAssertions.assertHistory(ADMIN, run,
                    context.getBean(PlatformService.class), context.getBean(ProcurementService.class),
                    context.getBean(PayablesService.class), context.getBean(TreasuryService.class),
                    context.getBean(AccountingService.class)).size());
            assertTrue(evidence.documents().stream().anyMatch(document -> document.startsWith("ORDER|")));
            assertEquals(3, evidence.ratios().size());
        }
    }

    @Test
    void recipePartFailureRollsBackItsReceiptAndRetryPostsOneCompleteRecipe() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:manufacturing-recipe-rollback;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false",
                        "kitchensink.demo.allow-tiny=true").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            jdbc.execute("ALTER TABLE manufacturing_work_center ADD CONSTRAINT ck_test_mfg_recipe_failure "
                    + "CHECK (code <> 'DEMO-MFG-ASSEMBLY')");

            assertThrows(DataIntegrityViolationException.class,
                    () -> demo.seed(ADMIN, DemoProfile.TINY, END));

            assertEquals("FAILED", demo.progress(ADMIN).state());
            assertNoRecipeArtifacts(jdbc);
            jdbc.execute("ALTER TABLE manufacturing_work_center DROP CONSTRAINT ck_test_mfg_recipe_failure");

            var run = demo.seed(ADMIN, DemoProfile.TINY, END);
            assertEquals(69, run.skus());
            assertEquals(20, run.purchaseOrders());
            ManufacturingRecipeAssertions.assertRecipe(ADMIN, run, context.getBean(PlatformService.class),
                    context.getBean(CatalogService.class), context.getBean(BomRevisionService.class),
                    context.getBean(RoutingService.class), context.getBean(WorkCenterRateService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class));
            assertEquals("COMPLETE", demo.progress(ADMIN).state());
        }
    }

    private static void assertNoRecipeArtifacts(JdbcTemplate jdbc) {
        List<String> queries = List.of(
                "SELECT COUNT(*) FROM catalog_sku WHERE sku IN ('DEMO-MFG-COMP-BASIN-01', "
                        + "'DEMO-MFG-COMP-BRACKET-01', 'DEMO-MFG-FIN-SINK-01')",
                "SELECT COUNT(*) FROM procurement_supplier_catalog WHERE supplier_item_code IN "
                        + "('DEMO-REC-MFG-BASIN', 'DEMO-REC-MFG-BRACKET')",
                "SELECT COUNT(*) FROM procurement_purchase_order WHERE reference = 'DEMO-PO-REC-MFG-001'",
                "SELECT COUNT(*) FROM procurement_receipt WHERE reference = 'DEMO-DELIVERY-MFG-REC-001'",
                "SELECT COUNT(*) FROM inventory_batch WHERE batch_code IN "
                        + "('DEMO-MFG-REC-BASIN-001', 'DEMO-MFG-REC-BRACKET-001')",
                "SELECT COUNT(*) FROM inventory_movement WHERE description = "
                        + "'Procurement receipt DEMO-DELIVERY-MFG-REC-001'",
                "SELECT COUNT(*) FROM workflow_purchase_receipt_posting p JOIN procurement_receipt r "
                        + "ON r.entity_id = p.entity_id AND r.id = p.procurement_receipt_id "
                        + "WHERE r.reference = 'DEMO-DELIVERY-MFG-REC-001'",
                "SELECT COUNT(*) FROM manufacturing_work_center WHERE code IN "
                        + "('DEMO-MFG-FORMING', 'DEMO-MFG-ASSEMBLY')",
                "SELECT COUNT(*) FROM manufacturing_work_center_rate WHERE request_key LIKE "
                        + "'DEMO-MFG-RECIPE-SUPPLY-V1-%'",
                "SELECT COUNT(*) FROM manufacturing_bom_revision WHERE request_key = "
                        + "'DEMO-MFG-RECIPE-SUPPLY-V1-BOM'",
                "SELECT COUNT(*) FROM manufacturing_routing_revision WHERE request_key = "
                        + "'DEMO-MFG-RECIPE-SUPPLY-V1-ROUTING'");
        for (String query : queries) {
            assertEquals(0, jdbc.queryForObject(query, Integer.class), query);
        }
    }
}