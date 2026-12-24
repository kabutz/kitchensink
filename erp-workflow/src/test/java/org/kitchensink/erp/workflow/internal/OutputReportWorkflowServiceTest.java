// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.OperationConfirmationRequest;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputOperationCostShareRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.OutputTrackingIdentityRequest;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Real-owner regression tests for atomic Workflow output-report orchestration. */
@SpringBootTest(classes = ProductionRunTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OutputReportWorkflowServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate RELEASE_DATE = LocalDate.of(2030, 7, 1);
    private static final LocalDate RECEIVED_ON = RELEASE_DATE.minusDays(1);
    private static final LocalDate REQUIRED_ON = RELEASE_DATE.plusDays(9);
    private static final LocalDate ISSUE_DATE = RELEASE_DATE;
    private static final LocalDate REPORT_DATE = RELEASE_DATE;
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
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private BomRevisionService bomRevisions;
    @Autowired private RoutingService routings;
    @Autowired private WorkCenterRateService rates;
    @Autowired private WorkOrderService workOrders;
    @Autowired private WorkOrderProductionService production;
    @Autowired private ProductionRunWorkflowService productionWorkflow;
    @Autowired private OutputReportWorkflowService outputWorkflow;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private Actor secondAdmin;
    private int productNumber;
    private int documentNumber;
    private String familyCode;
    private String categoryCode;
    private long warehouseId;

    /** Configures a file-H2 database with all source-owner and Workflow migrations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporaryDirectory.resolve("output-report-workflow").toAbsolutePath() + ";LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates isolated Catalog and Inventory fixture identities. */
    @BeforeEach
    void setUp() {
        ProductionRunTestApplication.clearFault();
        suffix = Integer.toString(NEXT_FIXTURE.incrementAndGet());
        secondAdmin = new Actor("second-admin-" + suffix, Actor.Role.ADMIN);
        platform.createLocalPersona(ADMIN, secondAdmin.id(), "Output Workflow administrator " + suffix,
                Actor.Role.ADMIN);
        productNumber = 0;
        documentNumber = 0;
        familyCode = "ORW-FAM-" + suffix;
        categoryCode = "ORW-CAT-" + suffix;
        catalog.createFamily(ADMIN, ENTITY_ID, familyCode, "Output workflow family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, categoryCode, "Output workflow category " + suffix, null);
        if (count("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'", ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "ORW-WH-" + suffix,
                "Output workflow warehouse " + suffix, null);
    }

    /** Clears any injected owner failure before the next test. */
    @AfterEach
    void clearFault() {
        ProductionRunTestApplication.clearFault();
    }

    /** Allocates only GOOD output, preserves scrap/rework and residual cost evidence, and replays without effects. */
    @Test
    void postsGoodOutputAndReplaysTheDurableResultWithoutReversingTheReceipt() {
        Fixture fixture = fixture();
        OutputReportRequest request = mixedRequest(fixture, "ORW-REPORT-" + suffix);
        long receiptCountBefore = count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID);
        long movementCountBefore = count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID);

        WorkflowOutputReportResult result = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);

        var report = result.report();
        var posting = result.finishedOutputPosting().orElseThrow();
        assertEquals(ENTITY_ID, report.entityId());
        assertEquals(fixture.workOrder().id(), report.workOrderId());
        assertEquals(request.requestKey(), report.requestKey());
        assertEquals(3, report.lines().size());
        assertEquals(OutputDisposition.GOOD, report.lines().get(0).disposition());
        assertEquals(OutputDisposition.SCRAP, report.lines().get(1).disposition());
        assertEquals(OutputDisposition.REWORK, report.lines().get(2).disposition());
        assertEquals(1, report.lines().get(0).materialDispositionEvidence().size());
        assertEquals(1, report.lines().get(1).materialDispositionEvidence().size());
        assertEquals(1, report.lines().get(2).materialDispositionEvidence().size());
        assertEquals(new BigDecimal("32.00"), report.lines().get(0).acceptedValue().orElseThrow().amount());
        assertEquals(List.of(1), posting.lines().stream().map(line -> line.outputLineNumber()).distinct().toList());
        assertEquals(3, count("SELECT COUNT(*) FROM workflow_wip_output_allocation_event WHERE report_request_key = ?",
                request.requestKey()));
        assertEquals(3, count("SELECT COUNT(*) FROM inventory_wip_disposition_event WHERE entity_id = ? AND "
                + "issue_movement_id = ?", ENTITY_ID, fixture.run().lines().getFirst().movementId()));
        assertEquals(3, count("SELECT COUNT(*) FROM manufacturing_output_report_material_evidence "
                + "WHERE output_report_id = ?", report.id()));
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_output_report_link WHERE entity_id = ? AND request_key = ?",
                ENTITY_ID, request.requestKey()));
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_finished_output_posting WHERE entity_id = ? "
                + "AND output_event_id = ?", ENTITY_ID, report.id()));
        assertEquals(receiptCountBefore + 1,
                count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID));
        assertEquals(movementCountBefore + 1,
                count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID));

        InventoryReceipt receipt = inventory.receipt(ADMIN, ENTITY_ID, posting.inventoryReceiptId());
        InventoryMovement movement = inventory.movement(ADMIN, ENTITY_ID, posting.inventoryMovementId());
        assertEquals("POSTED", receipt.status());
        assertEquals(1, receipt.lines().size());
        assertEquals(fixture.finishedSkuId(), receipt.lines().getFirst().skuId());
        assertEquals(1, movement.lines().size());
        assertEquals(new BigDecimal("32.00"), movement.lines().getFirst().extendedCost());
        assertEquals(BigDecimal.ONE, onHand(fixture.finishedBinId(), fixture.finishedSkuId()));
        assertEquals(BigDecimal.ZERO, onHand(fixture.finishedBinId(), fixture.componentSkuId()));
        assertTrue(production.costAllocations(ADMIN, ENTITY_ID, fixture.workOrder().id()).stream()
                .allMatch(allocation -> allocation.workflowReference().orElseThrow()
                        .equals("OUTPUT-REPORT-" + report.id())));

        long auditsAfterPost = count("SELECT COUNT(*) FROM organization_audit");
        WorkflowOutputReportResult replay = outputWorkflow.recordOutputReport(secondAdmin, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        assertEquals(result, replay);
        assertEquals(auditsAfterPost, count("SELECT COUNT(*) FROM organization_audit"));
        assertEquals(receiptCountBefore + 1,
                count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID));

        OutputReportRequest changed = new OutputReportRequest(request.requestKey(), REPORT_DATE.plusDays(1),
                request.lines(), request.operationAllocationIds(), request.residualWipOperationCostShares());
        assertThrows(IllegalArgumentException.class, () -> outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), changed, fixture.finishedBinId(), REPORT_DATE.plusDays(1)));
        assertEquals(auditsAfterPost, count("SELECT COUNT(*) FROM organization_audit"));
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_output_report_link WHERE entity_id = ? AND request_key = ?",
                ENTITY_ID, request.requestKey()));

        assertThrows(IllegalArgumentException.class, () -> inventory.cancelReceipt(ADMIN, ENTITY_ID,
                posting.inventoryReceiptId(), "Finished output receipts cannot be reversed."));
        assertEquals("POSTED", inventory.receipt(ADMIN, ENTITY_ID, posting.inventoryReceiptId()).status());
    }

    /** Persists scrap and rework reports without creating finished-goods receipts or movements. */
    @Test
    void reportWithoutGoodOutputLeavesAllOutputOutsideFinishedGoods() {
        Fixture fixture = fixture();
        OutputReportRequest request = scrapAndReworkRequest(fixture, "ORW-NO-GOOD-" + suffix);
        long receiptsBefore = count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID);
        long movementsBefore = count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID);

        WorkflowOutputReportResult result = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);

        assertFalse(result.finishedOutputPosting().isPresent());
        assertEquals(2, result.report().lines().size());
        assertEquals(OutputDisposition.SCRAP, result.report().lines().get(0).disposition());
        assertEquals(OutputDisposition.REWORK, result.report().lines().get(1).disposition());
        assertEquals(receiptsBefore, count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID));
        assertEquals(movementsBefore, count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID));
        assertEquals(0, count("SELECT COUNT(*) FROM workflow_finished_output_posting WHERE entity_id = ? "
                + "AND output_event_id = ?", ENTITY_ID, result.report().id()));
        assertEquals(BigDecimal.ZERO, onHand(fixture.finishedBinId(), fixture.finishedSkuId()));
        long auditsAfterPost = count("SELECT COUNT(*) FROM organization_audit");
        WorkflowOutputReportResult replay = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        assertEquals(result, replay);
        assertEquals(auditsAfterPost, count("SELECT COUNT(*) FROM organization_audit"));
    }

    /** A failure after the finished receipt audit rolls back every participant and permits an exact retry. */
    @Test
    void finishedReceiptAuditFailureRollsBackReportAllocationsAndInventory() {
        Fixture fixture = fixture();
        OutputReportRequest request = mixedRequest(fixture, "ORW-ROLLBACK-" + suffix);
        Snapshot before = snapshot(fixture);

        ProductionRunTestApplication.failAfterAudit("Workflow posted accepted output report");
        assertThrows(IllegalStateException.class, () -> outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE));

        assertEquals(before, snapshot(fixture));
        assertEquals(BigDecimal.ZERO, onHand(fixture.finishedBinId(), fixture.finishedSkuId()));
        ProductionRunTestApplication.clearFault();
        WorkflowOutputReportResult retry = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        assertTrue(retry.finishedOutputPosting().isPresent());
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_output_report_link WHERE entity_id = ? AND request_key = ?",
                ENTITY_ID, request.requestKey()));
    }

    private Fixture fixture() {
        long finishedSkuId = product("FG");
        long componentSkuId = product("COMP");
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null,
                List.of(new BomComponent(1, componentSkuId, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-ORDER-" + suffix + "-" + number, "ORW-WO-" + suffix + "-" + number,
                finishedSkuId, new BigDecimal("4"), REQUIRED_ON));
        WorkCenter center = routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("ORW-CENTER-" + suffix + "-" + number, "Output report center " + number));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("ORW-RATE-" + suffix + "-" + number,
                center.id(), RELEASE_DATE, new BigDecimal("48.0000"), new BigDecimal("25.0000")));
        routings.createRoutingRevision(ADMIN, ENTITY_ID, new RoutingRevisionRequest(
                "ORW-ROUTE-" + suffix + "-" + number, finishedSkuId, "A", RELEASE_DATE, null,
                List.of(new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for output report test");

        long sourceBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "ORW-SRC-" + suffix + "-" + number,
                "Output workflow component bin " + number);
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-FG-" + suffix + "-" + number, "Output workflow finished bin " + number);
        receive(sourceBinId, componentSkuId, "4", "2.00");
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWRUN" + suffix + number, ISSUE_DATE,
                        List.of(new ProductionIssueLine(1, sourceBinId, new BigDecimal("4")))));
        production.confirmOperation(ADMIN, ENTITY_ID, released.id(), new OperationConfirmationRequest(
                "ORW-CONF-" + suffix + "-" + number, 10, new BigDecimal("60"), RELEASE_DATE));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, ENTITY_ID, released.id());
        assertEquals(2, costs.size());
        return new Fixture(inProgress, finishedSkuId, componentSkuId, finishedBinId, run, costs);
    }

    private OutputReportRequest mixedRequest(Fixture fixture, String requestKey) {
        List<OutputOperationCostShareRequest> goodShares = new ArrayList<>();
        List<OutputOperationCostShareRequest> scrapShares = new ArrayList<>();
        List<OutputOperationCostShareRequest> reworkShares = new ArrayList<>();
        List<OutputOperationCostShareRequest> residualShares = new ArrayList<>();
        for (ProductionCostAllocation allocation : fixture.costs()) {
            BigDecimal good = share(allocation.amount(), "0.5");
            BigDecimal scrap = share(allocation.amount(), "0.1");
            BigDecimal rework = share(allocation.amount(), "0.2");
            BigDecimal residual = allocation.amount().subtract(good).subtract(scrap).subtract(rework);
            goodShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), good));
            scrapShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), scrap));
            reworkShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), rework));
            residualShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), residual));
        }
        List<OutputReportLineRequest> lines = List.of(
                outputLine(fixture, OutputDisposition.GOOD, goodShares),
                outputLine(fixture, OutputDisposition.SCRAP, scrapShares),
                outputLine(fixture, OutputDisposition.REWORK, reworkShares));
        return new OutputReportRequest(requestKey, REPORT_DATE, lines,
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), residualShares);
    }

    private OutputReportRequest scrapAndReworkRequest(Fixture fixture, String requestKey) {
        List<OutputOperationCostShareRequest> scrapShares = new ArrayList<>();
        List<OutputOperationCostShareRequest> reworkShares = new ArrayList<>();
        for (ProductionCostAllocation allocation : fixture.costs()) {
            BigDecimal scrap = share(allocation.amount(), "0.5");
            scrapShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), scrap));
            reworkShares.add(new OutputOperationCostShareRequest(allocation.allocationId(),
                    allocation.amount().subtract(scrap)));
        }
        List<OutputReportLineRequest> lines = List.of(
                outputLine(fixture, OutputDisposition.SCRAP, scrapShares),
                outputLine(fixture, OutputDisposition.REWORK, reworkShares));
        return new OutputReportRequest(requestKey, REPORT_DATE, lines,
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), List.of());
    }

    private OutputReportLineRequest outputLine(Fixture fixture, OutputDisposition disposition,
                                                List<OutputOperationCostShareRequest> costShares) {
        var source = fixture.run().lines().getFirst();
        return new OutputReportLineRequest(fixture.workOrder().skuId(), fixture.workOrder().unitCode(),
                BigDecimal.ONE, disposition,
                List.of(new OutputReportInputAllocationRequest(fixture.run().id(), source.lineNumber(),
                        source.movementId(), source.movementLineNumber(), BigDecimal.ONE)),
                List.of(), costShares, OutputTrackingIdentityRequest.empty());
    }

    private long product(String kind) {
        String code = "ORW-" + suffix + "-" + kind + "-" + ++productNumber;
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, code, familyCode, categoryCode, "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private void receive(long binId, long skuId, String quantity, String unitCost) {
        String reference = "ORW-RCP-" + suffix + "-" + ++documentNumber;
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, reference, binId, RECEIVED_ON,
                "Output workflow component stock", List.of(new StockItemRequest(skuId,
                        new BigDecimal(quantity), "EA", new BigDecimal(unitCost), null, null, List.of(),
                        "Output workflow source stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
    }

    private Snapshot snapshot(Fixture fixture) {
        var source = fixture.run().lines().getFirst();
        return new Snapshot(
                count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_wip_disposition_event WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_wip_output_allocation_event WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM manufacturing_output_report"),
                count("SELECT COUNT(*) FROM manufacturing_output_report_material_evidence"),
                count("SELECT COUNT(*) FROM manufacturing_operation_cost_allocation WHERE entity_id = ? "
                        + "AND work_order_id = ? AND workflow_reference IS NOT NULL", ENTITY_ID,
                        fixture.workOrder().id()),
                count("SELECT COUNT(*) FROM workflow_output_report_link WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_finished_output_posting WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_finished_output_posting_line WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM organization_audit"),
                decimal("SELECT COALESCE(SUM(cumulative_quantity), 0) FROM inventory_wip_disposition_state "
                        + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ?",
                        ENTITY_ID, source.movementId(), source.movementLineNumber()),
                decimal("SELECT COALESCE(SUM(cumulative_source_cost), 0) FROM inventory_wip_disposition_state "
                        + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ?",
                        ENTITY_ID, source.movementId(), source.movementLineNumber()));
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private BigDecimal onHand(long binId, long skuId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(on_hand), 0) FROM inventory_balance "
                + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ?", BigDecimal.class,
                ENTITY_ID, binId, skuId);
        return value.signum() == 0 ? BigDecimal.ZERO : value.stripTrailingZeros();
    }

    private BigDecimal decimal(String sql, Object... args) {
        return jdbc.queryForObject(sql, BigDecimal.class, args);
    }

    private static BigDecimal share(BigDecimal amount, String fraction) {
        return amount.multiply(new BigDecimal(fraction)).setScale(2, RoundingMode.UNNECESSARY);
    }

    private record Fixture(WorkOrder workOrder, long finishedSkuId, long componentSkuId, long finishedBinId,
                           ProductionRun run, List<ProductionCostAllocation> costs) {
        private Fixture {
            costs = List.copyOf(costs);
        }
    }

    private record Snapshot(long receipts, long movements, long fifoLayers, long dispositions,
                           long workflowAllocations, long reports, long materialEvidence, long markedCosts,
                           long outputLinks, long finishedOutputPostings, long finishedOutputLines, long audits,
                           BigDecimal cumulativeWipQuantity, BigDecimal cumulativeWipSourceCost) {}
}