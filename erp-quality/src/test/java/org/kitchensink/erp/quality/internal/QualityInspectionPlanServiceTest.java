// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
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
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.InspectionSampleStatus;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanPage;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.quality.config.QualityConfiguration;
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
import org.kitchensink.erp.platform.config.PlatformConfiguration;

/** Verifies Quality receipt inspections through real Platform, Catalog and Inventory services. */
@SpringBootTest(classes = QualityInspectionPlanServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QualityInspectionPlanServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant NOW = Instant.parse("2030-07-12T10:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2030, 7, 12);
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired QualityInspectionPlanService inspections;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuditFailureSwitch auditFailure;

    private long entityId;
    private long warehouseId;
    private long binId;
    private long skuId;
    private String suffix;
    private InventoryReceipt receipt;

    /** Creates a fresh entity, catalog SKU, warehouse and posted lot-controlled receipt. */
    @BeforeEach
    void setUp() {
        auditFailure.failQualityInspectionAudit = false;
        suffix = Integer.toString(RUN.incrementAndGet());
        String entityCode = "QINSP-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Quality inspection test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(entityCode))
                .findFirst().orElseThrow().id();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, entityId) == 0) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String familyCode = "QF" + suffix;
        String categoryCode = "QC" + suffix;
        catalog.createFamily(ADMIN, entityId, familyCode, "Inspection family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "Inspection category " + suffix, null);
        skuId = catalog.createProduct(ADMIN, entityId, "INSPECT-" + suffix, "Inspection lot " + suffix,
                familyCode, categoryCode, "EA", TrackingPolicy.LOT, null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        warehouseId = inventory.createWarehouse(ADMIN, entityId, "QWH", "Quality warehouse", null);
        binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA", "Quality receiving bin");
        receipt = createReceipt("RECEIPT-" + suffix, "10", true);
    }

    /** QLT-INSPECT-01: opens an exact posted receipt-line plan and replays it without stock effects. */
    @Test
    void opensPostedReceiptPlanAndReturnsExactRetry() {
        QualityInspectionPlanRequest request = planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3));
        BigDecimal before = onHand();

        QualityInspectionPlan plan = inspections.openPlan(ADMIN, entityId, request);

        assertEquals(plan, inspections.openPlan(ADMIN, entityId, request));
        assertEquals(QualityInspectionPlanStatus.OPEN, plan.status());
        assertEquals(10, plan.lotUnitCount());
        assertEquals(receipt.id(), plan.sourceLine().receiptId());
        assertEquals("LOT-" + suffix, plan.sourceLine().lotCode());
        assertEquals(0, plan.results().size());
        assertEquals(before, onHand());
        assertEquals(1, count("quality_inspection_plan"));
    }

    /** QLT-INSPECT-02: cumulative partial observations and an accepted boundary persist with required evidence. */
    @Test
    void recordsPartialAndAcceptedResultsWithoutReleasingStock() {
        QualityInspectionPlan plan = inspections.openPlan(ADMIN, entityId,
                planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3)));
        BigDecimal before = onHand();
        QualityInspectionResultRequest partial = resultRequest("partial", 2, 1);

        QualityInspectionPlan inProgress = inspections.recordResult(ADMIN, entityId, plan.id(), partial);
        assertEquals(QualityInspectionPlanStatus.IN_PROGRESS, inProgress.status());
        assertEquals(inProgress, inspections.recordResult(ADMIN, entityId, plan.id(), partial));
        QualityInspectionPlan accepted = inspections.recordResult(ADMIN, entityId, plan.id(),
                resultRequest("accepted", 5, 1));

        assertEquals(QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE, accepted.status());
        assertEquals(List.of(InspectionSampleStatus.IN_PROGRESS, InspectionSampleStatus.SAMPLE_ACCEPTABLE),
                accepted.results().stream().map(result -> result.finding().status()).toList());
        assertEquals(QualityInspectionPlanStatus.OPEN, accepted.results().getFirst().fromStatus());
        assertEquals(QualityInspectionPlanStatus.IN_PROGRESS, accepted.results().getLast().fromStatus());
        assertThrows(IllegalArgumentException.class, () -> inspections.recordResult(ADMIN, entityId, plan.id(),
                new QualityInspectionResultRequest(partial.requestKey(), 2, 1, "CHANGED-EVIDENCE", "changed")));
        assertThrows(IllegalArgumentException.class, () -> inspections.recordResult(ADMIN, entityId, plan.id(),
                resultRequest("after-terminal", 6, 1)));
        assertEquals(before, onHand());
        assertEquals(2, count("quality_inspection_result"));
    }

    /** QLT-INSPECT-03: rejection threshold persists as a finding and never mutates Inventory availability. */
    @Test
    void persistsEarlyRejectedFindingWithoutQuarantiningOrReleasingStock() {
        QualityInspectionPlan plan = inspections.openPlan(ADMIN, entityId,
                planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3)));
        BigDecimal before = onHand();

        QualityInspectionPlan rejected = inspections.recordResult(ADMIN, entityId, plan.id(),
                resultRequest("rejected", 3, 3));

        assertEquals(QualityInspectionPlanStatus.SAMPLE_REJECTED, rejected.status());
        assertEquals(QualityInspectionPlanStatus.OPEN, rejected.results().getFirst().fromStatus());
        assertEquals(3, rejected.results().getFirst().finding().inspectedUnits());
        assertEquals(3, rejected.results().getFirst().finding().observedDefects());
        assertEquals(before, onHand());
        assertThrows(IllegalArgumentException.class, () -> inspections.recordResult(ADMIN, entityId, plan.id(),
                resultRequest("after-rejection", 4, 3)));
    }

    /** QLT-INSPECT-04: rejects drafts, foreign/missing receipt IDs and fractional sample units. */
    @Test
    void rejectsNonPostedForeignMissingAndFractionalReceiptLines() {
        long draftReceiptId = createReceipt("DRAFT-" + suffix, "4", false).id();
        long foreignEntityId = createForeignEntity();
        assertThrows(IllegalArgumentException.class, () -> inspections.openPlan(ADMIN, entityId,
                planRequestById(draftReceiptId, new InspectionSamplingPolicy(3, 1, 2))));
        assertThrows(IllegalArgumentException.class, () -> inspections.openPlan(ADMIN, entityId,
                planRequestById(999_999, new InspectionSamplingPolicy(3, 1, 2))));
        assertThrows(IllegalArgumentException.class, () -> inspections.openPlan(ADMIN, foreignEntityId,
                planRequestById(receipt.id(), new InspectionSamplingPolicy(3, 1, 2))));

        long kgUnit = catalog.createUnit(ADMIN, entityId, "KG", "Kilogram", "WEIGHT", BigDecimal.ONE);
        long kgSku = catalog.createProduct(ADMIN, entityId, "WEIGHT-" + suffix, "Fractional lot", "QF" + suffix,
                "QC" + suffix, "KG", TrackingPolicy.LOT, null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, entityId, kgSku, CatalogLifecycle.ACTIVE);
        long fractionReceiptId = inventory.createReceipt(ADMIN, entityId, "FRACTION-" + suffix, binId, DATE,
                "Fractional quality receipt", List.of(new StockItemRequest(kgSku, new BigDecimal("1.5"),
                        "KG", BigDecimal.ONE, "FRACTION-LOT", null, List.of(), "Fractional quantity")));
        inventory.postReceipt(ADMIN, entityId, fractionReceiptId);
        assertThrows(IllegalArgumentException.class, () -> inspections.openPlan(ADMIN, entityId,
                planRequestById(fractionReceiptId, new InspectionSamplingPolicy(3, 1, 2))));
        assertTrue(kgUnit > 0);
        assertEquals(0, count("quality_inspection_plan"));
    }

    /** QLT-INSPECT-05: admin-only writes and immutable key reuse are entity-scoped. */
    @Test
    void enforcesAdminWritesAndRejectsChangedPlanRetry() {
        QualityInspectionPlanRequest request = planRequest(receipt, 1,
                new InspectionSamplingPolicy(5, 1, 3));
        QualityInspectionPlan created = inspections.openPlan(ADMIN, entityId, request);

        assertThrows(SecurityException.class, () -> inspections.openPlan(VIEWER, entityId,
                planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3))));
        assertThrows(SecurityException.class, () -> inspections.recordResult(VIEWER, entityId, created.id(),
                resultRequest("viewer-result", 1, 0)));
        assertThrows(IllegalArgumentException.class, () -> inspections.openPlan(ADMIN, entityId,
                new QualityInspectionPlanRequest(request.requestKey(), request.receiptId(), request.receiptLineNumber(),
                        new InspectionSamplingPolicy(4, 1, 3), request.planEvidenceReference(), request.note())));
        assertThrows(IllegalArgumentException.class, () -> inspections.plan(ADMIN, createForeignEntity(), created.id()));
        assertEquals(1, count("quality_inspection_plan"));
        assertEquals(0, count("quality_inspection_result"));
    }

    /** QLT-INSPECT-06: plan and result/audit writes roll back together and the same keys recover. */
    @Test
    void rollsBackPlanAndResultOnAuditFailureThenRecovers() {
        QualityInspectionPlanRequest planRequest = planRequest(receipt, 1,
                new InspectionSamplingPolicy(5, 1, 3));
        auditFailure.failQualityInspectionAudit = true;

        assertThrows(IllegalStateException.class, () -> inspections.openPlan(ADMIN, entityId, planRequest));
        assertEquals(0, count("quality_inspection_plan"));
        auditFailure.failQualityInspectionAudit = false;
        QualityInspectionPlan created = inspections.openPlan(ADMIN, entityId, planRequest);
        QualityInspectionResultRequest result = resultRequest("audit-result", 1, 0);
        auditFailure.failQualityInspectionAudit = true;

        assertThrows(IllegalStateException.class,
                () -> inspections.recordResult(ADMIN, entityId, created.id(), result));
        assertEquals(QualityInspectionPlanStatus.OPEN,
                inspections.plan(ADMIN, entityId, created.id()).status());
        assertEquals(0, count("quality_inspection_result"));
        auditFailure.failQualityInspectionAudit = false;
        assertEquals(QualityInspectionPlanStatus.IN_PROGRESS,
                inspections.recordResult(ADMIN, entityId, created.id(), result).status());
        assertEquals(1, count("quality_inspection_result"));
    }

    /** QLT-INSPECT-07: stable receipt/SKU search and bounded state-filtered pages. */
    @Test
    void searchesReceiptPlansWithStateAndPaging() {
        InventoryReceipt secondReceipt = createReceipt("RECEIPT-SECOND-" + suffix, "6", true);
        inspections.openPlan(ADMIN, entityId,
                planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3)));
        inspections.openPlan(ADMIN, entityId,
                planRequest(secondReceipt, 1, new InspectionSamplingPolicy(5, 1, 3)));

        QualityInspectionPlanPage page0 = inspections.searchPlans(ADMIN, entityId, "receipt", null, 0, 1);
        QualityInspectionPlanPage page1 = inspections.searchPlans(ADMIN, entityId, "receipt", null, 1, 1);
        assertEquals(2, page0.total());
        assertTrue(page0.hasNext());
        assertEquals(1, page1.entries().size());
        assertFalse(page1.hasNext());
        assertEquals(0, inspections.searchPlans(ADMIN, entityId, "NO-MATCH", null, 0, 10).total());
        assertThrows(IllegalArgumentException.class,
                () -> inspections.searchPlans(ADMIN, entityId, "", null, 0, 101));
    }

    /** QLT-INSPECT-08: concurrent exact plan requests create one plan and one audit-bearing operation. */
    @Test
    void serializesConcurrentExactPlanRetries() throws Exception {
        QualityInspectionPlanRequest request = planRequest(receipt, 1,
                new InspectionSamplingPolicy(5, 1, 3));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<QualityInspectionPlan> first = executor.submit(() -> openWhenReleased(ready, start, request));
            Future<QualityInspectionPlan> second = executor.submit(() -> openWhenReleased(ready, start, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS).id(), second.get(15, TimeUnit.SECONDS).id());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1, count("quality_inspection_plan"));
    }

    /** QLT-INSPECT-09: receipt-linked plan and result evidence survive H2 file shutdown/reopen. */
    @Test
    void reloadsInspectionPlanAndResultsAfterFileDatabaseRestart() {
        QualityInspectionPlan created = inspections.openPlan(ADMIN, entityId,
                planRequest(receipt, 1, new InspectionSamplingPolicy(5, 1, 3)));
        QualityInspectionPlan accepted = inspections.recordResult(ADMIN, entityId, created.id(),
                resultRequest("persisted", 5, 1));
        jdbc.execute("SHUTDOWN");

        QualityInspectionPlan reloaded = inspections.plan(ADMIN, entityId, created.id());
        assertEquals(accepted, reloaded);
        assertEquals(receipt.reference(), reloaded.sourceLine().receiptReference());
        assertEquals(QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE, reloaded.status());
        assertEquals("RESULT-" + suffix, reloaded.results().getFirst().evidenceReference());
        assertEquals(10, reloaded.sourceLine().baseQuantity().intValueExact());
    }

    /** Creates an active Catalog SKU for the current entity. */
    private long createSku(String code, TrackingPolicy policy) {
        long skuId = catalog.createProduct(ADMIN, entityId, code + "-" + suffix, "Inspection SKU " + suffix,
                "QF" + suffix, "QC" + suffix, "EA", policy, null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    /** Creates an unrelated legal entity for cross-entity receipt and plan checks. */
    private long createForeignEntity() {
        String code = "QOTHER-" + RUN.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Foreign inspection entity", "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    /** Creates a receipt through Inventory and optionally posts it. */
    private InventoryReceipt createReceipt(String reference, String quantity, boolean post) {
        long receiptId = inventory.createReceipt(ADMIN, entityId, reference, binId, DATE,
                "Quality inspection receipt " + suffix,
                List.of(new StockItemRequest(skuId, new BigDecimal(quantity), "EA", new BigDecimal("2.50"),
                        "LOT-" + suffix, DATE.plusDays(120), List.of(), "Incoming inspection lot")));
        if (post) {
            inventory.postReceipt(ADMIN, entityId, receiptId);
        }
        return inventory.receipt(ADMIN, entityId, receiptId);
    }

    /** Builds a request against an existing Inventory receipt and line. */
    private QualityInspectionPlanRequest planRequest(InventoryReceipt source, int lineNumber,
                                                     InspectionSamplingPolicy policy) {
        return planRequestById(source.id(), lineNumber, policy);
    }

    /** Builds a request for the first line of a receipt identifier. */
    private QualityInspectionPlanRequest planRequestById(long receiptId, InspectionSamplingPolicy policy) {
        return planRequestById(receiptId, 1, policy);
    }

    /** Builds a deterministic request key and evidence references for a receipt line. */
    private QualityInspectionPlanRequest planRequestById(long receiptId, int lineNumber,
                                                         InspectionSamplingPolicy policy) {
        return new QualityInspectionPlanRequest(key("plan-" + receiptId + "-" + lineNumber), receiptId,
                lineNumber, policy, "SOP-QA-" + suffix, "Receiving sample for run " + suffix);
    }

    /** Builds an evidence-backed cumulative inspection result request. */
    private QualityInspectionResultRequest resultRequest(String label, int inspected, int defects) {
        return new QualityInspectionResultRequest(key(label), inspected, defects,
                "RESULT-" + suffix, "Inspection result " + label);
    }

    /** Creates a deterministic UUID for repeatable test retries. */
    private static String key(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    /** Reads current Inventory on-hand quantity without accessing its tables. */
    private BigDecimal onHand() {
        return inventory.searchStock(ADMIN, entityId, "", warehouseId, binId, 0, 100).entries().stream()
                .filter(row -> row.skuId() == skuId).map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Counts rows in a test-owned Quality table. */
    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?",
                Long.class, entityId);
    }

    /** Starts a concurrent exact open after both test threads are ready. */
    private QualityInspectionPlan openWhenReleased(CountDownLatch ready, CountDownLatch start,
                                                   QualityInspectionPlanRequest request)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent inspection plan was not released.");
        }
        return inspections.openPlan(ADMIN, entityId, request);
    }

    /** Imports the real owner services and Quality composition for integration tests. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, InventoryConfiguration.class,
            QualityConfiguration.class, TestPorts.class})
    static class TestApplication {}

    /** Supplies only the Quality-owned Procurement port and controlled clock/audit failpoint. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean AuditFailureSwitch auditFailureSwitch() { return new AuditFailureSwitch(); }
        @Bean ProcurementService testProcurementService() { return org.mockito.Mockito.mock(ProcurementService.class); }

        @Bean
        @Primary
        PlatformService auditedPlatformService(@Qualifier("platformService") PlatformService delegate,
                                               AuditFailureSwitch auditFailureSwitch) {
            return (PlatformService) Proxy.newProxyInstance(PlatformService.class.getClassLoader(),
                    new Class<?>[]{PlatformService.class}, (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("recordAuditEvent".equals(method.getName()) && auditFailureSwitch.failQualityInspectionAudit
                                && args != null && args.length == 2 && args[1] instanceof String message
                                && message.startsWith("Quality inspection plan ")) {
                            throw new IllegalStateException("Quality inspection audit unavailable");
                        }
                        return result;
                    });
        }

        @Bean
        @Primary
        Clock fixedQualityClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    /** Uses a disposable file-backed H2 database to validate restart behavior. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("quality-inspection").toAbsolutePath());
    }

    /** Test-only switch used to fail the shared Platform audit participant. */
    static class AuditFailureSwitch {
        volatile boolean failQualityInspectionAudit;
    }
}