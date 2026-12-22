// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnResult;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

/** Independently verifies supplier-return behavior through public Inventory APIs only. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_supplier_return_qa;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventorySupplierReturnIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2035, 2, 1);
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration";

    @Autowired private InventoryService inventory;
    @Autowired private CatalogService catalog;
    @Autowired private PlatformService platform;

    private Fixture fixture;
    private long returnIdBase;

    @BeforeEach
    void setUp() {
        String suffix = Integer.toString(RUN.incrementAndGet());
        fixture = createFixture(inventory, catalog, platform, "MEMORY-" + suffix);
        returnIdBase = 800_000L + Long.parseLong(suffix) * 10;
    }

    /** A later same-SKU receipt cannot replace the original source layer or its carrying value. */
    @Test
    void returnUsesOriginalReceiptValueReplaysExactlyAndRemainsEntityScoped() {
        long originalReceipt = postedReceipt(inventory, fixture, "SRC-A-" + returnIdBase,
                fixture.bulkSkuId(), "4", "4", DATE, null, null, List.of());
        postedReceipt(inventory, fixture, "SRC-B-" + returnIdBase,
                fixture.bulkSkuId(), "4", "8", DATE.plusDays(1), null, null, List.of());

        InventorySupplierReturnResult returned = inventory.issueSupplierReturn(ADMIN, fixture.entityId(),
                returnIdBase, originalReceipt, 1, new BigDecimal("2"), List.of(), DATE.plusDays(2),
                "Return from original supplier receipt");

        assertEquals(originalReceipt, returned.inventoryReceiptId());
        assertEquals(1, returned.receiptLineNumber());
        assertEquals(new BigDecimal("2.000000"), returned.quantity());
        assertEquals(new BigDecimal("8.00"), returned.extendedCost());
        assertEquals(1, returned.allocations().size());
        var allocation = returned.allocations().getFirst();
        assertTrue(allocation.sourceLayerId() > 0);
        assertEquals(1, allocation.movementLineNumber());
        assertEquals(new BigDecimal("2.000000"), allocation.quantity());
        assertEquals(new BigDecimal("4.000000"), allocation.unitCost());
        assertEquals(new BigDecimal("8.00"), allocation.extendedCost());
        var movement = inventory.movement(VIEWER, fixture.entityId(), returned.movementId());
        assertEquals("SUPPLIER_RETURN", movement.sourceType());
        assertEquals(new BigDecimal("8.00"), movement.lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("40.00"),
                inventory.valuation(VIEWER, fixture.entityId(), fixture.warehouseId()).totalValue());
        assertEquals(returned, inventory.issueSupplierReturn(ADMIN, fixture.entityId(), returnIdBase,
                originalReceipt, 1, new BigDecimal("2.000000"), List.of(), DATE.plusDays(2),
                "Return from original supplier receipt"));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase, originalReceipt, 1, BigDecimal.ONE, List.of(),
                DATE.plusDays(2), "Return from original supplier receipt"));

        platform.createLegalEntity(ADMIN, "QAOTHER" + returnIdBase, "Other QA return entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals("QAOTHER" + returnIdBase)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> inventory.movement(ADMIN, otherEntity, returned.movementId()));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN, otherEntity,
                returnIdBase, originalReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2),
                "Foreign receipt must not be visible"));
    }

    /** Partial source-layer returns conserve cumulative cents, and serial returns select exact identities. */
    @Test
    void partialReturnsConserveCentsAndSerialReturnsUseTheSelectedOriginalSerial() {
        long fractionalReceipt = postedReceipt(inventory, fixture, "CENT-" + returnIdBase,
                fixture.bulkSkuId(), "3", "0.333333", DATE, null, null, List.of());
        var first = inventory.issueSupplierReturn(ADMIN, fixture.entityId(), returnIdBase,
                fractionalReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1), "First partial return");
        var second = inventory.issueSupplierReturn(ADMIN, fixture.entityId(), returnIdBase + 1,
                fractionalReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(2), "Second partial return");
        var third = inventory.issueSupplierReturn(ADMIN, fixture.entityId(), returnIdBase + 2,
                fractionalReceipt, 1, BigDecimal.ONE, List.of(), DATE.plusDays(3), "Final partial return");

        assertEquals(new BigDecimal("0.33"), first.extendedCost());
        assertEquals(new BigDecimal("0.34"), second.extendedCost());
        assertEquals(new BigDecimal("0.33"), third.extendedCost());
        assertEquals(new BigDecimal("1.00"), first.extendedCost().add(second.extendedCost())
                .add(third.extendedCost()));
        assertEquals(new BigDecimal("0.00"),
                inventory.valuation(VIEWER, fixture.entityId(), fixture.warehouseId()).totalValue());

        String firstSerial = "QA-SER-A-" + returnIdBase;
        String secondSerial = "QA-SER-B-" + returnIdBase;
        long serialReceipt = postedReceipt(inventory, fixture, "SER-" + returnIdBase,
                fixture.serialSkuId(), "2", "7", DATE, null, null, List.of(firstSerial, secondSerial));
        var returnedSerial = inventory.issueSupplierReturn(ADMIN, fixture.entityId(), returnIdBase + 3,
                serialReceipt, 1, BigDecimal.ONE, List.of(secondSerial), DATE.plusDays(1),
                "Return selected supplier serial");

        assertEquals(secondSerial, returnedSerial.allocations().getFirst().serialCode());
        assertEquals(new BigDecimal("7.00"), returnedSerial.extendedCost());
        assertEquals("ISSUED", inventory.searchSerials(VIEWER, fixture.entityId(), secondSerial, 0, 10)
                .entries().getFirst().status());
        assertEquals("AVAILABLE", inventory.searchSerials(VIEWER, fixture.entityId(), firstSerial, 0, 10)
                .entries().getFirst().status());
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase + 3, serialReceipt, 1, BigDecimal.ONE,
                List.of(firstSerial), DATE.plusDays(1), "Changed serial selection"));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase + 4, serialReceipt, 1, BigDecimal.ONE,
                List.of(secondSerial), DATE.plusDays(1), "Already returned serial"));
    }

    /** A return cannot claim quantity already consumed from its source layer. */
    @Test
    void consumedSourceLayerFailsClosedWithoutChangingStock() {
        long consumedReceipt = postedReceipt(inventory, fixture, "CON-" + returnIdBase,
                fixture.bulkSkuId(), "2", "4", DATE, null, null, List.of());
        inventory.issue(ADMIN, fixture.entityId(), "ISS-C-" + returnIdBase, fixture.sourceBinId(),
                DATE.plusDays(1), "Consume source receipt stock",
                List.of(item(fixture, fixture.bulkSkuId(), "1", "0", null, null, List.of(), "Consume one")));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase, consumedReceipt, 1, new BigDecimal("2"), List.of(),
                DATE.plusDays(2), "Exceeds remaining original layer"));
        assertEquals(new BigDecimal("1.000000"),
                onHand(inventory, fixture, fixture.bulkSkuId(), fixture.sourceBinId()));
        assertEquals(new BigDecimal("4.00"),
                inventory.valuation(VIEWER, fixture.entityId(), fixture.warehouseId()).totalValue());
    }

    /** A transferred child layer cannot be inferred as the original receipt source. */
    @Test
    void transferredSourceLayerFailsClosed() {
        String lot = "QA-TRANSFER-" + returnIdBase;
        LocalDate expiration = DATE.plusDays(400);
        long transferredReceipt = postedReceipt(inventory, fixture, "TRC-" + returnIdBase,
                fixture.lotSkuId(), "1", "5", DATE, lot, expiration, List.of());
        long transfer = inventory.createTransfer(ADMIN, fixture.entityId(), "TRF-" + returnIdBase,
                fixture.sourceBinId(), fixture.destinationBinId(), DATE.plusDays(1), "Transfer source layer",
                List.of(item(fixture, fixture.lotSkuId(), "1", "0", lot, expiration, List.of(), "Move lot")));
        inventory.dispatchTransfer(ADMIN, fixture.entityId(), transfer);
        inventory.receiveTransfer(ADMIN, fixture.entityId(), transfer);
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase + 1, transferredReceipt, 1, BigDecimal.ONE, List.of(),
                DATE.plusDays(2), "Transferred descendant is not the original layer"));
        assertEquals(BigDecimal.ZERO, onHand(inventory, fixture, fixture.lotSkuId(), fixture.sourceBinId()));
        assertEquals(new BigDecimal("1.000000"),
                onHand(inventory, fixture, fixture.lotSkuId(), fixture.destinationBinId()));
    }

    /** Stock from an unlinked adjustment layer cannot replace an exhausted receipt layer. */
    @Test
    void unlinkedLayerCannotSubstituteForOriginalReceiptLineage() {
        long unlinkedReceipt = postedReceipt(inventory, fixture, "LEG-" + returnIdBase,
                fixture.bulkSkuId(), "1", "5", DATE, null, null, List.of());
        inventory.adjust(ADMIN, fixture.entityId(), "ADJ-" + returnIdBase, fixture.sourceBinId(),
                fixture.bulkSkuId(), BigDecimal.ONE, fixture.unitCode(), new BigDecimal("9"),
                DATE.plusDays(1), null, null, List.of(), "Unlinked legacy-style stock");
        inventory.issue(ADMIN, fixture.entityId(), "ISS-L-" + returnIdBase, fixture.sourceBinId(),
                DATE.plusDays(2), "Consume original receipt layer first",
                List.of(item(fixture, fixture.bulkSkuId(), "1", "0", null, null, List.of(), "Consume source")));
        assertThrows(IllegalArgumentException.class, () -> inventory.issueSupplierReturn(ADMIN,
                fixture.entityId(), returnIdBase + 2, unlinkedReceipt, 1, BigDecimal.ONE, List.of(),
                DATE.plusDays(3), "Unlinked layer must not substitute for receipt lineage"));
        assertEquals(new BigDecimal("1.000000"),
                onHand(inventory, fixture, fixture.bulkSkuId(), fixture.sourceBinId()));
        assertEquals(new BigDecimal("9.00"),
                inventory.valuation(VIEWER, fixture.entityId(), fixture.warehouseId()).totalValue());
    }

    /** A supplier-return retry after a fresh context opens the same file database reads its saved evidence. */
    @Test
    void supplierReturnEvidenceSurvivesFileDatabaseRestart(@TempDir Path directory) {
        Path database = directory.resolve("supplier-return");
        Fixture persistedFixture;
        long receiptId;
        long supplierReturnId = 9_000_001L;
        InventorySupplierReturnResult saved;

        try (ConfigurableApplicationContext writer = openFileDatabase(database)) {
            InventoryService writerInventory = writer.getBean(InventoryService.class);
            persistedFixture = createFixture(writerInventory, writer.getBean(CatalogService.class),
                    writer.getBean(PlatformService.class), "FILE");
            receiptId = postedReceipt(writerInventory, persistedFixture, "FILE-SRC", persistedFixture.bulkSkuId(),
                    "2", "5", DATE, null, null, List.of());
            saved = writerInventory.issueSupplierReturn(ADMIN, persistedFixture.entityId(), supplierReturnId,
                    receiptId, 1, BigDecimal.ONE, List.of(), DATE.plusDays(1), "Persisted supplier return");
        }

        try (ConfigurableApplicationContext restarted = openFileDatabase(database)) {
            InventoryService restartedInventory = restarted.getBean(InventoryService.class);
            assertEquals(saved, restartedInventory.issueSupplierReturn(ADMIN, persistedFixture.entityId(),
                    supplierReturnId, receiptId, 1, new BigDecimal("1.000000"), List.of(),
                    DATE.plusDays(1), "Persisted supplier return"));
            assertEquals(saved.movementId(), restartedInventory.movement(VIEWER, persistedFixture.entityId(),
                    saved.movementId()).id());
            assertEquals(new BigDecimal("5.00"), restartedInventory.valuation(VIEWER,
                    persistedFixture.entityId(), persistedFixture.warehouseId()).totalValue());
        }
    }

    /** Cumulative source values keep one-EA and mixed-quantity supplier returns cent-conserving on file H2. */
    @Test
    void cumulativeSupplierReturnsConserveOriginalReceiptCentsInPersistentH2(@TempDir Path directory) {
        Path database = directory.resolve("supplier-return-cumulative-cents");
        Fixture persistedFixture;
        long oneAtATimeReceipt;
        BigDecimal oneAtATimeTotal = BigDecimal.ZERO.setScale(2);
        try (ConfigurableApplicationContext context = openFileDatabase(database)) {
            InventoryService fileInventory = context.getBean(InventoryService.class);
            persistedFixture = createFixture(fileInventory, context.getBean(CatalogService.class),
                    context.getBean(PlatformService.class), "CENT");
            oneAtATimeReceipt = postedReceipt(fileInventory, persistedFixture, "CENTS-ONE-AT-A-TIME",
                    persistedFixture.bulkSkuId(), "10", "10.001", DATE, null, null, List.of());
            for (int returnedUnits = 1; returnedUnits <= 4; returnedUnits++) {
                InventorySupplierReturnResult returned = fileInventory.issueSupplierReturn(ADMIN,
                        persistedFixture.entityId(), 9_100_000L + returnedUnits, oneAtATimeReceipt,
                        1, BigDecimal.ONE, List.of(), DATE.plusDays(returnedUnits), "One-EA supplier return");
                assertEquals(new BigDecimal("10.00"), returned.extendedCost());
                oneAtATimeTotal = oneAtATimeTotal.add(returned.extendedCost());
            }
        }

        long mixedReceipt;
        BigDecimal firstMixedAmount;
        try (ConfigurableApplicationContext context = openFileDatabase(database)) {
            InventoryService fileInventory = context.getBean(InventoryService.class);
            for (int returnedUnits = 5; returnedUnits <= 10; returnedUnits++) {
                InventorySupplierReturnResult returned = fileInventory.issueSupplierReturn(ADMIN,
                        persistedFixture.entityId(), 9_100_000L + returnedUnits, oneAtATimeReceipt,
                        1, BigDecimal.ONE, List.of(), DATE.plusDays(returnedUnits), "One-EA supplier return");
                BigDecimal expected = returnedUnits == 5 ? new BigDecimal("10.01") : new BigDecimal("10.00");
                assertEquals(expected, returned.extendedCost());
                oneAtATimeTotal = oneAtATimeTotal.add(returned.extendedCost());
            }
            assertEquals(new BigDecimal("100.01"), oneAtATimeTotal);

            mixedReceipt = postedReceipt(fileInventory, persistedFixture, "CENTS-MIXED",
                    persistedFixture.bulkSkuId(), "10", "10.001", DATE, null, null, List.of());
            InventorySupplierReturnResult first = fileInventory.issueSupplierReturn(ADMIN,
                    persistedFixture.entityId(), 9_200_001L, mixedReceipt, 1, new BigDecimal("3"), List.of(),
                    DATE.plusDays(1), "First mixed-quantity supplier return");
            assertEquals(new BigDecimal("30.00"), first.extendedCost());
            firstMixedAmount = first.extendedCost();
        }

        try (ConfigurableApplicationContext context = openFileDatabase(database)) {
            InventoryService fileInventory = context.getBean(InventoryService.class);
            InventorySupplierReturnResult second = fileInventory.issueSupplierReturn(ADMIN,
                    persistedFixture.entityId(), 9_200_002L, mixedReceipt, 1, new BigDecimal("2"), List.of(),
                    DATE.plusDays(2), "Second mixed-quantity supplier return");
            InventorySupplierReturnResult finalReturn = fileInventory.issueSupplierReturn(ADMIN,
                    persistedFixture.entityId(), 9_200_003L, mixedReceipt, 1, new BigDecimal("5"), List.of(),
                    DATE.plusDays(3), "Final mixed-quantity supplier return");

            assertEquals(new BigDecimal("20.01"), second.extendedCost());
            assertEquals(new BigDecimal("50.00"), finalReturn.extendedCost());
            assertEquals(new BigDecimal("100.01"), firstMixedAmount.add(second.extendedCost())
                    .add(finalReturn.extendedCost()));
            assertEquals(new BigDecimal("0.00"), fileInventory.valuation(VIEWER, persistedFixture.entityId(),
                    persistedFixture.warehouseId()).totalValue());
        }
    }

    private static ConfigurableApplicationContext openFileDatabase(Path database) {
        return new SpringApplicationBuilder(InventoryTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.flyway.locations=" + MIGRATIONS,
                        "spring.aop.proxy-target-class=false",
                        "spring.main.banner-mode=off")
                .run();
    }

    private static Fixture createFixture(InventoryService inventory, CatalogService catalog,
                                         PlatformService platform, String suffix) {
        String entityCode = "QASR-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "QA supplier-return entity " + suffix, "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, entityId, true);
        String unitCode = "QAU-" + suffix;
        String familyCode = "QAF-" + suffix;
        String categoryCode = "QAC-" + suffix;
        catalog.createUnit(ADMIN, entityId, unitCode, "QA Each " + suffix, "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, familyCode, "QA return family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "QA return category " + suffix, null);
        long bulkSku = createSku(catalog, entityId, "QAB-" + suffix, familyCode, categoryCode, unitCode,
                TrackingPolicy.BULK);
        long lotSku = createSku(catalog, entityId, "QAL-" + suffix, familyCode, categoryCode, unitCode,
                TrackingPolicy.LOT);
        long serialSku = createSku(catalog, entityId, "QAS-" + suffix, familyCode, categoryCode, unitCode,
                TrackingPolicy.SERIAL);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QAW-" + suffix,
                "QA return warehouse " + suffix, null);
        long sourceBin = inventory.createBin(ADMIN, entityId, warehouseId, "MAIN", "Main bin");
        long destinationBin = inventory.createBin(ADMIN, entityId, warehouseId, "MOVE", "Moved stock bin");
        return new Fixture(entityId, warehouseId, sourceBin, destinationBin, unitCode, bulkSku, lotSku, serialSku);
    }

    private static long createSku(CatalogService catalog, long entityId, String sku, String familyCode,
                                  String categoryCode, String unitCode, TrackingPolicy trackingPolicy) {
        long skuId = catalog.createProduct(ADMIN, entityId, sku, "QA return product " + sku,
                familyCode, categoryCode, unitCode, trackingPolicy, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static long postedReceipt(InventoryService inventory, Fixture fixture, String reference, long skuId,
                                      String quantity, String unitCost, LocalDate date, String lotCode,
                                      LocalDate expiresOn, List<String> serialNumbers) {
        long receiptId = inventory.createReceipt(ADMIN, fixture.entityId(), reference, fixture.sourceBinId(), date,
                "QA supplier-return receipt", List.of(item(fixture, skuId, quantity, unitCost, lotCode,
                        expiresOn, serialNumbers, "Supplier receipt line")));
        inventory.postReceipt(ADMIN, fixture.entityId(), receiptId);
        return receiptId;
    }

    private static StockItemRequest item(Fixture fixture, long skuId, String quantity, String unitCost,
                                         String lotCode, LocalDate expiresOn, List<String> serialNumbers,
                                         String memo) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), fixture.unitCode(), new BigDecimal(unitCost),
                lotCode, expiresOn, serialNumbers, memo);
    }

    private static BigDecimal onHand(InventoryService inventory, Fixture fixture, long skuId, long binId) {
        return inventory.searchStock(ADMIN, fixture.entityId(), "", null, binId, 0, 100).entries().stream()
                .filter(row -> row.skuId() == skuId)
                .map(InventoryBalance::onHand).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private record Fixture(long entityId, long warehouseId, long sourceBinId, long destinationBinId,
                           String unitCode, long bulkSkuId, long lotSkuId, long serialSkuId) {}
}
