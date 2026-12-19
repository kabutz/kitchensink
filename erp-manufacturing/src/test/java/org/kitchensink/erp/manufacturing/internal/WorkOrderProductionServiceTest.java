// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.ComponentIssueRunRequest;
import org.kitchensink.erp.manufacturing.api.ComponentIssueSelection;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueLineSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunPage;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevision;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderOperation;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies release, FIFO-line genealogy, retries, transaction rollback and file-backed production-run persistence. */
@SpringBootTest(classes = WorkOrderProductionServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/platform/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkOrderProductionServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1;
    private static final LocalDate REQUIRED_ON = LocalDate.of(2030, 6, 15);
    private static final LocalDate ISSUE_DATE = LocalDate.of(2030, 6, 16);
    private static final Instant NOW = Instant.parse("2030-06-15T10:00:00Z");
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporary;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired BomRevisionService bomRevisions;
    @Autowired RoutingService routings;
    @Autowired WorkOrderService workOrders;
    @Autowired WorkOrderProductionService production;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableProductionIssueEvidence issueEvidence;
    @Autowired AuditFailureSwitch auditFailure;

    private int suffix;
    private String familyCode;
    private String categoryCode;
    private int nextProduct;
    private int nextOrder;

    /** Clears only Manufacturing transaction rows and prepares distinct Catalog fixture codes. */
    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM manufacturing_work_order_operation");
        jdbc.update("DELETE FROM manufacturing_production_run_line");
        jdbc.update("DELETE FROM manufacturing_production_run");
        jdbc.update("DELETE FROM manufacturing_work_order_event");
        jdbc.update("DELETE FROM manufacturing_work_order_material_path");
        jdbc.update("DELETE FROM manufacturing_work_order_material");
        jdbc.update("DELETE FROM manufacturing_work_order");
        issueEvidence.clear();
        auditFailure.failReleaseAudit = false;
        auditFailure.failRunAudit = false;
        suffix = RUN.incrementAndGet();
        nextProduct = 0;
        nextOrder = 0;
        familyCode = "MFG-PROD-FAM-" + suffix;
        categoryCode = "MFG-PROD-CAT-" + suffix;
        catalog.createFamily(ADMIN, ENTITY_ID, familyCode, "Production test family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, categoryCode, "Production test category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
    }

    /** Releases a draft, verifies audit/history, and proves same-reason retries do not duplicate either. */
    @Test
    void releasesDraftAndRetriesWithoutDuplicatingHistoryOrAudit() {
        WorkOrderFixture fixture = createWorkOrder("2");
        long auditsBefore = auditCount();
        auditFailure.failReleaseAudit = true;
        assertThrows(IllegalStateException.class,
                () -> production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production"));
        assertEquals(WorkOrderState.DRAFT, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        assertEquals(1, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());
        assertEquals(auditsBefore, auditCount());

        auditFailure.failReleaseAudit = false;
        WorkOrder released = production.release(ADMIN, ENTITY_ID, fixture.order().id(), " Ready for production ");
        assertEquals(WorkOrderState.RELEASED, released.state());
        assertEquals(2, released.history().size());
        assertEquals(WorkOrderState.DRAFT, released.history().getLast().fromState());
        assertEquals("Ready for production", released.history().getLast().reason());
        assertEquals(auditsBefore + 1, auditCount());
        assertEquals(released, production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production"));
        assertEquals(auditsBefore + 1, auditCount());
        assertTrue(released.operations().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Changed release reason"));
        assertThrows(SecurityException.class,
                () -> production.release(VIEWER, ENTITY_ID, fixture.order().id(), "Denied"));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, ENTITY_ID, fixture.order().id(), "Cannot cancel released order"));
        assertEquals(released, workOrders.searchWorkOrders(ADMIN, ENTITY_ID, released.reference(), "RELEASED", 0, 10)
                .entries().getFirst());
    }

    /** Freezes the route effective at release and keeps its operation snapshot after a later revision takes effect. */
    @Test
    void freezesEffectiveRoutingOperationsAtRelease() {
        WorkOrderFixture fixture = createWorkOrder("2");
        WorkCenter assembly = createWorkCenter("ASSEMBLY", "Assembly center");
        WorkCenter inspection = createWorkCenter("INSPECTION", "Final inspection center");
        RoutingRevision releasedRevision = createRouting("RELEASE-ROUTE", fixture, "A", REQUIRED_ON, REQUIRED_ON,
                new RoutingOperation(20, inspection.id(), BigDecimal.ZERO, BigDecimal.ONE),
                new RoutingOperation(10, assembly.id(), BigDecimal.ZERO, BigDecimal.ONE));

        WorkOrder released = production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        List<WorkOrderOperation> frozen = released.operations();

        assertEquals(List.of(10, 20), frozen.stream().map(WorkOrderOperation::operationSequence).toList());
        assertEquals(List.of("Assembly center", "Final inspection center"),
                frozen.stream().map(WorkOrderOperation::operationName).toList());
        assertEquals(List.of(assembly.id(), inspection.id()),
                frozen.stream().map(WorkOrderOperation::workCenterId).toList());
        assertTrue(frozen.stream().allMatch(operation -> operation.routingRevisionId() == releasedRevision.id()));
        assertEquals(2, operationCount(fixture.order().id()));

        WorkCenter laterCenter = createWorkCenter("LATER", "Later work center");
        createRouting("LATER-ROUTE", fixture, "B", REQUIRED_ON.plusDays(1), null,
                new RoutingOperation(30, laterCenter.id(), BigDecimal.ZERO, BigDecimal.ONE));

        WorkOrder reloaded = workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id());
        assertEquals(frozen, reloaded.operations());
        assertEquals(frozen, production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production")
                .operations());
        assertEquals(2, operationCount(fixture.order().id()));

        issueEvidence.put(8701, snapshot(fixture, 8701, "MFGI-ROUTESTART1-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8701, 201, "LOT-A", "2", "1", "2"))));
        production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(),
                runRequest("ROUTESTART1", ISSUE_DATE, new ComponentIssueSelection(1, 8701, 1)));
        WorkOrder started = workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id());
        assertEquals(WorkOrderState.IN_PROGRESS, started.state());
        assertEquals(frozen, started.operations());

        long otherEntity = platform.createPlatformSample(ADMIN);
        assertNotEquals(ENTITY_ID, otherEntity);
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.workOrder(ADMIN, otherEntity, fixture.order().id()));
    }

    /** Removes frozen operations with the release state and audit when a later transaction step fails. */
    @Test
    void rollsBackFrozenOperationsWhenReleaseAuditFails() {
        WorkOrderFixture fixture = createWorkOrder("1");
        WorkCenter center = createWorkCenter("ROLLBACK", "Rollback center");
        createRouting("ROLLBACK-ROUTE", fixture, "A", REQUIRED_ON, null,
                new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE));
        long auditsBefore = auditCount();
        auditFailure.failReleaseAudit = true;

        assertThrows(IllegalStateException.class,
                () -> production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production"));

        auditFailure.failReleaseAudit = false;
        WorkOrder unchanged = workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id());
        assertEquals(WorkOrderState.DRAFT, unchanged.state());
        assertTrue(unchanged.operations().isEmpty());
        assertEquals(0, operationCount(fixture.order().id()));
        assertEquals(1, unchanged.history().size());
        assertEquals(auditsBefore, auditCount());
    }

    /** Persists a FIFO-split partial issue, exact retry, a second partial run, search and file reload. */
    @Test
    void recordsFifoSplitIssueRunsAndPreservesThemAcrossFileReload() {
        WorkOrderFixture fixture = createWorkOrder("4");
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        List<ProductionIssueLineSnapshot> firstLines = List.of(
                issueLine(fixture, 1, 8101, 201, "LOT-A", "1.25", "2.50", "3.13"),
                issueLine(fixture, 2, 8101, 201, "LOT-B", "0.75", "3.00", "2.25"));
        issueEvidence.put(8101, snapshot(fixture, 8101, "MFGI-PART1-1", ISSUE_DATE, "ISSUE", "POSTED", firstLines));
        ComponentIssueRunRequest firstRequest = runRequest("PART1", ISSUE_DATE,
                new ComponentIssueSelection(1, 8101, 1), new ComponentIssueSelection(1, 8101, 2));
        long auditBefore = auditCount();

        ProductionRun first = production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(), firstRequest);
        issueEvidence.remove(8101);
        ComponentIssueRunRequest reorderedRetry = runRequest("PART1", ISSUE_DATE,
                new ComponentIssueSelection(1, 8101, 2), new ComponentIssueSelection(1, 8101, 1));
        assertEquals(first, production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(), reorderedRetry));
        assertEquals(1, count("manufacturing_production_run"));
        assertEquals(2, count("manufacturing_production_run_line"));
        assertEquals(auditBefore + 1, auditCount());
        assertEquals(WorkOrderState.IN_PROGRESS,
                workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        assertEquals(3, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());
        assertEquals(List.of("LOT-A", "LOT-B"), first.lines().stream().map(line -> line.batchCode()).toList());
        assertEquals(0, new BigDecimal("3.13").compareTo(first.lines().getFirst().extendedCost()));
        assertEquals(0, new BigDecimal("2.50").compareTo(first.lines().getFirst().unitCost()));
        assertEquals(first, production.productionRun(VIEWER, ENTITY_ID, first.id()));
        assertThrows(IllegalArgumentException.class, () -> production.recordComponentIssueRun(ADMIN, ENTITY_ID,
                fixture.order().id(), runRequest("PART1", ISSUE_DATE.plusDays(1),
                        new ComponentIssueSelection(1, 8101, 1), new ComponentIssueSelection(1, 8101, 2))));

        issueEvidence.put(8102, snapshot(fixture, 8102, "MFGI-PART2-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8102, 201, "LOT-C", "2", "4.00", "8.00"))));
        ProductionRun second = production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(),
                runRequest("PART2", ISSUE_DATE, new ComponentIssueSelection(1, 8102, 1)));
        assertEquals(2, second.sequenceNumber());
        assertEquals(3, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());

        issueEvidence.put(8103, snapshot(fixture, 8103, "MFGI-OVER-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8103, 201, "LOT-D", "0.01", "1.00", "0.01"))));
        assertThrows(IllegalArgumentException.class, () -> production.recordComponentIssueRun(ADMIN, ENTITY_ID,
                fixture.order().id(), runRequest("OVER", ISSUE_DATE, new ComponentIssueSelection(1, 8103, 1))));
        assertEquals(2, count("manufacturing_production_run"));
        assertEquals(3, count("manufacturing_production_run_line"));
        ProductionRunPage firstPage = production.searchProductionRuns(VIEWER, ENTITY_ID, fixture.order().id(), 0, 1);
        assertEquals(List.of(first), firstPage.entries());
        assertTrue(firstPage.hasNext());
        assertEquals(List.of(second), production.searchProductionRuns(VIEWER, ENTITY_ID, fixture.order().id(), 1, 1)
                .entries());

        jdbc.execute("SHUTDOWN");
        assertEquals(first, production.productionRun(VIEWER, ENTITY_ID, first.id()));
        assertEquals(second, production.searchProductionRuns(VIEWER, ENTITY_ID, fixture.order().id(), 1, 1)
                .entries().getFirst());
    }

    /** Rejects absent or mismatched Inventory evidence before any run, line, history or audit write. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsUnavailablePortAndUntrustedMovementSnapshots() {
        WorkOrderFixture fixture = createWorkOrder("5");
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        long auditsBefore = auditCount();
        ObjectProvider<ProductionIssueEvidence> missingProvider = mock(ObjectProvider.class);
        doReturn(null).when(missingProvider).getIfAvailable();
        WorkOrderProductionService missingPort = new JdbcWorkOrderProductionService(jdbc, platform, workOrders,
                missingProvider, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThrows(IllegalStateException.class, () -> missingPort.recordComponentIssueRun(ADMIN, ENTITY_ID,
                fixture.order().id(), runRequest("NOPORT", ISSUE_DATE,
                        new ComponentIssueSelection(1, 8200, 1))));

        assertRejected(fixture, "NOEVID", 8201, Optional.empty());
        assertRejected(fixture, "WRONGREF", 8202, Optional.of(snapshot(fixture, 8202, "MFGI-OTHER-1",
                ISSUE_DATE, "ISSUE", "POSTED", List.of(issueLine(fixture, 1, 8202, 202, "LOT-A", "1", "1", "1")))));
        assertRejected(fixture, "WRONGTYPE", 8203, Optional.of(snapshot(fixture, 8203, "MFGI-WRONGTYPE-1",
                ISSUE_DATE, "RECEIPT", "POSTED", List.of(issueLine(fixture, 1, 8203, 202, "LOT-A", "1", "1", "1")))));
        assertRejected(fixture, "WRONGSTAT", 8204, Optional.of(snapshot(fixture, 8204, "MFGI-WRONGSTAT-1",
                ISSUE_DATE, "ISSUE", "DRAFT", List.of(issueLine(fixture, 1, 8204, 202, "LOT-A", "1", "1", "1")))));
        assertRejected(fixture, "WRONGDATE", 8205, Optional.of(snapshot(fixture, 8205, "MFGI-WRONGDATE-1",
                ISSUE_DATE.minusDays(1), "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8205, 202, "LOT-A", "1", "1", "1")))));
        assertRejected(fixture, "WRONGENTITY", 8206, Optional.of(new ProductionIssueSnapshot(8206, ENTITY_ID + 1,
                "MFGI-WRONGENTITY-1", "ISSUE", fixture.order().reference(), ISSUE_DATE, "POSTED", "Evidence",
                List.of(issueLine(fixture, 1, 8206, 202, "LOT-A", "1", "1", "1")))));
        assertRejected(fixture, "WRONGSKU", 8207, Optional.of(snapshot(fixture, 8207, "MFGI-WRONGSKU-1",
                ISSUE_DATE, "ISSUE", "POSTED", List.of(issueLine(fixture, 1, 8207, 202, "LOT-A", "1", "1", "1",
                        fixture.componentSkuId() + 1, "EA")))));
        assertRejected(fixture, "WRONGUNIT", 8208, Optional.of(snapshot(fixture, 8208, "MFGI-WRONGUNIT-1",
                ISSUE_DATE, "ISSUE", "POSTED", List.of(issueLine(fixture, 1, 8208, 202, "LOT-A", "1", "1", "1",
                        fixture.componentSkuId(), "KG")))));
        assertRejected(fixture, "WRONGBIN", 8209, Optional.of(snapshot(fixture, 8209, "MFGI-WRONGBIN-1",
                ISSUE_DATE, "ISSUE", "POSTED", List.of(issueLine(fixture, 1, 8209, 202, "LOT-A", "1", "1", "1",
                        fixture.componentSkuId(), "EA", true)))));
        assertRejected(fixture, "INCOMPLETE", 8210, Optional.of(snapshot(fixture, 8210, "MFGI-INCOMPLETE-1",
                ISSUE_DATE, "ISSUE", "POSTED", List.of(issueLine(fixture, 1, 8210, 202, "LOT-A", "1", "1", "1"),
                        issueLine(fixture, 2, 8210, 202, "LOT-B", "1", "1", "1")))));
        assertThrows(IllegalArgumentException.class, () -> runRequest("DUPSEL", ISSUE_DATE,
                new ComponentIssueSelection(1, 8211, 1), new ComponentIssueSelection(2, 8211, 1)));
        assertEquals(0, count("manufacturing_production_run"));
        assertEquals(0, count("manufacturing_production_run_line"));
        assertEquals(WorkOrderState.RELEASED, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        assertEquals(2, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());
        assertEquals(auditsBefore, auditCount());
    }

    /** Verifies the 12-character key and ordinal 99 yield Inventory's maximum 20-character caller reference. */
    @Test
    void acceptsTwelveCharacterKeyThroughOrdinalNinetyNine() {
        WorkOrderFixture fixture = createWorkOrder("99");
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        List<ComponentIssueSelection> selections = new ArrayList<>();
        for (int ordinal = 1; ordinal <= 99; ordinal++) {
            long movementId = 8300 + 100 - ordinal;
            long binId = 9000 + ordinal;
            String reference = "MFGI-ABCDEFGHIJKL-" + ordinal;
            issueEvidence.put(movementId, snapshot(fixture, movementId, reference, ISSUE_DATE, "ISSUE", "POSTED",
                    List.of(issueLine(fixture, 1, movementId, binId, "LOT-" + ordinal, "1", "1", "1"))));
            selections.add(new ComponentIssueSelection(1, movementId, 1));
        }

        ProductionRun run = production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(),
                new ComponentIssueRunRequest("ABCDEFGHIJKL", ISSUE_DATE, selections));

        assertEquals(99, run.lines().size());
        assertEquals("MFGI-ABCDEFGHIJKL-99", issueEvidence.movement(8301).orElseThrow().reference());
        assertEquals(20, issueEvidence.movement(8301).orElseThrow().reference().length());
    }

    /** Serializes concurrent partial runs so their sequence and cumulative quantity remain consistent. */
    @Test
    void serializesConcurrentPartialRunsOnOneWorkOrder() throws Exception {
        WorkOrderFixture fixture = createWorkOrder("2");
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        issueEvidence.put(8401, snapshot(fixture, 8401, "MFGI-RUNA-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8401, 203, "LOT-A", "1", "1", "1"))));
        issueEvidence.put(8402, snapshot(fixture, 8402, "MFGI-RUNB-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8402, 203, "LOT-B", "1", "1", "1"))));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ProductionRun> first = executor.submit(() -> recordWhenReleased(ready, start, fixture,
                    runRequest("RUNA", ISSUE_DATE, new ComponentIssueSelection(1, 8401, 1))));
            Future<ProductionRun> second = executor.submit(() -> recordWhenReleased(ready, start, fixture,
                    runRequest("RUNB", ISSUE_DATE, new ComponentIssueSelection(1, 8402, 1))));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            Set<Integer> sequences = Set.of(first.get(30, TimeUnit.SECONDS).sequenceNumber(),
                    second.get(30, TimeUnit.SECONDS).sequenceNumber());
            assertEquals(Set.of(1, 2), sequences);
            BigDecimal consumed = jdbc.query("SELECT quantity FROM manufacturing_production_run_line"
                            + " WHERE entity_id = ? AND work_order_id = ?", (resultSet, row) ->
                            new BigDecimal(resultSet.getString("quantity")), ENTITY_ID, fixture.order().id())
                    .stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, new BigDecimal("2").compareTo(consumed));
            assertEquals(2, count("manufacturing_production_run"));
            assertEquals(WorkOrderState.IN_PROGRESS,
                    workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Prevents a physical Inventory movement line from being linked to two different work orders. */
    @Test
    void preventsMovementLineReuseAcrossWorkOrders() {
        WorkOrderFixture first = createWorkOrder("1");
        WorkOrderFixture second = createWorkOrder("1");
        production.release(ADMIN, ENTITY_ID, first.order().id(), "Ready for production");
        production.release(ADMIN, ENTITY_ID, second.order().id(), "Ready for production");
        issueEvidence.put(8501, snapshot(first, 8501, "MFGI-ONE-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(first, 1, 8501, 204, "LOT-A", "1", "1", "1"))));
        production.recordComponentIssueRun(ADMIN, ENTITY_ID, first.order().id(),
                runRequest("ONE", ISSUE_DATE, new ComponentIssueSelection(1, 8501, 1)));
        issueEvidence.put(8501, snapshot(second, 8501, "MFGI-TWO-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(second, 1, 8501, 204, "LOT-A", "1", "1", "1"))));

        assertThrows(IllegalArgumentException.class, () -> production.recordComponentIssueRun(ADMIN, ENTITY_ID,
                second.order().id(), runRequest("TWO", ISSUE_DATE, new ComponentIssueSelection(1, 8501, 1))));
        assertEquals(1, count("manufacturing_production_run"));
        assertEquals(1, count("manufacturing_production_run_line"));
        assertEquals(WorkOrderState.RELEASED,
                workOrders.workOrder(ADMIN, ENTITY_ID, second.order().id()).state());
    }

    /** Rolls back run rows, the first-run state event and work-order state when the shared audit fails. */
    @Test
    void rollsBackRunAndWorkOrderTransitionWhenAuditFails() {
        WorkOrderFixture fixture = createWorkOrder("1");
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        issueEvidence.put(8601, snapshot(fixture, 8601, "MFGI-AUDIT-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(fixture, 1, 8601, 205, "LOT-A", "1", "1", "1"))));
        long auditsBefore = auditCount();
        auditFailure.failRunAudit = true;

        assertThrows(IllegalStateException.class, () -> production.recordComponentIssueRun(ADMIN, ENTITY_ID,
                fixture.order().id(), runRequest("AUDIT", ISSUE_DATE, new ComponentIssueSelection(1, 8601, 1))));

        assertEquals(0, count("manufacturing_production_run"));
        assertEquals(0, count("manufacturing_production_run_line"));
        assertEquals(WorkOrderState.RELEASED,
                workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        assertEquals(2, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());
        assertEquals(auditsBefore, auditCount());
    }

    /** Replaces each supplied evidence row and checks that invalid runs remain mutation-free. */
    private void assertRejected(WorkOrderFixture fixture, String key, long movementId,
                                Optional<ProductionIssueSnapshot> snapshot) {
        if (snapshot.isPresent()) {
            issueEvidence.put(movementId, snapshot.get());
        } else {
            issueEvidence.remove(movementId);
        }
        assertThrows(IllegalArgumentException.class, () -> production.recordComponentIssueRun(ADMIN, ENTITY_ID,
                fixture.order().id(), runRequest(key, ISSUE_DATE, new ComponentIssueSelection(1, movementId, 1))));
    }

    /** Starts a concurrent production-run command after both workers reach the same barrier. */
    private ProductionRun recordWhenReleased(CountDownLatch ready, CountDownLatch start, WorkOrderFixture fixture,
                                             ComponentIssueRunRequest request) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent production-run test was not released");
        }
        return production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(), request);
    }

    /** Creates a work-order snapshot with one base-unit component requirement. */
    private WorkOrderFixture createWorkOrder(String outputQuantity) {
        long finishedSku = createProduct("FG");
        long componentSku = createProduct("COMP");
        String bomKey = "PROD-BOM-" + suffix + "-" + nextOrder;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest(bomKey, finishedSku, "A", REQUIRED_ON,
                null, List.of(new BomComponent(1, componentSku, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        nextOrder++;
        WorkOrderDraftRequest request = new WorkOrderDraftRequest("PROD-ORDER-" + suffix + "-" + nextOrder,
                "WO-PROD-" + suffix + "-" + nextOrder, finishedSku, new BigDecimal(outputQuantity), REQUIRED_ON);
        return new WorkOrderFixture(workOrders.createDraft(ADMIN, ENTITY_ID, request), componentSku);
    }

    /** Creates an entity-owned work center with a unique fixture reference. */
    private WorkCenter createWorkCenter(String code, String name) {
        return routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("MFG-PROD-CENTER-" + suffix + "-" + code, name));
    }

    /** Persists an effective routing for one work-order SKU. */
    private RoutingRevision createRouting(String key, WorkOrderFixture fixture, String revisionCode,
                                          LocalDate effectiveFrom, LocalDate effectiveThrough,
                                          RoutingOperation... operations) {
        return routings.createRoutingRevision(ADMIN, ENTITY_ID,
                new RoutingRevisionRequest("MFG-PROD-ROUTE-" + suffix + "-" + key,
                        fixture.order().skuId(), revisionCode, effectiveFrom, effectiveThrough, List.of(operations)));
    }

    /** Counts the frozen operation rows for one work order. */
    private long operationCount(long workOrderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order_operation"
                + " WHERE entity_id = ? AND work_order_id = ?", Long.class, ENTITY_ID, workOrderId);
    }

    /** Creates one active Catalog SKU in the test entity. */
    private long createProduct(String kind) {
        String code = "MFG-PROD-" + suffix + "-" + kind + "-" + ++nextProduct;
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, code, familyCode, categoryCode, "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", java.util.Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    /** Builds authoritative-looking Inventory movement evidence for the configured test port. */
    private ProductionIssueSnapshot snapshot(WorkOrderFixture fixture, long movementId, String reference,
                                             LocalDate movementDate, String sourceType, String status,
                                             List<ProductionIssueLineSnapshot> lines) {
        return new ProductionIssueSnapshot(movementId, ENTITY_ID, reference, sourceType, fixture.order().reference(),
                movementDate, status, "Manufacturing component issue", lines);
    }

    /** Builds one component line, optionally changing its SKU, unit, or destination to exercise rejection paths. */
    private ProductionIssueLineSnapshot issueLine(WorkOrderFixture fixture, int lineNumber, long movementId,
                                                  long binId, String batch, String quantity, String unitCost,
                                                  String extendedCost) {
        return issueLine(fixture, lineNumber, movementId, binId, batch, quantity, unitCost, extendedCost,
                fixture.componentSkuId(), "EA", false);
    }

    /** Builds one Inventory line with explicit boundary overrides. */
    private ProductionIssueLineSnapshot issueLine(WorkOrderFixture fixture, int lineNumber, long movementId,
                                                  long binId, String batch, String quantity, String unitCost,
                                                  String extendedCost, long skuId, String unitCode) {
        return issueLine(fixture, lineNumber, movementId, binId, batch, quantity, unitCost, extendedCost,
                skuId, unitCode, false);
    }

    /** Builds one Inventory line, including an optional unexpected destination bin. */
    private ProductionIssueLineSnapshot issueLine(WorkOrderFixture fixture, int lineNumber, long movementId,
                                                  long binId, String batch, String quantity, String unitCost,
                                                  String extendedCost, long skuId, String unitCode,
                                                  boolean destination) {
        String skuCode = catalog.sku(ADMIN, ENTITY_ID, fixture.componentSkuId()).sku();
        return new ProductionIssueLineSnapshot(lineNumber, skuId, skuCode, unitCode, binId, "BIN-" + binId,
                destination ? binId + 1 : null, destination ? "BIN-" + (binId + 1) : null, batch, null,
                new BigDecimal(quantity), new BigDecimal(unitCost), new BigDecimal(extendedCost));
    }

    /** Creates a canonical run request from the supplied selections. */
    private ComponentIssueRunRequest runRequest(String key, LocalDate issueDate,
                                               ComponentIssueSelection... selections) {
        return new ComponentIssueRunRequest(key, issueDate, List.of(selections));
    }

    /** Counts rows in a fixed Manufacturing table used by rollback assertions. */
    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    /** Reads the shared Platform audit count for transaction assertions. */
    private long auditCount() {
        return count("organization_audit");
    }

    /** Creates the actual module configuration with a test-only Inventory evidence port and audit failure switch. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, ManufacturingConfiguration.class, TestPorts.class})
    static class TestApplication {}

    /** Provides test evidence, deterministic time and a transactional audit failure seam. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        /** Provides the test-only Inventory snapshot source. */
        @Bean
        MutableProductionIssueEvidence productionIssueEvidence() {
            return new MutableProductionIssueEvidence();
        }

        /** Provides deterministic UTC time for work-order and run event assertions. */
        @Bean
        @Primary
        @Qualifier("manufacturingClock")
        Clock manufacturingTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        /** Wraps Platform audit only in tests to force transaction rollback at the audit boundary. */
        @Bean
        @Primary
        PlatformService auditedPlatformService(@Qualifier("platformService") PlatformService delegate,
                                               AuditFailureSwitch auditFailure) {
            return (PlatformService) Proxy.newProxyInstance(PlatformService.class.getClassLoader(),
                    new Class<?>[]{PlatformService.class}, (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("recordAuditEvent".equals(method.getName()) && args != null && args.length == 2
                                && args[1] instanceof String message) {
                            if (auditFailure.failReleaseAudit && message.startsWith("Manufacturing work order released")) {
                                throw new IllegalStateException("Work-order release audit unavailable");
                            }
                            if (auditFailure.failRunAudit && message.startsWith("Manufacturing component issue run")) {
                                throw new IllegalStateException("Production-run audit unavailable");
                            }
                        }
                        return result;
                    });
        }

        /** Creates the mutable test-only audit failure switch. */
        @Bean
        AuditFailureSwitch auditFailureSwitch() {
            return new AuditFailureSwitch();
        }
    }

    /** Mutable, entity-keyed Inventory evidence source for isolated production-service tests. */
    static class MutableProductionIssueEvidence implements ProductionIssueEvidence {
        private final ConcurrentHashMap<Long, ProductionIssueSnapshot> movements = new ConcurrentHashMap<>();

        /** Stores a snapshot under the movement identifier requested by a test caller. */
        void put(long requestedMovementId, ProductionIssueSnapshot snapshot) {
            movements.put(requestedMovementId, snapshot);
        }

        /** Removes a movement snapshot to model missing or unavailable Inventory evidence. */
        void remove(long movementId) {
            movements.remove(movementId);
        }

        /** Clears snapshots between test methods. */
        void clear() {
            movements.clear();
        }

        /** Reads the test snapshot without inventing evidence for absent movement identifiers. */
        @Override
        public Optional<ProductionIssueSnapshot> issueMovement(Actor actor, long entityId, long movementId) {
            return Optional.ofNullable(movements.get(movementId));
        }

        /** Reads a stored movement snapshot for reference-boundary assertions. */
        Optional<ProductionIssueSnapshot> movement(long movementId) {
            return Optional.ofNullable(movements.get(movementId));
        }
    }

    /** Selective audit failures used to verify one-transaction rollback semantics. */
    static class AuditFailureSwitch {
        volatile boolean failReleaseAudit;
        volatile boolean failRunAudit;
    }

    /** Stable identifiers for a work order and its one component SKU. */
    private record WorkOrderFixture(WorkOrder order, long componentSkuId) {}

    /** Supplies a unique file-backed H2 database to the Spring module context. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporary.resolve("work-order-production").toAbsolutePath());
    }
}