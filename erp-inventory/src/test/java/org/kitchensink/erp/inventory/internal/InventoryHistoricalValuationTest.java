// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryValuationDay;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies daily on-hand FIFO values against posted public Inventory movement behavior. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_historical_valuation_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryHistoricalValuationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 1, 1);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    private long entityId;
    private long skuId;
    private long warehouseId;
    private long sourceBinId;
    private long destinationBinId;
    private String suffix;
    private int receiptSequence;

    /** Creates an isolated EUR entity, bulk SKU and two bins for physical stock movements. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        receiptSequence = 0;
        String entityCode = "HIST-INV-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Historical valuation test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        String family = "HIF" + suffix;
        String category = "HIC" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "Historical valuation family " + suffix);
        catalog.createCategory(ADMIN, entityId, category, "Historical valuation category " + suffix, null);
        skuId = catalog.createProduct(ADMIN, entityId, "HIS" + suffix, "Historical valuation SKU",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        warehouseId = inventory.createWarehouse(ADMIN, entityId, "HIWH" + suffix,
                "Historical valuation warehouse", null);
        sourceBinId = inventory.createBin(ADMIN, entityId, warehouseId, "SOURCE", "Source bin");
        destinationBinId = inventory.createBin(ADMIN, entityId, warehouseId, "DEST", "Destination bin");
    }

    /** INV-VALUATION-HISTORY-01: dated movements, FIFO costs, transit, returns and no-movement days reconcile. */
    @Test
    void dailyValuesFollowPhysicalMovementCostAndMatchCurrentValuation() {
        long receiptId = receipt(DATE, "10", "10.00");
        inventory.postReceipt(ADMIN, entityId, receiptId);
        InventoryMovement issue = inventory.issue(ADMIN, entityId, "HIST-ISS-" + suffix, sourceBinId,
                DATE.plusDays(1), "Partial FIFO issue", List.of(line("4", "Partial FIFO issue")));
        assertEquals(new BigDecimal("40.00"), issue.lines().getFirst().extendedCost());

        long secondReceipt = receipt(DATE.plusDays(3), "2", "5.00");
        inventory.postReceipt(ADMIN, entityId, secondReceipt);
        inventory.adjust(ADMIN, entityId, "HIST-ADJ-" + suffix, sourceBinId, skuId,
                BigDecimal.ONE, "EA", new BigDecimal("7.00"), DATE.plusDays(4), null, null,
                List.of(), "Positive historical adjustment");

        long countId = inventory.createCount(ADMIN, entityId, "HIST-COUNT-" + suffix,
                sourceBinId, DATE.plusDays(5));
        inventory.recordCount(ADMIN, entityId, countId, skuId, "@BULK", new BigDecimal("10"));
        inventory.postCount(ADMIN, entityId, countId);

        InventoryValuationSeries beforeTransferReceipt = inventory.valuationByDay(
                ADMIN, entityId, DATE, DATE.plusDays(6));
        assertEquals(InventoryValuationCompleteness.COMPLETE, beforeTransferReceipt.completeness());
        assertEquals("EUR", beforeTransferReceipt.currency());
        assertEquals(new BigDecimal("60.00"), beforeTransferReceipt.days().get(2).value());
        assertEquals(new BigDecimal("84.00"), beforeTransferReceipt.days().get(5).value());

        long transferId = inventory.createTransfer(ADMIN, entityId, "HIST-XFER-" + suffix,
                sourceBinId, destinationBinId, DATE.plusDays(6), "Historical stock transfer",
                List.of(line("1", "Historical transfer")));
        inventory.dispatchTransfer(ADMIN, entityId, transferId);
        InventoryValuationSeries inTransit = inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(6));
        assertEquals(InventoryValuationCompleteness.COMPLETE, inTransit.completeness());
        assertEquals(new BigDecimal("74.00"), inTransit.days().getLast().value(),
                "Value dispatched but not received is not on-hand.");
        inventory.receiveTransfer(ADMIN, entityId, transferId);

        inventory.receiveReturn(ADMIN, entityId, "HIST-CRET-" + suffix, issue.id(), 1,
                destinationBinId, BigDecimal.ONE, DATE.plusDays(7), true, "Restock customer return");
        inventory.issueSupplierReturn(ADMIN, entityId, RUN.get(), receiptId, 1,
                BigDecimal.ONE, List.of(), DATE.plusDays(8), "Return original receipt layer");

        InventoryValuationSeries beforeAvailabilityChanges = inventory.valuationByDay(
                ADMIN, entityId, DATE, DATE.plusDays(8));
        inventory.reserve(ADMIN, entityId, "HIST-RES-" + suffix, skuId, BigDecimal.ONE,
                "EA", DATE.plusDays(9), null, null);
        inventory.placeQualityHold(ADMIN, entityId, "HIST-HOLD-" + suffix, skuId, destinationBinId,
                "@BULK", BigDecimal.ONE, "EA", "HIST-INSP-" + suffix, "Historical quality hold");
        InventoryValuationSeries series = inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(8));
        assertEquals(InventoryValuationCompleteness.COMPLETE, series.completeness());
        assertEquals(beforeAvailabilityChanges, series);
        assertEquals(List.of(new BigDecimal("100.00"), new BigDecimal("60.00"), new BigDecimal("60.00"),
                        new BigDecimal("70.00"), new BigDecimal("77.00"), new BigDecimal("84.00"),
                        new BigDecimal("84.00"), new BigDecimal("94.00"), new BigDecimal("84.00")),
                series.days().stream().map(InventoryValuationDay::value).toList());
        assertEquals(inventory.valuation(ADMIN, entityId, null).totalValue(), series.days().getLast().value());
    }

    /** INV-VALUATION-HISTORY-02: missing legacy movement lines return no fabricated daily values. */
    @Test
    void missingMovementEvidenceProducesAnEmptyIncompleteSeries() {
        long receiptId = receipt(DATE, "1", "2.00");
        long movementId = inventory.postReceipt(ADMIN, entityId, receiptId);
        jdbc.update("DELETE FROM inventory_movement_line WHERE entity_id = ? AND movement_id = ?",
                entityId, movementId);

        InventoryValuationSeries series = inventory.valuationByDay(ADMIN, entityId, DATE, DATE);

        assertEquals(InventoryValuationCompleteness.INCOMPLETE, series.completeness());
        assertTrue(series.days().isEmpty());
        assertEquals(new BigDecimal("2.00"), inventory.valuation(ADMIN, entityId, null).totalValue());
    }

    /** INV-VALUATION-HISTORY-03: empty dates are zero, while invalid ranges and denied reads are rejected. */
    @Test
    void emptySeriesHasEveryDateAndRangeAndEntityChecksAreEnforced() {
        InventoryValuationSeries empty = inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(365));
        assertEquals(InventoryValuationCompleteness.COMPLETE, empty.completeness());
        assertEquals(366, empty.days().size());
        assertTrue(empty.days().stream().allMatch(day -> day.value().compareTo(BigDecimal.ZERO) == 0));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(366)));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.valuationByDay(ADMIN, entityId, DATE.plusDays(1), DATE));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.valuationByDay(ADMIN, entityId, null, DATE));
        assertThrows(SecurityException.class,
                () -> inventory.valuationByDay(VIEWER, entityId, DATE, DATE));
    }

    /** Creates one draft receipt with the requested physical date, quantity and unit cost. */
    private long receipt(LocalDate date, String quantity, String unitCost) {
        return inventory.createReceipt(ADMIN, entityId, "HIST-RCV-" + suffix + "-" + (++receiptSequence),
                sourceBinId, date, "Historical valuation receipt",
                List.of(line(quantity, "Historical valuation stock", unitCost)));
    }

    /** Creates a zero-cost request line for movement operations that allocate existing FIFO layers. */
    private StockItemRequest line(String quantity, String memo) {
        return line(quantity, memo, "0.00");
    }

    /** Creates a request line using the test SKU's base unit and bulk tracking policy. */
    private StockItemRequest line(String quantity, String memo, String unitCost) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), "EA", new BigDecimal(unitCost),
                null, null, List.of(), memo);
    }
}