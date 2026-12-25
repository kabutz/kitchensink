// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.DeliveredEvidenceCompleteness;
import org.kitchensink.erp.fulfillment.api.DeliveredShipmentEvidencePage;
import org.kitchensink.erp.fulfillment.api.FulfillmentDeliveryEvidenceSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.CostKind;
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
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceCompleteness;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallReport;
import org.kitchensink.erp.quality.api.QualityRecallReportService;
import org.kitchensink.erp.quality.api.QualityRecallRequest;
import org.kitchensink.erp.quality.api.QualityRecallSource;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionGenealogyCompleteness;
import org.kitchensink.erp.workflow.api.ProductionGenealogyLink;
import org.kitchensink.erp.workflow.api.ProductionGenealogyPage;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionGenealogySnapshot;
import org.kitchensink.erp.workflow.api.ProductionLotIdentity;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionCompletionRequest;
import org.kitchensink.erp.workflow.api.ProductionCompletionResult;
import org.kitchensink.erp.workflow.api.ProductionCompletionWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Real-owner regression tests for atomic Workflow output-report orchestration. */
@SpringBootTest(classes = ProductionRunTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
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
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private CatalogService catalog;
    @Autowired private FulfillmentService fulfillment;
    @Autowired private InventoryService inventory;
    @Autowired private InventoryWipSourceVerifier wipSourceVerifier;
    @Autowired private BomRevisionService bomRevisions;
    @Autowired private RoutingService routings;
    @Autowired private WorkCenterRateService rates;
    @Autowired private WorkOrderService workOrders;
    @Autowired private WorkOrderProductionService production;
    @Autowired private ProductionRunWorkflowService productionWorkflow;
    @Autowired private OutputReportWorkflowService outputWorkflow;
    @Autowired private ProductionCompletionWorkflowService completionWorkflow;
    @Autowired private ProductionGenealogyService genealogy;
    @Autowired private WipMaterialReturnWorkflowService materialReturnWorkflow;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private QualityRecallReportService qualityRecallReports;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ConfigurableApplicationContext applicationContext;

    private String suffix;
    private Actor secondAdmin;
    private Map<AccountRole, Long> postingAccounts;
    private long sourceOffsetAccountId;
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
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("ORW-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "ORW-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        configurePostingAccounts();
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

    /** Follows a depleted input lot through two actual output receipts and keeps its page token durable. */
    @Test
    @Order(1)
    void tracesActualMultiLevelLotGenealogyWithStableBoundedPages() {
        Fixture first = fixture("4", "4", "2.00", "48.0000", "25.0000", "60",
                TrackingPolicy.LOT, TrackingPolicy.LOT, "ORW-RAW-" + suffix);
        WorkflowOutputReportResult firstOutput = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                first.workOrder().id(), goodLotRequest(first, "ORW-GENEALOGY-A-" + suffix,
                        "ORW-SUB-" + suffix), first.finishedBinId(), REPORT_DATE);
        Fixture second = fixtureUsingComponent(first.finishedSkuId(), first.finishedBinId(),
                "ORW-SUB-" + suffix, TrackingPolicy.LOT);
        WorkflowOutputReportResult secondOutput = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                second.workOrder().id(), goodLotRequest(second, "ORW-GENEALOGY-B-" + suffix,
                        "ORW-FINAL-" + suffix), second.finishedBinId(), REPORT_DATE);

        ProductionLotIdentity source = new ProductionLotIdentity(first.componentSkuId(), TrackingPolicy.LOT,
                first.componentLotCode(), null);
        Instant asOf = Instant.parse("2030-07-01T10:00:00Z");
        ProductionGenealogySnapshot snapshot = genealogy.beginForwardTrace(ADMIN, ENTITY_ID, source, asOf);
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, snapshot.completeness());
        assertEquals(2, snapshot.total());
        assertEquals(BigDecimal.ZERO, onHand(first.sourceBinId(), first.componentSkuId()));
        assertEquals(BigDecimal.ZERO, onHand(first.finishedBinId(), first.finishedSkuId()));

        ProductionGenealogyPage firstPage = genealogy.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 0, 1);
        ProductionGenealogyPage secondPage = genealogy.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 1, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertFalse(secondPage.hasNext());
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, firstPage.completeness());
        ProductionGenealogyLink rawToSubassembly = firstPage.entries().getFirst();
        ProductionGenealogyLink subassemblyToFinished = secondPage.entries().getFirst();
        assertEquals(first.run().id(), rawToSubassembly.productionRunId());
        assertEquals(first.run().lines().getFirst().movementId(), rawToSubassembly.inputMovementId());
        assertEquals(firstOutput.finishedOutputPosting().orElseThrow().inventoryMovementId(),
                rawToSubassembly.outputMovementId());
        assertEquals("ORW-SUB-" + suffix, rawToSubassembly.outputIdentity().batchCode());
        assertEquals(WorkOrderState.IN_PROGRESS, rawToSubassembly.workOrderState());
        assertEquals(second.run().id(), subassemblyToFinished.productionRunId());
        assertEquals(second.run().lines().getFirst().movementId(), subassemblyToFinished.inputMovementId());
        assertEquals(secondOutput.finishedOutputPosting().orElseThrow().inventoryMovementId(),
                subassemblyToFinished.outputMovementId());
        assertEquals("ORW-FINAL-" + suffix, subassemblyToFinished.outputIdentity().batchCode());

        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("output-report-workflow").toAbsolutePath()
                + ";LOCK_TIMEOUT=10000";
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(ProductionRunTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl, "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false")
                .run()) {
            ProductionGenealogyService restartedReader = restarted.getBean(ProductionGenealogyService.class);
            assertEquals(firstPage, restartedReader.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 0, 1));
            assertEquals(secondPage, restartedReader.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 1, 1));
        }

        ProductionGenealogySnapshot beforeProduction = genealogy.beginForwardTrace(ADMIN, ENTITY_ID, source,
                Instant.parse("2030-07-01T09:59:59Z"));
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, beforeProduction.completeness());
        assertEquals(0, beforeProduction.total());
        ProductionGenealogySnapshot absentLot = genealogy.beginForwardTrace(ADMIN, ENTITY_ID,
                new ProductionLotIdentity(first.componentSkuId(), TrackingPolicy.LOT, "ORW-MISSING-" + suffix, null),
                asOf);
        assertEquals(ProductionGenealogyCompleteness.UNAVAILABLE, absentLot.completeness());
        long bulkSkuId = product("BULK");
        ProductionGenealogySnapshot bulk = genealogy.beginForwardTrace(ADMIN, ENTITY_ID,
                new ProductionLotIdentity(bulkSkuId, TrackingPolicy.BULK, null, null), asOf);
        assertEquals(ProductionGenealogyCompleteness.UNTRACEABLE, bulk.completeness());
        assertThrows(SecurityException.class, () -> genealogy.tracePage(
                new Actor("unknown-viewer-" + suffix, Actor.Role.VIEWER), ENTITY_ID,
                snapshot.snapshotToken(), 0, 1));
        assertEquals(1, jdbc.update("UPDATE workflow_finished_output_posting SET inventory_movement_id = ? "
                        + "WHERE entity_id = ? AND output_event_id = ?", 999_999_999L, ENTITY_ID,
                firstOutput.report().id()));
        ProductionGenealogySnapshot missingEvidence = genealogy.beginForwardTrace(ADMIN, ENTITY_ID, source, asOf);
        assertEquals(ProductionGenealogyCompleteness.INCOMPLETE, missingEvidence.completeness());
        assertEquals(0, missingEvidence.total());
        assertEquals(firstPage, genealogy.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 0, 1));
    }

    /** Captures actual Workflow/Inventory owner evidence and reloads the immutable Quality report after restart. */
    @Test
    @Order(1)
    void qualityRecallCapturesRealProductionEvidenceAndSurvivesApplicationRestart() {
        Fixture fixture = fixture("4", "4", "2.00", "48.0000", "25.0000", "60",
                TrackingPolicy.LOT, TrackingPolicy.LOT, "ORW-RECALL-RAW-" + suffix);
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodLotRequest(fixture, "ORW-RECALL-RUN-" + suffix, "ORW-RECALL-FG-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);

        Instant asOf = Instant.parse("2030-07-01T10:00:00Z");
        String deliveryToken = "ORW-RECALL-DELIVERY-" + suffix;
        long trackingHighWatermark = 50;
        org.mockito.Mockito.when(fulfillment.openDeliveredEvidenceSnapshot(ADMIN, ENTITY_ID, asOf))
                .thenReturn(new FulfillmentDeliveryEvidenceSnapshot(ENTITY_ID, asOf,
                        trackingHighWatermark, deliveryToken));
        org.mockito.Mockito.when(fulfillment.searchDeliveredEvidence(
                        org.mockito.ArgumentMatchers.eq(ADMIN), org.mockito.ArgumentMatchers.eq(ENTITY_ID),
                        org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq(deliveryToken),
                        org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(100)))
                .thenAnswer(invocation -> new DeliveredShipmentEvidencePage(ENTITY_ID,
                        invocation.getArgument(2), invocation.getArgument(3), null, asOf, trackingHighWatermark,
                        deliveryToken, invocation.getArgument(6), 100, 0, false,
                        DeliveredEvidenceCompleteness.COMPLETE, List.of()));

        QualityRecallSourceIdentity source = new QualityRecallSourceIdentity(fixture.componentSkuId(),
                QualityRecallIdentityType.LOT, fixture.componentLotCode(), null);
        QualityRecallReport report = qualityRecallReports.createReport(ADMIN, ENTITY_ID,
                "ORW-RECALL-" + suffix, new QualityRecallRequest(source, "Trace production output impact"));
        assertTrue(report.evidence().complete());
        assertEquals(QualityRecallEvidenceCompleteness.COMPLETE,
                report.evidence().sources().stream().filter(row -> row.source()
                        == QualityRecallSource.PRODUCTION_GENEALOGY)
                        .findFirst().orElseThrow().completeness());
        assertEquals(1, report.evidence().genealogy().size());
        assertTrue(report.evidence().inventory().stream().anyMatch(row ->
                row.movementId() == fixture.run().lines().getFirst().movementId()));

        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("output-report-workflow").toAbsolutePath()
                + ";LOCK_TIMEOUT=10000";
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(ProductionRunTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl, "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false")
                .run()) {
            QualityRecallReportService restartedReports = restarted.getBean(QualityRecallReportService.class);
            assertEquals(report, restartedReports.report(ADMIN, ENTITY_ID, report.id()));
        }
    }

    /** Keeps both upstream branches when one source lot converges into a shared finished lot. */
    @Test
    @Order(1)
    void preservesBothPathsWhenProductionInputsConverge() {
        String rawLot = "ORW-CONVERGE-RAW-" + suffix;
        Fixture branchA = fixture("4", "4", "5", "2.00", "48.0000", "25.0000", "60",
                TrackingPolicy.LOT, TrackingPolicy.LOT, rawLot);
        WorkflowOutputReportResult branchAOutput = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                branchA.workOrder().id(),
                goodLotRequest(branchA, "ORW-CNV-A-" + suffix, "ORW-CNV-SUBA-" + suffix),
                branchA.finishedBinId(), REPORT_DATE);
        assertEquals(BigDecimal.ONE, onHand(branchA.sourceBinId(), branchA.componentSkuId()));
        Fixture branchB = fixtureUsingComponent(branchA.componentSkuId(), branchA.sourceBinId(), rawLot,
                TrackingPolicy.LOT);
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, branchB.workOrder().id(),
                goodLotRequest(branchB, "ORW-CNV-B-" + suffix, "ORW-CNV-SUBB-" + suffix),
                branchB.finishedBinId(), REPORT_DATE);
        assertEquals(branchA.finishedSkuId(), branchAOutput.finishedOutputPosting().orElseThrow()
                .lines().getFirst().skuId());
        assertEquals(BigDecimal.ONE, onHand(branchA.finishedBinId(), branchA.finishedSkuId()));
        assertEquals(BigDecimal.ONE, onHand(branchB.finishedBinId(), branchB.finishedSkuId()));
        Fixture converged = fixtureUsingComponents(branchA, branchB,
                "ORW-CNV-SUBA-" + suffix, "ORW-CNV-SUBB-" + suffix);
        WorkflowOutputReportResult finalOutput = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                converged.workOrder().id(), goodLotRequestForAllInputs(converged,
                        "ORW-CNV-FINAL-" + suffix, "ORW-CNV-FINAL-" + suffix),
                converged.finishedBinId(), REPORT_DATE);
        Fixture downstream = fixtureUsingComponent(converged.finishedSkuId(), converged.finishedBinId(),
                "ORW-CNV-FINAL-" + suffix, TrackingPolicy.LOT);
        WorkflowOutputReportResult downstreamOutput = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                downstream.workOrder().id(), goodLotRequest(downstream, "ORW-CNV-DOWN-" + suffix,
                        "ORW-CNV-DOWNSTREAM-" + suffix), downstream.finishedBinId(), REPORT_DATE);

        ProductionLotIdentity source = new ProductionLotIdentity(branchA.componentSkuId(), TrackingPolicy.LOT,
                rawLot, null);
        ProductionGenealogySnapshot snapshot = genealogy.beginForwardTrace(ADMIN, ENTITY_ID, source,
                Instant.parse("2030-07-01T10:00:00Z"));
        ProductionGenealogyPage page = genealogy.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 0, 100);
        List<ProductionGenealogyLink> finalLinks = page.entries().stream()
                .filter(link -> link.outputIdentity().batchCode().equals("ORW-CNV-FINAL-" + suffix)).toList();
        List<ProductionGenealogyLink> downstreamLinks = page.entries().stream()
                .filter(link -> link.outputIdentity().batchCode().equals("ORW-CNV-DOWNSTREAM-" + suffix)).toList();
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, snapshot.completeness());
        assertEquals(5, snapshot.total());
        assertEquals(5, page.entries().stream().distinct().count());
        assertEquals(2, finalLinks.size());
        assertEquals(1, finalLinks.stream().map(ProductionGenealogyLink::outputMovementId).distinct().count());
        assertEquals(2, finalLinks.stream().map(ProductionGenealogyLink::inputMovementId).distinct().count());
        assertEquals(finalOutput.finishedOutputPosting().orElseThrow().inventoryMovementId(),
                finalLinks.getFirst().outputMovementId());
        assertEquals(1, downstreamLinks.size());
        assertEquals(downstreamOutput.finishedOutputPosting().orElseThrow().inventoryMovementId(),
                downstreamLinks.getFirst().outputMovementId());
        assertFalse(page.hasNext());
    }

    /** Follows an exact serial input through its actual issue line into a posted output lot. */
    @Test
    @Order(1)
    void tracesExactSerialInputThroughProductionAllocation() {
        String serial = "ORW-SERIAL-" + suffix;
        Fixture fixture = fixture("1", "1", "2.00", "48.0000", "25.0000", "60",
                TrackingPolicy.LOT, TrackingPolicy.SERIAL, serial);
        WorkflowOutputReportResult output = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), goodLotRequest(fixture, "ORW-SERIAL-OUTPUT-" + suffix,
                        "ORW-SERIAL-LOT-" + suffix), fixture.finishedBinId(), REPORT_DATE);

        ProductionLotIdentity source = new ProductionLotIdentity(fixture.componentSkuId(),
                TrackingPolicy.SERIAL, null, serial);
        ProductionGenealogySnapshot snapshot = genealogy.beginForwardTrace(ADMIN, ENTITY_ID, source,
                Instant.parse("2030-07-01T10:00:00Z"));
        ProductionGenealogyLink link = genealogy.tracePage(ADMIN, ENTITY_ID, snapshot.snapshotToken(), 0, 100)
                .entries().getFirst();
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, snapshot.completeness());
        assertEquals(1, snapshot.total());
        assertEquals(serial, link.inputIdentity().serialCode());
        assertEquals(serial, link.inputIdentity().batchCode());
        assertEquals(fixture.run().lines().getFirst().movementId(), link.inputMovementId());
        assertEquals(fixture.run().recordedAt(), link.productionRunRecordedAt());
        assertEquals(output.finishedOutputPosting().orElseThrow().inventoryMovementId(), link.outputMovementId());
    }

    /** Clears any injected owner failure before the next test. */
    @AfterEach
    void clearFault() {
        ProductionRunTestApplication.clearFault();
    }

    /** Verifies material, operation-cost, and output disposition postings through the Accounting owner. */
    @Test
    @Order(1)
    void postsWipAndOutputJournalsFromAcceptedSourcesAndReplaysExactly() {
        Fixture fixture = reconciliationFixture();
        OutputReportRequest request = eur82Request(fixture, "ORW-POST-" + suffix);
        assertAccountBalance(AccountRole.WORK_IN_PROGRESS, "50.00", "0.00");

        WorkflowOutputReportResult result = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        long movementId = fixture.run().lines().getFirst().movementId();
        JournalEntry material = sourceJournal("MFG-WIP-MATERIAL", "MOVEMENT:" + movementId);
        ProductionCostAllocation laborAllocation = allocation(fixture, CostKind.LABOR);
        ProductionCostAllocation overheadAllocation = allocation(fixture, CostKind.OVERHEAD);
        JournalEntry labor = sourceJournal("MFG-WIP-LABOR",
                "LABOR-ALLOCATION:" + laborAllocation.allocationId());
        JournalEntry laborOverhead = sourceJournal("MFG-WIP-OVERHEAD",
                "OVERHEAD-ALLOCATION:" + overheadAllocation.allocationId());
        JournalEntry output = sourceJournal("MFG-WIP-OUTPUT", "OUTPUT-REPORT:" + result.report().id());

        assertEquals(new BigDecimal("54.00"), result.report().lines().getFirst().acceptedValue().orElseThrow().amount());
        assertJournalLine(material, AccountRole.WORK_IN_PROGRESS, "50.00", "0.00");
        assertJournalLine(material, AccountRole.INVENTORY, "0.00", "50.00");
        assertJournalLine(labor, AccountRole.WORK_IN_PROGRESS, "24.00", "0.00");
        assertJournalLine(labor, AccountRole.PAYROLL_EXPENSE, "0.00", "24.00");
        assertJournalLine(laborOverhead, AccountRole.WORK_IN_PROGRESS, "8.00", "0.00");
        assertJournalLine(laborOverhead, AccountRole.EXPENSE, "0.00", "8.00");
        assertJournalLine(output, AccountRole.INVENTORY, "54.00", "0.00");
        assertJournalLine(output, AccountRole.PRODUCTION_SCRAP_EXPENSE, "18.00", "0.00");
        assertJournalLine(output, AccountRole.WORK_IN_PROGRESS, "0.00", "72.00");
        assertAccountBalance(AccountRole.WORK_IN_PROGRESS, "10.00", "0.00");
        assertAccountBalance(AccountRole.INVENTORY, "4.00", "0.00");
        assertAccountBalance(AccountRole.PRODUCTION_SCRAP_EXPENSE, "18.00", "0.00");
        assertAccountBalance(AccountRole.PAYROLL_EXPENSE, "0.00", "0.00");
        assertAccountBalance(AccountRole.EXPENSE, "0.00", "0.00");
        JournalEntry recognizedCosts = sourceJournal("ORW-COST-SOURCE", "OP-COSTS-" + suffix);
        assertJournalLine(recognizedCosts, AccountRole.PAYROLL_EXPENSE, "24.00", "0.00");
        assertJournalLine(recognizedCosts, AccountRole.EXPENSE, "8.00", "0.00");
        assertEquals(1, count("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ? "
                + "AND source_reference = ?", ENTITY_ID, "MFG-WIP-MATERIAL", "MOVEMENT:" + movementId));

        WorkflowOutputReportResult replay = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        assertEquals(result, replay);
        assertEquals(material.id(), sourceJournal("MFG-WIP-MATERIAL", "MOVEMENT:" + movementId).id());
        assertEquals(output.id(), sourceJournal("MFG-WIP-OUTPUT", "OUTPUT-REPORT:" + result.report().id()).id());
        assertEquals(1, count("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ? "
                + "AND source_reference = ?", ENTITY_ID, "MFG-WIP-OUTPUT", "OUTPUT-REPORT:" + result.report().id()));
    }

    /** A source-provenance event alone cannot authorize a WIP material return. */
    @Test
    @Order(1)
    void sourceEventDoesNotAuthorizeWipReturn() {
        Fixture fixture = fixture();
        var sourceLine = fixture.run().lines().getFirst();
        InventoryWipSourceResolution source = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                sourceLine.movementId(), sourceLine.movementLineNumber());

        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, source.workflowEventId(), sourceLine.movementId(), sourceLine.movementLineNumber(),
                "RETURN", "a".repeat(64)));
    }

    /** Posts two good units, returns one unit to stock and one to scrap, and retains one unit in WIP. */
    @Test
    @Order(1)
    void returnsUnusedMaterialAndPreservesSourceCostForLaterOutput() {
        Fixture fixture = fixture("5", "5", "10.00", "0", "0", "60");
        long movementId = fixture.run().lines().getFirst().movementId();
        WorkflowOutputReportResult output = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), goodTwoUnitRequest(fixture, "ORW-RETURN-OUTPUT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        BigDecimal inventoryValueBeforeReturns = inventory.valuation(ADMIN, ENTITY_ID, null).totalValue();
        WipMaterialReturnResult restocked = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "ORW-RETURN-STOCK-" + suffix, "1", true));
        WipMaterialReturnResult scrapped = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "ORW-RETURN-SCRAP-" + suffix, "1", false));

        assertEquals(WipMaterialReturnResult.EVENT_KIND, restocked.eventKind());
        assertEquals(WipMaterialReturnResult.EVENT_KIND, scrapped.eventKind());
        assertEquals(new BigDecimal("10.00"), restocked.allocatedSourceCost());
        assertEquals(new BigDecimal("10.00"), scrapped.allocatedSourceCost());
        assertNotNull(restocked.journalId());
        assertNotNull(scrapped.journalId());
        assertJournalLine(accounting.journal(ADMIN, ENTITY_ID, restocked.journalId()),
                AccountRole.INVENTORY, "10.00", "0.00");
        assertJournalLine(accounting.journal(ADMIN, ENTITY_ID, restocked.journalId()),
                AccountRole.WORK_IN_PROGRESS, "0.00", "10.00");
        assertJournalLine(accounting.journal(ADMIN, ENTITY_ID, scrapped.journalId()),
                AccountRole.PRODUCTION_SCRAP_EXPENSE, "10.00", "0.00");
        assertJournalLine(accounting.journal(ADMIN, ENTITY_ID, scrapped.journalId()),
                AccountRole.WORK_IN_PROGRESS, "0.00", "10.00");
        assertEquals(new BigDecimal("1"), onHand(fixture.sourceBinId(), fixture.componentSkuId()));
        assertEquals(inventoryValueBeforeReturns.add(new BigDecimal("10.00")),
                inventory.valuation(ADMIN, ENTITY_ID, null).totalValue());
        assertTrue(output.finishedOutputPosting().isPresent());
        assertEquals(3, count("SELECT COUNT(*) FROM inventory_wip_disposition_event WHERE entity_id = ? "
                + "AND issue_movement_id = ?", ENTITY_ID, movementId));
        assertEquals(2, count("SELECT COUNT(*) FROM workflow_wip_material_return_event WHERE entity_id = ? "
                + "AND issue_movement_id = ?", ENTITY_ID, movementId));
        assertEquals(2, count("SELECT COUNT(*) FROM workflow_wip_material_return_posting WHERE entity_id = ? "
                + "AND source_movement_id IN (SELECT movement_id FROM inventory_wip_disposition_event "
                + "WHERE entity_id = ? AND issue_movement_id = ? AND kind = 'RETURN')",
                ENTITY_ID, ENTITY_ID, movementId));
        assertEquals(new BigDecimal("40.00"), allocationCostForMovement(movementId));
        assertEquals(new BigDecimal("4.000000"), decimal("SELECT cumulative_quantity FROM "
                + "inventory_wip_disposition_state WHERE entity_id = ? AND issue_movement_id = ? "
                + "AND issue_line_number = ?", ENTITY_ID, movementId,
                fixture.run().lines().getFirst().movementLineNumber()));
        assertEquals(new BigDecimal("10.00"), inventory.movement(ADMIN, ENTITY_ID, movementId)
                .lines().getFirst().extendedCost().subtract(allocationCostForMovement(movementId)));
        assertEquals(new BigDecimal("2"), onHand(fixture.finishedBinId(), fixture.finishedSkuId()));
        assertAccountBalance(AccountRole.WORK_IN_PROGRESS, "10.00", "0.00");
        assertEquals(new BigDecimal("1"), onHand(fixture.sourceBinId(), fixture.componentSkuId()));
    }

    /** Production and return events retain one shared source quantity/cents stream in either committed order. */
    @Test
    @Order(1)
    void productionAndReturnAllocateTheSameCumulativeCentInEitherOrder() {
        Fixture productionFirst = fixture("2", "2", "0.005", "0", "0", "60");
        InventoryWipDispositionEvent firstProduction = recordProductionDisposition(productionFirst, "a".repeat(64));
        WipMaterialReturnResult laterReturn = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(productionFirst, "ORW-CENT-RETURN-A-" + suffix, "1", true));
        assertEquals(new BigDecimal("0.01"), firstProduction.allocatedSourceCost());
        assertEquals(new BigDecimal("0.00"), laterReturn.allocatedSourceCost());
        assertNull(laterReturn.journalId());
        assertEquals(new BigDecimal("0.01"), firstProduction.allocatedSourceCost()
                .add(laterReturn.allocatedSourceCost()));
        assertEquals(2, laterReturn.inventoryDisposition().sequence());

        Fixture returnFirst = fixture("2", "2", "0.005", "0", "0", "60");
        WipMaterialReturnResult firstReturn = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(returnFirst, "ORW-CENT-RETURN-B-" + suffix, "1", true));
        InventoryWipDispositionEvent laterProduction = recordProductionDisposition(returnFirst, "b".repeat(64));
        assertEquals(new BigDecimal("0.01"), firstReturn.allocatedSourceCost());
        assertEquals(new BigDecimal("0.00"), laterProduction.allocatedSourceCost());
        assertEquals(new BigDecimal("0.01"), firstReturn.allocatedSourceCost()
                .add(laterProduction.allocatedSourceCost()));
        assertEquals(2, laterProduction.sequence());
    }

    /** Canonical aliases replay the saved return, while changed payload reuse has no additional effects. */
    @Test
    @Order(1)
    void canonicalReturnAliasReplaysAndChangedPayloadConflicts() {
        Fixture fixture = fixture();
        WipMaterialReturnRequest alias = new WipMaterialReturnRequest("  orw-return-alias-" + suffix + "  ",
                fixture.run().lines().getFirst().movementId(), fixture.run().lines().getFirst().movementLineNumber(),
                BigDecimal.ONE, fixture.sourceBinId(), REPORT_DATE, true, "  unused component  ");
        WipMaterialReturnResult first = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID, alias);
        assertEquals(expectedReturnHash(ENTITY_ID, first.request()), first.inventoryDisposition().requestHash());
        assertEquals(first.workflowEventId(), wipSourceVerifier.authorizeWipDisposition(ADMIN, ENTITY_ID,
                first.workflowEventId(), alias.issueMovementId(), alias.issueLineNumber(), "RETURN",
                first.inventoryDisposition().requestHash()).workflowEventId());
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, first.workflowEventId(), alias.issueMovementId(), alias.issueLineNumber(), "RETURN",
                "b".repeat(64)));
        assertThrows(IllegalArgumentException.class, () -> wipSourceVerifier.authorizeWipDisposition(ADMIN,
                ENTITY_ID, first.workflowEventId(), alias.issueMovementId() + 1, alias.issueLineNumber(), "RETURN",
                first.inventoryDisposition().requestHash()));
        Snapshot committed = snapshot(fixture);
        WipMaterialReturnResult replay = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                new WipMaterialReturnRequest(alias.returnReference().strip().toUpperCase(java.util.Locale.ROOT),
                        alias.issueMovementId(), alias.issueLineNumber(), alias.baseQuantity(),
                        alias.destinationBinId(), alias.returnDate(), alias.restockable(), "unused component"));

        assertEquals(first, replay);
        assertEquals(committed, snapshot(fixture));
        assertThrows(IllegalArgumentException.class, () -> materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                new WipMaterialReturnRequest(first.request().returnReference(), alias.issueMovementId(),
                        alias.issueLineNumber(), alias.baseQuantity(), alias.destinationBinId(), alias.returnDate(),
                        alias.restockable(), "different reason")));
        assertEquals(committed, snapshot(fixture));
    }

    /** Inventory rejects cumulative returns beyond the issue and the failed event/journal/audit rolls back. */
    @Test
    @Order(1)
    void overAllocatedWipReturnHasNoWorkflowOrAccountingEffects() {
        Fixture fixture = fixture("2", "2", "1.00", "0", "0", "60");
        materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "ORW-OVER-RETURN-1-" + suffix, "1.5", true));
        Snapshot committed = snapshot(fixture);

        assertThrows(IllegalArgumentException.class, () -> materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "ORW-OVER-RETURN-2-" + suffix, "1", true)));

        assertEquals(committed, snapshot(fixture));
        assertEquals(new BigDecimal("1.5"), onHand(fixture.sourceBinId(), fixture.componentSkuId()));
    }

    /** A failed audit after the Inventory and journal writes rolls back every participant and permits retry. */
    @Test
    @Order(1)
    void returnAuditFailureRollsBackInventoryEventAndJournal() {
        Fixture fixture = fixture();
        WipMaterialReturnRequest request = materialReturnRequest(fixture, "ORW-RB-" + suffix,
                "1", true);
        Snapshot before = snapshot(fixture);
        ProductionRunTestApplication.failAfterAudit("Workflow returned WIP material " + request.returnReference());

        assertThrows(IllegalStateException.class,
                () -> materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID, request));

        assertEquals(before, snapshot(fixture));
        assertEquals(BigDecimal.ZERO, onHand(fixture.sourceBinId(), fixture.componentSkuId()));
        ProductionRunTestApplication.clearFault();
        WipMaterialReturnResult retry = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID, request);
        assertEquals(new BigDecimal("2.00"), retry.allocatedSourceCost());
    }

    /** WIP returns require an administrator and cannot resolve another entity's source line. */
    @Test
    @Order(1)
    void rejectsUnauthorizedAndForeignEntityWipReturn() {
        Fixture fixture = fixture();
        WipMaterialReturnRequest request = materialReturnRequest(fixture, "ORW-RETURN-DENIED-" + suffix,
                "1", true);
        Actor viewer = new Actor("viewer-" + suffix, Actor.Role.VIEWER);
        platform.createLegalEntity(ADMIN, "ORW-FOREIGN-" + suffix, "Foreign WIP return test " + suffix, "EUR");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("ORW-FOREIGN-" + suffix)).findFirst().orElseThrow().id();
        Snapshot before = snapshot(fixture);

        assertThrows(SecurityException.class,
                () -> materialReturnWorkflow.returnWipMaterial(viewer, ENTITY_ID, request));
        assertThrows(IllegalArgumentException.class,
                () -> materialReturnWorkflow.returnWipMaterial(ADMIN, foreignEntityId, request));
        assertEquals(before, snapshot(fixture));
    }


    /** A remapped WIP control account cannot split one work order's source and output postings. */
    @Test
    @Order(1)
    void rejectsWipAccountRemapForAnExistingWorkOrder() {
        Fixture fixture = reconciliationFixture();
        OutputReportRequest request = eur82Request(fixture, "ORW-REMAP-" + suffix);
        long remappedWip = accounting.createAccount(ADMIN, ENTITY_ID, "ORW-" + suffix + "-ALT-WIP",
                "Output Workflow alternate WIP " + suffix, AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.WORK_IN_PROGRESS, remappedWip);
        Snapshot before = snapshot(fixture);

        assertThrows(IllegalArgumentException.class, () -> outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE));
        assertEquals(before, snapshot(fixture));
    }

    /** Allocates only GOOD output, preserves scrap/rework and residual cost evidence, and replays without effects. */
    @Test
    @Order(1)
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
    @Order(1)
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
    @Order(1)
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

    /** A committed output-report retry returns its saved journals after the posting period is closed. */
    @Test
    @Order(2)
    void exactOutputReportRetryReusesSavedJournalsAfterPeriodClose() {
        Fixture fixture = reconciliationFixture();
        OutputReportRequest request = eur82Request(fixture, "ORW-CLOSED-RETRY-" + suffix);
        WorkflowOutputReportResult result = outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request, fixture.finishedBinId(), REPORT_DATE);
        JournalEntry material = sourceJournal("MFG-WIP-MATERIAL",
                "MOVEMENT:" + fixture.run().lines().getFirst().movementId());
        JournalEntry output = sourceJournal("MFG-WIP-OUTPUT", "OUTPUT-REPORT:" + result.report().id());
        Fixture returnFixture = fixture("4", "4", "2.00", "0", "0", "60");
        WipMaterialReturnRequest returnRequest = materialReturnRequest(returnFixture,
                "ORW-RETURN-CLOSED-" + suffix, "1", false);
        WipMaterialReturnResult returnResult = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                returnRequest);
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals("ORW-FY30")).findFirst().orElseThrow().id();
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        Snapshot committed = snapshot(fixture);
        Snapshot committedReturn = snapshot(returnFixture);

        assertEquals(result, outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(), request,
                fixture.finishedBinId(), REPORT_DATE));
        assertEquals(committed, snapshot(fixture));
        assertEquals(returnResult, materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID, returnRequest));
        assertEquals(committedReturn, snapshot(returnFixture));
        assertThrows(IllegalArgumentException.class, () -> materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                new WipMaterialReturnRequest(returnRequest.returnReference(), returnRequest.issueMovementId(),
                        returnRequest.issueLineNumber(), new BigDecimal("2"), returnRequest.destinationBinId(),
                        returnRequest.returnDate(), returnRequest.restockable(), returnRequest.reason())));
        assertEquals(committedReturn, snapshot(returnFixture));
        assertEquals(material.id(), sourceJournal("MFG-WIP-MATERIAL",
                "MOVEMENT:" + fixture.run().lines().getFirst().movementId()).id());
        assertEquals(output.id(), sourceJournal("MFG-WIP-OUTPUT", "OUTPUT-REPORT:" + result.report().id()).id());
    }

    /** Completes only after good, scrap, rework and residual material values reconcile to the posted WIP balance. */
    @Test
    @Order(1)
    void completionReconcilesPendingReworkAndResidualMaterialBeforeManufacturingTransition() {
        Fixture fixture = fixture("4", "4", "2.00", "48.0000", "25.0000", "60");
        OutputReportRequest request = scrapAndReworkRequest(fixture, "ORW-CLOSE-REWORK-" + suffix);
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(), request,
                fixture.finishedBinId(), REPORT_DATE);

        ProductionCompletionResult result = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), new ProductionCompletionRequest("CLOSE-" + suffix));

        assertEquals(WorkOrderState.COMPLETED, result.completedWorkOrder().state());
        assertEquals(1, result.productionRunCount());
        assertEquals(1, result.outputReportCount());
        assertEquals(new BigDecimal("8.00"), result.sourceMaterialCost());
        assertEquals(new BigDecimal("4.00"), result.productionMaterialCost());
        assertEquals(new BigDecimal("4.00"), result.residualMaterialCost());
        assertEquals(new BigDecimal("32.00"), result.scrapOutputCost());
        assertEquals(new BigDecimal("32.00"), result.pendingReworkCost());
        assertEquals(new BigDecimal("36.00"), result.finalWorkInProgressCost());
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_production_completion "
                + "WHERE entity_id = ? AND work_order_id = ?", ENTITY_ID, fixture.workOrder().id()));
    }

    /** Reconciles both physical return outcomes with report consumption and accepted output value. */
    @Test
    @Order(1)
    void completionReconcilesRestockableAndNonrestockableReturns() {
        Fixture fixture = fixture();
        WipMaterialReturnResult restocked = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "RET-R-" + suffix, "1", true));
        WipMaterialReturnResult scrapped = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "RET-S-" + suffix, "1", false));
        OutputReportRequest reportRequest = goodTwoUnitRequest(fixture, "ORW-CLOSE-GOOD-" + suffix);
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(), reportRequest,
                fixture.finishedBinId(), REPORT_DATE);

        ProductionCompletionResult result = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), new ProductionCompletionRequest("CLOSE-RET-" + suffix));

        assertEquals(2, result.returnCount());
        assertEquals(new BigDecimal("8.00"), result.sourceMaterialCost());
        assertEquals(new BigDecimal("4.00"), result.productionMaterialCost());
        assertEquals(new BigDecimal("4.00"), result.returnMaterialCost());
        assertEquals(BigDecimal.ZERO.setScale(2), result.residualMaterialCost());
        assertEquals(new BigDecimal("64.00"), result.goodOutputCost());
        assertEquals(BigDecimal.ZERO.setScale(2), result.finalWorkInProgressCost());
        assertEquals(1, restocked.inventoryDisposition().sequence());
        assertEquals(2, scrapped.inventoryDisposition().sequence());
    }

    /** Exact close and return retries are stable; new return identities and changed close-key reuse are rejected. */
    @Test
    @Order(1)
    void completionRetriesAreStableAndRejectNewReturnsAfterClose() {
        Fixture fixture = fixture();
        WipMaterialReturnRequest returnRequest = materialReturnRequest(fixture,
                "RET-RETRY-" + suffix, "1", true);
        WipMaterialReturnResult returnResult = materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                returnRequest);
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodTwoUnitRequest(fixture, "ORW-CLOSE-RETRY-REPORT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        ProductionCompletionRequest closeRequest = new ProductionCompletionRequest("CLOSE-RETRY-" + suffix);
        ProductionCompletionResult result = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), closeRequest);
        Snapshot committed = snapshot(fixture);
        long auditsAfterClose = count("SELECT COUNT(*) FROM organization_audit");

        assertEquals(result, completionWorkflow.completeWorkOrder(secondAdmin, ENTITY_ID,
                fixture.workOrder().id(), closeRequest));
        assertEquals(returnResult, materialReturnWorkflow.returnWipMaterial(secondAdmin, ENTITY_ID, returnRequest));
        assertThrows(IllegalArgumentException.class, () -> outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), goodTwoUnitRequest(fixture, "ORW-CLOSE-LATE-OUTPUT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE));
        assertThrows(IllegalStateException.class, () -> materialReturnWorkflow.returnWipMaterial(ADMIN, ENTITY_ID,
                materialReturnRequest(fixture, "RET-LATE-" + suffix, "1", true)));
        assertThrows(IllegalStateException.class, () -> production.reverseConfirmation(ADMIN, ENTITY_ID,
                fixture.costs().getFirst().confirmationId(), "REV-C-" + suffix, "Work order is completed"));
        assertEquals(committed, snapshot(fixture));
        assertEquals(auditsAfterClose, count("SELECT COUNT(*) FROM organization_audit"));

        Fixture differentWorkOrder = fixture();
        assertThrows(IllegalArgumentException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                differentWorkOrder.workOrder().id(), closeRequest));
        assertEquals(0, count("SELECT COUNT(*) FROM workflow_production_completion "
                + "WHERE entity_id = ? AND work_order_id = ?", ENTITY_ID, differentWorkOrder.workOrder().id()));
    }

    /** No-output and unrouted work orders remain in progress and create no close evidence. */
    @Test
    @Order(1)
    void completionRejectsMissingOutputAndUnroutedWorkOrdersWithoutEffects() {
        Fixture routed = fixture();
        Snapshot beforeRoutedClose = snapshot(routed);
        Actor viewer = new Actor("viewer-close-" + suffix, Actor.Role.VIEWER);
        assertThrows(SecurityException.class, () -> completionWorkflow.completeWorkOrder(viewer, ENTITY_ID,
                routed.workOrder().id(), new ProductionCompletionRequest("CLOSE-VW-" + suffix)));
        assertEquals(beforeRoutedClose, snapshot(routed));
        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                routed.workOrder().id(), new ProductionCompletionRequest("CLOSE-NO-" + suffix)));
        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                routed.workOrder().id()).state());
        assertEquals(beforeRoutedClose, snapshot(routed));

        Fixture unrouted = fixtureWithoutRouting();
        Snapshot beforeUnroutedClose = snapshot(unrouted);
        assertTrue(unrouted.workOrder().operations().isEmpty());
        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                unrouted.workOrder().id(), new ProductionCompletionRequest("CLOSE-NR-" + suffix)));
        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                unrouted.workOrder().id()).state());
        assertEquals(beforeUnroutedClose, snapshot(unrouted));
    }

    /** Zero-cost operation confirmations still require a real report; reversed confirmations remain unconfirmed. */
    @Test
    @Order(1)
    void zeroMinuteAndUnconfirmedOrdersRequireActualOutputBeforeClose() {
        Fixture zeroMinute = fixture("4", "4", "2.00", "48.0000", "25.0000", "0");
        assertTrue(zeroMinute.costs().stream().allMatch(cost -> cost.amount().signum() == 0));
        Snapshot beforeNoOutput = snapshot(zeroMinute);
        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                zeroMinute.workOrder().id(), new ProductionCompletionRequest("CLOSE-ZM-" + suffix)));
        assertEquals(beforeNoOutput, snapshot(zeroMinute));

        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, zeroMinute.workOrder().id(),
                goodTwoUnitRequest(zeroMinute, "ORW-ZERO-MINUTE-REPORT-" + suffix),
                zeroMinute.finishedBinId(), REPORT_DATE);
        ProductionCompletionResult zeroMinuteResult = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                zeroMinute.workOrder().id(), new ProductionCompletionRequest("CLOSE-ZM-" + suffix));
        assertEquals(new BigDecimal("4.00"), zeroMinuteResult.goodOutputCost());
        assertEquals(new BigDecimal("4.00"), zeroMinuteResult.finalWorkInProgressCost());

        Fixture unconfirmed = fixture();
        production.reverseConfirmation(ADMIN, ENTITY_ID, unconfirmed.costs().getFirst().confirmationId(),
                "REV-U-" + suffix, "Confirmations reversed before output");
        Snapshot beforeUnconfirmedClose = snapshot(unconfirmed);
        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                unconfirmed.workOrder().id(), new ProductionCompletionRequest("CLOSE-UC-" + suffix)));
        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                unconfirmed.workOrder().id()).state());
        assertEquals(beforeUnconfirmedClose, snapshot(unconfirmed));
    }

    /** A valid report cannot hide an unconfirmed frozen routing operation or leave partial close effects. */
    @Test
    @Order(1)
    void unconfirmedRoutedOperationRejectsCloseAfterARealOutputReport() {
        Fixture fixture = fixtureWithUnconfirmedOperation();
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodTwoUnitRequest(fixture, "ORW-UNCONFIRMED-REPORT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        Snapshot before = snapshot(fixture);

        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), new ProductionCompletionRequest("CLOSE-UNC-" + suffix)));

        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id()).state());
        assertEquals(before, snapshot(fixture));
    }

    /** A mismatched durable report link fails before completion, accounting or audit writes. */
    @Test
    @Order(1)
    void conflictingReportLinkEvidenceRejectsCloseWithoutEffects() {
        Fixture fixture = fixture();
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodTwoUnitRequest(fixture, "ORW-CONFLICT-REPORT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        jdbc.update("UPDATE workflow_output_report_link SET report_request_fingerprint = ? "
                        + "WHERE entity_id = ? AND work_order_id = ?", "0".repeat(64), ENTITY_ID,
                fixture.workOrder().id());
        Snapshot before = snapshot(fixture);

        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), new ProductionCompletionRequest("CLOSE-CONFLICT-" + suffix)));

        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id()).state());
        assertEquals(before, snapshot(fixture));
    }

    /** A failure after the Workflow close audit rolls back the Manufacturing state and persisted result together. */
    @Test
    @Order(1)
    void completionAuditFailureRollsBackStateAndAllowsExactRetry() {
        Fixture fixture = fixture();
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodTwoUnitRequest(fixture, "ORW-CLOSE-ROLLBACK-REPORT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        Snapshot before = snapshot(fixture);
        ProductionCompletionRequest request = new ProductionCompletionRequest("CLOSE-RB-" + suffix);

        ProductionRunTestApplication.failAfterAudit("Workflow completed production work order");
        assertThrows(IllegalStateException.class, () -> completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request));
        ProductionRunTestApplication.clearFault();

        assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id()).state());
        assertEquals(before, snapshot(fixture));
        ProductionCompletionResult retry = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request);
        assertEquals(WorkOrderState.COMPLETED, retry.completedWorkOrder().state());
    }

    /** Entity locking serializes both orders: a committed report precedes close, or an early close is rejected. */
    @Test
    @Order(1)
    void outputAndCompletionCommandsSerializeInBothOrders() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Fixture outputFirst = fixture();
            OutputReportRequest firstReport = goodTwoUnitRequest(outputFirst, "ORW-RACE-OUT-FIRST-" + suffix);
            ProductionCompletionRequest firstClose = new ProductionCompletionRequest("CLOSE-O1-" + suffix);
            AtomicReference<Future<ProductionCompletionResult>> closeAfterOutput = new AtomicReference<>();
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                lockEntityForTest();
                CountDownLatch closeStarted = new CountDownLatch(1);
                closeAfterOutput.set(executor.submit(() -> {
                    closeStarted.countDown();
                    return completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                            outputFirst.workOrder().id(), firstClose);
                }));
                await(closeStarted);
                outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, outputFirst.workOrder().id(), firstReport,
                        outputFirst.finishedBinId(), REPORT_DATE);
            });
            ProductionCompletionResult outputFirstResult = closeAfterOutput.get().get(10, TimeUnit.SECONDS);
            assertEquals(WorkOrderState.COMPLETED, outputFirstResult.completedWorkOrder().state());

            Fixture closeAttemptFirst = fixture();
            OutputReportRequest lateReport = goodTwoUnitRequest(closeAttemptFirst,
                    "ORW-RACE-CLOSE-OUT-SECOND-" + suffix);
            ProductionCompletionRequest earlyClose = new ProductionCompletionRequest("CLOSE-C0-" + suffix);
            AtomicReference<Future<WorkflowOutputReportResult>> outputAfterCloseAttempt = new AtomicReference<>();
            CountDownLatch outputStarted = new CountDownLatch(1);
            assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockEntityForTest();
                        outputAfterCloseAttempt.set(executor.submit(() -> {
                            outputStarted.countDown();
                            return outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID,
                                    closeAttemptFirst.workOrder().id(), lateReport,
                                    closeAttemptFirst.finishedBinId(), REPORT_DATE);
                        }));
                        await(outputStarted);
                        return completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                                closeAttemptFirst.workOrder().id(), earlyClose);
                    }));
            assertNotNull(outputAfterCloseAttempt.get().get(10, TimeUnit.SECONDS));
            assertEquals(WorkOrderState.IN_PROGRESS, workOrders.workOrder(ADMIN, ENTITY_ID,
                    closeAttemptFirst.workOrder().id()).state());
            assertEquals(WorkOrderState.COMPLETED, completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                    closeAttemptFirst.workOrder().id(), earlyClose).completedWorkOrder().state());
        } finally {
            executor.shutdownNow();
        }
    }

    /** A fresh application context reloads the immutable close result from the file-backed H2 database. */
    @Test
    @Order(2)
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void completionResultSurvivesApplicationAndDatabaseRestart() {
        Fixture fixture = fixture();
        outputWorkflow.recordOutputReport(ADMIN, ENTITY_ID, fixture.workOrder().id(),
                goodTwoUnitRequest(fixture, "ORW-CLOSE-RESTART-REPORT-" + suffix),
                fixture.finishedBinId(), REPORT_DATE);
        ProductionCompletionRequest request = new ProductionCompletionRequest("CLOSE-DB-" + suffix);
        ProductionCompletionResult original = completionWorkflow.completeWorkOrder(ADMIN, ENTITY_ID,
                fixture.workOrder().id(), request);
        long workOrderId = fixture.workOrder().id();
        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("output-report-workflow").toAbsolutePath()
                + ";LOCK_TIMEOUT=10000";
        applicationContext.getBean(HikariDataSource.class).close();

        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(ProductionRunTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl, "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false")
                .run()) {
            ProductionCompletionWorkflowService restartedCompletion =
                    restarted.getBean(ProductionCompletionWorkflowService.class);
            ProductionCompletionResult replay = restartedCompletion.completeWorkOrder(ADMIN, ENTITY_ID,
                    workOrderId, request);
            assertEquals(original, replay);
            assertEquals(WorkOrderState.COMPLETED,
                    restarted.getBean(WorkOrderService.class).workOrder(ADMIN, ENTITY_ID, workOrderId).state());
        }
    }

    private Fixture fixtureWithoutRouting() {
        long finishedSkuId = product("FG");
        long componentSkuId = product("COMP");
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-NOROUTE-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null,
                List.of(new BomComponent(1, componentSkuId, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-NOROUTE-ORDER-" + suffix + "-" + number, "ORW-NOROUTE-WO-" + suffix + "-" + number,
                finishedSkuId, BigDecimal.ONE, REQUIRED_ON));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for unrouted close test");
        long sourceBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "ORW-NOROUTE-SRC-" + suffix + "-" + number,
                "Unrouted WIP source " + number);
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-NOROUTE-FG-" + suffix + "-" + number, "Unrouted finished bin " + number);
        receive(sourceBinId, componentSkuId, "1", "2.00");
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWNR" + suffix + number, ISSUE_DATE,
                        List.of(new ProductionIssueLine(1, sourceBinId, BigDecimal.ONE))));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        return new Fixture(inProgress, finishedSkuId, componentSkuId, sourceBinId, finishedBinId, run, null,
                List.of());
    }

    private Fixture fixtureWithUnconfirmedOperation() {
        long finishedSkuId = product("FG");
        long componentSkuId = product("COMP");
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-UNC-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null,
                List.of(new BomComponent(1, componentSkuId, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-UNC-ORDER-" + suffix + "-" + number, "ORW-UNC-WO-" + suffix + "-" + number,
                finishedSkuId, new BigDecimal("4"), REQUIRED_ON));
        WorkCenter center = routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("ORW-UNC-CENTER-" + suffix + "-" + number, "Unconfirmed operation center"));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("ORW-UNC-RATE-" + suffix + "-" + number,
                center.id(), RELEASE_DATE, new BigDecimal("48.0000"), new BigDecimal("25.0000")));
        routings.createRoutingRevision(ADMIN, ENTITY_ID, new RoutingRevisionRequest(
                "ORW-UNC-ROUTE-" + suffix + "-" + number, finishedSkuId, "A", RELEASE_DATE, null,
                List.of(new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE),
                        new RoutingOperation(20, center.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for unconfirmed close test");
        long sourceBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "ORW-UNC-SRC-" + suffix + "-" + number,
                "Unconfirmed WIP source " + number);
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-UNC-FG-" + suffix + "-" + number, "Unconfirmed finished bin " + number);
        receive(sourceBinId, componentSkuId, "4", "2.00");
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWUNC" + suffix + number, ISSUE_DATE,
                        List.of(new ProductionIssueLine(1, sourceBinId, new BigDecimal("4")))));
        production.confirmOperation(ADMIN, ENTITY_ID, released.id(), new OperationConfirmationRequest(
                "ORW-UNC-CONF-" + suffix + "-" + number, 10, new BigDecimal("60"), RELEASE_DATE));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, ENTITY_ID, released.id());
        postRecognizedOperationCosts(costs, number);
        return new Fixture(inProgress, finishedSkuId, componentSkuId, sourceBinId, finishedBinId, run, null, costs);
    }

    private Fixture fixture() {
        return fixture("4", "4", "2.00", "48.0000", "25.0000", "60");
    }

    private Fixture reconciliationFixture() {
        return fixture("5", "5", "10.00", "24.0000", "33.3333", "60");
    }

    private Fixture fixture(String plannedQuantity, String issueQuantity, String unitCost, String laborRate,
                            String overheadPercent, String actualMinutes) {
        return fixture(plannedQuantity, issueQuantity, unitCost, laborRate, overheadPercent, actualMinutes,
                TrackingPolicy.BULK, TrackingPolicy.BULK, null);
    }

    private Fixture fixture(String plannedQuantity, String issueQuantity, String unitCost, String laborRate,
                            String overheadPercent, String actualMinutes, TrackingPolicy finishedPolicy,
                            TrackingPolicy componentPolicy, String componentLotCode) {
        return fixture(plannedQuantity, issueQuantity, issueQuantity, unitCost, laborRate, overheadPercent,
                actualMinutes, finishedPolicy, componentPolicy, componentLotCode);
    }

    private Fixture fixture(String plannedQuantity, String issueQuantity, String receiptQuantity, String unitCost,
                            String laborRate, String overheadPercent, String actualMinutes,
                            TrackingPolicy finishedPolicy, TrackingPolicy componentPolicy, String componentLotCode) {
        long finishedSkuId = product("FG", finishedPolicy);
        long componentSkuId = product("COMP", componentPolicy);
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null,
                List.of(new BomComponent(1, componentSkuId, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-ORDER-" + suffix + "-" + number, "ORW-WO-" + suffix + "-" + number,
                finishedSkuId, new BigDecimal(plannedQuantity), REQUIRED_ON));
        WorkCenter center = routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("ORW-CENTER-" + suffix + "-" + number, "Output report center " + number));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("ORW-RATE-" + suffix + "-" + number,
                center.id(), RELEASE_DATE, new BigDecimal(laborRate), new BigDecimal(overheadPercent)));
        routings.createRoutingRevision(ADMIN, ENTITY_ID, new RoutingRevisionRequest(
                "ORW-ROUTE-" + suffix + "-" + number, finishedSkuId, "A", RELEASE_DATE, null,
                List.of(new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for output report test");

        long sourceBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "ORW-SRC-" + suffix + "-" + number,
                "Output workflow component bin " + number);
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-FG-" + suffix + "-" + number, "Output workflow finished bin " + number);
        receive(sourceBinId, componentSkuId, receiptQuantity, unitCost, componentLotCode, componentPolicy);
        String issueLotCode = componentPolicy == TrackingPolicy.LOT ? componentLotCode : null;
        List<String> issueSerials = componentPolicy == TrackingPolicy.SERIAL
                ? List.of(componentLotCode) : List.of();
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWRUN" + suffix + number, ISSUE_DATE,
                        List.of(new ProductionIssueLine(1, sourceBinId, new BigDecimal(issueQuantity),
                                issueLotCode, issueSerials))));
        production.confirmOperation(ADMIN, ENTITY_ID, released.id(), new OperationConfirmationRequest(
                "ORW-CONF-" + suffix + "-" + number, 10, new BigDecimal(actualMinutes), RELEASE_DATE));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, ENTITY_ID, released.id());
        assertEquals(2, costs.size());
        postRecognizedOperationCosts(costs, number);
        return new Fixture(inProgress, finishedSkuId, componentSkuId, sourceBinId, finishedBinId, run,
                componentLotCode, costs);
    }

    private Fixture fixtureUsingComponents(Fixture firstComponent, Fixture secondComponent, String firstLot,
                                           String secondLot) {
        long finishedSkuId = product("FG", TrackingPolicy.LOT);
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null, List.of(
                new BomComponent(1, firstComponent.finishedSkuId(), "EA", BigDecimal.ONE, BigDecimal.ZERO),
                new BomComponent(2, secondComponent.finishedSkuId(), "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-ORDER-" + suffix + "-" + number, "ORW-WO-" + suffix + "-" + number,
                finishedSkuId, BigDecimal.ONE, REQUIRED_ON));
        WorkCenter center = routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("ORW-CENTER-" + suffix + "-" + number, "Converging genealogy center"));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("ORW-RATE-" + suffix + "-" + number,
                center.id(), RELEASE_DATE, new BigDecimal("48.0000"), new BigDecimal("25.0000")));
        routings.createRoutingRevision(ADMIN, ENTITY_ID, new RoutingRevisionRequest(
                "ORW-ROUTE-" + suffix + "-" + number, finishedSkuId, "A", RELEASE_DATE, null,
                List.of(new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for converging genealogy trace");
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-CNV-FG-" + suffix + "-" + number, "Converging genealogy finished bin " + number);
        List<ProductionIssueLine> issueLines = new ArrayList<>();
        for (var material : draft.materials()) {
            long componentSkuId = material.component().skuId();
            if (componentSkuId == firstComponent.finishedSkuId()) {
                issueLines.add(new ProductionIssueLine(material.lineNumber(), firstComponent.finishedBinId(),
                        BigDecimal.ONE, firstLot, List.of()));
            } else if (componentSkuId == secondComponent.finishedSkuId()) {
                issueLines.add(new ProductionIssueLine(material.lineNumber(), secondComponent.finishedBinId(),
                        BigDecimal.ONE, secondLot, List.of()));
            }
        }
        assertEquals(2, issueLines.size());
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWCNV" + suffix + number, ISSUE_DATE, issueLines));
        production.confirmOperation(ADMIN, ENTITY_ID, released.id(), new OperationConfirmationRequest(
                "ORW-CNV-CONF-" + suffix + "-" + number, 10, new BigDecimal("60"), RELEASE_DATE));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, ENTITY_ID, released.id());
        postRecognizedOperationCosts(costs, number);
        return new Fixture(inProgress, finishedSkuId, firstComponent.finishedSkuId(),
                firstComponent.finishedBinId(), finishedBinId, run, firstLot, costs);
    }

    private Fixture fixtureUsingComponent(long componentSkuId, long sourceBinId, String componentLotCode,
                                          TrackingPolicy finishedPolicy) {
        long finishedSkuId = product("FG", finishedPolicy);
        int number = ++documentNumber;
        bomRevisions.createRevision(ADMIN, ENTITY_ID, new BomRevisionRequest("ORW-BOM-" + suffix + "-" + number,
                finishedSkuId, "A", REQUIRED_ON, null,
                List.of(new BomComponent(1, componentSkuId, "EA", BigDecimal.ONE, BigDecimal.ZERO))));
        WorkOrder draft = workOrders.createDraft(ADMIN, ENTITY_ID, new WorkOrderDraftRequest(
                "ORW-ORDER-" + suffix + "-" + number, "ORW-WO-" + suffix + "-" + number,
                finishedSkuId, BigDecimal.ONE, REQUIRED_ON));
        WorkCenter center = routings.createWorkCenter(ADMIN, ENTITY_ID,
                new WorkCenterRequest("ORW-CENTER-" + suffix + "-" + number, "Genealogy center " + number));
        rates.createRate(ADMIN, ENTITY_ID, new WorkCenterRateRequest("ORW-RATE-" + suffix + "-" + number,
                center.id(), RELEASE_DATE, new BigDecimal("48.0000"), new BigDecimal("25.0000")));
        routings.createRoutingRevision(ADMIN, ENTITY_ID, new RoutingRevisionRequest(
                "ORW-ROUTE-" + suffix + "-" + number, finishedSkuId, "A", RELEASE_DATE, null,
                List.of(new RoutingOperation(10, center.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        WorkOrder released = production.release(ADMIN, ENTITY_ID, draft.id(), "Ready for genealogy trace");
        long finishedBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId,
                "ORW-GEN-FG-" + suffix + "-" + number, "Genealogy finished bin " + number);
        int materialLineNumber = draft.materials().stream()
                .filter(material -> material.component().skuId() == componentSkuId)
                .mapToInt(material -> material.lineNumber()).findFirst()
                .orElseThrow(() -> new IllegalStateException("The genealogy component is absent from the work order."));
        ProductionRun run = productionWorkflow.issueComponents(ADMIN, ENTITY_ID, released.id(),
                new ProductionIssueCommand("ORWGEN" + suffix + number, ISSUE_DATE,
                        List.of(new ProductionIssueLine(materialLineNumber, sourceBinId, BigDecimal.ONE,
                                componentLotCode, List.of()))));
        production.confirmOperation(ADMIN, ENTITY_ID, released.id(), new OperationConfirmationRequest(
                "ORW-GEN-CONF-" + suffix + "-" + number, 10, new BigDecimal("60"), RELEASE_DATE));
        WorkOrder inProgress = workOrders.workOrder(ADMIN, ENTITY_ID, released.id());
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, ENTITY_ID, released.id());
        postRecognizedOperationCosts(costs, number);
        return new Fixture(inProgress, finishedSkuId, componentSkuId, sourceBinId, finishedBinId, run,
                componentLotCode, costs);
    }

    private OutputReportRequest goodLotRequestForAllInputs(Fixture fixture, String requestKey, String outputLotCode) {
        List<OutputOperationCostShareRequest> costShares = fixture.costs().stream()
                .map(allocation -> new OutputOperationCostShareRequest(allocation.allocationId(), allocation.amount()))
                .toList();
        List<OutputReportInputAllocationRequest> allocations = fixture.run().lines().stream()
                .map(line -> new OutputReportInputAllocationRequest(fixture.run().id(), line.lineNumber(),
                        line.movementId(), line.movementLineNumber(), BigDecimal.ONE))
                .toList();
        OutputTrackingIdentityRequest producedIdentity = new OutputTrackingIdentityRequest(
                Optional.of(outputLotCode), Optional.empty(), List.of());
        OutputReportLineRequest goodLine = new OutputReportLineRequest(fixture.workOrder().skuId(),
                fixture.workOrder().unitCode(), BigDecimal.ONE, OutputDisposition.GOOD, allocations, List.of(),
                costShares, producedIdentity);
        return new OutputReportRequest(requestKey, REPORT_DATE, List.of(goodLine),
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), List.of());
    }

    private void postRecognizedOperationCosts(List<ProductionCostAllocation> costs, int fixtureNumber) {
        BigDecimal labor = costs.stream().filter(allocation -> allocation.kind() == CostKind.LABOR)
                .map(ProductionCostAllocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overhead = costs.stream().filter(allocation -> allocation.kind() == CostKind.OVERHEAD)
                .map(ProductionCostAllocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = labor.add(overhead);
        if (total.signum() == 0) {
            return;
        }
        List<JournalLineRequest> lines = new ArrayList<>();
        if (labor.signum() > 0) {
            lines.add(new JournalLineRequest(postingAccounts.get(AccountRole.PAYROLL_EXPENSE), labor,
                    BigDecimal.ZERO, null, "Previously recognized production labor"));
        }
        if (overhead.signum() > 0) {
            lines.add(new JournalLineRequest(postingAccounts.get(AccountRole.EXPENSE), overhead,
                    BigDecimal.ZERO, null, "Previously recognized production overhead"));
        }
        lines.add(new JournalLineRequest(sourceOffsetAccountId, BigDecimal.ZERO, total, null,
                "Production cost source offset"));
        String fixtureSuffix = fixtureNumber == 1 ? "" : "-" + fixtureNumber;
        accounting.postBalanced(ADMIN, ENTITY_ID, "ORW-SOURCE-" + suffix + fixtureSuffix,
                "ORW-COST-SOURCE", "OP-COSTS-" + suffix + fixtureSuffix, REPORT_DATE,
                "Previously recognized production costs", lines);
    }

    private void configurePostingAccounts() {
        Map<AccountRole, Long> accounts = new java.util.EnumMap<>(AccountRole.class);
        for (AccountRole role : List.of(AccountRole.INVENTORY, AccountRole.WORK_IN_PROGRESS,
                AccountRole.PRODUCTION_SCRAP_EXPENSE, AccountRole.PAYROLL_EXPENSE, AccountRole.EXPENSE)) {
            AccountType type = role == AccountRole.INVENTORY || role == AccountRole.WORK_IN_PROGRESS
                    ? AccountType.ASSET : AccountType.EXPENSE;
            long accountId = accounting.createAccount(ADMIN, ENTITY_ID, "ORW" + suffix + "-" + role.ordinal(),
                    "Output Workflow " + role.name() + " " + suffix, type, null);
            accounting.mapAccount(ADMIN, ENTITY_ID, role, accountId);
            accounts.put(role, accountId);
        }
        sourceOffsetAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "ORW-" + suffix + "-SOURCE-OFFSET",
                "Output Workflow source offset " + suffix, AccountType.LIABILITY, null);
        postingAccounts = Map.copyOf(accounts);
    }

    private JournalEntry sourceJournal(String sourceType, String sourceReference) {
        return accounting.searchJournals(ADMIN, ENTITY_ID, sourceReference, JournalStatus.POSTED, 0, 100)
                .entries().stream().filter(journal -> journal.sourceType().equals(sourceType)
                        && journal.sourceReference().equals(sourceReference)).findFirst().orElseThrow();
    }

    private void assertJournalLine(JournalEntry journal, AccountRole role, String debit, String credit) {
        long accountId = postingAccounts.get(role);
        JournalLine line = journal.lines().stream().filter(row -> row.accountId() == accountId)
                .findFirst().orElseThrow();
        assertEquals(0, new BigDecimal(debit).compareTo(line.debit()), role + " debit in " + journal.sourceType());
        assertEquals(0, new BigDecimal(credit).compareTo(line.credit()), role + " credit in " + journal.sourceType());
    }

    private void assertAccountBalance(AccountRole role, String debitBalance, String creditBalance) {
        TrialBalanceRow row = accounting.trialBalance(ADMIN, ENTITY_ID, REPORT_DATE).stream()
                .filter(balance -> balance.accountId() == postingAccounts.get(role)).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal(debitBalance).compareTo(row.debitBalance()), role + " debit balance");
        assertEquals(0, new BigDecimal(creditBalance).compareTo(row.creditBalance()), role + " credit balance");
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

    private OutputReportRequest goodTwoUnitRequest(Fixture fixture, String requestKey) {
        List<OutputOperationCostShareRequest> goodShares = fixture.costs().stream()
                .map(allocation -> new OutputOperationCostShareRequest(allocation.allocationId(), allocation.amount()))
                .toList();
        OutputReportLineRequest goodLine = outputLine(fixture, OutputDisposition.GOOD, new BigDecimal("2"),
                goodShares);
        return new OutputReportRequest(requestKey, REPORT_DATE, List.of(goodLine),
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), List.of());
    }

    private OutputReportRequest eur82Request(Fixture fixture, String requestKey) {
        ProductionCostAllocation labor = allocation(fixture, CostKind.LABOR);
        ProductionCostAllocation overhead = allocation(fixture, CostKind.OVERHEAD);
        List<OutputOperationCostShareRequest> goodShares = List.of(
                new OutputOperationCostShareRequest(labor.allocationId(), new BigDecimal("10.00")),
                new OutputOperationCostShareRequest(overhead.allocationId(), new BigDecimal("4.00")));
        List<OutputOperationCostShareRequest> scrapShares = List.of(
                new OutputOperationCostShareRequest(labor.allocationId(), new BigDecimal("6.00")),
                new OutputOperationCostShareRequest(overhead.allocationId(), new BigDecimal("2.00")));
        List<OutputOperationCostShareRequest> residualShares = List.of(
                new OutputOperationCostShareRequest(labor.allocationId(), new BigDecimal("8.00")),
                new OutputOperationCostShareRequest(overhead.allocationId(), new BigDecimal("2.00")));
        List<OutputReportLineRequest> lines = List.of(
                outputLine(fixture, OutputDisposition.GOOD, new BigDecimal("4"), goodShares),
                outputLine(fixture, OutputDisposition.SCRAP, BigDecimal.ONE, scrapShares));
        return new OutputReportRequest(requestKey, REPORT_DATE, lines,
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), residualShares);
    }

    private ProductionCostAllocation allocation(Fixture fixture, CostKind kind) {
        return fixture.costs().stream().filter(row -> row.kind() == kind).findFirst().orElseThrow();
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
        return outputLine(fixture, disposition, BigDecimal.ONE, costShares);
    }

    private OutputReportLineRequest outputLine(Fixture fixture, OutputDisposition disposition, BigDecimal quantity,
                                                List<OutputOperationCostShareRequest> costShares) {
        return outputLine(fixture, disposition, quantity, costShares, OutputTrackingIdentityRequest.empty());
    }

    private OutputReportLineRequest outputLine(Fixture fixture, OutputDisposition disposition, BigDecimal quantity,
                                                List<OutputOperationCostShareRequest> costShares,
                                                OutputTrackingIdentityRequest producedIdentity) {
        var source = fixture.run().lines().getFirst();
        return new OutputReportLineRequest(fixture.workOrder().skuId(), fixture.workOrder().unitCode(),
                quantity, disposition,
                List.of(new OutputReportInputAllocationRequest(fixture.run().id(), source.lineNumber(),
                        source.movementId(), source.movementLineNumber(), quantity)),
                List.of(), costShares, producedIdentity);
    }

    private OutputReportRequest goodLotRequest(Fixture fixture, String requestKey, String outputLotCode) {
        List<OutputOperationCostShareRequest> costShares = fixture.costs().stream()
                .map(allocation -> new OutputOperationCostShareRequest(allocation.allocationId(), allocation.amount()))
                .toList();
        OutputTrackingIdentityRequest producedIdentity = new OutputTrackingIdentityRequest(
                Optional.of(outputLotCode), Optional.empty(), List.of());
        OutputReportLineRequest goodLine = outputLine(fixture, OutputDisposition.GOOD, BigDecimal.ONE,
                costShares, producedIdentity);
        return new OutputReportRequest(requestKey, REPORT_DATE, List.of(goodLine),
                fixture.costs().stream().map(ProductionCostAllocation::allocationId).toList(), List.of());
    }

    private long product(String kind) {
        return product(kind, TrackingPolicy.BULK);
    }

    private long product(String kind, TrackingPolicy trackingPolicy) {
        String code = "ORW-" + suffix + "-" + kind + "-" + ++productNumber;
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, code, familyCode, categoryCode, "EA",
                trackingPolicy, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private void receive(long binId, long skuId, String quantity, String unitCost) {
        receive(binId, skuId, quantity, unitCost, null);
    }

    private void receive(long binId, long skuId, String quantity, String unitCost, String lotCode) {
        receive(binId, skuId, quantity, unitCost, lotCode,
                lotCode == null ? TrackingPolicy.BULK : TrackingPolicy.LOT);
    }

    private void receive(long binId, long skuId, String quantity, String unitCost, String trackingCode,
                         TrackingPolicy trackingPolicy) {
        String reference = "ORW-RCP-" + suffix + "-" + ++documentNumber;
        String lotCode = trackingPolicy == TrackingPolicy.LOT ? trackingCode : null;
        List<String> serials = trackingPolicy == TrackingPolicy.SERIAL ? List.of(trackingCode) : List.of();
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, reference, binId, RECEIVED_ON,
                "Output workflow component stock", List.of(new StockItemRequest(skuId,
                        new BigDecimal(quantity), "EA", new BigDecimal(unitCost), lotCode, null, serials,
                        "Output workflow source stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
    }

    private WipMaterialReturnRequest materialReturnRequest(Fixture fixture, String reference, String quantity,
                                                            boolean restockable) {
        var source = fixture.run().lines().getFirst();
        return new WipMaterialReturnRequest(reference, source.movementId(), source.movementLineNumber(),
                new BigDecimal(quantity), fixture.sourceBinId(), REPORT_DATE, restockable,
                restockable ? "Unused component returned" : "Unused component not suitable for restock");
    }

    private InventoryWipDispositionEvent recordProductionDisposition(Fixture fixture, String requestHash) {
        var sourceLine = fixture.run().lines().getFirst();
        InventoryWipSourceResolution source = wipSourceVerifier.resolveWipSourceLink(ADMIN, ENTITY_ID,
                sourceLine.movementId(), sourceLine.movementLineNumber());
        return inventory.recordWipProductionDisposition(ADMIN, ENTITY_ID, source.workflowEventId(),
                sourceLine.movementId(), sourceLine.movementLineNumber(), BigDecimal.ONE, requestHash);
    }

    private BigDecimal allocationCostForMovement(long movementId) {
        return decimal("SELECT COALESCE(SUM(allocated_source_cost), 0) FROM inventory_wip_disposition_event "
                + "WHERE entity_id = ? AND issue_movement_id = ?", ENTITY_ID, movementId);
    }

    private static String expectedReturnHash(long entityId, WipMaterialReturnRequest request) {
        String preimage = "schemaVersion=1\n"
                + "eventKind=WIP_MATERIAL_RETURN\n"
                + "entityId=" + entityId + "\n"
                + "returnReferenceUtf8Hex=" + HexFormat.of().formatHex(
                        request.returnReference().getBytes(StandardCharsets.UTF_8)) + "\n"
                + "issueMovementId=" + request.issueMovementId() + "\n"
                + "issueLineNumber=" + request.issueLineNumber() + "\n"
                + "destinationBinId=" + request.destinationBinId() + "\n"
                + "baseQuantity=" + request.baseQuantity().stripTrailingZeros().toPlainString() + "\n"
                + "returnDate=" + request.returnDate() + "\n"
                + "restockable=" + request.restockable() + "\n"
                + "reasonUtf8Hex=" + HexFormat.of().formatHex(
                        request.reason().getBytes(StandardCharsets.UTF_8)) + "\n";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(preimage.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private Snapshot snapshot(Fixture fixture) {
        var source = fixture.run().lines().getFirst();
        return new Snapshot(
                count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM inventory_wip_disposition_event WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_wip_output_allocation_event WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_wip_material_return_event WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_wip_material_return_posting WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM manufacturing_output_report"),
                count("SELECT COUNT(*) FROM manufacturing_output_report_material_evidence"),
                count("SELECT COUNT(*) FROM manufacturing_operation_cost_allocation WHERE entity_id = ? "
                        + "AND work_order_id = ? AND workflow_reference IS NOT NULL", ENTITY_ID,
                        fixture.workOrder().id()),
                count("SELECT COUNT(*) FROM workflow_output_report_link WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_finished_output_posting WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_finished_output_posting_line WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM workflow_production_completion WHERE entity_id = ? AND work_order_id = ?",
                        ENTITY_ID, fixture.workOrder().id()),
                count("SELECT COUNT(*) FROM workflow_wip_accounting_posting WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", ENTITY_ID),
                count("SELECT COUNT(*) FROM organization_audit"),
                decimal("SELECT COALESCE(SUM(CASE WHEN source_type = ? THEN -amount ELSE amount END), 0) "
                        + "FROM workflow_wip_accounting_posting WHERE entity_id = ?", "MFG-WIP-OUTPUT", ENTITY_ID),
                decimal("SELECT COALESCE(SUM(amount), 0) FROM workflow_wip_material_return_posting "
                        + "WHERE entity_id = ?", ENTITY_ID),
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

    private void lockEntityForTest() {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, ENTITY_ID);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent Workflow test did not reach its synchronization point.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent Workflow test was interrupted.", exception);
        }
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

    private record Fixture(WorkOrder workOrder, long finishedSkuId, long componentSkuId, long sourceBinId,
                           long finishedBinId, ProductionRun run, String componentLotCode,
                           List<ProductionCostAllocation> costs) {
        private Fixture {
            costs = List.copyOf(costs);
        }
    }

    private record Snapshot(long receipts, long movements, long fifoLayers, long dispositions,
                            long workflowAllocations, long materialReturns, long materialReturnPostings,
                            long reports, long materialEvidence, long markedCosts,
                            long outputLinks, long finishedOutputPostings, long finishedOutputLines,
                            long productionCompletions, long wipAccountingPostings, long accountingJournals, long audits,
                            BigDecimal postedWipBalance, BigDecimal returnedWipValue,
                            BigDecimal cumulativeWipQuantity, BigDecimal cumulativeWipSourceCost) {}
}