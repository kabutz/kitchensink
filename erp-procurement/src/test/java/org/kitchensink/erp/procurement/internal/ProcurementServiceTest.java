// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementRequestLine;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.SupplierOfferLine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

/** Database-backed procurement rule and workflow tests with isolated transaction rollback. */
@SpringBootTest(classes = ProcurementTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement;DB_CLOSE_DELAY=0",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration"
})
@Import(ProcurementServiceTest.FixedClockConfiguration.class)
@AutoConfigureMockMvc
@Transactional
@Rollback
class ProcurementServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2025, 1, 15);
    private final Actor admin;
    @Autowired private ProcurementService procurement;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    private long supplierOne;
    private long supplierTwo;
    private long skuId;

    /** Creates the test class with a placeholder actor replaced from Platform before each test. */
    ProcurementServiceTest() {
        admin = new Actor("admin", Actor.Role.ADMIN);
    }

    /** Creates same-entity supplier and active SKU fixtures in the test transaction. */
    @BeforeEach
    void setUp() {
        supplierOne = crm.createAccount(admin, 1, "SUP-ONE", "Supplier One", AccountType.ORGANIZATION,
                null, null, "VENDOR-ONE");
        supplierTwo = crm.createAccount(admin, 1, "SUP-TWO", "Supplier Two", AccountType.ORGANIZATION,
                null, null, "VENDOR-TWO");
        long family = catalog.createFamily(admin, 1, "PROC", "Procurement parts");
        catalog.createCategory(admin, 1, "PROC-CAT", "Procurement category", null);
        catalog.createUnit(admin, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        skuId = catalog.createProduct(admin, 1, "PROC-SKU", "Procurement test item", "PROC",
                "PROC-CAT", "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(admin, 1, skuId, CatalogLifecycle.ACTIVE);
        assertTrue(family > 0);
    }

    /** PROC-SOURCE-02: a maximum-length closure reason fits every affected bid history. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void maximumRfqClosureReasonPreservesBidHistoryAndRejectsOverflow() {
        long rfq = openRfqWithTwoBids("RFQ-CLOSE-NOTES");
        var bids = procurement.bids(admin, 1, rfq);
        int historyBefore = procurement.history(admin, 1, "RFQ", rfq).size();
        String note = "C".repeat(240);
        assertThrows(IllegalArgumentException.class,
                () -> procurement.closeRequestForQuote(admin, 1, rfq, note + "C"));
        assertEquals("OPEN", procurement.requestForQuote(admin, 1, rfq).status());
        assertEquals(historyBefore, procurement.history(admin, 1, "RFQ", rfq).size());
        assertTrue(procurement.bids(admin, 1, rfq).stream().allMatch(b -> b.status().equals("SUBMITTED")));
        procurement.closeRequestForQuote(admin, 1, rfq, note);
        assertEquals("CLOSED", procurement.requestForQuote(admin, 1, rfq).status());
        assertEquals(note, procurement.history(admin, 1, "RFQ", rfq).getLast().note());
        for (var bid : bids) {
            var history = procurement.history(admin, 1, "BID", bid.id());
            assertEquals(2, history.size());
            assertEquals("NOT_SELECTED", history.getLast().status());
            assertEquals(note, history.getLast().note());
        }
        procurement.closeRequestForQuote(admin, 1, rfq, note);
        assertEquals(historyBefore + 1, procurement.history(admin, 1, "RFQ", rfq).size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1", Integer.class));
    }

    /** PROC-SOURCE-02: a full sourcing rationale survives the immutable award and selected-bid history. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void maximumAwardRationalePreservesDecisionAndPurchaseOrderEvidence() {
        long rfq = openRfqWithTwoBids("RFQ-AWARD-NOTES");
        long selected = procurement.bids(admin, 1, rfq).getFirst().id();
        String note = "A".repeat(240);
        assertThrows(IllegalArgumentException.class,
                () -> procurement.selectBid(admin, 1, rfq, selected, note + "A"));
        assertEquals("OPEN", procurement.requestForQuote(admin, 1, rfq).status());
        assertTrue(procurement.bids(admin, 1, rfq).stream().allMatch(b -> b.status().equals("SUBMITTED")));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_sourcing_decision WHERE entity_id = 1", Integer.class));
        var decision = procurement.selectBid(admin, 1, rfq, selected, note);
        assertEquals(note, decision.rationale());
        assertEquals(new BigDecimal("100.00"), decision.quotedTotal());
        assertEquals("AWARDED", procurement.requestForQuote(admin, 1, rfq).status());
        assertEquals(note, procurement.history(admin, 1, "RFQ", rfq).getLast().note());
        assertEquals(note, procurement.history(admin, 1, "BID", selected).getLast().note());
        assertEquals(1, procurement.bids(admin, 1, rfq).stream().filter(b -> b.status().equals("SELECTED")).count());
        assertEquals(1, procurement.bids(admin, 1, rfq).stream().filter(b -> b.status().equals("NOT_SELECTED")).count());
        long po = procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-MAX-AWARD", TODAY);
        assertEquals(new BigDecimal("10.000000"), procurement.purchaseOrder(admin, 1, po).lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("10.0000"), procurement.purchaseOrder(admin, 1, po).lines().getFirst().unitPrice());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_sourcing_decision WHERE entity_id = 1", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1", Integer.class));
    }

    /** Creates an approved requisition and two live offers under the fixed test clock. */
    private long openRfqWithTwoBids(String reference) {
        long requisition = procurement.createRequisition(admin, 1, "REQ-" + reference, TODAY.plusDays(10), "EUR",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.TEN, "EA", BigDecimal.TEN)));
        procurement.submitRequisition(admin, 1, requisition);
        procurement.approveRequisition(admin, 1, requisition, "Sourcing fixture");
        long rfq = procurement.createRequestForQuote(admin, 1, reference, requisition, TODAY,
                List.of(supplierOne, supplierTwo));
        procurement.openRequestForQuote(admin, 1, rfq);
        procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, BigDecimal.TEN, "EA", BigDecimal.TEN)));
        procurement.submitBid(admin, 1, rfq, supplierTwo, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, BigDecimal.TEN, "EA", new BigDecimal("11"))));
        return rfq;
    }

    /** Verifies RFQ competition, selected-award snapshots, approval, partial receipts and duplicate delivery retry. */
    @Test
    void competingBidsAwardAndPurchaseOrderReceiptsAreIdempotent() {
        long requisition = procurement.createRequisition(admin, 1, "REQ-TEST", TODAY.plusDays(10), "EUR",
                List.of(new ProcurementRequestLine(skuId, new BigDecimal("10"), "EA", new BigDecimal("12.00"))));
        procurement.submitRequisition(admin, 1, requisition);
        procurement.approveRequisition(admin, 1, requisition, "Production replenishment");
        procurement.setSupplierBlocked(admin, 1, supplierTwo, true, "Expired supplier insurance");
        assertThrows(IllegalArgumentException.class, () -> procurement.createRequestForQuote(admin, 1,
                "RFQ-BLOCKED", requisition, TODAY, List.of(supplierOne, supplierTwo)));
        procurement.setSupplierBlocked(admin, 1, supplierTwo, false, "Insurance renewed");
        long rfq = procurement.createRequestForQuote(admin, 1, "RFQ-TEST", requisition, TODAY,
                List.of(supplierOne, supplierTwo));
        procurement.openRequestForQuote(admin, 1, rfq);
        long lowBid = procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, new BigDecimal("10"), "EA", new BigDecimal("10.00"))));
        procurement.submitBid(admin, 1, rfq, supplierTwo, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, new BigDecimal("10"), "EA", new BigDecimal("11.00"))));
        assertEquals(2, procurement.bids(admin, 1, rfq).size());
        var decision = procurement.selectBid(admin, 1, rfq, lowBid, "Lowest compliant offer");
        assertEquals(supplierOne, decision.supplierId());
        long order = procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-RFQ", TODAY);
        assertEquals(order, procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-RFQ", TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-RFQ-OTHER", TODAY));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Within purchasing limit");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-PO-RFQ", TODAY);
        procurement.setLandedCostEstimate(admin, 1, order, 1, new BigDecimal("25.00"), "Inbound freight estimate");
        long first = procurement.recordReceipt(admin, 1, order, "DELIVERY-001", "RCV-001", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        long retry = procurement.recordReceipt(admin, 1, order, "DELIVERY-001", "RCV-001", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        assertEquals(first, retry);
        assertEquals(new BigDecimal("4.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().receivedQuantity());
        long second = procurement.recordReceipt(admin, 1, order, "DELIVERY-002", "RCV-002", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("6"), "EA", "", "")));
        assertTrue(second > first);
        assertEquals("RECEIVED", procurement.purchaseOrder(admin, 1, order).status());
        assertEquals(new BigDecimal("25.00"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().landedCostEstimate());
        long returnId = procurement.returnToSupplier(admin, 1, first, 1, "RET-001",
                new BigDecimal("3"), TODAY, "Damaged packaging");
        assertTrue(returnId > 0);
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1,
                first, 1, "RET-002", new BigDecimal("2"), TODAY, "Exceeds received amount"));
        assertEquals(2, procurement.searchReceipts(admin, 1, "RCV-", 0, 10).total());
        assertEquals(1, procurement.searchSupplierReturns(admin, 1, "", 0, 10).total());
        assertEquals(7, procurement.history(admin, 1, "ORDER", order).size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt "
                + "WHERE entity_id = 1 AND source_key = 'DELIVERY-001'", Integer.class));
    }

    /** PROC-IDEM-01: simultaneous delivery retries record a partial receipt only once. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void concurrentPartialReceiptRetriesPreserveOrderedReceivedReturnedQuantities() throws Exception {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-CONCURRENT", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA",
                        new BigDecimal("40.00"), "Concurrent receiving")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-CONCURRENT", TODAY);
        var lines = List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", ""));
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Long> receive = () -> {
                ready.countDown();
                assertTrue(start.await(5, java.util.concurrent.TimeUnit.SECONDS));
                return procurement.recordReceipt(admin, 1, order, "CONCURRENT-DELIVERY", "RCV-CONCURRENT",
                        TODAY, lines);
            };
            var first = executor.submit(receive);
            var second = executor.submit(receive);
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            long receipt = first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(receipt, second.get(10, java.util.concurrent.TimeUnit.SECONDS).longValue());
            procurement.returnToSupplier(admin, 1, receipt, 1, "RET-CONCURRENT", BigDecimal.ONE,
                    TODAY, "Damaged unit");
        }
        var snapshot = procurement.purchaseOrder(admin, 1, order);
        assertEquals("PARTIALLY_RECEIVED", snapshot.status());
        assertEquals(new BigDecimal("10.000000"), snapshot.lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("4.000000"), snapshot.lines().getFirst().receivedQuantity());
        assertEquals(new BigDecimal("1.000000"), snapshot.lines().getFirst().returnedQuantity());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt "
                + "WHERE entity_id = 1 AND source_key = 'CONCURRENT-DELIVERY'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1",
                Integer.class));
    }

    /** PROC-IDEM-02: whole-receipt return retries must not increment returned quantity twice. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void concurrentSupplierReturnRetriesPreserveOneRecordAndQuantity() throws Exception {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-RETRY", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("4"), "EA",
                        new BigDecimal("40.00"), "Return retry fixture")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-RETRY", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-DELIVERY", "RCV-RETURN-RETRY", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Long> command = () -> {
                ready.countDown();
                assertTrue(start.await(5, java.util.concurrent.TimeUnit.SECONDS));
                return procurement.returnToSupplier(admin, 1, receipt, 1, "VENDOR-RETRY", new BigDecimal("4"),
                        TODAY, "Damaged shipment");
            };
            var first = executor.submit(command);
            var second = executor.submit(command);
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            long returned = first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(returned, second.get(10, java.util.concurrent.TimeUnit.SECONDS).longValue());
            assertEquals(returned, procurement.returnToSupplier(admin, 1, receipt, 1, "VENDOR-RETRY",
                    new BigDecimal("4.000000"), TODAY, " Damaged shipment "));
        }
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "VENDOR-RETRY", new BigDecimal("3"), TODAY, "Damaged shipment"));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "VENDOR-RETRY", new BigDecimal("4"), TODAY.plusDays(1), "Damaged shipment"));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "VENDOR-RETRY", new BigDecimal("4"), TODAY, "Different reason"));
        assertThrows(SecurityException.class, () -> procurement.returnToSupplier(platform.localActor("viewer"),
                1, receipt, 1, "VENDOR-RETRY", new BigDecimal("4"), TODAY, "Damaged shipment"));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 2,
                "VENDOR-RETRY", new BigDecimal("4"), TODAY, "Damaged shipment"));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, 999999, 1,
                "VENDOR-RETRY", new BigDecimal("4"), TODAY, "Damaged shipment"));
        platform.createLegalEntity(admin, "RET-OTHER", "Other return books", "EUR");
        long otherId = platform.legalEntities(admin).stream().filter(row -> row.code().equals("RET-OTHER"))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, otherId, receipt, 1,
                "VENDOR-RETRY", new BigDecimal("4"), TODAY, "Damaged shipment"));
        assertEquals(new BigDecimal("4.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
        assertEquals(1, procurement.searchSupplierReturns(admin, 1, "VENDOR-RETRY", 0, 10).total());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'RETURN'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1",
                Integer.class));
    }

    /** PROC-RETURN-01: receipt-date and maximum-reason boundaries roll back and permit recovery. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierReturnDateAndReasonBoundariesLeaveNoPartialRecord() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-BOUNDS", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("3"), "EA",
                        new BigDecimal("2.00"), "Return boundaries")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-BOUNDS", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-BOUND-DELIVERY", "RCV-RETURN-BOUNDS", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("3"), "EA", "", "")));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "RETURN-EARLY", BigDecimal.ONE, TODAY.minusDays(1), "Before delivery"));
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "RETURN-LONG", BigDecimal.ONE, TODAY, "R".repeat(241)));
        assertEquals(0, procurement.searchSupplierReturns(admin, 1, "", 0, 10).total());
        assertEquals(new BigDecimal("0.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
        String reason = "R".repeat(240);
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-MAX", BigDecimal.ONE, TODAY, reason);
        assertEquals(returned, procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-MAX", BigDecimal.ONE, TODAY, reason));
        assertEquals(reason, procurement.history(admin, 1, "RETURN", returned).getFirst().note());
        assertThrows(IllegalArgumentException.class, () -> procurement.returnToSupplier(admin, 1, receipt, 1,
                "RETURN-OVER", new BigDecimal("3"), TODAY, "Exceeds remainder"));
        assertEquals(1, procurement.searchSupplierReturns(admin, 1, "", 0, 10).total());
        assertEquals(new BigDecimal("1.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
    }

    /** Verifies supplier contract and catalog snapshots, rating formula and bounded pagination. */
    @Test
    void supplierConfigurationCatalogRatingsAndSearch() {
        long contract = procurement.createSupplierContract(admin, 1, supplierOne, "CTR-001", "EUR",
                TODAY, TODAY.plusDays(365));
        procurement.changeSupplierContractStatus(admin, 1, contract, "ACTIVE");
        assertEquals("ACTIVE", procurement.searchSupplierContracts(admin, 1, "supplier one",
                "ACTIVE", 0, 1).entries().getFirst().status());
        procurement.setSupplierBlocked(admin, 1, supplierOne, true, "Insurance expired");
        assertTrue(procurement.supplierBlocked(admin, 1, supplierOne));
        assertEquals("BLOCKED", procurement.history(admin, 1, "SUPPLIER", supplierOne).getLast().status());
        assertThrows(IllegalArgumentException.class, () -> procurement.createSupplierContract(admin, 1,
                supplierOne, "CTR-BLOCKED", "EUR", TODAY, TODAY.plusDays(30)));
        procurement.setSupplierBlocked(admin, 1, supplierOne, false, "Insurance renewed");
        assertFalse(procurement.supplierBlocked(admin, 1, supplierOne));
        assertEquals(2, procurement.history(admin, 1, "SUPPLIER", supplierOne).size());
        long item = procurement.setSupplierCatalogItem(admin, 1, supplierOne, skuId,
                "SUP-ITEM-1", "EA", new BigDecimal("9.2500"), "EUR", 14);
        assertTrue(item > 0);
        var catalogItems = procurement.searchSupplierCatalog(admin, 1, "PROC-SKU", supplierOne, 0, 10);
        assertEquals(1, catalogItems.total());
        assertEquals(new BigDecimal("9.2500"), catalogItems.entries().getFirst().unitPrice());
        procurement.rateSupplier(admin, 1, supplierOne, TODAY, 4, 5, 3, "On-time, good quality");
        var rating = procurement.supplierRating(admin, 1, supplierOne);
        assertEquals(new BigDecimal("4.20"), rating.weightedScore());
        assertEquals(1, rating.observationCount());
        procurement.configure(admin, 1, new BigDecimal("250.00"), new BigDecimal("5.00"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'CONTRACT'", Integer.class));
    }

    /** PROC-CAT-01: duplicate insert/update codes fail atomically and corrected replacement retains identity. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierCatalogCodeCollisionPreservesSnapshotsAndCanBeCorrected() {
        long secondSku = secondActiveSku();
        long first = procurement.setSupplierCatalogItem(admin, 1, supplierOne, skuId,
                "PART-A", "EA", new BigDecimal("9.2500"), "EUR", 14);
        long second = procurement.setSupplierCatalogItem(admin, 1, supplierOne, secondSku,
                "PART-B", "EA", new BigDecimal("4.0000"), "GBP", 7);
        procurement.setSupplierCatalogItem(admin, 1, supplierTwo, secondSku,
                "PART-A", "EA", BigDecimal.ONE, "USD", 0);
        var before = procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100);
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        var failure = assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(
                admin, 1, supplierOne, secondSku, " part-a ", "EA", new BigDecimal("99.0000"), "USD", 3650));
        assertEquals("Supplier item code is already in use.", failure.getMessage());
        assertEquals(before, procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100));
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        failure = assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(
                admin, 1, supplierTwo, skuId, "PART-A", "EA", BigDecimal.TEN, "EUR", 5));
        assertEquals("Supplier item code is already in use.", failure.getMessage());
        assertEquals(before, procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100));
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));

        assertEquals(second, procurement.setSupplierCatalogItem(admin, 1, supplierOne, secondSku,
                " part-c ", "ea", new BigDecimal("99.0000"), "usd", 3650));
        var corrected = procurement.searchSupplierCatalog(admin, 1, "part-c", supplierOne, 0, 100);
        assertEquals(1, corrected.total());
        var item = corrected.entries().getFirst();
        assertEquals(second, item.id());
        assertEquals("PART-C", item.supplierItemCode());
        assertEquals(new BigDecimal("99.0000"), item.unitPrice());
        assertEquals("USD", item.currency());
        assertEquals(3650, item.leadDays());
        assertEquals("EA", item.unitCode());
        assertEquals(before.entries().stream().filter(row -> row.id() == first).findFirst().orElseThrow(),
                procurement.searchSupplierCatalog(admin, 1, "PART-A", supplierOne, 0, 100).entries().getFirst());
        assertEquals(audit + 1, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
    }

    /** PROC-CAT-01: the real replacement form reports a collision and accepts correction. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierCatalogFormRejectsCollisionAndAcceptsCorrection() throws Exception {
        long secondSku = secondActiveSku();
        procurement.setSupplierCatalogItem(admin, 1, supplierOne, skuId,
                "FORM-A", "EA", BigDecimal.TEN, "EUR", 0);
        long second = procurement.setSupplierCatalogItem(admin, 1, supplierOne, secondSku,
                "FORM-B", "EA", BigDecimal.ONE, "EUR", 1);
        var before = procurement.searchSupplierCatalog(admin, 1, "", supplierOne, 0, 100);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        mvc.perform(post("/procurement/supplier-catalog").session(session)
                        .param("supplierId", Long.toString(supplierOne)).param("skuId", Long.toString(secondSku))
                        .param("supplierItemCode", "FORM-A").param("unitCode", "EA")
                        .param("unitPrice", "5.0000").param("currency", "EUR").param("leadDays", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Supplier item code is already in use."));
        assertEquals(before, procurement.searchSupplierCatalog(admin, 1, "", supplierOne, 0, 100));
        mvc.perform(post("/procurement/supplier-catalog").session(session)
                        .param("supplierId", Long.toString(supplierOne)).param("skuId", Long.toString(secondSku))
                        .param("supplierItemCode", "FORM-C").param("unitCode", "EA")
                        .param("unitPrice", "5.0000").param("currency", "EUR").param("leadDays", "7"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        var item = procurement.searchSupplierCatalog(admin, 1, "FORM-C", supplierOne, 0, 100).entries().getFirst();
        assertEquals(second, item.id());
        assertEquals(new BigDecimal("5.0000"), item.unitPrice());
        assertEquals(7, item.leadDays());
        assertEquals(2, procurement.searchSupplierCatalog(admin, 1, "", supplierOne, 0, 100).total());
    }

    /** Creates a second independently catalogued active SKU for supplier-code scope checks. */
    private long secondActiveSku() {
        long id = catalog.createProduct(admin, 1, "PROC-SKU-2", "Second procurement item", "PROC",
                "PROC-CAT", "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(admin, 1, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    /** PC-005/006/010: verifies effective FX date selection, inclusive approval limits and access boundaries. */
    @Test
    void approvalLimitsFxAndAccessBoundaries() {
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(2), new BigDecimal("0.80000000"));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(1), new BigDecimal("0.90000000"));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.plusDays(1), new BigDecimal("0.95000000"));
        procurement.configure(admin, 1, new BigDecimal("50.00"), new BigDecimal("5.00"));
        long requisition = procurement.createRequisition(admin, 1, "REQ-USD", TODAY.plusDays(5), "USD",
                List.of(new ProcurementRequestLine(skuId, new BigDecimal("10"), "EA", new BigDecimal("10.00"))));
        procurement.submitRequisition(admin, 1, requisition);
        assertEquals(new BigDecimal("90.00"), jdbc.queryForObject("SELECT functional_amount "
                + "FROM procurement_requisition WHERE id = ?", BigDecimal.class, requisition));
        assertThrows(IllegalArgumentException.class, () -> procurement.approveRequisition(admin, 1,
                requisition, "Too much"));
        assertEquals("SUBMITTED", procurement.requisition(admin, 1, requisition).status());

        long requisitionAtLimit = procurement.createRequisition(admin, 1, "REQ-AT-LIMIT",
                TODAY.plusDays(5), "EUR", List.of(new ProcurementRequestLine(skuId,
                        new BigDecimal("5"), "EA", new BigDecimal("10.00"))));
        procurement.submitRequisition(admin, 1, requisitionAtLimit);
        procurement.approveRequisition(admin, 1, requisitionAtLimit, "Exactly within purchasing limit");
        assertEquals("APPROVED", procurement.requisition(admin, 1, requisitionAtLimit).status());

        Actor viewer = platform.localActor("viewer");
        assertThrows(SecurityException.class, () -> procurement.createRequisition(viewer, 1, "REQ-VIEW", TODAY,
                "EUR", List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> procurement.requisition(admin, 99999, requisition));
        assertThrows(IllegalArgumentException.class, () -> procurement.searchPurchaseOrders(admin, 1,
                "", "OPEN", 0, 10));
        assertEquals(0, procurement.searchPurchaseOrders(admin, 1, "", "", 0, 10).total());

        long orderAtLimit = procurement.createPurchaseOrder(admin, 1, "PO-AT-LIMIT", supplierOne,
                "EUR", TODAY, List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("5"),
                        "EA", new BigDecimal("10.00"), "Exactly at limit")));
        procurement.submitPurchaseOrder(admin, 1, orderAtLimit);
        procurement.approvePurchaseOrder(admin, 1, orderAtLimit, "Exactly within purchasing limit");
        assertEquals("APPROVED", procurement.purchaseOrder(admin, 1, orderAtLimit).status());

        long orderOverLimit = procurement.createPurchaseOrder(admin, 1, "PO-OVER-LIMIT", supplierOne,
                "EUR", TODAY, List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE,
                        "EA", new BigDecimal("50.01"), "One cent over limit")));
        procurement.submitPurchaseOrder(admin, 1, orderOverLimit);
        assertThrows(IllegalArgumentException.class, () -> procurement.approvePurchaseOrder(admin, 1,
                orderOverLimit, "Above purchasing limit"));
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, orderOverLimit).status());
    }

    /** PROC-IDEM-03: historical replay uses receipt evidence, not current SKU eligibility. */
    @Test
    void receiptReplaySurvivesSkuRetirementAndClosedOrderWithoutNewEffects() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-HISTORY", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("4.00"), "Historical receipt")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-HISTORY", TODAY);
        var payload = List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "LOT.HISTORY", ""));
        long receipt = procurement.recordReceipt(admin, 1, order, "HISTORY-KEY", "HISTORY-RCV", TODAY, payload);
        procurement.cancelPurchaseOrderOpenQuantity(admin, 1, order, "Close balance");
        long openOrder = procurement.createPurchaseOrder(admin, 1, "PO-HISTORY-OPEN", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("4.00"), "New receipt still requires active SKU")));
        procurement.submitPurchaseOrder(admin, 1, openOrder);
        procurement.approvePurchaseOrder(admin, 1, openOrder, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, openOrder, "ACK-HISTORY-OPEN", TODAY);
        catalog.changeLifecycle(admin, 1, skuId, CatalogLifecycle.DISCONTINUED);
        var before = procurement.purchaseOrder(admin, 1, order);
        int history = procurement.history(admin, 1, "ORDER", order).size();
        assertEquals(receipt, procurement.recordReceipt(admin, 1, order, " HISTORY-KEY ", "history-rcv",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("1.000000"),
                        "ea", "LOT.HISTORY", ""))));
        assertEquals(before, procurement.purchaseOrder(admin, 1, order));
        assertEquals(history, procurement.history(admin, 1, "ORDER", order).size());
        assertEquals(1, procurement.history(admin, 1, "RECEIPT", receipt).size());
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "HISTORY-KEY", "HISTORY-RCV", TODAY, List.of(new PurchaseReceiptLineRequest(
                        1, BigDecimal.ONE, "EA", "CHANGED", ""))));
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "HISTORY-NEW", "HISTORY-NEW", TODAY, payload));
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, openOrder,
                "HISTORY-OPEN-NEW", "HISTORY-OPEN-NEW", TODAY, payload));
        assertEquals("ACKNOWLEDGED", procurement.purchaseOrder(admin, 1, openOrder).status());
        assertEquals(BigDecimal.ZERO.setScale(6), procurement.purchaseOrder(admin, 1, openOrder)
                .lines().getFirst().receivedQuantity());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt "
                + "WHERE entity_id = 1 AND purchase_order_id = ?", Integer.class, order));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1",
                Integer.class));
    }

    /** PROC-AMEND-02: the maximum accepted reason survives both immutable snapshot and history. */
    @Test
    void maximumAmendmentReasonFitsHistoryAndPreservesOriginalSnapshot() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-REASON", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("4.00"), "Amendment reason")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-REASON", TODAY);
        String reason = "R".repeat(240);
        procurement.amendPurchaseOrderLine(admin, 1, order, 1, new BigDecimal("3"),
                new BigDecimal("5.00"), reason);
        var amendment = procurement.purchaseOrderAmendments(admin, 1, order).getFirst();
        assertEquals(reason, amendment.reason());
        assertEquals(new BigDecimal("2.000000"), amendment.oldQuantity());
        assertEquals(new BigDecimal("4.0000"), amendment.oldUnitPrice());
        assertTrue(procurement.history(admin, 1, "ORDER", order).stream()
                .anyMatch(entry -> entry.note().equals(reason)));
        assertEquals(new BigDecimal("15.00"), procurement.purchaseOrder(admin, 1, order).total());
    }

    /** Verifies order quantity reconciliation, over-receipt boundary and source-key payload protection. */
    @Test
    void overReceiptToleranceAndChangedDuplicatePayloadAreRejectedAtomically() {
        procurement.configure(admin, 1, new BigDecimal("1000.00"), new BigDecimal("5.00"));
        long order = procurement.createPurchaseOrder(admin, 1, "PO-TOL", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA",
                        new BigDecimal("2.00"), "Test stock")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(admin, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-TOL", TODAY);
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "WRONG-UNIT", "RCV-WRONG-UNIT", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "PACK", "", ""))));
        long receipt = procurement.recordReceipt(admin, 1, order, "TOL-1", "RCV-TOL-1", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("10.5"), "EA", "", "")));
        assertTrue(receipt > 0);
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "TOL-1", "RCV-TOL-1", TODAY, List.of(new PurchaseReceiptLineRequest(
                        1, new BigDecimal("10.4"), "EA", "", ""))));
        assertEquals(new BigDecimal("10.500000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().receivedQuantity());
        assertEquals("RECEIVED", procurement.purchaseOrder(admin, 1, order).status());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void amendmentCancellationAndReceiptFailureRecoveryPreserveQuantities() {
        long amended = procurement.createPurchaseOrder(admin, 1, "PO-AMEND", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA",
                                new BigDecimal("10.00"), "Amendment test")));
        procurement.submitPurchaseOrder(admin, 1, amended);
        procurement.approvePurchaseOrder(admin, 1, amended, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, amended, "ACK-AMEND", TODAY);
        procurement.amendPurchaseOrderLine(admin, 1, amended, 1, new BigDecimal("12"),
                new BigDecimal("8.00"), "Supplier agreed to a larger discount");
        assertEquals(new BigDecimal("96.00"), procurement.purchaseOrder(admin, 1, amended).total());
        assertEquals(new BigDecimal("10.000000"), jdbc.queryForObject("SELECT old_quantity "
                + "FROM procurement_order_amendment WHERE entity_id = 1 AND purchase_order_id = ?",
                BigDecimal.class, amended));
        var amendment = procurement.purchaseOrderAmendments(admin, 1, amended).getFirst();
        assertEquals(1, amendment.lineNumber());
        assertEquals(new BigDecimal("10.000000"), amendment.oldQuantity());
        assertEquals(new BigDecimal("12.000000"), amendment.newQuantity());
        assertEquals(new BigDecimal("10.0000"), amendment.oldUnitPrice());
        assertEquals(new BigDecimal("8.0000"), amendment.newUnitPrice());
        assertEquals("Supplier agreed to a larger discount", amendment.reason());
        assertEquals("admin", amendment.changedBy());
        long receipt = procurement.recordReceipt(admin, 1, amended, "AMEND-DELIVERY", "AMEND-RCV", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        assertThrows(IllegalArgumentException.class, () -> procurement.amendPurchaseOrderLine(admin, 1,
                amended, 1, new BigDecimal("3"), new BigDecimal("8.00"), "Below received quantity"));
        procurement.cancelPurchaseOrderOpenQuantity(admin, 1, amended, "Supplier cancelled balance");
        var amendedLine = procurement.purchaseOrder(admin, 1, amended).lines().getFirst();
        assertEquals(new BigDecimal("8.000000"), amendedLine.cancelledQuantity());
        assertEquals(BigDecimal.ZERO.setScale(6), amendedLine.outstandingQuantity());
        assertEquals("RECEIVED", procurement.purchaseOrder(admin, 1, amended).status());
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, amended,
                "AFTER-CANCEL", "AFTER-CANCEL", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "", ""))));
        assertTrue(receipt > 0);

        long recovery = procurement.createPurchaseOrder(admin, 1, "PO-ROLLBACK", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA", new BigDecimal("2.00"), "Line one"),
                        new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA", new BigDecimal("2.00"), "Line two")));
        procurement.submitPurchaseOrder(admin, 1, recovery);
        procurement.approvePurchaseOrder(admin, 1, recovery, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, recovery, "ACK-ROLLBACK", TODAY);
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, recovery,
                "RECOVERY-KEY", "RECOVERY-RCV", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "", ""),
                        new PurchaseReceiptLineRequest(2, new BigDecimal("1.06"), "EA", "", ""))));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt "
                + "WHERE entity_id = 1 AND source_key = 'RECOVERY-KEY'", Integer.class));
        assertEquals(BigDecimal.ZERO.setScale(6), procurement.purchaseOrder(admin, 1, recovery)
                .lines().getFirst().receivedQuantity());
        long recovered = procurement.recordReceipt(admin, 1, recovery, "RECOVERY-KEY", "RECOVERY-RCV", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "", ""),
                        new PurchaseReceiptLineRequest(2, BigDecimal.ONE, "EA", "", "")));
        assertTrue(recovered > 0);
        assertEquals(new BigDecimal("1.000000"), procurement.purchaseOrder(admin, 1, recovery)
                .lines().getFirst().receivedQuantity());
    }

    @Test
    void requisitionRfqBidLifecycleAndSearchPagination() {
        var line = List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("5.00")));
        long cancelled = procurement.createRequisition(admin, 1, "REQ-CANCEL", TODAY.plusDays(1), "EUR", line);
        long rejected = procurement.createRequisition(admin, 1, "REQ-REJECT", TODAY.plusDays(2), "EUR", line);
        long sourced = procurement.createRequisition(admin, 1, "REQ-SOURCE", TODAY.plusDays(3), "EUR", line);
        var firstPage = procurement.searchRequisitions(admin, 1, "REQ-", "DRAFT", 0, 2);
        assertEquals(3, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(1, procurement.searchRequisitions(admin, 1, "REQ-", "DRAFT", 1, 2).entries().size());
        procurement.cancelRequisition(admin, 1, cancelled, "No longer needed");
        procurement.submitRequisition(admin, 1, rejected);
        procurement.rejectRequisition(admin, 1, rejected, "Budget deferred");
        procurement.submitRequisition(admin, 1, sourced);
        procurement.approveRequisition(admin, 1, sourced, "Within purchasing limit");
        assertEquals("CANCELLED", procurement.requisition(admin, 1, cancelled).status());
        assertEquals("REJECTED", procurement.requisition(admin, 1, rejected).status());

        long rfq = procurement.createRequestForQuote(admin, 1, "RFQ-CLOSE", sourced, TODAY,
                List.of(supplierOne, supplierTwo));
        assertEquals(1, procurement.searchRequestsForQuote(admin, 1, "RFQ-CLOSE", "DRAFT", 0, 1).total());
        procurement.openRequestForQuote(admin, 1, rfq);
        long withdrawn = procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("4.00"))));
        long notSelected = procurement.submitBid(admin, 1, rfq, supplierTwo, "EUR", TODAY,
                List.of(new SupplierOfferLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("5.00"))));
        assertEquals(2, procurement.bids(admin, 1, rfq).size());
        procurement.withdrawBid(admin, 1, rfq, withdrawn, "Quote superseded");
        assertEquals("WITHDRAWN", procurement.history(admin, 1, "BID", withdrawn).getLast().status());
        procurement.closeRequestForQuote(admin, 1, rfq, "Sourcing window ended");
        assertEquals("CLOSED", procurement.requestForQuote(admin, 1, rfq).status());
        assertEquals("NOT_SELECTED", procurement.bids(admin, 1, rfq).stream()
                .filter(bid -> bid.id() == notSelected).findFirst().orElseThrow().status());
        assertEquals(3, procurement.history(admin, 1, "REQUISITION", sourced).size());
        assertEquals(1, procurement.searchRequestsForQuote(admin, 1, "", "CLOSED", 0, 10).total());
    }

    @Test
    void purchaseOrderRejectionAndStatusSearch() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-REJECT", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("3.00"), "Rejected order")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.rejectPurchaseOrder(admin, 1, order, "Supplier qualification pending");
        assertEquals("REJECTED", procurement.purchaseOrder(admin, 1, order).status());
        var results = procurement.searchPurchaseOrders(admin, 1, "PO-REJECT", "REJECTED", 0, 10);
        assertEquals(1, results.total());
        assertEquals(order, results.entries().getFirst().id());
        assertThrows(IllegalArgumentException.class,
                () -> procurement.approvePurchaseOrder(admin, 1, order, "Cannot approve rejected order"));
        assertEquals(3, procurement.history(admin, 1, "ORDER", order).size());
    }

    @TestConfiguration
    static class FixedClockConfiguration {
        /** Supplies a fixed business date to RFQ and bid lifecycle tests. */
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2025-01-15T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
