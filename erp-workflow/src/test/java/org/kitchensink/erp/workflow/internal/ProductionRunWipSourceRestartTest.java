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
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies WIP provenance and allocation events survive file-database restart and migration upgrade. */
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
        long issueJournalId;
        int movementLineNumber;
        long sourceBinId;
        BigDecimal sourceQuantity;
        InventoryWipSourceResolution beforeRestart;
        ProductionIssueCommand command;
        OutputReportRequest outputRequest;
        long allocationEventId;
        String allocationRequestHash;
        int materialLineNumber;
        WipMaterialReturnRequest materialReturnRequest;
        WipMaterialReturnResult materialReturnResult;
        InventoryWipDispositionEvent productionDisposition;

        try (ConfigurableApplicationContext first = start(databaseUrl)) {
            CatalogService catalog = first.getBean(CatalogService.class);
            InventoryService inventory = first.getBean(InventoryService.class);
            JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
            PlatformService platform = first.getBean(PlatformService.class);
            configureWipAccounting(platform, first.getBean(AccountingService.class));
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
            issueJournalId = jdbc.queryForObject("SELECT journal_id FROM workflow_wip_accounting_posting "
                    + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                    Long.class, ENTITY_ID, "MOVEMENT:" + movementId);
            assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                    + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                    Long.class, ENTITY_ID, "MOVEMENT:" + movementId));
            beforeRestart = first.getBean(InventoryWipSourceVerifier.class)
                    .resolveWipSourceLink(ADMIN, ENTITY_ID, movementId, movementLineNumber);
            assertEquals(InventoryWipSourceClassification.LINKED, beforeRestart.classification());
            assertEquals(1, count(jdbc, runId));
            outputRequest = new OutputReportRequest("WIP-ALLOC-RESTART", DATE,
                    List.of(new OutputReportLineRequest(released.skuId(), "EA", BigDecimal.ONE,
                            OutputDisposition.GOOD, List.of(new OutputReportInputAllocationRequest(runId,
                            line.lineNumber(), movementId, movementLineNumber, BigDecimal.ONE)), List.of())),
                    List.of(1L));
            String reportFingerprint = first.getBean(WorkOrderProductionService.class)
                    .outputReportRequestFingerprint(ADMIN, ENTITY_ID, workOrderId, outputRequest);
            var allocationEvents = new TransactionTemplate(first.getBean(PlatformTransactionManager.class))
                    .execute(status -> first.getBean(JdbcInventoryWipSourceVerifier.class)
                            .recordOutputAllocationEvents(ADMIN, ENTITY_ID, outputRequest, reportFingerprint));
            allocationEventId = allocationEvents.getFirst().workflowEventId();
            allocationRequestHash = allocationEvents.getFirst().requestHash();
            materialReturnRequest = new WipMaterialReturnRequest("WIP-RST-RETURN", movementId,
                    movementLineNumber, BigDecimal.ONE, sourceBinId, DATE.plusDays(1), true,
                    "Unused material returned after setup");
            materialReturnResult = first.getBean(WipMaterialReturnWorkflowService.class)
                    .returnWipMaterial(ADMIN, ENTITY_ID, materialReturnRequest);
            productionDisposition = inventory.recordWipProductionDisposition(ADMIN, ENTITY_ID, allocationEventId,
                    movementId, movementLineNumber, BigDecimal.ONE, allocationRequestHash);
            assertEquals(2, productionDisposition.sequence());
            long movementsBeforeReturn = count(jdbc, "inventory_movement");
            assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, ENTITY_ID,
                    "WIP-RST-ORDINARY-RETURN", movementId, movementLineNumber, sourceBinId, sourceQuantity,
                    DATE.plusDays(1), true, "A linked WIP source cannot use an ordinary return."));
            assertEquals(movementsBeforeReturn, count(jdbc, "inventory_movement"));
            long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                    .filter(period -> period.name().equals("WIP-RST-FY30")).findFirst().orElseThrow().id();
            platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        }

        try (ConfigurableApplicationContext restarted = start(databaseUrl)) {
            InventoryWipSourceVerifier verifier = restarted.getBean(InventoryWipSourceVerifier.class);
            InventoryService inventory = restarted.getBean(InventoryService.class);
            assertEquals(beforeRestart, verifier.resolveWipSourceLink(ADMIN, ENTITY_ID, movementId,
                    movementLineNumber));
            WipMaterialReturnWorkflowService returns = restarted.getBean(WipMaterialReturnWorkflowService.class);
            assertEquals(materialReturnResult,
                    returns.returnWipMaterial(ADMIN, ENTITY_ID, materialReturnRequest));
            assertEquals(materialReturnResult.inventoryDisposition(), inventory.wipDispositionEvent(ADMIN, ENTITY_ID,
                    materialReturnResult.workflowEventId(), movementId, movementLineNumber));
            assertEquals(productionDisposition, inventory.wipDispositionEvent(ADMIN, ENTITY_ID,
                    allocationEventId, movementId, movementLineNumber));
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_material_return_event "
                    + "WHERE entity_id = ? AND return_reference = ?", Long.class, ENTITY_ID, "WIP-RST-RETURN"));
            assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_material_return_posting "
                    + "WHERE entity_id = ? AND workflow_event_id = ?", Long.class, ENTITY_ID,
                    materialReturnResult.workflowEventId()));
            var replayedEvents = new TransactionTemplate(restarted.getBean(PlatformTransactionManager.class))
                    .execute(status -> restarted.getBean(JdbcInventoryWipSourceVerifier.class)
                            .recordOutputAllocationEvents(ADMIN, ENTITY_ID, outputRequest,
                                    restarted.getBean(WorkOrderProductionService.class)
                                            .outputReportRequestFingerprint(ADMIN, ENTITY_ID, workOrderId,
                                                    outputRequest)));
            assertEquals(allocationEventId, replayedEvents.getFirst().workflowEventId());
            assertEquals(allocationRequestHash, replayedEvents.getFirst().requestHash());
            assertEquals(allocationEventId, verifier.authorizeWipDisposition(ADMIN, ENTITY_ID, allocationEventId,
                    movementId, movementLineNumber, "PRODUCTION", allocationRequestHash).workflowEventId());
            long movementsBeforeClosedIssue = count(jdbc, "inventory_movement");
            long postingsBeforeClosedIssue = jdbc.queryForObject("SELECT COUNT(*) FROM "
                    + "workflow_wip_accounting_posting WHERE entity_id = ?", Long.class, ENTITY_ID);
            long journalsBeforeClosedIssue = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                    + "WHERE entity_id = ?", Long.class, ENTITY_ID);
            assertThrows(IllegalArgumentException.class, () -> restarted.getBean(ProductionRunWorkflowService.class)
                    .issueComponents(ADMIN, ENTITY_ID, workOrderId, new ProductionIssueCommand("WIP-CLOSED",
                            DATE, List.of(new ProductionIssueLine(materialLineNumber, sourceBinId,
                                    new BigDecimal("3"))))));
            assertEquals(movementsBeforeClosedIssue, count(jdbc, "inventory_movement"));
            assertEquals(postingsBeforeClosedIssue, jdbc.queryForObject("SELECT COUNT(*) FROM "
                    + "workflow_wip_accounting_posting WHERE entity_id = ?", Long.class, ENTITY_ID));
            assertEquals(journalsBeforeClosedIssue, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                    + "WHERE entity_id = ?", Long.class, ENTITY_ID));
            ProductionRun replay = restarted.getBean(ProductionRunWorkflowService.class)
                    .issueComponents(ADMIN, ENTITY_ID, workOrderId, command);
            assertEquals(runId, replay.id());
            assertEquals(1, count(restarted.getBean(JdbcTemplate.class), runId));
            assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                    + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                    Long.class, ENTITY_ID, "MOVEMENT:" + movementId));
            assertEquals(issueJournalId, jdbc.queryForObject("SELECT journal_id FROM "
                    + "workflow_wip_accounting_posting WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' "
                    + "AND source_reference = ?", Long.class, ENTITY_ID, "MOVEMENT:" + movementId));
        }
    }

    /** V23018 upgrades a populated Workflow source table and keeps new allocation IDs distinct from source IDs. */
    @Test
    void allocationMigrationUpgradesExistingWipSourcesAndKeepsEventIdsDistinct() {
        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("production-run-upgrade").toAbsolutePath()
                + ";LOCK_TIMEOUT=10000";
        long sourceEventId = 77L;
        long foreignSourceEventId = 88L;
        long issueMovementId = 8801L;
        long foreignIssueMovementId = 8802L;
        long foreignEntityId;
        try (ConfigurableApplicationContext previous = start(databaseUrl, "23017")) {
            PlatformService platform = previous.getBean(PlatformService.class);
            String foreignCode = "WF-WIP-UPG-FOREIGN";
            platform.createLegalEntity(ADMIN, foreignCode, "Foreign WIP upgrade test", "USD");
            foreignEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals(foreignCode)).findFirst().orElseThrow().id();
            JdbcTemplate jdbc = previous.getBean(JdbcTemplate.class);
            jdbc.update("INSERT INTO workflow_wip_source_event (id, entity_id, "
                            + "issue_movement_id, issue_line_number, work_order_id, production_run_id, "
                            + "material_line_number, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    sourceEventId, ENTITY_ID, issueMovementId, 1, 1L, 21L, 1, "legacy");
            jdbc.update("INSERT INTO workflow_wip_source_event (id, entity_id, "
                            + "issue_movement_id, issue_line_number, work_order_id, production_run_id, "
                            + "material_line_number, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    foreignSourceEventId, foreignEntityId, foreignIssueMovementId, 1, 2L, 22L, 1, "legacy");
        }

        try (ConfigurableApplicationContext upgraded = start(databaseUrl)) {
            JdbcTemplate jdbc = upgraded.getBean(JdbcTemplate.class);
            assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_source_event",
                    Long.class));
            OutputReportRequest request = new OutputReportRequest("UPGRADE-ALLOC", DATE,
                    List.of(new OutputReportLineRequest(2L, "EA", BigDecimal.ONE, OutputDisposition.GOOD,
                            List.of(new OutputReportInputAllocationRequest(21L, 1, issueMovementId, 1,
                                    BigDecimal.ONE)), List.of())), List.of(1L));
            String fingerprint = "a".repeat(64);
            TransactionTemplate transactions = new TransactionTemplate(
                    upgraded.getBean(PlatformTransactionManager.class));
            JdbcInventoryWipSourceVerifier store = upgraded.getBean(JdbcInventoryWipSourceVerifier.class);
            var events = transactions
                    .execute(status -> store.recordOutputAllocationEvents(ADMIN, ENTITY_ID, request, fingerprint));
            OutputReportRequest foreignRequest = new OutputReportRequest("UPGRADE-ALLOC-FOREIGN", DATE,
                    List.of(new OutputReportLineRequest(3L, "EA", BigDecimal.ONE, OutputDisposition.GOOD,
                            List.of(new OutputReportInputAllocationRequest(22L, 1, foreignIssueMovementId, 1,
                                    BigDecimal.ONE)), List.of())), List.of(1L));
            var foreignEvents = transactions.execute(status -> store.recordOutputAllocationEvents(ADMIN,
                    foreignEntityId, foreignRequest, "b".repeat(64)));

            assertEquals(foreignSourceEventId + 1, events.getFirst().workflowEventId());
            assertEquals(sourceEventId, events.getFirst().sourceWorkflowEventId());
            assertEquals(foreignSourceEventId + 2, foreignEvents.getFirst().workflowEventId());
            assertEquals(foreignSourceEventId, foreignEvents.getFirst().sourceWorkflowEventId());
            assertEquals(events.getFirst().workflowEventId(),
                    upgraded.getBean(InventoryWipSourceVerifier.class).authorizeWipDisposition(ADMIN, ENTITY_ID,
                            events.getFirst().workflowEventId(), issueMovementId, 1, "PRODUCTION",
                            events.getFirst().requestHash()).workflowEventId());
            InventoryWipSourceResolution resolution = upgraded.getBean(InventoryWipSourceVerifier.class)
                    .resolveWipSourceLink(ADMIN, ENTITY_ID, issueMovementId, 1);
            assertEquals(sourceEventId, resolution.workflowEventId());
            assertEquals(21L, resolution.productionRunId());
        }
    }

    private ConfigurableApplicationContext start(String databaseUrl) {
        return start(databaseUrl, null);
    }

    /** Starts a database context, optionally limiting Flyway to an earlier schema for migration-upgrade testing.
     *
     * @param databaseUrl file-H2 JDBC URL
     * @param flywayTarget optional last migration version to apply
     * @return started application context
     */
    private ConfigurableApplicationContext start(String databaseUrl, String flywayTarget) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(ProductionRunTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl, "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false");
        if (flywayTarget != null) {
            builder.properties("spring.flyway.target=" + flywayTarget);
        }
        return builder.run();
    }

    private void configureWipAccounting(PlatformService platform, AccountingService accounting) {
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .noneMatch(period -> period.name().equals("WIP-RST-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "WIP-RST-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        long inventory = accounting.createAccount(ADMIN, ENTITY_ID, "WIP-RST-INV", "WIP restart Inventory",
                AccountType.ASSET, null);
        long wip = accounting.createAccount(ADMIN, ENTITY_ID, "WIP-RST-WIP", "WIP restart work in progress",
                AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.INVENTORY, inventory);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.WORK_IN_PROGRESS, wip);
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