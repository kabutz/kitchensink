// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies Inventory's FIFO value aggregation against public Catalog category identities. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_category_valuation_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryCategoryValuationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 3);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    private long entityId;
    private long firstWarehouse;
    private long firstBin;
    private long secondWarehouse;
    private long secondBin;
    private long categoryASku;
    private long categoryBSku;
    private long categoryCSku;
    private String suffix;
    private int receiptSequence;

    /** Creates three category-owned SKUs and two warehouses for filtering tests. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        receiptSequence = 0;
        String entityCode = "VAL-CAT-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Category valuation test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        String family = "VCF" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "Valuation family " + suffix);
        String categoryA = "VCA" + suffix;
        String categoryB = "VCB" + suffix;
        String categoryC = "VCC" + suffix;
        catalog.createCategory(ADMIN, entityId, categoryA, "Category A", null);
        catalog.createCategory(ADMIN, entityId, categoryB, "Category B", null);
        catalog.createCategory(ADMIN, entityId, categoryC, "Category C", null);
        categoryASku = createSku(family, categoryA, "VSA");
        categoryBSku = createSku(family, categoryB, "VSB");
        categoryCSku = createSku(family, categoryC, "VSC");
        firstWarehouse = warehouse("VWH1");
        firstBin = inventory.createBin(ADMIN, entityId, firstWarehouse, "MAIN", "Main bin");
        secondWarehouse = warehouse("VWH2");
        secondBin = inventory.createBin(ADMIN, entityId, secondWarehouse, "MAIN", "Main bin");
    }

    /** IN-015: category values reconcile to the existing FIFO snapshot and respect warehouse scope. */
    @Test
    void categoryValuesReconcileAndSharesUseRoundedValueRatios() {
        receive(categoryASku, firstBin, "1", "1.00");
        receive(categoryBSku, firstBin, "1", "1.00");
        receive(categoryCSku, firstBin, "1", "1.00");
        receive(categoryASku, secondBin, "1", "2.00");

        InventoryValuation allValuation = inventory.valuation(ADMIN, entityId, null);
        List<InventoryCategoryValue> all = inventory.valuationByCategory(ADMIN, entityId, null);
        assertEquals(new BigDecimal("5.00"), allValuation.totalValue());
        assertEquals(allValuation.totalValue(), valueTotal(all));
        assertEquals(new BigDecimal("3.00"), category(all, "VCA" + suffix).value());
        assertEquals(new BigDecimal("1.00"), category(all, "VCB" + suffix).value());
        assertEquals(new BigDecimal("1.00"), category(all, "VCC" + suffix).value());
        assertEquals(new BigDecimal("0.6000"), category(all, "VCA" + suffix).valueShare());
        assertEquals(new BigDecimal("0.2000"), category(all, "VCB" + suffix).valueShare());
        assertEquals(new BigDecimal("0.2000"), category(all, "VCC" + suffix).valueShare());
        assertEquals(all, inventory.valuationByCategory(VIEWER, entityId, null));

        InventoryValuation warehouseValuation = inventory.valuation(ADMIN, entityId, firstWarehouse);
        List<InventoryCategoryValue> warehouseValues = inventory.valuationByCategory(
                ADMIN, entityId, firstWarehouse);
        assertEquals(new BigDecimal("3.00"), warehouseValuation.totalValue());
        assertEquals(warehouseValuation.totalValue(), valueTotal(warehouseValues));
        assertEquals(new BigDecimal("1.00"), category(warehouseValues, "VCA" + suffix).value());
        assertEquals(new BigDecimal("0.3333"), category(warehouseValues, "VCA" + suffix).valueShare());
        assertEquals(new BigDecimal("0.3333"), category(warehouseValues, "VCB" + suffix).valueShare());
        assertEquals(new BigDecimal("0.3333"), category(warehouseValues, "VCC" + suffix).valueShare());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.valuationByCategory(ADMIN, entityId, Long.MAX_VALUE));
    }

    /** IN-015: Catalog SKUs lacking a category are grouped under the explicit UNCATEGORIZED identity. */
    @Test
    void missingCatalogCategoryUsesUncategorizedGroupWithoutForeignTableWrites() {
        receive(categoryASku, firstBin, "1", "1.00");
        receive(categoryCSku, firstBin, "1", "1.00");
        CatalogService catalogWithoutCategory = catalogWithoutCategoryFor(categoryCSku);
        InventoryService service = new JdbcInventoryService(jdbc, platform, catalogWithoutCategory);

        List<InventoryCategoryValue> values = transaction(
                () -> service.valuationByCategory(ADMIN, entityId, firstWarehouse));

        assertEquals(new BigDecimal("2.00"), valueTotal(values));
        assertEquals(new BigDecimal("1.00"), category(values, "VCA" + suffix).value());
        assertEquals(new BigDecimal("1.00"), category(values, "UNCATEGORIZED").value());
        assertEquals("Uncategorized", category(values, "UNCATEGORIZED").categoryName());
        assertEquals(new BigDecimal("0.5000"), category(values, "UNCATEGORIZED").valueShare());
        assertTrue(values.stream().noneMatch(value -> value.categoryCode().equals("VCC" + suffix)));
    }

    /** IN-015: zero-valued stock is not reported as a zero-share category chart. */
    @Test
    void zeroFifoValueReturnsNoCategoryRows() {
        receive(categoryASku, firstBin, "1", "0.00");

        assertEquals(new BigDecimal("0.00"), inventory.valuation(ADMIN, entityId, null).totalValue());
        assertTrue(inventory.valuation(ADMIN, entityId, null).rows().size() > 0);
        assertTrue(inventory.valuationByCategory(ADMIN, entityId, null).isEmpty());
    }

    /** IN-015: entity filtering keeps equal category codes and source values isolated. */
    @Test
    void categoryValuesRemainEntityScoped() {
        receive(categoryASku, firstBin, "1", "1.00");
        String otherCode = "VAL-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other category valuation " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, otherEntityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        String family = "VOF" + suffix;
        String category = "VCA" + suffix;
        catalog.createFamily(ADMIN, otherEntityId, family, "Other valuation family");
        catalog.createCategory(ADMIN, otherEntityId, category, "Other Category A", null);
        long otherSku = catalog.createProduct(ADMIN, otherEntityId, "VOS" + suffix, "Other SKU",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, otherEntityId, otherSku, CatalogLifecycle.ACTIVE);
        long otherWarehouse = inventory.createWarehouse(ADMIN, otherEntityId, "VOWH" + suffix,
                "Other valuation warehouse", null);
        long otherBin = inventory.createBin(ADMIN, otherEntityId, otherWarehouse, "MAIN", "Main bin");
        receive(otherEntityId, otherSku, otherBin, "4", "2.00");

        assertEquals(new BigDecimal("1.00"), valueTotal(inventory.valuationByCategory(ADMIN, entityId, null)));
        List<InventoryCategoryValue> other = inventory.valuationByCategory(ADMIN, otherEntityId, null);
        assertEquals(new BigDecimal("8.00"), valueTotal(other));
        assertEquals("Other Category A", other.getFirst().categoryName());
        assertEquals(new BigDecimal("1.0000"), other.getFirst().valueShare());
        assertThrows(IllegalArgumentException.class,
                () -> inventory.valuationByCategory(ADMIN, entityId, otherWarehouse));
    }

    private long createSku(String family, String category, String skuCode) {
        long skuId = catalog.createProduct(ADMIN, entityId, skuCode + suffix, skuCode + " product",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private long warehouse(String code) {
        return inventory.createWarehouse(ADMIN, entityId, code + suffix, "Valuation warehouse", null);
    }

    private void receive(long skuId, long binId, String quantity, String unitCost) {
        receive(entityId, skuId, binId, quantity, unitCost);
    }

    private void receive(long ownerEntity, long skuId, long binId, String quantity, String unitCost) {
        int sequence = ++receiptSequence;
        long receipt = inventory.createReceipt(ADMIN, ownerEntity, "VC-RCV-" + suffix + "-" + sequence,
                binId, DATE, "Category valuation receipt", List.of(new StockItemRequest(skuId,
                        new BigDecimal(quantity), "EA", new BigDecimal(unitCost), null, null,
                        List.of(), "Category valuation stock")));
        inventory.postReceipt(ADMIN, ownerEntity, receipt);
    }

    private CatalogService catalogWithoutCategoryFor(long skuId) {
        return (CatalogService) Proxy.newProxyInstance(CatalogService.class.getClassLoader(),
                new Class<?>[]{CatalogService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sku") && args != null
                            && ((Long) args[2]) == skuId) {
                        CatalogSku original = catalog.sku((Actor) args[0], (Long) args[1], skuId);
                        return new CatalogSku(original.id(), original.entityId(), original.productId(),
                                original.sku(), original.variantKey(), original.name(), original.familyCode(),
                                null, original.unitCode(), original.trackingPolicy(), original.lifecycle(),
                                original.lengthMm(), original.widthMm(), original.heightMm(), original.weightGrams());
                    }
                    try {
                        return method.invoke(catalog, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });
    }

    private <T> T transaction(Supplier<T> operation) {
        return new TransactionTemplate(transactionManager).execute(status -> operation.get());
    }

    private static InventoryCategoryValue category(List<InventoryCategoryValue> values, String code) {
        return values.stream().filter(value -> value.categoryCode().equals(code)).findFirst().orElseThrow();
    }

    private static BigDecimal valueTotal(List<InventoryCategoryValue> values) {
        return values.stream().map(InventoryCategoryValue::value).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);
    }
}