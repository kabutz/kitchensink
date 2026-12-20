// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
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
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryQualityHold;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Inventory-owned quality hold behavior (#376): availability, partial release, idempotency,
 * entity scope, rollback and concurrent reservation/release. Each test uses a fresh entity,
 * so tests commit for real and need no cleanup.
 */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_hold_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryQualityHoldTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    private long entityId;
    private long bin;
    private long secondBin;
    private long bulkSku;
    private long lotSku;
    private long serialSku;
    private String suffix;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        String entityCode = "HOLD-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Hold test entity " + suffix, "USD");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, "HF" + suffix, "Hold family");
        catalog.createCategory(ADMIN, entityId, "HC" + suffix, "Hold category", null);
        bulkSku = createSku("HOLD-BULK", TrackingPolicy.BULK);
        lotSku = createSku("HOLD-LOT", TrackingPolicy.LOT);
        serialSku = createSku("HOLD-SERIAL", TrackingPolicy.SERIAL);
        long warehouse = inventory.createWarehouse(ADMIN, entityId, "HWH" + suffix, "Hold warehouse", null);
        bin = inventory.createBin(ADMIN, entityId, warehouse, "MAIN", "Main bin");
        secondBin = inventory.createBin(ADMIN, entityId, warehouse, "PICK", "Picking bin");
    }

    /** The #412 worked case: onHand 10, reserved 2; hold 5, reserve 4 fails, release 2, reserve 4 works. */
    @Test
    void heldStockIsExcludedFromAvailabilityUntilPartiallyReleased() {
        receive(bulkSku, "HR-1", "10", null, List.of());
        inventory.reserve(ADMIN, entityId, "HR-RES-A", bulkSku, new BigDecimal("2"), "EA", DATE, null, null);
        assertBalance(bulkSku, "10", "2", "0", "8");

        InventoryQualityHold hold = inventory.placeQualityHold(ADMIN, entityId, "H-1", bulkSku, bin,
                "@BULK", new BigDecimal("5"), "EA", "INSP-1/L1", "Incoming inspection");
        assertEquals("HELD", hold.status());
        assertEquals(new BigDecimal("5.000000"), hold.remainingQuantity());
        assertBalance(bulkSku, "10", "2", "5", "3");
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "HR-RES-B",
                bulkSku, new BigDecimal("4"), "EA", DATE, null, null));

        InventoryQualityHold partial = inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "R-1",
                new BigDecimal("2"), "EA", "DISP-1", "Accepted by Quality");
        assertEquals("PARTIAL", partial.status());
        assertEquals(new BigDecimal("3.000000"), partial.remainingQuantity());
        assertBalance(bulkSku, "10", "2", "3", "5");
        inventory.reserve(ADMIN, entityId, "HR-RES-B", bulkSku, new BigDecimal("4"), "EA", DATE, null, null);
        assertBalance(bulkSku, "10", "6", "3", "1");

        InventoryQualityHold released = inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "R-2",
                new BigDecimal("3"), "EA", "DISP-2", "Accepted by Quality");
        assertEquals("RELEASED", released.status());
        assertEquals(List.of("HOLD", "RELEASE", "RELEASE"),
                released.events().stream().map(event -> event.eventType()).toList());
        assertBalance(bulkSku, "10", "6", "0", "4");
        assertEquals(new BigDecimal("40.00"), inventory.valuation(VIEWER, entityId, null).totalValue(),
                "holds and releases never change FIFO value");
    }

    /** Held quantity cannot be issued, transferred or removed by a count variance, and rejects leave no trace. */
    @Test
    void directConsumersRespectHeldQuantityAndRollBack() {
        receive(bulkSku, "HC-1", "10", null, List.of());
        inventory.placeQualityHold(ADMIN, entityId, "H-CONSUME", bulkSku, bin, "@BULK",
                new BigDecimal("6"), "EA", "INSP-C", "Hold");
        int movements = movementCount();
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId, "HC-ISS", bin, DATE,
                "Too much", List.of(item(bulkSku, "5", "EA", "0", null, List.of()))));
        long transfer = inventory.createTransfer(ADMIN, entityId, "HC-TRF", bin, secondBin, DATE, "Move",
                List.of(item(bulkSku, "5", "EA", "0", null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "HC-ADJ", bin,
                bulkSku, new BigDecimal("-5"), "EA", null, DATE, null, null, List.of(), "Write-off"));
        assertEquals(movements, movementCount(), "rejected consumers post no movement");
        assertBalance(bulkSku, "10", "0", "6", "4");

        inventory.issue(ADMIN, entityId, "HC-OK", bin, DATE, "Within availability",
                List.of(item(bulkSku, "4", "EA", "0", null, List.of())));
        assertBalance(bulkSku, "6", "0", "6", "0");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_quality_hold WHERE entity_id = ? "
                + "AND released_quantity <> 0", Integer.class, entityId));
    }

    /** A count that would remove held stock fails; the hold survives. */
    @Test
    void countVarianceCannotRemoveHeldStock() {
        receive(bulkSku, "HK-1", "10", null, List.of());
        inventory.placeQualityHold(ADMIN, entityId, "H-COUNT", bulkSku, bin, "@BULK",
                new BigDecimal("8"), "EA", "INSP-K", "Hold");
        long count = inventory.createCount(ADMIN, entityId, "HK-COUNT", bin, DATE);
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", new BigDecimal("1"));
        assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, count));
        assertBalance(bulkSku, "10", "0", "8", "2");
    }

    /** Exact retries are replays; changed payloads and duplicate findings are rejected with no side effects. */
    @Test
    void holdAndReleaseRetriesAreIdempotentAndChangedPayloadsReject() {
        receive(bulkSku, "HI-1", "10", null, List.of());
        InventoryQualityHold hold = inventory.placeQualityHold(ADMIN, entityId, "H-IDEM", bulkSku, bin,
                "@BULK", new BigDecimal("4"), "EA", "INSP-I/L1", "Inspect");
        int audits = platform.audit(ADMIN).size();
        assertEquals(hold, inventory.placeQualityHold(ADMIN, entityId, "H-IDEM", bulkSku, bin,
                "@BULK", new BigDecimal("4"), "EA", "INSP-I/L1", "Inspect"));
        assertEquals(audits, platform.audit(ADMIN).size(), "an exact retry records no audit");
        assertBalance(bulkSku, "10", "0", "4", "6");
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-IDEM",
                bulkSku, bin, "@BULK", new BigDecimal("5"), "EA", "INSP-I/L1", "Inspect"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-IDEM",
                bulkSku, bin, "@BULK", new BigDecimal("4"), "EA", "INSP-I/L2", "Inspect"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-IDEM",
                bulkSku, bin, "@BULK", new BigDecimal("4"), "EA", "INSP-I/L1", "Different reason"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-OTHER",
                bulkSku, bin, "@BULK", new BigDecimal("1"), "EA", "INSP-I/L1", "Same finding, new key"));
        assertBalance(bulkSku, "10", "0", "4", "6");

        InventoryQualityHold first = inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "R-IDEM",
                new BigDecimal("1"), "EA", "DISP-I", "Accepted");
        assertEquals(first, inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "R-IDEM",
                new BigDecimal("1"), "EA", "DISP-I", "Accepted"));
        assertThrows(IllegalArgumentException.class, () -> inventory.releaseQualityHold(ADMIN, entityId, hold.id(),
                "R-IDEM", new BigDecimal("2"), "EA", "DISP-I", "Accepted"));
        assertThrows(IllegalArgumentException.class, () -> inventory.releaseQualityHold(ADMIN, entityId, hold.id(),
                "R-IDEM", new BigDecimal("1"), "EA", "DISP-X", "Accepted"));
        assertThrows(IllegalArgumentException.class, () -> inventory.releaseQualityHold(ADMIN, entityId, hold.id(),
                "R-TOO-MUCH", new BigDecimal("4"), "EA", "DISP-I2", "More than remains"));
        assertEquals(2, inventory.qualityHold(VIEWER, entityId, hold.id()).events().size());
        assertBalance(bulkSku, "10", "0", "3", "7");
    }

    /** Lot holds resolve the stored lot code; serial holds are exactly one unit and block reservation. */
    @Test
    void lotAndSerialIdentitiesAreResolvedAndEnforced() {
        receive(lotSku, "HL-1", "6", "LOT-A", List.of());
        receive(serialSku, "HS-1", "2", null, List.of("SN-1", "SN-2"));

        InventoryQualityHold lot = inventory.placeQualityHold(ADMIN, entityId, "H-LOT", lotSku, bin,
                "lot-a", new BigDecimal("6"), "EA", "INSP-L", "Lot inspection");
        assertEquals("LOT-A", lot.batchCode());
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "HL-RES", lotSku,
                BigDecimal.ONE, "EA", DATE, "LOT-A", null));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-LOT-X",
                lotSku, bin, "LOT-MISSING", BigDecimal.ONE, "EA", "INSP-LX", "Unknown lot"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-LOT-BULK",
                lotSku, bin, "@BULK", BigDecimal.ONE, "EA", "INSP-LB", "Wrong selector"));

        inventory.placeQualityHold(ADMIN, entityId, "H-SN1", serialSku, bin, "SN-1",
                BigDecimal.ONE, "EA", "INSP-S1", "Serial inspection");
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "HS-RES", serialSku,
                BigDecimal.ONE, "EA", DATE, null, "SN-1"));
        inventory.reserve(ADMIN, entityId, "HS-RES-2", serialSku, BigDecimal.ONE, "EA", DATE, null, "SN-2");
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-SN2",
                serialSku, bin, "SN-2", BigDecimal.ONE, "EA", "INSP-S2", "Already reserved"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-SN-2U",
                serialSku, bin, "SN-1", new BigDecimal("2"), "EA", "INSP-S3", "Two units of one serial"));
    }

    /** A hold cannot claim reserved stock, an empty or foreign bin, or insufficient quantity; failures change nothing. */
    @Test
    void holdValidationRejectsWithoutSideEffects() {
        receive(bulkSku, "HV-1", "5", null, List.of());
        inventory.reserve(ADMIN, entityId, "HV-RES", bulkSku, new BigDecimal("4"), "EA", DATE, null, null);
        int audits = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-V1",
                bulkSku, bin, "@BULK", new BigDecimal("2"), "EA", "INSP-V1", "Only 1 unreserved"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-V2",
                bulkSku, secondBin, "@BULK", BigDecimal.ONE, "EA", "INSP-V2", "Wrong bin"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-V3",
                bulkSku, bin, "@BULK", BigDecimal.ZERO, "EA", "INSP-V3", "Zero"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, "H-V4",
                bulkSku, bin, "@BULK", BigDecimal.ONE, "KG", "INSP-V4", "Unknown unit"));
        assertThrows(IllegalArgumentException.class, () -> inventory.placeQualityHold(ADMIN, entityId, " ",
                bulkSku, bin, "@BULK", BigDecimal.ONE, "EA", "INSP-V5", "Blank key"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_quality_hold WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(audits, platform.audit(ADMIN).size());
        assertBalance(bulkSku, "5", "4", "0", "1");
        inventory.placeQualityHold(ADMIN, entityId, "H-V6", bulkSku, bin, "@BULK", BigDecimal.ONE, "EA",
                "INSP-V6", "Exactly the unreserved remainder");
        assertBalance(bulkSku, "5", "4", "1", "0");
    }

    /** Writers must be administrators and every operation is scoped to the caller's entity. */
    @Test
    void authorizationAndEntityIsolation() {
        receive(bulkSku, "HA-1", "5", null, List.of());
        InventoryQualityHold hold = inventory.placeQualityHold(ADMIN, entityId, "H-AUTH", bulkSku, bin,
                "@BULK", new BigDecimal("2"), "EA", "INSP-A", "Hold");
        assertThrows(SecurityException.class, () -> inventory.placeQualityHold(VIEWER, entityId, "H-V", bulkSku,
                bin, "@BULK", BigDecimal.ONE, "EA", "INSP-AV", "Viewer"));
        assertThrows(SecurityException.class, () -> inventory.releaseQualityHold(VIEWER, entityId, hold.id(),
                "R-V", BigDecimal.ONE, "EA", "DISP-V", "Viewer"));
        assertEquals(hold, inventory.qualityHold(VIEWER, entityId, hold.id()));

        platform.createLegalEntity(ADMIN, "HOLD-OTHER-" + suffix, "Other entity", "USD");
        long other = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals("HOLD-OTHER-" + suffix)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.qualityHold(ADMIN, other, hold.id()));
        assertThrows(IllegalArgumentException.class, () -> inventory.releaseQualityHold(ADMIN, other, hold.id(),
                "R-X", BigDecimal.ONE, "EA", "DISP-X", "Wrong entity"));
        assertBalance(bulkSku, "5", "0", "2", "3");
    }

    /** From onHand 10, reserved 2, held 5: a 4-unit reservation races a 2-unit release; both serial orders hold. */
    @Test
    void concurrentReservationAndPartialReleaseNeverSpendHeldStock() throws Exception {
        receive(bulkSku, "HX-1", "10", null, List.of());
        inventory.reserve(ADMIN, entityId, "HX-RES-A", bulkSku, new BigDecimal("2"), "EA", DATE, null, null);
        InventoryQualityHold hold = inventory.placeQualityHold(ADMIN, entityId, "H-RACE", bulkSku, bin,
                "@BULK", new BigDecimal("5"), "EA", "INSP-X", "Hold");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        boolean reserved;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var reserve = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    inventory.reserve(ADMIN, entityId, "HX-RES-B", bulkSku, new BigDecimal("4"), "EA",
                            DATE, null, null);
                    return true;
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            });
            var release = executor.submit(() -> {
                ready.countDown();
                start.await();
                return inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "R-RACE",
                        new BigDecimal("2"), "EA", "DISP-X", "Accepted");
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            reserved = reserve.get(10, TimeUnit.SECONDS);
            assertEquals("PARTIAL", release.get(10, TimeUnit.SECONDS).status());
        }
        if (reserved) {
            assertBalance(bulkSku, "10", "6", "3", "1");
        } else {
            assertBalance(bulkSku, "10", "2", "3", "5");
        }
        InventoryBalance row = stock(bulkSku);
        assertTrue(row.reserved().add(row.qualityHeld()).compareTo(row.onHand()) <= 0);
    }

    /** The database check constraint backstops the service invariant reserved + held <= on hand. */
    @Test
    void databaseRejectsBalanceThatOverlapsReservedAndHeldStock() {
        receive(bulkSku, "HD-1", "10", null, List.of());
        inventory.reserve(ADMIN, entityId, "HD-RES", bulkSku, new BigDecimal("6"), "EA", DATE, null, null);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE inventory_balance SET quality_held = 5 WHERE entity_id = ?", entityId));
        assertNotEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_balance WHERE entity_id = ?",
                Integer.class, entityId));
    }

    private void assertBalance(long sku, String onHand, String reserved, String held, String available) {
        InventoryBalance row = stock(sku);
        assertEquals(new BigDecimal(onHand).setScale(6), row.onHand());
        assertEquals(new BigDecimal(reserved).setScale(6), row.reserved());
        assertEquals(new BigDecimal(held).setScale(6), row.qualityHeld());
        assertEquals(new BigDecimal(available).setScale(6), row.available());
    }

    private InventoryBalance stock(long sku) {
        String code = catalog.sku(ADMIN, entityId, sku).sku();
        return inventory.searchStock(VIEWER, entityId, code, null, bin, 0, 10).entries().getFirst();
    }

    private int movementCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private long createSku(String code, TrackingPolicy tracking) {
        long id = catalog.createProduct(ADMIN, entityId, code + suffix, code + " product", "HF" + suffix,
                "HC" + suffix, "EA", tracking, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    private void receive(long sku, String reference, String quantity, String lot, List<String> serials) {
        long receipt = inventory.createReceipt(ADMIN, entityId, reference, bin, DATE, "Receipt " + reference,
                List.of(item(sku, quantity, "EA", "4", lot, serials)));
        inventory.postReceipt(ADMIN, entityId, receipt);
    }

    private static StockItemRequest item(long skuId, String quantity, String unit, String cost, String lot,
                                         List<String> serials) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), unit, new BigDecimal(cost), lot, null,
                serials, "Test movement");
    }
}
