// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.AcceptedOutputValue;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.OutputReportReceiptLink;
import org.kitchensink.erp.manufacturing.api.OutputTrackingEvidence;
import org.kitchensink.erp.manufacturing.api.OutputValueAvailability;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FinishedOutputPostingResult;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Real-owner regression tests for accepted Manufacturing output receipt posting. */
@SpringBootTest(classes = CheckoutWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkflowFinishedOutputPostingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2035, 6, 15);
    private static final String WORKFLOW_LOCATION = "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration," + WORKFLOW_LOCATION;
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();
    private static final AtomicInteger NEXT_EVENT = new AtomicInteger(40000);

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CatalogService catalog;
    @MockitoSpyBean private InventoryService inventory;
    @MockitoSpyBean private WorkOrderProductionService production;
    @Autowired private WorkflowFinishedOutputService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private int skuNumber;
    private long warehouseId;
    private long binId;
    private String currency;

    /** Configures an isolated file-H2 database and all owner-module migrations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporaryDirectory.resolve("finished-output").toAbsolutePath() + ";LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates unique Catalog and Inventory fixture records for each test. */
    @BeforeEach
    void setUp() {
        CheckoutWorkflowTestApplication.clearFault();
        suffix = Integer.toString(NEXT_FIXTURE.incrementAndGet());
        skuNumber = 0;
        currency = platform.legalEntity(ADMIN, ENTITY_ID).currency();
        if (count("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'", ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "WFO-WH-" + suffix,
                "Finished-output warehouse " + suffix, null);
        binId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "WFO-BIN-" + suffix,
                "Finished-output bin " + suffix);
    }

    /** Never leaves the audit fault injector armed for another test. */
    @AfterEach
    void clearFault() {
        CheckoutWorkflowTestApplication.clearFault();
    }

    /** Bulk and lot values retain cents; serial cents are allocated cumulatively and linked by identity. */
    @Test
    void postsBulkLotAndSerialOutputWithStableLineLinks() {
        CatalogSku bulk = createSku(TrackingPolicy.BULK);
        CatalogSku lot = createSku(TrackingPolicy.LOT);
        CatalogSku serial = createSku(TrackingPolicy.SERIAL);
        long eventId = nextEvent();
        OutputTrackingEvidence bulkTracking = tracking(TrackingPolicy.BULK, null, null, List.of());
        OutputTrackingEvidence lotTracking = tracking(TrackingPolicy.LOT, "LOT-" + suffix,
                DATE.plusDays(365), List.of());
        OutputTrackingEvidence serialTracking = tracking(TrackingPolicy.SERIAL, null, null,
                List.of("SN-C-" + suffix, "SN-A-" + suffix, "SN-B-" + suffix));
        OutputReport report = report(eventId, List.of(
                goodLine(1, bulk, new BigDecimal("3"), new BigDecimal("1.00"), bulkTracking, List.of()),
                goodLine(2, lot, new BigDecimal("2"), new BigDecimal("3.00"), lotTracking, List.of()),
                goodLine(3, serial, new BigDecimal("3"), new BigDecimal("1.00"), serialTracking, List.of()),
                unavailableLine(4, bulk, OutputDisposition.SCRAP)));
        stub(report);

        FinishedOutputPostingResult result = workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
        InventoryReceipt receipt = inventory.receipt(ADMIN, ENTITY_ID, result.inventoryReceiptId());
        InventoryMovement movement = inventory.movement(ADMIN, ENTITY_ID, result.inventoryMovementId());

        assertEquals(4, receipt.lines().size());
        assertEquals(5, movement.lines().size());
        assertEquals(5, result.lines().size());
        assertEquals(new BigDecimal("0.333333"), receipt.lines().get(0).unitCost());
        assertEquals(new BigDecimal("1.00"), movement.lines().get(0).extendedCost());
        assertEquals("LOT-" + suffix, receipt.lines().get(1).lotCode());
        assertEquals(DATE.plusDays(365), receipt.lines().get(1).expiresOn());
        assertEquals(new BigDecimal("3.00"), movement.lines().get(1).extendedCost());
        assertEquals(List.of(1, 2, 3, 3, 3), result.lines().stream()
                .map(line -> line.outputLineNumber()).toList());
        Map<String, BigDecimal> serialCosts = movement.lines().stream()
                .filter(line -> line.serialCode() != null)
                .collect(java.util.stream.Collectors.toMap(line -> line.serialCode(), line -> line.unitCost()));
        assertDecimal(new BigDecimal("0.33"), serialCosts.get("SN-A-" + suffix));
        assertDecimal(new BigDecimal("0.34"), serialCosts.get("SN-B-" + suffix));
        assertDecimal(new BigDecimal("0.33"), serialCosts.get("SN-C-" + suffix));
        assertEquals(0, count("SELECT COUNT(*) FROM workflow_finished_output_posting_line "
                + "WHERE entity_id = ? AND output_event_id = ? AND output_line_number = 4", ENTITY_ID, eventId));
    }

    /** Bulk costing uses converted base quantity while Inventory retains the accepted source quantity and unit. */
    @Test
    void preservesSourceUnitWhileCostingExactBaseQuantity() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        if (count("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'DOZ'", ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "DOZ", "Dozen", "COUNT", new BigDecimal("12"));
        }
        long eventId = nextEvent();
        OutputReportLine dozenLine = goodLine(1, sku, "DOZ", new BigDecimal("2"), new BigDecimal("24.00"),
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of());
        stub(report(eventId, List.of(dozenLine)));

        FinishedOutputPostingResult result = workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
        InventoryReceipt receipt = inventory.receipt(ADMIN, ENTITY_ID, result.inventoryReceiptId());
        InventoryMovement movement = inventory.movement(ADMIN, ENTITY_ID, result.inventoryMovementId());

        assertDecimal(new BigDecimal("2"), receipt.lines().getFirst().quantity());
        assertEquals("DOZ", receipt.lines().getFirst().unitCode());
        assertDecimal(new BigDecimal("24"), receipt.lines().getFirst().baseQuantity());
        assertDecimal(BigDecimal.ONE, receipt.lines().getFirst().unitCost());
        assertDecimal(new BigDecimal("24.00"), movement.lines().getFirst().extendedCost());
        assertEquals("EA", movement.lines().getFirst().unitCode());
    }

    /** Exact retries survive coordinator reconstruction; changed dates or bins conflict before Inventory effects. */
    @Test
    void exactRetryReturnsPersistedLinksAndChangedRequestsConflict() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        OutputReport report = report(eventId, List.of(goodLine(1, sku, BigDecimal.ONE, new BigDecimal("4.00"),
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of())));
        stub(report);
        long auditsBefore = count("SELECT COUNT(*) FROM organization_audit");

        FinishedOutputPostingResult first = workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
        long auditsAfterPosting = count("SELECT COUNT(*) FROM organization_audit");
        FinishedOutputPostingResult exactRetry = workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
        WorkflowFinishedOutputService reconstructed = new JdbcWorkflowFinishedOutputService(jdbc, platform,
                production, catalog, inventory);
        FinishedOutputPostingResult reconstructedRetry = reconstructed.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, binId, DATE);

        assertEquals(first, exactRetry);
        assertEquals(first, reconstructedRetry);
        assertEquals(auditsAfterPosting, count("SELECT COUNT(*) FROM organization_audit"));
        assertTrue(auditsAfterPosting > auditsBefore);
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, alternateBin(), DATE));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, binId, DATE.plusDays(1)));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, inventoryReference(eventId)));
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_finished_output_posting "
                + "WHERE entity_id = ? AND output_event_id = ?", ENTITY_ID, eventId));
        verify(inventory, times(1)).createReceipt(eq(ADMIN), eq(ENTITY_ID), eq(inventoryReference(eventId)),
                eq(binId), eq(DATE), anyString(), anyList());
    }

    /** Unavailable value, missing tracking, existing receipt links and duplicate serials fail before a draft. */
    @Test
    void preflightRejectsUnavailableOrAlreadyReceivedGoodOutput() {
        CatalogSku bulk = createSku(TrackingPolicy.BULK);
        long unavailableEvent = nextEvent();
        stub(report(unavailableEvent, List.of(unavailableLine(1, bulk, OutputDisposition.GOOD))));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, unavailableEvent, binId, DATE));

        long missingTrackingEvent = nextEvent();
        stub(report(missingTrackingEvent, List.of(goodLine(1, bulk, BigDecimal.ONE, BigDecimal.ONE,
                null, List.of()))));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, missingTrackingEvent, binId, DATE));

        long linkedEvent = nextEvent();
        OutputReportReceiptLinkView receiptLink = receiptLink(bulk);
        OutputReportLine linkedLine = goodLine(1, bulk, BigDecimal.ONE, BigDecimal.ONE,
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of(receiptLink.toLink()));
        stub(report(linkedEvent, List.of(linkedLine)));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, linkedEvent, binId, DATE));

        CatalogSku serial = createSku(TrackingPolicy.SERIAL);
        long duplicateSerialEvent = nextEvent();
        String repeatedSerial = "SN-DUP-" + suffix;
        stub(report(duplicateSerialEvent, List.of(
                goodLine(1, serial, BigDecimal.ONE, new BigDecimal("1.00"),
                        tracking(TrackingPolicy.SERIAL, null, null, List.of(repeatedSerial)), List.of()),
                goodLine(2, serial, BigDecimal.ONE, new BigDecimal("1.00"),
                        tracking(TrackingPolicy.SERIAL, null, null, List.of(repeatedSerial)), List.of()))));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, duplicateSerialEvent, binId, DATE));

        assertNoWorkflowEffects(unavailableEvent);
        assertNoWorkflowEffects(missingTrackingEvent);
        assertNoWorkflowEffects(linkedEvent);
        assertNoWorkflowEffects(duplicateSerialEvent);
        verify(inventory, times(0)).createReceipt(eq(ADMIN), eq(ENTITY_ID), anyString(), eq(binId),
                eq(DATE), anyString(), anyList());
    }

    /** Unrepresentable accepted values and request sets beyond Inventory's line limit create no drafts. */
    @Test
    void rejectsUnrepresentableAndOverLimitOutputBeforeDraft() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long unrepresentableEvent = nextEvent();
        stub(report(unrepresentableEvent, List.of(goodLine(1, sku,
                new BigDecimal("9999999999999.999999"), new BigDecimal("0.01"),
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()))));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, unrepresentableEvent, binId, DATE));

        long tooManyLinesEvent = nextEvent();
        List<OutputReportLine> tooMany = new ArrayList<>();
        for (int lineNumber = 1; lineNumber <= 101; lineNumber++) {
            tooMany.add(goodLine(lineNumber, sku, BigDecimal.ONE, BigDecimal.ONE,
                    tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()));
        }
        stub(report(tooManyLinesEvent, tooMany));
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, tooManyLinesEvent, binId, DATE));

        assertNoWorkflowEffects(unrepresentableEvent);
        assertNoWorkflowEffects(tooManyLinesEvent);
    }

    /** Inventory accepts exactly one hundred receipt lines and retains explicitly accepted zero cost. */
    @Test
    void acceptsOneHundredLinesAndExplicitZeroValue() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        List<OutputReportLine> lines = new ArrayList<>();
        for (int lineNumber = 1; lineNumber <= 100; lineNumber++) {
            lines.add(goodLine(lineNumber, sku, BigDecimal.ONE, BigDecimal.ZERO,
                    tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()));
        }
        stub(report(eventId, lines));

        FinishedOutputPostingResult result = workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);

        assertEquals(100, result.lines().size());
        assertTrue(result.lines().stream().allMatch(line -> line.unitCost().signum() == 0
                && line.extendedCost().signum() == 0));
        assertEquals(100, inventory.receipt(ADMIN, ENTITY_ID, result.inventoryReceiptId()).lines().size());
    }

    /** A pre-existing Inventory draft with the deterministic reference is a conflict, never adopted. */
    @Test
    void refusesAnUnmappedInventoryReferenceCollision() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        String reference = inventoryReference(eventId);
        long unrelatedReceipt = inventory.createReceipt(ADMIN, ENTITY_ID, reference, binId, DATE,
                "Unrelated draft", List.of(new StockItemRequest(sku.id(), BigDecimal.ONE, sku.unitCode(),
                        BigDecimal.ONE, null, null, List.of(), "Unrelated")));
        stub(report(eventId, List.of(goodLine(1, sku, BigDecimal.ONE, BigDecimal.ONE,
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()))));

        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, binId, DATE));

        assertEquals("DRAFT", inventory.receipt(ADMIN, ENTITY_ID, unrelatedReceipt).status());
        assertEquals(0, count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, reference));
        assertEquals(0, count("SELECT COUNT(*) FROM workflow_finished_output_posting "
                + "WHERE entity_id = ? AND output_event_id = ?", ENTITY_ID, eventId));
    }

    /** Viewer, foreign-entity and inactive-bin requests fail before creating a receipt. */
    @Test
    void deniesViewerAndForeignEntityRequests() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        OutputReport report = report(eventId, List.of(goodLine(1, sku, BigDecimal.ONE, BigDecimal.ONE,
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of())));
        stub(report);

        assertThrows(SecurityException.class, () -> workflow.postAcceptedOutput(
                VIEWER, ENTITY_ID, eventId, binId, DATE));
        platform.createLegalEntity(ADMIN, "WFO-FOREIGN-" + suffix, "Foreign finished output " + suffix, currency);
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("WFO-FOREIGN-" + suffix)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, foreignEntityId, eventId, binId, DATE));

        long inactiveBin = alternateBin();
        inventory.setBinActive(ADMIN, ENTITY_ID, inactiveBin, false);
        assertThrows(IllegalArgumentException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, inactiveBin, DATE));
        assertNoWorkflowEffects(eventId);
    }

    /** The outer REQUIRED transaction rolls back Inventory, Workflow and audit effects after an audit failure. */
    @Test
    void auditFailureRollsBackReceiptMovementAndWorkflowLinks() {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        stub(report(eventId, List.of(goodLine(1, sku, BigDecimal.ONE, new BigDecimal("2.00"),
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()))));
        long auditsBefore = count("SELECT COUNT(*) FROM organization_audit");
        CheckoutWorkflowTestApplication.failAfterAudit("Workflow posted accepted output report " + eventId + ".");

        assertThrows(IllegalStateException.class, () -> workflow.postAcceptedOutput(
                ADMIN, ENTITY_ID, eventId, binId, DATE));

        assertNoWorkflowEffects(eventId);
        assertEquals(auditsBefore, count("SELECT COUNT(*) FROM organization_audit"));
    }

    /** Concurrent exact retries serialize on the entity lock and commit one receipt, movement and audit. */
    @Test
    void concurrentExactRetriesConvergeOnOnePosting() throws Exception {
        CatalogSku sku = createSku(TrackingPolicy.BULK);
        long eventId = nextEvent();
        stub(report(eventId, List.of(goodLine(1, sku, new BigDecimal("3"), new BigDecimal("1.00"),
                tracking(TrackingPolicy.BULK, null, null, List.of()), List.of()))));
        long auditsBefore = count("SELECT COUNT(*) FROM organization_audit");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start gate timed out.");
                return workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
            });
            var second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start gate timed out.");
                return workflow.postAcceptedOutput(ADMIN, ENTITY_ID, eventId, binId, DATE);
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            FinishedOutputPostingResult firstResult = first.get(30, TimeUnit.SECONDS);
            FinishedOutputPostingResult secondResult = second.get(30, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
        } finally {
            start.countDown();
        }
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, inventoryReference(eventId)));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, inventoryReference(eventId)));
        assertEquals(1, count("SELECT COUNT(*) FROM workflow_finished_output_posting "
                + "WHERE entity_id = ? AND output_event_id = ?", ENTITY_ID, eventId));
        assertEquals(auditsBefore + 3, count("SELECT COUNT(*) FROM organization_audit"));
        verify(inventory, times(1)).createReceipt(eq(ADMIN), eq(ENTITY_ID), eq(inventoryReference(eventId)),
                eq(binId), eq(DATE), anyString(), anyList());
    }

    private CatalogSku createSku(TrackingPolicy trackingPolicy) {
        String family = "WFO-FAM-" + suffix + "-" + (++skuNumber);
        String category = "WFO-CAT-" + suffix + "-" + skuNumber;
        String code = "WFO-SKU-" + suffix + "-" + skuNumber;
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Finished-output family " + skuNumber);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Finished-output category " + skuNumber, null);
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, code, "Finished output " + skuNumber,
                family, category, "EA", trackingPolicy, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return catalog.sku(ADMIN, ENTITY_ID, skuId);
    }

    private long alternateBin() {
        return inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "WFO-ALT-" + suffix,
                "Alternate finished-output bin " + suffix);
    }

    private OutputReport report(long eventId, List<OutputReportLine> lines) {
        return new OutputReport(eventId, ENTITY_ID, eventId + 1000, 1, "WFO-REQ-" + eventId,
                String.format(Locale.ROOT, "%064x", eventId), DATE, Instant.parse("2035-06-15T10:00:00Z"),
                ADMIN.id(), List.of(1L), lines, List.of());
    }

    private OutputReportLine goodLine(int lineNumber, CatalogSku sku, BigDecimal quantity, BigDecimal amount,
                                      OutputTrackingEvidence tracking, List<OutputReportReceiptLink> receipts) {
        return goodLine(lineNumber, sku, sku.unitCode(), quantity, amount, tracking, receipts);
    }

    private OutputReportLine goodLine(int lineNumber, CatalogSku sku, String unitCode, BigDecimal quantity,
                                      BigDecimal amount, OutputTrackingEvidence tracking,
                                      List<OutputReportReceiptLink> receipts) {
        return new OutputReportLine(lineNumber, sku.id(), sku.sku(), unitCode, quantity,
                OutputDisposition.GOOD, List.of(), receipts, OutputValueAvailability.AVAILABLE,
                java.util.Optional.of(new AcceptedOutputValue(currency, amount)),
                java.util.Optional.ofNullable(tracking), List.of(), List.of());
    }

    private OutputReportLine unavailableLine(int lineNumber, CatalogSku sku, OutputDisposition disposition) {
        return new OutputReportLine(lineNumber, sku.id(), sku.sku(), sku.unitCode(), BigDecimal.ONE,
                disposition, List.of(), List.of(), OutputValueAvailability.UNAVAILABLE,
                java.util.Optional.empty(), java.util.Optional.empty(), List.of(), List.of());
    }

    private OutputTrackingEvidence tracking(TrackingPolicy policy, String lotCode, LocalDate expiresOn,
                                            List<String> serials) {
        return new OutputTrackingEvidence(policy, java.util.Optional.ofNullable(lotCode),
                java.util.Optional.ofNullable(expiresOn), serials);
    }

    private OutputReportReceiptLinkView receiptLink(CatalogSku sku) {
        return new OutputReportReceiptLinkView(sku.id(), sku.sku(), sku.unitCode(), currency);
    }

    private void stub(OutputReport report) {
        doReturn(report).when(production).outputReport(eq(ADMIN), eq(ENTITY_ID), eq(report.id()));
    }

    private long nextEvent() {
        return NEXT_EVENT.incrementAndGet();
    }

    private static String inventoryReference(long eventId) {
        return "WFO" + Long.toString(eventId, 36).toUpperCase(Locale.ROOT);
    }

    private void assertNoWorkflowEffects(long eventId) {
        assertEquals(0, count("SELECT COUNT(*) FROM workflow_finished_output_posting "
                + "WHERE entity_id = ? AND output_event_id = ?", ENTITY_ID, eventId));
        assertEquals(0, count("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, inventoryReference(eventId)));
        assertEquals(0, count("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, inventoryReference(eventId)));
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static void assertDecimal(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private record OutputReportReceiptLinkView(long skuId, String skuCode, String unitCode, String currency) {
        org.kitchensink.erp.manufacturing.api.OutputReportReceiptLink toLink() {
            return new org.kitchensink.erp.manufacturing.api.OutputReportReceiptLink(1, 1, skuId, skuCode,
                    unitCode, BigDecimal.ONE, currency, BigDecimal.ONE, BigDecimal.ONE, DATE,
                    1, "BIN", "BULK", null);
        }
    }
}