// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.DeliveredEvidenceCompleteness;
import org.kitchensink.erp.fulfillment.api.ExceptionResolution;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.PickWaveStatus;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.fulfillment.api.ShipmentStatus;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

/** Exercises pick, pack, atomic ship, carrier recovery and quarantined return use cases. */
@SpringBootTest(classes = FulfillmentTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:fulfillment_service;DB_CLOSE_DELAY=0",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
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
@AutoConfigureMockMvc
@Import(FulfillmentServiceTest.FixedFulfillmentClockConfiguration.class)
@Transactional
@Rollback
class FulfillmentServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
    private static final Instant TRACE_TIME = Instant.parse("2100-06-15T12:00:00Z");
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private FulfillmentService fulfillment;
    @Autowired private PlatformService platform;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;

    private String suffix;
    private long accountId;
    private long skuId;
    private long priceBookId;
    private long binId;
    private long orderId;
    private long firstReservationId;
    private long secondReservationId;

    /** Seeds an approved customer, active SKU, priced order and physical stock using public APIs. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        jdbc.update("INSERT INTO crm_account (entity_id, reference, name, account_type, customer_identifier, "
                        + "credit_status) VALUES (1, ?, ?, 'ORGANIZATION', ?, 'APPROVED')",
                "FF-CUST-" + suffix, "Fulfillment customer " + suffix, "FF-CUSTOMER-" + suffix);
        accountId = jdbc.queryForObject("SELECT id FROM crm_account WHERE entity_id = 1 AND reference = ?",
                Long.class, "FF-CUST-" + suffix);
        String family = "FF-FAM-" + suffix;
        String category = "FF-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Fulfillment family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Fulfillment category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "FF-SKU-" + suffix, "Fulfillment pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long taxCategoryId = jdbc.queryForObject(
                "SELECT id FROM pricing_tax_category WHERE entity_id = 1 AND code = 'STANDARD'",
                Long.class);
        jdbc.update("INSERT INTO pricing_price_book (entity_id, code, name, channel, currency, "
                        + "markup_percent, status, created_by) "
                        + "VALUES (1, ?, ?, 'B2C', 'EUR', 0, 'ACTIVE', 'admin')",
                "FF-BOOK-" + suffix, "Fulfillment book " + suffix);
        priceBookId = jdbc.queryForObject(
                "SELECT id FROM pricing_price_book WHERE entity_id = 1 AND code = ?",
                Long.class, "FF-BOOK-" + suffix);
        jdbc.update("INSERT INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, "
                        + "tax_category_id) VALUES (1, ?, ?, 100.00, ?)",
                priceBookId, skuId, taxCategoryId);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "FF-WH-" + suffix,
                "Fulfillment warehouse " + suffix, null);
        binId = inventory.createBin(ADMIN, 1, warehouseId, "FF-BIN-" + suffix, "Forward pick " + suffix);
        long receiptId = inventory.createReceipt(ADMIN, 1, "FF-REC-" + suffix, binId, DATE,
                "Fulfillment test stock", List.of(new StockItemRequest(skuId, new BigDecimal("3"),
                        "EA", new BigDecimal("20.00"), null, null, List.of(), "Test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        orderId = sales.createOrder(ADMIN, 1, "FF-ORDER-" + suffix, accountId, priceBookId, DATE,
                "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        firstReservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "FF-RSV-A-" + suffix,
                BigDecimal.ONE, DATE, null, null);
        secondReservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "FF-RSV-B-" + suffix,
                BigDecimal.ONE, DATE, null, null);
    }

    /** Covers release, exact picking, packing, rate rounding, atomic issue, recovery, delivery and proof. */
    @Test
    void partialShipmentCarrierRetryFailureRecoveryAndDelivery() {
        String waveReference = "FF-WAVE-A-" + suffix;
        long waveId = fulfillment.createPickWave(ADMIN, 1, waveReference, orderId, List.of(firstReservationId));
        assertEquals(waveId, fulfillment.createPickWave(ADMIN, 1, waveReference, orderId,
                List.of(firstReservationId)));
        assertEquals(PickWaveStatus.DRAFT, fulfillment.pickWave(VIEWER, 1, waveId).status());
        assertTrue(fulfillment.searchPickWaves(VIEWER, 1, "FF-ORDER", PickWaveStatus.DRAFT, 0, 1).total() > 0);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.createPickWave(ADMIN, 1, "FF-WAVE-OTHER-" + suffix, orderId,
                        List.of(firstReservationId, firstReservationId)));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.pickWave(VIEWER, 99999, waveId));
        assertThrows(SecurityException.class,
                () -> fulfillment.releasePickWave(VIEWER, 1, waveId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        assertThrows(IllegalArgumentException.class, () -> fulfillment.recordPick(ADMIN, 1, waveId, 1,
                new BigDecimal("1.000001")));
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        assertEquals(PickWaveStatus.PICKED, fulfillment.pickWave(ADMIN, 1, waveId).status());

        long shipmentId = openPackedShipment(waveId, "FF-SHIP-A-" + suffix);
        assertEquals(1, fulfillment.shipment(VIEWER, 1, shipmentId).parcels().size());
        assertEquals("PACKED", fulfillment.packingSlip(VIEWER, 1, shipmentId).status());
        assertEquals(new BigDecimal("3.45"), fulfillment.shipment(VIEWER, 1, shipmentId).rates().get(0).amount());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.packingSlip(VIEWER, 1, shipmentId + 999));
        assertThrows(SecurityException.class, () -> fulfillment.confirmShipment(VIEWER, 1, shipmentId));

        InventoryBalance stockBeforeShipment = stockBalance();
        assertEquals(BigDecimal.ZERO.setScale(6), sales.order(VIEWER, 1, orderId).lines().getFirst().shippedQuantity());
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1 AND source_type = 'RESERVATION' AND source_reference = ?",
                Integer.class, Long.toString(sales.reservations(ADMIN, 1, orderId).stream()
                        .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow()
                        .inventoryReservationId())));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        InventoryBalance stockAfterShipment = stockBalance();
        assertEquals(stockBeforeShipment.onHand().subtract(BigDecimal.ONE.setScale(6)),
                stockAfterShipment.onHand());
        assertEquals(stockBeforeShipment.reserved().subtract(BigDecimal.ONE.setScale(6)),
                stockAfterShipment.reserved());
        assertEquals(stockBeforeShipment.available(), stockAfterShipment.available());
        assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, 1, shipmentId).status());
        fulfillment.dispatchShipment(ADMIN, 1, shipmentId);
        fulfillment.dispatchShipment(ADMIN, 1, shipmentId);
        assertTrue(fulfillment.shipment(VIEWER, 1, shipmentId).trackingNumber().startsWith("KS"));

        Instant failedAt = DATE.atStartOfDay().toInstant(ZoneOffset.UTC);
        long failedEvent = fulfillment.recordTrackingEvent(ADMIN, 1, shipmentId, "FF-EVENT-FAIL-" + suffix,
                TrackingEventType.FAILED, failedAt, "Customer unavailable", "", "");
        assertEquals(failedEvent, fulfillment.recordTrackingEvent(ADMIN, 1, shipmentId,
                "FF-EVENT-FAIL-" + suffix, TrackingEventType.FAILED, failedAt,
                "Customer unavailable", "", ""));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.recordTrackingEvent(ADMIN, 1,
                shipmentId, "FF-EVENT-FAIL-" + suffix, TrackingEventType.EXCEPTION, failedAt,
                "Changed event", "", ""));
        assertEquals("EXCEPTION", fulfillment.shipment(VIEWER, 1, shipmentId).status());
        var exception = fulfillment.searchExceptions(VIEWER, 1, true, 0, 10).entries().getFirst();
        fulfillment.resolveException(ADMIN, 1, exception.id(), ExceptionResolution.REDELIVER, "Customer called.");
        fulfillment.resolveException(ADMIN, 1, exception.id(), ExceptionResolution.REDELIVER, "Customer called.");
        assertEquals("IN_TRANSIT", fulfillment.shipment(VIEWER, 1, shipmentId).status());
        fulfillment.recordTrackingEvent(ADMIN, 1, shipmentId, "FF-EVENT-DELIVER-" + suffix,
                TrackingEventType.DELIVERED, failedAt.plusSeconds(3600), "Left with receiving team",
                "Warehouse receiving", "POD-FF-" + suffix);
        String delivered = fulfillment.shipment(VIEWER, 1, shipmentId).status();
        assertEquals("DELIVERED", delivered);
        assertEquals("POD-FF-" + suffix, fulfillment.shipment(VIEWER, 1, shipmentId)
                .events().getLast().proofReference());
        assertEquals(0, fulfillment.searchExceptions(VIEWER, 1, true, 0, 10).total());
        assertEquals(1, fulfillment.searchShipments(VIEWER, 1, "FF-WAVE-A-" + suffix,
                ShipmentStatus.DELIVERED, 0, 10).total());

        long secondWave = fulfillment.createPickWave(ADMIN, 1, "FF-WAVE-B-" + suffix, orderId,
                List.of(secondReservationId));
        assertNotEquals(firstReservationId, secondReservationId);
        fulfillment.releasePickWave(ADMIN, 1, secondWave);
        fulfillment.recordPick(ADMIN, 1, secondWave, 1, BigDecimal.ONE);
        long secondShipment = openPackedShipment(secondWave, "FF-SHIP-B-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, secondShipment);
        assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, 1, secondShipment).status());
        assertEquals("FULFILLED", sales.reservations(VIEWER, 1, orderId).stream()
                .filter(row -> row.id() == secondReservationId).findFirst().orElseThrow().status());
        assertEquals(new BigDecimal("2.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals(0, fulfillment.searchShipments(VIEWER, 1, "", ShipmentStatus.DELIVERED, 1, 1).entries().size());
    }

    @Test
    void datedConfirmationPersistsPhysicalDateAndRejectsConflictingRetry() {
        long shipmentId = createTraceShipment(orderId, firstReservationId, "FF-DATED-SHIP-" + suffix);
        LocalDate shippedOn = DATE.plusDays(2);

        long packingWave = fulfillment.createPickWave(ADMIN, 1, "FF-DATED-PACKING-WAVE-" + suffix,
                orderId, List.of(secondReservationId));
        fulfillment.releasePickWave(ADMIN, 1, packingWave);
        fulfillment.recordPick(ADMIN, 1, packingWave, 1, BigDecimal.ONE);
        long packingShipment = fulfillment.createShipment(ADMIN, 1, "FF-DATED-PACKING-SHIP-" + suffix,
                packingWave, "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, packingShipment, shippedOn));
        assertEquals("PACKING", fulfillment.shipment(VIEWER, 1, packingShipment).status());

        assertThrows(SecurityException.class,
                () -> fulfillment.confirmShipment(VIEWER, 1, shipmentId, shippedOn));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, shipmentId, null));

        String otherCode = "FF-DATED-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other dated shipment books", "GBP");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class,
                () -> fulfillment.confirmShipment(VIEWER, otherEntity, shipmentId, shippedOn));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, otherEntity, shipmentId, shippedOn));

        var first = fulfillment.confirmShipment(ADMIN, 1, shipmentId, shippedOn);
        assertTrue(first.newlyConfirmed());
        assertEquals(1, first.inventoryMovementIds().size());
        long movementId = first.inventoryMovementIds().getFirst();
        assertEquals(shippedOn, inventory.movement(VIEWER, 1, movementId).movementDate());
        assertEquals(new BigDecimal("1.000000"), inventory.movement(VIEWER, 1, movementId)
                .lines().stream().map(line -> line.quantity()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());

        var retry = fulfillment.confirmShipment(ADMIN, 1, shipmentId, shippedOn);
        assertFalse(retry.newlyConfirmed());
        assertEquals(first.inventoryMovementIds(), retry.inventoryMovementIds());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, shipmentId, shippedOn.plusDays(1)));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, 1, shipmentId).status());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1 AND source_type = 'RESERVATION'", Integer.class));
    }

    @Test
    void datedConfirmationReportsLegacyConfirmationWithoutReissuing() {
        long shipmentId = createTraceShipment(orderId, firstReservationId, "FF-LEGACY-SHIP-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        long movementId = sales.reservations(ADMIN, 1, orderId).stream()
                .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow()
                .inventoryMovementId();

        var recovered = fulfillment.confirmShipment(ADMIN, 1, shipmentId, DATE);
        assertFalse(recovered.newlyConfirmed());
        assertEquals(List.of(movementId), recovered.inventoryMovementIds());
        assertEquals(DATE, inventory.movement(VIEWER, 1, movementId).movementDate());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, shipmentId, DATE.plusDays(1)));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1 AND source_type = 'RESERVATION'", Integer.class));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void concurrentDatedConfirmationHasOneWinnerAndOneMovement() throws Exception {
        long shipmentId = createTraceShipment(orderId, firstReservationId, "FF-CONCURRENT-SHIP-" + suffix);
        LocalDate shippedOn = DATE.plusDays(3);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = CompletableFuture.supplyAsync(() -> {
                awaitConfirmationStart(ready, start);
                return fulfillment.confirmShipment(ADMIN, 1, shipmentId, shippedOn);
            }, executor);
            var second = CompletableFuture.supplyAsync(() -> {
                awaitConfirmationStart(ready, start);
                return fulfillment.confirmShipment(ADMIN, 1, shipmentId, shippedOn);
            }, executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            var firstResult = first.get(10, TimeUnit.SECONDS);
            var secondResult = second.get(10, TimeUnit.SECONDS);
            assertNotEquals(firstResult.newlyConfirmed(), secondResult.newlyConfirmed());
            assertEquals(firstResult.inventoryMovementIds(), secondResult.inventoryMovementIds());
            assertEquals(shippedOn, inventory.movement(VIEWER, 1,
                    firstResult.inventoryMovementIds().getFirst()).movementDate());
            assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                    .lines().getFirst().shippedQuantity());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                    + "WHERE entity_id = 1 AND source_type = 'RESERVATION'", Integer.class));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** FUL-FREIGHT-01/FUL-TRACK-02: split shipments retain selected freight and remain searchable off-page. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void splitShipmentRetainsFreightQuoteAndOffPageTracking() throws Exception {
        long firstWave = pickedFirstWave("FF-OFFPAGE-W1-");
        long firstShipment = openPackedShipment(firstWave, "FF-OFFPAGE-S1-" + suffix);
        long secondWave = fulfillment.createPickWave(ADMIN, 1, "FF-OFFPAGE-W2-" + suffix, orderId,
                List.of(secondReservationId));
        fulfillment.releasePickWave(ADMIN, 1, secondWave);
        fulfillment.recordPick(ADMIN, 1, secondWave, 1, BigDecimal.ONE);
        long secondShipment = openPackedShipment(secondWave, "FF-OFFPAGE-S2-" + suffix);

        var packed = fulfillment.shipment(VIEWER, 1, firstShipment);
        var selectedRate = packed.rates().stream()
                .filter(rate -> rate.id() == packed.selectedRateId()).findFirst().orElseThrow();
        assertEquals("LocalCourier", selectedRate.carrier());
        assertEquals("Ground", selectedRate.service());
        assertEquals(new BigDecimal("5.05"), selectedRate.amount());
        assertEquals("EUR", selectedRate.currency());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, firstShipment).isEmpty());
        var beforeFirstShipment = stockBalance();

        fulfillment.confirmShipment(ADMIN, 1, firstShipment);
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals("ACTIVE", sales.reservations(VIEWER, 1, orderId).stream()
                .filter(reservation -> reservation.id() == secondReservationId).findFirst().orElseThrow().status());
        assertEquals(beforeFirstShipment.onHand().subtract(new BigDecimal("1.000000")), stockBalance().onHand());
        fulfillment.dispatchShipment(ADMIN, 1, firstShipment);
        var dispatched = fulfillment.shipment(VIEWER, 1, firstShipment);
        assertTrue(dispatched.trackingNumber().startsWith("KS"));

        Instant occurredAt = DATE.atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(120);
        String eventKey = "FF-OFFPAGE-EVENT-" + suffix;
        int auditBeforeEvent = platform.audit(ADMIN).size();
        assertThrows(SecurityException.class, () -> fulfillment.recordTrackingEvent(VIEWER, 1, firstShipment,
                eventKey, TrackingEventType.IN_TRANSIT, occurredAt, "Freight left local depot", null, null));
        long event = fulfillment.recordTrackingEvent(ADMIN, 1, firstShipment, eventKey,
                TrackingEventType.IN_TRANSIT, occurredAt, "Freight left local depot", null, null);
        assertEquals(event, fulfillment.recordTrackingEvent(ADMIN, 1, firstShipment, eventKey,
                TrackingEventType.IN_TRANSIT, occurredAt, "Freight left local depot", null, null));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.recordTrackingEvent(ADMIN, 1, firstShipment,
                eventKey, TrackingEventType.IN_TRANSIT, occurredAt, "Changed freight event", null, null));
        assertEquals(auditBeforeEvent + 1, platform.audit(ADMIN).size());

        fulfillment.confirmShipment(ADMIN, 1, secondShipment);
        fulfillment.dispatchShipment(ADMIN, 1, secondShipment);
        assertEquals(new BigDecimal("2.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        var pageZero = fulfillment.searchShipments(VIEWER, 1, "", ShipmentStatus.IN_TRANSIT, 0, 1);
        assertEquals(2, pageZero.total());
        assertEquals(secondShipment, pageZero.entries().getFirst().id());
        var pageOne = fulfillment.searchShipments(VIEWER, 1, "", ShipmentStatus.IN_TRANSIT, 1, 1);
        assertEquals(firstShipment, pageOne.entries().getFirst().id());
        var tracked = fulfillment.searchShipments(VIEWER, 1, dispatched.trackingNumber(),
                ShipmentStatus.IN_TRANSIT, 0, 1);
        assertEquals(1, tracked.total());
        assertEquals(firstShipment, tracked.entries().getFirst().id());

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");
        session.setAttribute("entityId", 1L);
        mvc.perform(get("/fulfillment/shipments/" + firstShipment).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(dispatched.trackingNumber())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Freight left local depot")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("5.05 EUR")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(selectedRate.formula())));
    }

    /** FUL-IDEM-03: literal text separators cannot move data across shipment request fields. */
    @Test
    void shipmentReplayComparesAddressFieldsIndependently() {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-FIELD-WAVE-" + suffix,
                orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        String reference = "FF-FIELD-SHIP-" + suffix;
        long shipment = fulfillment.createShipment(ADMIN, 1, reference, wave,
                "Team|Receiving", "Dock C", "Example City", "12345", "GB");
        assertEquals(shipment, fulfillment.createShipment(ADMIN, 1, reference, wave,
                " Team|Receiving ", " Dock C ", "Example City", "12345", "gb"));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createShipment(ADMIN, 1,
                reference, wave, "Team", "Receiving|Dock C", "Example City", "12345", "GB"));
        var snapshot = fulfillment.shipment(VIEWER, 1, shipment);
        assertEquals("Team|Receiving", snapshot.recipient());
        assertEquals("Dock C", snapshot.address());
        assertEquals(1, snapshot.history().size());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).isEmpty());
    }

    /** FUL-IDEM-03/FUL-EXCEPTION-02: exact carrier evidence and maximum resolution notes survive retries. */
    @Test
    void trackingReplayComparesTextFieldsAndResolutionRetainsMaximumNotes() {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-TRACK-WAVE-" + suffix,
                orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = openPackedShipment(wave, "FF-TRACK-SHIP-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        fulfillment.dispatchShipment(ADMIN, 1, shipment);
        Instant occurred = DATE.atStartOfDay().toInstant(ZoneOffset.UTC);
        String eventKey = "FF-TRACK-EVENT-" + suffix;
        long event = fulfillment.recordTrackingEvent(ADMIN, 1, shipment, eventKey,
                TrackingEventType.FAILED, occurred, "Unavailable|Team", "Receiving", "PROOF");
        assertEquals(event, fulfillment.recordTrackingEvent(ADMIN, 1, shipment, eventKey,
                TrackingEventType.FAILED, occurred, "Unavailable|Team", "Receiving", "PROOF"));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.recordTrackingEvent(ADMIN, 1,
                shipment, eventKey, TrackingEventType.FAILED, occurred, "Unavailable", "Team|Receiving", "PROOF"));
        var failed = fulfillment.shipment(VIEWER, 1, shipment);
        assertEquals(1, failed.events().size());
        assertEquals("Unavailable|Team", failed.events().getFirst().detail());
        assertEquals("Receiving", failed.events().getFirst().recipientName());
        long exception = failed.exceptions().getFirst().id();
        String notes = "N".repeat(240);
        assertThrows(IllegalArgumentException.class, () -> fulfillment.resolveException(ADMIN, 1,
                exception, ExceptionResolution.REDELIVER, notes + "N"));
        assertEquals("EXCEPTION", fulfillment.shipment(VIEWER, 1, shipment).status());
        fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.REDELIVER, notes);
        fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.REDELIVER, notes);
        assertThrows(IllegalArgumentException.class, () -> fulfillment.resolveException(ADMIN, 1,
                exception, ExceptionResolution.REDELIVER, "Changed notes"));
        var resolved = fulfillment.shipment(VIEWER, 1, shipment);
        assertEquals("IN_TRANSIT", resolved.status());
        assertEquals("RESOLVED", resolved.exceptions().getFirst().status());
        assertEquals(notes, resolved.history().getLast().detail());
        assertEquals(1, fulfillment.shipmentStockEffects(VIEWER, 1, shipment).size());
    }

    /** FF-RETURN-03: full inspection notes preserve quarantine and partial restock/scrap retry semantics. */
    @Test
    void maximumInspectionNotesPreservePartialReturnEvidenceAndStock() throws Exception {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-NOTE-WAVE-" + suffix,
                orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = openPackedShipment(wave, "FF-NOTE-SHIP-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        long authorization = sales.requestReturn(ADMIN, 1, orderId, "FF-NOTE-RA-" + suffix,
                "FF-NOTE-RA-KEY-" + suffix, "Partial inspection fixture",
                List.of(new SalesReturnLineRequest(1, new BigDecimal("0.50"))));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved");
        BigDecimal available = stockBalance().available();
        String notes = "I".repeat(240);
        for (ReturnCondition condition : List.of(ReturnCondition.RESTOCKABLE, ReturnCondition.DAMAGED)) {
            long receipt = fulfillment.receiveReturn(ADMIN, 1, "FF-NOTE-" + condition + "-" + suffix,
                    authorization, List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
            var pending = fulfillment.returnDocument(VIEWER, 1, receipt);
            assertThrows(IllegalArgumentException.class, () -> fulfillment.inspectReturnLine(ADMIN, 1,
                    receipt, 1, condition, notes + "I"));
            assertEquals(pending, fulfillment.returnDocument(VIEWER, 1, receipt));
            assertEquals(available, stockBalance().available());
            assertTrue(fulfillment.returnStockEffects(VIEWER, 1, receipt).isEmpty());
            fulfillment.inspectReturnLine(ADMIN, 1, receipt, 1, condition, notes);
            var inspected = fulfillment.returnDocument(VIEWER, 1, receipt);
            assertEquals("INSPECTED", inspected.status());
            assertEquals(condition, inspected.lines().getFirst().condition());
            assertEquals(notes, inspected.lines().getFirst().inspectionNotes());
            assertEquals(notes, inspected.history().getLast().detail());
            fulfillment.inspectReturnLine(ADMIN, 1, receipt, 1, condition, notes);
            assertEquals(inspected, fulfillment.returnDocument(VIEWER, 1, receipt));
            assertThrows(IllegalArgumentException.class, () -> fulfillment.inspectReturnLine(ADMIN, 1,
                    receipt, 1, condition, "Changed notes"));
            assertThrows(IllegalArgumentException.class, () -> fulfillment.inspectReturnLine(ADMIN, 1,
                    receipt, 1, ReturnCondition.PENDING, notes));
            fulfillment.postReturnDisposition(ADMIN, 1, receipt, binId, DATE);
            if (condition == ReturnCondition.RESTOCKABLE) available = available.add(new BigDecimal("0.250000"));
            assertEquals(available, stockBalance().available());
            var posted = fulfillment.returnDocument(VIEWER, 1, receipt);
            var effects = fulfillment.returnStockEffects(VIEWER, 1, receipt);
            assertEquals(1, effects.size());
            assertEquals(new BigDecimal(condition == ReturnCondition.RESTOCKABLE ? "5.00" : "0.00"),
                    effects.getFirst().stockValueChange());
            fulfillment.inspectReturnLine(ADMIN, 1, receipt, 1, condition, notes);
            fulfillment.postReturnDisposition(ADMIN, 1, receipt, binId, DATE);
            assertEquals(posted, fulfillment.returnDocument(VIEWER, 1, receipt));
            assertEquals(effects, fulfillment.returnStockEffects(VIEWER, 1, receipt));
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("persona", "viewer");
            session.setAttribute("entityId", 1L);
            mvc.perform(get("/fulfillment/returns/" + receipt).session(session))
                    .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(notes)));
        }
        assertEquals(1, fulfillment.shipmentStockEffects(VIEWER, 1, shipment).size());
    }

    /** FF-RANGE-01: every measurement enforces its own column bound and allows exact-bound reference recovery. */
    @ParameterizedTest(name = "{0} parcel bound")
    @ValueSource(strings = {"weight", "length", "width", "height"})
    void parcelMeasurementsRejectOverflowAndAcceptExactBoundary(String field) {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-PAR-W-" + suffix, orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = fulfillment.createShipment(ADMIN, 1, "FF-PAR-S-" + suffix, wave,
                "Receiving", "Example Street", "Example City", "12345", "GB");
        var original = fulfillment.shipment(VIEWER, 1, shipment);
        var stock = stockBalance();
        int auditBefore = platform.audit(ADMIN).size();
        BigDecimal over = new BigDecimal(field.equals("weight") ? "1000000000" : "10000000000");
        BigDecimal weight = field.equals("weight") ? over : BigDecimal.ONE;
        BigDecimal length = field.equals("length") ? over : new BigDecimal("30");
        BigDecimal width = field.equals("width") ? over : new BigDecimal("20");
        BigDecimal height = field.equals("height") ? over : new BigDecimal("15");
        String ref = "FF-PAR-P-" + suffix;
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createParcel(ADMIN, 1, shipment,
                ref, "Carton", weight, length, width, height));
        for (BigDecimal invalid : java.util.Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"),
                new BigDecimal(field.equals("weight") ? "1.0001" : "1.001"))) {
            assertThrows(IllegalArgumentException.class, () -> fulfillment.createParcel(ADMIN, 1, shipment, ref, "Carton",
                    field.equals("weight") ? invalid : BigDecimal.ONE,
                    field.equals("length") ? invalid : new BigDecimal("30"),
                    field.equals("width") ? invalid : new BigDecimal("20"),
                    field.equals("height") ? invalid : new BigDecimal("15")));
        }
        assertEquals(original, fulfillment.shipment(VIEWER, 1, shipment));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(stock, stockBalance());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).isEmpty());
        BigDecimal maximum = new BigDecimal(field.equals("weight") ? "999999999.999" : "9999999999.99");
        long parcel = fulfillment.createParcel(ADMIN, 1, shipment, ref, "Carton",
                field.equals("weight") ? maximum : BigDecimal.ONE,
                field.equals("length") ? maximum : new BigDecimal("30"),
                field.equals("width") ? maximum : new BigDecimal("20"),
                field.equals("height") ? maximum : new BigDecimal("15"));
        var snapshot = fulfillment.shipment(VIEWER, 1, shipment);
        assertEquals(1, snapshot.parcels().size());
        var stored = snapshot.parcels().getFirst();
        assertEquals(parcel, stored.id());
        BigDecimal measured = switch (field) {
            case "weight" -> stored.weightKg();
            case "length" -> stored.lengthCm();
            case "width" -> stored.widthCm();
            case "height" -> stored.heightCm();
            default -> throw new AssertionError("Unknown measurement fixture");
        };
        assertEquals(maximum, measured);
        assertEquals(original.history(), snapshot.history());
        assertEquals(stock, stockBalance());
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createParcel(ADMIN, 1, shipment, ref,
                "Carton", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE));
        assertEquals(snapshot, fulfillment.shipment(VIEWER, 1, shipment));
    }

    /** FF-RANGE-01: actual parcel forms show range errors and preserve the request reference for correction. */
    @Test
    void parcelRangeFormRejectsOverflowAndAcceptsMinimumMeasurements() throws Exception {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-PFORM-W-" + suffix, orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = fulfillment.createShipment(ADMIN, 1, "FF-PFORM-S-" + suffix, wave,
                "Receiving", "Example Street", "Example City", "12345", "GB");
        var original = fulfillment.shipment(VIEWER, 1, shipment);
        var stock = stockBalance();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        String ref = "FF-PFORM-P-" + suffix;
        for (String[] values : List.of(new String[]{"1000000000", "1"}, new String[]{"1", "10000000000"})) {
            mvc.perform(post("/fulfillment/shipments/" + shipment + "/parcels").session(session)
                            .param("reference", ref).param("packaging", "Carton").param("weightKg", values[0])
                            .param("lengthCm", values[1]).param("widthCm", "1").param("heightCm", "1"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("no greater than")));
        }
        assertEquals(original, fulfillment.shipment(VIEWER, 1, shipment));
        mvc.perform(post("/fulfillment/shipments/" + shipment + "/parcels").session(session)
                        .param("reference", ref).param("packaging", "Carton").param("weightKg", "0.001")
                        .param("lengthCm", "0.01").param("widthCm", "0.01").param("heightCm", "0.01"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        var parcel = fulfillment.shipment(VIEWER, 1, shipment).parcels().getFirst();
        assertEquals(new BigDecimal("0.001"), parcel.weightKg());
        assertEquals(new BigDecimal("0.01"), parcel.heightCm());
        assertEquals(stock, stockBalance());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).isEmpty());
        mvc.perform(get("/fulfillment/shipments/" + shipment).session(session))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("0.001")));
    }

    /** Covers approved partial return receipts, quarantine, damage disposition and restock. */
    @Test
    void approvedReturnQuarantineInspectionAndDisposition() {
        long waveId = fulfillment.createPickWave(ADMIN, 1, "FF-RETURN-WAVE-" + suffix, orderId,
                List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        long shipmentId = openPackedShipment(waveId, "FF-RETURN-SHIP-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);

        long authorizationId = sales.requestReturn(ADMIN, 1, orderId, "FF-RA-" + suffix,
                "FF-RA-SOURCE-" + suffix, "Customer return", List.of(
                        new SalesReturnLineRequest(1, new BigDecimal("0.50"))));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.receiveReturn(ADMIN, 1,
                "FF-RETURN-UNAPPROVED-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25")))));
        sales.decideReturn(ADMIN, 1, authorizationId, true, "Return approved.");
        var authorization = sales.returnAuthorization(ADMIN, 1, authorizationId);
        assertEquals(SalesReturnStatus.APPROVED, authorization.status());
        BigDecimal availableBefore = stockBalance().available();
        long receiptId = fulfillment.receiveReturn(ADMIN, 1, "FF-QUARANTINE-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        assertEquals(receiptId, fulfillment.receiveReturn(ADMIN, 1, "FF-QUARANTINE-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.250000")))));
        assertEquals("QUARANTINED", fulfillment.returnDocument(VIEWER, 1, receiptId).status());
        assertEquals(availableBefore, stockBalance().available());
        assertThrows(IllegalArgumentException.class, () -> fulfillment.postReturnDisposition(ADMIN, 1,
                receiptId, binId, DATE));
        assertThrows(SecurityException.class, () -> fulfillment.inspectReturnLine(VIEWER, 1,
                receiptId, 1, ReturnCondition.DAMAGED, "Cracked housing"));
        fulfillment.inspectReturnLine(ADMIN, 1, receiptId, 1, ReturnCondition.DAMAGED, "Cracked housing");
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, 1, receiptId).status());
        fulfillment.postReturnDisposition(ADMIN, 1, receiptId, binId, DATE);
        fulfillment.postReturnDisposition(ADMIN, 1, receiptId, binId, DATE);
        assertEquals(availableBefore, stockBalance().available());
        assertEquals("POSTED", fulfillment.returnDocument(VIEWER, 1, receiptId).status());

        long restockAuthorization = sales.requestReturn(ADMIN, 1, orderId, "FF-RA-RESTOCK-" + suffix,
                "FF-RA-RESTOCK-SOURCE-" + suffix, "Unused spare", List.of(
                        new SalesReturnLineRequest(1, new BigDecimal("0.25"))));
        sales.decideReturn(ADMIN, 1, restockAuthorization, true, "Approved unused spare.");
        long restockReceipt = fulfillment.receiveReturn(ADMIN, 1, "FF-RESTOCK-" + suffix,
                restockAuthorization, List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        fulfillment.inspectReturnLine(ADMIN, 1, restockReceipt, 1, ReturnCondition.RESTOCKABLE,
                "Factory packaging intact.");
        fulfillment.postReturnDisposition(ADMIN, 1, restockReceipt, binId, DATE);
        assertEquals(availableBefore.add(new BigDecimal("0.250000")), stockBalance().available());
        assertEquals(2, fulfillment.searchReturns(VIEWER, 1, "", null, 0, 10).total());
        assertEquals(1, fulfillment.searchReturns(VIEWER, 1, "FF-RESTOCK", "POSTED", 0, 10).total());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.searchReturns(VIEWER, 1, "", "UNKNOWN", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.searchReturns(VIEWER, 1, "", null, 0, 101));
    }

    /** FUL-RETURN-COHORT-01: receipt-time bounds and watermarks keep physical cohort pages stable. */
    @Test
    void receivedReturnCohortPagesPreserveReceiptIdentityAndSnapshotState() {
        long waveId = fulfillment.createPickWave(ADMIN, 1, "FF-COHORT-WAVE-" + suffix, orderId,
                List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        long shipmentId = openPackedShipment(waveId, "FF-COHORT-SHIP-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);

        long authorizationId = sales.requestReturn(ADMIN, 1, orderId, "FF-COHORT-RA-" + suffix,
                "FF-COHORT-SOURCE-" + suffix, "Cohort test return",
                List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, authorizationId, true, "Approved for physical receipt.");
        long firstReceipt = fulfillment.receiveReturn(ADMIN, 1, "FF-COHORT-1-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        long secondReceipt = fulfillment.receiveReturn(ADMIN, 1, "FF-COHORT-2-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        long boundaryReceipt = fulfillment.receiveReturn(ADMIN, 1, "FF-COHORT-3-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));

        Instant startsAt = Instant.parse("2026-01-01T00:00:00Z");
        Instant middle = startsAt.plusSeconds(5);
        Instant endsAt = startsAt.plusSeconds(10);
        Instant asOf = Instant.parse("2200-01-01T00:00:00Z");
        jdbc.update("UPDATE fulfillment_return_receipt SET received_at = ? WHERE entity_id = 1 AND id = ?",
                startsAt.atOffset(ZoneOffset.UTC), firstReceipt);
        jdbc.update("UPDATE fulfillment_return_receipt SET received_at = ? WHERE entity_id = 1 AND id = ?",
                middle.atOffset(ZoneOffset.UTC), secondReceipt);
        jdbc.update("UPDATE fulfillment_return_receipt SET received_at = ? WHERE entity_id = 1 AND id = ?",
                endsAt.atOffset(ZoneOffset.UTC), boundaryReceipt);

        var boundedSnapshot = fulfillment.openReceivedReturnCohortSnapshot(ADMIN, 1, startsAt, endsAt, asOf);
        var bounded = fulfillment.searchReceivedReturnCohort(VIEWER, 1, boundedSnapshot.snapshotToken(), 0, 10);
        assertEquals(2, bounded.total());
        assertEquals(List.of(firstReceipt, secondReceipt), bounded.entries().stream()
                .map(entry -> entry.returnId()).toList());
        assertTrue(bounded.complete());

        Instant cohortEnd = endsAt.plusSeconds(10);
        var snapshot = fulfillment.openReceivedReturnCohortSnapshot(ADMIN, 1, startsAt, cohortEnd, asOf);
        var firstPage = fulfillment.searchReceivedReturnCohort(VIEWER, 1, snapshot.snapshotToken(), 0, 1);
        assertEquals(3, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals("QUARANTINED", firstPage.entries().getFirst().status());
        var firstLine = firstPage.entries().getFirst().lines().getFirst();
        assertEquals(1, firstLine.salesLineNumber());
        assertEquals("FF-SKU-" + suffix, firstLine.skuCode());
        assertEquals("Fulfillment pump " + suffix, firstLine.description());
        assertEquals("EA", firstLine.unitCode());
        assertEquals(new BigDecimal("0.250000"), firstLine.quantity());
        assertEquals(authorizationId, firstPage.entries().getFirst().salesReturnId());
        assertEquals(orderId, firstPage.entries().getFirst().salesOrderId());
        assertEquals(startsAt, firstPage.entries().getFirst().receivedAt());
        assertTrue(firstPage.complete());

        fulfillment.inspectReturnLine(ADMIN, 1, firstReceipt, 1, ReturnCondition.DAMAGED, "Damaged in transit.");
        long laterReceipt = fulfillment.receiveReturn(ADMIN, 1, "FF-COHORT-4-" + suffix, authorizationId,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        jdbc.update("UPDATE fulfillment_return_receipt SET received_at = ? WHERE entity_id = 1 AND id = ?",
                middle.plusSeconds(1).atOffset(ZoneOffset.UTC), laterReceipt);

        InventoryBalance stockBeforePageReads = stockBalance();
        int auditBeforePageReads = platform.audit(ADMIN).size();
        var replayedFirstPage = fulfillment.searchReceivedReturnCohort(VIEWER, 1, snapshot.snapshotToken(), 0, 1);
        var secondPage = fulfillment.searchReceivedReturnCohort(VIEWER, 1, snapshot.snapshotToken(), 1, 1);
        var thirdPage = fulfillment.searchReceivedReturnCohort(VIEWER, 1, snapshot.snapshotToken(), 2, 1);
        assertEquals("QUARANTINED", replayedFirstPage.entries().getFirst().status());
        assertEquals(List.of(secondReceipt), secondPage.entries().stream().map(entry -> entry.returnId()).toList());
        assertEquals(List.of(boundaryReceipt), thirdPage.entries().stream().map(entry -> entry.returnId()).toList());
        assertFalse(thirdPage.hasNext());
        assertEquals(3, secondPage.total());
        assertEquals(3, thirdPage.total());
        assertEquals(stockBeforePageReads, stockBalance());
        assertEquals(auditBeforePageReads, platform.audit(ADMIN).size());
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, 1, firstReceipt).status());
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchReceivedReturnCohort(
                VIEWER, 1, snapshot.snapshotToken() + "invalid", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchReceivedReturnCohort(
                VIEWER, 1, snapshot.snapshotToken(), 1001, 1));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.openReceivedReturnCohortSnapshot(
                ADMIN, 1, startsAt, startsAt, asOf));
    }

    /** FF-STOCK-01/02: physical disposition exposes stock effects without implying a Sales credit or refund. */
    @Test
    void stockEffectReadsExposeExactIssueRestockAndScrapWithoutPosting() throws Exception {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-EFFECT-WAVE-" + suffix, orderId,
                List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = openPackedShipment(wave, "FF-EFFECT-SHIP-" + suffix);
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).isEmpty());
        long stockReservation = sales.reservations(ADMIN, 1, orderId).stream()
                .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow().inventoryReservationId();
        String issueReference = "RSV-" + inventory.reservation(ADMIN, 1, stockReservation).reference();
        // Eleven higher-dated text matches must not hide a returned event ID behind search pagination.
        for (int i = 0; i < 11; i++) {
            inventory.adjust(ADMIN, 1, "FF-N-" + suffix + "-" + i, binId, skuId,
                    new BigDecimal("0.001"), "EA", BigDecimal.ZERO, DATE.plusDays(1), null, null,
                    List.of(), "Unrelated " + issueReference);
        }
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        var issueEffects = fulfillment.shipmentStockEffects(VIEWER, 1, shipment);
        assertEquals(1, issueEffects.size());
        var issue = issueEffects.getFirst();
        assertEquals(StockEffectType.SHIPMENT_ISSUE, issue.type());
        assertEquals(new BigDecimal("1.000000"), issue.quantity());
        assertEquals(new BigDecimal("-1.000000"), issue.stockQuantityChange());
        assertEquals(new BigDecimal("-20.00"), issue.stockValueChange());
        assertEquals("EUR", issue.currency());
        assertEquals("EA", issue.unitCode());
        assertEquals(skuId, issue.skuId());
        assertEquals(binId, issue.binId());
        assertEquals(DATE, issue.movementDate());
        assertEquals(issue.inventoryMovementId(), issue.sourceIssueMovementId());
        assertEquals(issue.inventoryMovementLineNumber(), issue.sourceIssueMovementLineNumber());
        assertNull(issue.returnId());
        long authorization = sales.requestReturn(ADMIN, 1, orderId, "FF-EFFECT-RA-" + suffix,
                "FF-EFFECT-SOURCE-" + suffix, "Partial customer return",
                List.of(new SalesReturnLineRequest(1, new BigDecimal("0.5"))));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved");
        var approvedReturn = sales.returnAuthorization(VIEWER, 1, authorization);
        long scrap = fulfillment.receiveReturn(ADMIN, 1, "FF-EFFECT-SCRAP-" + suffix, authorization,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        assertTrue(fulfillment.returnStockEffects(VIEWER, 1, scrap).isEmpty());
        fulfillment.inspectReturnLine(ADMIN, 1, scrap, 1, ReturnCondition.DAMAGED, "Damaged unit");
        assertTrue(fulfillment.returnStockEffects(VIEWER, 1, scrap).isEmpty());
        fulfillment.postReturnDisposition(ADMIN, 1, scrap, binId, DATE);
        var damaged = fulfillment.returnStockEffects(VIEWER, 1, scrap).getFirst();
        assertEquals(StockEffectType.RETURN_SCRAP, damaged.type());
        assertEquals(new BigDecimal("0.250000"), damaged.quantity());
        assertEquals(0, damaged.stockQuantityChange().signum());
        assertEquals(new BigDecimal("0.00"), damaged.stockValueChange());
        long restock = fulfillment.receiveReturn(ADMIN, 1, "FF-EFFECT-RESTOCK-" + suffix, authorization,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        fulfillment.inspectReturnLine(ADMIN, 1, restock, 1, ReturnCondition.RESTOCKABLE, "Unused unit");
        fulfillment.postReturnDisposition(ADMIN, 1, restock, binId, DATE);
        var returned = fulfillment.returnStockEffects(VIEWER, 1, restock).getFirst();
        assertEquals(StockEffectType.RETURN_RESTOCK, returned.type());
        assertEquals(new BigDecimal("0.250000"), returned.stockQuantityChange());
        assertEquals(new BigDecimal("5.00"), returned.stockValueChange());
        assertEquals("EUR", returned.currency());
        assertEquals(issue.sourceIssueMovementId(), returned.sourceIssueMovementId());
        assertEquals(issue.sourceIssueMovementLineNumber(), returned.sourceIssueMovementLineNumber());
        assertEquals(issue.batchCode(), returned.batchCode());
        assertEquals(shipment, returned.shipmentId());
        assertEquals(restock, returned.returnId().longValue());
        assertEquals(1, returned.salesLineNumber());
        assertTrue(returned.inventoryMovementId() != issue.inventoryMovementId());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.postReturnDisposition(ADMIN, 1, restock, binId + 999999, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.postReturnDisposition(ADMIN, 1, restock, binId, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.postReturnDisposition(ADMIN, 1, restock, binId, null));
        int history = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history WHERE entity_id = 1",
                Integer.class);
        var value = inventory.valuation(VIEWER, 1, null);
        fulfillment.postReturnDisposition(ADMIN, 1, restock, binId, DATE);
        assertEquals(issueEffects, fulfillment.shipmentStockEffects(VIEWER, 1, shipment));
        assertEquals(returned, fulfillment.returnStockEffects(VIEWER, 1, restock).getFirst());
        assertEquals(approvedReturn, sales.returnAuthorization(VIEWER, 1, authorization));
        assertEquals(value, inventory.valuation(VIEWER, 1, null));
        assertEquals(history, jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history WHERE entity_id = 1",
                Integer.class));
        var session = new MockHttpSession();
        session.setAttribute("persona", "viewer");
        session.setAttribute("entityId", 1L);
        mvc.perform(get("/fulfillment/shipments/" + shipment).session(session))
                .andExpect(status().isOk())
                .andExpect(content()
                        .string(containsString("Physical stock effects")))
                .andExpect(content()
                        .string(containsString("-20.00 EUR")));
        mvc.perform(get("/fulfillment/returns/" + restock).session(session))
                .andExpect(status().isOk())
                .andExpect(content()
                        .string(containsString("5.00 EUR")));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.shipmentStockEffects(VIEWER, 1, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.returnStockEffects(VIEWER, 1, Long.MAX_VALUE));
        platform.createLegalEntity(ADMIN, "FF-READ-" + suffix, "Other stock-effect books", "GBP");
        long other = platform.legalEntities(ADMIN).stream().filter(row -> row.code().equals("FF-READ-" + suffix))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> fulfillment.shipmentStockEffects(ADMIN, other, shipment));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.returnStockEffects(ADMIN, other, restock));
        platform.setViewerEntityAccess(ADMIN, other, false);
        assertThrows(SecurityException.class, () -> fulfillment.shipmentStockEffects(VIEWER, other, shipment));
        assertThrows(SecurityException.class, () -> fulfillment.returnStockEffects(VIEWER, other, restock));
    }

    /** FF-STOCK-03: mixed return lines preserve cumulative cents independently per original issue line. */
    @Test
    void mixedScrapAndRestockEffectsConserveCentsPerOriginalIssueLine() {
        long firstSku = createTraceSku("FF-RET-A-" + suffix, "Cent return A " + suffix,
                TrackingPolicy.BULK, "RETA");
        long secondSku = createTraceSku("FF-RET-B-" + suffix, "Cent return B " + suffix,
                TrackingPolicy.BULK, "RETB");
        for (long sourceSku : List.of(firstSku, secondSku)) {
            inventory.adjust(ADMIN, 1, "FF-RET-ADJ-" + suffix + "-" + sourceSku, binId, sourceSku,
                    new BigDecimal("3"), "EA", new BigDecimal("0.006667"), DATE,
                    null, null, List.of(), "Three units with two cents source value");
        }
        long returnOrder = sales.createOrder(ADMIN, 1, "FF-RET-ORDER-" + suffix, accountId, priceBookId, DATE,
                "DE", List.of(new SalesOrderLineRequest(firstSku, new BigDecimal("3"), null, null),
                        new SalesOrderLineRequest(secondSku, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, 1, returnOrder);
        long firstReservation = sales.reserveLine(ADMIN, 1, returnOrder, 1, "FF-RET-RSV-A-" + suffix,
                new BigDecimal("3"), DATE, null, null);
        long secondReservation = sales.reserveLine(ADMIN, 1, returnOrder, 2, "FF-RET-RSV-B-" + suffix,
                new BigDecimal("3"), DATE, null, null);
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-RET-WAVE-" + suffix, returnOrder,
                List.of(firstReservation, secondReservation));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, new BigDecimal("3"));
        fulfillment.recordPick(ADMIN, 1, wave, 2, new BigDecimal("3"));
        long shipment = fulfillment.createShipment(ADMIN, 1, "FF-RET-SHIP-" + suffix, wave,
                "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcel = fulfillment.createParcel(ADMIN, 1, shipment, "FF-RET-PARCEL-" + suffix, "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipment, parcel, 1, new BigDecimal("3"));
        fulfillment.addParcelLine(ADMIN, 1, shipment, parcel, 2, new BigDecimal("3"));
        var rates = fulfillment.simulateRates(ADMIN, 1, shipment, "FF-RET-RATE-" + suffix);
        fulfillment.selectRate(ADMIN, 1, shipment, rates.getLast().id());
        fulfillment.markPacked(ADMIN, 1, shipment);
        fulfillment.confirmShipment(ADMIN, 1, shipment);

        List<FulfillmentStockEffect> issueEffects = fulfillment.shipmentStockEffects(VIEWER, 1, shipment);
        assertEquals(2, issueEffects.size());
        assertEquals(new BigDecimal("3.000000"), issueEffects.get(0).quantity());
        assertEquals(new BigDecimal("-0.02"), issueEffects.get(0).stockValueChange());
        assertEquals(new BigDecimal("3.000000"), issueEffects.get(1).quantity());
        assertEquals(new BigDecimal("-0.02"), issueEffects.get(1).stockValueChange());

        long authorization = sales.requestReturn(ADMIN, 1, returnOrder, "FF-RET-AUTH-" + suffix,
                "FF-RET-SOURCE-" + suffix, "Mixed scrap and resalable return",
                List.of(new SalesReturnLineRequest(1, new BigDecimal("3")),
                        new SalesReturnLineRequest(2, new BigDecimal("3"))));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved mixed return");
        List<ReturnLineRequest> receivedLines = List.of(new ReturnLineRequest(1, BigDecimal.ONE),
                new ReturnLineRequest(2, BigDecimal.ONE));
        List<List<ReturnCondition>> dispositions = List.of(
                List.of(ReturnCondition.DAMAGED, ReturnCondition.RESTOCKABLE),
                List.of(ReturnCondition.RESTOCKABLE, ReturnCondition.DAMAGED),
                List.of(ReturnCondition.RESTOCKABLE, ReturnCondition.RESTOCKABLE));
        var returnIds = new java.util.ArrayList<Long>();
        var returnReferences = new java.util.ArrayList<String>();
        var returnEffects = new java.util.ArrayList<List<FulfillmentStockEffect>>();
        for (int index = 0; index < dispositions.size(); index++) {
            String reference = "FF-RET-RECEIPT-" + index + "-" + suffix;
            long returnId = fulfillment.receiveReturn(ADMIN, 1, reference, authorization, receivedLines);
            returnIds.add(returnId);
            returnReferences.add(reference);
            for (int line = 0; line < 2; line++) {
                fulfillment.inspectReturnLine(ADMIN, 1, returnId, line + 1, dispositions.get(index).get(line),
                        "Mixed return line " + (line + 1));
            }
            fulfillment.postReturnDisposition(ADMIN, 1, returnId, binId, DATE);
            returnEffects.add(fulfillment.returnStockEffects(VIEWER, 1, returnId));
        }

        assertEquals(2, returnEffects.get(0).size());
        assertReturnEffect(returnEffects.get(0).get(0), issueEffects.get(0), returnIds.get(0), 1,
                StockEffectType.RETURN_SCRAP, "0.000000", "0.00");
        assertReturnEffect(returnEffects.get(0).get(1), issueEffects.get(1), returnIds.get(0), 2,
                StockEffectType.RETURN_RESTOCK, "1.000000", "0.01");
        assertReturnEffect(returnEffects.get(1).get(0), issueEffects.get(0), returnIds.get(1), 1,
                StockEffectType.RETURN_RESTOCK, "1.000000", "0.00");
        assertReturnEffect(returnEffects.get(1).get(1), issueEffects.get(1), returnIds.get(1), 2,
                StockEffectType.RETURN_SCRAP, "0.000000", "0.00");
        assertReturnEffect(returnEffects.get(2).get(0), issueEffects.get(0), returnIds.get(2), 1,
                StockEffectType.RETURN_RESTOCK, "1.000000", "0.01");
        assertReturnEffect(returnEffects.get(2).get(1), issueEffects.get(1), returnIds.get(2), 2,
                StockEffectType.RETURN_RESTOCK, "1.000000", "0.01");

        var valueAfterReturns = inventory.valuation(VIEWER, 1, null);
        int movementCountAfterReturns = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1", Integer.class);
        for (int index = 0; index < returnIds.size(); index++) {
            assertEquals(returnIds.get(index), fulfillment.receiveReturn(ADMIN, 1, returnReferences.get(index),
                    authorization, receivedLines));
            fulfillment.postReturnDisposition(ADMIN, 1, returnIds.get(index), binId, DATE);
            assertEquals(returnEffects.get(index), fulfillment.returnStockEffects(VIEWER, 1, returnIds.get(index)));
        }
        assertEquals(valueAfterReturns, inventory.valuation(VIEWER, 1, null));
        assertEquals(movementCountAfterReturns, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1", Integer.class));
    }

    /** Asserts a returned effect's value, physical disposition and original issue-line identity. */
    private static void assertReturnEffect(FulfillmentStockEffect returned, FulfillmentStockEffect source,
                                           long returnId, int salesLineNumber, StockEffectType type,
                                           String stockQuantityChange, String stockValueChange) {
        assertEquals(type, returned.type());
        assertEquals(returnId, returned.returnId().longValue());
        assertEquals(salesLineNumber, returned.salesLineNumber());
        assertEquals(BigDecimal.ONE.setScale(6), returned.quantity());
        assertEquals(new BigDecimal(stockQuantityChange), returned.stockQuantityChange());
        assertEquals(new BigDecimal(stockValueChange), returned.stockValueChange());
        assertEquals(source.inventoryMovementId(), returned.sourceIssueMovementId());
        assertEquals(source.inventoryMovementLineNumber(), returned.sourceIssueMovementLineNumber());
    }

    /** A later reservation failure rolls back earlier Inventory issue and Sales reconciliation. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void shipmentConfirmationRollsBackWhenALaterReservationIsNoLongerActive() {
        long waveId = fulfillment.createPickWave(ADMIN, 1, "FF-ROLLBACK-WAVE-" + suffix, orderId,
                List.of(firstReservationId, secondReservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        fulfillment.recordPick(ADMIN, 1, waveId, 2, BigDecimal.ONE);
        long shipmentId = fulfillment.createShipment(ADMIN, 1, "FF-ROLLBACK-SHIP-" + suffix,
                waveId, "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, 1, shipmentId, "FF-ROLLBACK-PARCEL-" + suffix,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, BigDecimal.ONE);
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 2, BigDecimal.ONE);
        fulfillment.simulateRates(ADMIN, 1, shipmentId, "FF-ROLLBACK-RATE-" + suffix);
        var rate = fulfillment.shipment(VIEWER, 1, shipmentId).rates().getFirst();
        fulfillment.selectRate(ADMIN, 1, shipmentId, rate.id());
        fulfillment.markPacked(ADMIN, 1, shipmentId);

        sales.releaseReservation(ADMIN, 1, secondReservationId, "Simulated downstream reservation loss.");
        InventoryBalance beforeIssue = stockBalance();
        int historyBeforeFailure = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'SHIPMENT' AND document_id = ?",
                Integer.class, shipmentId);
        int auditBeforeFailure = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        var shipmentHistoryBeforeFailure = fulfillment.shipment(VIEWER, 1, shipmentId).history();
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, shipmentId, DATE.plusDays(2)));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.confirmShipment(ADMIN, 1, shipmentId));

        InventoryBalance afterFailure = stockBalance();
        assertEquals(beforeIssue.onHand(), afterFailure.onHand());
        assertEquals(beforeIssue.reserved(), afterFailure.reserved());
        assertEquals(new BigDecimal("0.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().shippedQuantity());
        assertEquals("ACTIVE", sales.reservations(VIEWER, 1, orderId).stream()
                .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow().status());
        assertEquals("PACKED", fulfillment.shipment(VIEWER, 1, shipmentId).status());
        assertEquals(shipmentHistoryBeforeFailure, fulfillment.shipment(VIEWER, 1, shipmentId).history());
        assertEquals(historyBeforeFailure, jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'SHIPMENT' AND document_id = ?",
                Integer.class, shipmentId));
        assertEquals(auditBeforeFailure, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
    }

    /** Verifies failed packing, missing references, entity isolation, search bounds and wave cancellation. */
    @Test
    void invalidReferencesPackingAndCancellationBoundaries() {
        long waveId = fulfillment.createPickWave(ADMIN, 1, "FF-CANCEL-WAVE-" + suffix, orderId,
                List.of(firstReservationId));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.createPickWave(ADMIN, 1, "FF-ENTITY-LEAK-" + suffix, 99999,
                        List.of(firstReservationId)));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.searchPickWaves(VIEWER, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.searchShipments(VIEWER, 1, "", null, 0, 101));
        fulfillment.cancelPickWave(ADMIN, 1, waveId, "Order re-planned.");
        fulfillment.cancelPickWave(ADMIN, 1, waveId, "Order re-planned.");
        assertEquals(PickWaveStatus.CANCELLED, fulfillment.pickWave(VIEWER, 1, waveId).status());
        assertEquals("RELEASED", inventory.reservation(ADMIN, 1,
                sales.reservations(ADMIN, 1, orderId).stream()
                        .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow()
                        .inventoryReservationId()).status());
        assertNotEquals(0, fulfillment.searchPickWaves(VIEWER, 1, "FF-CANCEL", null, 0, 10).total());
    }

    /** FF-WAVE-CANCEL-01: cancellation history, entity access and shipment state remain consistent on retries. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void waveCancellationIsEntityScopedIdempotentAndPreservesShipmentHistory() {
        long cancelledWave = fulfillment.createPickWave(ADMIN, 1, "FF-CANCEL-EVIDENCE-W-" + suffix,
                orderId, List.of(firstReservationId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history WHERE entity_id = 1 "
                + "AND document_type = 'PICK_WAVE' AND document_id = ?", Integer.class, cancelledWave));
        assertThrows(SecurityException.class,
                () -> fulfillment.cancelPickWave(VIEWER, 1, cancelledWave, "Viewer cannot cancel."));
        assertEquals(PickWaveStatus.DRAFT, fulfillment.pickWave(VIEWER, 1, cancelledWave).status());

        String otherCode = "FF-CANCEL-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other cancellation books", "GBP");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.pickWave(ADMIN, otherEntity, cancelledWave));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.cancelPickWave(ADMIN, otherEntity, cancelledWave, "Wrong entity."));
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class,
                () -> fulfillment.pickWave(VIEWER, otherEntity, cancelledWave));
        assertThrows(SecurityException.class,
                () -> fulfillment.cancelPickWave(VIEWER, otherEntity, cancelledWave, "Wrong entity."));

        fulfillment.releasePickWave(ADMIN, 1, cancelledWave);
        assertEquals(PickWaveStatus.OPEN, fulfillment.pickWave(VIEWER, 1, cancelledWave).status());
        InventoryBalance beforeCancellation = stockBalance();
        fulfillment.cancelPickWave(ADMIN, 1, cancelledWave, "Order re-planned.");
        assertEquals(PickWaveStatus.CANCELLED, fulfillment.pickWave(VIEWER, 1, cancelledWave).status());
        var releasedReservation = sales.reservations(VIEWER, 1, orderId).stream()
                .filter(row -> row.id() == firstReservationId).findFirst().orElseThrow();
        assertEquals("RELEASED", releasedReservation.status());
        assertEquals("RELEASED", inventory.reservation(VIEWER, 1,
                releasedReservation.inventoryReservationId()).status());
        assertEquals(List.of("DRAFT", "OPEN", "CANCELLED"), jdbc.queryForList("SELECT to_status "
                + "FROM fulfillment_document_history WHERE entity_id = 1 AND document_type = 'PICK_WAVE' "
                + "AND document_id = ? ORDER BY occurred_at, id", String.class, cancelledWave));
        assertEquals("OPEN", jdbc.queryForObject("SELECT from_status FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'PICK_WAVE' AND document_id = ? "
                + "AND to_status = 'CANCELLED'", String.class, cancelledWave));
        assertEquals("admin", jdbc.queryForObject("SELECT actor_id FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'PICK_WAVE' AND document_id = ? "
                + "AND to_status = 'CANCELLED'", String.class, cancelledWave));
        assertEquals("Order re-planned.", jdbc.queryForObject("SELECT detail FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'PICK_WAVE' AND document_id = ? "
                + "AND to_status = 'CANCELLED'", String.class, cancelledWave));
        InventoryBalance afterCancellation = stockBalance();
        assertEquals(beforeCancellation.onHand(), afterCancellation.onHand());
        assertEquals(beforeCancellation.reserved().subtract(BigDecimal.ONE.setScale(6)), afterCancellation.reserved());

        int historyAfterCancellation = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'PICK_WAVE' AND document_id = ?",
                Integer.class, cancelledWave);
        int auditAfterCancellation = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        fulfillment.cancelPickWave(ADMIN, 1, cancelledWave, "Order re-planned.");
        assertEquals(historyAfterCancellation, jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_document_history "
                + "WHERE entity_id = 1 AND document_type = 'PICK_WAVE' AND document_id = ?",
                Integer.class, cancelledWave));
        assertEquals(auditAfterCancellation, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createShipment(ADMIN, 1,
                "FF-CANCELLED-SHIP-" + suffix, cancelledWave, "Receiving desk", "10 Example Street",
                "Bonn", "53111", "DE"));
        assertEquals(0, fulfillment.searchShipments(VIEWER, 1, "FF-CANCELLED-SHIP-" + suffix,
                null, 0, 10).total());

        long pickedWave = fulfillment.createPickWave(ADMIN, 1, "FF-CANCEL-SHIP-W-" + suffix,
                orderId, List.of(secondReservationId));
        fulfillment.releasePickWave(ADMIN, 1, pickedWave);
        fulfillment.recordPick(ADMIN, 1, pickedWave, 1, BigDecimal.ONE);
        long shipmentId = openPackedShipment(pickedWave, "FF-CANCEL-SHIP-" + suffix);
        var packedShipment = fulfillment.shipment(VIEWER, 1, shipmentId);
        assertEquals(List.of("PACKING", "PACKED"), packedShipment.history().stream()
                .map(event -> event.toStatus()).toList());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.cancelPickWave(ADMIN, 1, pickedWave, "Already picked."));
        assertEquals(PickWaveStatus.PICKED, fulfillment.pickWave(VIEWER, 1, pickedWave).status());
        assertEquals(packedShipment, fulfillment.shipment(VIEWER, 1, shipmentId));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.shipment(ADMIN, otherEntity, shipmentId));
        assertThrows(SecurityException.class, () -> fulfillment.shipment(VIEWER, otherEntity, shipmentId));

        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        fulfillment.dispatchShipment(ADMIN, 1, shipmentId);
        var dispatchedShipment = fulfillment.shipment(VIEWER, 1, shipmentId);
        assertEquals("IN_TRANSIT", dispatchedShipment.status());
        assertEquals(List.of("PACKING", "PACKED", "CONFIRMED", "IN_TRANSIT"),
                dispatchedShipment.history().stream().map(event -> event.toStatus()).toList());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.cancelPickWave(ADMIN, 1, pickedWave, "Already dispatched."));
        assertEquals(dispatchedShipment, fulfillment.shipment(VIEWER, 1, shipmentId));
    }

    /** FF-RETURN-VALID-01: malformed null payloads reject with a business error and preserve retry eligibility. */
    @ParameterizedTest
    @ValueSource(strings = {"LIST", "LINE"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void returnNullPayloadsRejectAtomicallyAndAllowCorrectedReference(String invalid) {
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-NULL-W-" + suffix, orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        long shipment = openPackedShipment(wave, "FF-NULL-S-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        long authorization = sales.requestReturn(ADMIN, 1, orderId, "FF-NULL-A-" + suffix,
                "FF-NULL-SOURCE-" + suffix, "Unused component", List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved");
        var approved = sales.returnAuthorization(ADMIN, 1, authorization);
        var stock = stockBalance();
        var shipmentEffects = fulfillment.shipmentStockEffects(VIEWER, 1, shipment);
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        String reference = "FF-NULL-R-" + suffix;
        List<ReturnLineRequest> payload = invalid.equals("LIST") ? null : java.util.Collections.singletonList(null);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.receiveReturn(ADMIN, 1, reference, authorization, payload));
        assertEquals(approved, sales.returnAuthorization(ADMIN, 1, authorization));
        assertEquals(stock, stockBalance());
        assertEquals(shipmentEffects, fulfillment.shipmentStockEffects(VIEWER, 1, shipment));
        assertEquals(0, fulfillment.searchReturns(VIEWER, 1, reference, null, 0, 10).total());
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        long returned = fulfillment.receiveReturn(ADMIN, 1, reference, authorization,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        assertEquals(returned, fulfillment.receiveReturn(ADMIN, 1, reference, authorization,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.250000")))));
        assertEquals("QUARANTINED", fulfillment.returnDocument(VIEWER, 1, returned).status());
        assertEquals(stock, stockBalance());
        assertTrue(fulfillment.returnStockEffects(VIEWER, 1, returned).isEmpty());
    }

    /** FF-WAVE-VALID-01: invalid selections and partial picks never change stock or release reservations. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void waveSelectionAndPickingBoundariesPreserveReservations() {
        var stock = stockBalance();
        for (List<Long> ids : java.util.Arrays.<List<Long>>asList(null, List.of(),
                java.util.Collections.singletonList(null), List.of(0L), List.of(-1L),
                List.of(firstReservationId, firstReservationId),
                java.util.stream.LongStream.range(1, 27).boxed().toList(), List.of(firstReservationId, Long.MAX_VALUE))) {
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.createPickWave(ADMIN, 1, "FF-WBOUND-" + suffix, orderId, ids));
        }
        assertEquals(0, fulfillment.searchPickWaves(VIEWER, 1, "FF-WBOUND-" + suffix, null, 0, 100).total());
        assertEquals(stock, stockBalance());
        for (String ref : java.util.Arrays.asList(null, " ", "X".repeat(41), "bad ref")) {
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.createPickWave(ADMIN, 1, ref, orderId, List.of(firstReservationId)));
        }
        long draftOrder = sales.createOrder(ADMIN, 1, "FF-WDRAFT-" + suffix, accountId, priceBookId, DATE,
                "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createPickWave(ADMIN, 1,
                "FF-WDRAFT-" + suffix, draftOrder, List.of(firstReservationId)));
        long wave = fulfillment.createPickWave(ADMIN, 1, "FF-WBOUND-" + suffix, orderId,
                List.of(secondReservationId, firstReservationId));
        assertEquals(wave, fulfillment.createPickWave(ADMIN, 1, "FF-WBOUND-" + suffix, orderId,
                List.of(firstReservationId, secondReservationId)));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createPickWave(ADMIN, 1,
                "FF-WBOUND-" + suffix, orderId, List.of(firstReservationId)));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createPickWave(ADMIN, 1,
                "FF-WBOUND-OTHER-" + suffix, orderId, List.of(firstReservationId)));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createShipment(ADMIN, 1,
                "FF-WBOUND-S-" + suffix, wave, "Recipient", "Street", "City", "123", "DE"));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        var released = fulfillment.pickWave(VIEWER, 1, wave);
        fulfillment.releasePickWave(ADMIN, 1, wave);
        assertEquals(released, fulfillment.pickWave(VIEWER, 1, wave));
        for (BigDecimal quantity : java.util.Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"),
                new BigDecimal("0.0000001"), new BigDecimal("10000000000000"), new BigDecimal("0.5"), BigDecimal.TEN)) {
            assertThrows(IllegalArgumentException.class, () -> fulfillment.recordPick(ADMIN, 1, wave, 1, quantity));
        }
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.recordPick(ADMIN, 1, wave, 99, BigDecimal.ONE));
        assertEquals(released, fulfillment.pickWave(VIEWER, 1, wave));
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        assertEquals(PickWaveStatus.OPEN, fulfillment.pickWave(VIEWER, 1, wave).status());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.cancelPickWave(ADMIN, 1, wave, "Goods already picked"));
        fulfillment.recordPick(ADMIN, 1, wave, 2, BigDecimal.ONE);
        assertEquals(PickWaveStatus.PICKED, fulfillment.pickWave(VIEWER, 1, wave).status());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.cancelPickWave(ADMIN, 1, wave, "Goods already picked"));
        assertEquals(stock, stockBalance());
        assertTrue(sales.reservations(VIEWER, 1, orderId).stream().allMatch(row -> row.status().equals("ACTIVE")));
    }

    /** FF-PACK-VALID-01: split parcel contents reconcile exactly, corrections precede immutable packing. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void parcelContentCorrectionAndRateWeightRetriesPreservePhysicalStock() {
        long wave = pickedFirstWave("FF-PBOUND-W-");
        assertThrows(IllegalArgumentException.class, () -> fulfillment.createShipment(ADMIN, 1,
                "FF-PBOUND-S-" + suffix, wave, "Recipient", "Street", "City", "123", "1D"));
        long shipment = fulfillment.createShipment(ADMIN, 1, "FF-PBOUND-S-" + suffix, wave,
                "Recipient", "Street", "City", "123", "DE");
        var stock = stockBalance();
        assertThrows(IllegalArgumentException.class, () -> fulfillment.packingSlip(VIEWER, 1, shipment));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.markPacked(ADMIN, 1, shipment));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.simulateRates(ADMIN, 1, shipment, "FF-PBOUND-RATE-" + suffix));
        long first = fulfillment.createParcel(ADMIN, 1, shipment, "FF-PBOUND-P1-" + suffix, "Carton",
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
        long second = fulfillment.createParcel(ADMIN, 1, shipment, "FF-PBOUND-P2-" + suffix, "Carton",
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
        var initialRates = fulfillment.simulateRates(ADMIN, 1, shipment, "FF-PBOUND-RATE-" + suffix);
        assertEquals(new BigDecimal("4.40"), initialRates.getFirst().amount());
        long third = fulfillment.createParcel(ADMIN, 1, shipment, "FF-PBOUND-P3-" + suffix, "Carton",
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.simulateRates(ADMIN, 1, shipment, "FF-PBOUND-RATE-" + suffix));
        var rates = fulfillment.simulateRates(ADMIN, 1, shipment, "FF-PBOUND-NEW-" + suffix);
        assertEquals(new BigDecimal("5.35"), rates.getFirst().amount());
        fulfillment.addParcelLine(ADMIN, 1, shipment, first, 1, new BigDecimal("0.4"));
        fulfillment.addParcelLine(ADMIN, 1, shipment, second, 1, new BigDecimal("0.6"));
        var allocated = fulfillment.shipment(VIEWER, 1, shipment);
        for (Runnable action : List.<Runnable>of(
                () -> fulfillment.addParcelLine(ADMIN, 1, shipment, first, 1, new BigDecimal("0.5")),
                () -> fulfillment.addParcelLine(ADMIN, 1, shipment, third, 1, new BigDecimal("0.1")),
                () -> fulfillment.addParcelLine(ADMIN, 1, shipment, Long.MAX_VALUE, 1, BigDecimal.ONE),
                () -> fulfillment.addParcelLine(ADMIN, 1, shipment, third, 99, BigDecimal.ONE))) {
            assertThrows(IllegalArgumentException.class, action::run);
        }
        assertEquals(allocated, fulfillment.shipment(VIEWER, 1, shipment));
        fulfillment.selectRate(ADMIN, 1, shipment, rates.getFirst().id());
        fulfillment.removeParcelLine(ADMIN, 1, shipment, first, 1);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.removeParcelLine(ADMIN, 1, shipment, first, 1));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.markPacked(ADMIN, 1, shipment));
        fulfillment.addParcelLine(ADMIN, 1, shipment, first, 1, new BigDecimal("0.4"));
        fulfillment.markPacked(ADMIN, 1, shipment);
        var packed = fulfillment.packingSlip(VIEWER, 1, shipment);
        fulfillment.markPacked(ADMIN, 1, shipment);
        for (Runnable action : List.<Runnable>of(
                () -> fulfillment.removeParcelLine(ADMIN, 1, shipment, first, 1),
                () -> fulfillment.addParcelLine(ADMIN, 1, shipment, first, 1, new BigDecimal("0.4")),
                () -> fulfillment.simulateRates(ADMIN, 1, shipment, "FF-FROZEN-" + suffix),
                () -> fulfillment.selectRate(ADMIN, 1, shipment, initialRates.getFirst().id()))) {
            assertThrows(IllegalArgumentException.class, action::run);
        }
        assertEquals(packed, fulfillment.packingSlip(VIEWER, 1, shipment));
        assertEquals(stock, stockBalance());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).isEmpty());
    }

    /** FF-TRACK-VALID-01: manual exceptions and tracking validation never reissue stock. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void manualExceptionAndDeliveryValidationPreserveShipmentIssue() {
        long wave = pickedFirstWave("FF-TBOUND-W-");
        long shipment = openPackedShipment(wave, "FF-TBOUND-S-" + suffix);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.openException(ADMIN, 1, shipment, "ADDRESS", "Carrier query"));
        assertThrows(SecurityException.class, () -> fulfillment.confirmShipment(null, 1, shipment));
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        fulfillment.dispatchShipment(ADMIN, 1, shipment);
        var stock = stockBalance();
        var effects = fulfillment.shipmentStockEffects(VIEWER, 1, shipment);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.openException(ADMIN, 1, shipment, "bad type", "Carrier query"));
        long exception = fulfillment.openException(ADMIN, 1, shipment, " address ", "Carrier query");
        var waiting = fulfillment.shipment(VIEWER, 1, shipment);
        assertEquals("EXCEPTION", waiting.status());
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.resolveException(ADMIN, 1, exception, null, "Missing decision"));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.CLOSE, " "));
        assertEquals(waiting, fulfillment.shipment(VIEWER, 1, shipment));
        fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.CLOSE, "Address confirmed");
        Instant at = DATE.atStartOfDay().toInstant(ZoneOffset.UTC);
        fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TMOVE-" + suffix,
                TrackingEventType.IN_TRANSIT, at, "Moving through carrier depot", null, null);
        fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TEXCEPTION-" + suffix,
                TrackingEventType.EXCEPTION, at.plusSeconds(1), "Carrier inspection", null, null);
        long carrierException = fulfillment.searchExceptions(VIEWER, 1, true, 0, 10).entries().getFirst().id();
        fulfillment.resolveException(ADMIN, 1, carrierException, ExceptionResolution.REDELIVER, "Inspection complete");
        var resolved = fulfillment.shipment(VIEWER, 1, shipment);
        fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.CLOSE, "Address confirmed");
        assertEquals(resolved, fulfillment.shipment(VIEWER, 1, shipment));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.resolveException(ADMIN, 1, exception, ExceptionResolution.REDELIVER, "Address confirmed"));
        for (Runnable action : List.<Runnable>of(
                () -> fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TBAD-" + suffix, null, at, "Event", null, null),
                () -> fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TBAD-" + suffix, TrackingEventType.IN_TRANSIT, null, "Event", null, null),
                () -> fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TBAD-" + suffix, TrackingEventType.DELIVERED, at, "Event", null, "POD"),
                () -> fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TBAD-" + suffix, TrackingEventType.DELIVERED, at, "Event", "Recipient", null),
                () -> fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TBAD-" + suffix, TrackingEventType.IN_TRANSIT, at, "Event", "X".repeat(121), null))) {
            assertThrows(IllegalArgumentException.class, action::run);
        }
        assertEquals(resolved, fulfillment.shipment(VIEWER, 1, shipment));
        long delivered = fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TGOOD-" + suffix,
                TrackingEventType.DELIVERED, at, "Delivery complete", "Receiving", "POD");
        assertEquals(delivered, fulfillment.recordTrackingEvent(ADMIN, 1, shipment, "FF-TGOOD-" + suffix,
                TrackingEventType.DELIVERED, at, "Delivery complete", "Receiving", "POD"));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.openException(ADMIN, 1, shipment, "ADDRESS", "Already delivered"));
        assertEquals("DELIVERED", fulfillment.shipment(VIEWER, 1, shipment).status());
        assertEquals(stock, stockBalance());
        assertEquals(effects, fulfillment.shipmentStockEffects(VIEWER, 1, shipment));
    }

    /** FF-RETURN-VALID-02: malformed quantities and closed inspections cannot alter physical genealogy. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void returnPayloadInspectionAndDispositionBoundariesPreserveGenealogy() {
        long wave = pickedFirstWave("FF-RBOUND-W-");
        long shipment = openPackedShipment(wave, "FF-RBOUND-S-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        long authorization = sales.requestReturn(ADMIN, 1, orderId, "FF-RBOUND-A-" + suffix,
                "FF-RBOUND-KEY-" + suffix, "Unused component", List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved");
        var stock = stockBalance();
        var valid = new ReturnLineRequest(1, new BigDecimal("0.25"));
        String reference = "FF-RBOUND-R-" + suffix;
        for (List<ReturnLineRequest> payload : List.of(List.<ReturnLineRequest>of(), List.of(valid, valid),
                List.of(new ReturnLineRequest(0, BigDecimal.ONE)), List.of(new ReturnLineRequest(2, BigDecimal.ONE)),
                List.of(new ReturnLineRequest(1, new BigDecimal("1.01"))),
                java.util.stream.IntStream.range(1, 27).mapToObj(n -> new ReturnLineRequest(n, BigDecimal.ONE)).toList())) {
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.receiveReturn(ADMIN, 1, reference, authorization, payload));
        }
        assertEquals(0, fulfillment.searchReturns(VIEWER, 1, reference, null, 0, 100).total());
        long returned = fulfillment.receiveReturn(ADMIN, 1, reference, authorization, List.of(valid));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.receiveReturn(ADMIN, 1, reference,
                authorization, List.of(new ReturnLineRequest(1, new BigDecimal("0.5")))));
        var quarantine = fulfillment.returnDocument(VIEWER, 1, returned);
        for (ReturnCondition condition : java.util.Arrays.asList(null, ReturnCondition.PENDING)) {
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.inspectReturnLine(ADMIN, 1, returned, 1, condition, "Inspection"));
        }
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.inspectReturnLine(ADMIN, 1, returned, 99, ReturnCondition.RESTOCKABLE, "Inspection"));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.postReturnDisposition(ADMIN, 1, returned, binId, null));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.postReturnDisposition(ADMIN, 1, returned, binId, DATE));
        assertEquals(quarantine, fulfillment.returnDocument(VIEWER, 1, returned));
        fulfillment.inspectReturnLine(ADMIN, 1, returned, 1, ReturnCondition.RESTOCKABLE, "Sealed box");
        var inspected = fulfillment.returnDocument(VIEWER, 1, returned);
        fulfillment.inspectReturnLine(ADMIN, 1, returned, 1, ReturnCondition.RESTOCKABLE, "Sealed box");
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.inspectReturnLine(ADMIN, 1, returned, 1, ReturnCondition.DAMAGED, "Sealed box"));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.inspectReturnLine(ADMIN, 1, returned, 1, ReturnCondition.RESTOCKABLE, "Changed notes"));
        assertEquals(inspected, fulfillment.returnDocument(VIEWER, 1, returned));
        assertEquals(stock, stockBalance());
        fulfillment.postReturnDisposition(ADMIN, 1, returned, binId, DATE);
        var effects = fulfillment.returnStockEffects(VIEWER, 1, returned);
        assertEquals(new BigDecimal("0.250000"), effects.getFirst().stockQuantityChange());
        assertEquals(new BigDecimal("5.00"), effects.getFirst().stockValueChange());
        assertEquals(fulfillment.shipmentStockEffects(VIEWER, 1, shipment).getFirst().inventoryMovementId(),
                effects.getFirst().sourceIssueMovementId());
        fulfillment.postReturnDisposition(ADMIN, 1, returned, binId, DATE);
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.postReturnDisposition(ADMIN, 1, returned, binId, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> fulfillment.postReturnDisposition(ADMIN, 1, returned, Long.MAX_VALUE, DATE));
        assertEquals(effects, fulfillment.returnStockEffects(VIEWER, 1, returned));
        assertEquals(stock.onHand().add(new BigDecimal("0.250000")), stockBalance().onHand());
    }

    /** Fully picks one reserved unit without issuing stock, for public packing/tracking/return tests. */
    private long pickedFirstWave(String prefix) {
        long wave = fulfillment.createPickWave(ADMIN, 1, prefix + suffix, orderId, List.of(firstReservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        return wave;
    }

    /** FF-READ-VALID-01: each public result family handles exact page arithmetic and entity-scoped snapshots. */
    @ParameterizedTest
    @ValueSource(strings = {"WAVES", "SHIPMENTS", "RETURNS", "EXCEPTIONS"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void publicReadBoundsAndMaximumOffsetNeverInventAnotherPage(String family) {
        long wave = pickedFirstWave("FF-READ-W-");
        long secondWave = fulfillment.createPickWave(ADMIN, 1, "FF-READ-W2-" + suffix, orderId, List.of(secondReservationId));
        long shipment = openPackedShipment(wave, "FF-READ-S-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        fulfillment.dispatchShipment(ADMIN, 1, shipment);
        fulfillment.openException(ADMIN, 1, shipment, "ADDRESS", "Checking destination");
        long authorization = sales.requestReturn(ADMIN, 1, orderId, "FF-READ-A-" + suffix,
                "FF-READ-KEY-" + suffix, "Unused component", List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, authorization, true, "Approved");
        long returned = fulfillment.receiveReturn(ADMIN, 1, "FF-READ-R-" + suffix, authorization,
                List.of(new ReturnLineRequest(1, new BigDecimal("0.25"))));
        String otherCode = "FF-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other fulfillment books", "GBP");
        long other = platform.legalEntities(ADMIN).stream().filter(e -> e.code().equals(otherCode))
                .findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, other, false);
        java.util.function.Function<FulfillmentSearchInput, org.kitchensink.erp.fulfillment.api.FulfillmentPage<?>> search = switch (family) {
            case "WAVES" -> f -> fulfillment.searchPickWaves(f.actor(), f.entityId(), f.text(), null, f.page(), f.size());
            case "SHIPMENTS" -> f -> fulfillment.searchShipments(f.actor(), f.entityId(), f.text(), null, f.page(), f.size());
            case "RETURNS" -> f -> fulfillment.searchReturns(f.actor(), f.entityId(), f.text(), null, f.page(), f.size());
            case "EXCEPTIONS" -> f -> fulfillment.searchExceptions(f.actor(), f.entityId(), false, f.page(), f.size());
            default -> throw new IllegalArgumentException("Unknown test family");
        };
        long expected = family.equals("WAVES") ? 2 : 1;
        var first = search.apply(new FulfillmentSearchInput(VIEWER, 1, null, 0, 1));
        assertEquals(expected, first.total());
        assertEquals(1, first.entries().size());
        assertEquals(expected > 1, first.hasNext());
        assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
        var afterLast = search.apply(new FulfillmentSearchInput(ADMIN, 1, "", (int) expected, 1));
        assertEquals(expected, afterLast.total());
        assertTrue(afterLast.entries().isEmpty());
        assertFalse(afterLast.hasNext());
        var maximum = search.apply(new FulfillmentSearchInput(ADMIN, 1, "", Integer.MAX_VALUE, 1));
        assertEquals(expected, maximum.total());
        assertTrue(maximum.entries().isEmpty());
        assertFalse(maximum.hasNext());
        for (FulfillmentSearchInput input : List.of(new FulfillmentSearchInput(ADMIN, 1, "", -1, 1),
                new FulfillmentSearchInput(ADMIN, 1, "", 0, 0), new FulfillmentSearchInput(ADMIN, 1, "", 0, 101),
                new FulfillmentSearchInput(ADMIN, 1, "", Integer.MAX_VALUE, 100))) {
            assertThrows(IllegalArgumentException.class, () -> search.apply(input));
        }
        if (!family.equals("EXCEPTIONS")) {
            assertThrows(IllegalArgumentException.class,
                    () -> search.apply(new FulfillmentSearchInput(ADMIN, 1, "X".repeat(81), 0, 100)));
            for (String text : List.of("%", "_", "X".repeat(80))) {
                assertEquals(0, search.apply(new FulfillmentSearchInput(ADMIN, 1, text, 0, 100)).total());
            }
        }
        assertEquals(0, search.apply(new FulfillmentSearchInput(ADMIN, other, "", 0, 100)).total());
        assertThrows(SecurityException.class,
                () -> search.apply(new FulfillmentSearchInput(VIEWER, other, "", 0, 10)));
        assertThrows(SecurityException.class,
                () -> search.apply(new FulfillmentSearchInput(null, 1, "", 0, 10)));
        assertEquals(List.of(fulfillment.pickWave(VIEWER, 1, secondWave)),
                fulfillment.searchPickWaves(VIEWER, 1, "FF-READ", PickWaveStatus.DRAFT, 0, 10).entries());
        assertEquals(List.of(fulfillment.shipment(VIEWER, 1, shipment)),
                fulfillment.searchShipments(VIEWER, 1, "FF-READ", ShipmentStatus.EXCEPTION, 0, 10).entries());
        assertEquals(List.of(fulfillment.returnDocument(VIEWER, 1, returned)),
                fulfillment.searchReturns(VIEWER, 1, "FF-READ", "QUARANTINED", 0, 10).entries());
        for (java.util.function.LongConsumer read : List.<java.util.function.LongConsumer>of(
                entity -> fulfillment.pickWave(ADMIN, entity, wave),
                entity -> fulfillment.shipment(ADMIN, entity, shipment),
                entity -> fulfillment.packingSlip(ADMIN, entity, shipment),
                entity -> fulfillment.returnDocument(ADMIN, entity, returned),
                entity -> fulfillment.shipmentStockEffects(ADMIN, entity, shipment),
                entity -> fulfillment.returnStockEffects(ADMIN, entity, returned))) {
            assertThrows(IllegalArgumentException.class, () -> read.accept(other));
        }
        var snapshot = fulfillment.shipment(VIEWER, 1, shipment);
        assertThrows(UnsupportedOperationException.class, snapshot.history()::clear);
        assertThrows(UnsupportedOperationException.class, snapshot.parcels()::clear);
        assertEquals(new BigDecimal("1.000000"), fulfillment.shipmentStockEffects(VIEWER, 1, shipment)
                .getFirst().quantity());
        assertTrue(fulfillment.returnStockEffects(VIEWER, 1, returned).isEmpty());
    }

    /** FUL-DELIVERY-EVIDENCE-01: only proof-backed lines are returned with Sales/Inventory snapshots and stable pages. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void deliveredEvidenceRequiresProofAndPreservesBackdatedSnapshotPages() {
        long lotSku = createTraceSku("FF-TRACE-LOT-SKU-" + suffix, "Trace lot product", TrackingPolicy.LOT, "TL");
        long serialSku = createTraceSku("FF-TRACE-SERIAL-SKU-" + suffix,
                "Trace serial product", TrackingPolicy.SERIAL, "TS");
        String lotCode = "FF-TRACE-LOT-" + suffix;
        String serialCode = "FF-TRACE-SERIAL-" + suffix;
        long lotReceipt = inventory.createReceipt(ADMIN, 1, "TL-RC-" + suffix, binId, DATE,
                "Trace lot stock", List.of(new StockItemRequest(lotSku, new BigDecimal("4"), "EA",
                        new BigDecimal("20.00"), lotCode, DATE.plusDays(90), List.of(), "Trace lot")));
        inventory.postReceipt(ADMIN, 1, lotReceipt);
        long serialReceipt = inventory.createReceipt(ADMIN, 1, "TS-RC-" + suffix, binId, DATE,
                "Trace serial stock", List.of(new StockItemRequest(serialSku, BigDecimal.ONE, "EA",
                        new BigDecimal("30.00"), null, null, List.of(serialCode), "Trace serial")));
        inventory.postReceipt(ADMIN, 1, serialReceipt);
        String undeliveredLotCode = "FF-TRACE-UND-" + suffix;
        long undeliveredReceipt = inventory.createReceipt(ADMIN, 1, "TU-RC-" + suffix, binId, DATE,
                "Undelivered trace lot", List.of(new StockItemRequest(lotSku, BigDecimal.ONE, "EA",
                        new BigDecimal("20.00"), undeliveredLotCode, DATE.plusDays(90), List.of(), "Undelivered lot")));
        inventory.postReceipt(ADMIN, 1, undeliveredReceipt);

        long lotOrder = createTraceOrder("TL-ORD-" + suffix, lotSku, new BigDecimal("4"));
        long lotReservationOne = reserveTraceLine(lotOrder, "TL-RS1-" + suffix, lotCode, null);
        long lotReservationTwo = reserveTraceLine(lotOrder, "TL-RS2-" + suffix, lotCode, null);
        long lotReservationThree = reserveTraceLine(lotOrder, "TL-RS3-" + suffix, lotCode, null);
        long lotReservationFour = reserveTraceLine(lotOrder, "TL-RS4-" + suffix, lotCode, null);

        long firstShipment = createTraceShipment(lotOrder, lotReservationOne, "FF-TRACE-LOT-SHIP-1-" + suffix);
        fulfillAndDeliver(firstShipment, "FF-TRACE-LOT-EVENT-1-" + suffix,
                "FF-TRACE-LOT-POD-1-" + suffix, TRACE_TIME);
        long secondShipment = createTraceShipment(lotOrder, lotReservationTwo, "FF-TRACE-LOT-SHIP-2-" + suffix);
        long secondEvent = fulfillAndDeliver(secondShipment, "FF-TRACE-LOT-EVENT-2-" + suffix,
                "FF-TRACE-LOT-POD-2-" + suffix, TRACE_TIME);
        long confirmedOnlyShipment = createTraceShipment(lotOrder, lotReservationThree,
                "FF-TRACE-LOT-CONFIRMED-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, confirmedOnlyShipment);
        long inTransitShipment = createTraceShipment(lotOrder, lotReservationFour,
                "FF-TRACE-LOT-TRANSIT-" + suffix);
        fulfillment.confirmShipment(ADMIN, 1, inTransitShipment);
        fulfillment.dispatchShipment(ADMIN, 1, inTransitShipment);

        long serialOrder = createTraceOrder("TS-ORD-" + suffix, serialSku, BigDecimal.ONE);
        long serialReservation = reserveTraceLine(serialOrder, "TS-RS-" + suffix,
                null, serialCode);
        long serialShipment = createTraceShipment(serialOrder, serialReservation,
                "FF-TRACE-SERIAL-SHIP-" + suffix);
        fulfillAndDeliver(serialShipment, "FF-TRACE-SERIAL-EVENT-" + suffix,
                "FF-TRACE-SERIAL-POD-" + suffix, TRACE_TIME);

        var lotOrderSnapshot = sales.order(VIEWER, 1, lotOrder);
        var snapshot = fulfillment.openDeliveredEvidenceSnapshot(VIEWER, 1, TRACE_TIME.plusSeconds(3600));
        var firstPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 0, 1);
        assertEquals(2, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, firstPage.completeness());
        var secondEvidence = firstPage.entries().getFirst();
        assertEquals(secondShipment, secondEvidence.shipmentId());
        assertEquals(secondEvent, secondEvidence.deliveryEventId());
        assertEquals(ShipmentStatus.DELIVERED, secondEvidence.shipmentStatus());
        assertEquals(lotOrder, secondEvidence.salesOrderId());
        assertEquals(lotOrderSnapshot.reference(), secondEvidence.salesOrderReference());
        assertEquals(lotOrderSnapshot.accountId(), secondEvidence.customerAccountId());
        assertEquals(lotOrderSnapshot.accountName(), secondEvidence.customerAccountName());
        assertEquals(lotSku, secondEvidence.skuId());
        assertEquals(lotCode, secondEvidence.batchCode());
        assertNull(secondEvidence.serialCode());
        assertEquals(new BigDecimal("1.000000"), secondEvidence.quantity());
        assertEquals("Warehouse receiving", secondEvidence.recipientName());
        assertEquals("FF-TRACE-LOT-POD-2-" + suffix, secondEvidence.proofReference());
        var sourceMovement = inventory.movement(VIEWER, 1, secondEvidence.inventoryMovementId());
        var sourceLine = sourceMovement.lines().stream()
                .filter(line -> line.lineNumber() == secondEvidence.inventoryMovementLineNumber())
                .findFirst().orElseThrow();
        assertEquals(lotSku, sourceLine.skuId());
        assertEquals(lotCode, sourceLine.batchCode());
        assertEquals(1, secondEvidence.salesLineNumber());
        assertFalse(firstPage.entries().stream().anyMatch(row -> row.shipmentId() == confirmedOnlyShipment
                || row.shipmentId() == inTransitShipment));
        var noDeliveryPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, undeliveredLotCode, null,
                snapshot.snapshotToken(), 0, 10);
        assertEquals(0, noDeliveryPage.total());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, noDeliveryPage.completeness());
        assertTrue(noDeliveryPage.entries().isEmpty());

        var secondPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 1, 1);
        assertEquals(2, secondPage.total());
        assertFalse(secondPage.hasNext());
        assertEquals(firstShipment, secondPage.entries().getFirst().shipmentId());
        assertEquals(firstPage, fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 0, 1));
        var finalAllowedPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 1000, 1);
        assertFalse(finalAllowedPage.hasNext());
        assertTrue(finalAllowedPage.entries().isEmpty());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, finalAllowedPage.completeness());

        Instant lateBackdatedTime = TRACE_TIME.minusSeconds(300);
        long lateEvent = fulfillment.recordTrackingEvent(ADMIN, 1, inTransitShipment,
                "FF-TRACE-LOT-EVENT-LATE-" + suffix, TrackingEventType.DELIVERED, lateBackdatedTime,
                "Delivered after the snapshot", "Warehouse receiving", "FF-TRACE-LOT-POD-LATE-" + suffix);
        assertEquals(firstPage, fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 0, 1));
        assertEquals(secondPage, fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                snapshot.snapshotToken(), 1, 1));
        var laterSnapshot = fulfillment.openDeliveredEvidenceSnapshot(VIEWER, 1, TRACE_TIME.plusSeconds(7200));
        var laterPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, lotSku, lotCode, null,
                laterSnapshot.snapshotToken(), 0, 1);
        assertEquals(3, laterPage.total());
        assertEquals(lateEvent, laterPage.entries().getFirst().deliveryEventId());
        Instant persistedDeliveryTime = fulfillment.shipment(VIEWER, 1, inTransitShipment).events().stream()
                .filter(event -> event.id() == lateEvent).findFirst().orElseThrow().occurredAt();
        assertEquals(persistedDeliveryTime, laterPage.entries().getFirst().deliveredAt());

        var serialPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, serialSku, serialCode, serialCode,
                snapshot.snapshotToken(), 0, 10);
        assertEquals(1, serialPage.total());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, serialPage.completeness());
        assertEquals(serialShipment, serialPage.entries().getFirst().shipmentId());
        assertEquals(serialCode, serialPage.entries().getFirst().batchCode());
        assertEquals(serialCode, serialPage.entries().getFirst().serialCode());
        var bulkPage = fulfillment.searchDeliveredEvidence(VIEWER, 1, skuId, "@BULK", null,
                snapshot.snapshotToken(), 0, 10);
        assertEquals(DeliveredEvidenceCompleteness.UNTRACEABLE, bulkPage.completeness());
        assertTrue(bulkPage.entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchDeliveredEvidence(VIEWER, 1,
                lotSku, "MISSING-LOT", null, snapshot.snapshotToken(), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchDeliveredEvidence(VIEWER, 1,
                lotSku, lotCode, "NOT-A-SERIAL", snapshot.snapshotToken(), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchDeliveredEvidence(VIEWER, 1,
                lotSku, lotCode, null, snapshot.snapshotToken(), 1001, 1));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchDeliveredEvidence(VIEWER, 1,
                lotSku, lotCode, null, "invalid-token", 0, 1));

        String otherCode = "FF-TRACE-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other trace books", "GBP");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(otherCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(IllegalArgumentException.class, () -> fulfillment.searchDeliveredEvidence(ADMIN, otherEntity,
                lotSku, lotCode, null, snapshot.snapshotToken(), 0, 10));
        assertThrows(SecurityException.class, () -> fulfillment.searchDeliveredEvidence(VIEWER, otherEntity,
                lotSku, lotCode, null, snapshot.snapshotToken(), 0, 10));
    }

    private long createTraceSku(String skuCode, String name, TrackingPolicy policy, String prefix) {
        String family = "FF-TR-" + prefix + "-F-" + suffix;
        String category = "FF-TR-" + prefix + "-C-" + suffix;
        catalog.createFamily(ADMIN, 1, family, name + " family");
        catalog.createCategory(ADMIN, 1, category, name + " category", null);
        long sku = catalog.createProduct(ADMIN, 1, skuCode, name, family, category,
                "EA", policy, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.ACTIVE);
        long taxCategory = jdbc.queryForObject("SELECT id FROM pricing_tax_category "
                + "WHERE entity_id = 1 AND code = 'STANDARD'", Long.class);
        jdbc.update("INSERT INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, "
                        + "tax_category_id) VALUES (1, ?, ?, 100.00, ?)",
                priceBookId, sku, taxCategory);
        return sku;
    }

    private long createTraceOrder(String reference, long skuId, BigDecimal quantity) {
        long order = sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, DATE,
                "DE", List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, order);
        return order;
    }

    private long reserveTraceLine(long orderId, String requestKey, String lotCode, String serialCode) {
        return sales.reserveLine(ADMIN, 1, orderId, 1, requestKey, BigDecimal.ONE,
                DATE, lotCode, serialCode);
    }

    private long createTraceShipment(long orderId, long reservationId, String reference) {
        long wave = fulfillment.createPickWave(ADMIN, 1, reference + "-W", orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, BigDecimal.ONE);
        return openPackedShipment(wave, reference);
    }

    /** Waits until both confirmation callers are ready before releasing their shared start gate. */
    private static void awaitConfirmationStart(CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start concurrent shipment confirmations.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to start shipment confirmation.", ex);
        }
    }

    private long fulfillAndDeliver(long shipmentId, String eventKey, String proofReference, Instant deliveredAt) {
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        fulfillment.dispatchShipment(ADMIN, 1, shipmentId);
        return fulfillment.recordTrackingEvent(ADMIN, 1, shipmentId, eventKey, TrackingEventType.DELIVERED,
                deliveredAt, "Delivered to receiving", "Warehouse receiving", proofReference);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedFulfillmentClockConfiguration {
        @Bean
        @Primary
        @Qualifier("fulfillmentClock")
        Clock fixedFulfillmentClock() {
            return Clock.fixed(TRACE_TIME, ZoneOffset.UTC);
        }
    }

    /** Test-only common filters keep assertions at the four public search contracts. */
    private record FulfillmentSearchInput(Actor actor, long entityId, String text, int page, int size) {}

    private long openPackedShipment(long waveId, String reference) {
        long shipmentId = fulfillment.createShipment(ADMIN, 1, reference, waveId, "Receiving desk",
                "10 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, 1, shipmentId, reference + "-P1", "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, BigDecimal.ONE);
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, BigDecimal.ONE);
        List<org.kitchensink.erp.fulfillment.api.ShippingRate> rates =
                fulfillment.simulateRates(ADMIN, 1, shipmentId, "FF-RATE-" + reference);
        assertEquals(3, rates.size());
        assertEquals(rates, fulfillment.simulateRates(ADMIN, 1, shipmentId, "FF-RATE-" + reference));
        fulfillment.selectRate(ADMIN, 1, shipmentId, rates.getLast().id());
        fulfillment.markPacked(ADMIN, 1, shipmentId);
        return shipmentId;
    }

    private InventoryBalance stockBalance() {
        return inventory.searchStock(ADMIN, 1, "FF-SKU-" + suffix, null, binId, 0, 10)
                .entries().getFirst();
    }
}
