// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ParcelLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Independent QA regression for quantity conservation across split fulfillment parcels. */
@SpringBootTest(classes = FulfillmentTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:fulfillment_qa_packing_boundary;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration"
})
class FulfillmentQaPackingBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private FulfillmentService fulfillment;

    /** Partial parcel allocations may sum to the pick, but the next smallest unit must be rejected. */
    @Test
    void splitParcelsCannotExceedPickedQuantityByOneMicroUnit() {
        String suffix = Integer.toString(RUN.incrementAndGet());
        long accountId = createApprovedAccount(suffix);
        String family = "QA-FAM-" + suffix;
        String category = "QA-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "QA packing family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "QA packing category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "QA-SKU-" + suffix, "QA packing item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long taxCategoryId = jdbc.queryForObject(
                "SELECT id FROM pricing_tax_category WHERE entity_id = 1 AND code = 'STANDARD'", Long.class);
        jdbc.update("INSERT INTO pricing_price_book (entity_id, code, name, channel, currency, "
                        + "markup_percent, status, created_by) "
                        + "VALUES (1, ?, ?, 'B2C', 'EUR', 0, 'ACTIVE', 'admin')",
                "QA-BOOK-" + suffix, "QA packing book " + suffix);
        long priceBookId = jdbc.queryForObject(
                "SELECT id FROM pricing_price_book WHERE entity_id = 1 AND code = ?",
                Long.class, "QA-BOOK-" + suffix);
        jdbc.update("INSERT INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, "
                        + "tax_category_id) VALUES (1, ?, ?, 100.00, ?)",
                priceBookId, skuId, taxCategoryId);

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "QA-WH-" + suffix,
                "QA packing warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "QA-BIN-" + suffix,
                "QA packing bin " + suffix);
        long receiptId = inventory.createReceipt(ADMIN, 1, "QA-REC-" + suffix, binId, DATE,
                "QA packing fixture", List.of(new StockItemRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("20.00"), null, null, List.of(), "QA packing stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);

        long orderId = sales.createOrder(ADMIN, 1, "QA-ORDER-" + suffix, accountId, priceBookId, DATE,
                "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "QA-RSV-" + suffix,
                BigDecimal.ONE, DATE, null, null);
        long waveId = fulfillment.createPickWave(ADMIN, 1, "QA-WAVE-" + suffix, orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        long shipmentId = fulfillment.createShipment(ADMIN, 1, "QA-SHIP-" + suffix, waveId,
                "QA receiving", "1 Example Street", "Bonn", "53111", "DE");
        long firstParcel = createParcel(shipmentId, "QA-P1-" + suffix);
        long secondParcel = createParcel(shipmentId, "QA-P2-" + suffix);
        long thirdParcel = createParcel(shipmentId, "QA-P3-" + suffix);

        fulfillment.addParcelLine(ADMIN, 1, shipmentId, firstParcel, 1, new BigDecimal("0.500000"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, secondParcel, 1, new BigDecimal("0.500000"));
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> fulfillment.addParcelLine(ADMIN, 1, shipmentId, thirdParcel, 1,
                        new BigDecimal("0.000001")));
        assertEquals("Packed quantity cannot exceed the fully picked reservation.", failure.getMessage());

        var persistedShipment = fulfillment.shipment(ADMIN, 1, shipmentId);
        BigDecimal packed = persistedShipment.parcels().stream()
                .flatMap(parcel -> parcel.lines().stream())
                .map(ParcelLine::quantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, packed.compareTo(BigDecimal.ONE));
        assertEquals(2, persistedShipment.parcels().stream().mapToInt(parcel -> parcel.lines().size()).sum());
        assertTrue(persistedShipment.parcels().stream()
                .filter(parcel -> parcel.id() == thirdParcel).findFirst().orElseThrow().lines().isEmpty());
    }

    private long createApprovedAccount(String suffix) {
        jdbc.update("INSERT INTO crm_account (entity_id, reference, name, account_type, customer_identifier, "
                        + "credit_status) VALUES (1, ?, ?, 'ORGANIZATION', ?, 'APPROVED')",
                "QA-CUST-" + suffix, "QA packing customer " + suffix, "QA-CUSTOMER-" + suffix);
        return jdbc.queryForObject("SELECT id FROM crm_account WHERE entity_id = 1 AND reference = ?",
                Long.class, "QA-CUST-" + suffix);
    }

    private long createParcel(long shipmentId, String reference) {
        return fulfillment.createParcel(ADMIN, 1, shipmentId, reference, "Carton", new BigDecimal("0.50"),
                new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
    }
}
