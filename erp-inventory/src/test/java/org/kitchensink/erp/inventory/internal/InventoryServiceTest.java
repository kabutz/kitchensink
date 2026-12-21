// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryDocumentType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnResult;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises inventory workflows against Catalog, Platform, Flyway and H2. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    private long warehouse;
    private long bin;
    private long secondBin;
    private long entityId;
    private long bulkSku;
    private long lotSku;
    private long serialSku;
    private String suffix;
    private String familyCode;
    private String categoryCode;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        familyCode = "IF" + suffix;
        categoryCode = "IC" + suffix;
        String entityCode = "INV-TEST-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Inventory test entity " + suffix, "USD");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, entityId) == 0) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long family = catalog.createFamily(ADMIN, entityId, familyCode, "Inventory test family " + suffix);
        long category = catalog.createCategory(ADMIN, entityId, categoryCode,
                "Inventory test category " + suffix, null);
        bulkSku = createSku("INV-BULK", family, category, TrackingPolicy.BULK);
        lotSku = createSku("INV-LOT", family, category, TrackingPolicy.LOT);
        serialSku = createSku("INV-SERIAL", family, category, TrackingPolicy.SERIAL);
        warehouse = inventory.createWarehouse(ADMIN, entityId, "IWH" + suffix, "Inventory test warehouse", null);
        bin = inventory.createBin(ADMIN, entityId, warehouse, "MAIN", "Main bin");
        secondBin = inventory.createBin(ADMIN, entityId, warehouse, "PICK", "Picking bin");
    }

    private long createSku(String code, long family, long category, TrackingPolicy tracking) {
        long id = catalog.createProduct(ADMIN, entityId, code + suffix, code + " product", familyCode,
                categoryCode, "EA", tracking, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    /** Receipt posting creates FIFO layers; a partial issue consumes old layers first. */
    @Test
    @Transactional
    void receiptDraftFifoPartialConsumptionAndValuation() {
        long first = inventory.createReceipt(ADMIN, entityId, "RCV-A", bin, DATE, "First receipt",
                List.of(item(bulkSku, "10", "EA", "4", null, null, List.of())));
        assertEquals("DRAFT", inventory.receipt(VIEWER, entityId, first).status());
        assertEquals(first, inventory.searchReceipts(VIEWER, entityId, "INV-BULK", "draft", 0, 10)
                .entries().getFirst().id());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 20).entries().isEmpty());
        long firstMovement = inventory.postReceipt(ADMIN, entityId, first);
        assertEquals("RECEIPT", inventory.searchMovements(VIEWER, entityId, "RCV-A", 0, 10)
                .entries().getFirst().sourceType());
        assertTrue(firstMovement > 0);

        long second = inventory.createReceipt(ADMIN, entityId, "RCV-B", bin, DATE.plusDays(1), "Second receipt",
                List.of(item(bulkSku, "5", "EA", "6", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, second);
        var issue = inventory.issue(ADMIN, entityId, "ISS-A", bin, DATE.plusDays(2), "Ship twelve",
                List.of(item(bulkSku, "12", "EA", "0", null, null, List.of())));
        assertEquals(new BigDecimal("52.00"), issue.lines().stream()
                .map(line -> line.extendedCost()).reduce(BigDecimal.ZERO, BigDecimal::add));
        var valuation = inventory.valuation(VIEWER, entityId, warehouse);
        assertEquals(new BigDecimal("18.00"), valuation.totalValue());
        var stock = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10).entries();
        assertEquals(new BigDecimal("3.000000"), stock.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("3.000000"), stock.stream().map(row -> row.available())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals("ISSUE", inventory.searchMovements(VIEWER, entityId, "ISS-A", 0, 10)
                .entries().getFirst().sourceType());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "", 0, 1).hasNext());
    }

    /** IN-005: repeated partial FIFO issues preserve every cent of the original layer value. */
    @Test
    @Transactional
    void partialFifoIssuesConserveRoundedLayerValue() {
        receive(bulkSku, "FIFO-CENTS" + suffix, "3", "0.333333", null, null, List.of());
        assertEquals(new BigDecimal("1.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());

        var first = inventory.issue(ADMIN, entityId, "FIFO-ISSUE-1" + suffix, bin, DATE,
                "First partial issue", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        var second = inventory.issue(ADMIN, entityId, "FIFO-ISSUE-2" + suffix, bin, DATE.plusDays(1),
                "Second partial issue", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        var third = inventory.issue(ADMIN, entityId, "FIFO-ISSUE-3" + suffix, bin, DATE.plusDays(2),
                "Final partial issue", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));

        assertEquals(new BigDecimal("0.33"), first.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("0.34"), second.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("0.33"), third.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("1.00"), first.lines().getFirst().extendedCost()
                .add(second.lines().getFirst().extendedCost()).add(third.lines().getFirst().extendedCost()));
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-SUP-RETURN-01: supplier returns consume only their mapped receipt layer and replay exactly. */
    @Test
    void supplierReturnUsesOriginalReceiptLayerAndReplays() {
        long firstReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-SOURCE-A" + suffix, bin, DATE,
                "Original supplier stock", List.of(item(bulkSku, "4", "EA", "4", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, firstReceipt);
        long laterReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-SOURCE-B" + suffix, bin, DATE.plusDays(1),
                "Later stock in same batch", List.of(item(bulkSku, "4", "EA", "8", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, laterReceipt);
        long supplierReturnId = firstReceipt + 100_000;
        long sourceLayerId = jdbc.queryForObject("SELECT id FROM inventory_fifo_layer WHERE entity_id = ? "
                + "AND source_receipt_id = ? AND source_receipt_line_number = 1", Long.class, entityId, firstReceipt);

        InventorySupplierReturnResult result = inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId,
                firstReceipt, 1, new BigDecimal("2"), List.of(), DATE.plusDays(2), "Return original stock");
        assertEquals(firstReceipt, result.inventoryReceiptId());
        assertEquals(1, result.receiptLineNumber());
        assertEquals(new BigDecimal("2.000000"), result.quantity());
        assertEquals(new BigDecimal("8.00"), result.extendedCost());
        assertEquals(1, result.allocations().size());
        assertEquals(sourceLayerId, result.allocations().getFirst().sourceLayerId());
        assertEquals(result, inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId, firstReceipt,
                1, new BigDecimal("2.000000"), List.of(), DATE.plusDays(2), " Return original stock "));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId, firstReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Return original stock"));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId, laterReceipt, 1, new BigDecimal("2"), List.of(), DATE.plusDays(2),
                "Return original stock"));
        assertThrows(SecurityException.class, () -> inventory.issueSupplierReturn(VIEWER, entityId,
                supplierReturnId + 1, firstReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Unauthorized return"));
        assertEquals("SUPPLIER_RETURN", inventory.movement(VIEWER, entityId, result.movementId()).sourceType());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND supplier_return_id = ?", Integer.class, entityId, supplierReturnId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return_allocation "
                + "WHERE entity_id = ? AND supplier_return_id = ?", Integer.class, entityId, supplierReturnId));
        assertEquals(new BigDecimal("40.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId + 2, firstReceipt, 1, new BigDecimal("3"), List.of(), DATE.plusDays(2),
                "Cannot consume later receipt stock"));

        String otherCode = "SUP-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other supplier return entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream().filter(row -> row.code().equals(otherCode))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, otherEntity,
                supplierReturnId, firstReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Cross-entity source"));
    }

    /** INV-SUP-RETURN-02: cumulative partial source-layer consumption preserves every cent. */
    @Test
    void supplierReturnPartialLayerConsumptionConservesCents() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "SUP-CENTS" + suffix, bin, DATE,
                "Partial supplier return cents", List.of(item(bulkSku, "3", "EA", "0.333333", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, receipt);
        long supplierReturnId = receipt + 200_000;
        var first = inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId, receipt, 1,
                BigDecimal.ONE, List.of(), DATE.plusDays(1), "First partial supplier return");
        var second = inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId + 1, receipt, 1,
                BigDecimal.ONE, List.of(), DATE.plusDays(2), "Second partial supplier return");
        var third = inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId + 2, receipt, 1,
                BigDecimal.ONE, List.of(), DATE.plusDays(3), "Final partial supplier return");

        assertEquals(new BigDecimal("0.33"), first.extendedCost());
        assertEquals(new BigDecimal("0.34"), second.extendedCost());
        assertEquals(new BigDecimal("0.33"), third.extendedCost());
        assertEquals(new BigDecimal("1.00"), first.extendedCost().add(second.extendedCost())
                .add(third.extendedCost()));
        assertEquals(first, inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId, receipt, 1,
                BigDecimal.ONE, List.of(), DATE.plusDays(1), "First partial supplier return"));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId + 3, receipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(4),
                "No original layer quantity remains"));
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND inventory_receipt_id = ?", Integer.class, entityId, receipt));
    }

    /** INV-SUP-RETURN-03: depleted, legacy and ambiguous source layers fail without physical effects. */
    @Test
    void supplierReturnFailsClosedForDepletedLegacyAndAmbiguousLayers() {
        long partiallyConsumedReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-PARTIAL" + suffix, bin, DATE,
                "Partially consumed source", List.of(item(bulkSku, "3", "EA", "4", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, partiallyConsumedReceipt);
        inventory.issue(ADMIN, entityId, "SUP-PARTIAL-ISS" + suffix, bin, DATE.plusDays(1), "Consume source layer",
                List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        long partialReturnId = partiallyConsumedReceipt + 300_000;
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                partialReturnId, partiallyConsumedReceipt, 1, new BigDecimal("2"), List.of(),
                DATE.plusDays(2), "Exceeds remaining source layer"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND supplier_return_id = ?", Integer.class, entityId, partialReturnId));
        assertEquals(new BigDecimal("4.00"), inventory.issueSupplierReturn(ADMIN, entityId, partialReturnId + 1,
                partiallyConsumedReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Return remaining source layer").extendedCost());

        long reservedReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-RESERVED" + suffix, bin, DATE,
                "Reserved source fixture", List.of(item(bulkSku, "1", "EA", "5", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, reservedReceipt);
        long reservation = inventory.reserve(ADMIN, entityId, "SUP-RESERVATION" + suffix, bulkSku,
                BigDecimal.ONE, "EA", DATE, null, null);
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                reservedReceipt + 400_000, reservedReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1),
                "Reserved source must remain available"));
        inventory.releaseReservation(ADMIN, entityId, reservation, "Supplier return not yet authorized");

        String transferLot = "SUP-TRANSFER-LOT-" + suffix;
        long transferredReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-TRANSFER" + suffix, bin, DATE,
                "Transferred source fixture", List.of(item(lotSku, "1", "EA", "5", transferLot,
                        DATE.plusDays(400), List.of())));
        inventory.postReceipt(ADMIN, entityId, transferredReceipt);
        long transfer = inventory.createTransfer(ADMIN, entityId, "SUP-TRANSFER-DOC" + suffix, bin, secondBin,
                DATE.plusDays(1), "Move supplier return source", List.of(item(lotSku, "1", "EA", "0",
                        transferLot, DATE.plusDays(400), List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                transferredReceipt + 500_000, transferredReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Transferred child layer is not original source"));

        long legacyReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-LEGACY" + suffix, bin, DATE,
                "Legacy source fixture", List.of(item(bulkSku, "1", "EA", "5", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, legacyReceipt);
        jdbc.update("UPDATE inventory_fifo_layer SET source_receipt_id = NULL, source_receipt_line_number = NULL "
                        + "WHERE entity_id = ? AND source_receipt_id = ?",
                entityId, legacyReceipt);
        long legacyReturnId = legacyReceipt + 600_000;
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                legacyReturnId, legacyReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1),
                "Unproven legacy source"));

        long ambiguousReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-AMBIG-A" + suffix, bin, DATE,
                "Ambiguous source fixture", List.of(item(bulkSku, "1", "EA", "6", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, ambiguousReceipt);
        long otherReceipt = inventory.createReceipt(ADMIN, entityId, "SUP-AMBIG-B" + suffix, bin, DATE,
                "Conflicting layer fixture", List.of(item(bulkSku, "1", "EA", "6", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, otherReceipt);
        jdbc.update("UPDATE inventory_fifo_layer SET source_receipt_id = ?, source_receipt_line_number = 1 "
                        + "WHERE entity_id = ? AND source_receipt_id = ? AND source_receipt_line_number = 1",
                ambiguousReceipt, entityId, otherReceipt);
        long ambiguousReturnId = ambiguousReceipt + 700_000;
        assertThrows(IllegalStateException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                ambiguousReturnId, ambiguousReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1),
                "Ambiguous source layers"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND supplier_return_id IN (?, ?)", Integer.class, entityId, legacyReturnId, ambiguousReturnId));
    }

    /** INV-SUP-RETURN-04: serialized supplier returns consume only the explicitly selected original serial layer. */
    @Test
    void serializedSupplierReturnRequiresExactOriginalSerial() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "SUP-SERIAL" + suffix, bin, DATE,
                "Serialized supplier return", List.of(item(serialSku, "2", "EA", "7", null, null,
                        List.of("SUP-SER-1", "SUP-SER-2"))));
        inventory.postReceipt(ADMIN, entityId, receipt);
        long supplierReturnId = receipt + 400_000;
        var result = inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId, receipt, 1,
                BigDecimal.ONE, List.of("SUP-SER-2"), DATE.plusDays(1), "Return selected serial");

        assertEquals("SUP-SER-2", result.allocations().getFirst().serialCode());
        assertEquals(new BigDecimal("7.00"), result.extendedCost());
        assertEquals("ISSUED", inventory.searchSerials(VIEWER, entityId, "SUP-SER-2", 0, 10)
                .entries().getFirst().status());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "SUP-SER-1", 0, 10)
                .entries().getFirst().status());
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId, receipt, 1, BigDecimal.ONE, List.of("SUP-SER-1"), DATE.plusDays(1),
                "Changed serial selection"));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, entityId,
                supplierReturnId + 1, receipt, 1, BigDecimal.ONE, List.of("SUP-SER-2"), DATE.plusDays(1),
                "Serial already issued to supplier"));
        assertEquals(new BigDecimal("7.00"), inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId + 2,
                receipt, 1, BigDecimal.ONE, List.of("SUP-SER-1"), DATE.plusDays(1),
                "Return remaining original serial").extendedCost());
    }

    /** INV-SUP-RETURN-05: supplier-return posting joins its caller transaction and rolls back atomically. */
    @Test
    void supplierReturnJoinsCallerTransaction() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "SUP-ROLLBACK" + suffix, bin, DATE,
                "Supplier return rollback", List.of(item(bulkSku, "2", "EA", "5", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, receipt);
        long supplierReturnId = receipt + 500_000;
        int auditBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId, receipt, 1, BigDecimal.ONE,
                    List.of(), DATE.plusDays(1), "Rollback supplier return");
            status.setRollbackOnly();
        });

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND supplier_return_id = ?", Integer.class, entityId, supplierReturnId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                + "AND source_type = 'SUPPLIER_RETURN' AND source_reference = ?",
                Integer.class, entityId, Long.toString(supplierReturnId)));
        assertEquals(auditBefore, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(new BigDecimal("2.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("10.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-SUP-RETURN-06: concurrent exact retries create one supplier-return movement and source allocation. */
    @Test
    void concurrentSupplierReturnRetriesPostOnce() throws Exception {
        long receipt = inventory.createReceipt(ADMIN, entityId, "SUP-CONCURRENT" + suffix, bin, DATE,
                "Concurrent supplier return", List.of(item(bulkSku, "2", "EA", "5", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, receipt);
        long supplierReturnId = receipt + 600_000;
        var movementIds = simultaneousIds(() -> inventory.issueSupplierReturn(ADMIN, entityId, supplierReturnId,
                receipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1), "Concurrent exact retry").movementId());

        assertEquals(movementIds.getFirst(), movementIds.getLast());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return WHERE entity_id = ? "
                + "AND supplier_return_id = ?", Integer.class, entityId, supplierReturnId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_supplier_return_allocation "
                + "WHERE entity_id = ? AND supplier_return_id = ?", Integer.class, entityId, supplierReturnId));
        assertEquals(new BigDecimal("1.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("5.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** Lot reservations select FEFO, reject expired lots, and serials remain unique and traceable. */
    @Test
    @Transactional
    void lotExpiryPickingAndSerialUniqueness() {
        receive(lotSku, "LOT-OLD-RCV", "4", "5", "LOT-OLD", DATE.plusDays(1), List.of());
        receive(lotSku, "LOT-NEW-RCV", "5", "7", "LOT-NEW", DATE.plusDays(30), List.of());
        long reserved = inventory.reserve(ADMIN, entityId, "LOT-RES", lotSku,
                new BigDecimal("3"), "EA", DATE, null, null);
        var reservation = inventory.reservation(VIEWER, entityId, reserved);
        assertEquals("LOT-OLD", reservation.allocations().getFirst().batchCode());
        assertEquals(new BigDecimal("3.000000"), reservation.allocations().getFirst().quantity());
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId, "LOT-EXPIRED",
                bin, DATE.plusDays(2), "Expired pick", List.of(item(lotSku, "2", "EA", "0",
                        "LOT-OLD", null, List.of()))));
        inventory.releaseReservation(ADMIN, entityId, reserved, "Demand cancelled");

        receive(serialSku, "SER-RCV", "2", "11", null, null, List.of("SER-001", "SER-002"));
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "SER-001", 0, 10)
                .entries().getFirst().status());
        long duplicateSerialReceipt = inventory.createReceipt(ADMIN, entityId,
                "SER-DUP" + suffix, bin, DATE, "Duplicate serial",
                List.of(item(serialSku, "1", "EA", "12", null, null, List.of("SER-001"))));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.postReceipt(ADMIN, entityId, duplicateSerialReceipt));
        assertEquals("DRAFT", inventory.receipt(VIEWER, entityId, duplicateSerialReceipt).status());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "SER-DUP" + suffix, 0, 10)
                .entries().isEmpty());
        var serialIssue = inventory.issue(ADMIN, entityId, "SER-ISS", bin, DATE, "Issue serial",
                List.of(item(serialSku, "1", "EA", "0", null, null, List.of("SER-002"))));
        assertEquals("SER-002", serialIssue.lines().getFirst().serialCode());
        assertEquals("ISSUED", inventory.searchSerials(VIEWER, entityId, "SER-002", 0, 10)
                .entries().getFirst().status());
        assertEquals(2, inventory.searchLots(VIEWER, entityId, "LOT-", 0, 10).entries().size());
    }

    /** Transfer dispatch removes source stock but exposes it in transit until atomic receipt. */
    @Test
    @Transactional
    void transferLifecycleAndCostPreservation() {
        receive(bulkSku, "TR-RCV", "8", "2.50", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "TR-1", bin, secondBin, DATE,
                "Move five units", List.of(item(bulkSku, "5", "EA", "0", null, null, List.of())));
        assertEquals(transfer, inventory.searchTransfers(VIEWER, entityId, "TR-", "DRAFT", 0, 10)
                .entries().getFirst().id());
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        var inTransit = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, secondBin, 0, 10).entries();
        assertEquals(new BigDecimal("5.000000"), inTransit.stream().map(row -> row.inTransit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("3.000000"), inventory.searchStock(VIEWER, entityId, "", warehouse,
                bin, 0, 10).entries().stream().map(row -> row.onHand()).reduce(BigDecimal.ZERO, BigDecimal::add));
        long received = inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertEquals("RECEIVED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals(new BigDecimal("20.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(new BigDecimal("5.000000"), inventory.searchStock(VIEWER, entityId, "", warehouse,
                secondBin, 0, 10).entries().stream().map(row -> row.onHand()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(received, inventory.receiveTransfer(ADMIN, entityId, transfer));
    }

    /** INV-TRANSFER-06: a later unavailable line rolls back all earlier dispatch effects and permits recovery. */
    @Test
    void failedMultiLineTransferDispatchRollsBackEarlierAllocationAndRecovers() {
        receive(bulkSku, "TXD-RCV" + suffix, "5", "4", null, null, List.of());
        String reference = "TXD-" + suffix;
        long transfer = inventory.createTransfer(ADMIN, entityId, reference, bin, secondBin, DATE,
                "Two-line dispatch", List.of(item(bulkSku, "3", "EA", "0", null, null, List.of()),
                        item(bulkSku, "3", "EA", "0", null, null, List.of())));

        assertThrows(SecurityException.class, () -> inventory.dispatchTransfer(VIEWER, entityId, transfer));
        String otherCode = "TXD-OTHER" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other transfer entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> inventory.dispatchTransfer(ADMIN, otherEntity, transfer));
        int auditBeforeFailure = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(auditBeforeFailure, platform.audit(ADMIN).size());
        assertEquals("DRAFT", inventory.transfer(VIEWER, entityId, transfer).status());
        var source = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10).entries();
        assertEquals(new BigDecimal("5.000000"), source.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(0, source.stream().map(row -> row.inTransit()).reduce(BigDecimal.ZERO, BigDecimal::add)
                .signum());
        assertTrue(inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, secondBin, 0, 10)
                .entries().isEmpty());
        assertTrue(inventory.searchMovements(VIEWER, entityId, reference + "-OUT", 0, 10)
                .entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_transfer_allocation "
                + "WHERE entity_id = ? AND transfer_id = ?", Integer.class, entityId, transfer));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'TRANSFER' AND document_id = ?", Integer.class, entityId, transfer));
        assertEquals(new BigDecimal("20.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());

        receive(bulkSku, "TXD-TOPUP" + suffix, "1", "4", null, null, List.of());
        int auditBeforeDispatch = platform.audit(ADMIN).size();
        long movement = inventory.dispatchTransfer(ADMIN, entityId, transfer);
        assertEquals(movement, inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(auditBeforeDispatch + 1, platform.audit(ADMIN).size());
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        var dispatched = inventory.movement(VIEWER, entityId, movement);
        assertEquals("TRANSFER_OUT", dispatched.sourceType());
        assertEquals(2, dispatched.lines().size());
        assertEquals(new BigDecimal("6.000000"), dispatched.lines().stream().map(line -> line.quantity())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("24.00"), dispatched.lines().stream().map(line -> line.extendedCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("6.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, secondBin, 0, 10).entries().stream().map(row -> row.inTransit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_transfer_allocation "
                + "WHERE entity_id = ? AND transfer_id = ?", Integer.class, entityId, transfer));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'TRANSFER' AND document_id = ?", Integer.class, entityId, transfer));
    }

    /** INV-TRANSFER-07: a failed later receipt line rolls back prior destination changes and can be retried. */
    @Test
    void failedMultiLineTransferReceiptRollsBackEarlierLineAndRecovers() {
        String maximum = "9999999999999.999999";
        long destinationReceipt = inventory.createReceipt(ADMIN, entityId, "TXR-MAX" + suffix, secondBin, DATE,
                "Fill destination balance", List.of(item(bulkSku, maximum, "EA", "0", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, destinationReceipt);
        String lotCode = "TXR-LOT-" + suffix;
        receive(lotSku, "TXR-LOT-RCV" + suffix, "1", "3", lotCode, DATE.plusDays(20), List.of());
        receive(bulkSku, "TXR-BULK-RCV" + suffix, "1", "0", null, null, List.of());
        String reference = "TXR-" + suffix;
        long transfer = inventory.createTransfer(ADMIN, entityId, reference, bin, secondBin, DATE,
                "Two-line receipt", List.of(item(lotSku, "1", "EA", "0", lotCode, null, List.of()),
                        item(bulkSku, "1", "EA", "0", null, null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertThrows(SecurityException.class, () -> inventory.receiveTransfer(VIEWER, entityId, transfer));
        String otherCode = "TXR-OTHER" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other receipt entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> inventory.receiveTransfer(ADMIN, otherEntity, transfer));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        int auditBeforeFailure = platform.audit(ADMIN).size();

        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(auditBeforeFailure, platform.audit(ADMIN).size());
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertTrue(inventory.searchMovements(VIEWER, entityId, reference + "-IN", 0, 10)
                .entries().isEmpty());
        var destinationLot = inventory.searchStock(VIEWER, entityId, "INV-LOT", warehouse, secondBin, 0, 10)
                .entries();
        assertEquals(new BigDecimal("0.000000"), destinationLot.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("1.000000"), destinationLot.stream().map(row -> row.inTransit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        var destinationBulk = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, secondBin, 0, 10)
                .entries();
        assertEquals(new BigDecimal(maximum), destinationBulk.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("1.000000"), destinationBulk.stream().map(row -> row.inTransit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'TRANSFER' AND document_id = ?", Integer.class, entityId, transfer));

        inventory.issue(ADMIN, entityId, "TXR-FREE" + suffix, secondBin, DATE, "Free one balance unit",
                List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        int auditBeforeReceipt = platform.audit(ADMIN).size();
        long movement = inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertEquals(movement, inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(auditBeforeReceipt + 1, platform.audit(ADMIN).size());
        assertEquals("RECEIVED", inventory.transfer(VIEWER, entityId, transfer).status());
        var received = inventory.movement(VIEWER, entityId, movement);
        assertEquals("TRANSFER_IN", received.sourceType());
        assertEquals(new BigDecimal("3.00"), received.lines().stream().map(line -> line.extendedCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("1.000000"), inventory.searchStock(VIEWER, entityId, "INV-LOT",
                warehouse, secondBin, 0, 10).entries().stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal(maximum), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, secondBin, 0, 10).entries().stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(0, inventory.searchStock(VIEWER, entityId, "INV-LOT", warehouse, secondBin, 0, 10)
                .entries().stream().map(row -> row.inTransit()).reduce(BigDecimal.ZERO, BigDecimal::add).signum());
        assertEquals(new BigDecimal("3.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'TRANSFER' AND document_id = ?", Integer.class, entityId, transfer));
    }

    /** INV-TRANSFER-08: concurrent transfer dispatch and issue cannot consume the same source units. */
    @Test
    void concurrentTransferDispatchAndIssueConsumeSourceOnce() throws Exception {
        receive(bulkSku, "TCX-RCV" + suffix, "5", "4", null, null, List.of());
        String reference = "TCX-" + suffix;
        String issueReference = "TCI-" + suffix;
        long transfer = inventory.createTransfer(ADMIN, entityId, reference, bin, secondBin, DATE,
                "Competing source use", List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
        String bulkSkuCode = catalog.sku(ADMIN, entityId, bulkSku).sku();
        int auditBeforeCompetition = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        boolean transferWon;
        boolean issueWon;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var dispatch = executor.submit(() -> tryTransferDispatch(ready, start, transfer, bulkSkuCode));
            var issue = executor.submit(() -> tryCompetingIssue(ready, start, issueReference, bulkSkuCode));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            transferWon = dispatch.get(10, TimeUnit.SECONDS);
            issueWon = issue.get(10, TimeUnit.SECONDS);
        }
        assertEquals(1, (transferWon ? 1 : 0) + (issueWon ? 1 : 0));
        assertEquals(auditBeforeCompetition + 1, platform.audit(ADMIN).size());
        assertEquals(transferWon ? "DISPATCHED" : "DRAFT",
                inventory.transfer(VIEWER, entityId, transfer).status());
        var stock = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10).entries();
        assertEquals(new BigDecimal("2.000000"), stock.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        var transit = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, secondBin, 0, 10).entries()
                .stream().map(row -> row.inTransit()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, transit.compareTo(transferWon ? new BigDecimal("3.000000") : BigDecimal.ZERO));
        var transferMovements = inventory.searchMovements(VIEWER, entityId, reference + "-OUT", 0, 10).entries();
        var issueMovements = inventory.searchMovements(VIEWER, entityId, issueReference, 0, 10).entries();
        assertEquals(transferWon ? 1 : 0, transferMovements.size());
        assertEquals(issueWon ? 1 : 0, issueMovements.size());
        var movement = transferWon ? transferMovements.getFirst() : issueMovements.getFirst();
        assertEquals(new BigDecimal("12.00"), movement.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("8.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** Count variances are audited, return quantities are capped, and FIFO cost is restored. */
    @Test
    @Transactional
    void countAdjustmentReturnAndHistory() {
        receive(bulkSku, "COUNT-RCV", "10", "4", null, null, List.of());
        long count = inventory.createCount(ADMIN, entityId, "COUNT-1", bin, DATE);
        var sheet = inventory.count(VIEWER, entityId, count);
        assertEquals(count, inventory.searchCounts(VIEWER, entityId, "MAIN", "DRAFT", 0, 10)
                .entries().getFirst().id());
        assertEquals(new BigDecimal("10.000000"), sheet.lines().getFirst().expectedQuantity());
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", new BigDecimal("8"));
        long countMovement = inventory.postCount(ADMIN, entityId, count);
        assertEquals("CYCLE_COUNT", inventory.searchMovements(VIEWER, entityId, "COUNT-1", 0, 10)
                .entries().getFirst().sourceType());
        assertTrue(countMovement > 0);

        var issue = inventory.issue(ADMIN, entityId, "RETURN-ISS", bin, DATE.plusDays(1), "Issue two",
                List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        long movement = issue.id();
        inventory.receiveReturn(ADMIN, entityId, "RETURN-1", movement, 1, bin,
                new BigDecimal("1"), DATE.plusDays(2), true, "One item returned");
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                "RETURN-OVER", movement, 1, bin, new BigDecimal("2"), DATE.plusDays(2),
                true, "Too much"));
        assertEquals(new BigDecimal("28.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "RETURN-1", 0, 10).entries().size());

        long adjustment = inventory.adjust(ADMIN, entityId, "ADJ-1", bin, bulkSku,
                new BigDecimal("1"), "EA", new BigDecimal("3"), DATE.plusDays(3),
                null, null, List.of(), "Found stock");
        assertTrue(adjustment > 0);
        assertEquals(new BigDecimal("31.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** Covers unit conversion and cancellable documents, reservations, and availability transitions. */
    @Test
    @Transactional
    void conversionReservationFulfillmentAndDocumentCancellation() {
        catalog.createUnit(ADMIN, entityId, "PACK", "Six each", "COUNT", new BigDecimal("6"));
        long receipt = inventory.createReceipt(ADMIN, entityId, "PACK-RCV", bin, DATE, "Two packs",
                List.of(item(bulkSku, "2", "PACK", "2", null, null, List.of())));
        assertEquals(new BigDecimal("12.000000"),
                inventory.receipt(VIEWER, entityId, receipt).lines().getFirst().baseQuantity());
        inventory.postReceipt(ADMIN, entityId, receipt);
        assertEquals(new BigDecimal("24.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());

        long reservation = inventory.reserve(ADMIN, entityId, "PACK-RES", bulkSku,
                new BigDecimal("3"), "EA", DATE, null, null);
        var reservationPage = inventory.searchReservations(VIEWER, entityId, "PACK", "ACTIVE", 0, 1);
        assertEquals(reservation, reservationPage.entries().getFirst().id());
        assertFalse(reservationPage.hasNext());
        inventory.fulfillReservation(ADMIN, entityId, reservation);
        assertEquals("FULFILLED", inventory.reservation(VIEWER, entityId, reservation).status());
        assertEquals(new BigDecimal("9.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());

        long draftReceipt = inventory.createReceipt(ADMIN, entityId, "CANCEL-RCV", bin, DATE,
                "Unposted receipt", List.of(item(bulkSku, "1", "EA", "10", null, null, List.of())));
        inventory.cancelReceipt(ADMIN, entityId, draftReceipt, "No longer needed");
        assertEquals("CANCELLED", inventory.receipt(VIEWER, entityId, draftReceipt).status());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.postReceipt(ADMIN, entityId, draftReceipt));

        long transfer = inventory.createTransfer(ADMIN, entityId, "CANCEL-TR", bin, secondBin, DATE,
                "Unsent transfer", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        inventory.cancelTransfer(ADMIN, entityId, transfer, "Demand withdrawn");
        assertEquals("CANCELLED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));

        long count = inventory.createCount(ADMIN, entityId, "CANCEL-COUNT", bin, DATE);
        inventory.cancelCount(ADMIN, entityId, count, "Count not required");
        assertEquals("CANCELLED", inventory.count(VIEWER, entityId, count).status());
        assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, count));

        inventory.setWarehouseActive(ADMIN, entityId, warehouse, false);
        assertEquals(false, inventory.warehouses(VIEWER, entityId).getFirst().active());
        assertThrows(IllegalArgumentException.class, () -> inventory.createBin(ADMIN, entityId,
                warehouse, "INACTIVE", "Inactive warehouse bin"));
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, true);
        inventory.setBinActive(ADMIN, entityId, secondBin, false);
        assertEquals(false, inventory.bins(VIEWER, entityId).stream()
                .filter(row -> row.id() == secondBin).findFirst().orElseThrow().active());
    }

    /** INV-DOC-HISTORY-01: receipt, transfer and count timelines expose persisted revisions by entity. */
    @Test
    void documentHistoryReturnsRevisionOrderedReceiptTransferAndCountEvents() {
        receive(bulkSku, "HISTORY-STOCK", "3", "5", null, null, List.of());
        long receipt = inventory.createReceipt(ADMIN, entityId, "HISTORY-RCV", bin, DATE,
                "History receipt", List.of(item(bulkSku, "1", "EA", "6", null, null, List.of())));
        inventory.postReceipt(ADMIN, entityId, receipt);
        var receiptHistory = inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.RECEIPT, receipt);
        assertEquals(2, receiptHistory.size());
        assertEquals(1, receiptHistory.getFirst().revision());
        assertNull(receiptHistory.getFirst().fromStatus());
        assertEquals("DRAFT", receiptHistory.getFirst().toStatus());
        assertEquals("Receipt created", receiptHistory.getFirst().reason());
        assertEquals("admin", receiptHistory.getFirst().changedBy());
        assertNotNull(receiptHistory.getFirst().changedAt());
        assertEquals(2, receiptHistory.getLast().revision());
        assertEquals("DRAFT", receiptHistory.getLast().fromStatus());
        assertEquals("POSTED", receiptHistory.getLast().toStatus());

        long transfer = inventory.createTransfer(ADMIN, entityId, "HISTORY-TR", bin, secondBin, DATE,
                "History transfer", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.receiveTransfer(ADMIN, entityId, transfer);
        var transferHistory = inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.TRANSFER, transfer);
        assertEquals(List.of("DRAFT", "DISPATCHED", "RECEIVED"),
                transferHistory.stream().map(event -> event.toStatus()).toList());
        assertEquals(List.of(1, 2, 3), transferHistory.stream().map(event -> event.revision()).toList());

        long count = inventory.createCount(ADMIN, entityId, "HISTORY-COUNT", bin, DATE);
        inventory.cancelCount(ADMIN, entityId, count, "History test cancellation");
        var countHistory = inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.COUNT, count);
        assertEquals(List.of("DRAFT", "CANCELLED"), countHistory.stream().map(event -> event.toStatus()).toList());
        assertEquals("History test cancellation", countHistory.getLast().reason());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.cancelCount(ADMIN, entityId, count, "History test cancellation"));
        assertEquals(2, inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.COUNT, count).size());

        long cancelledReceipt = inventory.createReceipt(ADMIN, entityId, "HISTORY-RCV-C", bin, DATE,
                "Cancelled history receipt", List.of(item(bulkSku, "1", "EA", "4", null, null, List.of())));
        inventory.cancelReceipt(ADMIN, entityId, cancelledReceipt, "History test receipt cancellation");
        assertThrows(IllegalArgumentException.class, () -> inventory.cancelReceipt(ADMIN, entityId,
                cancelledReceipt, "History test receipt cancellation"));
        assertEquals(2, inventory.documentHistory(VIEWER, entityId,
                InventoryDocumentType.RECEIPT, cancelledReceipt).size());

        long cancelledTransfer = inventory.createTransfer(ADMIN, entityId, "HISTORY-TR-C", bin, secondBin, DATE,
                "Cancelled history transfer", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        inventory.cancelTransfer(ADMIN, entityId, cancelledTransfer, "History test transfer cancellation");
        assertThrows(IllegalArgumentException.class, () -> inventory.cancelTransfer(ADMIN, entityId,
                cancelledTransfer, "History test transfer cancellation"));
        assertEquals(2, inventory.documentHistory(VIEWER, entityId,
                InventoryDocumentType.TRANSFER, cancelledTransfer).size());

        int historyRows = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ?",
                Integer.class, entityId);
        assertEquals(transferHistory,
                inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.TRANSFER, transfer));
        assertEquals(historyRows, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ?", Integer.class, entityId));
    }

    /** INV-DOC-HISTORY-01: missing, foreign and inaccessible document histories never leak across entities. */
    @Test
    void documentHistoryRejectsMissingForeignAndInaccessibleDocuments() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "HISTORY-SCOPE", bin, DATE,
                "Scoped history", List.of(item(bulkSku, "1", "EA", "4", null, null, List.of())));
        String otherCode = "HISTORY-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other history entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();

        assertEquals("DRAFT", inventory.documentHistory(VIEWER, entityId,
                InventoryDocumentType.RECEIPT, receipt).getFirst().toStatus());
        assertThrows(IllegalArgumentException.class, () -> inventory.documentHistory(ADMIN, otherEntity,
                InventoryDocumentType.RECEIPT, receipt));
        assertThrows(IllegalArgumentException.class, () -> inventory.documentHistory(VIEWER, entityId,
                InventoryDocumentType.RECEIPT, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> inventory.documentHistory(VIEWER, entityId,
                null, receipt));
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class, () -> inventory.documentHistory(VIEWER, otherEntity,
                InventoryDocumentType.RECEIPT, receipt));
    }

    /** Authorization, entity isolation, paging, thresholds and concurrency prevent overselling. */
    @Test
    void authorizationSearchAndConcurrentIssue() throws Exception {
        receive(bulkSku, "CONC-RCV", "10", "1", null, null, List.of());
        receive(lotSku, "CONC-LOT-RCV", "1", "1", "CONC-LOT", DATE.plusDays(20), List.of());
        inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, new BigDecimal("12"));
        var stock = inventory.searchStock(VIEWER, entityId, "INV-", null, null, 0, 1);
        assertTrue(stock.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.searchStock(VIEWER, entityId, "", null, null, -1, 10));
        assertThrows(SecurityException.class,
                () -> inventory.createWarehouse(VIEWER, entityId, "DENIED", "Denied", null));
        assertThrows(IllegalArgumentException.class, () -> inventory.valuation(VIEWER, 999, null));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.createBin(ADMIN, entityId, 999, "BAD", "Missing warehouse"));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, new BigDecimal("-1")));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tryIssue(ready, start, "CONC-1"));
            var second = executor.submit(() -> tryIssue(ready, start, "CONC-2"));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int successes = (first.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(10, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successes);
        }
        assertEquals(new BigDecimal("4.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        String otherCode = "OTHER" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other books", "EUR");
        long otherId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherId, false);
        assertThrows(SecurityException.class, () -> inventory.warehouses(VIEWER, otherId));
    }

    /** INV-TRACE-01: exact identity retains depleted lot genealogy without another SKU's same code. */
    @Test
    void batchTraceIsExactPagedAndRetainedAfterDepletionAndRetirement() {
        receive(lotSku, "TRACE-RCV", "3", "2", "TRACE.LOT", DATE.plusDays(20), List.of());
        receive(serialSku, "TRACE-SERIAL", "1", "7", null, null, List.of("TRACE.LOT"));
        var issue = inventory.issue(ADMIN, entityId, "TRACE-ISS", bin, DATE, "Lot issue",
                List.of(item(lotSku, "1", "EA", "0", "TRACE.LOT", null, List.of())));
        long transfer = inventory.createTransfer(ADMIN, entityId, "TRACE-TR", bin, secondBin, DATE,
                "Return dispatched lot", List.of(item(lotSku, "1", "EA", "0", "TRACE.LOT", null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned to source");
        inventory.receiveReturn(ADMIN, entityId, "TRACE-RET", issue.id(), 1, bin, BigDecimal.ONE,
                DATE.plusDays(1), true, "Customer return");
        inventory.issue(ADMIN, entityId, "TRACE-END", bin, DATE.plusDays(2), "Deplete lot",
                List.of(item(lotSku, "3", "EA", "0", "TRACE.LOT", null, List.of())));
        assertTrue(inventory.searchLots(VIEWER, entityId, "TRACE.LOT", 0, 10).entries().isEmpty());
        var whole = inventory.traceBatch(VIEWER, entityId, lotSku, " TRACE.LOT ", 0, 100);
        assertEquals(6, whole.entries().size());
        assertFalse(whole.hasNext());
        assertEquals("TRACE-END", whole.entries().getFirst().reference());
        assertTrue(whole.entries().stream().allMatch(row -> row.line().skuId() == lotSku
                && "TRACE.LOT".equals(row.line().batchCode()) && row.line().serialCode() == null
                && "USD".equals(row.currency()) && DATE.plusDays(20).equals(row.expiresOn())));
        var returned = whole.entries().stream().filter(row -> row.sourceType().equals("RETURN"))
                .findFirst().orElseThrow();
        assertEquals(Boolean.TRUE, returned.restockable());
        assertEquals(issue.id(), returned.sourceIssueMovementId().longValue());
        assertEquals(1, returned.sourceIssueMovementLineNumber().intValue());
        assertEquals(new BigDecimal("2.00"), returned.line().extendedCost());
        var first = inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 0, 2);
        var second = inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 1, 2);
        var last = inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 2, 2);
        assertTrue(first.hasNext());
        assertTrue(second.hasNext());
        assertFalse(last.hasNext());
        var combined = new java.util.ArrayList<>(first.entries());
        combined.addAll(second.entries());
        combined.addAll(last.entries());
        assertEquals(whole.entries(), combined);
        assertTrue(inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 3, 2).entries().isEmpty());
        var serial = inventory.traceBatch(VIEWER, entityId, serialSku, "TRACE.LOT", 0, 10);
        assertEquals(1, serial.entries().size());
        assertEquals("TRACE.LOT", serial.entries().getFirst().line().serialCode());
        assertTrue(serial.entries().getFirst().expiresOn() == null);
        var serialIssue = inventory.issue(ADMIN, entityId, "TRACE-SER-ISS", bin, DATE.plusDays(3), "Serial issue",
                List.of(item(serialSku, "1", "EA", "0", null, null, List.of("TRACE.LOT"))));
        inventory.receiveReturn(ADMIN, entityId, "TRACE-SER-SCRAP", serialIssue.id(), 1, bin, BigDecimal.ONE,
                DATE.plusDays(4), false, "Damaged serial");
        var scrapped = inventory.traceBatch(VIEWER, entityId, serialSku, "TRACE.LOT", 0, 10).entries().getFirst();
        assertEquals(Boolean.FALSE, scrapped.restockable());
        assertEquals(serialIssue.id(), scrapped.sourceIssueMovementId().longValue());
        assertEquals(new BigDecimal("0.00"), scrapped.line().extendedCost());
        assertEquals(new BigDecimal("1.000000"), scrapped.line().quantity());
        receive(bulkSku, "TRACE-BULK", "1", "0", null, null, List.of());
        assertEquals(1, inventory.traceBatch(VIEWER, entityId, bulkSku, "@BULK", 0, 10).entries().size());
        catalog.changeLifecycle(ADMIN, entityId, lotSku, CatalogLifecycle.DISCONTINUED);
        assertEquals(whole, inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 0, 100));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, "MISSING", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, bulkSku, "TRACE.LOT", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, "X".repeat(61), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(VIEWER, entityId, serialSku, "trace.lot", 0, 10));
        platform.createLegalEntity(ADMIN, "TRACE-OTHER" + suffix, "Other trace books", "EUR");
        long other = platform.legalEntities(ADMIN).stream().filter(row -> row.code().equals("TRACE-OTHER" + suffix))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> inventory.traceBatch(ADMIN, other, lotSku, "TRACE.LOT", 0, 10));
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        assertThrows(SecurityException.class,
                () -> inventory.traceBatch(VIEWER, entityId, lotSku, "TRACE.LOT", 0, 10));
        assertEquals(new BigDecimal("0.00"), inventory.valuation(ADMIN, entityId, warehouse).totalValue());
    }

    /** INV-SERIAL-02: adjustments and counts cannot create two or fractional units of one serial. */
    @Test
    void serializedAdjustmentsAndCountsCannotDuplicateOrFractionalizeSerials() {
        receive(serialSku, "SCOUNT-RCV", "1", "7", null, null, List.of("SCOUNT-A"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "SCOUNT-DUP",
                bin, serialSku, BigDecimal.ONE, "EA", new BigDecimal("7"), DATE, null, null,
                List.of("SCOUNT-A"), "Cannot add the same serial twice"));
        long count = inventory.createCount(ADMIN, entityId, "SCOUNT", bin, DATE);
        assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count,
                serialSku, "SCOUNT-A", new BigDecimal("2")));
        assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count,
                serialSku, "SCOUNT-A", new BigDecimal("0.5")));
        assertTrue(inventory.count(VIEWER, entityId, count).lines().getFirst().countedQuantity() == null);
        inventory.recordCount(ADMIN, entityId, count, serialSku, "SCOUNT-A", BigDecimal.ONE);
        inventory.postCount(ADMIN, entityId, count);
        long addition = inventory.adjust(ADMIN, entityId, "SCOUNT-NEW", bin, serialSku, BigDecimal.ONE,
                "EA", new BigDecimal("7"), DATE, null, null, List.of("SCOUNT-B"), "New serial");
        assertEquals(addition, inventory.adjust(ADMIN, entityId, "SCOUNT-NEW", bin, serialSku, BigDecimal.ONE,
                "EA", new BigDecimal("7"), DATE, null, null, List.of("SCOUNT-B"), "New serial"));
        long transfer = inventory.createTransfer(ADMIN, entityId, "SCOUNT-TR", bin, secondBin, DATE,
                "Serial in transit", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("SCOUNT-A"))));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "SCOUNT-IN-TRANSIT",
                bin, serialSku, BigDecimal.ONE, "EA", new BigDecimal("7"), DATE, null, null,
                List.of("SCOUNT-A"), "Cannot duplicate an in-transit serial"));
        inventory.receiveTransfer(ADMIN, entityId, transfer);
        var stock = inventory.searchStock(VIEWER, entityId, "INV-SERIAL", warehouse, null, 0, 10).entries();
        assertEquals(2, stock.size());
        assertTrue(stock.stream().allMatch(row -> row.onHand().compareTo(BigDecimal.ONE) == 0));
        assertEquals(new BigDecimal("14.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        long missing = inventory.createCount(ADMIN, entityId, "SCOUNT-MISSING", secondBin, DATE);
        inventory.recordCount(ADMIN, entityId, missing, serialSku, "SCOUNT-A", BigDecimal.ZERO);
        inventory.postCount(ADMIN, entityId, missing);
        assertEquals("MISSING", inventory.searchSerials(VIEWER, entityId, "SCOUNT-A", 0, 10)
                .entries().getFirst().status());
        inventory.adjust(ADMIN, entityId, "SCOUNT-FOUND", secondBin, serialSku, BigDecimal.ONE,
                "EA", new BigDecimal("7"), DATE.plusDays(1), null, null, List.of("SCOUNT-A"), "Found missing serial");
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "SCOUNT-A", 0, 10)
                .entries().getFirst().status());
        assertEquals(new BigDecimal("14.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, inventory.searchSerials(VIEWER, entityId, "SCOUNT-", 0, 10).entries().size());
    }

    /** INV-IDEM-07: posted count retries preserve one variance even after subsequent issues. */
    @Test
    void concurrentCountPostingReusesOriginalVarianceEvent() throws Exception {
        receive(bulkSku, "CRETRY-RCV", "5", "4", null, null, List.of());
        long count = inventory.createCount(ADMIN, entityId, "CRETRY", bin, DATE);
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", new BigDecimal("4"));
        var ids = simultaneousIds(() -> inventory.postCount(ADMIN, entityId, count));
        assertEquals(ids.getFirst(), ids.getLast());
        assertEquals(new BigDecimal("4.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("16.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        inventory.issue(ADMIN, entityId, "CRETRY-ISS", bin, DATE.plusDays(1), "Later issue",
                List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        assertEquals(ids.getFirst().longValue(), inventory.postCount(ADMIN, entityId, count));
        assertEquals(new BigDecimal("3.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("12.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'COUNT' AND document_id = ?", Integer.class, entityId, count));
        assertThrows(SecurityException.class, () -> inventory.postCount(VIEWER, entityId, count));
    }

    /** INV-COUNT-02: stock changes stale a count before posting; reopening recovers without double variance. */
    @Test
    void staleCountRejectsChangedAndNewBatchesWithoutPartialEffects() {
        receive(bulkSku, "CSTALE-RCV", "5", "4", null, null, List.of());
        long stale = inventory.createCount(ADMIN, entityId, "CSTALE", bin, DATE);
        inventory.recordCount(ADMIN, entityId, stale, bulkSku, "@BULK", new BigDecimal("4"));
        inventory.issue(ADMIN, entityId, "CSTALE-ISS", bin, DATE, "Movement after opening count",
                List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        var error = assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, stale));
        assertTrue(error.getMessage().contains("changed"));
        assertEquals("DRAFT", inventory.count(VIEWER, entityId, stale).status());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "CSTALE-VAR", 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("16.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        inventory.cancelCount(ADMIN, entityId, stale, "Reopen against current stock");
        assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, stale));
        long fresh = inventory.createCount(ADMIN, entityId, "CFRESH", bin, DATE);
        inventory.recordCount(ADMIN, entityId, fresh, bulkSku, "@BULK", new BigDecimal("4"));
        long event = inventory.postCount(ADMIN, entityId, fresh);
        assertTrue(inventory.movement(VIEWER, entityId, event).lines().isEmpty());
        assertEquals(event, inventory.postCount(ADMIN, entityId, fresh));
        long newBatch = inventory.createCount(ADMIN, entityId, "CNEW-BATCH", bin, DATE);
        inventory.recordCount(ADMIN, entityId, newBatch, bulkSku, "@BULK", new BigDecimal("4"));
        receive(lotSku, "CNEW-RCV", "1", "4", "CNEW-LOT", DATE.plusDays(20), List.of());
        assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, newBatch));
        assertEquals("DRAFT", inventory.count(VIEWER, entityId, newBatch).status());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "CNEW-BATCH-VAR", 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("20.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-IDEM-08: a serial return replay cannot make a subsequently reissued serial available again. */
    @Test
    void physicalReturnRetryPreservesSerialReissueAndOriginalCost() throws Exception {
        receive(serialSku, "RRETRY-RCV", "1", "7", null, null, List.of("RRETRY-SERIAL"));
        var firstIssue = inventory.issue(ADMIN, entityId, "RRETRY-ISS-1", bin, DATE, "First issue",
                List.of(item(serialSku, "1", "EA", "0", null, null, List.of("RRETRY-SERIAL"))));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                "RRETRY-EARLY", firstIssue.id(), 1, bin, BigDecimal.ONE, DATE.minusDays(1), true, "Too early"));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                "RRETRY-ISS-1", firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, "Conflicting event reference"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_return WHERE entity_id = ?",
                Integer.class, entityId));
        String reason = "R".repeat(240);
        var ids = simultaneousIds(() -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, reason));
        assertEquals(ids.getFirst(), ids.getLast());
        assertEquals(reason, inventory.movement(VIEWER, entityId, ids.getFirst()).description());
        assertEquals(new BigDecimal("7.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        var secondIssue = inventory.issue(ADMIN, entityId, "RRETRY-ISS-2", bin, DATE.plusDays(1), "Reissue",
                List.of(item(serialSku, "1", "EA", "0", null, null, List.of("RRETRY-SERIAL"))));
        inventory.setBinActive(ADMIN, entityId, bin, false);
        assertEquals(ids.getFirst().longValue(), inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                secondIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, secondBin, BigDecimal.ONE, DATE, true, reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE.plusDays(1), true, reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, false, reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, "Different reason"));
        assertThrows(SecurityException.class, () -> inventory.receiveReturn(VIEWER, entityId, "RRETRY-RETURN",
                firstIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, reason));
        var serial = inventory.searchSerials(VIEWER, entityId, "RRETRY-SERIAL", 0, 10).entries().getFirst();
        assertEquals("ISSUED", serial.status());
        assertEquals(DATE.plusDays(1), serial.lastMovementDate());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "RRETRY-RETURN", 0, 10).entries().size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_return WHERE entity_id = ?",
                Integer.class, entityId));
    }

    /** INV-LOT-02: every lot selection accepts the same 60-character code grammar as receipts. */
    @Test
    void longDottedLotCodesWorkForReservationAndNegativeAdjustment() {
        String lot = "lot." + "a".repeat(56);
        receive(lotSku, "LONG-LOT-RCV", "4", "3", lot, DATE.plusDays(20), List.of());
        long reservation = inventory.reserve(ADMIN, entityId, "LONG-LOT-RSV", lotSku,
                BigDecimal.ONE, "EA", DATE, lot, null);
        assertEquals(lot.toUpperCase(java.util.Locale.ROOT), inventory.reservation(VIEWER, entityId, reservation)
                .allocations().getFirst().batchCode());
        inventory.releaseReservation(ADMIN, entityId, reservation, "Unused demand");
        inventory.adjust(ADMIN, entityId, "LONG-LOT-ADJ", bin, lotSku, BigDecimal.ONE.negate(), "EA",
                BigDecimal.ZERO, DATE, lot, null, List.of(), "Damaged unit");
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId,
                "LOT-TOO-LONG", lotSku, BigDecimal.ONE, "EA", DATE, lot + "X", null));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "LOT-BAD-ADJ",
                bin, lotSku, BigDecimal.ONE.negate(), "EA", BigDecimal.ZERO, DATE, "bad lot!", null,
                List.of(), "Invalid lot"));
        var balance = inventory.searchStock(VIEWER, entityId, "INV-LOT", warehouse, bin, 0, 10)
                .entries().getFirst();
        assertEquals(new BigDecimal("3.000000"), balance.onHand());
        assertEquals(0, balance.reserved().signum());
        assertEquals(new BigDecimal("9.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-LOT-03: a reservation cannot smuggle a lot selector into bulk or serial allocation. */
    @Test
    void reservationRejectsLotSelectionsForOtherTrackingPolicies() {
        receive(bulkSku, "FIELD-BULK", "1", "4", null, null, List.of());
        receive(serialSku, "FIELD-SERIAL", "1", "7", null, null, List.of("FIELD-SER"));
        var bulkBatch = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10)
                .entries().getFirst().batchCode();
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "FIELD-BAD-BULK",
                bulkSku, BigDecimal.ONE, "EA", DATE, bulkBatch, null));
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "FIELD-BAD-SERIAL",
                serialSku, BigDecimal.ONE, "EA", DATE, "FIELD-SER", "FIELD-SER"));
        assertTrue(inventory.searchReservations(VIEWER, entityId, "FIELD-BAD-", null, 0, 10).entries().isEmpty());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "FIELD-SER", 0, 10)
                .entries().getFirst().status());
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(0, inventory.searchStock(VIEWER, entityId, "", warehouse, bin, 0, 10).entries().stream()
                .map(row -> row.reserved()).reduce(BigDecimal.ZERO, BigDecimal::add).signum());
    }

    /** INV-IDEM-06: adjustment keys bind cost/date/reason and physical lot/serial selections. */
    @Test
    void adjustmentRetriesRejectChangedPhysicalAndCostSnapshots() {
        catalog.createUnit(ADMIN, entityId, "BOX", "Box of two", "COUNT", new BigDecimal("2"));
        long bulk = inventory.adjust(ADMIN, entityId, "ADJ-KEY", bin, bulkSku, new BigDecimal("2"), "EA",
                new BigDecimal("4"), DATE, null, null, List.of(), "Opening stock");
        assertEquals(bulk, inventory.adjust(ADMIN, entityId, "ADJ-KEY", bin, bulkSku, BigDecimal.ONE, "BOX",
                new BigDecimal("4"), DATE, null, null, List.of(), "Opening stock"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-KEY", bin,
                bulkSku, new BigDecimal("2"), "EA", new BigDecimal("5"), DATE, null, null,
                List.of(), "Opening stock"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-KEY", bin,
                bulkSku, new BigDecimal("2"), "EA", new BigDecimal("4"), DATE.plusDays(1), null, null,
                List.of(), "Opening stock"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-KEY", bin,
                bulkSku, new BigDecimal("2"), "EA", new BigDecimal("4"), DATE, null, null,
                List.of(), "Changed reason"));
        long serial = inventory.adjust(ADMIN, entityId, "ADJ-SERIAL", bin, serialSku, new BigDecimal("2"), "EA",
                new BigDecimal("1.005"), DATE, null, null, List.of("ADJ-A", "ADJ-B"), "Serial opening");
        assertEquals(serial, inventory.adjust(ADMIN, entityId, "ADJ-SERIAL", bin, serialSku,
                new BigDecimal("2"), "EA", new BigDecimal("1.005"), DATE, null, null,
                List.of("ADJ-B", "ADJ-A"), "Serial opening"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-SERIAL", bin,
                serialSku, new BigDecimal("2"), "EA", new BigDecimal("1.005"), DATE, null, null,
                List.of("ADJ-A", "ADJ-C"), "Serial opening"));
        long lot = inventory.adjust(ADMIN, entityId, "ADJ-LOT", bin, lotSku, new BigDecimal("2"), "EA",
                new BigDecimal("3"), DATE, "ADJ-LOT-A", DATE.plusDays(20), List.of(), "Lot opening");
        assertEquals(lot, inventory.adjust(ADMIN, entityId, "ADJ-LOT", bin, lotSku, new BigDecimal("2"), "EA",
                new BigDecimal("3"), DATE, "ADJ-LOT-A", DATE.plusDays(20), List.of(), "Lot opening"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-LOT", bin,
                lotSku, new BigDecimal("2"), "EA", new BigDecimal("3"), DATE, "ADJ-LOT-B", DATE.plusDays(20),
                List.of(), "Lot opening"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-LOT", bin,
                lotSku, new BigDecimal("2"), "EA", new BigDecimal("3"), DATE, "ADJ-LOT-A", DATE.plusDays(21),
                List.of(), "Lot opening"));
        long decrease = inventory.adjust(ADMIN, entityId, "ADJ-LOT-OUT", bin, lotSku, BigDecimal.ONE.negate(),
                "EA", BigDecimal.ZERO, DATE, "ADJ-LOT-A", null, List.of(), "Damage");
        assertEquals(decrease, inventory.adjust(ADMIN, entityId, "ADJ-LOT-OUT", bin, lotSku, BigDecimal.ONE.negate(),
                "EA", BigDecimal.ZERO, DATE, "ADJ-LOT-A", null, List.of(), "Damage"));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-LOT-OUT", bin,
                lotSku, BigDecimal.ONE.negate(), "EA", BigDecimal.ZERO, DATE, "ADJ-LOT-B", null,
                List.of(), "Damage"));
        assertEquals(4, inventory.searchMovements(VIEWER, entityId, "ADJ-", 0, 100).entries().size());
        assertEquals(new BigDecimal("13.02"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-ADJ-01: the documented maximum reason fits its persisted movement without truncation. */
    @Test
    void adjustmentAcceptsFullReasonLengthAndPreservesItOnRetry() {
        String reason = "R".repeat(240);
        long movement = inventory.adjust(ADMIN, entityId, "ADJ-REASON", bin, bulkSku, BigDecimal.ONE,
                "EA", new BigDecimal("4"), DATE, null, null, List.of(), reason);
        assertEquals(reason, inventory.movement(VIEWER, entityId, movement).description());
        assertEquals(reason, inventory.movement(VIEWER, entityId, movement).lines().getFirst().memo());
        assertEquals(movement, inventory.adjust(ADMIN, entityId, "ADJ-REASON", bin, bulkSku, BigDecimal.ONE,
                "EA", new BigDecimal("4"), DATE, null, null, List.of(), reason));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "ADJ-LONG-REASON",
                bin, bulkSku, BigDecimal.ONE, "EA", new BigDecimal("4"), DATE, null, null, List.of(), reason + "R"));
        assertEquals(new BigDecimal("4.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "ADJ-", 0, 100).entries().size());
    }

    /** INV-IDEM-03: completed reservation retries preserve exact event, quantity, serial and history. */
    @Test
    void concurrentReservationTerminalRetriesHaveOnePhysicalEffect() throws Exception {
        receive(bulkSku, "TERM-BULK", "2", "4", null, null, List.of());
        receive(serialSku, "TERM-SERIAL", "1", "7", null, null, List.of("TERM-SER"));
        long fulfilled = inventory.reserve(ADMIN, entityId, "TERM-FUL", serialSku, BigDecimal.ONE,
                "EA", DATE, null, "TERM-SER");
        var ids = simultaneousIds(() -> inventory.fulfillReservation(ADMIN, entityId, fulfilled));
        assertEquals(ids.getFirst(), ids.getLast());
        assertEquals(ids.getFirst().longValue(), inventory.fulfillReservation(ADMIN, entityId, fulfilled));
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "RSV-TERM-FUL", 0, 10).entries().size());
        assertEquals("ISSUED", inventory.searchSerials(VIEWER, entityId, "TERM-SER", 0, 10)
                .entries().getFirst().status());
        assertEquals(DATE, inventory.movement(VIEWER, entityId, ids.getFirst()).movementDate());
        assertEquals(DATE, inventory.searchSerials(VIEWER, entityId, "TERM-SER", 0, 10)
                .entries().getFirst().lastMovementDate());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, fulfilled));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.releaseReservation(ADMIN, entityId, fulfilled, "Cannot release issued stock"));
        long released = inventory.reserve(ADMIN, entityId, "TERM-REL", bulkSku, new BigDecimal("2"),
                "EA", DATE, null, null);
        simultaneousIds(() -> {
            inventory.releaseReservation(ADMIN, entityId, released, " Demand cancelled ");
            return released;
        });
        inventory.releaseReservation(ADMIN, entityId, released, "Demand cancelled");
        assertEquals("RELEASED", inventory.reservation(VIEWER, entityId, released).status());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, released));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.releaseReservation(ADMIN, entityId, released, "Changed reason"));
        assertThrows(IllegalArgumentException.class,
                () -> inventory.fulfillReservation(ADMIN, entityId, released));
        assertThrows(SecurityException.class,
                () -> inventory.fulfillReservation(VIEWER, entityId, fulfilled));
        assertThrows(SecurityException.class,
                () -> inventory.releaseReservation(VIEWER, entityId, released, "Demand cancelled"));
        var balance = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10)
                .entries().getFirst();
        assertEquals(new BigDecimal("2.000000"), balance.onHand());
        assertEquals(0, balance.reserved().signum());
        assertEquals(new BigDecimal("2.000000"), balance.available());
        assertEquals(new BigDecimal("8.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-RES-DATE-01: explicit physical date is retained by movement and serial snapshots on retries. */
    @Test
    void datedReservationFulfillmentUsesPhysicalDateAndSameDateConcurrentRetries() throws Exception {
        String serial = "DATED-SERIAL-" + suffix;
        receive(serialSku, "DATED-RCV-" + suffix, "1", "12", null, null, List.of(serial));
        LocalDate movementDate = DATE.plusDays(4);
        long reservation = inventory.reserve(ADMIN, entityId, "DATED-RSV-" + suffix, serialSku,
                BigDecimal.ONE, "EA", DATE, null, serial);

        var movementIds = simultaneousIds(() -> inventory.fulfillReservation(ADMIN, entityId,
                reservation, movementDate));
        assertEquals(movementIds.getFirst(), movementIds.getLast());
        long movementId = movementIds.getFirst();
        var movement = inventory.movement(VIEWER, entityId, movementId);
        assertEquals(movementDate, movement.movementDate());
        assertEquals("RESERVATION", movement.sourceType());
        assertEquals(Long.toString(reservation), movement.sourceReference());
        assertEquals(1, movement.lines().size());
        assertEquals(new BigDecimal("1.000000"), movement.lines().getFirst().quantity());
        assertEquals(new BigDecimal("12.00"), movement.lines().getFirst().extendedCost());
        var serialState = inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().getFirst();
        assertEquals("ISSUED", serialState.status());
        assertEquals(movementDate, serialState.lastMovementDate());
        assertEquals(movementId, inventory.fulfillReservation(ADMIN, entityId, reservation, movementDate));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                + "AND source_type = 'RESERVATION' AND source_reference = ?", Integer.class,
                entityId, Long.toString(reservation)));
        assertEquals("FULFILLED", inventory.reservation(VIEWER, entityId, reservation).status());
    }

    /** INV-RES-DATE-02: changed-date retries fail before creating any additional physical or audit effect. */
    @Test
    void datedReservationFulfillmentRejectsChangedDateWithoutEffects() {
        String serial = "DATED-CONFLICT-" + suffix;
        receive(serialSku, "DC-RCV-" + suffix, "1", "15", null, null, List.of(serial));
        long reservation = inventory.reserve(ADMIN, entityId, "DC-RSV-" + suffix,
                serialSku, BigDecimal.ONE, "EA", DATE, null, serial);
        LocalDate movementDate = DATE.plusDays(2);
        long movementId = inventory.fulfillReservation(ADMIN, entityId, reservation, movementDate);
        var movementBefore = inventory.movement(VIEWER, entityId, movementId);
        var serialBefore = inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().getFirst();
        var reservationBefore = inventory.reservation(VIEWER, entityId, reservation);
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, reservation);
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class, () -> inventory.fulfillReservation(ADMIN, entityId,
                reservation, movementDate.plusDays(1)));

        assertEquals(reservationBefore, inventory.reservation(VIEWER, entityId, reservation));
        assertEquals(movementBefore, inventory.movement(VIEWER, entityId, movementId));
        assertEquals(serialBefore, inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().getFirst());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                + "AND source_type = 'RESERVATION' AND source_reference = ?", Integer.class,
                entityId, Long.toString(reservation)));
        assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                Integer.class, entityId, reservation));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }

    /** INV-RES-DATE-03: null is rejected for both new commands and fulfilled retries without side effects. */
    @Test
    void datedReservationFulfillmentRejectsNullDateBeforeConsumptionAndOnRetry() {
        String serial = "DATED-NULL-" + suffix;
        receive(serialSku, "DATED-NULL-RCV-" + suffix, "1", "17", null, null, List.of(serial));
        long reservation = inventory.reserve(ADMIN, entityId, "DATED-NULL-RSV-" + suffix,
                serialSku, BigDecimal.ONE, "EA", DATE, null, serial);
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, reservation);
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class,
                () -> inventory.fulfillReservation(ADMIN, entityId, reservation, null));

        assertEquals("ACTIVE", inventory.reservation(VIEWER, entityId, reservation).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                + "AND source_type = 'RESERVATION' AND source_reference = ?", Integer.class,
                entityId, Long.toString(reservation)));
        assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                Integer.class, entityId, reservation));
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        long movementId = inventory.fulfillReservation(ADMIN, entityId, reservation, DATE.plusDays(3));
        var movementBefore = inventory.movement(VIEWER, entityId, movementId);
        int fulfilledHistoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                Integer.class, entityId, reservation);
        int fulfilledAuditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> inventory.fulfillReservation(ADMIN, entityId, reservation, null));
        assertEquals(movementBefore, inventory.movement(VIEWER, entityId, movementId));
        assertEquals(fulfilledHistoryBefore, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                Integer.class, entityId, reservation));
        assertEquals(fulfilledAuditBefore, platform.audit(ADMIN).size());
    }

    /** INV-RES-DATE-04: dated consumption enforces role and owning-entity authorization. */
    @Test
    void datedReservationFulfillmentRejectsRoleAndForeignEntityWithoutEffects() {
        String serial = "DATED-DENIED-" + suffix;
        receive(serialSku, "DD-RCV-" + suffix, "1", "19", null, null, List.of(serial));
        long reservation = inventory.reserve(ADMIN, entityId, "DD-RSV-" + suffix,
                serialSku, BigDecimal.ONE, "EA", DATE, null, serial);
        String otherCode = "DD-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other dated reservation entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        int auditBefore = platform.audit(ADMIN).size();
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, reservation);

        assertThrows(SecurityException.class, () -> inventory.fulfillReservation(VIEWER, entityId,
                reservation, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> inventory.fulfillReservation(ADMIN, otherEntity,
                reservation, DATE.plusDays(1)));

        assertEquals("ACTIVE", inventory.reservation(VIEWER, entityId, reservation).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                + "AND source_type = 'RESERVATION' AND source_reference = ?", Integer.class,
                entityId, Long.toString(reservation)));
        assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                Integer.class, entityId, reservation));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }

    /** INV-RES-DATE-05: failure after one allocation rolls back earlier FIFO and movement changes. */
    @Test
    void datedReservationFulfillmentRollsBackPartialConsumptionOnFifoFailure() {
        receive(lotSku, "DRB-A-" + suffix, "1", "11", "DATED-LOT-A-" + suffix,
                DATE.plusDays(40), List.of());
        receive(lotSku, "DRB-B-" + suffix, "1", "17", "DATED-LOT-B-" + suffix,
                DATE.plusDays(50), List.of());
        long reservation = inventory.reserve(ADMIN, entityId, "DRB-RSV-" + suffix,
                lotSku, new BigDecimal("2"), "EA", DATE.plusDays(1), null, null);
        var allocations = inventory.reservation(VIEWER, entityId, reservation).allocations();
        assertEquals(2, allocations.size());
        var first = allocations.getFirst();
        var failing = allocations.getLast();
        long firstBatchId = jdbc.queryForObject("SELECT id FROM inventory_batch WHERE entity_id = ? "
                + "AND sku_id = ? AND batch_code = ?", Long.class, entityId, lotSku, first.batchCode());
        long failingBatchId = jdbc.queryForObject("SELECT id FROM inventory_batch WHERE entity_id = ? "
                + "AND sku_id = ? AND batch_code = ?", Long.class, entityId, lotSku, failing.batchCode());
        long firstLayerId = jdbc.queryForObject("SELECT id FROM inventory_fifo_layer WHERE entity_id = ? "
                + "AND bin_id = ? AND sku_id = ? AND batch_id = ? ORDER BY id LIMIT 1", Long.class,
                entityId, first.binId(), lotSku, firstBatchId);
        long failingLayerId = jdbc.queryForObject("SELECT id FROM inventory_fifo_layer WHERE entity_id = ? "
                + "AND bin_id = ? AND sku_id = ? AND batch_id = ? ORDER BY id LIMIT 1", Long.class,
                entityId, failing.binId(), lotSku, failingBatchId);
        BigDecimal firstOnHand = jdbc.queryForObject("SELECT on_hand FROM inventory_balance WHERE entity_id = ? "
                + "AND bin_id = ? AND sku_id = ? AND batch_id = ?", BigDecimal.class,
                entityId, first.binId(), lotSku, firstBatchId);
        BigDecimal firstReserved = jdbc.queryForObject("SELECT reserved FROM inventory_balance WHERE entity_id = ? "
                + "AND bin_id = ? AND sku_id = ? AND batch_id = ?", BigDecimal.class,
                entityId, first.binId(), lotSku, firstBatchId);
        BigDecimal firstLayerQuantity = jdbc.queryForObject("SELECT quantity_remaining FROM inventory_fifo_layer "
                + "WHERE id = ?", BigDecimal.class, firstLayerId);
        BigDecimal firstLayerValue = jdbc.queryForObject("SELECT value_remaining FROM inventory_fifo_layer "
                + "WHERE id = ?", BigDecimal.class, firstLayerId);
        BigDecimal failingLayerQuantity = jdbc.queryForObject("SELECT quantity_remaining FROM inventory_fifo_layer "
                + "WHERE id = ?", BigDecimal.class, failingLayerId);
        BigDecimal failingLayerValue = jdbc.queryForObject("SELECT value_remaining FROM inventory_fifo_layer "
                + "WHERE id = ?", BigDecimal.class, failingLayerId);
        jdbc.update("UPDATE inventory_fifo_layer SET quantity_remaining = 0, value_remaining = 0 WHERE id = ?",
                failingLayerId);
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, reservation);
        int auditBefore = platform.audit(ADMIN).size();

        try {
            assertThrows(IllegalStateException.class, () -> inventory.fulfillReservation(ADMIN, entityId,
                    reservation, DATE.plusDays(2)));

            assertEquals("ACTIVE", inventory.reservation(VIEWER, entityId, reservation).status());
            assertEquals(firstOnHand, jdbc.queryForObject("SELECT on_hand FROM inventory_balance "
                    + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ?", BigDecimal.class,
                    entityId, first.binId(), lotSku, firstBatchId));
            assertEquals(firstReserved, jdbc.queryForObject("SELECT reserved FROM inventory_balance "
                    + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ?", BigDecimal.class,
                    entityId, first.binId(), lotSku, firstBatchId));
            assertEquals(firstLayerQuantity, jdbc.queryForObject("SELECT quantity_remaining FROM "
                    + "inventory_fifo_layer WHERE id = ?", BigDecimal.class, firstLayerId));
            assertEquals(firstLayerValue, jdbc.queryForObject("SELECT value_remaining FROM "
                    + "inventory_fifo_layer WHERE id = ?", BigDecimal.class, firstLayerId));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? "
                    + "AND source_type = 'RESERVATION' AND source_reference = ?", Integer.class,
                    entityId, Long.toString(reservation)));
            assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history "
                    + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ?",
                    Integer.class, entityId, reservation));
            assertEquals(auditBefore, platform.audit(ADMIN).size());
        } finally {
            jdbc.update("UPDATE inventory_fifo_layer SET quantity_remaining = ?, value_remaining = ? WHERE id = ?",
                    failingLayerQuantity, failingLayerValue, failingLayerId);
        }
    }

    /** INV-IDEM-04: repeated dispatch/receive return their original events without additional layers. */
    @Test
    void concurrentTransferTerminalRetriesPreserveTransitAndCost() throws Exception {
        receive(bulkSku, "TERM-STOCK", "5", "4", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "TERM-TR", bin, secondBin, DATE,
                "Idempotent transfer", List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        var dispatched = simultaneousIds(() -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(dispatched.getFirst(), dispatched.getLast());
        assertEquals(new BigDecimal("3.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, secondBin, 0, 10).entries().getFirst().inTransit());
        var received = simultaneousIds(() -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(received.getFirst(), received.getLast());
        inventory.setBinActive(ADMIN, entityId, secondBin, false);
        assertEquals(received.getFirst().longValue(), inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(dispatched.getFirst().longValue(), inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'TRANSFER' AND document_id = ?", Integer.class, entityId, transfer));
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, "TERM-TR-", 0, 10).entries().size());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
        var balances = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, null, 0, 10).entries();
        assertEquals(new BigDecimal("5.000000"), balances.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(0, balances.stream().map(row -> row.inTransit()).reduce(BigDecimal.ZERO, BigDecimal::add).signum());
        assertEquals(new BigDecimal("20.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertThrows(SecurityException.class, () -> inventory.receiveTransfer(VIEWER, entityId, transfer));
        assertThrows(SecurityException.class, () -> inventory.dispatchTransfer(VIEWER, entityId, transfer));
    }

    /** INV-IDEM-05: competing release and consumption commit exactly one terminal result. */
    @Test
    void releaseAndFulfillmentRaceHasOneTerminalEffect() throws Exception {
        receive(bulkSku, "TERM-RACE-RCV", "3", "4", null, null, List.of());
        long reservation = inventory.reserve(ADMIN, entityId, "TERM-RACE", bulkSku,
                new BigDecimal("3"), "EA", DATE, null, null);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var release = executor.submit(() -> tryReservationCompletion(ready, start, reservation, true));
            var fulfill = executor.submit(() -> tryReservationCompletion(ready, start, reservation, false));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(1, (release.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (fulfill.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        boolean fulfilled = "FULFILLED".equals(inventory.reservation(VIEWER, entityId, reservation).status());
        var balances = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10).entries();
        assertEquals(0, balances.stream().map(row -> row.reserved()).reduce(BigDecimal.ZERO, BigDecimal::add).signum());
        assertEquals(0, (fulfilled ? BigDecimal.ZERO : new BigDecimal("3")).compareTo(
                balances.stream().map(row -> row.onHand()).reduce(BigDecimal.ZERO, BigDecimal::add)));
        assertEquals(new BigDecimal(fulfilled ? "0.00" : "12.00"),
                inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(fulfilled ? 1 : 0,
                inventory.searchMovements(VIEWER, entityId, "RSV-TERM-RACE", 0, 10).entries().size());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ? "
                + "AND document_type = 'RESERVATION' AND document_id = ?", Integer.class, entityId, reservation));
    }

    /** Attempts one synchronized terminal state without hiding unexpected errors. */
    private boolean tryReservationCompletion(CountDownLatch ready, CountDownLatch start, long reservation,
                                             boolean release) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            if (release) {
                inventory.releaseReservation(ADMIN, entityId, reservation, "Cancelled demand");
            } else {
                inventory.fulfillReservation(ADMIN, entityId, reservation);
            }
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** Runs the same public command simultaneously and returns both real command results. */
    private List<Long> simultaneousIds(java.util.concurrent.Callable<Long> command) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        java.util.concurrent.Callable<Long> synchronizedCommand = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            return command.call();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(synchronizedCommand);
            var second = executor.submit(synchronizedCommand);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
    }

    /** INV-TRANSFER-01: returned dispatch restores exact FIFO cents and serials without changing reservations. */
    @Test
    void reverseDispatchPreservesCostSerialAndReservationHistory() {
        receive(bulkSku, "REV-CENTS-A", "3", "0.006667", null, null, List.of());
        receive(bulkSku, "REV-CENTS-B", "2", "0.02", null, null, List.of());
        receive(serialSku, "REV-SERIAL", "1", "9", null, null, List.of("REV-SERIAL-1"));
        receive(lotSku, "REV-LOT-RCV", "2", "3", "REV-LOT", DATE.plusDays(20), List.of());
        long reservation = inventory.reserve(ADMIN, entityId, "REV-RESERVE", bulkSku,
                BigDecimal.ONE, "EA", DATE, null, null);
        long transfer = inventory.createTransfer(ADMIN, entityId, "REV-XFER", bin, secondBin, DATE,
                "Dispatch to be returned", List.of(item(bulkSku, "4", "EA", "0", null, null, List.of()),
                        item(serialSku, "1", "EA", "0", null, null, List.of("REV-SERIAL-1")),
                        item(lotSku, "1", "EA", "0", "REV-LOT", null, List.of())));
        long dispatch = inventory.dispatchTransfer(ADMIN, entityId, transfer);
        var original = inventory.movement(VIEWER, entityId, dispatch);
        assertEquals(new BigDecimal("3.02"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, transfer, DATE.minusDays(1), "Returned"));
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, transfer, DATE, " "));
        assertThrows(SecurityException.class, () -> inventory.reverseDispatchedTransfer(
                VIEWER, entityId, transfer, DATE, "Returned"));
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, 999999, transfer, DATE, "Returned"));
        String otherCode = "REV-OTHER" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other transfer books", "EUR");
        long otherId = platform.legalEntities(ADMIN).stream().filter(row -> row.code().equals(otherCode))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, otherId, transfer, DATE, "Foreign transfer"));
        inventory.setBinActive(ADMIN, entityId, bin, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, transfer, DATE, "Returned"));
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        inventory.setBinActive(ADMIN, entityId, bin, true);
        long reversal = inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned");
        assertEquals(reversal, inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned"));
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, transfer, DATE.plusDays(1), "Returned"));
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, transfer, DATE, "Different reason"));
        assertEquals(original, inventory.movement(VIEWER, entityId, dispatch));
        var event = inventory.movement(VIEWER, entityId, reversal);
        assertEquals("TRANSFER_REVERSAL", event.sourceType());
        assertEquals(Long.toString(transfer), event.sourceReference());
        assertEquals(new BigDecimal("12.04"), event.lines().stream().map(line -> line.extendedCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("15.06"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals("CANCELLED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals("ACTIVE", inventory.reservation(VIEWER, entityId, reservation).status());
        var bulk = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10)
                .entries().getFirst();
        assertEquals(new BigDecimal("5.000000"), bulk.onHand());
        assertEquals(new BigDecimal("1.000000"), bulk.reserved());
        assertEquals(new BigDecimal("4.000000"), bulk.available());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 0, 10).entries().isEmpty());
        var serial = inventory.searchSerials(VIEWER, entityId, "REV-SERIAL-1", 0, 10).entries().getFirst();
        assertEquals("AVAILABLE", serial.status());
        assertTrue(serial.binCode().endsWith("MAIN"));
        var lot = inventory.searchLots(VIEWER, entityId, "REV-LOT", 0, 10).entries().getFirst();
        assertEquals("REV-LOT", lot.lotCode());
        assertEquals(DATE.plusDays(20), lot.expiresOn());
        assertEquals(new BigDecimal("2.000000"), lot.quantity());
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertThrows(IllegalArgumentException.class, () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        long draft = inventory.createTransfer(ADMIN, entityId, "REV-DRAFT", bin, secondBin, DATE,
                "Undispatched", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, draft, DATE, "Not dispatched"));
        inventory.cancelTransfer(ADMIN, entityId, draft, "Draft cancellation");
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, draft, DATE, "Never dispatched"));
        long received = inventory.createTransfer(ADMIN, entityId, "REV-RECEIVED", bin, secondBin, DATE,
                "Received transfer", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, received);
        inventory.receiveTransfer(ADMIN, entityId, received);
        assertThrows(IllegalArgumentException.class, () -> inventory.reverseDispatchedTransfer(
                ADMIN, entityId, received, DATE, "Already received"));
        assertEquals("RECEIVED", inventory.transfer(VIEWER, entityId, received).status());
        assertEquals(new BigDecimal("15.06"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-TRANSFER-02: a late source balance overflow rolls back event/layers and permits recovery. */
    @Test
    void reverseDispatchRollsBackOnCapacityFailureAndRecovers() {
        String maximum = "9999999999999.999999";
        receive(bulkSku, "OVF-RCV", maximum, "0", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "OVF-XFER", bin, secondBin, DATE,
                "Capacity failure", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.adjust(ADMIN, entityId, "OVF-TOPUP", bin, bulkSku, BigDecimal.ONE, "EA", BigDecimal.ZERO,
                DATE, null, null, List.of(), "Fill source capacity");
        int events = inventory.searchMovements(VIEWER, entityId, "OVF-", 0, 100).entries().size();
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned"));
        assertEquals(events, inventory.searchMovements(VIEWER, entityId, "OVF-", 0, 100).entries().size());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "OVF-XFER-REV", 0, 10).entries().isEmpty());
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals(new BigDecimal(maximum), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(BigDecimal.ONE.setScale(6), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, secondBin, 0, 10).entries().getFirst().inTransit());
        inventory.issue(ADMIN, entityId, "OVF-MAKE-ROOM", bin, DATE, "Free one unit of capacity",
                List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        long reversal = inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned");
        assertTrue(reversal > 0);
        assertEquals(new BigDecimal(maximum), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-TRANSFER-05: an occupied event reference rejects reversal without changing transit. */
    @Test
    void reversalReferenceConflictDoesNotCreateStockOrLayers() {
        receive(bulkSku, "COLLIDE-RCV", "3", "4", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "COLLIDE-XFER", bin, secondBin, DATE,
                "Conflicting event reference", List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.issue(ADMIN, entityId, "COLLIDE-XFER-REV", bin, DATE, "Existing unrelated issue",
                List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        int events = inventory.searchMovements(VIEWER, entityId, "COLLIDE-", 0, 100).entries().size();
        var error = assertThrows(IllegalArgumentException.class,
                () -> inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Returned"));
        assertTrue(error.getMessage().contains("reference already exists"));
        assertEquals(events, inventory.searchMovements(VIEWER, entityId, "COLLIDE-", 0, 100).entries().size());
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertTrue(inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("2.000000"), inventory.searchStock(VIEWER, entityId, "INV-BULK",
                warehouse, secondBin, 0, 10).entries().getFirst().inTransit());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-TRANSFER-03: destination receipt and return-to-source cannot both apply. */
    @Test
    void concurrentReceiveAndReverseDispatchHaveOneWinner() throws Exception {
        receive(bulkSku, "RACE-RCV", "4", "4", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "RACE-XFER", bin, secondBin, DATE,
                "Receipt/reversal race", List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var receive = executor.submit(() -> tryCompleteTransfer(ready, start, transfer, false));
            var reverse = executor.submit(() -> tryCompleteTransfer(ready, start, transfer, true));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(1, (receive.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (reverse.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        var rows = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, null, 0, 10).entries();
        assertEquals(new BigDecimal("4.000000"), rows.stream().map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(0, rows.stream().map(row -> row.inTransit()).reduce(BigDecimal.ZERO, BigDecimal::add).signum());
        assertEquals(new BigDecimal("16.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, "RACE-XFER", 0, 10).entries().size());
        assertTrue(java.util.Set.of("RECEIVED", "CANCELLED")
                .contains(inventory.transfer(VIEWER, entityId, transfer).status()));
    }

    /** Runs one synchronized terminal transfer command, exposing unexpected failures. */
    private boolean tryCompleteTransfer(CountDownLatch ready, CountDownLatch start, long transfer, boolean reverse)
            throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            if (reverse) {
                inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE, "Goods returned");
            } else {
                inventory.receiveTransfer(ADMIN, entityId, transfer);
            }
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** INV-READ-02: depleted and never-stocked reorder rows share ordinary stock pagination. */
    @Test
    void reorderRowsParticipateInStablePaginationAndFilters() {
        receive(bulkSku, "PAGE-BULK", "2", "4", null, null, List.of());
        receive(lotSku, "PAGE-LOT-A", "1", "4", "PAGE-A", DATE.plusDays(20), List.of());
        receive(lotSku, "PAGE-LOT-B", "1", "4", "PAGE-B", DATE.plusDays(20), List.of());
        inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, new BigDecimal("5"));
        inventory.setReorderPoint(ADMIN, entityId, secondBin, bulkSku, new BigDecimal("7"));
        inventory.setReorderPoint(ADMIN, entityId, bin, lotSku, new BigDecimal("9"));
        inventory.setReorderPoint(ADMIN, entityId, bin, serialSku, BigDecimal.ONE);
        var all = inventory.searchStock(VIEWER, entityId, "", null, null, 0, 100);
        assertEquals(5, all.entries().size());
        assertFalse(all.hasNext());
        var first = inventory.searchStock(VIEWER, entityId, "", null, null, 0, 2);
        var second = inventory.searchStock(VIEWER, entityId, "", null, null, 1, 2);
        var third = inventory.searchStock(VIEWER, entityId, "", null, null, 2, 2);
        assertTrue(first.hasNext());
        assertTrue(second.hasNext());
        assertFalse(third.hasNext());
        var combined = new java.util.ArrayList<>(first.entries());
        combined.addAll(second.entries());
        combined.addAll(third.entries());
        assertEquals(all.entries(), combined);
        assertEquals(5, combined.stream().map(row -> row.skuId() + ":" + row.binId() + ":" + row.batchCode())
                .distinct().count());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 3, 2).entries().isEmpty());
        assertEquals(1, inventory.searchStock(VIEWER, entityId, "PICK", warehouse, secondBin, 0, 2)
                .entries().size());
        var zero = inventory.searchStock(VIEWER, entityId, "INV-SERIAL", warehouse, bin, 0, 2)
                .entries().getFirst();
        assertEquals(0, zero.onHand().signum());
        assertEquals(0, zero.reserved().signum());
        assertEquals(0, zero.available().signum());
        assertEquals(0, zero.inTransit().signum());
        assertEquals(0, BigDecimal.ONE.compareTo(zero.reorderPoint()));
        inventory.issue(ADMIN, entityId, "PAGE-DEPLETE", bin, DATE, "Deplete bulk stock",
                List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        assertEquals(5, inventory.searchStock(VIEWER, entityId, "", warehouse, null, 0, 100).entries().size());
        assertEquals(0, inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 2)
                .entries().getFirst().onHand().signum());
    }

    /** INV-READ-03: transit rows suppress empty reorder duplicates without hiding remaining pages. */
    @Test
    void inTransitReorderRowsAreNotDuplicatedAndZeroOnlyPagesRemainReachable() {
        inventory.setReorderPoint(ADMIN, entityId, secondBin, bulkSku, BigDecimal.ONE);
        inventory.setReorderPoint(ADMIN, entityId, secondBin, lotSku, BigDecimal.ONE);
        inventory.setReorderPoint(ADMIN, entityId, secondBin, serialSku, BigDecimal.ONE);
        var emptyFirst = inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 0, 1);
        assertTrue(emptyFirst.hasNext());
        assertEquals(bulkSku, emptyFirst.entries().getFirst().skuId());
        assertEquals(lotSku, inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 1, 1)
                .entries().getFirst().skuId());
        assertFalse(inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 2, 1).hasNext());
        receive(bulkSku, "PAGE-TRANSIT-RCV", "2", "4", null, null, List.of());
        long transfer = inventory.createTransfer(ADMIN, entityId, "PAGE-TRANSIT", bin, secondBin, DATE,
                "Transfer for reorder query", List.of(item(bulkSku, "2", "EA", "0", null, null, List.of())));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        var rows = inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 0, 100).entries();
        assertEquals(3, rows.size());
        assertEquals(1, rows.stream().filter(row -> row.skuId() == bulkSku).count());
        assertEquals(new BigDecimal("2.000000"), rows.getFirst().inTransit());
        assertEquals(0, rows.getFirst().onHand().signum());
        inventory.receiveTransfer(ADMIN, entityId, transfer);
        var received = inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 0, 100).entries();
        assertEquals(3, received.size());
        assertEquals(new BigDecimal("2.000000"), received.getFirst().onHand());
        assertEquals(0, received.getFirst().inTransit().signum());
    }

    /** INV-READ-01: stable event lookup checks entity scope before exposing historical costs. */
    @Test
    void movementLookupReturnsExactSnapshotAndEnforcesEntityScope() {
        receive(bulkSku, "LOOKUP-RCV", "10", "40", null, null, List.of());
        var issue = inventory.issue(ADMIN, entityId, "LOOKUP-ISS", bin, DATE, "Read original event",
                List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
        assertEquals(issue, inventory.movement(VIEWER, entityId, issue.id()));
        assertEquals(new BigDecimal("120.00"), inventory.movement(VIEWER, entityId, issue.id())
                .lines().getFirst().extendedCost());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.movement(VIEWER, entityId, Long.MAX_VALUE));
        String otherCode = "READ-OTHER" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other inventory books", "EUR");
        long otherId = platform.legalEntities(ADMIN).stream().filter(row -> row.code().equals(otherCode))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.movement(ADMIN, otherId, issue.id()));
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        assertThrows(SecurityException.class, () -> inventory.movement(VIEWER, entityId, issue.id()));
        assertEquals(issue, inventory.movement(ADMIN, entityId, issue.id()));
    }

    /** INV-COST-01: repeated partial returns cannot create cents beyond original issue cost. */
    @Test
    void partialReturnsConserveOriginalExtendedCostIncludingScrappedQuantity() {
        receive(bulkSku, "CENT-RCV", "3", "0.006667", null, null, List.of());
        var issue = inventory.issue(ADMIN, entityId, "CENT-ISS", bin, DATE, "Issue fractional cents",
                List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
        assertEquals(new BigDecimal("0.02"), issue.lines().getFirst().extendedCost());
        String[] cumulativeValues = {"0.01", "0.01", "0.02"};
        for (int i = 0; i < 3; i++) {
            inventory.receiveReturn(ADMIN, entityId, "CENT-RET-" + i, issue.id(), 1, bin,
                    BigDecimal.ONE, DATE, true, "Resalable partial return");
            assertEquals(new BigDecimal(cumulativeValues[i]),
                    inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        }
        assertEquals(new BigDecimal("0.02"), inventory.searchMovements(VIEWER, entityId, "CENT-RET-", 0, 10)
                .entries().stream().flatMap(movement -> movement.lines().stream())
                .map(line -> line.extendedCost()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("3.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().onHand());
        var secondIssue = inventory.issue(ADMIN, entityId, "CENT-ISS-2", bin, DATE,
                "Reissue returned stock", List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
        assertEquals(new BigDecimal("0.02"), secondIssue.lines().getFirst().extendedCost());
        inventory.receiveReturn(ADMIN, entityId, "CENT-SCRAP", secondIssue.id(), 1, bin,
                BigDecimal.ONE, DATE, false, "Damaged unit");
        inventory.receiveReturn(ADMIN, entityId, "CENT-RESTOCK", secondIssue.id(), 1, bin,
                new BigDecimal("2"), DATE, true, "Two resalable units");
        assertEquals(new BigDecimal("0.01"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(new BigDecimal("2.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                "CENT-EXCESS", secondIssue.id(), 1, bin, BigDecimal.ONE, DATE, true, "Excess return"));
        assertEquals(new BigDecimal("0.01"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-ALLOC-01: inactive storage is visible but cannot satisfy new reservations. */
    @Test
    void inactiveStorageCannotSatisfyReservationsAndFailureLeavesNoAllocation() {
        receive(bulkSku, "INACTIVE-RCV", "10", "4", null, null, List.of());
        inventory.setBinActive(ADMIN, entityId, bin, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId,
                "INACTIVE-RSV", bulkSku, new BigDecimal("6"), "EA", DATE, null, null));
        assertEquals(new BigDecimal("10.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertTrue(inventory.searchReservations(VIEWER, entityId, "INACTIVE-RSV", null, 0, 10)
                .entries().isEmpty());
        inventory.setBinActive(ADMIN, entityId, bin, true);
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId,
                "INACTIVE-RSV", bulkSku, new BigDecimal("6"), "EA", DATE, null, null));
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, true);
        long reservation = inventory.reserve(ADMIN, entityId, "INACTIVE-RSV", bulkSku,
                new BigDecimal("6"), "EA", DATE, null, null);
        assertEquals("ACTIVE", inventory.reservation(VIEWER, entityId, reservation).status());
        assertEquals(new BigDecimal("4.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().available());
    }

    /** INV-RANGE-01: out-of-column quantities reject, while exact maximum zero-cost stock remains usable. */
    @Test
    void quantityColumnBoundsRejectOverflowAndPreserveMaximumBoundary() {
        BigDecimal over = new BigDecimal("10000000000000");
        assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                "RANGE-RECEIPT", bin, DATE, "Oversized quantity",
                List.of(new StockItemRequest(bulkSku, over, "EA", BigDecimal.ZERO, null, null, List.of(), "Range"))));
        assertTrue(inventory.searchReceipts(VIEWER, entityId, "RANGE-RECEIPT", null, 0, 10).entries().isEmpty());
        String maximum = "9999999999999.999999";
        receive(bulkSku, "RANGE-STOCK", maximum, "0", null, null, List.of());
        long count = inventory.createCount(ADMIN, entityId, "RANGE-COUNT", bin, DATE);
        var original = inventory.count(VIEWER, entityId, count);
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", over));
        assertThrows(IllegalArgumentException.class, () -> inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, over));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "RANGE-ADJUST", bin,
                bulkSku, over, "EA", BigDecimal.ZERO, DATE, null, null, List.of(), "Oversized adjustment"));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(original, inventory.count(VIEWER, entityId, count));
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", new BigDecimal(maximum));
        inventory.postCount(ADMIN, entityId, count);
        inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, new BigDecimal(maximum));
        long reservation = inventory.reserve(ADMIN, entityId, "RANGE-RESERVE", bulkSku,
                new BigDecimal(maximum), "EA", DATE, null, null);
        inventory.releaseReservation(ADMIN, entityId, reservation, "Boundary release");
        var issued = inventory.issue(ADMIN, entityId, "RANGE-ISSUE", bin, DATE, "Boundary depletion",
                List.of(item(bulkSku, maximum, "EA", "0", null, null, List.of())));
        assertEquals(new BigDecimal(maximum), issued.lines().getFirst().quantity());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-RANGE-01: base-cost and unit conversion overflow are business errors, not SQL failures. */
    @Test
    void costAndConvertedQuantityBoundsRejectBeforePersistence() {
        String over = "10000000000000";
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                "RANGE-COST", bin, DATE, "Oversized cost", List.of(item(bulkSku, "1", "EA", over, null, null, List.of()))));
        assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "RANGE-COST-ADJ", bin,
                bulkSku, BigDecimal.ONE, "EA", new BigDecimal(over), DATE, null, null, List.of(), "Oversized cost"));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        catalog.createUnit(ADMIN, entityId, "PAIR", "Pair", "COUNT", new BigDecimal("2"));
        auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                "RANGE-CONVERT", bin, DATE, "Converted quantity overflow",
                List.of(item(bulkSku, "5000000000000", "PAIR", "0", null, null, List.of()))));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "", 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", Integer.class, entityId));
    }

    /** INV-RANGE-02: an overflowing later line rolls back posting; the exact maximum line value can recover. */
    @Test
    void extendedValueOverflowRollsBackEveryLineAndExactBoundaryCanBeDepleted() {
        String maximumCost = "9999999999999.999999";
        BigDecimal maximumValue = new BigDecimal("99999999999999999.99");
        long receipt = inventory.createReceipt(ADMIN, entityId, "RANGE-VALUE", bin, DATE, "Value overflow",
                List.of(item(bulkSku, "2", "EA", "4", null, null, List.of()),
                        item(bulkSku, "10001", "EA", maximumCost, null, null, List.of())));
        var original = inventory.receipt(VIEWER, entityId, receipt);
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(original, inventory.receipt(VIEWER, entityId, receipt));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "RANGE-VALUE", 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?", Integer.class, entityId));
        inventory.cancelReceipt(ADMIN, entityId, receipt, "Correct oversized line");
        long corrected = inventory.createReceipt(ADMIN, entityId, "RANGE-VALUE-OK", bin, DATE, "Maximum value",
                List.of(item(bulkSku, "10000", "EA", maximumCost, null, null, List.of())));
        long event = inventory.postReceipt(ADMIN, entityId, corrected);
        assertEquals(maximumValue, inventory.movement(VIEWER, entityId, event).lines().getFirst().extendedCost());
        assertEquals(maximumValue, inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, corrected));
        var issue = inventory.issue(ADMIN, entityId, "RANGE-VALUE-ISS", bin, DATE, "Maximum depletion",
                List.of(item(bulkSku, "10000", "EA", "0", null, null, List.of())));
        assertEquals(maximumValue, issue.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-VALID-01: fractional and out-of-int-range serial quantities are business errors without effects. */
    @Test
    void serializedQuantityMismatchRejectsWithoutIntegerConversionErrorsOrEffects() {
        receive(serialSku, "SBOUND-STOCK", "1", "11", null, null, List.of("SBOUND-EXISTING"));
        var before = inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10);
        int auditBefore = platform.audit(ADMIN).size();
        for (String invalid : List.of("0.5", "2147483648")) {
            var incoming = item(serialSku, invalid, "EA", "11", null, null, List.of("SBOUND-NEW"));
            var outgoing = item(serialSku, invalid, "EA", "0", null, null, List.of("SBOUND-EXISTING"));
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "SBOUND-RECEIPT", bin, DATE, "Invalid serial acquisition", List.of(incoming)), invalid);
            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId,
                    "SBOUND-ISSUE", bin, DATE, "Invalid serial issue", List.of(outgoing)), invalid);
            assertThrows(IllegalArgumentException.class, () -> inventory.createTransfer(ADMIN, entityId,
                    "SBOUND-TRANSFER", bin, secondBin, DATE, "Invalid serial transfer", List.of(outgoing)), invalid);
            assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId,
                    "SBOUND-RESERVE", serialSku, new BigDecimal(invalid), "EA", DATE, null, "SBOUND-EXISTING"), invalid);
            assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId,
                    "SBOUND-ADDITION", bin, serialSku, new BigDecimal(invalid), "EA", new BigDecimal("11"),
                    DATE, null, null, List.of("SBOUND-NEW"), "Invalid serial addition"), invalid);
            assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId,
                    "SBOUND-REMOVAL", bin, serialSku, new BigDecimal(invalid).negate(), "EA", null,
                    DATE, null, null, List.of("SBOUND-EXISTING"), "Invalid serial removal"), invalid);
        }
        assertEquals(before, inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertTrue(inventory.searchReceipts(VIEWER, entityId, "SBOUND-RECEIPT", null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchTransfers(VIEWER, entityId, "SBOUND-TRANSFER", null, 0, 10).entries().isEmpty());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "", 0, 10).entries().size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
    }

    /** INV-VALID-01: fractional package inputs remain valid when exact conversion yields whole serialized base units. */
    @Test
    void fractionalPackagesWithWholeSerialBaseUnitsRetainCapturedCost() {
        catalog.createUnit(ADMIN, entityId, "PAIR", "Pair", "COUNT", new BigDecimal("2"));
        long receipt = inventory.createReceipt(ADMIN, entityId, "PAIR-RECEIPT", bin, DATE,
                "One serialized base unit", List.of(item(serialSku, "0.5", "PAIR", "11", null, null, List.of("PAIR-SERIAL"))));
        long received = inventory.postReceipt(ADMIN, entityId, receipt);
        assertEquals(new BigDecimal("1.000000"), inventory.movement(VIEWER, entityId, received).lines().getFirst().quantity());
        long transfer = inventory.createTransfer(ADMIN, entityId, "PAIR-TRANSFER", bin, secondBin, DATE,
                "Relocate one base unit", List.of(item(serialSku, "0.5", "PAIR", "0", null, null, List.of("PAIR-SERIAL"))));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.receiveTransfer(ADMIN, entityId, transfer);
        var issue = inventory.issue(ADMIN, entityId, "PAIR-ISSUE", secondBin, DATE, "Issue one base unit",
                List.of(item(serialSku, "0.5", "PAIR", "0", null, null, List.of("PAIR-SERIAL"))));
        assertEquals(new BigDecimal("1.000000"), issue.lines().getFirst().quantity());
        assertEquals(new BigDecimal("11.00"), issue.lines().getFirst().extendedCost());
        long addition = inventory.adjust(ADMIN, entityId, "PAIR-ADD", bin, serialSku, new BigDecimal("0.5"),
                "PAIR", new BigDecimal("13"), DATE, null, null, List.of("PAIR-ADJUSTED"), "Found serial");
        assertEquals(addition, inventory.adjust(ADMIN, entityId, "PAIR-ADD", bin, serialSku, new BigDecimal("0.500000"),
                "PAIR", new BigDecimal("13"), DATE, null, null, List.of("PAIR-ADJUSTED"), "Found serial"));
        long removal = inventory.adjust(ADMIN, entityId, "PAIR-REMOVE", bin, serialSku, new BigDecimal("-0.5"),
                "PAIR", null, DATE, null, null, List.of("PAIR-ADJUSTED"), "Remove serial");
        assertEquals(new BigDecimal("13.00"), inventory.movement(VIEWER, entityId, removal).lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertTrue(inventory.searchSerials(VIEWER, entityId, "PAIR-", 0, 10).entries().stream()
                .allMatch(serial -> serial.status().equals("ISSUED")));
    }

    /** INV-VALID-02: malformed receipt payloads leave no document, stock, layer or audit residue. */
    @Test
    void receiptInputBoundariesAreAtomicAndMaximumLineCountCanRecover() {
        catalog.createUnit(ADMIN, entityId, "KG", "Kilogram", "WEIGHT", BigDecimal.ONE);
        var valid = item(bulkSku, "1", "EA", "4", null, null, List.of());
        int auditBefore = platform.audit(ADMIN).size();
        List<List<StockItemRequest>> invalidLists = java.util.Arrays.asList(null, List.of(),
                java.util.Collections.singletonList(null), java.util.Collections.nCopies(101, valid));
        for (var lines : invalidLists) {
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "BOUND-RECEIPT", bin, DATE, "Boundary receipt", lines));
        }
        for (BigDecimal quantity : java.util.Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("0.0000001"))) {
            var line = new StockItemRequest(bulkSku, quantity, "EA", new BigDecimal("4"), null, null, List.of(), "Boundary");
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "BOUND-RECEIPT", bin, DATE, "Boundary receipt", List.of(line)));
        }
        for (BigDecimal cost : java.util.Arrays.asList(null, new BigDecimal("-1"), new BigDecimal("0.0000001"))) {
            var line = new StockItemRequest(bulkSku, BigDecimal.ONE, "EA", cost, null, null, List.of(), "Boundary");
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "BOUND-RECEIPT", bin, DATE, "Boundary receipt", List.of(line)));
        }
        for (String unit : java.util.Arrays.asList(null, "", "BAD UNIT", "MISSING", "KG")) {
            var line = new StockItemRequest(bulkSku, BigDecimal.ONE, unit, new BigDecimal("4"), null, null, List.of(), "Boundary");
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "BOUND-RECEIPT", bin, DATE, "Boundary receipt", List.of(line)));
        }
        var invalidTracking = List.of(
                item(bulkSku, "1", "EA", "4", "LOT", null, List.of()),
                item(bulkSku, "1", "EA", "4", null, DATE, List.of()),
                item(bulkSku, "1", "EA", "4", null, null, List.of("BULK-SERIAL")),
                item(lotSku, "1", "EA", "4", null, null, List.of()),
                item(lotSku, "1", "EA", "4", "BAD LOT", null, List.of()),
                item(lotSku, "1", "EA", "4", "L".repeat(61), null, List.of()),
                item(lotSku, "1", "EA", "4", "LOT", null, List.of("LOT-SERIAL")),
                item(serialSku, "1", "EA", "4", null, null, List.of()),
                item(serialSku, "1", "EA", "4", null, null, List.of("BAD SERIAL")),
                item(serialSku, "2", "EA", "4", null, null, List.of("DUP", "DUP")),
                item(serialSku, "1", "EA", "4", "LOT", null, List.of("SERIAL")),
                item(serialSku, "1", "EA", "4", null, DATE, List.of("SERIAL")),
                new StockItemRequest(bulkSku, BigDecimal.ONE, "EA", new BigDecimal("4"), null, null, List.of(), "M".repeat(241)));
        for (var line : invalidTracking) {
            assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                    "BOUND-RECEIPT", bin, DATE, "Boundary receipt", List.of(line)));
        }
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertTrue(inventory.searchReceipts(VIEWER, entityId, "BOUND-RECEIPT", null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_receipt_line WHERE entity_id = ?", Integer.class, entityId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?", Integer.class, entityId));
        long receipt = inventory.createReceipt(ADMIN, entityId, "BOUND-RECEIPT", bin, DATE,
                "Boundary receipt", java.util.Collections.nCopies(100, valid));
        long event = inventory.postReceipt(ADMIN, entityId, receipt);
        assertEquals(100, inventory.receipt(VIEWER, entityId, receipt).lines().size());
        assertEquals(100, inventory.movement(VIEWER, entityId, event).lines().size());
        assertEquals(new BigDecimal("100.000000"), inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().getFirst().onHand());
        assertEquals(new BigDecimal("400.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?", Integer.class, entityId));
    }

    /** INV-READ-04: all paged read families enforce the same public bounds without mutations. */
    @Test
    void inventoryReadFamiliesRejectInvalidFiltersAndAcceptDocumentedBounds() {
        record Filters(String text, int page, int size) {}
        record Query(String name, java.util.function.Function<Filters, org.kitchensink.erp.inventory.api.InventoryPage<?>> read) {}
        List<Query> queries = List.of(
                new Query("stock", f -> inventory.searchStock(VIEWER, entityId, f.text(), null, null, f.page(), f.size())),
                new Query("receipts", f -> inventory.searchReceipts(VIEWER, entityId, f.text(), null, f.page(), f.size())),
                new Query("reservations", f -> inventory.searchReservations(VIEWER, entityId, f.text(), null, f.page(), f.size())),
                new Query("transfers", f -> inventory.searchTransfers(VIEWER, entityId, f.text(), null, f.page(), f.size())),
                new Query("counts", f -> inventory.searchCounts(VIEWER, entityId, f.text(), null, f.page(), f.size())),
                new Query("movements", f -> inventory.searchMovements(VIEWER, entityId, f.text(), f.page(), f.size())),
                new Query("lots", f -> inventory.searchLots(VIEWER, entityId, f.text(), f.page(), f.size())),
                new Query("serials", f -> inventory.searchSerials(VIEWER, entityId, f.text(), f.page(), f.size())));
        List<Filters> invalid = List.of(new Filters(null, 0, 1), new Filters("X".repeat(101), 0, 1),
                new Filters("", -1, 1), new Filters("", 1001, 1), new Filters("", 0, 0), new Filters("", 0, 101));
        int auditBefore = platform.audit(ADMIN).size();
        for (var query : queries) {
            for (var filters : invalid) {
                assertThrows(IllegalArgumentException.class, () -> query.read().apply(filters), query.name() + " " + filters);
            }
            for (var filters : List.of(new Filters("", 0, 1), new Filters("X".repeat(100), 1000, 100))) {
                var result = query.read().apply(filters);
                assertTrue(result.entries().isEmpty(), query.name());
                assertFalse(result.hasNext(), query.name());
            }
        }
        assertThrows(IllegalArgumentException.class, () -> inventory.searchReceipts(VIEWER, entityId, "", "UNKNOWN", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> inventory.searchReservations(VIEWER, entityId, "", "UNKNOWN", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> inventory.searchTransfers(VIEWER, entityId, "", "UNKNOWN", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> inventory.searchCounts(VIEWER, entityId, "", "UNKNOWN", 0, 1));
        assertTrue(inventory.searchReceipts(VIEWER, entityId, "", " draft ", 0, 1).entries().isEmpty());
        assertTrue(inventory.searchReservations(VIEWER, entityId, "", "active", 0, 1).entries().isEmpty());
        assertTrue(inventory.searchTransfers(VIEWER, entityId, "", " ", 0, 1).entries().isEmpty());
        assertTrue(inventory.searchCounts(VIEWER, entityId, "", " draft ", 0, 1).entries().isEmpty());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        int deniedAuditBefore = platform.audit(ADMIN).size();
        for (var query : queries) {
            assertThrows(SecurityException.class, () -> query.read().apply(new Filters("", 0, 1)), query.name());
        }
        assertThrows(SecurityException.class, () -> inventory.warehouses(VIEWER, entityId));
        assertThrows(SecurityException.class, () -> inventory.bins(VIEWER, entityId));
        assertThrows(SecurityException.class, () -> inventory.valuation(VIEWER, entityId, null));
        assertEquals(deniedAuditBefore, platform.audit(ADMIN).size());
        platform.setViewerEntityAccess(ADMIN, entityId, true);
        for (var query : queries) assertTrue(query.read().apply(new Filters("", 0, 1)).entries().isEmpty(), query.name());
    }

    /** INV-READ-05: document IDs cannot cross entity boundaries and denied reads leave persisted snapshots unchanged. */
    @Test
    void inventoryDocumentReadsRequireOwningEntityAndMembership() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "READ-RECEIPT", bin, DATE,
                "Read boundary fixture", List.of(item(bulkSku, "2", "EA", "4", null, null, List.of())));
        long event = inventory.postReceipt(ADMIN, entityId, receipt);
        long reservation = inventory.reserve(ADMIN, entityId, "READ-RESERVE", bulkSku, BigDecimal.ONE, "EA", DATE, null, null);
        long transfer = inventory.createTransfer(ADMIN, entityId, "READ-TRANSFER", bin, secondBin, DATE,
                "Read boundary transfer", List.of(item(bulkSku, "1", "EA", "0", null, null, List.of())));
        long count = inventory.createCount(ADMIN, entityId, "READ-COUNT", bin, DATE);
        var originalReceipt = inventory.receipt(VIEWER, entityId, receipt);
        var originalReservation = inventory.reservation(VIEWER, entityId, reservation);
        var originalTransfer = inventory.transfer(VIEWER, entityId, transfer);
        var originalCount = inventory.count(VIEWER, entityId, count);
        var originalMovement = inventory.movement(VIEWER, entityId, event);
        assertThrows(IllegalArgumentException.class, () -> inventory.receipt(VIEWER, 1, receipt));
        assertThrows(IllegalArgumentException.class, () -> inventory.reservation(VIEWER, 1, reservation));
        assertThrows(IllegalArgumentException.class, () -> inventory.transfer(VIEWER, 1, transfer));
        assertThrows(IllegalArgumentException.class, () -> inventory.count(VIEWER, 1, count));
        assertThrows(IllegalArgumentException.class, () -> inventory.movement(VIEWER, 1, event));
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        assertThrows(SecurityException.class, () -> inventory.receipt(VIEWER, entityId, receipt));
        assertThrows(SecurityException.class, () -> inventory.reservation(VIEWER, entityId, reservation));
        assertThrows(SecurityException.class, () -> inventory.transfer(VIEWER, entityId, transfer));
        assertThrows(SecurityException.class, () -> inventory.count(VIEWER, entityId, count));
        assertThrows(SecurityException.class, () -> inventory.movement(VIEWER, entityId, event));
        assertEquals(originalReceipt, inventory.receipt(ADMIN, entityId, receipt));
        assertEquals(originalReservation, inventory.reservation(ADMIN, entityId, reservation));
        assertEquals(originalTransfer, inventory.transfer(ADMIN, entityId, transfer));
        assertEquals(originalCount, inventory.count(ADMIN, entityId, count));
        assertEquals(originalMovement, inventory.movement(ADMIN, entityId, event));
        assertEquals(new BigDecimal("8.00"), inventory.valuation(ADMIN, entityId, warehouse).totalValue());
    }

    /** INV-VALID-03: warehouse links are entity-owned/active, codes are scoped, and unchanged activation is a no-op. */
    @Test
    void warehouseLocationAndActivationBoundariesPreserveStorageAndAudit() {
        platform.createLocation(ADMIN, entityId, "LINK-A", "Other dock");
        platform.createLocation(ADMIN, entityId, "LINK-B", "Receiving dock");
        long location = platform.locations(ADMIN, entityId).stream().filter(l -> l.code().equals("LINK-B")).findFirst().orElseThrow().id();
        platform.createLocation(ADMIN, 1, "FOREIGN-" + suffix, "Other entity dock");
        long foreign = platform.locations(ADMIN, 1).stream().filter(l -> l.code().equals("FOREIGN-" + suffix)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> inventory.createWarehouse(ADMIN, entityId, "LINKED-WH", "Linked warehouse", foreign));
        platform.setLocationActive(ADMIN, entityId, location, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.createWarehouse(ADMIN, entityId, "LINKED-WH", "Linked warehouse", location));
        platform.setLocationActive(ADMIN, entityId, location, true);
        long linked = inventory.createWarehouse(ADMIN, entityId, "LINKED-WH", "Linked warehouse", location);
        assertEquals(Long.valueOf(location), inventory.warehouses(VIEWER, entityId).stream().filter(w -> w.id() == linked).findFirst().orElseThrow().platformLocationId());
        long linkedBin = inventory.createBin(ADMIN, entityId, linked, "LINKED-BIN", "Linked bin");
        int auditBefore = platform.audit(ADMIN).size();
        inventory.setWarehouseActive(ADMIN, entityId, linked, true);
        inventory.setBinActive(ADMIN, entityId, linkedBin, true);
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> inventory.createWarehouse(ADMIN, entityId, "LINKED-WH", "Duplicate", null));
        assertThrows(IllegalArgumentException.class, () -> inventory.createBin(ADMIN, entityId, linked, "LINKED-BIN", "Duplicate"));
        assertThrows(SecurityException.class, () -> inventory.createWarehouse(null, entityId, "DENIED", "Denied", null));
        assertThrows(IllegalArgumentException.class, () -> inventory.createWarehouse(ADMIN, entityId, null, "Missing code", null));
        for (String name : java.util.Arrays.asList(null, " ", "W".repeat(121))) {
            assertThrows(IllegalArgumentException.class, () -> inventory.createWarehouse(ADMIN, entityId, "INVALID-WH", name, null));
        }
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        inventory.setWarehouseActive(ADMIN, entityId, linked, false);
        inventory.setBinActive(ADMIN, entityId, linkedBin, false);
        auditBefore = platform.audit(ADMIN).size();
        inventory.setWarehouseActive(ADMIN, entityId, linked, false);
        inventory.setBinActive(ADMIN, entityId, linkedBin, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.createBin(ADMIN, entityId, linked, "NEW-BIN", "Inactive warehouse"));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(2, inventory.warehouses(VIEWER, entityId).size());
        assertEquals(3, inventory.bins(VIEWER, entityId).size());
    }

    /** INV-VALID-04: malformed adjustments/counts/reorder input cannot change valued stock or count snapshots. */
    @Test
    void countAdjustmentAndReorderBoundsPreserveExistingValuation() {
        receive(bulkSku, "CONTROL-STOCK", "3", "4", null, null, List.of());
        long count = inventory.createCount(ADMIN, entityId, "CONTROL-COUNT", bin, DATE);
        var originalCount = inventory.count(VIEWER, entityId, count);
        var originalStock = inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10);
        int auditBefore = platform.audit(ADMIN).size();
        for (BigDecimal quantity : java.util.Arrays.asList(null, BigDecimal.ZERO)) {
            assertThrows(IllegalArgumentException.class, () -> inventory.adjust(ADMIN, entityId, "CONTROL-ADJ", bin,
                    bulkSku, quantity, "EA", null, DATE, null, null, null, "Invalid adjustment"));
        }
        for (BigDecimal quantity : java.util.Arrays.asList(null, new BigDecimal("-1"), new BigDecimal("0.0000001"))) {
            assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", quantity));
        }
        for (String batch : java.util.Arrays.asList(null, " ", "MISSING")) {
            assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count, bulkSku, batch, BigDecimal.ZERO));
        }
        assertThrows(IllegalArgumentException.class, () -> inventory.createCount(ADMIN, entityId, "NULL-DATE", bin, null));
        assertThrows(IllegalArgumentException.class, () -> inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, new BigDecimal("0.0000001")));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(originalCount, inventory.count(VIEWER, entityId, count));
        assertEquals(originalStock, inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10));
        inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, BigDecimal.TEN);
        assertEquals(new BigDecimal("10.000000"), inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().getFirst().reorderPoint());
        inventory.setReorderPoint(ADMIN, entityId, bin, bulkSku, null);
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().getFirst().reorderPoint() == null);
        long addition = inventory.adjust(ADMIN, entityId, "CONTROL-ADD", bin, bulkSku, BigDecimal.ONE,
                "EA", new BigDecimal("4"), DATE, " ", null, null, "Found bulk stock");
        assertEquals(new BigDecimal("4.00"), inventory.movement(VIEWER, entityId, addition).lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("16.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-STATE-01: closed receipt/count documents reject edits or cancellation without changing physical evidence. */
    @Test
    void closedReceiptAndCountOperationsPreserveStateAndPhysicalEvidence() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "STATE-RECEIPT", bin, DATE, "State fixture",
                List.of(new StockItemRequest(bulkSku, BigDecimal.ONE, "EA", new BigDecimal("4"), null, null, null, null)));
        var draft = inventory.receipt(VIEWER, entityId, receipt);
        for (String reason : java.util.Arrays.asList(null, " ", "R".repeat(241))) {
            assertThrows(IllegalArgumentException.class, () -> inventory.cancelReceipt(ADMIN, entityId, receipt, reason));
        }
        assertEquals(draft, inventory.receipt(VIEWER, entityId, receipt));
        long event = inventory.postReceipt(ADMIN, entityId, receipt);
        long count = inventory.createCount(ADMIN, entityId, "STATE-COUNT", bin, DATE);
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", BigDecimal.ONE);
        long countEvent = inventory.postCount(ADMIN, entityId, count);
        long cancelled = inventory.createCount(ADMIN, entityId, "STATE-CANCELLED", bin, DATE);
        inventory.cancelCount(ADMIN, entityId, cancelled, "Not required");
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.cancelReceipt(ADMIN, entityId, receipt, "Too late"));
        assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> inventory.cancelCount(ADMIN, entityId, count, "Too late"));
        assertThrows(IllegalArgumentException.class, () -> inventory.recordCount(ADMIN, entityId, cancelled, bulkSku, "@BULK", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> inventory.postCount(ADMIN, entityId, cancelled));
        assertThrows(IllegalArgumentException.class, () -> inventory.cancelCount(ADMIN, entityId, cancelled, "Already cancelled"));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(countEvent, inventory.postCount(ADMIN, entityId, count));
        assertEquals("POSTED", inventory.count(VIEWER, entityId, count).status());
        assertEquals("CANCELLED", inventory.count(VIEWER, entityId, cancelled).status());
        assertEquals(new BigDecimal("4.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-REF-01: accepted maximum-length reservation references remain consumable and serial-traceable. */
    @Test
    void maximumReservationReferenceCanBeFulfilledWithoutBroadeningCallerLimits() {
        receive(serialSku, "REF-RSV-STOCK", "1", "11", null, null, List.of("REF-RESERVED"));
        String ref = "R".repeat(20);
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, ref + "R",
                serialSku, BigDecimal.ONE, "EA", DATE, null, "REF-RESERVED"));
        assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId, ref + "R",
                bin, DATE, "Too long", List.of(item(bulkSku, "1", "EA", "4", null, null, List.of()))));
        assertThrows(IllegalArgumentException.class, () -> inventory.createTransfer(ADMIN, entityId, ref + "R",
                bin, secondBin, DATE, "Too long", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("REF-RESERVED")))));
        assertThrows(IllegalArgumentException.class, () -> inventory.createCount(ADMIN, entityId, ref + "R", bin, DATE));
        assertTrue(inventory.searchReservations(VIEWER, entityId, "", null, 0, 10).entries().isEmpty());
        long reservation = inventory.reserve(ADMIN, entityId, ref, serialSku, BigDecimal.ONE, "EA", DATE, null, "REF-RESERVED");
        long event = inventory.fulfillReservation(ADMIN, entityId, reservation);
        assertEquals("RSV-" + ref, inventory.movement(VIEWER, entityId, event).reference());
        assertEquals(new BigDecimal("11.00"), inventory.movement(VIEWER, entityId, event).lines().getFirst().extendedCost());
        assertEquals("FULFILLED", inventory.reservation(VIEWER, entityId, reservation).status());
        var serial = inventory.searchSerials(VIEWER, entityId, "REF-RESERVED", 0, 10).entries().getFirst();
        assertEquals("ISSUED", serial.status());
        assertEquals("RSV-" + ref, serial.reference());
        assertEquals(event, inventory.fulfillReservation(ADMIN, entityId, reservation));
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, "", 0, 10).entries().size());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-REF-01: transfer suffixes fit generated event references for a normalized 20-character document key. */
    @Test
    void maximumTransferReferenceCanDispatchReceiveAndRetry() {
        receive(serialSku, "REF-XFR-STOCK", "1", "11", null, null, List.of("REF-MOVING"));
        String ref = "T".repeat(20);
        long transfer = inventory.createTransfer(ADMIN, entityId, " " + ref.toLowerCase(java.util.Locale.ROOT) + " ",
                bin, secondBin, DATE, "Maximum transfer", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("REF-MOVING"))));
        long out = inventory.dispatchTransfer(ADMIN, entityId, transfer);
        assertEquals(ref + "-OUT", inventory.movement(VIEWER, entityId, out).reference());
        long in = inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertEquals(ref + "-IN", inventory.movement(VIEWER, entityId, in).reference());
        assertEquals(out, inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(in, inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals("RECEIVED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        var serial = inventory.searchSerials(VIEWER, entityId, "REF-MOVING", 0, 10).entries().getFirst();
        assertEquals("AVAILABLE", serial.status());
        assertEquals(ref, serial.reference());
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, ref, 0, 10).entries().size());
    }

    /** INV-REF-01: dispatched maximum-reference goods can be reversed with their captured cost and serial identity. */
    @Test
    void maximumTransferReferenceCanReverseDispatchAndRetry() {
        receive(serialSku, "REF-REV-STOCK", "1", "11", null, null, List.of("REF-REVERSING"));
        String ref = "V".repeat(20);
        long transfer = inventory.createTransfer(ADMIN, entityId, ref, bin, secondBin, DATE,
                "Maximum reversal", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("REF-REVERSING"))));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        long reversal = inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE.plusDays(1), "Goods returned");
        var movement = inventory.movement(VIEWER, entityId, reversal);
        assertEquals(ref + "-REV", movement.reference());
        assertEquals(new BigDecimal("1.000000"), movement.lines().getFirst().quantity());
        assertEquals(new BigDecimal("11.00"), movement.lines().getFirst().extendedCost());
        assertEquals(reversal, inventory.reverseDispatchedTransfer(ADMIN, entityId, transfer, DATE.plusDays(1), "Goods returned"));
        assertEquals("CANCELLED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "REF-REVERSING", 0, 10).entries().getFirst().status());
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, ref, 0, 10).entries().size());
    }

    /** INV-REF-01: the cycle-count variance suffix cannot make an accepted count reference unpostable. */
    @Test
    void maximumCountReferenceCanPostVarianceAndRetry() {
        receive(bulkSku, "REF-COUNT-STOCK", "3", "4", null, null, List.of());
        String ref = "C".repeat(20);
        long count = inventory.createCount(ADMIN, entityId, ref, bin, DATE);
        inventory.recordCount(ADMIN, entityId, count, bulkSku, "@BULK", new BigDecimal("2"));
        long event = inventory.postCount(ADMIN, entityId, count);
        assertEquals(ref + "-VAR", inventory.movement(VIEWER, entityId, event).reference());
        assertEquals(new BigDecimal("4.00"), inventory.movement(VIEWER, entityId, event).lines().getFirst().extendedCost());
        assertEquals(event, inventory.postCount(ADMIN, entityId, count));
        assertEquals("POSTED", inventory.count(VIEWER, entityId, count).status());
        assertEquals(new BigDecimal("8.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, ref, 0, 10).entries().size());
    }

    /** INV-ELIG-01: draft-time eligibility cannot authorize later posting into inactive storage or SKUs. */
    @Test
    void receiptPostingRechecksStorageAndSkuBeforeAnyPhysicalEffect() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "ELIG-RECEIPT", bin, DATE,
                "Eligibility receipt", List.of(item(serialSku, "1", "EA", "11", null, null, List.of("ELIG-SERIAL")),
                        item(bulkSku, "2", "EA", "4", null, null, List.of())));
        var original = inventory.receipt(VIEWER, entityId, receipt);
        inventory.setBinActive(ADMIN, entityId, bin, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(original, inventory.receipt(VIEWER, entityId, receipt));
        inventory.setBinActive(ADMIN, entityId, bin, true);
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, true);
        catalog.changeLifecycle(ADMIN, entityId, bulkSku, CatalogLifecycle.INACTIVE);
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(original, inventory.receipt(VIEWER, entityId, receipt));
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchSerials(VIEWER, entityId, "ELIG-SERIAL", 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entityId));
        catalog.changeLifecycle(ADMIN, entityId, bulkSku, CatalogLifecycle.ACTIVE);
        long event = inventory.postReceipt(ADMIN, entityId, receipt);
        assertEquals(new BigDecimal("19.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        catalog.changeLifecycle(ADMIN, entityId, bulkSku, CatalogLifecycle.DISCONTINUED);
        inventory.setBinActive(ADMIN, entityId, bin, false);
        auditBefore = platform.audit(ADMIN).size();
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(2, inventory.movement(VIEWER, entityId, event).lines().size());
    }

    /** INV-ELIG-01: permanently retired stock requires cancelling the unposted draft, never fresh receipt effects. */
    @Test
    void discontinuedSkuCannotBePostedFromEarlierReceiptDraft() {
        long receipt = inventory.createReceipt(ADMIN, entityId, "ELIG-RETIRED", bin, DATE,
                "Retired receipt", List.of(item(bulkSku, "2", "EA", "4", null, null, List.of())));
        catalog.changeLifecycle(ADMIN, entityId, bulkSku, CatalogLifecycle.DISCONTINUED);
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals("DRAFT", inventory.receipt(VIEWER, entityId, receipt).status());
        inventory.cancelReceipt(ADMIN, entityId, receipt, "Supplier item retired; procure replacement");
        assertEquals("CANCELLED", inventory.receipt(VIEWER, entityId, receipt).status());
        assertTrue(inventory.searchMovements(VIEWER, entityId, "ELIG-RETIRED", 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("0.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
    }

    /** INV-ELIG-02: destination eligibility changes must not dispatch goods or clear their transit prematurely. */
    @Test
    void transferRechecksDestinationAndRetainsHistoricalRetriesAfterRetirement() {
        receive(serialSku, "ELIG-TRANSFER-STOCK", "1", "11", null, null, List.of("ELIG-MOVING"));
        long destinationWarehouse = inventory.createWarehouse(ADMIN, entityId, "ELIG-DEST", "Destination", null);
        long destination = inventory.createBin(ADMIN, entityId, destinationWarehouse, "DEST", "Destination bin");
        long transfer = inventory.createTransfer(ADMIN, entityId, "ELIG-TRANSFER", bin, destination, DATE,
                "Eligibility transfer", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("ELIG-MOVING"))));
        inventory.setBinActive(ADMIN, entityId, destination, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals("DRAFT", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "ELIG-MOVING", 0, 10).entries().getFirst().status());
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, null).totalValue());
        inventory.setBinActive(ADMIN, entityId, destination, true);
        inventory.setWarehouseActive(ADMIN, entityId, destinationWarehouse, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals("DRAFT", inventory.transfer(VIEWER, entityId, transfer).status());
        inventory.setWarehouseActive(ADMIN, entityId, destinationWarehouse, true);
        long out = inventory.dispatchTransfer(ADMIN, entityId, transfer);
        inventory.setBinActive(ADMIN, entityId, destination, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        inventory.setBinActive(ADMIN, entityId, destination, true);
        inventory.setWarehouseActive(ADMIN, entityId, destinationWarehouse, false);
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals("DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        assertEquals("IN_TRANSIT", inventory.searchSerials(VIEWER, entityId, "ELIG-MOVING", 0, 10).entries().getFirst().status());
        var transit = inventory.searchStock(VIEWER, entityId, "", destinationWarehouse, destination, 0, 10).entries().getFirst();
        assertEquals(new BigDecimal("1.000000"), transit.inTransit());
        assertEquals(BigDecimal.ZERO.setScale(6), transit.onHand());
        assertEquals(out, inventory.dispatchTransfer(ADMIN, entityId, transfer));
        inventory.setWarehouseActive(ADMIN, entityId, destinationWarehouse, true);
        inventory.setWarehouseActive(ADMIN, entityId, warehouse, false);
        catalog.changeLifecycle(ADMIN, entityId, serialSku, CatalogLifecycle.DISCONTINUED);
        long in = inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, destinationWarehouse).totalValue());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, entityId, "ELIG-MOVING", 0, 10).entries().getFirst().status());
        inventory.setBinActive(ADMIN, entityId, destination, false);
        assertEquals(in, inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(out, inventory.dispatchTransfer(ADMIN, entityId, transfer));
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, "ELIG-TRANSFER-", 0, 10).entries().stream()
                .filter(m -> m.sourceType().startsWith("TRANSFER")).count());
    }

    /** INV-ELIG-03: destination deactivation and receipt serialize; either valid winner is recoverable. */
    @Test
    void transferReceiptAndDestinationDeactivationSerializeWithoutLosingStock() throws Exception {
        receive(serialSku, "ELIG-RACE-STOCK", "1", "11", null, null, List.of("ELIG-RACE-SERIAL"));
        long transfer = inventory.createTransfer(ADMIN, entityId, "ELIG-RACE-XFR", bin, secondBin, DATE,
                "Eligibility race", List.of(item(serialSku, "1", "EA", "0", null, null, List.of("ELIG-RACE-SERIAL"))));
        inventory.dispatchTransfer(ADMIN, entityId, transfer);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        boolean received;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var receipt = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    inventory.receiveTransfer(ADMIN, entityId, transfer);
                    return true;
                } catch (IllegalArgumentException ex) {
                    assertTrue(ex.getMessage().contains("inactive"));
                    return false;
                }
            });
            var deactivate = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                inventory.setBinActive(ADMIN, entityId, secondBin, false);
                return true;
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            received = receipt.get(10, TimeUnit.SECONDS);
            assertTrue(deactivate.get(10, TimeUnit.SECONDS));
        }
        assertEquals(received ? "RECEIVED" : "DISPATCHED", inventory.transfer(VIEWER, entityId, transfer).status());
        var balance = inventory.searchStock(VIEWER, entityId, "", warehouse, secondBin, 0, 10).entries().getFirst();
        assertEquals(new BigDecimal(received ? "1.000000" : "0.000000"), balance.onHand());
        assertEquals(0, new BigDecimal(received ? "0" : "1").compareTo(balance.inTransit()));
        assertEquals(received ? "AVAILABLE" : "IN_TRANSIT",
                inventory.searchSerials(VIEWER, entityId, "ELIG-RACE-SERIAL", 0, 10).entries().getFirst().status());
        inventory.setBinActive(ADMIN, entityId, secondBin, true);
        long event = inventory.receiveTransfer(ADMIN, entityId, transfer);
        assertEquals(event, inventory.receiveTransfer(ADMIN, entityId, transfer));
        assertEquals(new BigDecimal("11.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, inventory.searchMovements(VIEWER, entityId, "ELIG-RACE-XFR", 0, 10).entries().size());
    }

    /** INV-ALLOC-02: concurrent reservations cannot promise more than on-hand quantity. */
    @Test
    void concurrentReservationsRejectOversell() throws Exception {
        receive(bulkSku, "RESERVE-RCV", "10", "4", null, null, List.of());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tryReserve(ready, start, "RESERVE-A"));
            var second = executor.submit(() -> tryReserve(ready, start, "RESERVE-B"));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(1, (first.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        var balance = inventory.searchStock(VIEWER, entityId, "INV-BULK", warehouse, bin, 0, 10)
                .entries().getFirst();
        assertEquals(new BigDecimal("10.000000"), balance.onHand());
        assertEquals(new BigDecimal("6.000000"), balance.reserved());
        assertEquals(new BigDecimal("4.000000"), balance.available());
        assertEquals(1, inventory.searchReservations(VIEWER, entityId, "RESERVE-", "ACTIVE", 0, 10)
                .entries().size());
    }

    /** Runs one synchronized allocation attempt without suppressing unexpected failures. */
    private boolean tryReserve(CountDownLatch ready, CountDownLatch start, String reference) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            inventory.reserve(ADMIN, entityId, reference, bulkSku, new BigDecimal("6"), "EA", DATE, null, null);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** INV-IDEM-02: retries compare normalized quantities and the requested lot/serial identity. */
    @Test
    void issueRetryChecksSelectionsAndAggregatesRepeatedSkuLines() {
        receive(bulkSku, "RETRY-BULK", "10", "4", null, null, List.of());
        receive(lotSku, "RETRY-LOT-A", "5", "4", "LOT-A", DATE.plusDays(20), List.of());
        receive(lotSku, "RETRY-LOT-B", "5", "4", "LOT-B", DATE.plusDays(20), List.of());
        receive(serialSku, "RETRY-SERIAL", "2", "4", null, null, List.of("SER-A", "SER-B"));
        var split = List.of(item(bulkSku, "2", "EA", "0", null, null, List.of()),
                item(bulkSku, "3", "EA", "0", null, null, List.of()));
        var issued = inventory.issue(ADMIN, entityId, "SPLIT-ISS", bin, DATE, "Split", split);
        assertEquals(issued.id(), inventory.issue(ADMIN, entityId, "SPLIT-ISS", bin, DATE,
                "Split", split).id());
        assertEquals(issued.id(), inventory.issue(ADMIN, entityId, "SPLIT-ISS", bin, DATE,
                "Split", List.of(item(bulkSku, "5", "EA", "0", null, null, List.of()))).id());
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId,
                "SPLIT-ISS", bin, DATE.plusDays(1), "Split", split));
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId,
                "SPLIT-ISS", secondBin, DATE, "Split", split));
        var lotLines = List.of(item(lotSku, "2", "EA", "0", "LOT-A", null, List.of()));
        var lotIssue = inventory.issue(ADMIN, entityId, "LOT-ISS", bin, DATE, "Lot issue", lotLines);
        assertEquals(lotIssue.id(), inventory.issue(ADMIN, entityId, "LOT-ISS", bin, DATE,
                "Lot issue", lotLines).id());
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId,
                "LOT-ISS", bin, DATE, "Lot issue",
                List.of(item(lotSku, "2", "EA", "0", "LOT-B", null, List.of()))));
        var serialLines = List.of(item(serialSku, "1", "EA", "0", null, null, List.of("SER-A")));
        var serialIssue = inventory.issue(ADMIN, entityId, "SER-ISS", bin, DATE, "Serial issue", serialLines);
        assertEquals(serialIssue.id(), inventory.issue(ADMIN, entityId, "SER-ISS", bin, DATE,
                "Serial issue", serialLines).id());
        assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId,
                "SER-ISS", bin, DATE, "Serial issue",
                List.of(item(serialSku, "1", "EA", "0", null, null, List.of("SER-B")))));
        assertEquals(new BigDecimal("5.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "SER-ISS", 0, 10).entries().size());
    }

    /** INV-SERIAL-04: one new receipt cannot duplicate a normalized serial across separate lines. */
    @Test
    void receiptRejectsSerialRepeatedAcrossLinesBeforeCreatingDraft() {
        String serial = "LINE-SERIAL-" + suffix;
        assertThrows(IllegalArgumentException.class, () -> inventory.createReceipt(ADMIN, entityId,
                "SER-LINE-DUP", bin, DATE, "Mixed receipt with repeated serial",
                List.of(item(bulkSku, "2", "EA", "4", null, null, List.of()),
                        item(serialSku, "1", "EA", "11", null, null, List.of(serial)),
                        item(serialSku, "1", "EA", "17", null, null, List.of(" " + serial + " ")))));
        assertTrue(inventory.searchReceipts(VIEWER, entityId, "SER-LINE-DUP", "", 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_receipt_line WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entityId));
    }

    /** INV-SERIAL-04: old malformed drafts cannot introduce duplicate balances, layers or serial history. */
    @Test
    void postingLegacyDuplicateSerialDraftHasNoEffectsAndCanRecover() {
        String serial = "LEGACY-SERIAL-" + suffix;
        long receipt = inventory.createReceipt(ADMIN, entityId, "SER-LEGACY-DUP", bin, DATE,
                "Legacy serial receipt", List.of(item(serialSku, "1", "EA", "11", null, null, List.of(serial))));
        // Model a draft saved before document-wide validation, using only Inventory-owned tables.
        jdbc.update("INSERT INTO inventory_receipt_line (entity_id, receipt_id, line_number, sku_id, sku_code, "
                        + "product_name, unit_code, quantity, base_quantity, unit_cost, lot_code, expires_on, memo) "
                        + "SELECT entity_id, receipt_id, 2, sku_id, sku_code, product_name, unit_code, quantity, "
                        + "base_quantity, unit_cost, lot_code, expires_on, memo FROM inventory_receipt_line "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1", entityId, receipt);
        jdbc.update("INSERT INTO inventory_receipt_serial (entity_id, receipt_id, line_number, serial_code) "
                        + "VALUES (?, ?, 2, ?)", entityId, receipt, serial);
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals("DRAFT", inventory.receipt(VIEWER, entityId, receipt).status());
        assertTrue(inventory.searchStock(VIEWER, entityId, "", null, null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        inventory.cancelReceipt(ADMIN, entityId, receipt, "Recreate with corrected supplier serials");
        long corrected = inventory.createReceipt(ADMIN, entityId, "SER-CORRECTED", bin, DATE,
                "Corrected serial receipt", List.of(
                        item(serialSku, "1", "EA", "11", null, null, List.of(serial)),
                        item(serialSku, "1", "EA", "17", null, null, List.of(serial + "-B"))));
        long event = inventory.postReceipt(ADMIN, entityId, corrected);
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, corrected));
        assertEquals(new BigDecimal("28.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(2, inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().size());
        assertEquals(2, inventory.movement(VIEWER, entityId, event).lines().size());
    }

    /** INV-SERIAL-04: posting rejects normalized duplicates in persisted receipt lines without effects. */
    @Test
    void receiptPostingRejectsNormalizedLegacySerialDuplicateBeforeEffects() {
        String serial = "LEGACY-NORMALIZED-" + suffix;
        long receipt = inventory.createReceipt(ADMIN, entityId, "SER-NORM", bin, DATE,
                "Legacy normalized serial receipt", List.of(
                        item(serialSku, "1", "EA", "11", null, null, List.of(serial)),
                        item(serialSku, "1", "EA", "17", null, null, List.of(serial + "-B"))));
        jdbc.update("UPDATE inventory_receipt_serial SET serial_code = ? "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = ?",
                " " + serial + " ", entityId, receipt, 2);
        var original = inventory.receipt(VIEWER, entityId, receipt);
        int auditBefore = platform.audit(ADMIN).size();
        var effectsBefore = receiptPostingEffects();

        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));

        assertEquals(original, inventory.receipt(VIEWER, entityId, receipt));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(effectsBefore, receiptPostingEffects());
    }

    /** INV-SERIAL-04: imported noncanonical values cannot bypass an existing serial identity. */
    @Test
    void receiptPostingRejectsImportedNoncanonicalSerialBeforeExistingSerialCheck() {
        String serial = "LEGACY-EXISTING-" + suffix;
        receive(serialSku, "SER-EXIST", "1", "11", null, null, List.of(serial));
        long receipt = inventory.createReceipt(ADMIN, entityId, "SER-IMPORT", bin, DATE,
                "Imported noncanonical serial receipt", List.of(
                        item(serialSku, "1", "EA", "17", null, null, List.of(serial + "-NEW"))));
        jdbc.update("UPDATE inventory_receipt_serial SET serial_code = ? "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = ?",
                " " + serial + " ", entityId, receipt, 1);
        var original = inventory.receipt(VIEWER, entityId, receipt);
        int auditBefore = platform.audit(ADMIN).size();
        var effectsBefore = receiptPostingEffects();

        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, receipt));

        assertEquals(original, inventory.receipt(VIEWER, entityId, receipt));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(effectsBefore, receiptPostingEffects());
    }

    /** INV-SERIAL-04: mixed receipts retain SKU-scoped serial identity and captured costs. */
    @Test
    void receiptSerialIdentityIsSkuScopedAndRepeatedSkuLinesRetainCost() {
        long otherSku = catalog.createProduct(ADMIN, entityId, "SER-OTHER-" + suffix,
                "Other serial product", familyCode, categoryCode, "EA", TrackingPolicy.SERIAL,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, otherSku, CatalogLifecycle.ACTIVE);
        String serial = "SKU-SCOPED-" + suffix;
        long receipt = inventory.createReceipt(ADMIN, entityId, "SER-IDENTITIES", bin, DATE,
                "Distinct serial identities", List.of(
                        item(serialSku, "1", "EA", "11", null, null, List.of(serial)),
                        item(serialSku, "1", "EA", "17", null, null, List.of(serial + "-B")),
                        item(otherSku, "1", "EA", "23", null, null, List.of(serial)),
                        item(bulkSku, "1", "EA", "4", null, null, List.of())));
        long event = inventory.postReceipt(ADMIN, entityId, receipt);
        var movement = inventory.movement(VIEWER, entityId, event);
        assertEquals(4, movement.lines().size());
        assertEquals(new BigDecimal("11.00"), movement.lines().get(0).extendedCost());
        assertEquals(new BigDecimal("17.00"), movement.lines().get(1).extendedCost());
        assertEquals(new BigDecimal("23.00"), movement.lines().get(2).extendedCost());
        assertEquals(new BigDecimal("4.00"), movement.lines().get(3).extendedCost());
        assertEquals(new BigDecimal("55.00"), inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(3, inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().size());
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, receipt));
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "SER-IDENTITIES", 0, 10).entries().size());
    }

    /** INV-SERIAL-03: competing receipt documents cannot introduce the same serial in two bins. */
    @Test
    void competingSerialReceiptsHaveOneWinnerWithoutLosingEffects() throws Exception {
        String serial = "SER-RACE-" + suffix;
        long first = inventory.createReceipt(ADMIN, entityId, "SER-RACE-A", bin, DATE,
                "First serial receipt", List.of(item(serialSku, "1", "EA", "11", null, null, List.of(serial))));
        long second = inventory.createReceipt(ADMIN, entityId, "SER-RACE-B", secondBin, DATE,
                "Second serial receipt", List.of(item(serialSku, "1", "EA", "17", null, null, List.of(serial))));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        boolean firstWon;
        boolean secondWon;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> tryPostSerialReceipt(ready, start, first));
            var b = executor.submit(() -> tryPostSerialReceipt(ready, start, second));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            firstWon = a.get(10, TimeUnit.SECONDS);
            secondWon = b.get(10, TimeUnit.SECONDS);
        }
        assertNotEquals(firstWon, secondWon);
        long winner = firstWon ? first : second;
        long loser = firstWon ? second : first;
        assertEquals("POSTED", inventory.receipt(VIEWER, entityId, winner).status());
        assertEquals("DRAFT", inventory.receipt(VIEWER, entityId, loser).status());
        var stocks = inventory.searchStock(VIEWER, entityId, "INV-SERIAL", warehouse, null, 0, 10).entries();
        assertEquals(1, stocks.size());
        assertEquals(firstWon ? bin : secondBin, stocks.getFirst().binId());
        assertEquals(new BigDecimal("1.000000"), stocks.getFirst().onHand());
        assertEquals(new BigDecimal(firstWon ? "11.00" : "17.00"),
                inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(1, inventory.searchSerials(VIEWER, entityId, serial, 0, 10).entries().size());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "SER-RACE-", 0, 10).entries().size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
        long event = inventory.postReceipt(ADMIN, entityId, winner);
        assertEquals(event, inventory.postReceipt(ADMIN, entityId, winner));
        assertThrows(IllegalArgumentException.class, () -> inventory.postReceipt(ADMIN, entityId, loser));
        inventory.cancelReceipt(ADMIN, entityId, loser, "Duplicate supplier serial; request correction");
        assertEquals("CANCELLED", inventory.receipt(VIEWER, entityId, loser).status());
        assertEquals(1, inventory.searchMovements(VIEWER, entityId, "SER-RACE-", 0, 10).entries().size());
    }

    /** Synchronizes competing postings and checks that rejection is the serial uniqueness rule. */
    private boolean tryPostSerialReceipt(CountDownLatch ready, CountDownLatch start, long receipt) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            inventory.postReceipt(ADMIN, entityId, receipt);
            return true;
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("Serial number already exists"));
            return false;
        }
    }

    /** INV-IDEM-01: simultaneous receipt retries return one event and one set of layers. */
    @Test
    void concurrentReceiptPostingReturnsOriginalMovement() throws Exception {
        long receipt = inventory.createReceipt(ADMIN, entityId, "RETRY-RCV", bin, DATE,
                "Retry receipt", List.of(item(bulkSku, "10", "EA", "40", null, null, List.of())));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return inventory.postReceipt(ADMIN, entityId, receipt);
            });
            var second = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return inventory.postReceipt(ADMIN, entityId, receipt);
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            long movement = first.get(10, TimeUnit.SECONDS);
            assertEquals(movement, second.get(10, TimeUnit.SECONDS).longValue());
            assertEquals(movement, inventory.postReceipt(ADMIN, entityId, receipt));
        }
        assertEquals(new BigDecimal("10.000000"), inventory.searchStock(VIEWER, entityId,
                "INV-BULK", warehouse, bin, 0, 10).entries().getFirst().onHand());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                Integer.class, entityId));
        assertEquals(new BigDecimal("400.00"), jdbc.queryForObject(
                "SELECT SUM(value_remaining) FROM inventory_fifo_layer WHERE entity_id = ?",
                BigDecimal.class, entityId));
        assertThrows(SecurityException.class, () -> inventory.postReceipt(VIEWER, entityId, receipt));
    }

    private boolean tryTransferDispatch(CountDownLatch ready, CountDownLatch start, long transfer,
                                        String expectedSkuCode) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            inventory.dispatchTransfer(ADMIN, entityId, transfer);
            return true;
        } catch (IllegalArgumentException ex) {
            assertEquals("Insufficient unreserved, unexpired stock for " + expectedSkuCode
                    + "; short by 1.000000 EA.", ex.getMessage());
            return false;
        }
    }

    private boolean tryCompetingIssue(CountDownLatch ready, CountDownLatch start, String reference,
                                     String expectedSkuCode) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            inventory.issue(ADMIN, entityId, reference, bin, DATE, "Competing source use",
                    List.of(item(bulkSku, "3", "EA", "0", null, null, List.of())));
            return true;
        } catch (IllegalArgumentException ex) {
            assertEquals("Insufficient unreserved, unexpired stock for " + expectedSkuCode
                    + "; short by 1.000000 EA.", ex.getMessage());
            return false;
        }
    }

    private boolean tryIssue(CountDownLatch ready, CountDownLatch start, String reference) throws Exception {
        ready.countDown();
        start.await();
        try {
            inventory.issue(ADMIN, entityId, reference, bin, DATE, "Concurrent issue",
                    List.of(item(bulkSku, "6", "EA", "0", null, null, List.of())));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private record ReceiptPostingEffects(int movements, int movementLines, int batches, int balances,
                                         int layers, int serialStates, int documentHistory) {}

    private ReceiptPostingEffects receiptPostingEffects() {
        return new ReceiptPostingEffects(
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement_line WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_batch WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_balance WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_fifo_layer WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_serial_state WHERE entity_id = ?",
                        Integer.class, entityId),
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_document_history WHERE entity_id = ?",
                        Integer.class, entityId));
    }

    private void receive(long sku, String reference, String quantity, String unitCost,
                         String lotCode, LocalDate expiresOn, List<String> serials) {
        long receipt = inventory.createReceipt(ADMIN, entityId, reference, bin, DATE, "Receipt " + reference,
                List.of(item(sku, quantity, "EA", unitCost, lotCode, expiresOn, serials)));
        inventory.postReceipt(ADMIN, entityId, receipt);
    }

    private static StockItemRequest item(long skuId, String quantity, String unit,
                                         String cost, String lot, LocalDate expiresOn, List<String> serials) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), unit,
                new BigDecimal(cost), lot, expiresOn, serials, "Test movement");
    }
}
