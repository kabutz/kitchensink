// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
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
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies the atomic, idempotent Workflow production component issue across Inventory and Manufacturing. */
@SpringBootTest(classes = ProductionRunTestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProductionRunWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate REQUIRED_ON = LocalDate.of(2030, 6, 30);
    private static final LocalDate RECEIVED_ON = LocalDate.of(2030, 6, 10);
    private static final LocalDate ISSUE_DATE = LocalDate.of(2030, 6, 16);
    private static final AtomicInteger RUN = new AtomicInteger();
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
    static Path temporaryDirectory;

    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private BomRevisionService bomRevisions;
    @Autowired private WorkOrderService workOrders;
    @Autowired private WorkOrderProductionService production;
    @Autowired private ProductionIssueEvidence evidence;
    @Autowired private ProductionRunWorkflowService workflow;
    @Autowired private InventoryWipSourceVerifier wipSourceVerifier;
    @Autowired private JdbcInventoryWipSourceVerifier wipEventStore;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private int suffix;
    private int counter;
    private String familyCode;
    private String categoryCode;
    private long warehouseId;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporaryDirectory.resolve("production-run").toAbsolutePath() + ";LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Prepares distinct Catalog and Inventory fixture codes; prior tests' rows stay but are never reused. */
    @BeforeEach
    void setUp() {
        ProductionRunTestApplication.clearFault();
        suffix = RUN.incrementAndGet();
        counter = 0;
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("WF-PRW-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "WF-PRW-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        long inventoryAccount = accounting.createAccount(ADMIN, ENTITY_ID, "PRW-" + suffix + "-INV",
                "Production workflow Inventory " + suffix, AccountType.ASSET, null);
        long wipAccount = accounting.createAccount(ADMIN, ENTITY_ID, "PRW-" + suffix + "-WIP",
                "Production workflow WIP " + suffix, AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.INVENTORY, inventoryAccount);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.WORK_IN_PROGRESS, wipAccount);
        familyCode = "WF-PRW-FAM-" + suffix;
        categoryCode = "WF-PRW-CAT-" + suffix;
        catalog.createFamily(ADMIN, ENTITY_ID, familyCode, "Production workflow family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, categoryCode, "Production workflow category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "WF-PRW-WH-" + suffix,
                "Production workflow warehouse " + suffix, null);
    }

    @AfterEach
    void disarm() {
        ProductionRunTestApplication.clearFault();
    }

    /**
     * Multi-bin issue and the run commit together; references follow ascending bin IDs. A serial-tracked
     * component holds one Inventory batch per serial, so one material line splits into several movement lines.
     */
    @Test
    void issuesMultiBinSplitBatchesAndRecordsTheRunAtomically() {
        long componentA = product("A");
        long componentB = product("B");
        long serialized = product("S", TrackingPolicy.SERIAL);
        Order order = releasedOrder("10", componentA, componentB, serialized);
        long firstBin = bin();
        long secondBin = bin();
        String serialOne = "SN-" + suffix + "-1";
        String serialTwo = "SN-" + suffix + "-2";
        String serialThree = "SN-" + suffix + "-3";
        receive(firstBin, componentA, "5", "1.00");
        receiveSerials(firstBin, serialized, "1.00", serialOne, serialTwo);
        receiveSerials(firstBin, serialized, "2.50", serialThree);
        receive(secondBin, componentB, "5", "4.00");
        receive(secondBin, componentA, "1", "7.00");
        long movementsBefore = count("inventory_movement");
        long auditsBefore = count("organization_audit");

        ProductionIssueCommand command = new ProductionIssueCommand(" run-a1 ", ISSUE_DATE, List.of(
                new ProductionIssueLine(order.line(componentB), secondBin, new BigDecimal("3")),
                new ProductionIssueLine(order.line(componentA), secondBin, BigDecimal.ONE),
                new ProductionIssueLine(order.line(serialized), firstBin, new BigDecimal("2"), null,
                        List.of(serialThree, serialOne)),
                new ProductionIssueLine(order.line(componentA), firstBin, new BigDecimal("4"))));
        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command);

        assertEquals("RUN-A1", run.requestKey());
        assertEquals(1, run.sequenceNumber());
        assertEquals(ISSUE_DATE, run.issueDate());
        assertEquals(movementsBefore + 2, count("inventory_movement"));
        InventoryMovement first = movement("MFGI-RUN-A1-1");
        InventoryMovement second = movement("MFGI-RUN-A1-2");
        assertEquals(3, first.lines().size());
        assertEquals(2, second.lines().size());
        assertTrue(first.lines().stream().allMatch(line -> line.fromBinId() == firstBin));
        assertTrue(second.lines().stream().allMatch(line -> line.fromBinId() == secondBin));
        assertEquals(5, run.lines().size(), "every movement line is selected exactly once");
        for (ProductionRunLine line : run.lines()) {
            InventoryMovement source = line.movementId() == first.id() ? first : second;
            assertEquals(source.lines().get(line.movementLineNumber() - 1).skuId(), line.skuId());
            assertEquals(order.line(line.skuId()), line.materialLineNumber());
        }
        List<String> serialLines = run.lines().stream()
                .filter(line -> line.materialLineNumber() == order.line(serialized))
                .map(line -> line.serialCode() + "@" + line.unitCost().stripTrailingZeros().toPlainString())
                .sorted().toList();
        assertEquals(List.of(serialOne + "@1", serialThree + "@2.5"), serialLines);
        assertEquals(new BigDecimal("1"), onHand(firstBin, componentA));
        assertEquals(new BigDecimal("1"), onHand(firstBin, serialized));
        assertEquals(new BigDecimal("2"), onHand(secondBin, componentB));
        assertEquals(BigDecimal.ZERO, onHand(secondBin, componentA));
        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID, order.id()).state());
        assertEquals(auditsBefore + 12, count("organization_audit"),
                "two Inventory issues, five WIP links, one run and four Accounting journal audits");
        assertEquals(5, countRunSources(run.id()));
        assertEquals(5, countLinkedSources(run.id()));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                + "WHERE entity_id = ? AND work_order_id = ? AND source_type = 'MFG-WIP-MATERIAL'",
                Long.class, ENTITY_ID, order.id()));
        Set<Long> sourceEvents = run.lines().stream().map(line -> {
            InventoryWipSourceResolution resolution = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                    line.movementId(), line.movementLineNumber());
            assertEquals(InventoryWipSourceClassification.LINKED, resolution.classification());
            assertEquals(order.id(), resolution.workOrderId());
            assertEquals(run.id(), resolution.productionRunId());
            assertEquals(line.materialLineNumber(), resolution.materialLineNumber());
            return resolution.workflowEventId();
        }).collect(java.util.stream.Collectors.toSet());
        assertEquals(5, sourceEvents.size(), "each issued Inventory line has its own stable Workflow event");
        ProductionRunLine linkedLine = run.lines().getFirst();
        long returnRowsBefore = count("inventory_return");
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, ENTITY_ID,
                "PRW-LINK-RETURN-" + suffix, linkedLine.movementId(), linkedLine.movementLineNumber(),
                linkedLine.fromBinId(), linkedLine.quantity(), ISSUE_DATE.plusDays(1), true,
                "A linked WIP line cannot use an ordinary return."));
        assertEquals(returnRowsBefore, count("inventory_return"));

        ProductionRun replay = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(),
                new ProductionIssueCommand("RUN-A1", ISSUE_DATE, command.lines()));
        assertEquals(run, replay);
        assertEquals(first.description(), movement("MFGI-RUN-A1-1").description());
        assertEquals(movementsBefore + 2, count("inventory_movement"));
        assertEquals(auditsBefore + 12, count("organization_audit"));
        assertEquals(5, countRunSources(run.id()), "an exact retry reuses source event identities");
        assertEquals(new BigDecimal("1"), onHand(firstBin, componentA));
        assertEquals(1, production.searchProductionRuns(ADMIN, ENTITY_ID, order.id(), 0, 10).entries().size());
    }

    /** A verified zero-cent material movement persists one replayable no-journal event. */
    @Test
    void zeroCostMaterialIssueRecordsNoJournalAndReplays() {
        long component = product("ZERO");
        Order order = releasedOrder("1", component);
        long sourceBin = bin();
        receive(sourceBin, component, "1", "0.00");
        ProductionIssueCommand command = new ProductionIssueCommand("ZERO-COST", ISSUE_DATE,
                List.of(new ProductionIssueLine(order.line(component), sourceBin, BigDecimal.ONE)));
        long auditsBefore = count("organization_audit");

        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command);
        long movementId = run.lines().getFirst().movementId();
        String sourceReference = "MOVEMENT:" + movementId;
        assertTrue(jdbc.queryForObject("SELECT no_journal FROM workflow_wip_accounting_posting "
                + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                Boolean.class, ENTITY_ID, sourceReference));
        assertTrue(jdbc.queryForObject("SELECT journal_id IS NULL FROM workflow_wip_accounting_posting "
                + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                Boolean.class, ENTITY_ID, sourceReference));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                + "AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?", Long.class,
                ENTITY_ID, sourceReference));
        long auditsAfterPost = count("organization_audit");
        assertEquals(auditsBefore + 4, auditsAfterPost,
                "Inventory, Manufacturing, source-link and durable zero-cent audit events are retained");

        assertEquals(run, workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command));
        assertEquals(auditsAfterPost, count("organization_audit"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                + "WHERE entity_id = ? AND source_type = 'MFG-WIP-MATERIAL' AND source_reference = ?",
                Long.class, ENTITY_ID, sourceReference));
    }

    /** A missing WIP role rejects issuance and rolls back all source-owner effects. */
    @Test
    void missingWipRoleRollsBackTheComponentIssue() {
        long component = product("UNMAPPED");
        Order order = releasedOrder("2", component);
        long sourceBin = bin();
        receive(sourceBin, component, "2", "3.00");
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.WORK_IN_PROGRESS);
        long movementsBefore = count("inventory_movement");
        long runsBefore = count("manufacturing_production_run");
        long sourceEventsBefore = count("workflow_wip_source_event");
        long accountingEventsBefore = count("workflow_wip_accounting_posting");
        long journalsBefore = count("accounting_journal");
        long auditsBefore = count("organization_audit");
        BigDecimal stockBefore = onHand(sourceBin, component);

        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(),
                new ProductionIssueCommand("UNMAPPED-WIP", ISSUE_DATE,
                        List.of(new ProductionIssueLine(order.line(component), sourceBin, new BigDecimal("2"))))));
        assertEquals(movementsBefore, count("inventory_movement"));
        assertEquals(runsBefore, count("manufacturing_production_run"));
        assertEquals(sourceEventsBefore, count("workflow_wip_source_event"));
        assertEquals(accountingEventsBefore, count("workflow_wip_accounting_posting"));
        assertEquals(journalsBefore, count("accounting_journal"));
        assertEquals(auditsBefore, count("organization_audit"));
        assertEquals(stockBefore, onHand(sourceBin, component));
    }

    /** Reusing a key with any changed payload is rejected and leaves every participant unchanged. */
    @Test
    void changedReuseOfARequestKeyIsRejected() {
        long component = product("C");
        Order order = releasedOrder("10", component);
        Order other = releasedOrder("10", component);
        long firstBin = bin();
        long secondBin = bin();
        receive(firstBin, component, "10", "1.00");
        receive(secondBin, component, "10", "1.00");
        int line = order.line(component);
        workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand("REUSE", ISSUE_DATE,
                List.of(new ProductionIssueLine(line, firstBin, new BigDecimal("2")))));
        Snapshot before = snapshot(firstBin, secondBin, component);

        List<ProductionIssueCommand> changed = List.of(
                new ProductionIssueCommand("REUSE", ISSUE_DATE,
                        List.of(new ProductionIssueLine(line, firstBin, new BigDecimal("3")))),
                new ProductionIssueCommand("REUSE", ISSUE_DATE.plusDays(1),
                        List.of(new ProductionIssueLine(line, firstBin, new BigDecimal("2")))),
                new ProductionIssueCommand("REUSE", ISSUE_DATE,
                        List.of(new ProductionIssueLine(line, secondBin, new BigDecimal("2")))),
                new ProductionIssueCommand("REUSE", ISSUE_DATE, List.of(
                        new ProductionIssueLine(line, firstBin, new BigDecimal("2")),
                        new ProductionIssueLine(line, secondBin, BigDecimal.ONE))));
        for (ProductionIssueCommand command : changed) {
            assertThrows(IllegalArgumentException.class,
                    () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command));
            assertEquals(before, snapshot(firstBin, secondBin, component));
        }
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, other.id(),
                new ProductionIssueCommand("reuse", ISSUE_DATE,
                        List.of(new ProductionIssueLine(other.line(component), firstBin, new BigDecimal("2"))))));
        assertEquals(before, snapshot(firstBin, secondBin, component));
    }

    /** Source verification is entity-scoped, denies viewers and authorizes only the exact persisted link. */
    @Test
    void sourceVerifierScopesLinksAndDeniesUnauthorizedOrMismatchedEvidence() {
        long component = product("W");
        Order order = releasedOrder("5", component);
        long bin = bin();
        receive(bin, component, "5", "1.25");
        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand(
                "VERIFY", ISSUE_DATE, List.of(new ProductionIssueLine(order.line(component), bin,
                new BigDecimal("2")))));
        ProductionRunLine line = run.lines().getFirst();
        InventoryWipSourceResolution resolution = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                line.movementId(), line.movementLineNumber());
        long eventId = resolution.workflowEventId();

        assertEquals(InventoryWipSourceClassification.UNKNOWN, wipSourceVerifier.resolveWipSourceLink(ADMIN,
                ENTITY_ID, line.movementId(), line.movementLineNumber() + 1).classification());
        var authorization = wipSourceVerifier.authorizeWipDisposition(ADMIN, ENTITY_ID, eventId,
                line.movementId(), line.movementLineNumber(), "PRODUCTION", "a".repeat(64));
        assertEquals(InventoryWipSourceClassification.LINKED, authorization.classification());
        assertEquals(eventId, authorization.workflowEventId());
        assertEquals("PRODUCTION", authorization.kind());
        assertEquals("a".repeat(64), authorization.requestHash());
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, eventId + 1, line.movementId(), line.movementLineNumber(), "PRODUCTION", "a".repeat(64)));
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, eventId, line.movementId(), line.movementLineNumber() + 1, "PRODUCTION", "a".repeat(64)));
        assertThrows(SecurityException.class, () -> wipSourceVerifier.resolveWipSourceLink(VIEWER, ENTITY_ID,
                line.movementId(), line.movementLineNumber()));
        assertThrows(SecurityException.class, () -> wipSourceVerifier.authorizeWipDisposition(VIEWER, ENTITY_ID,
                eventId, line.movementId(), line.movementLineNumber(), "PRODUCTION", "a".repeat(64)));

        String foreignCode = "WF-PRW-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, foreignCode, "Foreign WIP verifier test", "USD");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(foreignCode)).findFirst().orElseThrow().id();
        assertEquals(InventoryWipSourceClassification.UNKNOWN, wipSourceVerifier.resolveWipSourceLink(ADMIN,
                foreignEntityId, line.movementId(), line.movementLineNumber()).classification());
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                foreignEntityId, eventId, line.movementId(), line.movementLineNumber(), "PRODUCTION", "a".repeat(64)));
    }

    /** Each material allocation gets an exact stable event, separate from its original run/source provenance. */
    @Test
    void outputAllocationEventsAuthorizeExactInventoryDispositionsAndReplay() throws Exception {
        long component = product("ALLOC");
        Order order = releasedOrder("5", component);
        long sourceBin = bin();
        receive(sourceBin, component, "5", "2.00");
        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand(
                "ALLOC-ISSUE", ISSUE_DATE, List.of(new ProductionIssueLine(order.line(component), sourceBin,
                new BigDecimal("5")))));
        ProductionRunLine sourceLine = run.lines().getFirst();
        OutputReportRequest request = outputAllocationRequest("ALLOC-REPORT-" + suffix, order, run, sourceLine,
                new BigDecimal("2"), new BigDecimal("3"));
        String reportFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, order.id(), request);

        List<List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent>> concurrent =
                concurrentlyRecordOutputAllocationEvents(request, reportFingerprint);
        List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> events = concurrent.getFirst();
        assertEquals(events.stream().map(JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent::workflowEventId)
                        .toList(), concurrent.getLast().stream()
                        .map(JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent::workflowEventId).toList());
        assertEquals(2, events.size());
        assertTrue(events.get(0).workflowEventId() != events.get(1).workflowEventId());
        assertEquals(1, events.getFirst().outputLineNumber());
        assertEquals(OutputDisposition.GOOD, events.getFirst().disposition());
        assertEquals(0, new BigDecimal("2").compareTo(events.getFirst().baseQuantity()));
        assertEquals(2, events.getLast().outputLineNumber());
        assertEquals(OutputDisposition.SCRAP, events.getLast().disposition());
        assertEquals(0, new BigDecimal("3").compareTo(events.getLast().baseQuantity()));
        InventoryWipSourceResolution originalSource = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                sourceLine.movementId(), sourceLine.movementLineNumber());
        assertEquals(run.id(), originalSource.productionRunId());
        assertEquals(sourceLine.materialLineNumber(), originalSource.materialLineNumber());
        for (JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent event : events) {
            assertEquals(originalSource.workflowEventId(), event.sourceWorkflowEventId());
            var authorization = wipSourceVerifier.authorizeWipDisposition(ADMIN, ENTITY_ID,
                    event.workflowEventId(), sourceLine.movementId(), sourceLine.movementLineNumber(),
                    "PRODUCTION", event.requestHash());
            assertEquals(event.workflowEventId(), authorization.workflowEventId());
            assertEquals(event.requestHash(), authorization.requestHash());
            var disposition = inventory.recordWipProductionDisposition(ADMIN, ENTITY_ID, event.workflowEventId(),
                    sourceLine.movementId(), sourceLine.movementLineNumber(), event.baseQuantity(), event.requestHash());
            assertEquals(event.workflowEventId(), disposition.workflowEventId());
            assertEquals(event.requestHash(), disposition.requestHash());
            assertEquals(disposition, inventory.recordWipProductionDisposition(ADMIN, ENTITY_ID,
                    event.workflowEventId(), sourceLine.movementId(), sourceLine.movementLineNumber(),
                    event.baseQuantity(), event.requestHash()));
        }
        assertEquals(List.of(new BigDecimal("4.00"), new BigDecimal("6.00")), events.stream()
                .map(event -> inventory.wipDispositionEvent(ADMIN, ENTITY_ID, event.workflowEventId(),
                        sourceLine.movementId(), sourceLine.movementLineNumber()).allocatedSourceCost())
                .toList());
        assertEquals(originalSource, wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                sourceLine.movementId(), sourceLine.movementLineNumber()),
                "allocation authorization must not replace the original work-order/run source link");

        List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> replay =
                recordOutputAllocationEvents(ADMIN, request, reportFingerprint);
        assertEquals(events.stream().map(JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent::workflowEventId)
                        .toList(), replay.stream()
                        .map(JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent::workflowEventId).toList());
        assertEquals(2, count("workflow_wip_output_allocation_event"));

        OutputReportRequest changed = outputAllocationRequest(request.requestKey(), order, run, sourceLine,
                BigDecimal.ONE, new BigDecimal("4"));
        String changedFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, order.id(), changed);
        assertThrows(IllegalArgumentException.class,
                () -> recordOutputAllocationEvents(ADMIN, changed, changedFingerprint));
        OutputReportRequest missingSource = new OutputReportRequest("MISSING-ALLOC-" + suffix, ISSUE_DATE,
                List.of(new OutputReportLineRequest(order.workOrder().skuId(), "EA", BigDecimal.ONE,
                        OutputDisposition.GOOD, List.of(new OutputReportInputAllocationRequest(run.id(),
                        sourceLine.lineNumber(), sourceLine.movementId() + 1, sourceLine.movementLineNumber(),
                        BigDecimal.ONE)), List.of())), List.of(1L));
        String missingSourceFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, order.id(),
                missingSource);
        assertThrows(IllegalArgumentException.class,
                () -> recordOutputAllocationEvents(ADMIN, missingSource, missingSourceFingerprint));
        assertEquals(2, count("workflow_wip_output_allocation_event"),
                "missing source evidence must not persist a partial allocation event set");
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, events.getFirst().workflowEventId(), sourceLine.movementId(),
                sourceLine.movementLineNumber(), "PRODUCTION", "f".repeat(64)));
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, events.getFirst().workflowEventId(), sourceLine.movementId(),
                sourceLine.movementLineNumber(), "RETURN", events.getFirst().requestHash()));
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, events.getFirst().workflowEventId(), sourceLine.movementId(),
                sourceLine.movementLineNumber() + 1, "PRODUCTION", events.getFirst().requestHash()));

        String foreignCode = "WF-PRW-ALLOC-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, foreignCode, "Foreign WIP allocation test", "USD");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(foreignCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                foreignEntityId, events.getFirst().workflowEventId(), sourceLine.movementId(),
                sourceLine.movementLineNumber(), "PRODUCTION", events.getFirst().requestHash()));
        assertThrows(IllegalArgumentException.class,
                () -> recordOutputAllocationEventsForEntity(ADMIN, foreignEntityId, request, reportFingerprint));
        assertThrows(SecurityException.class, () -> recordOutputAllocationEvents(VIEWER, request, reportFingerprint));
        assertEquals(2, count("workflow_wip_output_allocation_event"));

        long laterComponent = product("LATER");
        Order laterOrder = releasedOrder("1", laterComponent);
        long laterBin = bin();
        receive(laterBin, laterComponent, "1", "1.00");
        ProductionRun laterRun = workflow.issueComponents(ADMIN, ENTITY_ID, laterOrder.id(),
                new ProductionIssueCommand("AFTER-ALLOC", ISSUE_DATE,
                        List.of(new ProductionIssueLine(laterOrder.line(laterComponent), laterBin, BigDecimal.ONE))));
        long laterSourceEventId = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                laterRun.lines().getFirst().movementId(), laterRun.lines().getFirst().movementLineNumber())
                .workflowEventId();
        assertTrue(laterSourceEventId > events.getLast().workflowEventId(),
                "new source and allocation events share one global Workflow event-ID stream");
    }

    /** The canonical allocation hash matches the accepted Manufacturing handoff vector. */
    @Test
    void outputAllocationHashMatchesPublishedCanonicalExample() {
        OutputReportInputAllocationRequest allocation = new OutputReportInputAllocationRequest(41, 3, 701, 4,
                new BigDecimal("1.2500"));

        assertEquals("e831ccac68a06a32575882f0fd878840bf1d9b7403884f978178f68b7ca537f8",
                JdbcInventoryWipSourceVerifier.allocationRequestHash(
                        "6b0fdea1ff6087d817dc83f8d6a50a4f49129885645218fba2f82975746d7f13",
                        1, OutputDisposition.GOOD, allocation));
    }

    /** Invalid requests fail before any Inventory call, so no movement, run or audit appears. */
    @Test
    void invalidRequestsFailBeforeAnyInventoryEffect() {
        long component = product("V");
        Order order = releasedOrder("200", component);
        Order draft = draftOrder("10", component);
        long bin = bin();
        receive(bin, component, "5", "1.00");
        int line = order.line(component);
        Snapshot before = snapshot(bin, bin, component);
        List<ProductionIssueLine> valid = List.of(new ProductionIssueLine(line, bin, BigDecimal.ONE));
        List<ProductionIssueLine> hundredBins = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            hundredBins.add(new ProductionIssueLine(line, 1_000_000L + index, BigDecimal.ONE));
        }
        List<ProductionIssueLine> overfullBin = new ArrayList<>();
        for (int index = 0; index < 101; index++) {
            overfullBin.add(new ProductionIssueLine(line, bin, BigDecimal.ONE));
        }

        for (String key : List.of("ABCDEFGHIJKLM", "", " ", "-LEADING", "BAD_KEY", "BAD KEY", "ÄBC")) {
            assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID,
                    order.id(), new ProductionIssueCommand(key, ISSUE_DATE, valid)), key);
        }
        List<List<ProductionIssueLine>> invalidLines = List.of(List.of(),
                List.of(new ProductionIssueLine(line, bin, BigDecimal.ZERO)),
                List.of(new ProductionIssueLine(line, bin, new BigDecimal("-1"))),
                List.of(new ProductionIssueLine(0, bin, BigDecimal.ONE)),
                List.of(new ProductionIssueLine(line, 0, BigDecimal.ONE)),
                List.of(new ProductionIssueLine(line + 7, bin, BigDecimal.ONE)),
                hundredBins, overfullBin);
        for (List<ProductionIssueLine> lines : invalidLines) {
            assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID,
                    order.id(), new ProductionIssueCommand("INVALID", ISSUE_DATE, lines)));
        }
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, draft.id(),
                new ProductionIssueCommand("DRAFT", ISSUE_DATE,
                        List.of(new ProductionIssueLine(draft.line(component), bin, BigDecimal.ONE)))));
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, 999_999L,
                new ProductionIssueCommand("MISSING", ISSUE_DATE, valid)));
        assertThrows(SecurityException.class, () -> workflow.issueComponents(VIEWER, ENTITY_ID, order.id(),
                new ProductionIssueCommand("VIEWER", ISSUE_DATE, valid)));
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, 0, order.id(),
                new ProductionIssueCommand("ENTITY", ISSUE_DATE, valid)));
        assertEquals(before, snapshot(bin, bin, component));
        assertEquals(WorkOrderState.RELEASED, workOrders.workOrder(ADMIN, ENTITY_ID, order.id()).state());
    }

    /** A 12-character key with the 99th bin yields exactly Inventory's 20-character reference limit. */
    @Test
    void twelveCharacterKeyReachesTheNinetyNinthBinReference() {
        long component = product("K");
        Order order = releasedOrder("120", component);
        List<ProductionIssueLine> lines = new ArrayList<>();
        for (int index = 0; index < 99; index++) {
            long bin = bin();
            receive(bin, component, "1", "1.00");
            lines.add(new ProductionIssueLine(order.line(component), bin, BigDecimal.ONE));
        }

        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(),
                new ProductionIssueCommand("abcdefghijkl", ISSUE_DATE, lines));

        assertEquals("ABCDEFGHIJKL", run.requestKey());
        assertEquals(99, run.lines().size());
        InventoryMovement last = movement("MFGI-ABCDEFGHIJKL-99");
        assertEquals(20, last.reference().length());
        assertEquals(lines.getLast().binId(), last.lines().getFirst().fromBinId());
        assertEquals(99L, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?"
                + " AND reference LIKE 'MFGI-ABCDEFGHIJKL-%'", Long.class, ENTITY_ID));
    }

    /** Failures after Inventory issued stock roll back every movement, run, work-order event and audit. */
    @Test
    void participantFailuresRollBackEverything() {
        long component = product("R");
        Order order = releasedOrder("6", component);
        long firstBin = bin();
        long secondBin = bin();
        receive(firstBin, component, "8", "1.00");
        receive(secondBin, component, "2", "1.00");
        int line = order.line(component);
        Snapshot before = snapshot(firstBin, secondBin, component);
        long eventsBefore = count("manufacturing_work_order_event");
        ProductionIssueCommand command = new ProductionIssueCommand("ROLLBACK", ISSUE_DATE, List.of(
                new ProductionIssueLine(line, firstBin, new BigDecimal("5")),
                new ProductionIssueLine(line, secondBin, BigDecimal.ONE)));

        // Manufacturing rejects a cumulative quantity above the requirement after both bins were issued.
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(),
                new ProductionIssueCommand("ROLLBACK", ISSUE_DATE, List.of(
                        new ProductionIssueLine(line, firstBin, new BigDecimal("5")),
                        new ProductionIssueLine(line, secondBin, new BigDecimal("2"))))));
        assertUnchanged(before, eventsBefore, order, firstBin, secondBin, component);
        // Inventory rejects insufficient stock in the second bin after the first bin was issued.
        assertThrows(IllegalArgumentException.class, () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(),
                new ProductionIssueCommand("ROLLBACK", ISSUE_DATE, List.of(
                        new ProductionIssueLine(line, firstBin, new BigDecimal("5")),
                        new ProductionIssueLine(line, secondBin, new BigDecimal("3"))))));
        assertUnchanged(before, eventsBefore, order, firstBin, secondBin, component);
        for (Runnable arm : List.<Runnable>of(
                () -> ProductionRunTestApplication.failAfterAudit("Inventory issue posted: MFGI-ROLLBACK-2"),
                () -> ProductionRunTestApplication.failAfterAudit("Manufacturing component issue run"),
                () -> ProductionRunTestApplication.failAfterAudit("Inventory WIP source link established:"),
                () -> ProductionRunTestApplication.failAfterAudit("Accounting journal posted: WIP-M-"),
                () -> ProductionRunTestApplication.failAfter("recordComponentIssueRun"))) {
            arm.run();
            assertThrows(IllegalStateException.class,
                    () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command));
            assertUnchanged(before, eventsBefore, order, firstBin, secondBin, component);
        }

        ProductionRun run = workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), command);
        assertEquals(2, run.lines().size());
        assertEquals(new BigDecimal("3"), onHand(firstBin, component));
        assertEquals(new BigDecimal("1"), onHand(secondBin, component));
    }

    /** Concurrent runs serialize on the entity lock: one competing run wins, an identical retry replays. */
    @Test
    void concurrentRunsSerializeWithoutDeadlockOrPartialEffects() throws Exception {
        long component = product("Q");
        Order order = releasedOrder("10", component);
        long bin = bin();
        receive(bin, component, "20", "1.00");
        int line = order.line(component);
        long movementsBefore = count("inventory_movement");

        List<Object> competing = race(
                () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand("RACE-1",
                        ISSUE_DATE, List.of(new ProductionIssueLine(line, bin, new BigDecimal("6"))))),
                () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand("RACE-2",
                        ISSUE_DATE, List.of(new ProductionIssueLine(line, bin, new BigDecimal("6"))))));
        assertEquals(1, competing.stream().filter(ProductionRun.class::isInstance).count(), competing.toString());
        assertEquals(1, competing.stream().filter(IllegalArgumentException.class::isInstance).count(),
                competing.toString());
        ProductionRun winningRun = competing.stream().filter(ProductionRun.class::isInstance)
                .map(ProductionRun.class::cast).findFirst().orElseThrow();
        assertEquals(1, countRunSources(winningRun.id()));
        assertEquals(1, countLinkedSources(winningRun.id()));
        assertEquals(movementsBefore + 1, count("inventory_movement"));
        assertEquals(new BigDecimal("14"), onHand(bin, component));

        ProductionIssueCommand same = new ProductionIssueCommand("RACE-3", ISSUE_DATE,
                List.of(new ProductionIssueLine(line, bin, new BigDecimal("4"))));
        List<Object> identical = race(() -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), same),
                () -> workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), same));
        assertTrue(identical.stream().allMatch(ProductionRun.class::isInstance), identical.toString());
        assertEquals(identical.get(0), identical.get(1));
        ProductionRun replay = (ProductionRun) identical.getFirst();
        assertEquals(1, countRunSources(replay.id()));
        assertEquals(1, countLinkedSources(replay.id()));
        assertEquals(movementsBefore + 2, count("inventory_movement"));
        assertEquals(new BigDecimal("10"), onHand(bin, component));
        assertEquals(2, production.searchProductionRuns(ADMIN, ENTITY_ID, order.id(), 0, 10).entries().size());
    }

    /** The composed port reads Inventory's own record and reports unknown movements as absent. */
    @Test
    void evidencePortSnapshotsInventoryMovements() {
        long component = product("E");
        Order order = releasedOrder("10", component);
        long bin = bin();
        receive(bin, component, "3", "2.50");
        workflow.issueComponents(ADMIN, ENTITY_ID, order.id(), new ProductionIssueCommand("EVIDENCE", ISSUE_DATE,
                List.of(new ProductionIssueLine(order.line(component), bin, new BigDecimal("2")))));
        InventoryMovement movement = movement("MFGI-EVIDENCE-1");

        ProductionIssueSnapshot snapshot = evidence.issueMovement(ADMIN, ENTITY_ID, movement.id()).orElseThrow();

        assertEquals(movement.reference(), snapshot.reference());
        assertEquals("ISSUE", snapshot.sourceType());
        assertEquals(ISSUE_DATE, snapshot.movementDate());
        assertEquals(1, snapshot.lines().size());
        assertEquals(component, snapshot.lines().getFirst().skuId());
        assertEquals(bin, snapshot.lines().getFirst().fromBinId());
        assertEquals(0, new BigDecimal("5.00").compareTo(snapshot.lines().getFirst().extendedCost()));
        assertTrue(evidence.issueMovement(ADMIN, ENTITY_ID, 999_999L).isEmpty());
    }

    private void assertUnchanged(Snapshot before, long eventsBefore, Order order, long firstBin, long secondBin,
                                 long component) {
        assertEquals(before, snapshot(firstBin, secondBin, component));
        assertEquals(eventsBefore, count("manufacturing_work_order_event"));
        assertEquals(WorkOrderState.RELEASED, workOrders.workOrder(ADMIN, ENTITY_ID, order.id()).state());
    }

    private List<Object> race(java.util.concurrent.Callable<ProductionRun> first,
                              java.util.concurrent.Callable<ProductionRun> second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (java.util.concurrent.Callable<ProductionRun> call : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        return call.call();
                    } catch (RuntimeException exception) {
                        return exception;
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private long product(String kind) {
        return product(kind, TrackingPolicy.BULK);
    }

    /** Creates two output targets that split one Inventory issue line's source quantity.
     *
     * @param requestKey entity-unique report retry key
     * @param order released work order whose finished SKU is reported
     * @param run source production run
     * @param sourceLine issued Inventory line linked to the run
     * @param firstQuantity quantity assigned to the first output target
     * @param secondQuantity quantity assigned to the second output target
     * @return immutable request with distinct target lines
     */
    private OutputReportRequest outputAllocationRequest(String requestKey, Order order, ProductionRun run,
                                                         ProductionRunLine sourceLine, BigDecimal firstQuantity,
                                                         BigDecimal secondQuantity) {
        List<OutputReportLineRequest> lines = List.of(
                new OutputReportLineRequest(order.workOrder().skuId(), "EA", firstQuantity, OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(run.id(), sourceLine.lineNumber(),
                                sourceLine.movementId(), sourceLine.movementLineNumber(), firstQuantity)), List.of()),
                new OutputReportLineRequest(order.workOrder().skuId(), "EA", secondQuantity, OutputDisposition.SCRAP,
                        List.of(new OutputReportInputAllocationRequest(run.id(), sourceLine.lineNumber(),
                                sourceLine.movementId(), sourceLine.movementLineNumber(), secondQuantity)), List.of()));
        return new OutputReportRequest(requestKey, ISSUE_DATE, lines, List.of(1L));
    }

    /** Persists a request's output-allocation events for the fixture legal entity.
     *
     * @param actor authorizing actor
     * @param request report request to persist
     * @param fingerprint canonical parent request digest
     * @return persisted exact event set
     */
    private List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> recordOutputAllocationEvents(
            Actor actor, OutputReportRequest request, String fingerprint) {
        return recordOutputAllocationEventsForEntity(actor, ENTITY_ID, request, fingerprint);
    }

    /** Persists allocation events within the required transaction for a selected entity.
     *
     * @param actor authorizing actor
     * @param entityId owning legal entity
     * @param request report request to persist
     * @param fingerprint canonical parent request digest
     * @return persisted exact event set
     */
    private List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> recordOutputAllocationEventsForEntity(
            Actor actor, long entityId, OutputReportRequest request, String fingerprint) {
        return new TransactionTemplate(transactionManager).execute(status ->
                wipEventStore.recordOutputAllocationEvents(actor, entityId, request, fingerprint));
    }

    /** Races two exact requests to verify transactional event creation and replay converge.
     *
     * @param request report request to persist concurrently
     * @param fingerprint canonical parent request digest
     * @return both results in submission order
     * @throws Exception if either worker fails or does not complete
     */
    private List<List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent>> concurrentlyRecordOutputAllocationEvents(
            OutputReportRequest request, String fingerprint) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent>> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start the first exact retry.");
                }
                return recordOutputAllocationEvents(ADMIN, request, fingerprint);
            });
            Future<List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent>> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start the second exact retry.");
                }
                return recordOutputAllocationEvents(ADMIN, request, fingerprint);
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS), "both exact retries should reach the start gate");
            start.countDown();
            return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private long product(String kind, TrackingPolicy tracking) {
        String code = "WF-PRW-" + suffix + "-" + kind + "-" + ++counter;
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, code, familyCode, categoryCode, "EA",
                tracking, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private Order draftOrder(String outputQuantity, long... components) {
        long finished = product("FG");
        List<BomComponent> bom = new ArrayList<>();
        for (int index = 0; index < components.length; index++) {
            bom.add(new BomComponent(index + 1, components[index], "EA", BigDecimal.ONE, BigDecimal.ZERO));
        }
        int number = ++counter;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("WF-PRW-BOM-" + suffix + "-" + number,
                finished, "A", REQUIRED_ON, null, bom));
        WorkOrder order = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "WF-PRW-ORDER-" + suffix + "-" + number, "WO-PRW-" + suffix + "-" + number, finished,
                new BigDecimal(outputQuantity), REQUIRED_ON));
        return new Order(order);
    }

    private Order releasedOrder(String outputQuantity, long... components) {
        Order draft = draftOrder(outputQuantity, components);
        return new Order(production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for production"));
    }

    private long bin() {
        return inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "PRW-" + suffix + "-" + ++counter,
                "Production workflow bin");
    }

    private void receive(long binId, long skuId, String quantity, String unitCost) {
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, "PRWR-" + suffix + "-" + ++counter, binId,
                RECEIVED_ON, "Production workflow stock", List.of(new StockItemRequest(skuId,
                        new BigDecimal(quantity), "EA", new BigDecimal(unitCost), null, null, List.of(),
                        "Production workflow stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
    }

    private void receiveSerials(long binId, long skuId, String unitCost, String... serials) {
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, "PRWS-" + suffix + "-" + ++counter, binId,
                RECEIVED_ON, "Production workflow serials", List.of(new StockItemRequest(skuId,
                        BigDecimal.valueOf(serials.length), "EA", new BigDecimal(unitCost), null, null,
                        List.of(serials), "Production workflow serials")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
    }

    private InventoryMovement movement(String reference) {
        long id = jdbc.queryForObject("SELECT id FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                Long.class, ENTITY_ID, reference);
        return inventory.movement(ADMIN, ENTITY_ID, id);
    }

    private BigDecimal onHand(long binId, long skuId) {
        BigDecimal total = jdbc.queryForObject("SELECT COALESCE(SUM(on_hand), 0) FROM inventory_balance"
                + " WHERE entity_id = ? AND bin_id = ? AND sku_id = ?", BigDecimal.class, ENTITY_ID, binId, skuId);
        return total.signum() == 0 ? BigDecimal.ZERO : new BigDecimal(total.stripTrailingZeros().toPlainString());
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private long countRunSources(long runId) {
        return countRunSources(jdbc, runId);
    }

    private long countRunSources(JdbcTemplate template, long runId) {
        return template.queryForObject("SELECT COUNT(*) FROM workflow_wip_source_event WHERE entity_id = ? "
                + "AND production_run_id = ?", Long.class, ENTITY_ID, runId);
    }

    private long countLinkedSources(long runId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM inventory_wip_disposition_state WHERE entity_id = ? "
                + "AND production_run_id = ? AND source_classification = 'LINKED'", Long.class, ENTITY_ID, runId);
    }

    private Snapshot snapshot(long firstBin, long secondBin, long skuId) {
        return new Snapshot(count("inventory_movement"), count("inventory_movement_line"),
                count("manufacturing_production_run"), count("manufacturing_production_run_line"),
                count("workflow_wip_source_event"), count("inventory_wip_disposition_state"),
                count("workflow_wip_accounting_posting"), count("accounting_journal"),
                count("organization_audit"), onHand(firstBin, skuId), onHand(secondBin, skuId));
    }

    private record Snapshot(long movements, long movementLines, long runs, long runLines,
                            long wipSourceEvents, long wipDispositionStates, long wipAccountingPostings,
                            long accountingJournals, long audits,
                            BigDecimal firstBin, BigDecimal secondBin) {}

    private record Order(WorkOrder workOrder) {
        long id() {
            return workOrder.id();
        }

        int line(long skuId) {
            return workOrder.materials().stream().filter(material -> material.component().skuId() == skuId)
                    .mapToInt(WorkOrderMaterial::lineNumber).findFirst().orElseThrow();
        }
    }
}
