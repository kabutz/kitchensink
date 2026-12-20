// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies Workflow WIP source events and Inventory links survive a real file-database context restart. */
class ProductionRunWipSourceRestartTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2030, 6, 16);
    private static final LocalDate REQUIRED_ON = LocalDate.of(2030, 6, 30);
    private static final LocalDate RECEIVED_ON = LocalDate.of(2030, 6, 10);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";

    @TempDir
    Path temporaryDirectory;

    /** The source event and Inventory gate are stable across process-style application-context replacement. */
    @Test
    void sourceLinkSurvivesFileDatabaseRestartAndExactRetry() {
        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("production-run-restart").toAbsolutePath()
                + ";LOCK_TIMEOUT=10000";
        long workOrderId;
        long runId;
        long movementId;
        int movementLineNumber;
        long sourceBinId;
        BigDecimal sourceQuantity;
        InventoryWipSourceResolution beforeRestart;
        ProductionIssueCommand command;
        int materialLineNumber;

        try (ConfigurableApplicationContext first = start(databaseUrl)) {
            CatalogService catalog = first.getBean(CatalogService.class);
            InventoryService inventory = first.getBean(InventoryService.class);
            JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
            long component = product(catalog, jdbc, "WIP-RST-COMPONENT");
            long finished = product(catalog, jdbc, "WIP-RST-FINISHED");
            BomRevisionService bomRevisions = first.getBean(BomRevisionService.class);
            WorkOrderService workOrders = first.getBean(WorkOrderService.class);
            WorkOrderProductionService production = first.getBean(WorkOrderProductionService.class);
            bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("WIP-RST-BOM", finished,
                    "A", REQUIRED_ON, null, List.of(new BomComponent(1, component, "EA", BigDecimal.ONE,
                    BigDecimal.ZERO))));
            var workOrder = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest("WIP-RST-ORDER",
                    "WO-WIP-RST", finished, new BigDecimal("5"), REQUIRED_ON));
            var released = production.release(ADMIN, ENTITY_ID, workOrder.id(), "Ready for WIP source restart test");
            workOrderId = released.id();
            materialLineNumber = released.materials().getFirst().lineNumber();

            long warehouse = inventory.createWarehouse(ADMIN, ENTITY_ID, "WIP-RST-WH", "WIP restart warehouse", null);
            sourceBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouse, "WIP-RST-BIN", "WIP restart bin");
            long receipt = inventory.createReceipt(ADMIN, ENTITY_ID, "WIP-RST-RECEIPT", sourceBinId, RECEIVED_ON,
                    "WIP restart stock", List.of(new StockItemRequest(component, new BigDecimal("5"), "EA",
                            new BigDecimal("2.00"), null, null, List.of(), "WIP restart stock")));
            inventory.postReceipt(ADMIN, ENTITY_ID, receipt);
            sourceQuantity = new BigDecimal("2");
            command = new ProductionIssueCommand("WIP-RESTART", DATE,
                    List.of(new ProductionIssueLine(materialLineNumber, sourceBinId, sourceQuantity)));
            ProductionRun run = first.getBean(ProductionRunWorkflowService.class)
                    .issueComponents(ADMIN, ENTITY_ID, workOrderId, command);
            runId = run.id();
            var line = run.lines().getFirst();
            movementId = line.movementId();
            movementLineNumber = line.movementLineNumber();
            beforeRestart = first.getBean(InventoryWipSourceVerifier.class)
                    .resolveWipSourceLink(ADMIN, ENTITY_ID, movementId, movementLineNumber);
            assertEquals(InventoryWipSourceClassification.LINKED, beforeRestart.classification());
            assertEquals(1, count(jdbc, runId));
        }

        try (ConfigurableApplicationContext restarted = start(databaseUrl)) {
            InventoryWipSourceVerifier verifier = restarted.getBean(InventoryWipSourceVerifier.class);
            assertEquals(beforeRestart, verifier.resolveWipSourceLink(ADMIN, ENTITY_ID, movementId,
                    movementLineNumber));
            ProductionRun replay = restarted.getBean(ProductionRunWorkflowService.class)
                    .issueComponents(ADMIN, ENTITY_ID, workOrderId, command);
            assertEquals(runId, replay.id());
            assertEquals(1, count(restarted.getBean(JdbcTemplate.class), runId));
            InventoryService inventory = restarted.getBean(InventoryService.class);
            long movementsBeforeReturn = count(restarted.getBean(JdbcTemplate.class), "inventory_movement");
            assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, ENTITY_ID,
                    "WIP-RST-ORDINARY-RETURN", movementId, movementLineNumber, sourceBinId, sourceQuantity,
                    DATE.plusDays(1), true, "A linked WIP source cannot use an ordinary return."));
            assertEquals(movementsBeforeReturn, count(restarted.getBean(JdbcTemplate.class), "inventory_movement"));
        }
    }

    private ConfigurableApplicationContext start(String databaseUrl) {
        return new SpringApplicationBuilder(ProductionRunTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl, "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false")
                .run();
    }

    private long product(CatalogService catalog, JdbcTemplate jdbc, String code) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String family = code + "-FAM";
        String category = code + "-CAT";
        catalog.createFamily(ADMIN, ENTITY_ID, family, "WIP restart family");
        catalog.createCategory(ADMIN, ENTITY_ID, category, "WIP restart category", null);
        long sku = catalog.createProduct(ADMIN, ENTITY_ID, code, code, family, category, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }

    private static long count(JdbcTemplate jdbc, long runId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_source_event WHERE entity_id = ? "
                + "AND production_run_id = ?", Long.class, ENTITY_ID, runId);
    }

    private static long count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }
}