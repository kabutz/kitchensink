// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityDefectSnapshot;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.api.QualityRecordDraft;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies aggregate Quality defect snapshots from real case and receipt-sampling operations. */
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
class QualityDefectSnapshotServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant NOW = Instant.parse("2030-07-12T10:00:00Z");
    private static final InspectionSamplingPolicy POLICY = new InspectionSamplingPolicy(5, 1, 2);
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired QualityInspectionPlanService inspections;
    @Autowired QualityService quality;
    @Autowired JdbcTemplate jdbc;

    private long entityId;
    private String suffix;
    private InventoryReceipt receipt;

    /** Creates one entity and posted lot receipt for each aggregate test. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        String entityCode = "QDEF-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Quality defect test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(entityCode))
                .findFirst().orElseThrow().id();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, entityId) == 0) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String familyCode = "QDF" + suffix;
        String categoryCode = "QDC" + suffix;
        catalog.createFamily(ADMIN, entityId, familyCode, "Quality defect family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "Quality defect category " + suffix, null);
        long skuId = catalog.createProduct(ADMIN, entityId, "QDEF-SKU-" + suffix, "Quality defect lot " + suffix,
                familyCode, categoryCode, "EA", TrackingPolicy.LOT, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QWH", "Quality warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA", "Quality receiving bin");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "QDEF-RECEIPT-" + suffix, binId,
                LocalDate.of(2030, 7, 12), "Quality defect source " + suffix,
                List.of(new StockItemRequest(skuId, new BigDecimal("10"), "EA", new BigDecimal("2.50"),
                        "LOT-" + suffix, LocalDate.of(2030, 11, 9), List.of(), "Inspection source")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        receipt = inventory.receipt(ADMIN, entityId, receiptId);
    }

    /** QLT-DEFECT-01: matches the worked case, cumulative-delta, early-rejection and terminal totals. */
    @Test
    void reportsWorkedExampleTotalsAndCurrentCaseStatuses() {
        Instant from = NOW.minusSeconds(10 * 86_400L);
        Instant before = NOW.minusSeconds(86_400L);
        Instant generatedAt = NOW.minusSeconds(43_200L);
        createCase("NC-OPEN-1", from, QualityRecordStatus.OPEN);
        createCase("NC-REVIEW", from.plusSeconds(86_400L), QualityRecordStatus.UNDER_REVIEW);
        createCase("NC-ACTION", from.plusSeconds(2 * 86_400L), QualityRecordStatus.ACTION_REQUIRED);
        createCase("NC-OPEN-2", from.plusSeconds(3 * 86_400L), QualityRecordStatus.OPEN);

        QualityInspectionPlan rejectedEarly = openPlan("worked-A");
        assertEquals(QualityInspectionPlanStatus.SAMPLE_REJECTED,
                record(rejectedEarly, "worked-A-final", 2, 2).status());
        setResultTime(rejectedEarly, 1, from);

        QualityInspectionPlan accepted = openPlan("worked-B");
        record(accepted, "worked-B-final", 5, 1);
        setResultTime(accepted, 1, from.plusSeconds(86_400L));

        QualityInspectionPlan partial = openPlan("worked-C");
        record(partial, "worked-C-partial", 2, 0);
        setResultTime(partial, 1, from.plusSeconds(2 * 86_400L));

        QualityInspectionPlan priorPeriod = openPlan("worked-D");
        record(priorPeriod, "worked-D-prior", 3, 1);
        record(priorPeriod, "worked-D-terminal", 5, 2);
        setResultTime(priorPeriod, 1, from.minusSeconds(86_400L));
        setResultTime(priorPeriod, 2, from.plusSeconds(3 * 86_400L));

        QualityDefectSnapshot snapshot = quality.qualityDefectSnapshot(ADMIN, entityId, from, before, generatedAt);

        assertEquals(4, snapshot.nonconformanceCases());
        assertEquals(Map.of(QualityRecordStatus.OPEN, 2L, QualityRecordStatus.UNDER_REVIEW, 1L,
                QualityRecordStatus.ACTION_REQUIRED, 1L, QualityRecordStatus.RESOLVED, 0L,
                QualityRecordStatus.CLOSED, 0L), snapshot.nonconformanceCasesByStatus());
        assertEquals(11, snapshot.inspectedUnits());
        assertEquals(4, snapshot.observedDefects());
        assertEquals(3, snapshot.terminalPlans());
        assertEquals(2, snapshot.rejectedPlans());
        assertEquals(generatedAt, snapshot.generatedAt());
        assertEquals(NOW, snapshot.sourceSnapshotAt());
    }

    /** QLT-DEFECT-02: the source interval includes its start and excludes its exclusive end. */
    @Test
    void appliesHalfOpenResultBoundaries() {
        Instant from = NOW.minusSeconds(2 * 86_400L);
        Instant before = NOW.minusSeconds(86_400L);
        QualityInspectionPlan beforePlan = openPlan("boundary-before");
        record(beforePlan, "boundary-before-result", 1, 0);
        setResultTime(beforePlan, 1, from.minusNanos(1));
        QualityInspectionPlan startPlan = openPlan("boundary-start");
        record(startPlan, "boundary-start-result", 1, 0);
        setResultTime(startPlan, 1, from);
        QualityInspectionPlan endPlan = openPlan("boundary-end");
        record(endPlan, "boundary-end-result", 1, 0);
        setResultTime(endPlan, 1, before);

        QualityDefectSnapshot snapshot = quality.qualityDefectSnapshot(ADMIN, entityId, from, before, NOW);

        assertEquals(1, snapshot.inspectedUnits());
        assertEquals(0, snapshot.observedDefects());
        assertEquals(0, snapshot.terminalPlans());
    }

    /** QLT-DEFECT-03: events after the report cutoff are excluded even inside the requested interval. */
    @Test
    void excludesEventsLaterThanGeneratedAt() {
        Instant generatedAt = NOW.minusSeconds(3_600L);
        Instant from = NOW.minusSeconds(86_400L);
        Instant before = NOW.plusSeconds(86_400L);
        createCase("NC-GENERATED-BEFORE", generatedAt.minusSeconds(1), QualityRecordStatus.OPEN);
        createCase("NC-GENERATED-AFTER", generatedAt.plusSeconds(1), QualityRecordStatus.OPEN);
        QualityInspectionPlan included = openPlan("generated-before");
        record(included, "generated-before-result", 1, 0);
        setResultTime(included, 1, generatedAt.minusNanos(1));
        QualityInspectionPlan excluded = openPlan("generated-after");
        record(excluded, "generated-after-result", 1, 0);
        setResultTime(excluded, 1, generatedAt.plusSeconds(1));

        QualityDefectSnapshot snapshot = quality.qualityDefectSnapshot(ADMIN, entityId, from, before, generatedAt);

        assertEquals(1, snapshot.nonconformanceCases());
        assertEquals(Map.of(QualityRecordStatus.OPEN, 1L, QualityRecordStatus.UNDER_REVIEW, 0L,
                QualityRecordStatus.ACTION_REQUIRED, 0L, QualityRecordStatus.RESOLVED, 0L,
                QualityRecordStatus.CLOSED, 0L), snapshot.nonconformanceCasesByStatus());
        assertEquals(1, snapshot.inspectedUnits());
        assertEquals(generatedAt, snapshot.generatedAt());
        assertEquals(NOW, snapshot.sourceSnapshotAt());
    }

    /** QLT-DEFECT-04: empty source populations remain zero and entity/administrator access is enforced. */
    @Test
    void returnsCompleteEmptyStateAndDeniesUnauthorizedEntityAccess() {
        QualityDefectSnapshot empty = quality.qualityDefectSnapshot(ADMIN, entityId,
                NOW.minusSeconds(1), NOW.plusSeconds(1), NOW);

        assertEquals(0, empty.nonconformanceCases());
        assertEquals(0, empty.inspectedUnits());
        assertEquals(0, empty.observedDefects());
        assertEquals(0, empty.terminalPlans());
        assertEquals(0, empty.rejectedPlans());
        assertEquals(Map.of(QualityRecordStatus.OPEN, 0L, QualityRecordStatus.UNDER_REVIEW, 0L,
                QualityRecordStatus.ACTION_REQUIRED, 0L, QualityRecordStatus.RESOLVED, 0L,
                QualityRecordStatus.CLOSED, 0L), empty.nonconformanceCasesByStatus());
        assertThrows(IllegalArgumentException.class, () -> quality.qualityDefectSnapshot(ADMIN, entityId,
                NOW, NOW, NOW));
        assertThrows(SecurityException.class, () -> quality.qualityDefectSnapshot(VIEWER, entityId,
                NOW.minusSeconds(1), NOW.plusSeconds(1), NOW));

        platform.setPersonaEntityAccess(ADMIN, entityId, "viewer", false);
        assertThrows(SecurityException.class, () -> quality.qualityDefectSnapshot(VIEWER, entityId,
                NOW.minusSeconds(1), NOW.plusSeconds(1), NOW));
    }

    /** QLT-DEFECT-05: malformed persisted timestamps fail the source read instead of becoming zero activity. */
    @Test
    void rejectsMalformedResultEvidence() {
        QualityInspectionPlan plan = openPlan("malformed-result");
        record(plan, "malformed-result-event", 2, 1);
        jdbc.update("UPDATE quality_inspection_result SET recorded_at = 'not-an-instant' "
                + "WHERE entity_id = ? AND plan_id = ? AND result_number = 1", entityId, plan.id());

        assertThrows(IllegalStateException.class, () -> quality.qualityDefectSnapshot(ADMIN, entityId,
                NOW.minusSeconds(86_400L), NOW.plusSeconds(86_400L), NOW));
    }

    /** Creates a case in its requested current state and pins its creation instant for the report interval.
     * @param reference deterministic test reference
     * @param createdAt source creation instant
     * @param status desired current state
     * @return persisted case identifier
     */
    private long createCase(String reference, Instant createdAt, QualityRecordStatus status) {
        long id = quality.createRecord(ADMIN, entityId, new QualityRecordDraft(QualityRecordType.NONCONFORMANCE,
                reference + "-" + suffix, "Quality defect test case " + reference, null, null, null, null, null));
        if (status == QualityRecordStatus.UNDER_REVIEW || status == QualityRecordStatus.ACTION_REQUIRED) {
            quality.transition(ADMIN, entityId, QualityRecordType.NONCONFORMANCE, id,
                    QualityRecordStatus.UNDER_REVIEW, "Begin investigation.");
        }
        if (status == QualityRecordStatus.ACTION_REQUIRED) {
            quality.transition(ADMIN, entityId, QualityRecordType.NONCONFORMANCE, id,
                    QualityRecordStatus.ACTION_REQUIRED, "Corrective action is required.");
        }
        jdbc.update("UPDATE quality_record SET created_at = ? WHERE entity_id = ? AND id = ?",
                Timestamp.from(createdAt), entityId, id);
        return id;
    }

    /** Opens a plan against the existing posted receipt line.
     * @param label unique test label
     * @return persisted inspection plan
     */
    private QualityInspectionPlan openPlan(String label) {
        return inspections.openPlan(ADMIN, entityId, new QualityInspectionPlanRequest(key("plan-" + label),
                receipt.id(), 1, POLICY, "SOP-" + suffix, "Quality defect sample " + label));
    }

    /** Records one cumulative result through the public Quality operation.
     * @param plan target plan
     * @param label unique result label
     * @param inspected cumulative inspected units
     * @param defects cumulative observed defects
     * @return updated plan
     */
    private QualityInspectionPlan record(QualityInspectionPlan plan, String label, int inspected, int defects) {
        return inspections.recordResult(ADMIN, entityId, plan.id(), new QualityInspectionResultRequest(
                key("result-" + label), inspected, defects, "EVIDENCE-" + suffix + "-" + label,
                "Inspection result " + label));
    }

    /** Sets a deterministic source event instant after creating the result through its public API.
     * @param plan source plan
     * @param resultNumber ordered result number
     * @param recordedAt controlled event time
     */
    private void setResultTime(QualityInspectionPlan plan, int resultNumber, Instant recordedAt) {
        assertEquals(1, jdbc.update("UPDATE quality_inspection_result SET recorded_at = ? "
                        + "WHERE entity_id = ? AND plan_id = ? AND result_number = ?",
                recordedAt.toString(), entityId, plan.id(), resultNumber));
    }

    /** Creates a repeatable request key for this integration fixture.
     * @param value deterministic source text
     * @return canonical UUID request key
     */
    private static String key(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    /** Supplies an isolated file-backed H2 database to the shared Quality integration test application. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("quality-defect-snapshot").toAbsolutePath());
    }
}