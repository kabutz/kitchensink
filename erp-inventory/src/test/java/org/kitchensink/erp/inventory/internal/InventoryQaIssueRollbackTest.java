// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks stock conservation when one line of a multi-item issue fails. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_qa_issue_rollback;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryQaIssueRollbackTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** A later unavailable line cannot leave earlier issue lines partially committed. */
    @Test
    void failedMultiSkuIssueLeavesBalancesLayersAndMovementsUnchanged() {
        platform.createLegalEntity(ADMIN, "QA-INV-ROLLBACK", "Inventory QA rollback", "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-INV-ROLLBACK"))
                .findFirst().orElseThrow().id();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, entityId) == 0) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String familyCode = "QARF";
        String categoryCode = "QARC";
        catalog.createFamily(ADMIN, entityId, familyCode, "QA rollback family");
        catalog.createCategory(ADMIN, entityId, categoryCode, "QA rollback category", null);
        long stockedSku = createSku(entityId, familyCode, categoryCode, "QA-ROLLBACK-STOCKED");
        long emptySku = createSku(entityId, familyCode, categoryCode, "QA-ROLLBACK-EMPTY");
        long warehouse = inventory.createWarehouse(ADMIN, entityId, "QARWH", "QA rollback warehouse", null);
        long bin = inventory.createBin(ADMIN, entityId, warehouse, "MAIN", "Main bin");
        long receipt = inventory.createReceipt(ADMIN, entityId, "QA-ROLLBACK-RECEIPT", bin, DATE,
                "Opening stock", List.of(item(stockedSku, "3", "2.00")));
        inventory.postReceipt(ADMIN, entityId, receipt);

        var before = inventory.searchStock(VIEWER, entityId, "QA-ROLLBACK-STOCKED", warehouse, bin, 0, 10)
                .entries().getFirst();
        BigDecimal valueBefore = inventory.valuation(VIEWER, entityId, warehouse).totalValue();
        int movementCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", Integer.class, entityId);
        int lineCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_movement_line WHERE entity_id = ?", Integer.class, entityId);

        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                () -> inventory.issue(ADMIN, entityId, "QA-ROLLBACK-ISSUE", bin, DATE.plusDays(1),
                        "First SKU has stock; second does not", List.of(
                                item(stockedSku, "2", "0"), item(emptySku, "1", "0"))));

        assertTrue(rejected.getMessage().contains("Insufficient unreserved, unexpired stock"));
        var after = inventory.searchStock(VIEWER, entityId, "QA-ROLLBACK-STOCKED", warehouse, bin, 0, 10)
                .entries().getFirst();
        assertEquals(new BigDecimal("3.000000"), after.onHand());
        assertEquals(before.onHand(), after.onHand());
        assertEquals(before.available(), after.available());
        assertEquals(valueBefore, inventory.valuation(VIEWER, entityId, warehouse).totalValue());
        assertEquals(movementCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?", Integer.class, entityId));
        assertEquals(lineCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_movement_line WHERE entity_id = ?", Integer.class, entityId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = ? AND reference = 'QA-ROLLBACK-ISSUE'", Integer.class, entityId));
        assertEquals(new BigDecimal("3.000000"), jdbc.queryForObject("SELECT SUM(quantity_remaining) "
                + "FROM inventory_fifo_layer WHERE entity_id = ? AND sku_id = ?", BigDecimal.class,
                entityId, stockedSku));
        assertEquals(new BigDecimal("6.00"), jdbc.queryForObject("SELECT SUM(value_remaining) "
                + "FROM inventory_fifo_layer WHERE entity_id = ? AND sku_id = ?", BigDecimal.class,
                entityId, stockedSku));
    }

    private long createSku(long entityId, String familyCode, String categoryCode, String skuCode) {
        long sku = catalog.createProduct(ADMIN, entityId, skuCode, skuCode + " product", familyCode,
                categoryCode, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }

    private static StockItemRequest item(long skuId, String quantity, String cost) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), "EA", new BigDecimal(cost),
                null, null, List.of(), "QA issue line");
    }
}