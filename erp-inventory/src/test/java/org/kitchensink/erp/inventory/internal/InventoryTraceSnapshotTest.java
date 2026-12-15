// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceCompleteness;
import org.kitchensink.erp.inventory.api.InventoryTracePage;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Verifies stable, entity-scoped movement evidence snapshots against committed Inventory data. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_trace_snapshot;DB_CLOSE_DELAY=0",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryTraceSnapshotTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;

    private long entityId;
    private long skuId;
    private long binId;
    private String suffix;
    private String lotCode;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        String entityCode = "INV-TRACE-SNAP-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Trace snapshot test entity " + suffix, "USD");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, entityId, true);
        String familyCode = "ITF" + suffix;
        String categoryCode = "ITC" + suffix;
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, familyCode, "Trace snapshot family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "Trace snapshot category " + suffix, null);
        skuId = catalog.createProduct(ADMIN, entityId, "ITS" + suffix, "Snapshot lot", familyCode,
                categoryCode, "EA", TrackingPolicy.LOT, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "ITW" + suffix,
                "Trace snapshot warehouse", null);
        binId = inventory.createBin(ADMIN, entityId, warehouseId, "MAIN", "Main bin");
        lotCode = "TRACE-LOT-" + suffix;
    }

    /** INV-TRACE-SNAPSHOT-01: a later backdated movement cannot shift pages in an open snapshot. */
    @Test
    void snapshotPagesRemainStableWhenNewMovementArrivesBetweenPages() throws Exception {
        receive("SNAP-RCV-" + suffix, BigDecimal.valueOf(5), DATE);
        issue("SNAP-ISS-1-" + suffix, BigDecimal.ONE, DATE.plusDays(1));
        issue("SNAP-ISS-2-" + suffix, BigDecimal.ONE, DATE.plusDays(2));

        Instant asOf = Instant.now().plusSeconds(5);
        var snapshot = inventory.openTraceSnapshot(VIEWER, entityId, asOf);
        InventoryTracePage first = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 0, 2);
        assertEquals(3, first.total());
        assertTrue(first.hasNext());
        assertEquals(InventoryTraceCompleteness.COMPLETE, first.completeness());
        assertEquals(asOf, first.asOf());
        assertEquals(snapshot.movementHighWatermark(), first.movementHighWatermark());
        assertEquals(List.of("SNAP-ISS-2-" + suffix, "SNAP-ISS-1-" + suffix),
                first.entries().stream().map(entry -> entry.reference()).toList());

        CountDownLatch writerReady = new CountDownLatch(1);
        CountDownLatch insertAfterFirstPage = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var inserted = executor.submit(() -> {
                writerReady.countDown();
                if (!insertAfterFirstPage.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Snapshot test did not release its movement writer.");
                }
                return issue("SNAP-ISS-LATE-" + suffix, BigDecimal.ONE, DATE.minusDays(100));
            });
            assertTrue(writerReady.await(5, TimeUnit.SECONDS));
            insertAfterFirstPage.countDown();
            inserted.get(10, TimeUnit.SECONDS);
        } finally {
            insertAfterFirstPage.countDown();
            executor.shutdownNow();
        }

        InventoryTracePage second = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 1, 2);
        assertEquals(3, second.total());
        assertFalse(second.hasNext());
        assertEquals(List.of("SNAP-RCV-" + suffix),
                second.entries().stream().map(entry -> entry.reference()).toList());
        assertEquals(first, inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 0, 2));
        assertFalse(java.util.stream.Stream.concat(first.entries().stream(), second.entries().stream())
                .anyMatch(entry -> entry.reference().equals("SNAP-ISS-LATE-" + suffix)));

        var laterSnapshot = inventory.openTraceSnapshot(VIEWER, entityId, Instant.now().plusSeconds(5));
        InventoryTracePage later = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                laterSnapshot.snapshotToken(), 0, 2);
        InventoryTracePage laterLast = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                laterSnapshot.snapshotToken(), 1, 2);
        assertEquals(4, later.total());
        assertEquals("SNAP-ISS-2-" + suffix, later.entries().getFirst().reference());
        assertEquals("SNAP-ISS-LATE-" + suffix, laterLast.entries().getLast().reference());
        assertTrue(later.movementHighWatermark() > snapshot.movementHighWatermark());
    }

    /** INV-TRACE-SNAPSHOT-02: recorded time, return evidence, malformed tokens and entity boundaries are explicit. */
    @Test
    void snapshotUsesRecordedTimeAndRejectsMissingOrForeignEvidence() {
        receive("SNAP-ASOF-RCV-" + suffix, BigDecimal.valueOf(2), DATE.plusDays(300));
        var issue = issue("SNAP-ASOF-ISS-" + suffix, BigDecimal.ONE, DATE.plusDays(301));
        long returned = inventory.receiveReturn(ADMIN, entityId, "SNAP-ASOF-RETURN-" + suffix,
                issue.id(), 1, binId, BigDecimal.ONE, DATE.plusDays(302), true, "Trace return");
        assertTrue(returned > 0);
        issue("SNAP-ASOF-END-" + suffix, BigDecimal.valueOf(2), DATE.plusDays(303));

        var snapshot = inventory.openTraceSnapshot(VIEWER, entityId, Instant.now().plusSeconds(5));
        InventoryTracePage page = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 0, 10);
        assertEquals(4, page.total());
        assertEquals(InventoryTraceCompleteness.COMPLETE, page.completeness());
        var returnEntry = page.entries().stream().filter(entry -> entry.sourceType().equals("RETURN"))
                .findFirst().orElseThrow();
        assertEquals(Boolean.TRUE, returnEntry.restockable());
        assertEquals(issue.id(), returnEntry.sourceIssueMovementId().longValue());
        assertEquals(1, returnEntry.sourceIssueMovementLineNumber().intValue());

        var beforeMovement = inventory.openTraceSnapshot(VIEWER, entityId,
                Instant.parse("2000-01-01T00:00:00Z"));
        InventoryTracePage unavailable = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                beforeMovement.snapshotToken(), 0, 10);
        assertEquals(0, unavailable.total());
        assertEquals(InventoryTraceCompleteness.UNAVAILABLE, unavailable.completeness());
        assertTrue(unavailable.entries().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> inventory.traceBatch(VIEWER, entityId, skuId,
                lotCode, "not-a-snapshot-token", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> inventory.traceBatch(VIEWER, entityId, skuId,
                "MISSING-LOT", snapshot.snapshotToken(), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> inventory.traceBatch(VIEWER, entityId, skuId,
                lotCode, snapshot.snapshotToken(), -1, 10));
        assertThrows(IllegalArgumentException.class, () -> inventory.traceBatch(VIEWER, entityId, skuId,
                lotCode, snapshot.snapshotToken(), 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.openTraceSnapshot(VIEWER, entityId, null));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.openTraceSnapshot(VIEWER, entityId, Instant.MAX));

        String otherCode = "INV-TRACE-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other trace entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.traceBatch(ADMIN, otherEntity, skuId,
                lotCode, snapshot.snapshotToken(), 0, 10));
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        assertThrows(SecurityException.class, () -> inventory.openTraceSnapshot(VIEWER, entityId, Instant.now()));
        assertThrows(SecurityException.class, () -> inventory.traceBatch(VIEWER, entityId, skuId,
                lotCode, snapshot.snapshotToken(), 0, 10));
    }

    /** INV-TRACE-SNAPSHOT-03: page caps cannot be mistaken for a complete source trace. */
    @Test
    void snapshotReportsIncompleteWhenThePageBoundCannotReachAllEvidence() {
        List<StockItemRequest> lines = java.util.stream.IntStream.range(0, 100)
                .mapToObj(line -> lotItem(BigDecimal.ONE, "Page cap line " + line)).toList();
        for (int receiptNumber = 0; receiptNumber < 11; receiptNumber++) {
            String reference = "SNAP-CAP-" + suffix + "-" + receiptNumber;
            long receipt = inventory.createReceipt(ADMIN, entityId, reference, binId, DATE,
                    "Trace page cap fixture", lines);
            inventory.postReceipt(ADMIN, entityId, receipt);
        }

        var snapshot = inventory.openTraceSnapshot(VIEWER, entityId, Instant.now().plusSeconds(5));
        InventoryTracePage tooSmall = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 0, 1);
        assertEquals(1100, tooSmall.total());
        assertEquals(InventoryTraceCompleteness.INCOMPLETE, tooSmall.completeness());
        assertTrue(tooSmall.hasNext());
        InventoryTracePage capped = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 1000, 1);
        assertFalse(capped.hasNext());
        assertEquals(InventoryTraceCompleteness.INCOMPLETE, capped.completeness());

        InventoryTracePage largerPage = inventory.traceBatch(VIEWER, entityId, skuId, lotCode,
                snapshot.snapshotToken(), 0, 100);
        assertEquals(1100, largerPage.total());
        assertEquals(InventoryTraceCompleteness.COMPLETE, largerPage.completeness());
        assertTrue(largerPage.hasNext());
    }

    private void receive(String reference, BigDecimal quantity, LocalDate date) {
        long receipt = inventory.createReceipt(ADMIN, entityId, reference, binId, date, "Trace receipt",
                List.of(lotItem(quantity, "Snapshot receipt line")));
        inventory.postReceipt(ADMIN, entityId, receipt);
    }

    private InventoryMovement issue(String reference, BigDecimal quantity, LocalDate date) {
        return inventory.issue(ADMIN, entityId, reference, binId, date, "Trace issue",
                List.of(new StockItemRequest(skuId, quantity, "EA", BigDecimal.ZERO,
                        lotCode, null, List.of(), "Snapshot issue line")));
    }

    private StockItemRequest lotItem(BigDecimal quantity, String memo) {
        return new StockItemRequest(skuId, quantity, "EA", new BigDecimal("3.00"),
                lotCode, DATE.plusDays(365), List.of(), memo);
    }
}