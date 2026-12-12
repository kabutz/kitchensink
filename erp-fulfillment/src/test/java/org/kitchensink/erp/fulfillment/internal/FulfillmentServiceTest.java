// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.ExceptionResolution;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
@Transactional
@Rollback
class FulfillmentServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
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

    /** FF-STOCK-01/02: public effects expose immutable signed costs and original issue genealogy. */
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

    /** A later reservation failure rolls back earlier Inventory issue and Sales reconciliation. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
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
