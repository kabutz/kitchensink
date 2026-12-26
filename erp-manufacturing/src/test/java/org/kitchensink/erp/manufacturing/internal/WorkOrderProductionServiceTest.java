// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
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
import org.kitchensink.erp.manufacturing.api.CostKind;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot;
import org.kitchensink.erp.manufacturing.api.OperationConfirmation;
import org.kitchensink.erp.manufacturing.api.OperationConfirmationRequest;
import org.kitchensink.erp.manufacturing.api.OperationReversal;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputMaterialDispositionEvidenceRef;
import org.kitchensink.erp.manufacturing.api.OutputOperationCostShareRequest;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportReceiptLink;
import org.kitchensink.erp.manufacturing.api.OutputReportReceiptRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.OutputTrackingIdentityRequest;
import org.kitchensink.erp.manufacturing.api.OutputValueAvailability;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueLineSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunPage;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionKind;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionSnapshot;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevision;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderHistoryEntry;
import org.kitchensink.erp.manufacturing.api.WorkOrderOperation;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.manufacturing.loader.WorkOrderProductionLoaderService;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Verifies work-order release, issue genealogy, operation costs, reversals, consumption and completion. */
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
    @Autowired WorkCenterRateService rates;
    @Autowired AdjustableClock testClock;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableProductionIssueEvidence issueEvidence;
    @Autowired AuditFailureSwitch auditFailure;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired RequestMappingHandlerMapping handlerMapping;
    @Autowired WorkOrderProductionLoaderService productionLoader;

    private int suffix;
    private String familyCode;
    private String categoryCode;
    private int nextProduct;
    private int nextOrder;
    private Actor secondAdmin;

    /** Clears only Manufacturing transaction rows and prepares distinct Catalog fixture codes. */
    @BeforeEach
    void setUp() {
        testClock.setInstant(NOW);
        jdbc.update("DELETE FROM manufacturing_output_report_serial_identity");
        jdbc.update("DELETE FROM manufacturing_output_report_material_evidence");
        jdbc.update("DELETE FROM manufacturing_output_report_operation_cost_share");
        jdbc.update("DELETE FROM manufacturing_output_report_residual_operation_cost_share");
        jdbc.update("DELETE FROM manufacturing_output_report_receipt_link");
        jdbc.update("DELETE FROM manufacturing_output_report_input_allocation");
        jdbc.update("DELETE FROM manufacturing_output_report_operation_allocation");
        jdbc.update("DELETE FROM manufacturing_output_report_line");
        jdbc.update("DELETE FROM manufacturing_output_report");
        jdbc.update("DELETE FROM manufacturing_operation_cost_allocation");
        jdbc.update("DELETE FROM manufacturing_operation_confirmation");
        jdbc.update("DELETE FROM manufacturing_work_center_rate");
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
        auditFailure.failConfirmationAudit = false;
        auditFailure.failReversalAudit = false;
        auditFailure.failMarkAudit = false;
        auditFailure.failCompletionAudit = false;
        auditFailure.failOutputReportAudit = false;
        suffix = RUN.incrementAndGet();
        secondAdmin = new Actor("second-admin-" + suffix, Actor.Role.ADMIN);
        platform.createLocalPersona(ADMIN, secondAdmin.id(), "Second administrator " + suffix, Actor.Role.ADMIN);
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
        assertEquals(LocalDate.ofInstant(NOW, ZoneOffset.UTC), released.history().getLast().releaseBusinessDate());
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

    /** Keeps historical release behind its qualified loader contract and off ordinary work-order routes. */
    @Test
    void loaderApiIsQualifiedAndNotExposedThroughProductionRoutes() {
        assertFalse(production instanceof WorkOrderProductionLoaderService);
        var descriptor = WorkOrderProductionLoaderService.class.getModule().getDescriptor();
        assertNotNull(descriptor);
        var loaderExport = descriptor.exports().stream()
                .filter(exported -> exported.source().equals("org.kitchensink.erp.manufacturing.loader"))
                .findFirst().orElseThrow();
        assertTrue(loaderExport.isQualified());
        assertEquals(Set.of("org.kitchensink.erp.demodata"), loaderExport.targets());
        assertTrue(handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .noneMatch(path -> path.toLowerCase(java.util.Locale.ROOT).contains("as-of")
                        || path.toLowerCase(java.util.Locale.ROOT).contains("asof")));
    }

    /** Uses a historical routing revision while release events and shared audit retain actual processing time. */
    @Test
    void loaderReleaseSelectsHistoricalRouteAndRetriesOnlyExactDetails() {
        WorkOrderFixture fixture = createWorkOrder("1");
        LocalDate releaseDate = REQUIRED_ON.minusDays(2);
        WorkCenter historicalCenter = createWorkCenter("HISTORICAL", "Historical route center");
        WorkCenter currentCenter = createWorkCenter("CURRENT", "Current route center");
        RoutingRevision historicalRoute = createRouting("HISTORICAL-ROUTE", fixture, "A", releaseDate.minusDays(5),
                releaseDate, new RoutingOperation(10, historicalCenter.id(), BigDecimal.ZERO, BigDecimal.ONE));
        createRouting("CURRENT-ROUTE", fixture, "B", releaseDate.plusDays(1), null,
                new RoutingOperation(20, currentCenter.id(), BigDecimal.ZERO, BigDecimal.ONE));
        long auditsBefore = auditCount();
        Instant auditStartedAt = Instant.now();

        WorkOrder released = productionLoader.releaseAsOf(ADMIN, ENTITY_ID, fixture.order().id(),
                " Historical release ", releaseDate);

        Instant auditFinishedAt = Instant.now();
        WorkOrderHistoryEntry releaseEvent = released.history().getLast();
        assertEquals(WorkOrderState.RELEASED, released.state());
        assertEquals("Historical release", releaseEvent.reason());
        assertEquals(releaseDate, releaseEvent.releaseBusinessDate());
        assertEquals(NOW, releaseEvent.occurredAt());
        assertEquals(List.of(10), released.operations().stream().map(WorkOrderOperation::operationSequence).toList());
        assertEquals(historicalRoute.id(), released.operations().getFirst().routingRevisionId());
        assertEquals(auditsBefore + 1, auditCount());
        Instant auditAt = platform.audit(ADMIN).getFirst().occurredAt();
        assertFalse(auditAt.isBefore(auditStartedAt));
        assertFalse(auditAt.isAfter(auditFinishedAt));

        assertEquals(released, productionLoader.releaseAsOf(ADMIN, ENTITY_ID, fixture.order().id(),
                "Historical release", releaseDate));
        assertEquals(auditsBefore + 1, auditCount());
        assertThrows(IllegalArgumentException.class, () -> productionLoader.releaseAsOf(ADMIN, ENTITY_ID,
                fixture.order().id(), "Historical release", releaseDate.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> productionLoader.releaseAsOf(ADMIN, ENTITY_ID,
                fixture.order().id(), "Changed release reason", releaseDate));
        assertEquals(released, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()));
        assertEquals(auditsBefore + 1, auditCount());
    }

    /** Validates loader authorization and date boundaries before changes and rolls back a failed audit. */
    @Test
    void loaderReleaseRejectsUnauthorizedFutureAndCrossEntityCallsAndRollsBackAuditFailure() {
        WorkOrderFixture fixture = createWorkOrder("1");
        long auditsBefore = auditCount();
        assertThrows(SecurityException.class, () -> productionLoader.releaseAsOf(VIEWER, ENTITY_ID,
                fixture.order().id(), "Denied", REQUIRED_ON));
        assertThrows(IllegalArgumentException.class, () -> productionLoader.releaseAsOf(ADMIN, 999_999,
                fixture.order().id(), "Foreign entity", REQUIRED_ON));
        assertThrows(IllegalArgumentException.class, () -> productionLoader.releaseAsOf(ADMIN, ENTITY_ID,
                fixture.order().id(), "Future release", REQUIRED_ON.plusDays(1)));
        assertEquals(WorkOrderState.DRAFT, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).state());
        assertEquals(1, workOrders.workOrder(ADMIN, ENTITY_ID, fixture.order().id()).history().size());
        assertEquals(0, operationCount(fixture.order().id()));
        assertEquals(auditsBefore, auditCount());

        WorkOrder releasedToday = productionLoader.releaseAsOf(ADMIN, ENTITY_ID, fixture.order().id(),
                "Release today", LocalDate.ofInstant(NOW, ZoneOffset.UTC));
        assertEquals(LocalDate.ofInstant(NOW, ZoneOffset.UTC), releasedToday.history().getLast().releaseBusinessDate());

        WorkOrderFixture rollbackFixture = createWorkOrder("1");
        long auditsBeforeFailure = auditCount();
        auditFailure.failReleaseAudit = true;
        try {
            assertThrows(IllegalStateException.class, () -> productionLoader.releaseAsOf(ADMIN, ENTITY_ID,
                    rollbackFixture.order().id(), "Audit rollback", REQUIRED_ON.minusDays(1)));
        } finally {
            auditFailure.failReleaseAudit = false;
        }
        WorkOrder unchanged = workOrders.workOrder(ADMIN, ENTITY_ID, rollbackFixture.order().id());
        assertEquals(WorkOrderState.DRAFT, unchanged.state());
        assertEquals(1, unchanged.history().size());
        assertTrue(unchanged.operations().isEmpty());
        assertEquals(0, operationCount(rollbackFixture.order().id()));
        assertEquals(auditsBeforeFailure, auditCount());
    }

    /** Allows dated confirmations from the persisted release business date and retains the legacy timestamp fallback. */
    @Test
    void historicalReleaseDateControlsConfirmationBoundaryAndLegacyRowsFallBackToOccurredAt() {
        WorkOrderFixture fixture = createWorkOrder("1");
        LocalDate releaseDate = REQUIRED_ON.minusDays(7);
        WorkCenter center = createWorkCenter("AS-OF-CONFIRM", "Historical confirmation center");
        createRouting("AS-OF-CONFIRM", fixture, "A", releaseDate, null,
                new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE),
                new RoutingOperation(20, center.id(), BigDecimal.ZERO, BigDecimal.ONE));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("AS-OF-RATE-" + suffix, center.id(),
                releaseDate, new BigDecimal("48.0000"), new BigDecimal("25.0000")));
        testClock.setInstant(NOW.plusSeconds(86_400));
        WorkOrder released = productionLoader.releaseAsOf(ADMIN, ENTITY_ID, fixture.order().id(),
                "Historical confirmation release", releaseDate);
        long movementId = 950_000L + suffix;
        issueEvidence.put(movementId, snapshot(fixture, movementId, "MFGI-ASOFISSUE-1", releaseDate,
                "ISSUE", "POSTED", List.of(issueLine(fixture, 1, movementId, 95_000 + suffix,
                        "ASOF-LOT", "1", "1.00", "1.00"))));
        production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(),
                runRequest("ASOFISSUE", releaseDate, new ComponentIssueSelection(1, movementId, 1)));

        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID,
                fixture.order().id(), confirmationRequest("ASOF-BEFORE", 10, BigDecimal.ONE,
                        releaseDate.minusDays(1))));
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID,
                fixture.order().id(), confirmationRequest("ASOF-FUTURE", 10, BigDecimal.ONE,
                        REQUIRED_ON.plusDays(2))));
        OperationConfirmation onRelease = production.confirmOperation(ADMIN, ENTITY_ID, fixture.order().id(),
                confirmationRequest("ASOF-ON", 10, BigDecimal.ONE, releaseDate));
        OperationConfirmation afterRelease = production.confirmOperation(ADMIN, ENTITY_ID, fixture.order().id(),
                confirmationRequest("ASOF-AFTER", 20, BigDecimal.ONE, releaseDate.plusDays(1)));
        assertEquals(releaseDate, onRelease.confirmedOn());
        assertEquals(releaseDate.plusDays(1), afterRelease.confirmedOn());
        assertEquals(NOW.plusSeconds(86_400), onRelease.confirmedAt());
        assertEquals(releaseDate, released.history().getLast().releaseBusinessDate());

        testClock.setInstant(NOW);
        ConfirmationFixture legacy = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long legacyWorkOrderId = legacy.workOrder().order().id();
        jdbc.update("UPDATE manufacturing_work_order_event SET release_business_date = NULL"
                + " WHERE entity_id = ? AND work_order_id = ? AND to_state = 'RELEASED'", ENTITY_ID, legacyWorkOrderId);
        assertNull(workOrders.workOrder(ADMIN, ENTITY_ID, legacyWorkOrderId).history().get(1).releaseBusinessDate());
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID,
                legacyWorkOrderId, confirmationRequest("LEGACY-BEFORE", 10, BigDecimal.ONE,
                        REQUIRED_ON.minusDays(1))));
        assertEquals(REQUIRED_ON, production.confirmOperation(ADMIN, ENTITY_ID, legacyWorkOrderId,
                confirmationRequest("LEGACY-ON", 10, BigDecimal.ONE, REQUIRED_ON)).confirmedOn());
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

    /** Persists immutable cost evidence, retries across administrators and proves later rates do not rewrite it. */
    @Test
    void confirmsFrozenOperationWithExactRetryAndRateSnapshot() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmationRequest request = confirmationRequest("CONFIRM-PRIMARY", 10,
                new BigDecimal("90"), REQUIRED_ON);
        long auditsBefore = auditCount();

        OperationConfirmation confirmation = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId, request);

        assertEquals(workOrderId, confirmation.workOrderId());
        assertEquals(fixture.workCenter().id(), confirmation.workCenterId());
        assertEquals(new BigDecimal("90.000"), confirmation.actualMinutes());
        assertEquals(REQUIRED_ON, confirmation.confirmedOn());
        assertEquals("EUR", confirmation.currency());
        assertEquals(new BigDecimal("48.0000"), confirmation.hourlyRateApplied());
        assertEquals(new BigDecimal("25.0000"), confirmation.overheadPercentApplied());
        assertEquals(new BigDecimal("72.00"), confirmation.laborAmount());
        assertEquals(new BigDecimal("18.00"), confirmation.overheadAmount());
        assertEquals(NOW, confirmation.confirmedAt());
        assertEquals(ADMIN.id(), confirmation.confirmedBy());
        assertTrue(confirmation.id() > 0);
        assertTrue(confirmation.laborAllocationId() > 0);
        assertTrue(confirmation.overheadAllocationId() > 0);
        assertNotEquals(confirmation.laborAllocationId(), confirmation.overheadAllocationId());
        assertEquals(auditsBefore + 1, auditCount());

        List<ProductionCostAllocation> allocations = production.costAllocations(VIEWER, ENTITY_ID, workOrderId);
        assertEquals(List.of(CostKind.LABOR, CostKind.OVERHEAD),
                allocations.stream().map(ProductionCostAllocation::kind).toList());
        assertEquals(List.of(confirmation.laborAllocationId(), confirmation.overheadAllocationId()),
                allocations.stream().map(ProductionCostAllocation::allocationId).toList());
        assertEquals(List.of(new BigDecimal("72.00"), new BigDecimal("18.00")),
                allocations.stream().map(ProductionCostAllocation::amount).toList());
        assertTrue(allocations.stream().noneMatch(ProductionCostAllocation::reversed));
        assertTrue(allocations.stream().allMatch(allocation -> allocation.workflowReference().isEmpty()
                && allocation.postedAt().isEmpty()));
        assertEquals(confirmation, production.confirmation(VIEWER, ENTITY_ID, confirmation.id()));

        OperationConfirmationRequest numericRetry = confirmationRequest("CONFIRM-PRIMARY", 10,
                new BigDecimal("90.000"), REQUIRED_ON);
        assertEquals(confirmation,
                production.confirmOperation(secondAdmin, ENTITY_ID, workOrderId, numericRetry));
        assertEquals(auditsBefore + 1, auditCount());
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("CONFIRM-PRIMARY", 10, new BigDecimal("91"), REQUIRED_ON)));
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("CONFIRM-SECOND", 10, new BigDecimal("90"), REQUIRED_ON)));
        assertThrows(SecurityException.class, () -> production.confirmOperation(VIEWER, ENTITY_ID, workOrderId,
                confirmationRequest("CONFIRM-VIEWER", 10, new BigDecimal("90"), REQUIRED_ON)));
        assertEquals(1, confirmationCount(workOrderId));
        assertEquals(2, allocationCount(workOrderId));
        assertEquals(auditsBefore + 1, auditCount());

        long foreignEntityId = platform.createPlatformSample(ADMIN);
        assertThrows(IllegalArgumentException.class,
                () -> production.confirmation(ADMIN, foreignEntityId, confirmation.id()));
        assertThrows(IllegalArgumentException.class,
                () -> production.costAllocations(ADMIN, foreignEntityId, workOrderId));

        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("RATE-LATER-" + suffix,
                fixture.workCenter().id(), REQUIRED_ON.plusDays(1), new BigDecimal("54.0000"),
                new BigDecimal("30.0000")));
        testClock.setInstant(NOW.plusSeconds(86_400));
        OperationConfirmation changedRate = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("CONFIRM-RATE-CHANGE", 20, new BigDecimal("90"), REQUIRED_ON.plusDays(1)));
        assertEquals(new BigDecimal("81.00"), changedRate.laborAmount());
        assertEquals(new BigDecimal("24.30"), changedRate.overheadAmount());
        assertEquals(new BigDecimal("54.0000"), changedRate.hourlyRateApplied());
        assertEquals(confirmation, production.confirmation(VIEWER, ENTITY_ID, confirmation.id()));
        assertEquals(2, confirmationCount(workOrderId));
        assertEquals(4, allocationCount(workOrderId));

        jdbc.execute("SHUTDOWN");
        assertEquals(confirmation, production.confirmation(VIEWER, ENTITY_ID, confirmation.id()));
        assertEquals(changedRate, production.confirmation(VIEWER, ENTITY_ID, changedRate.id()));
        assertEquals(4, production.costAllocations(VIEWER, ENTITY_ID, workOrderId).size());
    }

    /** Retains reversal evidence, retries by key and permits a fresh confirmation with new allocation ids. */
    @Test
    void reversesUnconsumedConfirmationAndAllowsReconfirmation() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmation original = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("REVERSAL-ORIGINAL", 10, new BigDecimal("90"), REQUIRED_ON));
        long auditsBefore = auditCount();
        assertThrows(IllegalArgumentException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                original.id(), "INVALID KEY", "Bad key"));
        assertThrows(IllegalArgumentException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                original.id(), "REVERSAL-LONG-KEY", "x".repeat(201)));
        assertThrows(IllegalArgumentException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                original.id(), "REVERSAL-CONTROL", "Invalid\nreason"));
        assertThrows(IllegalArgumentException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                original.id(), "REVERSAL-BLANK", "\u2003"));
        assertEquals(auditsBefore, auditCount());

        OperationConfirmation reversed = production.reverseConfirmation(ADMIN, ENTITY_ID, original.id(),
                "REVERSAL-PRIMARY", " Incorrect minutes ");

        assertEquals(Optional.of(new OperationReversal("REVERSAL-PRIMARY", "Incorrect minutes", NOW, ADMIN.id())),
                reversed.reversal());
        assertEquals(reversed, production.confirmation(VIEWER, ENTITY_ID, original.id()));
        assertTrue(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .filter(allocation -> allocation.confirmationId() == original.id())
                .allMatch(ProductionCostAllocation::reversed));
        assertEquals(reversed, production.reverseConfirmation(secondAdmin, ENTITY_ID, original.id(),
                "REVERSAL-PRIMARY", "Incorrect minutes"));
        assertThrows(IllegalArgumentException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                original.id(), "REVERSAL-PRIMARY", "Changed reason"));
        assertThrows(SecurityException.class, () -> production.reverseConfirmation(VIEWER, ENTITY_ID,
                original.id(), "REVERSAL-VIEWER", "Not authorized"));
        assertEquals(auditsBefore + 1, auditCount());

        OperationConfirmation replacement = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("REVERSAL-RECONFIRM", 10, new BigDecimal("80"), REQUIRED_ON));
        assertNotEquals(original.id(), replacement.id());
        assertNotEquals(original.laborAllocationId(), replacement.laborAllocationId());
        assertNotEquals(original.overheadAllocationId(), replacement.overheadAllocationId());
        assertTrue(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .filter(allocation -> allocation.confirmationId() == replacement.id())
                .noneMatch(ProductionCostAllocation::reversed));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(original.laborAllocationId()), "REVERSED-COST"));
    }

    /** Marks a partial allocation set, sorts ids, retries idempotently and rejects a conflicting reference atomically. */
    @Test
    void marksPartialAllocationSetsIdempotentlyAndRejectsDifferentReferences() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        for (int sequence : List.of(10, 20, 30)) {
            production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                    confirmationRequest("MARK-OP-" + sequence, sequence, new BigDecimal("30"), REQUIRED_ON));
        }
        List<ProductionCostAllocation> allocations = production.costAllocations(VIEWER, ENTITY_ID, workOrderId);
        List<Long> operationTen = allocations.stream().filter(row -> row.operationSequence() == 10)
                .map(ProductionCostAllocation::allocationId).toList();
        List<Long> operationTwenty = allocations.stream().filter(row -> row.operationSequence() == 20)
                .map(ProductionCostAllocation::allocationId).toList();
        List<Long> operationThirty = allocations.stream().filter(row -> row.operationSequence() == 30)
                .map(ProductionCostAllocation::allocationId).toList();
        List<Long> firstReport = List.of(operationTen.get(1), operationTwenty.get(0), operationTen.get(0));
        List<Long> firstReportSorted = List.of(operationTen.get(0), operationTen.get(1), operationTwenty.get(0));
        long auditsBefore = auditCount();
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(operationTen.get(0)), "  "));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(operationTen.get(0)), "\u2003"));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(operationTen.get(0)), "R".repeat(101)));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(Long.MAX_VALUE), "OUTPUT-ONE"));
        assertEquals(auditsBefore, auditCount());

        List<ProductionCostAllocation> markedFirst = production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                firstReport, "OUTPUT-ONE");
        assertEquals(firstReportSorted, markedFirst.stream().map(ProductionCostAllocation::allocationId).toList());
        assertTrue(markedFirst.stream().allMatch(row -> row.workflowReference().equals(Optional.of("OUTPUT-ONE"))
                && row.postedAt().equals(Optional.of(NOW))));
        assertEquals(markedFirst, production.markAllocationsPosted(secondAdmin, ENTITY_ID, workOrderId,
                List.of(operationTwenty.get(0), operationTen.get(0), operationTen.get(1)), "OUTPUT-ONE"));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(), "OUTPUT-ONE"));
        assertThrows(IllegalArgumentException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                workOrderId, List.of(operationTen.get(0), operationTen.get(0)), "OUTPUT-ONE"));

        production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                List.of(operationThirty.get(0)), "OUTPUT-TWO");
        IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class,
                () -> production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                        List.of(operationThirty.get(0), operationTwenty.get(1)), "OUTPUT-OTHER"));
        assertTrue(conflict.getMessage().contains(operationThirty.get(0).toString()));
        List<ProductionCostAllocation> afterConflict = production.costAllocations(VIEWER, ENTITY_ID, workOrderId);
        assertTrue(afterConflict.stream().filter(row -> row.allocationId() == operationTwenty.get(1))
                .allMatch(row -> row.workflowReference().isEmpty()));

        List<ProductionCostAllocation> markedSecond = production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                List.of(operationTwenty.get(1), operationThirty.get(1)), "OUTPUT-TWO");
        assertEquals(2, markedSecond.size());
        assertEquals(auditsBefore + 3, auditCount());
        assertTrue(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .allMatch(row -> row.workflowReference().isPresent() && row.postedAt().isPresent()));
        assertThrows(SecurityException.class, () -> production.markAllocationsPosted(VIEWER, ENTITY_ID, workOrderId,
                List.of(operationTen.get(0)), "OUTPUT-ONE"));
    }

    /** A single consumed allocation prevents reversal, even when the confirmation's other allocation is unmarked. */
    @Test
    void refusesToReverseConfirmationAfterAnyAllocationIsConsumed() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmation confirmation = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MARKED-REVERSAL", 10, new BigDecimal("90"), REQUIRED_ON));
        long auditsBefore = auditCount();
        production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                List.of(confirmation.laborAllocationId()), "OUTPUT-PARTIAL");
        long auditsAfterMark = auditCount();

        assertThrows(IllegalStateException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                confirmation.id(), "REVERSE-MARKED", "Cannot reverse posted cost"));

        assertTrue(production.confirmation(VIEWER, ENTITY_ID, confirmation.id()).reversal().isEmpty());
        assertFalse(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .anyMatch(ProductionCostAllocation::reversed));
        assertEquals(auditsAfterMark, auditCount());
        assertEquals(auditsBefore + 1, auditsAfterMark);
    }

    /** Requires frozen, confirmed operations and consumed output marks before writing a completion event. */
    @Test
    void completionRequiresRoutedConfirmedAndConsumedOutput() {
        WorkOrderFixture noRoute = createWorkOrder("1");
        production.release(ADMIN, ENTITY_ID, noRoute.order().id(), "Ready without a route");
        long movementId = 950_000L + suffix;
        issueEvidence.put(movementId, snapshot(noRoute, movementId, "MFGI-NOROUTE-1", ISSUE_DATE, "ISSUE", "POSTED",
                List.of(issueLine(noRoute, 1, movementId, 9_500 + suffix, "NO-ROUTE-LOT", "1", "1", "1"))));
        production.recordComponentIssueRun(ADMIN, ENTITY_ID, noRoute.order().id(),
                runRequest("NOROUTE", ISSUE_DATE, new ComponentIssueSelection(1, movementId, 1)));
        WorkOrder beforeNoRouteComplete = workOrders.workOrder(ADMIN, ENTITY_ID, noRoute.order().id());
        long auditsBeforeNoRouteComplete = auditCount();

        assertThrows(IllegalStateException.class,
                () -> production.complete(ADMIN, ENTITY_ID, noRoute.order().id()));

        assertEquals(WorkOrderState.IN_PROGRESS,
                workOrders.workOrder(ADMIN, ENTITY_ID, noRoute.order().id()).state());
        assertEquals(beforeNoRouteComplete.history(), workOrders.workOrder(ADMIN, ENTITY_ID, noRoute.order().id())
                .history());
        assertEquals(auditsBeforeNoRouteComplete, auditCount());

        ConfirmationFixture routed = createConfirmableWorkOrder(BigDecimal.ZERO, BigDecimal.ZERO, true);
        long routedWorkOrderId = routed.workOrder().order().id();
        List<OperationConfirmation> confirmations = new ArrayList<>();
        for (int sequence : List.of(10, 20, 30)) {
            confirmations.add(production.confirmOperation(ADMIN, ENTITY_ID, routedWorkOrderId,
                    confirmationRequest("ZERO-GATE-" + sequence, sequence, BigDecimal.ZERO, REQUIRED_ON)));
        }
        WorkOrder beforeNoOutputComplete = workOrders.workOrder(ADMIN, ENTITY_ID, routedWorkOrderId);
        long auditsBeforeNoOutputComplete = auditCount();

        assertThrows(IllegalStateException.class, () -> production.complete(ADMIN, ENTITY_ID, routedWorkOrderId));

        assertEquals(beforeNoOutputComplete, workOrders.workOrder(ADMIN, ENTITY_ID, routedWorkOrderId));
        assertEquals(auditsBeforeNoOutputComplete, auditCount());
        List<Long> allocationIds = production.costAllocations(VIEWER, ENTITY_ID, routedWorkOrderId).stream()
                .map(ProductionCostAllocation::allocationId).toList();
        production.markAllocationsPosted(ADMIN, ENTITY_ID, routedWorkOrderId,
                List.of(allocationIds.getFirst()), "ZERO-OUTPUT");
        WorkOrder noRouteAfterOtherOrderOutput = workOrders.workOrder(ADMIN, ENTITY_ID, noRoute.order().id());
        long auditsBeforeNoRouteRetry = auditCount();
        assertThrows(IllegalStateException.class, () -> production.complete(ADMIN, ENTITY_ID, noRoute.order().id()));
        assertEquals(noRouteAfterOtherOrderOutput, workOrders.workOrder(ADMIN, ENTITY_ID, noRoute.order().id()));
        assertEquals(auditsBeforeNoRouteRetry, auditCount());
        assertThrows(IllegalStateException.class, () -> production.complete(ADMIN, ENTITY_ID, routedWorkOrderId));
        assertEquals(beforeNoOutputComplete, workOrders.workOrder(ADMIN, ENTITY_ID, routedWorkOrderId));

        production.markAllocationsPosted(ADMIN, ENTITY_ID, routedWorkOrderId,
                allocationIds.subList(1, allocationIds.size()), "ZERO-OUTPUT");
        long auditsBeforeCompletion = auditCount();
        WorkOrder completed = production.complete(ADMIN, ENTITY_ID, routedWorkOrderId);

        assertEquals(WorkOrderState.COMPLETED, completed.state());
        assertEquals(4, completed.history().size());
        assertEquals(WorkOrderState.IN_PROGRESS, completed.history().getLast().fromState());
        assertEquals(WorkOrderState.COMPLETED, completed.history().getLast().toState());
        assertEquals(NOW, completed.history().getLast().occurredAt());
        assertEquals(auditsBeforeCompletion + 1, auditCount());
        assertTrue(workOrders.searchWorkOrders(VIEWER, ENTITY_ID, completed.reference(), "COMPLETED", 0, 10)
                .entries().contains(completed));
        assertThrows(IllegalStateException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                confirmations.getFirst().id(), "REVERSE-COMPLETED", "Order already completed"));
    }

    /** Confirms Workflow's entity-then-order lock and standalone reversals' order-only lock contract. */
    @Test
    void respectsCallerOwnedEntityLockForWorkflowAndStandaloneReversal() throws Exception {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmation workflowConfirmation = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("LOCK-WORKFLOW", 10, new BigDecimal("90"), REQUIRED_ON));
        OperationConfirmation standaloneConfirmation = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("LOCK-STANDALONE", 20, new BigDecimal("90"), REQUIRED_ON));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, ENTITY_ID);
            production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId,
                    List.of(workflowConfirmation.laborAllocationId(), workflowConfirmation.overheadAllocationId()),
                    "LOCK-OUTPUT");
        });

        CountDownLatch entityLocked = new CountDownLatch(1);
        CountDownLatch reversalFinished = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> entityLockHolder = executor.submit(() -> transaction.executeWithoutResult(status -> {
                jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, ENTITY_ID);
                entityLocked.countDown();
                try {
                    if (!reversalFinished.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Standalone reversal attempted to acquire the entity lock");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Entity-lock test was interrupted", exception);
                }
            }));
            Future<OperationConfirmation> reversal = executor.submit(() -> {
                if (!entityLocked.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Workflow-style entity lock was not acquired");
                }
                try {
                    return production.reverseConfirmation(ADMIN, ENTITY_ID, standaloneConfirmation.id(),
                            "LOCK-REVERSAL", "Standalone correction");
                } finally {
                    reversalFinished.countDown();
                }
            });
            assertTrue(entityLocked.await(10, TimeUnit.SECONDS));
            assertTrue(reversal.get(10, TimeUnit.SECONDS).reversal().isPresent());
            entityLockHolder.get(10, TimeUnit.SECONDS);
        } finally {
            reversalFinished.countDown();
            executor.shutdownNow();
        }
    }

    /** Rolls back each transactional command together with its audit event. */
    @Test
    void rollsBackReversalMarkAndCompletionWhenAuditFails() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmation first = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("ROLLBACK-REVERSE", 10, new BigDecimal("90"), REQUIRED_ON));
        long auditsBefore = auditCount();

        auditFailure.failReversalAudit = true;
        try {
            assertThrows(IllegalStateException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                    first.id(), "ROLLBACK-REVERSE-KEY", "Audit must roll back reversal"));
        } finally {
            auditFailure.failReversalAudit = false;
        }
        assertTrue(production.confirmation(VIEWER, ENTITY_ID, first.id()).reversal().isEmpty());
        assertTrue(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .noneMatch(ProductionCostAllocation::reversed));
        assertEquals(auditsBefore, auditCount());

        List<OperationConfirmation> confirmations = new ArrayList<>(List.of(first));
        for (int sequence : List.of(20, 30)) {
            confirmations.add(production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                    confirmationRequest("ROLLBACK-COMPLETE-" + sequence, sequence, new BigDecimal("30"),
                            REQUIRED_ON)));
        }
        List<Long> allocationIds = production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .map(ProductionCostAllocation::allocationId).toList();
        auditFailure.failMarkAudit = true;
        try {
            assertThrows(IllegalStateException.class, () -> production.markAllocationsPosted(ADMIN, ENTITY_ID,
                    workOrderId, allocationIds, "ROLLBACK-OUTPUT"));
        } finally {
            auditFailure.failMarkAudit = false;
        }
        assertTrue(production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .allMatch(row -> row.workflowReference().isEmpty() && row.postedAt().isEmpty()));
        assertEquals(auditsBefore + 2, auditCount());

        production.markAllocationsPosted(ADMIN, ENTITY_ID, workOrderId, allocationIds, "ROLLBACK-OUTPUT");
        WorkOrder beforeCompletion = workOrders.workOrder(ADMIN, ENTITY_ID, workOrderId);
        long auditsBeforeCompletion = auditCount();
        auditFailure.failCompletionAudit = true;
        try {
            assertThrows(IllegalStateException.class, () -> production.complete(ADMIN, ENTITY_ID, workOrderId));
        } finally {
            auditFailure.failCompletionAudit = false;
        }
        assertEquals(beforeCompletion, workOrders.workOrder(ADMIN, ENTITY_ID, workOrderId));
        assertEquals(auditsBeforeCompletion, auditCount());
        assertEquals(WorkOrderState.COMPLETED, production.complete(ADMIN, ENTITY_ID, workOrderId).state());
    }

    /** Exercises the contract's ordinary, 7/10.5-minute, half-up tie and zero-minute examples. */
    @Test
    void appliesHalfUpRoundingAndPersistsZeroAllocations() {
        ConfirmationFixture standard = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long standardWorkOrderId = standard.workOrder().order().id();
        OperationConfirmation sevenMinutes = production.confirmOperation(ADMIN, ENTITY_ID, standardWorkOrderId,
                confirmationRequest("ROUND-SEVEN", 10, new BigDecimal("7"), REQUIRED_ON));
        assertEquals(new BigDecimal("5.60"), sevenMinutes.laborAmount());
        assertEquals(new BigDecimal("1.40"), sevenMinutes.overheadAmount());
        OperationConfirmation tenPointFiveMinutes = production.confirmOperation(ADMIN, ENTITY_ID, standardWorkOrderId,
                confirmationRequest("ROUND-TEN-POINT-FIVE", 20, new BigDecimal("10.5"), REQUIRED_ON));
        assertEquals(new BigDecimal("8.40"), tenPointFiveMinutes.laborAmount());
        assertEquals(new BigDecimal("2.10"), tenPointFiveMinutes.overheadAmount());
        ConfirmationFixture precision = createConfirmableWorkOrder(new BigDecimal("47.9999"),
                new BigDecimal("25.0000"), true);
        long precisionWorkOrderId = precision.workOrder().order().id();
        OperationConfirmation precisionBoundary = production.confirmOperation(ADMIN, ENTITY_ID, precisionWorkOrderId,
                confirmationRequest("ROUND-PRECISION-BOUNDARY", 30, new BigDecimal("7"), REQUIRED_ON));
        assertEquals(new BigDecimal("5.60"), precisionBoundary.laborAmount());
        assertEquals(new BigDecimal("1.40"), precisionBoundary.overheadAmount());

        ConfirmationFixture ties = createConfirmableWorkOrder(new BigDecimal("50.0000"),
                new BigDecimal("25.0000"), true);
        long tieWorkOrderId = ties.workOrder().order().id();
        OperationConfirmation halfUp = production.confirmOperation(ADMIN, ENTITY_ID, tieWorkOrderId,
                confirmationRequest("ROUND-HALF-UP", 10, BigDecimal.ONE, REQUIRED_ON));
        assertEquals(new BigDecimal("0.83"), halfUp.laborAmount());
        assertEquals(new BigDecimal("0.21"), halfUp.overheadAmount());
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("RATE-HALF-UP-TIE-" + suffix,
                ties.workCenter().id(), REQUIRED_ON.plusDays(1), new BigDecimal("1.5000"),
                new BigDecimal("50.0000")));
        testClock.setInstant(NOW.plusSeconds(86_400));
        OperationConfirmation laborTie = production.confirmOperation(ADMIN, ENTITY_ID, tieWorkOrderId,
                confirmationRequest("ROUND-LABOR-TIE", 20, BigDecimal.ONE, REQUIRED_ON.plusDays(1)));
        assertEquals(new BigDecimal("0.03"), laborTie.laborAmount());
        assertEquals(new BigDecimal("0.02"), laborTie.overheadAmount());
        OperationConfirmation zeroMinutes = production.confirmOperation(ADMIN, ENTITY_ID, tieWorkOrderId,
                confirmationRequest("ZERO-MINUTES", 30, BigDecimal.ZERO, REQUIRED_ON.plusDays(1)));
        assertEquals(new BigDecimal("0.00"), zeroMinutes.laborAmount());
        assertEquals(new BigDecimal("0.00"), zeroMinutes.overheadAmount());
        assertEquals(6, allocationCount(tieWorkOrderId));

        ConfirmationFixture zeroRate = createConfirmableWorkOrder(BigDecimal.ZERO, new BigDecimal("1000.0000"), true);
        long zeroRateWorkOrderId = zeroRate.workOrder().order().id();
        OperationConfirmation maximumMinutes = production.confirmOperation(ADMIN, ENTITY_ID, zeroRateWorkOrderId,
                confirmationRequest("MAXIMUM-MINUTES", 10, new BigDecimal("1000000"),
                        REQUIRED_ON.plusDays(1)));
        assertEquals(new BigDecimal("1000000.000"), maximumMinutes.actualMinutes());
        assertEquals(new BigDecimal("0.00"), maximumMinutes.laborAmount());
        assertEquals(new BigDecimal("0.00"), maximumMinutes.overheadAmount());
        assertEquals(2, allocationCount(zeroRateWorkOrderId));
    }

    /** Rejects invalid dates, unknown frozen steps, invalid minutes and absent effective rates without writes. */
    @Test
    void rejectsInvalidDatesUnknownOperationsAndMissingRates() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(null, null, false);
        long workOrderId = fixture.workOrder().order().id();
        long auditsBefore = auditCount();
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("DATE-BEFORE-RELEASE", 10, BigDecimal.ONE, REQUIRED_ON.minusDays(1))));
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("DATE-IN-FUTURE", 10, BigDecimal.ONE, REQUIRED_ON.plusDays(1))));
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("UNKNOWN-OPERATION", 99, BigDecimal.ONE, REQUIRED_ON)));
        assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("NO-EFFECTIVE-RATE", 10, BigDecimal.ONE, REQUIRED_ON)));
        assertThrows(IllegalArgumentException.class, () -> new OperationConfirmationRequest("TOO-PRECISE", 10,
                new BigDecimal("1.2345"), REQUIRED_ON));
        assertThrows(IllegalArgumentException.class, () -> new OperationConfirmationRequest("TOO-LARGE", 10,
                new BigDecimal("1000000.001"), REQUIRED_ON));
        assertEquals(0, confirmationCount(workOrderId));
        assertEquals(0, allocationCount(workOrderId));
        assertEquals(auditsBefore, auditCount());
    }

    /** Rolls back the header and first allocation when the second allocation insert or audit fails. */
    @Test
    void rollsBackConfirmationAndAllocationsWhenLaterWritesFail() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        long auditsBefore = auditCount();
        jdbc.execute("ALTER TABLE manufacturing_operation_cost_allocation"
                + " ADD CONSTRAINT ck_test_reject_overhead CHECK (kind <> 'OVERHEAD')");
        try {
            assertThrows(IllegalArgumentException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID,
                    workOrderId, confirmationRequest("ROLLBACK-ALLOCATION", 10, new BigDecimal("90"), REQUIRED_ON)));
        } finally {
            jdbc.execute("ALTER TABLE manufacturing_operation_cost_allocation"
                    + " DROP CONSTRAINT ck_test_reject_overhead");
        }
        assertEquals(0, confirmationCount(workOrderId));
        assertEquals(0, allocationCount(workOrderId));
        assertEquals(auditsBefore, auditCount());

        auditFailure.failConfirmationAudit = true;
        try {
            assertThrows(IllegalStateException.class, () -> production.confirmOperation(ADMIN, ENTITY_ID,
                    workOrderId, confirmationRequest("ROLLBACK-AUDIT", 10, new BigDecimal("90"), REQUIRED_ON)));
        } finally {
            auditFailure.failConfirmationAudit = false;
        }
        assertEquals(0, confirmationCount(workOrderId));
        assertEquals(0, allocationCount(workOrderId));
        assertEquals(auditsBefore, auditCount());
    }

    /** Serializes same-key retries and rejects concurrent different keys for one frozen operation. */
    @Test
    void serializesConcurrentOperationConfirmations() throws Exception {
        ConfirmationFixture retryFixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long retryWorkOrderId = retryFixture.workOrder().order().id();
        OperationConfirmationRequest retryRequest = confirmationRequest("CONCURRENT-SAME", 10,
                new BigDecimal("90"), REQUIRED_ON);
        long retryAuditsBefore = auditCount();
        CountDownLatch retryReady = new CountDownLatch(2);
        CountDownLatch retryStart = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<OperationConfirmation> first = executor.submit(() -> confirmWhenReleased(retryReady, retryStart,
                    retryFixture, retryRequest, ADMIN));
            Future<OperationConfirmation> second = executor.submit(() -> confirmWhenReleased(retryReady, retryStart,
                    retryFixture, retryRequest, secondAdmin));
            assertTrue(retryReady.await(10, TimeUnit.SECONDS));
            retryStart.countDown();
            OperationConfirmation firstResult = first.get(30, TimeUnit.SECONDS);
            OperationConfirmation secondResult = second.get(30, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(1, confirmationCount(retryWorkOrderId));
            assertEquals(2, allocationCount(retryWorkOrderId));
            assertEquals(retryAuditsBefore + 1, auditCount());

            ConfirmationFixture conflictFixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                    new BigDecimal("25.0000"), true);
            long conflictWorkOrderId = conflictFixture.workOrder().order().id();
            long conflictAuditsBefore = auditCount();
            CountDownLatch conflictReady = new CountDownLatch(2);
            CountDownLatch conflictStart = new CountDownLatch(1);
            Future<Boolean> conflictingFirst = executor.submit(() -> tryConfirmWhenReleased(conflictReady,
                    conflictStart, conflictFixture, confirmationRequest("CONCURRENT-A", 10,
                            new BigDecimal("30"), REQUIRED_ON)));
            Future<Boolean> conflictingSecond = executor.submit(() -> tryConfirmWhenReleased(conflictReady,
                    conflictStart, conflictFixture, confirmationRequest("CONCURRENT-B", 10,
                            new BigDecimal("60"), REQUIRED_ON)));
            assertTrue(conflictReady.await(10, TimeUnit.SECONDS));
            conflictStart.countDown();
            assertNotEquals(conflictingFirst.get(30, TimeUnit.SECONDS), conflictingSecond.get(30, TimeUnit.SECONDS));
            assertEquals(1, confirmationCount(conflictWorkOrderId));
            assertEquals(2, allocationCount(conflictWorkOrderId));
            assertEquals(conflictAuditsBefore + 1, auditCount());
        } finally {
            retryStart.countDown();
            executor.shutdownNow();
        }
    }

    /** Retains actual reversals and proves H2 marker uniqueness and re-confirmation survive file reload. */
    @Test
    void permitsReconfirmationAfterRetainedActiveMarkerRowsAcrossReload() {
        ConfirmationFixture fixture = createConfirmableWorkOrder(new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        OperationConfirmation first = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MARKER-FIRST", 10, new BigDecimal("90"), REQUIRED_ON));
        first = production.reverseConfirmation(ADMIN, ENTITY_ID, first.id(), "MARKER-REVERSE-FIRST",
                "Marker test reversal");
        OperationConfirmation second = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MARKER-SECOND", 10, new BigDecimal("60"), REQUIRED_ON));
        second = production.reverseConfirmation(ADMIN, ENTITY_ID, second.id(), "MARKER-REVERSE-SECOND",
                "Marker test reversal");
        OperationConfirmation third = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MARKER-THIRD", 10, new BigDecimal("30"), REQUIRED_ON));

        assertNotEquals(first.id(), second.id());
        assertNotEquals(second.id(), third.id());
        assertNotEquals(first.laborAllocationId(), second.laborAllocationId());
        assertNotEquals(second.overheadAllocationId(), third.overheadAllocationId());
        assertEquals(3, confirmationCount(workOrderId));
        assertEquals(6, allocationCount(workOrderId));
        jdbc.execute("SHUTDOWN");
        List<ProductionCostAllocation> allocations = production.costAllocations(VIEWER, ENTITY_ID, workOrderId);
        assertEquals(6, allocations.size());
        assertTrue(allocations.subList(0, 4).stream().allMatch(ProductionCostAllocation::reversed));
        assertTrue(allocations.subList(4, 6).stream().noneMatch(ProductionCostAllocation::reversed));
        assertEquals(first, production.confirmation(VIEWER, ENTITY_ID, first.id()));
        assertEquals(second, production.confirmation(VIEWER, ENTITY_ID, second.id()));
        assertEquals(third, production.confirmation(VIEWER, ENTITY_ID, third.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO"
                        + " manufacturing_operation_confirmation (entity_id, work_order_id, operation_sequence,"
                        + " work_center_id, request_key, request_fingerprint, actual_minutes, confirmed_on, currency,"
                        + " hourly_rate_applied, overhead_percent_applied, confirmed_at, confirmed_by, active_marker)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)",
                ENTITY_ID, workOrderId, 10, fixture.workCenter().id(), "MARKER-DUPLICATE", "0".repeat(64),
                BigDecimal.ONE, java.sql.Date.valueOf(REQUIRED_ON), "EUR", new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), NOW.toString(), ADMIN.id()));
        assertEquals(3, confirmationCount(workOrderId));
    }

    /** Matches the accepted two-run work-order cost example without adding Workflow output behavior. */
    @Test
    void confirmsMultipleFrozenOperationsAcrossPartialIssueRuns() {
        ConfirmationFixture fixture = createConfirmableWorkOrder("100", "60", new BigDecimal("48.0000"),
                new BigDecimal("25.0000"), true);
        long workOrderId = fixture.workOrder().order().id();
        long movementId = 900_001L + suffix * 100L + nextOrder;
        String runKey = "CSECOND" + nextOrder;
        issueEvidence.put(movementId, snapshot(fixture.workOrder(), movementId, "MFGI-" + runKey + "-1", ISSUE_DATE,
                "ISSUE", "POSTED", List.of(issueLine(fixture.workOrder(), 1, movementId, 9_100 + nextOrder,
                        "CONFIRM-LOT-2", "40", "1.00", "40.00"))));
        ProductionRun secondRun = production.recordComponentIssueRun(ADMIN, ENTITY_ID, workOrderId,
                runRequest(runKey, ISSUE_DATE, new ComponentIssueSelection(1, movementId, 1)));
        assertEquals(2, secondRun.sequenceNumber());

        OperationConfirmation operationTen = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MULTI-RUN-OP-10", 10, new BigDecimal("90"), REQUIRED_ON));
        OperationConfirmation operationTwenty = production.confirmOperation(ADMIN, ENTITY_ID, workOrderId,
                confirmationRequest("MULTI-RUN-OP-20", 20, new BigDecimal("30"), REQUIRED_ON));
        assertEquals(new BigDecimal("72.00"), operationTen.laborAmount());
        assertEquals(new BigDecimal("18.00"), operationTen.overheadAmount());
        assertEquals(new BigDecimal("24.00"), operationTwenty.laborAmount());
        assertEquals(new BigDecimal("6.00"), operationTwenty.overheadAmount());
        assertEquals(workOrderId, operationTen.workOrderId());
        assertEquals(workOrderId, operationTwenty.workOrderId());
        assertEquals(4, production.costAllocations(VIEWER, ENTITY_ID, workOrderId).size());
        assertEquals(new BigDecimal("120.00"), production.costAllocations(VIEWER, ENTITY_ID, workOrderId).stream()
                .map(ProductionCostAllocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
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
        WorkOrderProductionService missingPort = new JdbcWorkOrderProductionService(jdbc, platform, catalog,
                workOrders, rates, missingProvider, Clock.fixed(NOW, ZoneOffset.UTC));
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

    /** Persists exact report evidence, accepts canonical retries, and scopes reads and writes by persona/entity. */
    @Test
    void recordsOutputReportAndRetriesCanonicalRequest() {
        ReportFixture fixture = createReportFixture("2", "2");
        OutputReportRequest request = new OutputReportRequest("OUTPUT-ONE", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(fixture.confirmation()));
        long auditsBefore = auditCount();

        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                request);

        assertEquals(1, report.sequenceNumber());
        assertEquals("OUTPUT-ONE", report.requestKey());
        assertTrue(report.requestFingerprint().matches("[0-9a-f]{64}"));
        assertEquals(production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                request), report.requestFingerprint());
        assertEquals(1, report.lines().size());
        assertEquals(fixture.workOrder().order().skuId(), report.lines().getFirst().skuId());
        assertEquals(OutputValueAvailability.UNAVAILABLE, report.lines().getFirst().valueAvailability());
        assertTrue(report.lines().getFirst().acceptedValue().isEmpty());
        assertEquals(TrackingPolicy.BULK,
                report.lines().getFirst().trackingEvidence().orElseThrow().policy());
        assertEquals(List.of(inputAllocation(fixture.run(), "1").productionRunId()),
                report.lines().getFirst().inputAllocations().stream()
                        .map(allocation -> allocation.productionRunId()).toList());
        assertEquals(allocationIds(fixture.confirmation()), report.operationAllocationIds());
        List<Long> operationIds = allocationIds(fixture.confirmation());
        OutputReportRequest canonicalRetry = new OutputReportRequest("OUTPUT-ONE", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1.00", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1.000")), List.of())),
                List.of(operationIds.get(1), operationIds.getFirst()));
        assertEquals(report, production.recordOutputReport(secondAdmin, ENTITY_ID, fixture.workOrder().order().id(),
                canonicalRetry));
        assertEquals(1, count("manufacturing_output_report"));
        assertEquals(1, count("manufacturing_output_report_line"));
        assertEquals(1, count("manufacturing_output_report_input_allocation"));
        assertEquals(2, count("manufacturing_output_report_operation_allocation"));
        assertEquals(auditsBefore + 1, auditCount());

        OutputReportRequest changed = new OutputReportRequest("OUTPUT-ONE", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1.1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(fixture.confirmation()));
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), changed));
        assertThrows(SecurityException.class, () -> production.recordOutputReport(VIEWER, ENTITY_ID,
                fixture.workOrder().order().id(), request));
        assertEquals(report, production.outputReport(VIEWER, ENTITY_ID, report.id()));
        assertThrows(IllegalArgumentException.class, () -> production.outputReport(ADMIN, 9999, report.id()));
    }

    /** Stores the public v2 digest for typed accepted-output evidence and rejects a changed retry under its key. */
    @Test
    void recordsTypedOutputRequestWithV2FingerprintAndRejectsChangedEvidenceRetry() {
        ReportFixture fixture = createReportFixture("2", "2");
        List<Long> operationIds = allocationIds(fixture.confirmation());
        OutputReportLineRequest line = fingerprintLine(fixture.workOrder().order().skuId(),
                fixture.workOrder().order().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(inputAllocation(fixture.run(), "1")), List.of(), List.of(costShare(operationIds.getFirst(), "40.00"),
                        costShare(operationIds.getLast(), "10.00")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-TYPED-" + suffix, ISSUE_DATE, List.of(line),
                operationIds, List.of(costShare(operationIds.getFirst(), "8.00"),
                        costShare(operationIds.getLast(), "2.00")));
        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request);
        long auditsAfterCreate = auditCount();
        OutputReportLineRequest changedLine = fingerprintLine(fixture.workOrder().order().skuId(),
                fixture.workOrder().order().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(inputAllocation(fixture.run(), "1")), List.of(), List.of(costShare(operationIds.getFirst(), "39.99"),
                        costShare(operationIds.getLast(), "10.00")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest changed = fingerprintRequest(request.requestKey(), ISSUE_DATE, List.of(changedLine),
                operationIds, List.of(costShare(operationIds.getFirst(), "8.01"),
                        costShare(operationIds.getLast(), "2.00")));

        assertEquals(production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                request), report.requestFingerprint());
        assertEquals(report, production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request));
        assertEquals(auditsAfterCreate, auditCount());
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), changed));
        assertEquals(1, count("manufacturing_output_report"));
        assertEquals(auditsAfterCreate, auditCount());
    }

    /** Persists Inventory's allocated source cents and explicit operation shares as one immutable output value. */
    @Test
    void recordsVerifiedMaterialCostAndOperationShares() throws NoSuchAlgorithmException {
        ReportFixture fixture = createReportFixture("2", "2");
        List<Long> operationIds = allocationIds(fixture.confirmation());
        OutputReportInputAllocationRequest input = inputAllocation(fixture.run(), "1");
        OutputReportLineRequest line = fingerprintLine(fixture.workOrder().order().skuId(),
                fixture.workOrder().order().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(input), List.of(), List.of(costShare(operationIds.getFirst(), "40.00"),
                        costShare(operationIds.getLast(), "10.00")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-VERIFIED-" + suffix, ISSUE_DATE, List.of(line),
                operationIds, List.of(costShare(operationIds.getFirst(), "8.00"),
                        costShare(operationIds.getLast(), "2.00")));
        String parentFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request);
        String allocationHash = materialDispositionHash(parentFingerprint, 1, OutputDisposition.GOOD, input);
        long workflowEventId = 70_000L + suffix;
        long issueMovementId = input.movementId();
        int issueLineNumber = input.movementLineNumber();
        BigDecimal allocatedQuantity = input.quantity();
        issueEvidence.putDisposition(new ProductionWipDispositionSnapshot(ENTITY_ID, issueMovementId,
                issueLineNumber, workflowEventId, 1, ProductionWipDispositionKind.PRODUCTION, allocatedQuantity,
                new BigDecimal("11.55"), ProductionWipDispositionOutcome.ALLOCATED, null, allocationHash));
        OutputMaterialDispositionEvidenceRef reference = new OutputMaterialDispositionEvidenceRef(1,
                workflowEventId, issueMovementId, issueLineNumber, allocatedQuantity, allocationHash);

        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                request, parentFingerprint, List.of(reference));

        assertEquals(OutputValueAvailability.AVAILABLE, report.lines().getFirst().valueAvailability());
        assertEquals(platform.legalEntity(ADMIN, ENTITY_ID).currency(),
                report.lines().getFirst().acceptedValue().orElseThrow().functionalCurrency());
        assertEquals(new BigDecimal("61.55"), report.lines().getFirst().acceptedValue().orElseThrow().amount());
        assertEquals(1, report.lines().getFirst().materialDispositionEvidence().getFirst()
                .inventorySequence().orElseThrow());
        assertEquals(new BigDecimal("11.55"), report.lines().getFirst().materialDispositionEvidence().getFirst()
                .allocatedSourceCost().orElseThrow());
        assertEquals(2, report.lines().getFirst().operationCostShares().size());
        assertEquals(new BigDecimal("10.00"), report.residualWipOperationCostShares().stream()
                .map(share -> share.amount()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(report, production.outputReport(VIEWER, ENTITY_ID, report.id()));
        assertEquals(report, production.recordOutputReport(secondAdmin, ENTITY_ID,
                fixture.workOrder().order().id(), request, parentFingerprint, List.of(reference)));
        assertEquals(1, count("manufacturing_output_report_material_evidence"));
    }

    /** Keeps a missing Inventory amount unavailable while preserving the original Workflow source reference. */
    @Test
    void persistsUnavailableValueWhenInventoryAllocationCostIsMissing() throws NoSuchAlgorithmException {
        ReportFixture fixture = createReportFixture("2", "2");
        List<Long> operationIds = allocationIds(fixture.confirmation());
        OutputReportInputAllocationRequest input = inputAllocation(fixture.run(), "1");
        OutputReportLineRequest line = fingerprintLine(fixture.workOrder().order().skuId(),
                fixture.workOrder().order().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(input), List.of(), List.of(costShare(operationIds.getFirst(), "40.00"),
                        costShare(operationIds.getLast(), "10.00")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-MISSING-COST-" + suffix, ISSUE_DATE, List.of(line),
                operationIds, List.of(costShare(operationIds.getFirst(), "8.00"),
                        costShare(operationIds.getLast(), "2.00")));
        String parentFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request);
        String allocationHash = materialDispositionHash(parentFingerprint, 1, OutputDisposition.GOOD, input);
        long workflowEventId = 71_000L + suffix;
        OutputMaterialDispositionEvidenceRef reference = new OutputMaterialDispositionEvidenceRef(1,
                workflowEventId, input.movementId(), input.movementLineNumber(), input.quantity(), allocationHash);

        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                request, parentFingerprint, List.of(reference));

        assertEquals(OutputValueAvailability.UNAVAILABLE, report.lines().getFirst().valueAvailability());
        assertTrue(report.lines().getFirst().acceptedValue().isEmpty());
        assertEquals(workflowEventId,
                report.lines().getFirst().materialDispositionEvidence().getFirst().workflowEventId());
        assertTrue(report.lines().getFirst().materialDispositionEvidence().getFirst().inventorySequence().isEmpty());
        assertTrue(report.lines().getFirst().materialDispositionEvidence().getFirst().allocatedSourceCost().isEmpty());
        assertEquals(report, production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request, parentFingerprint, List.of(reference)));
        assertEquals(1, count("manufacturing_output_report_material_evidence"));
    }

    /** Rejects cost shares that omit an operation allocation rather than inventing a driver or residual value. */
    @Test
    void rejectsOperationCostSharesThatDoNotConserveAllReferencedAllocations() {
        ReportFixture fixture = createReportFixture("2", "2");
        List<Long> operationIds = allocationIds(fixture.confirmation());
        OutputReportLineRequest line = fingerprintLine(fixture.workOrder().order().skuId(),
                fixture.workOrder().order().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(inputAllocation(fixture.run(), "1")), List.of(),
                List.of(costShare(operationIds.getFirst(), "48.00")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-UNBALANCED-" + suffix, ISSUE_DATE, List.of(line),
                operationIds, List.of());

        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request));
        assertEquals(0, count("manufacturing_output_report"));
        assertEquals(0, count("manufacturing_output_report_operation_allocation"));
    }

    /** Keeps a fully evidenced zero as AVAILABLE instead of conflating it with missing source value. */
    @Test
    void persistsExplicitZeroAcceptedValue() {
        ConfirmationFixture fixture = createConfirmableWorkOrder("2", "1", BigDecimal.ZERO, BigDecimal.ZERO, true);
        OperationConfirmation confirmation = confirmReportOperation(fixture.workOrder(), 10);
        List<Long> operationIds = allocationIds(confirmation);
        List<OutputOperationCostShareRequest> zeroShares = List.of(costShare(operationIds.getFirst(), "0.00"),
                costShare(operationIds.getLast(), "0.00"));
        OutputReportLineRequest goodLine = fingerprintLine(fixture.workOrder().order().skuId(), "EA", BigDecimal.ONE,
                OutputDisposition.GOOD, List.of(), List.of(), zeroShares, OutputTrackingIdentityRequest.empty());
        OutputReportLineRequest scrapLine = fingerprintLine(fixture.workOrder().order().skuId(), "EA", BigDecimal.ONE,
                OutputDisposition.SCRAP, List.of(), List.of(), zeroShares, OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-ZERO-" + suffix, ISSUE_DATE,
                List.of(goodLine, scrapLine), operationIds, List.of());

        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request);

        assertEquals(OutputValueAvailability.AVAILABLE, report.lines().getFirst().valueAvailability());
        assertEquals(new BigDecimal("0.00"), report.lines().getFirst().acceptedValue().orElseThrow().amount());
        assertEquals(OutputValueAvailability.UNAVAILABLE, report.lines().getLast().valueAvailability());
        assertTrue(report.lines().getLast().acceptedValue().isEmpty());
    }

    /** Rejects produced identities that do not satisfy the frozen finished SKU tracking policy. */
    @Test
    void rejectsMissingLotAndIncompleteSerialIdentity() {
        ReportFixture lotFixture = createReportFixture("1", "1", "EA", TrackingPolicy.LOT);
        OutputReportLineRequest lotLine = outputLine(lotFixture.workOrder(), "1", OutputDisposition.GOOD,
                List.of(inputAllocation(lotFixture.run(), "1")), List.of());
        OutputReportRequest lotRequest = new OutputReportRequest("OUTPUT-MISSING-LOT-" + suffix, ISSUE_DATE,
                List.of(lotLine), allocationIds(lotFixture.confirmation()));
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                lotFixture.workOrder().order().id(), lotRequest));

        ReportFixture serialFixture = createReportFixture("2", "2", "EA", TrackingPolicy.SERIAL);
        OutputReportLineRequest serialLine = fingerprintLine(serialFixture.workOrder().order().skuId(), "EA",
                new BigDecimal("2"), OutputDisposition.GOOD, List.of(inputAllocation(serialFixture.run(), "2")),
                List.of(), List.of(), new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(),
                        List.of("SER-ONLY-ONE")));
        OutputReportRequest serialRequest = new OutputReportRequest("OUTPUT-INCOMPLETE-SERIAL-" + suffix,
                ISSUE_DATE, List.of(serialLine), allocationIds(serialFixture.confirmation()));
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                serialFixture.workOrder().order().id(), serialRequest));
        assertEquals(0, count("manufacturing_output_report"));
    }

    /** Snapshots serial identities for the whole line and rejects reuse across immutable output reports. */
    @Test
    void persistsSerialTrackingEvidenceAndRejectsDuplicateEntitySerial() {
        ReportFixture firstFixture = createReportFixture("2", "2", "EA", TrackingPolicy.SERIAL);
        OutputReportLineRequest firstLine = fingerprintLine(firstFixture.workOrder().order().skuId(), "EA",
                BigDecimal.ONE, OutputDisposition.GOOD, List.of(inputAllocation(firstFixture.run(), "1")),
                List.of(), List.of(), new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(),
                        List.of("SER-OUTPUT-1")));
        OutputReportRequest firstRequest = fingerprintRequest("OUTPUT-SERIAL-A-" + suffix, ISSUE_DATE,
                List.of(firstLine), allocationIds(firstFixture.confirmation()), List.of());

        OutputReport firstReport = production.recordOutputReport(ADMIN, ENTITY_ID,
                firstFixture.workOrder().order().id(), firstRequest);

        assertEquals(List.of("SER-OUTPUT-1"), firstReport.lines().getFirst().trackingEvidence().orElseThrow()
                .serialCodes());
        assertEquals(1, count("manufacturing_output_report_serial_identity"));

        OperationConfirmation secondConfirmation = confirmReportOperation(firstFixture.workOrder(), 20);
        OutputReportLineRequest secondLine = fingerprintLine(firstFixture.workOrder().order().skuId(), "EA",
                BigDecimal.ONE, OutputDisposition.GOOD, List.of(inputAllocation(firstFixture.run(), "1")),
                List.of(), List.of(), new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(),
                        List.of("SER-OUTPUT-1")));
        OutputReportRequest secondRequest = fingerprintRequest("OUTPUT-SERIAL-B-" + suffix, ISSUE_DATE,
                List.of(secondLine), allocationIds(secondConfirmation), List.of());

        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                firstFixture.workOrder().order().id(), secondRequest));
        assertEquals(1, count("manufacturing_output_report"));
        assertEquals(1, count("manufacturing_output_report_serial_identity"));
    }

    /** Matches the accepted v2 worked digest and excludes the separate idempotency key and actor identity. */
    @Test
    void fingerprintsOutputReportRequestUsingCanonicalV2Example() throws NoSuchAlgorithmException {
        OutputReportLineRequest line = fingerprintLine(52, "EA", new BigDecimal("1.25"), OutputDisposition.GOOD,
                List.of(new OutputReportInputAllocationRequest(41, 3, 701, 4, new BigDecimal("1.25"))), List.of(),
                List.of(costShare(91, "1.20")), OutputTrackingIdentityRequest.empty());
        OutputReportRequest request = fingerprintRequest("OUTPUT-1", LocalDate.of(2026, 3, 17), List.of(line),
                List.of(91L), List.of());
        String expected = "6b0fdea1ff6087d817dc83f8d6a50a4f49129885645218fba2f82975746d7f13";

        assertEquals(expected, production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 8, request));
        assertEquals(expected, production.outputReportRequestFingerprint(secondAdmin, ENTITY_ID, 8,
                fingerprintRequest("DIFFERENT-KEY", request.businessDate(), request.lines(),
                        request.operationAllocationIds(), request.residualWipOperationCostShares())));
        assertEquals("e831ccac68a06a32575882f0fd878840bf1d9b7403884f978178f68b7ca537f8",
                materialDispositionHash(expected, 1, OutputDisposition.GOOD,
                        new OutputReportInputAllocationRequest(41, 3, 701, 4, new BigDecimal("1.25"))));
    }

    /** Percent-escapes reserved and multibyte UTF-8 bytes before hashing string payload values. */
    @Test
    void percentEscapesOutputFingerprintStringsAsCanonicalUtf8() throws NoSuchAlgorithmException {
        OutputReportLineRequest line = fingerprintLine(52, "EA", BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(), List.of(), List.of(),
                new OutputTrackingIdentityRequest(Optional.of("LOT /é"), Optional.empty(), List.of()));
        OutputReportRequest request = fingerprintRequest("OUTPUT-1", LocalDate.of(2026, 3, 17), List.of(line),
                List.of(91L), List.of());
        String expectedPreimage = String.join("\n", List.of(
                "schemaVersion=2",
                "entityId=1",
                "workOrderId=8",
                "businessDate=2026-03-17",
                "lineCount=1",
                "line[1].skuId=52",
                "line[1].unitCode=EA",
                "line[1].quantity=1",
                "line[1].disposition=GOOD",
                "line[1].inputCount=0",
                "line[1].receiptCount=0",
                "line[1].operationCostShareCount=0",
                "line[1].producedIdentity.lotCode.present=1",
                "line[1].producedIdentity.lotCode=LOT%20%2F%C3%A9",
                "line[1].producedIdentity.expiryDate.present=0",
                "line[1].producedIdentity.serialCount=0",
                "operationAllocationCount=1",
                "operationAllocation[1].id=91",
                "residualWipOperationCostShareCount=0")) + "\n";
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(expectedPreimage.getBytes(StandardCharsets.UTF_8)));

        assertEquals(expected, production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 8, request));
    }

    /** Binds every caller payload field, enforces authorization, and has no production or audit side effects. */
    @Test
    void outputReportFingerprintChangesWithPayloadAndIsReadOnly() {
        LocalDate businessDate = LocalDate.of(2026, 3, 17);
        OutputReportInputAllocationRequest input = new OutputReportInputAllocationRequest(41, 3, 701, 4,
                new BigDecimal("1.25"));
        OutputOperationCostShareRequest share = costShare(91, "1.20");
        OutputReportLineRequest baseLine = fingerprintLine(52, "EA", new BigDecimal("1.25"),
                OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                OutputTrackingIdentityRequest.empty());
        OutputReportRequest baseline = fingerprintRequest("OUTPUT-1", businessDate, List.of(baseLine), List.of(91L),
                List.of());
        String baselineFingerprint = production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 8, baseline);
        long workOrdersBefore = count("manufacturing_work_order");
        long reportsBefore = count("manufacturing_output_report");
        long auditsBefore = auditCount();

        List<OutputReportRequest> changedRequests = List.of(
                fingerprintRequest("OUTPUT-1", businessDate.plusDays(1), List.of(baseLine), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(53, "EA", new BigDecimal("1.25"),
                        OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "BOX",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.5"), OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.SCRAP, List.of(input), List.of(), List.of(share),
                        OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(42, 3, 701, 4, new BigDecimal("1.25"))),
                        List.of(), List.of(share), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(41, 4, 701, 4, new BigDecimal("1.25"))),
                        List.of(), List.of(share), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(41, 3, 702, 4, new BigDecimal("1.25"))),
                        List.of(), List.of(share), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(41, 3, 701, 5, new BigDecimal("1.25"))),
                        List.of(), List.of(share), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD,
                        List.of(new OutputReportInputAllocationRequest(41, 3, 701, 4, new BigDecimal("1.5"))),
                        List.of(), List.of(share), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input),
                        List.of(new OutputReportReceiptRequest(701, 4)), List.of(share),
                        OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(),
                        List.of(costShare(92, "1.20")), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(),
                        List.of(costShare(91, "1.21")), OutputTrackingIdentityRequest.empty())), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        new OutputTrackingIdentityRequest(Optional.of("LOT /é"), Optional.empty(), List.of()))),
                        List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        new OutputTrackingIdentityRequest(Optional.empty(),
                                Optional.of(LocalDate.of(2026, 12, 31)), List.of()))), List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(fingerprintLine(52, "EA",
                        new BigDecimal("1.25"), OutputDisposition.GOOD, List.of(input), List.of(), List.of(share),
                        new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), List.of("SER-01")))),
                        List.of(91L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(baseLine), List.of(92L), List.of()),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(baseLine), List.of(91L),
                        List.of(costShare(91, "0.10"))),
                fingerprintRequest("OUTPUT-1", businessDate, List.of(baseLine), List.of(91L),
                        List.of(costShare(92, "0.10"))),
                fingerprintRequest("OUTPUT-1", businessDate,
                        List.of(baseLine, fingerprintLine(53, "EA", BigDecimal.ONE, OutputDisposition.GOOD,
                                List.of(), List.of(), List.of(), OutputTrackingIdentityRequest.empty())),
                        List.of(91L), List.of()));

        for (OutputReportRequest changed : changedRequests) {
            assertNotEquals(baselineFingerprint, production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 8, changed));
        }
        assertNotEquals(baselineFingerprint, production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 9, baseline));
        assertThrows(SecurityException.class,
                () -> production.outputReportRequestFingerprint(VIEWER, ENTITY_ID, 8, baseline));
        assertThrows(IllegalArgumentException.class,
                () -> production.outputReportRequestFingerprint(ADMIN, 9999, 8, baseline));
        assertThrows(IllegalArgumentException.class,
                () -> production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 0, baseline));
        OutputReportLineRequest malformedUnicodeLine = fingerprintLine(52, "EA", BigDecimal.ONE,
                OutputDisposition.GOOD, List.of(), List.of(), List.of(),
                new OutputTrackingIdentityRequest(Optional.of("\uD800"), Optional.empty(), List.of()));
        OutputReportRequest malformedUnicode = fingerprintRequest("OUTPUT-1", businessDate,
                List.of(malformedUnicodeLine), List.of(91L), List.of());
        assertThrows(IllegalArgumentException.class,
                () -> production.outputReportRequestFingerprint(ADMIN, ENTITY_ID, 8, malformedUnicode));
        assertEquals(workOrdersBefore, count("manufacturing_work_order"));
        assertEquals(reportsBefore, count("manufacturing_output_report"));
        assertEquals(auditsBefore, auditCount());
    }

    /** Keeps historical v1 report fingerprints replayable without rewriting their stored immutable header. */
    @Test
    void retriesAnExistingOutputReportWithItsStoredV1Fingerprint() throws NoSuchAlgorithmException {
        ReportFixture fixture = createReportFixture("2", "2");
        OutputReportRequest request = new OutputReportRequest("OUTPUT-V1-" + suffix, ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(fixture.confirmation()));
        OutputReport created = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request);
        String v1Fingerprint = legacyOutputReportFingerprint(ENTITY_ID, fixture.workOrder().order().id(), request);
        jdbc.update("UPDATE manufacturing_output_report SET request_fingerprint = ? WHERE entity_id = ? AND id = ?",
                v1Fingerprint, ENTITY_ID, created.id());
        OutputReport legacy = production.outputReport(ADMIN, ENTITY_ID, created.id());
        long auditsBeforeRetry = auditCount();

        assertEquals(v1Fingerprint, legacy.requestFingerprint());
        assertEquals(legacy, production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request));
        assertEquals(auditsBeforeRetry, auditCount());
    }

    /** Aggregates cumulative reports by captured SKU/unit with inclusive dates and one recorded-at cutoff. */
    @Test
    void snapshotsYieldByCapturedSkuAndUnitAcrossDateAndGenerationBoundaries() {
        ReportFixture eachFixture = createReportFixture("4", "4");
        OutputReportRequest firstRequest = new OutputReportRequest("YIELD-FIRST-" + suffix, REQUIRED_ON,
                List.of(outputLine(eachFixture.workOrder(), "0.5", OutputDisposition.GOOD,
                                List.of(inputAllocation(eachFixture.run(), "0.5")), List.of()),
                        outputLine(eachFixture.workOrder(), "0.25", OutputDisposition.SCRAP,
                                List.of(inputAllocation(eachFixture.run(), "0.25")), List.of()),
                        outputLine(eachFixture.workOrder(), "0.25", OutputDisposition.REWORK,
                                List.of(inputAllocation(eachFixture.run(), "0.25")), List.of())),
                allocationIds(eachFixture.confirmation()));
        production.recordOutputReport(ADMIN, ENTITY_ID, eachFixture.workOrder().order().id(), firstRequest);

        long auditsBeforeRead = auditCount();
        ManufacturingYieldSnapshot firstSnapshot = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON, REQUIRED_ON,
                NOW);
        assertEquals(NOW, firstSnapshot.generatedAt());
        assertEquals(NOW, firstSnapshot.sourceSnapshotAt());
        assertEquals(1, firstSnapshot.rows().size());
        assertEquals(new BigDecimal("0.5"), firstSnapshot.rows().getFirst().goodQuantity());
        assertEquals(new BigDecimal("0.25"), firstSnapshot.rows().getFirst().scrapQuantity());
        assertEquals(new BigDecimal("0.25"), firstSnapshot.rows().getFirst().reworkQuantity());
        assertEquals(auditsBeforeRead, auditCount());

        testClock.setInstant(NOW.plusSeconds(10));
        OperationConfirmation secondEachConfirmation = confirmReportOperation(eachFixture.workOrder(), 20);
        OutputReportRequest secondEachRequest = new OutputReportRequest("YIELD-SECOND-" + suffix, REQUIRED_ON,
                List.of(outputLine(eachFixture.workOrder(), "0.5", OutputDisposition.GOOD,
                                List.of(inputAllocation(eachFixture.run(), "0.5")), List.of()),
                        outputLine(eachFixture.workOrder(), "0.25", OutputDisposition.SCRAP,
                                List.of(inputAllocation(eachFixture.run(), "0.25")), List.of())),
                allocationIds(secondEachConfirmation));
        production.recordOutputReport(ADMIN, ENTITY_ID, eachFixture.workOrder().order().id(), secondEachRequest);

        OperationConfirmation afterEndConfirmation = confirmReportOperation(eachFixture.workOrder(), 30);
        OutputReportRequest afterEndRequest = new OutputReportRequest("YIELD-AFTER-END-" + suffix,
                REQUIRED_ON.plusDays(1), List.of(outputLine(eachFixture.workOrder(), "0.5", OutputDisposition.GOOD,
                List.of(inputAllocation(eachFixture.run(), "0.5")), List.of())), allocationIds(afterEndConfirmation));
        production.recordOutputReport(ADMIN, ENTITY_ID, eachFixture.workOrder().order().id(), afterEndRequest);

        ReportFixture kilogramsFixture = createReportFixture("1", "1", "KG");
        OutputReportRequest beforeStartRequest = new OutputReportRequest("YIELD-BEFORE-START-" + suffix,
                REQUIRED_ON.minusDays(1), List.of(outputLine(kilogramsFixture.workOrder(), "0.5",
                OutputDisposition.GOOD, List.of(inputAllocation(kilogramsFixture.run(), "0.5")), List.of())),
                allocationIds(kilogramsFixture.confirmation()));
        production.recordOutputReport(ADMIN, ENTITY_ID, kilogramsFixture.workOrder().order().id(), beforeStartRequest);
        OperationConfirmation kilogramsConfirmation = confirmReportOperation(kilogramsFixture.workOrder(), 20);
        OutputReportRequest kilogramsRequest = new OutputReportRequest("YIELD-KILOGRAMS-" + suffix, REQUIRED_ON,
                List.of(outputLine(kilogramsFixture.workOrder(), "0.5", OutputDisposition.SCRAP,
                        List.of(inputAllocation(kilogramsFixture.run(), "0.5")), List.of())),
                allocationIds(kilogramsConfirmation));
        production.recordOutputReport(ADMIN, ENTITY_ID, kilogramsFixture.workOrder().order().id(), kilogramsRequest);

        Instant betweenRecordedTimes = NOW.plusSeconds(5);
        ManufacturingYieldSnapshot cutoffSnapshot = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON,
                REQUIRED_ON, betweenRecordedTimes);
        assertEquals(NOW.plusSeconds(10), cutoffSnapshot.sourceSnapshotAt());
        assertEquals(1, cutoffSnapshot.rows().size());
        assertEquals(new BigDecimal("0.5"), cutoffSnapshot.rows().getFirst().goodQuantity());

        ManufacturingYieldSnapshot currentSnapshot = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON,
                REQUIRED_ON, NOW.plusSeconds(10));
        assertEquals(2, currentSnapshot.rows().size());
        ManufacturingYieldRow each = currentSnapshot.rows().stream()
                .filter(row -> row.unitCode().equals("EA")).findFirst().orElseThrow();
        ManufacturingYieldRow kilograms = currentSnapshot.rows().stream()
                .filter(row -> row.unitCode().equals("KG")).findFirst().orElseThrow();
        assertEquals(eachFixture.workOrder().order().skuId(), each.skuId());
        assertEquals(eachFixture.workOrder().order().skuCode(), each.skuCode());
        assertEquals(new BigDecimal("1.0"), each.goodQuantity());
        assertEquals(new BigDecimal("0.50"), each.scrapQuantity());
        assertEquals(new BigDecimal("0.25"), each.reworkQuantity());
        assertEquals(kilogramsFixture.workOrder().order().skuId(), kilograms.skuId());
        assertEquals(kilogramsFixture.workOrder().order().skuCode(), kilograms.skuCode());
        assertEquals(BigDecimal.ZERO, kilograms.goodQuantity());
        assertEquals(new BigDecimal("0.5"), kilograms.scrapQuantity());
        assertEquals(BigDecimal.ZERO, kilograms.reworkQuantity());
        assertEquals(1, firstSnapshot.rows().size());
        assertEquals(new BigDecimal("0.5"), firstSnapshot.rows().getFirst().goodQuantity());
        assertThrows(UnsupportedOperationException.class, () -> firstSnapshot.rows().clear());
    }

    /** Keeps two reads in one source transaction stable while another transaction records a report. */
    @Test
    void yieldSnapshotKeepsARepeatableReadAcrossConcurrentOutputAndReloadsAfterCommit() throws Exception {
        ReportFixture fixture = createReportFixture("2", "2");
        OutputReportRequest firstRequest = new OutputReportRequest("YIELD-CONCURRENT-FIRST-" + suffix, REQUIRED_ON,
                List.of(outputLine(fixture.workOrder(), "1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(fixture.confirmation()));
        production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), firstRequest);
        OperationConfirmation secondConfirmation = confirmReportOperation(fixture.workOrder(), 20);
        OutputReportRequest secondRequest = new OutputReportRequest("YIELD-CONCURRENT-SECOND-" + suffix, REQUIRED_ON,
                List.of(outputLine(fixture.workOrder(), "1", OutputDisposition.SCRAP,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(secondConfirmation));

        CountDownLatch firstSnapshotRead = new CountDownLatch(1);
        CountDownLatch allowSecondSnapshotRead = new CountDownLatch(1);
        TransactionTemplate repeatableRead = new TransactionTemplate(transactionManager);
        repeatableRead.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        repeatableRead.setReadOnly(true);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        List<ManufacturingYieldSnapshot> sourceReadResults;
        try {
            Future<List<ManufacturingYieldSnapshot>> sourceReads = executor.submit(() -> repeatableRead.execute(status -> {
                ManufacturingYieldSnapshot beforeConcurrentReport = production.yieldSnapshot(ADMIN, ENTITY_ID,
                        REQUIRED_ON, REQUIRED_ON, NOW);
                firstSnapshotRead.countDown();
                try {
                    if (!allowSecondSnapshotRead.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Concurrent yield snapshot test was not released");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Concurrent yield snapshot test was interrupted", exception);
                }
                ManufacturingYieldSnapshot afterConcurrentReport = production.yieldSnapshot(ADMIN, ENTITY_ID,
                        REQUIRED_ON, REQUIRED_ON, NOW);
                return List.of(beforeConcurrentReport, afterConcurrentReport);
            }));
            assertTrue(firstSnapshotRead.await(10, TimeUnit.SECONDS));
            production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), secondRequest);
            allowSecondSnapshotRead.countDown();
            sourceReadResults = sourceReads.get(10, TimeUnit.SECONDS);
        } finally {
            allowSecondSnapshotRead.countDown();
            executor.shutdownNow();
        }

        assertEquals(sourceReadResults.getFirst(), sourceReadResults.get(1));
        assertEquals(BigDecimal.ONE, sourceReadResults.getFirst().rows().getFirst().goodQuantity());
        assertEquals(BigDecimal.ZERO, sourceReadResults.getFirst().rows().getFirst().scrapQuantity());
        ManufacturingYieldSnapshot reloaded = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON, REQUIRED_ON,
                NOW);
        assertEquals(BigDecimal.ONE, reloaded.rows().getFirst().goodQuantity());
        assertEquals(BigDecimal.ONE, reloaded.rows().getFirst().scrapQuantity());
    }

    /** Returns an empty snapshot for a valid empty range and rejects invalid, future, or unauthorized reads. */
    @Test
    void validatesYieldSnapshotScopeAndReturnsAnEmptyReadWithoutAudit() {
        long auditsBeforeRead = auditCount();
        ManufacturingYieldSnapshot empty = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON, REQUIRED_ON, NOW);
        assertTrue(empty.rows().isEmpty());
        assertEquals(auditsBeforeRead, auditCount());

        assertThrows(IllegalArgumentException.class, () -> production.yieldSnapshot(ADMIN, ENTITY_ID,
                REQUIRED_ON.plusDays(1), REQUIRED_ON, NOW));
        assertThrows(IllegalArgumentException.class, () -> production.yieldSnapshot(ADMIN, ENTITY_ID,
                REQUIRED_ON, REQUIRED_ON.plusDays(1), NOW));
        assertThrows(IllegalArgumentException.class, () -> production.yieldSnapshot(ADMIN, ENTITY_ID,
                REQUIRED_ON, REQUIRED_ON, NOW.plusNanos(1)));
        assertThrows(IllegalArgumentException.class, () -> production.yieldSnapshot(ADMIN, 9999,
                REQUIRED_ON, REQUIRED_ON, NOW));
        Actor unauthorized = new Actor("yield-no-access-" + suffix, Actor.Role.VIEWER);
        assertThrows(SecurityException.class, () -> production.yieldSnapshot(unauthorized, ENTITY_ID,
                REQUIRED_ON, REQUIRED_ON, NOW));
    }

    /** Fails closed for malformed quantities and persisted report headers without their required output lines. */
    @Test
    void failsClosedForInconsistentYieldSourceRows() {
        ReportFixture fixture = createReportFixture("1", "1");
        OutputReportRequest request = new OutputReportRequest("YIELD-CORRUPT-" + suffix, REQUIRED_ON,
                List.of(outputLine(fixture.workOrder(), "1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "1")), List.of())),
                allocationIds(fixture.confirmation()));
        var report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request);

        jdbc.update("UPDATE manufacturing_output_report SET recorded_at = ? WHERE entity_id = ? AND id = ?",
                NOW.toString().replace("Z", ".1Z"), ENTITY_ID, report.id());
        testClock.setInstant(NOW.plusMillis(100));
        ManufacturingYieldSnapshot variablePrecision = production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON,
                REQUIRED_ON, NOW.plusMillis(100));
        assertEquals(1, variablePrecision.rows().size());
        testClock.setInstant(NOW);
        jdbc.update("UPDATE manufacturing_output_report SET recorded_at = ? WHERE entity_id = ? AND id = ?",
                NOW.toString(), ENTITY_ID, report.id());

        jdbc.update("UPDATE manufacturing_output_report_line SET quantity = ? WHERE entity_id = ?"
                        + " AND output_report_id = ? AND line_number = ?",
                "invalid", ENTITY_ID, report.id(), 1);
        assertThrows(IllegalStateException.class, () -> production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON,
                REQUIRED_ON, NOW));

        jdbc.update("UPDATE manufacturing_output_report_line SET quantity = ? WHERE entity_id = ?"
                        + " AND output_report_id = ? AND line_number = ?",
                "1", ENTITY_ID, report.id(), 1);
        jdbc.update("DELETE FROM manufacturing_output_report_input_allocation WHERE entity_id = ?"
                + " AND output_report_id = ?", ENTITY_ID, report.id());
        jdbc.update("DELETE FROM manufacturing_output_report_line WHERE entity_id = ? AND output_report_id = ?",
                ENTITY_ID, report.id());
        assertThrows(IllegalStateException.class, () -> production.yieldSnapshot(ADMIN, ENTITY_ID, REQUIRED_ON,
                REQUIRED_ON, NOW));
    }

    /** Counts rework in the single cumulative output total and rejects unit mismatches and over-reporting. */
    @Test
    void rejectsOutputUnitMismatchAndCountsReworkAgainstCapacity() {
        ReportFixture fixture = createReportFixture("1", "1");
        OperationConfirmation second = confirmReportOperation(fixture.workOrder(), 20);
        OperationConfirmation third = confirmReportOperation(fixture.workOrder(), 30);
        OutputReportRequest wrongUnit = new OutputReportRequest("OUTPUT-WRONG-UNIT", ISSUE_DATE,
                List.of(new OutputReportLineRequest(fixture.workOrder().order().skuId(), "KG", new BigDecimal("0.1"),
                        OutputDisposition.GOOD, List.of(inputAllocation(fixture.run(), "0.1")), List.of())),
                allocationIds(second));
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), wrongUnit));

        OutputReportRequest rework = new OutputReportRequest("OUTPUT-REWORK", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "0.6", OutputDisposition.REWORK,
                        List.of(inputAllocation(fixture.run(), "0.2")), List.of())),
                allocationIds(fixture.confirmation()));
        OutputReportRequest excessiveInput = new OutputReportRequest("OUTPUT-INPUT-OVERRUN", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "0.4", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "0.9")), List.of())), allocationIds(second));
        OutputReportRequest good = new OutputReportRequest("OUTPUT-GOOD", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "0.4", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "0.2")), List.of())), allocationIds(second));
        OutputReport first = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), rework);
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), excessiveInput));
        OutputReport secondReport = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(),
                good);
        assertEquals(OutputDisposition.REWORK, first.lines().getFirst().disposition());
        assertEquals(2, secondReport.sequenceNumber());

        OutputReportRequest overrun = new OutputReportRequest("OUTPUT-OVERRUN", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "0.1", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "0.1")), List.of())), allocationIds(third));
        assertThrows(IllegalArgumentException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), overrun));
        assertEquals(2, count("manufacturing_output_report"));
        assertEquals(2, count("manufacturing_output_report_line"));
    }

    /** Requires a frozen route before output and retains Inventory receipt costs exactly as evidence. */
    @Test
    void requiresFrozenOperationsAndPersistsVerifiedReceiptEvidenceAcrossReload() {
        WorkOrderFixture unrouted = createWorkOrder("1");
        production.release(ADMIN, ENTITY_ID, unrouted.order().id(), "Ready for production");
        long issueMovementId = 880_001;
        issueEvidence.put(issueMovementId, snapshot(unrouted, issueMovementId, "MFGI-NOROUTE-1", ISSUE_DATE,
                "ISSUE", "POSTED", List.of(issueLine(unrouted, 1, issueMovementId, 881, "NO-ROUTE", "1",
                        "1.00", "1.00"))));
        ProductionRun unroutedRun = production.recordComponentIssueRun(ADMIN, ENTITY_ID, unrouted.order().id(),
                runRequest("NOROUTE", ISSUE_DATE, new ComponentIssueSelection(1, issueMovementId, 1)));
        OutputReportRequest noRouteRequest = new OutputReportRequest("OUTPUT-NOROUTE", ISSUE_DATE,
                List.of(outputLine(unrouted, "1", OutputDisposition.GOOD,
                        List.of(inputAllocation(unroutedRun, "1")), List.of())), List.of(999L));
        assertThrows(IllegalStateException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                unrouted.order().id(), noRouteRequest));
        assertEquals(0, count("manufacturing_output_report"));

        ReportFixture fixture = createReportFixture("2", "2", "EA", TrackingPolicy.LOT);
        long receiptMovementId = 880_002;
        String skuCode = catalog.sku(ADMIN, ENTITY_ID, fixture.workOrder().order().skuId()).sku();
        ProductionIssueLineSnapshot receiptLine = new ProductionIssueLineSnapshot(1,
                fixture.workOrder().order().skuId(), skuCode, fixture.workOrder().order().unitCode(), null, null,
                882L, "FINISHED-BIN", "OUTPUT-LOT", null, BigDecimal.ONE,
                new BigDecimal("7.1234"), new BigDecimal("7.12"));
        issueEvidence.put(receiptMovementId, new ProductionIssueSnapshot(receiptMovementId, ENTITY_ID,
                "FINISHED-RECEIPT-1", "RECEIPT", "receipt-1", ISSUE_DATE, "POSTED", "Finished output receipt",
                List.of(receiptLine)));
        OutputReportLineRequest outputLine = fingerprintLine(fixture.workOrder().order().skuId(), "EA",
                BigDecimal.ONE, OutputDisposition.GOOD, List.of(inputAllocation(fixture.run(), "1")),
                List.of(new OutputReportReceiptRequest(receiptMovementId, 1)), List.of(),
                new OutputTrackingIdentityRequest(Optional.of("OUTPUT-LOT"), Optional.empty(), List.of()));
        OutputReportRequest request = new OutputReportRequest("OUTPUT-RECEIPT", ISSUE_DATE,
                List.of(outputLine),
                allocationIds(fixture.confirmation()));
        OutputReport report = production.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().order().id(), request);
        OutputReportReceiptLink receipt = report.lines().getFirst().receipts().getFirst();
        assertEquals(new BigDecimal("7.1234"), receipt.unitCost());
        assertEquals(new BigDecimal("7.12"), receipt.extendedCost());
        assertEquals("OUTPUT-LOT", receipt.batchCode());
        assertEquals(882L, receipt.destinationBinId());
        assertEquals(1, count("manufacturing_output_report_receipt_link"));

        jdbc.execute("SHUTDOWN");
        assertEquals(report, production.outputReport(VIEWER, ENTITY_ID, report.id()));
    }

    /** Serializes different concurrent reports so cumulative output cannot exceed the frozen plan. */
    @Test
    void serializesConcurrentOutputReportsAgainstPlannedQuantity() throws Exception {
        ReportFixture fixture = createReportFixture("2", "2");
        OperationConfirmation second = confirmReportOperation(fixture.workOrder(), 20);
        OutputReportRequest firstRequest = new OutputReportRequest("OUTPUT-RACE-A", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1.5", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "0.5")), List.of())),
                allocationIds(fixture.confirmation()));
        OutputReportRequest secondRequest = new OutputReportRequest("OUTPUT-RACE-B", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "1.5", OutputDisposition.SCRAP,
                        List.of(inputAllocation(fixture.run(), "0.5")), List.of())), allocationIds(second));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> recordOutputWhenReleased(ready, start, fixture,
                    firstRequest, ADMIN));
            Future<Boolean> secondFuture = executor.submit(() -> recordOutputWhenReleased(ready, start, fixture,
                    secondRequest, secondAdmin));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(30, TimeUnit.SECONDS), secondFuture.get(30, TimeUnit.SECONDS));
            assertEquals(1, count("manufacturing_output_report"));
            assertEquals(1, count("manufacturing_output_report_line"));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Rolls back report, source, operation, and audit evidence when the shared audit boundary fails. */
    @Test
    void rollsBackOutputReportWhenAuditFails() {
        ReportFixture fixture = createReportFixture("1", "1");
        OutputReportRequest request = new OutputReportRequest("OUTPUT-AUDIT", ISSUE_DATE,
                List.of(outputLine(fixture.workOrder(), "0.5", OutputDisposition.GOOD,
                        List.of(inputAllocation(fixture.run(), "0.5")), List.of())),
                allocationIds(fixture.confirmation()));
        long auditsBefore = auditCount();
        auditFailure.failOutputReportAudit = true;

        assertThrows(IllegalStateException.class, () -> production.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().order().id(), request));

        assertEquals(0, count("manufacturing_output_report"));
        assertEquals(0, count("manufacturing_output_report_line"));
        assertEquals(0, count("manufacturing_output_report_input_allocation"));
        assertEquals(0, count("manufacturing_output_report_operation_allocation"));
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

    /** Starts a confirmation after both concurrent workers reach the same barrier. */
    private OperationConfirmation confirmWhenReleased(CountDownLatch ready, CountDownLatch start,
                                                      ConfirmationFixture fixture,
                                                      OperationConfirmationRequest request, Actor actor)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent operation-confirmation test was not released");
        }
        return production.confirmOperation(actor, ENTITY_ID, fixture.workOrder().order().id(), request);
    }

    /** Returns false only when another authorized confirmation already won the operation lock. */
    private boolean tryConfirmWhenReleased(CountDownLatch ready, CountDownLatch start, ConfirmationFixture fixture,
                                            OperationConfirmationRequest request) throws InterruptedException {
        try {
            confirmWhenReleased(ready, start, fixture, request, ADMIN);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /** Records a report after concurrent workers reach the same barrier; false means capacity validation lost. */
    private boolean recordOutputWhenReleased(CountDownLatch ready, CountDownLatch start, ReportFixture fixture,
                                             OutputReportRequest request, Actor actor) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent output-report test was not released");
        }
        try {
            production.recordOutputReport(actor, ENTITY_ID, fixture.workOrder().order().id(), request);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /** Creates a work-order snapshot with one base-unit component requirement. */
    private WorkOrderFixture createWorkOrder(String outputQuantity) {
        return createWorkOrder(outputQuantity, "EA");
    }

    /** Creates a work-order snapshot for a finished SKU with the selected captured base unit. */
    private WorkOrderFixture createWorkOrder(String outputQuantity, String finishedUnitCode) {
        return createWorkOrder(outputQuantity, finishedUnitCode, TrackingPolicy.BULK);
    }

    /** Creates a work-order snapshot for a finished SKU with the selected base unit and tracking policy. */
    private WorkOrderFixture createWorkOrder(String outputQuantity, String finishedUnitCode,
                                             TrackingPolicy trackingPolicy) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = ?",
                Integer.class, ENTITY_ID, finishedUnitCode) == 0) {
            String name = finishedUnitCode.equals("KG") ? "Kilogram" : "Each";
            String dimension = finishedUnitCode.equals("KG") ? "MASS" : "COUNT";
            catalog.createUnit(ADMIN, ENTITY_ID, finishedUnitCode, name, dimension, BigDecimal.ONE);
        }
        long finishedSku = createProduct("FG", finishedUnitCode, trackingPolicy);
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

    /** Creates, releases and starts an order with three frozen operations and an optional effective rate. */
    private ConfirmationFixture createConfirmableWorkOrder(BigDecimal hourlyRate, BigDecimal overheadPercent,
                                                           boolean createRate) {
        return createConfirmableWorkOrder("2", "1", hourlyRate, overheadPercent, createRate);
    }

    /** Creates a routed work order with explicit first-run quantity for partial-run cost coverage. */
    private ConfirmationFixture createConfirmableWorkOrder(String outputQuantity, String issueQuantity,
                                                           BigDecimal hourlyRate, BigDecimal overheadPercent,
                                                           boolean createRate) {
        return createConfirmableWorkOrder(outputQuantity, issueQuantity, hourlyRate, overheadPercent,
                createRate, "EA");
    }

    /** Creates a routed work order with a selected finished-SKU base unit. */
    private ConfirmationFixture createConfirmableWorkOrder(String outputQuantity, String issueQuantity,
                                                           BigDecimal hourlyRate, BigDecimal overheadPercent,
                                                           boolean createRate, String finishedUnitCode) {
        return createConfirmableWorkOrder(outputQuantity, issueQuantity, hourlyRate, overheadPercent, createRate,
                finishedUnitCode, TrackingPolicy.BULK);
    }

    /** Creates an in-progress work order whose finished SKU uses the supplied Catalog tracking policy. */
    private ConfirmationFixture createConfirmableWorkOrder(String outputQuantity, String issueQuantity,
                                                           BigDecimal hourlyRate, BigDecimal overheadPercent,
                                                           boolean createRate, String finishedUnitCode,
                                                           TrackingPolicy trackingPolicy) {
        WorkOrderFixture fixture = createWorkOrder(outputQuantity, finishedUnitCode, trackingPolicy);
        WorkCenter center = createWorkCenter("CONFIRM-" + nextOrder, "Confirmation center " + nextOrder);
        createRouting("CONFIRM-" + nextOrder, fixture, "A", REQUIRED_ON, null,
                new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE),
                new RoutingOperation(20, center.id(), BigDecimal.ZERO, BigDecimal.ONE),
                new RoutingOperation(30, center.id(), BigDecimal.ZERO, BigDecimal.ONE));
        production.release(ADMIN, ENTITY_ID, fixture.order().id(), "Ready for production");
        long movementId = 900_000L + suffix * 100L + nextOrder;
        String runKey = "CSTART" + nextOrder;
        issueEvidence.put(movementId, snapshot(fixture, movementId, "MFGI-" + runKey + "-1", ISSUE_DATE, "ISSUE",
                "POSTED", List.of(issueLine(fixture, 1, movementId, 9_000 + nextOrder, "CONFIRM-LOT", issueQuantity,
                        "1.00", issueQuantity + ".00"))));
        production.recordComponentIssueRun(ADMIN, ENTITY_ID, fixture.order().id(),
                runRequest(runKey, ISSUE_DATE, new ComponentIssueSelection(1, movementId, 1)));
        if (createRate) {
            rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("OP-RATE-" + suffix + "-" + nextOrder,
                    center.id(), REQUIRED_ON, hourlyRate, overheadPercent));
        }
        return new ConfirmationFixture(fixture, center);
    }

    /** Creates a routed, in-progress order with one issue run and one confirmed operation. */
    private ReportFixture createReportFixture(String outputQuantity, String issueQuantity) {
        return createReportFixture(outputQuantity, issueQuantity, "EA");
    }

    /** Creates a routed, in-progress order with the requested finished-SKU base unit. */
    private ReportFixture createReportFixture(String outputQuantity, String issueQuantity, String finishedUnitCode) {
        return createReportFixture(outputQuantity, issueQuantity, finishedUnitCode, TrackingPolicy.BULK);
    }

    /** Creates a report fixture with a selected effective finished-SKU tracking policy. */
    private ReportFixture createReportFixture(String outputQuantity, String issueQuantity, String finishedUnitCode,
                                              TrackingPolicy trackingPolicy) {
        ConfirmationFixture routed = createConfirmableWorkOrder(outputQuantity, issueQuantity,
                new BigDecimal("48.0000"), new BigDecimal("25.0000"), true, finishedUnitCode, trackingPolicy);
        WorkOrderFixture fixture = routed.workOrder();
        ProductionRun run = production.searchProductionRuns(ADMIN, ENTITY_ID, fixture.order().id(), 0, 10)
                .entries().getFirst();
        OperationConfirmation confirmation = confirmReportOperation(fixture, 10);
        return new ReportFixture(fixture, run, confirmation);
    }

    /** Confirms one distinct frozen operation for an output-report test. */
    private OperationConfirmation confirmReportOperation(WorkOrderFixture fixture, int sequence) {
        return production.confirmOperation(ADMIN, ENTITY_ID, fixture.order().id(), confirmationRequest(
                "OUTPUT-CONF-" + suffix + "-" + fixture.order().id() + "-" + sequence, sequence,
                new BigDecimal("60"), REQUIRED_ON));
    }

    /** Builds a sorted explicit pair of labor and overhead allocation references. */
    private List<Long> allocationIds(OperationConfirmation confirmation) {
        return List.of(confirmation.laborAllocationId(), confirmation.overheadAllocationId());
    }

    /** Builds an exact link to the first source line in one persisted component-issue run. */
    private OutputReportInputAllocationRequest inputAllocation(ProductionRun run, String quantity) {
        var source = run.lines().getFirst();
        return new OutputReportInputAllocationRequest(run.id(), source.lineNumber(), source.movementId(),
                source.movementLineNumber(), new BigDecimal(quantity));
    }

    /** Builds one output line with explicit run-line and optional receipt links. */
    private OutputReportLineRequest outputLine(WorkOrderFixture fixture, String quantity,
                                               OutputDisposition disposition,
                                               List<OutputReportInputAllocationRequest> allocations,
                                               List<OutputReportReceiptRequest> receipts) {
        return new OutputReportLineRequest(fixture.order().skuId(), fixture.order().unitCode(),
                new BigDecimal(quantity), disposition, allocations, receipts);
    }

    private OutputReportLineRequest fingerprintLine(long skuId, String unitCode, BigDecimal quantity,
                                                    OutputDisposition disposition,
                                                    List<OutputReportInputAllocationRequest> inputAllocations,
                                                    List<OutputReportReceiptRequest> receipts,
                                                    List<OutputOperationCostShareRequest> operationCostShares,
                                                    OutputTrackingIdentityRequest producedIdentity) {
        return new OutputReportLineRequest(skuId, unitCode, quantity, disposition, inputAllocations, receipts,
                operationCostShares, producedIdentity);
    }

    private OutputReportRequest fingerprintRequest(String requestKey, LocalDate businessDate,
                                                   List<OutputReportLineRequest> lines,
                                                   List<Long> operationAllocationIds,
                                                   List<OutputOperationCostShareRequest> residualShares) {
        return new OutputReportRequest(requestKey, businessDate, lines, operationAllocationIds, residualShares);
    }

    private OutputOperationCostShareRequest costShare(long allocationId, String amount) {
        return new OutputOperationCostShareRequest(allocationId, new BigDecimal(amount));
    }

    /** Reproduces the immutable pre-v2 encoding to model reports already persisted by the integrated service. */
    private String legacyOutputReportFingerprint(long entityId, long workOrderId, OutputReportRequest request)
            throws NoSuchAlgorithmException {
        StringBuilder content = new StringBuilder("schemaVersion=1\nentityId=").append(entityId)
                .append("\nworkOrderId=").append(workOrderId).append("\nbusinessDate=")
                .append(request.businessDate()).append('\n');
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest line = request.lines().get(lineIndex);
            content.append("line=").append(lineIndex + 1).append('\n').append("skuId=").append(line.skuId())
                    .append('\n').append("unitCode=").append(line.unitCode()).append('\n').append("quantity=")
                    .append(canonicalFingerprintQuantity(line.quantity())).append('\n').append("disposition=")
                    .append(line.disposition().name()).append('\n');
            for (OutputReportInputAllocationRequest allocation : line.inputAllocations()) {
                content.append("input=").append(allocation.movementId()).append(':')
                        .append(allocation.movementLineNumber()).append(':').append(allocation.productionRunId())
                        .append(':').append(allocation.productionRunLineNumber()).append(':')
                        .append(canonicalFingerprintQuantity(allocation.quantity())).append('\n');
            }
            for (OutputReportReceiptRequest receipt : line.receipts()) {
                content.append("receipt=").append(lineIndex + 1).append(':').append(receipt.movementId())
                        .append(':').append(receipt.movementLineNumber()).append('\n');
            }
        }
        for (long allocationId : request.operationAllocationIds()) {
            content.append("operationAllocation=").append(allocationId).append('\n');
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.toString()
                .getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    private String canonicalFingerprintQuantity(BigDecimal quantity) {
        BigDecimal normalized = quantity.stripTrailingZeros();
        return normalized.signum() == 0 ? "0" : normalized.toPlainString();
    }

    /** Reproduces the canonical per-allocation preimage documented for the Workflow handoff. */
    private String materialDispositionHash(String parentFingerprint, int outputLineNumber,
                                           OutputDisposition disposition,
                                           OutputReportInputAllocationRequest allocation)
            throws NoSuchAlgorithmException {
        String content = "schemaVersion=1\nreportRequestFingerprint=" + parentFingerprint
                + "\noutputLineNumber=" + outputLineNumber + "\ndisposition=" + disposition.name()
                + "\nproductionRunId=" + allocation.productionRunId()
                + "\nproductionRunLineNumber=" + allocation.productionRunLineNumber()
                + "\nissueMovementId=" + allocation.movementId()
                + "\nissueLineNumber=" + allocation.movementLineNumber()
                + "\nbaseQuantity=" + canonicalFingerprintQuantity(allocation.quantity()) + "\n";
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    /** Builds a validated idempotent confirmation request. */
    private OperationConfirmationRequest confirmationRequest(String key, int operationSequence,
                                                             BigDecimal actualMinutes, LocalDate confirmedOn) {
        return new OperationConfirmationRequest(key, operationSequence, actualMinutes, confirmedOn);
    }


    /** Counts confirmations for one entity-owned work order. */
    private long confirmationCount(long workOrderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_confirmation"
                + " WHERE entity_id = ? AND work_order_id = ?", Long.class, ENTITY_ID, workOrderId);
    }

    /** Counts labor and overhead evidence rows for one entity-owned work order. */
    private long allocationCount(long workOrderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_cost_allocation"
                + " WHERE entity_id = ? AND work_order_id = ?", Long.class, ENTITY_ID, workOrderId);
    }

    /** Counts the frozen operation rows for one work order. */
    private long operationCount(long workOrderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order_operation"
                + " WHERE entity_id = ? AND work_order_id = ?", Long.class, ENTITY_ID, workOrderId);
    }

    /** Creates one active Catalog SKU in the test entity. */
    private long createProduct(String kind) {
        return createProduct(kind, "EA");
    }

    /** Creates one active Catalog SKU in the requested entity base unit. */
    private long createProduct(String kind, String unitCode) {
        return createProduct(kind, unitCode, TrackingPolicy.BULK);
    }

    /** Creates one active Catalog SKU with the requested tracking policy. */
    private long createProduct(String kind, String unitCode, TrackingPolicy trackingPolicy) {
        String code = "MFG-PROD-" + suffix + "-" + kind + "-" + ++nextProduct;
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, code, familyCode, categoryCode, unitCode,
                trackingPolicy, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", java.util.Map.of());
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

        /** Provides a resettable deterministic UTC clock for effective-rate boundary tests. */
        @Bean
        @Primary
        @Qualifier("manufacturingClock")
        AdjustableClock manufacturingTestClock() {
            return new AdjustableClock(NOW);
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
                            if (auditFailure.failConfirmationAudit
                                    && message.startsWith("Manufacturing operation confirmed")) {
                                throw new IllegalStateException("Operation-confirmation audit unavailable");
                            }
                            if (auditFailure.failReversalAudit
                                    && message.startsWith("Manufacturing operation confirmation reversed")) {
                                throw new IllegalStateException("Operation-reversal audit unavailable");
                            }
                            if (auditFailure.failMarkAudit
                                    && message.startsWith("Manufacturing cost allocations consumed")) {
                                throw new IllegalStateException("Allocation-mark audit unavailable");
                            }
                            if (auditFailure.failCompletionAudit
                                    && message.startsWith("Manufacturing work order completed")) {
                                throw new IllegalStateException("Work-order completion audit unavailable");
                            }
                            if (auditFailure.failOutputReportAudit
                                    && message.startsWith("Manufacturing output report")) {
                                throw new IllegalStateException("Output-report audit unavailable");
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
        private final ConcurrentHashMap<DispositionKey, ProductionWipDispositionSnapshot> dispositions =
                new ConcurrentHashMap<>();

        /** Stores a snapshot under the movement identifier requested by a test caller. */
        void put(long requestedMovementId, ProductionIssueSnapshot snapshot) {
            movements.put(requestedMovementId, snapshot);
        }

        /** Removes a movement snapshot to model missing or unavailable Inventory evidence. */
        void remove(long movementId) {
            movements.remove(movementId);
        }

        /** Stores an exact Inventory WIP-disposition event for accepted-output evidence tests. */
        void putDisposition(ProductionWipDispositionSnapshot snapshot) {
            dispositions.put(new DispositionKey(snapshot.entityId(), snapshot.workflowEventId(),
                    snapshot.issueMovementId(), snapshot.issueLineNumber()), snapshot);
        }

        /** Clears snapshots between test methods. */
        void clear() {
            movements.clear();
            dispositions.clear();
        }

        /** Reads the test snapshot without inventing evidence for absent movement identifiers. */
        @Override
        public Optional<ProductionIssueSnapshot> issueMovement(Actor actor, long entityId, long movementId) {
            return Optional.ofNullable(movements.get(movementId));
        }

        /** Reads the exact source-bound Workflow disposition event without synthesizing absent evidence. */
        @Override
        public Optional<ProductionWipDispositionSnapshot> wipDispositionEvent(Actor actor, long entityId,
                                                                              long workflowEventId,
                                                                              long issueMovementId,
                                                                              int issueLineNumber) {
            return Optional.ofNullable(dispositions.get(new DispositionKey(entityId, workflowEventId,
                    issueMovementId, issueLineNumber)));
        }

        /** Reads a stored movement snapshot for reference-boundary assertions. */
        Optional<ProductionIssueSnapshot> movement(long movementId) {
            return Optional.ofNullable(movements.get(movementId));
        }

        private record DispositionKey(long entityId, long workflowEventId, long issueMovementId,
                                      int issueLineNumber) {}
    }

    /** Selective audit failures used to verify one-transaction rollback semantics. */
    static class AuditFailureSwitch {
        volatile boolean failReleaseAudit;
        volatile boolean failRunAudit;
        volatile boolean failConfirmationAudit;
        volatile boolean failReversalAudit;
        volatile boolean failMarkAudit;
        volatile boolean failCompletionAudit;
        volatile boolean failOutputReportAudit;
    }

    /** Deterministic UTC clock whose instant changes only when a test explicitly advances it. */
    static class AdjustableClock extends Clock {
        private volatile Instant instant;

        AdjustableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        void setInstant(Instant instant) {
            this.instant = instant;
        }
    }

    /** Stable identifiers for a work order and its one component SKU. */
    private record WorkOrderFixture(WorkOrder order, long componentSkuId) {}

    /** Stable identifiers for an in-progress work order and its one routed work center. */
    private record ConfirmationFixture(WorkOrderFixture workOrder, WorkCenter workCenter) {}

    /** Stable identifiers for one output-report test's work order, issue run, and first operation confirmation. */
    private record ReportFixture(WorkOrderFixture workOrder, ProductionRun run,
                                 OperationConfirmation confirmation) {}

    /** Supplies a unique file-backed H2 database to the Spring module context. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporary.resolve("work-order-production").toAbsolutePath());
    }
}