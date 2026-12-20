// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.DeliveredEvidenceCompleteness;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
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
import org.springframework.test.annotation.Rollback;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Independently verifies delivered-proof retries through the public business APIs. */
@SpringBootTest(classes = FulfillmentTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:fulfillment_qa_delivery_retry;DB_CLOSE_DELAY=0",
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
@AutoConfigureMockMvc
@Import(FulfillmentQaDeliveredEvidenceRetryTest.FixedClockConfiguration.class)
@Transactional
@Rollback
class FulfillmentQaDeliveredEvidenceRetryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant CLOCK_TIME = Instant.parse("2100-06-15T12:00:00Z");
    private static final Instant DELIVERED_AT = CLOCK_TIME.plusSeconds(300);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PlatformService platform;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private FulfillmentService fulfillment;
    @Autowired private MockMvc mvc;

    private long entityId;
    private long accountId;
    private long skuId;
    private long salesOrderId;
    private long shipmentId;
    private String suffix;
    private String customerName;
    private String unitCode;
    private String lotCode;

    /** Creates a real lot-tracked receipt, reservation and packed shipment through public APIs. */
    @BeforeEach
    void setUp() throws Exception {
        suffix = Integer.toString(RUN.incrementAndGet());
        entityId = platform.legalEntities(ADMIN).getFirst().id();
        customerName = "QA delivered customer " + suffix;
        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute("persona", "admin");
        adminSession.setAttribute("entityId", entityId);
        var accountResponse = mvc.perform(post("/crm/accounts/create").session(adminSession)
                        .param("reference", "QA-DELIVERY-CUSTOMER-" + suffix)
                        .param("name", customerName).param("type", "ORGANIZATION")
                        .param("customerIdentifier", "QA-DELIVERY-ID-" + suffix))
                .andExpect(status().is3xxRedirection()).andReturn();
        String accountLocation = accountResponse.getResponse().getRedirectedUrl();
        assertNotNull(accountLocation);
        accountId = Long.parseLong(accountLocation.substring(accountLocation.lastIndexOf('/') + 1));
        mvc.perform(post("/crm/accounts/credit").session(adminSession)
                        .param("id", Long.toString(accountId)).param("status", "APPROVED"))
                .andExpect(status().is3xxRedirection());

        unitCode = "QEA" + suffix;
        String familyCode = "QAF" + suffix;
        String categoryCode = "QAC" + suffix;
        catalog.createUnit(ADMIN, entityId, unitCode, "QA each " + suffix, "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, familyCode, "QA delivered family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "QA delivered category " + suffix, null);
        skuId = catalog.createProduct(ADMIN, entityId, "QA-DELIVERY-SKU-" + suffix,
                "QA delivered lot " + suffix, familyCode, categoryCode, unitCode,
                TrackingPolicy.LOT, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);

        var bookResponse = mvc.perform(post("/pricing/books").session(adminSession)
                        .param("code", "QA-DELIVERY-BOOK-" + suffix)
                        .param("name", "QA delivered price book " + suffix)
                        .param("channel", "B2C").param("currency", "EUR").param("markupPercent", "0"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String bookMessage = (String) bookResponse.getFlashMap().get("message");
        assertNotNull(bookMessage);
        var bookIdMatcher = Pattern.compile("\\(ID (\\d+)\\)").matcher(bookMessage);
        assertTrue(bookIdMatcher.find());
        long priceBookId = Long.parseLong(bookIdMatcher.group(1));
        mvc.perform(post("/pricing/books/item").session(adminSession)
                        .param("priceBookId", Long.toString(priceBookId)).param("skuId", Long.toString(skuId))
                        .param("unitPrice", "100.00").param("taxCategoryCode", "STANDARD"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/pricing/books/status").session(adminSession)
                        .param("id", Long.toString(priceBookId)).param("status", "ACTIVE"))
                .andExpect(status().is3xxRedirection());

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA-DELIVERY-WH-" + suffix,
                "QA delivered warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "MAIN", "QA delivery bin " + suffix);
        lotCode = "QA-DELIVERY-LOT-" + suffix;
        long receiptId = inventory.createReceipt(ADMIN, entityId, "QA-RCV-" + suffix,
                binId, DATE, "QA delivered lot receipt " + suffix,
                List.of(new StockItemRequest(skuId, BigDecimal.ONE, unitCode, new BigDecimal("20.00"),
                        lotCode, DATE.plusDays(90), List.of(), "QA delivery lot")));
        inventory.postReceipt(ADMIN, entityId, receiptId);

        salesOrderId = sales.createOrder(ADMIN, entityId, "QA-DELIVERY-ORDER-" + suffix,
                accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, entityId, salesOrderId);
        long reservationId = sales.reserveLine(ADMIN, entityId, salesOrderId, 1,
                "QA-DELIVERY-RESERVATION-" + suffix, BigDecimal.ONE, DATE, lotCode, null);
        long waveId = fulfillment.createPickWave(ADMIN, entityId, "QA-DELIVERY-WAVE-" + suffix,
                salesOrderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, entityId, waveId);
        fulfillment.recordPick(ADMIN, entityId, waveId, 1, BigDecimal.ONE);
        shipmentId = fulfillment.createShipment(ADMIN, entityId, "QA-DELIVERY-SHIPMENT-" + suffix,
                waveId, "QA destination recipient", "1 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, entityId, shipmentId,
                "QA-DELIVERY-PARCEL-" + suffix, "Carton", BigDecimal.ONE,
                new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, entityId, shipmentId, parcelId, 1, BigDecimal.ONE);
        var rates = fulfillment.simulateRates(ADMIN, entityId, shipmentId, "QA-DELIVERY-RATE-" + suffix);
        fulfillment.selectRate(ADMIN, entityId, shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, entityId, shipmentId);
        fulfillment.confirmShipment(ADMIN, entityId, shipmentId);
        fulfillment.dispatchShipment(ADMIN, entityId, shipmentId);
    }

    /** A conflicting delivered-event retry adds no audit entry, event or evidence row. */
    @Test
    void conflictingDeliveredEventReplayPreservesOneProofBackedEvidenceRow() {
        var beforeDelivery = fulfillment.openDeliveredEvidenceSnapshot(VIEWER, entityId,
                DELIVERED_AT.plusSeconds(60));
        var emptyPage = fulfillment.searchDeliveredEvidence(VIEWER, entityId, skuId, lotCode, null,
                beforeDelivery.snapshotToken(), 0, 10);
        assertEquals(0, emptyPage.total());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, emptyPage.completeness());

        String carrierEventId = "QA-DELIVERY-EVENT-" + suffix;
        String detail = "Delivered to the QA receiving team";
        String recipient = "QA receiving team";
        String proofReference = "QA-POD-" + suffix;
        int auditBeforeEvent = platform.audit(ADMIN).size();
        long eventId = fulfillment.recordTrackingEvent(ADMIN, entityId, shipmentId, carrierEventId,
                TrackingEventType.DELIVERED, DELIVERED_AT, detail, recipient, proofReference);
        assertEquals(eventId, fulfillment.recordTrackingEvent(ADMIN, entityId, shipmentId, carrierEventId,
                TrackingEventType.DELIVERED, DELIVERED_AT, detail, recipient, proofReference));
        assertThrows(IllegalArgumentException.class, () -> fulfillment.recordTrackingEvent(ADMIN, entityId,
                shipmentId, carrierEventId, TrackingEventType.DELIVERED, DELIVERED_AT,
                detail, recipient, "QA-POD-CHANGED-" + suffix));
        assertEquals(auditBeforeEvent + 1, platform.audit(ADMIN).size());

        assertEquals(emptyPage, fulfillment.searchDeliveredEvidence(VIEWER, entityId, skuId, lotCode, null,
                beforeDelivery.snapshotToken(), 0, 10));
        var shipment = fulfillment.shipment(VIEWER, entityId, shipmentId);
        assertEquals("DELIVERED", shipment.status());
        assertEquals(1, shipment.events().stream().filter(event -> event.id() == eventId).count());

        var snapshot = fulfillment.openDeliveredEvidenceSnapshot(VIEWER, entityId,
                DELIVERED_AT.plusSeconds(60));
        var page = fulfillment.searchDeliveredEvidence(VIEWER, entityId, skuId, lotCode, null,
                snapshot.snapshotToken(), 0, 10);
        assertEquals(1, page.total());
        assertFalse(page.hasNext());
        assertEquals(DeliveredEvidenceCompleteness.COMPLETE, page.completeness());
        assertEquals(1, page.entries().size());

        var evidence = page.entries().getFirst();
        assertEquals(shipmentId, evidence.shipmentId());
        assertEquals(eventId, evidence.deliveryEventId());
        assertEquals(salesOrderId, evidence.salesOrderId());
        assertEquals(accountId, evidence.customerAccountId());
        assertEquals(customerName, evidence.customerAccountName());
        assertEquals(skuId, evidence.skuId());
        assertEquals(lotCode, evidence.batchCode());
        assertNull(evidence.serialCode());
        assertEquals(new BigDecimal("1.000000"), evidence.quantity());
        assertEquals(DELIVERED_AT, evidence.deliveredAt());
        assertEquals(recipient, evidence.recipientName());
        assertEquals(proofReference, evidence.proofReference());
        assertEquals(detail, evidence.deliveryDetail());

        var movement = inventory.movement(VIEWER, entityId, evidence.inventoryMovementId());
        var movementLine = movement.lines().stream()
                .filter(line -> line.lineNumber() == evidence.inventoryMovementLineNumber())
                .findFirst().orElseThrow();
        assertEquals(evidence.movementDate(), movement.movementDate());
        assertEquals(evidence.quantity(), movementLine.quantity());
        assertEquals(lotCode, movementLine.batchCode());
    }

    /** Supplies a fixed event time for deterministic delivery-evidence assertions. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        @Bean
        @Primary
        @Qualifier("fulfillmentClock")
        Clock fixedFulfillmentClock() {
            return Clock.fixed(CLOCK_TIME, ZoneOffset.UTC);
        }
    }
}