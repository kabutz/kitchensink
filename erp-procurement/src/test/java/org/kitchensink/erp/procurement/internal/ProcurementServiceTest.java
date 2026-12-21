// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.kitchensink.erp.procurement.api.PurchasePipelineLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummary;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.procurement.api.SupplierOfferLine;
import org.kitchensink.erp.procurement.api.SupplierReturn;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

/** Database-backed procurement rule and workflow tests with isolated transaction rollback. */
@SpringBootTest(classes = ProcurementTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement;DB_CLOSE_DELAY=0",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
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
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private MockMvc mvc;
    private long supplierOne;
    private long supplierTwo;
    private long skuId;
    private Actor procurementApprover;

    /** Creates the test class with a placeholder actor replaced from Platform before each test. */
    ProcurementServiceTest() {
        admin = new Actor("admin", Actor.Role.ADMIN);
    }

    /** Creates same-entity supplier and active SKU fixtures in the test transaction. */
    @BeforeEach
    void setUp() {
        platform.createLocalPersona(admin, "procurement-approver", "Procurement Approver", Actor.Role.ADMIN);
        procurementApprover = platform.localActor("procurement-approver");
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
        procurement.approveRequisition(procurementApprover, 1, requisition, "Sourcing fixture");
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
        procurement.approveRequisition(procurementApprover, 1, requisition, "Production replenishment");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Within purchasing limit");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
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

    /** PROC-RETURN-POSTED-01: reads are entity-scoped and Workflow posting state joins the caller transaction. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierReturnReadAndFinancialPostedGuardAreEntityScopedAndTransactional() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-POSTED", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("4"), "EA",
                        new BigDecimal("40.00"), "Financial posting guard fixture")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-POSTED", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-POSTED-DELIVERY",
                "RCV-RETURN-POSTED", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-POSTED-ORIGINAL",
                new BigDecimal("2"), TODAY, "Supplier return awaiting Workflow posting");
        SupplierReturn initial = procurement.supplierReturn(admin, 1, returned);

        assertEquals(returned, initial.id());
        assertEquals("RECORDED", initial.status());
        assertFalse(initial.financiallyPosted());
        assertEquals(initial, procurement.supplierReturn(platform.localActor("viewer"), 1, returned));
        assertEquals(initial, procurement.searchSupplierReturns(admin, 1, "RETURN-POSTED-ORIGINAL", 0, 10)
                .entries().getFirst());
        assertThrows(IllegalArgumentException.class, () -> procurement.supplierReturn(admin, 1, 999999));
        assertThrows(SecurityException.class,
                () -> procurement.markSupplierReturnFinanciallyPosted(platform.localActor("viewer"), 1, returned));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.markSupplierReturnFinanciallyPosted(admin, 1, 999999));

        platform.createLegalEntity(admin, "RETURN-POSTED-OTHER", "Other return posting books", "GBP");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("RETURN-POSTED-OTHER")).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> procurement.supplierReturn(admin, otherEntity, returned));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.markSupplierReturnFinanciallyPosted(admin, otherEntity, returned));

        int historyBeforeRollback = jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'RETURN' AND document_id = ?", Integer.class, returned);
        int auditBeforeRollback = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            procurement.markSupplierReturnFinanciallyPosted(admin, 1, returned);
            assertTrue(procurement.supplierReturn(admin, 1, returned).financiallyPosted());
            status.setRollbackOnly();
        });
        assertFalse(procurement.supplierReturn(admin, 1, returned).financiallyPosted());
        assertEquals(historyBeforeRollback, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'RETURN' AND document_id = ?", Integer.class, returned));
        assertEquals(auditBeforeRollback, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));

        procurement.markSupplierReturnFinanciallyPosted(admin, 1, returned);
        SupplierReturn posted = procurement.supplierReturn(admin, 1, returned);
        assertTrue(posted.financiallyPosted());
        assertEquals(posted, procurement.searchSupplierReturns(admin, 1, "RETURN-POSTED-ORIGINAL", 0, 10)
                .entries().getFirst());
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, returned,
                "RETURN-POSTED-REVERSAL", TODAY.plusDays(1), "Posted supplier return cannot be reversed"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_return_reversal "
                + "WHERE entity_id = 1 AND supplier_return_id = ?", Integer.class, returned));
        assertEquals(new BigDecimal("2.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());

        int historyAfterPosting = jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'RETURN' AND document_id = ?", Integer.class, returned);
        int auditAfterPosting = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        procurement.markSupplierReturnFinanciallyPosted(admin, 1, returned);
        assertEquals(historyAfterPosting, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'RETURN' AND document_id = ?", Integer.class, returned));
        assertEquals(auditAfterPosting, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));

        long anotherReturn = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-POSTED-REVERSIBLE",
                BigDecimal.ONE, TODAY, "Unposted return");
        procurement.reverseSupplierReturn(admin, 1, anotherReturn, "RETURN-POSTED-REVERSIBLE-REV",
                TODAY.plusDays(1), "Still record-only");
        assertThrows(IllegalArgumentException.class,
                () -> procurement.markSupplierReturnFinanciallyPosted(admin, 1, anotherReturn));
    }

    /** PROC-RETURN-POSTED-02: posting and record-only reversal cannot both win a concurrent race. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void concurrentSupplierReturnPostingAndReversalAllowOnlyOneTransition() throws Exception {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-POSTED-RACE", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "Concurrent posting fixture")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-POSTED-RACE", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-POSTED-RACE-DELIVERY",
                "RCV-RETURN-POSTED-RACE", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "", "")));
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-POSTED-RACE-ORIGINAL",
                BigDecimal.ONE, TODAY, "Concurrent posting and reversal fixture");
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> post = () -> {
                ready.countDown();
                assertTrue(start.await(5, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    procurement.markSupplierReturnFinanciallyPosted(admin, 1, returned);
                    return true;
                } catch (IllegalArgumentException rejected) {
                    return false;
                }
            };
            java.util.concurrent.Callable<Boolean> reverse = () -> {
                ready.countDown();
                assertTrue(start.await(5, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    procurement.reverseSupplierReturn(admin, 1, returned, "RETURN-POSTED-RACE-REV",
                            TODAY.plusDays(1), "Concurrent posting and reversal fixture");
                    return true;
                } catch (IllegalArgumentException rejected) {
                    return false;
                }
            };
            var posting = executor.submit(post);
            var reversal = executor.submit(reverse);
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            boolean posted = posting.get(10, java.util.concurrent.TimeUnit.SECONDS);
            boolean reversed = reversal.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(posted ^ reversed);
        }
        SupplierReturn result = procurement.supplierReturn(admin, 1, returned);
        boolean reversed = result.status().equals("REVERSED");
        assertTrue(result.financiallyPosted() ^ reversed);
        assertEquals(reversed ? 1 : 0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM procurement_supplier_return_reversal WHERE entity_id = 1 "
                        + "AND supplier_return_id = ?", Integer.class, returned));
        assertEquals(reversed ? BigDecimal.ZERO.setScale(6) : BigDecimal.ONE.setScale(6),
                procurement.purchaseOrder(admin, 1, order).lines().getFirst().returnedQuantity());
    }

    /** PROC-RETURN-REV-01: return reversals are immutable, netted once, and safe to replay. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierReturnReversalRestoresAllowanceAndPreservesOriginalRecord() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-REVERSAL", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("4"), "EA",
                        new BigDecimal("40.00"), "Return reversal fixture")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-REVERSAL", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-REVERSAL-DELIVERY",
                "RCV-RETURN-REVERSAL", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", "", "")));
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-REVERSAL-ORIGINAL",
                new BigDecimal("3"), TODAY, "Supplier return entered in error");
        int auditCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, returned,
                "RETURN-REVERSAL-KEY", TODAY.minusDays(1), "Wrong reversal date"));
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, returned,
                "RETURN-REVERSAL-KEY", TODAY.plusDays(1), "R".repeat(241)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_return_reversal",
                Integer.class));

        long reversal = procurement.reverseSupplierReturn(admin, 1, returned, "RETURN-REVERSAL-KEY",
                TODAY.plusDays(1), "Original return was recorded in error");
        assertEquals(reversal, procurement.reverseSupplierReturn(admin, 1, returned, "RETURN-REVERSAL-KEY",
                TODAY.plusDays(1), "Original return was recorded in error"));
        assertEquals(new BigDecimal("0.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
        assertEquals(new BigDecimal("40.0000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().unitPrice());
        assertEquals("REVERSED", procurement.searchSupplierReturns(admin, 1, "RETURN-REVERSAL-ORIGINAL", 0, 10)
                .entries().getFirst().status());
        assertEquals(1, procurement.searchSupplierReturns(admin, 1, "RETURN-REVERSAL-KEY", 0, 10).total());
        assertEquals(1, procurement.searchSupplierReturns(admin, 1, "Original return was recorded in error",
                0, 10).total());
        assertEquals(2, procurement.history(admin, 1, "RETURN", returned).size());
        assertEquals("Original return was recorded in error",
                procurement.history(admin, 1, "RETURN", returned).getLast().note());
        assertEquals(auditCount + 1, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_return_reversal",
                Integer.class));

        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, returned,
                "RETURN-REVERSAL-KEY", TODAY.plusDays(1), "Changed retry payload"));
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, returned,
                "RETURN-REVERSAL-SECOND", TODAY.plusDays(1), "A second reversal is not allowed"));
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, 1, 999999,
                "RETURN-REVERSAL-MISSING", TODAY.plusDays(1), "Missing return"));
        assertThrows(SecurityException.class, () -> procurement.reverseSupplierReturn(platform.localActor("viewer"),
                1, returned, "RETURN-REVERSAL-DENIED", TODAY.plusDays(1), "Viewer cannot reverse"));
        platform.createLegalEntity(admin, "RETURN-REV-OTHER", "Other return reversal books", "EUR");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(row -> row.code().equals("RETURN-REV-OTHER")).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(admin, otherEntity,
                returned, "RETURN-REVERSAL-OTHER", TODAY.plusDays(1), "Wrong entity"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_return_reversal",
                Integer.class));

        long replacement = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-REVERSAL-REPLACEMENT",
                new BigDecimal("4"), TODAY.plusDays(2), "Replacement return after reversal");
        assertTrue(replacement > returned);
        assertEquals(returned, procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-REVERSAL-ORIGINAL",
                new BigDecimal("3"), TODAY, "Supplier return entered in error"));
        assertEquals(new BigDecimal("4.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1",
                Integer.class));
    }

    /** PROC-RETURN-REV-02: concurrent exact reversal retries create one event and one quantity adjustment. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void concurrentSupplierReturnReversalRetriesPreserveOneEventAndQuantity() throws Exception {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-RETURN-REVERSAL-CONCURRENT", supplierOne, "EUR",
                TODAY, List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("40.00"), "Concurrent reversal fixture")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-RETURN-REVERSAL-CONCURRENT", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "RETURN-REVERSAL-CONCURRENT-DELIVERY",
                "RCV-RETURN-REVERSAL-CONCURRENT", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("2"), "EA", "", "")));
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "RETURN-REVERSAL-CONCURRENT-ORIGINAL",
                new BigDecimal("2"), TODAY, "Concurrent return reversal fixture");
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Long> reverse = () -> {
                ready.countDown();
                assertTrue(start.await(5, java.util.concurrent.TimeUnit.SECONDS));
                return procurement.reverseSupplierReturn(admin, 1, returned, "RETURN-REVERSAL-CONCURRENT-KEY",
                        TODAY.plusDays(1), "Concurrent exact retry");
            };
            var first = executor.submit(reverse);
            var second = executor.submit(reverse);
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            long reversal = first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(reversal, second.get(10, java.util.concurrent.TimeUnit.SECONDS).longValue());
        }
        assertEquals(new BigDecimal("0.000000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().returnedQuantity());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_return_reversal "
                + "WHERE entity_id = 1 AND reference = 'RETURN-REVERSAL-CONCURRENT-KEY'", Integer.class));
        assertEquals(2, procurement.history(admin, 1, "RETURN", returned).size());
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
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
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

    /** PROC-REC-239: supplier selections include eligible CRM accounts beyond the first page. */
    @Test
    void procurementHomePagesSupplierSelectionsAndEligibilityAcrossCrmPages() throws Exception {
        long mergeTarget = 0;
        for (int index = 0; index < 100; index++) {
            long customer = crm.createAccount(admin, 1, "PAGE-CUSTOMER-%03d".formatted(index),
                    "A CRM customer %03d".formatted(index), AccountType.ORGANIZATION,
                    null, "PAGE-CUSTOMER-%03d".formatted(index), null);
            if (index == 0) {
                mergeTarget = customer;
            }
        }
        long mergedSupplier = crm.createAccount(admin, 1, "PAGE-MERGED-SUPPLIER", "Merged CRM Supplier",
                AccountType.ORGANIZATION, null, null, "PAGE-MERGED-SUPPLIER");
        crm.mergeAccounts(admin, 1, mergedSupplier, mergeTarget);
        long lateSupplier = crm.createAccount(admin, 1, "PAGE-LATE-SUPPLIER", "Z Supplier Beyond First Page",
                AccountType.ORGANIZATION, null, null, "PAGE-LATE-SUPPLIER");
        procurement.setSupplierBlocked(admin, 1, supplierTwo, true, "Temporary supplier hold");

        platform.createLegalEntity(admin, "PROC-OTHER-ENTITY", "Other procurement entity", "EUR");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("PROC-OTHER-ENTITY")).findFirst().orElseThrow().id();
        long otherSupplier = crm.createAccount(admin, otherEntity, "PROC-OTHER-SUPPLIER", "Other Entity Supplier",
                AccountType.ORGANIZATION, null, null, "PROC-OTHER-SUPPLIER");

        platform.createLegalEntity(admin, "PROC-EMPTY-ENTITY", "Empty procurement entity", "EUR");
        long emptyEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("PROC-EMPTY-ENTITY")).findFirst().orElseThrow().id();

        String primaryPage = renderProcurementPage(1);
        String contractSuppliers = selectMarkup(primaryPage, "contractSupplier");
        String catalogSuppliers = selectMarkup(primaryPage, "catalogSupplier");
        String lateOption = "value=\"" + lateSupplier
                + "\">PAGE-LATE-SUPPLIER — Z Supplier Beyond First Page</option>";
        assertTrue(contractSuppliers.contains(lateOption));
        assertTrue(catalogSuppliers.contains(lateOption));
        assertTrue(contractSuppliers.contains("value=\"" + supplierOne + "\">"));
        assertTrue(contractSuppliers.contains("value=\"" + supplierTwo + "\">"));
        assertTrue(primaryPage.contains("BLOCKED"));
        assertFalse(primaryPage.contains("Merged CRM Supplier"));
        assertFalse(primaryPage.contains("Other Entity Supplier"));

        String otherEntityPage = renderProcurementPage(otherEntity);
        assertTrue(selectMarkup(otherEntityPage, "contractSupplier")
                .contains("value=\"" + otherSupplier
                        + "\">PROC-OTHER-SUPPLIER — Other Entity Supplier</option>"));
        assertFalse(selectMarkup(otherEntityPage, "contractSupplier").contains(lateOption));

        String emptyEntityPage = renderProcurementPage(emptyEntity);
        assertFalse(selectMarkup(emptyEntityPage, "contractSupplier").contains("<option"));
    }

    private String renderProcurementPage(long entityId) throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", entityId);
        return mvc.perform(get("/procurement").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String selectMarkup(String html, String selectId) {
        String openingTag = "<select id=\"" + selectId + "\"";
        int start = html.indexOf(openingTag);
        int end = html.indexOf("</select>", start);
        assertTrue(start >= 0 && end >= 0, "Could not find select " + selectId);
        return html.substring(start, end + "</select>".length());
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
        assertThrows(IllegalArgumentException.class, () -> procurement.approveRequisition(procurementApprover, 1,
                requisition, "Too much"));
        assertEquals("SUBMITTED", procurement.requisition(admin, 1, requisition).status());

        long requisitionAtLimit = procurement.createRequisition(admin, 1, "REQ-AT-LIMIT",
                TODAY.plusDays(5), "EUR", List.of(new ProcurementRequestLine(skuId,
                        new BigDecimal("5"), "EA", new BigDecimal("10.00"))));
        procurement.submitRequisition(admin, 1, requisitionAtLimit);
        procurement.approveRequisition(procurementApprover, 1, requisitionAtLimit, "Exactly within purchasing limit");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, orderAtLimit, "Exactly within purchasing limit");
        assertEquals("APPROVED", procurement.purchaseOrder(admin, 1, orderAtLimit).status());

        long orderOverLimit = procurement.createPurchaseOrder(admin, 1, "PO-OVER-LIMIT", supplierOne,
                "EUR", TODAY, List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE,
                        "EA", new BigDecimal("50.01"), "One cent over limit")));
        procurement.submitPurchaseOrder(admin, 1, orderOverLimit);
        assertThrows(IllegalArgumentException.class, () -> procurement.approvePurchaseOrder(procurementApprover, 1,
                orderOverLimit, "Above purchasing limit"));
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, orderOverLimit).status());
    }

    /** PC-APPROVAL-01: only an administrator distinct from creator and submitter may approve. */
    @Test
    void approvalsRequireSeparateCreatorAndSubmitter() {
        platform.createLocalPersona(admin, "approval-submitter", "Approval Submitter", Actor.Role.ADMIN);
        platform.createLocalPersona(admin, "approval-approver", "Approval Approver", Actor.Role.ADMIN);
        Actor submitter = platform.localActor("approval-submitter");
        Actor approver = platform.localActor("approval-approver");

        long sameActorRequisition = approvalTestRequisition(admin, "REQ-SELF-ALL");
        procurement.submitRequisition(admin, 1, sameActorRequisition);
        assertRequisitionApprovalRejected(admin, sameActorRequisition);

        long splitRequisition = approvalTestRequisition(admin, "REQ-SELF-SPLIT");
        procurement.submitRequisition(submitter, 1, splitRequisition);
        assertRequisitionApprovalRejected(admin, splitRequisition);
        assertRequisitionApprovalRejected(submitter, splitRequisition);
        procurement.approveRequisition(approver, 1, splitRequisition, "Independent approval");
        assertEquals("APPROVED", procurement.requisition(admin, 1, splitRequisition).status());
        assertEquals(approver.id(), procurement.history(admin, 1, "REQUISITION", splitRequisition)
                .getLast().actorId());

        long sameActorOrder = approvalTestOrder(admin, "PO-SELF-ALL");
        procurement.submitPurchaseOrder(admin, 1, sameActorOrder);
        assertPurchaseOrderApprovalRejected(admin, sameActorOrder);

        long splitOrder = approvalTestOrder(admin, "PO-SELF-SPLIT");
        procurement.submitPurchaseOrder(submitter, 1, splitOrder);
        assertPurchaseOrderApprovalRejected(admin, splitOrder);
        assertPurchaseOrderApprovalRejected(submitter, splitOrder);
        procurement.approvePurchaseOrder(approver, 1, splitOrder, "Independent approval");
        assertEquals("APPROVED", procurement.purchaseOrder(admin, 1, splitOrder).status());
        assertEquals(approver.id(), procurement.history(admin, 1, "ORDER", splitOrder).getLast().actorId());
    }

    /** PC-APPROVAL-02: the requisition and purchase-order decision routes surface self-approval errors. */
    @Test
    void selfApprovalsReturnExistingMvcErrorPresentation() throws Exception {
        long requisition = approvalTestRequisition(admin, "REQ-MVC-SELF");
        procurement.submitRequisition(admin, 1, requisition);
        long order = approvalTestOrder(admin, "PO-MVC-SELF");
        procurement.submitPurchaseOrder(admin, 1, order);
        int requisitionHistory = procurement.history(admin, 1, "REQUISITION", requisition).size();
        int orderHistory = procurement.history(admin, 1, "ORDER", order).size();
        int audit = auditCount();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);

        mvc.perform(post("/procurement/requisitions/" + requisition + "/decision").session(session)
                        .param("decision", "APPROVE").param("note", "Self approval"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/procurement/orders/" + order + "/decision").session(session)
                        .param("decision", "APPROVE").param("note", "Self approval"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));

        assertEquals("SUBMITTED", procurement.requisition(admin, 1, requisition).status());
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, order).status());
        assertEquals(requisitionHistory, procurement.history(admin, 1, "REQUISITION", requisition).size());
        assertEquals(orderHistory, procurement.history(admin, 1, "ORDER", order).size());
        assertEquals(audit, auditCount());
    }

    private long approvalTestRequisition(Actor creator, String reference) {
        return procurement.createRequisition(creator, 1, reference, TODAY.plusDays(5), "EUR",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("10.00"))));
    }

    private long approvalTestOrder(Actor creator, String reference) {
        return procurement.createPurchaseOrder(creator, 1, reference, supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("10.00"), "Approval segregation fixture")));
    }

    private void assertRequisitionApprovalRejected(Actor candidate, long requisitionId) {
        int history = procurement.history(admin, 1, "REQUISITION", requisitionId).size();
        int audit = auditCount();
        assertThrows(IllegalArgumentException.class,
                () -> procurement.approveRequisition(candidate, 1, requisitionId, "Invalid self approval"));
        assertEquals("SUBMITTED", procurement.requisition(admin, 1, requisitionId).status());
        assertEquals(history, procurement.history(admin, 1, "REQUISITION", requisitionId).size());
        assertEquals(audit, auditCount());
    }

    private void assertPurchaseOrderApprovalRejected(Actor candidate, long purchaseOrderId) {
        int history = procurement.history(admin, 1, "ORDER", purchaseOrderId).size();
        int audit = auditCount();
        assertThrows(IllegalArgumentException.class,
                () -> procurement.approvePurchaseOrder(candidate, 1, purchaseOrderId, "Invalid self approval"));
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, purchaseOrderId).status());
        assertEquals(history, procurement.history(admin, 1, "ORDER", purchaseOrderId).size());
        assertEquals(audit, auditCount());
    }

    private int auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    /** PROC-IDEM-03: historical replay uses receipt evidence, not current SKU eligibility. */
    @Test
    void receiptReplaySurvivesSkuRetirementAndClosedOrderWithoutNewEffects() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-HISTORY", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("4.00"), "Historical receipt")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-HISTORY", TODAY);
        var payload = List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "LOT.HISTORY", ""));
        long receipt = procurement.recordReceipt(admin, 1, order, "HISTORY-KEY", "HISTORY-RCV", TODAY, payload);
        procurement.cancelPurchaseOrderOpenQuantity(admin, 1, order, "Close balance");
        long openOrder = procurement.createPurchaseOrder(admin, 1, "PO-HISTORY-OPEN", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("4.00"), "New receipt still requires active SKU")));
        procurement.submitPurchaseOrder(admin, 1, openOrder);
        procurement.approvePurchaseOrder(procurementApprover, 1, openOrder, "Approved");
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

    /** PC-018: receipt matching preserves each receipt-time price across amendments and exact retries. */
    @Test
    void receiptMatchingSnapshotKeepsPriceForEachPartialReceiptAndRetry() {
        long order = acknowledgedOrder("PO-MATCH-SNAPSHOT", new BigDecimal("10"), "EUR",
                new BigDecimal("10.00"));
        var firstLines = List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null));
        long first = procurement.recordReceipt(admin, 1, order, "MATCH-SNAPSHOT-1", "MATCH-RCV-1",
                TODAY, firstLines);
        PurchaseReceiptMatchingSnapshot firstSnapshot = procurement.receiptMatchingSnapshot(admin, 1, first);
        var firstLine = firstSnapshot.lines().getFirst();
        assertEquals(new BigDecimal("4.000000"), firstLine.baseQuantity());
        assertEquals("EUR", firstSnapshot.currency());
        assertEquals(supplierOne, firstSnapshot.supplierId());
        assertEquals("PO-MATCH-SNAPSHOT", firstSnapshot.purchaseOrderReference());
        assertEquals("MATCH-SNAPSHOT-1", firstSnapshot.sourceKey());
        assertEquals(PurchaseReceiptValuationStatus.AVAILABLE, firstLine.valuationStatus());
        assertEquals(new BigDecimal("10.0000"), firstLine.sourceUnitPrice());
        assertEquals(new BigDecimal("40.00"), firstLine.sourceExtension());
        int auditCount = auditCount();

        procurement.amendPurchaseOrderLine(admin, 1, order, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Supplier repriced the remaining commitment");
        int auditCountAfterAmendment = auditCount();
        assertEquals(first, procurement.recordReceipt(admin, 1, order, "MATCH-SNAPSHOT-1", "match-rcv-1",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4.000000"), "ea", "", ""))));
        assertEquals(auditCountAfterAmendment, auditCount());
        assertTrue(auditCountAfterAmendment > auditCount);
        assertEquals(firstSnapshot, procurement.receiptMatchingSnapshot(admin, 1, first));
        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "MATCH-SNAPSHOT-1", "MATCH-RCV-1", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("3"), "EA", null, null))));

        long second = procurement.recordReceipt(admin, 1, order, "MATCH-SNAPSHOT-2", "MATCH-RCV-2",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("6"), "EA", null, null)));
        PurchaseReceiptMatchingSnapshot secondSnapshot = procurement.receiptMatchingSnapshot(admin, 1, second);
        var secondLine = secondSnapshot.lines().getFirst();
        assertEquals(new BigDecimal("6.000000"), secondLine.baseQuantity());
        assertEquals(PurchaseReceiptValuationStatus.AVAILABLE, secondLine.valuationStatus());
        assertEquals(new BigDecimal("12.0000"), secondLine.sourceUnitPrice());
        assertEquals(new BigDecimal("72.00"), secondLine.sourceExtension());
        assertEquals(new BigDecimal("4.000000"), firstLine.quantity());
        assertEquals(new BigDecimal("6.000000"), secondLine.quantity());
        assertEquals(new BigDecimal("12.0000"), procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().unitPrice());

        catalog.changeLifecycle(admin, 1, skuId, CatalogLifecycle.DISCONTINUED);
        assertEquals(firstSnapshot, procurement.receiptMatchingSnapshot(admin, 1, first));
        assertEquals(secondSnapshot, procurement.receiptMatchingSnapshot(admin, 1, second));
    }

    /** KS-REC-327: partial PACK receipts retain their receipt-time conversion and reads do not mutate them. */
    @Test
    void receiptMatchingSnapshotCapturesBaseQuantityForPartialPackReceipts() {
        catalog.createUnit(admin, 1, "PACK", "Pack of six", "COUNT", new BigDecimal("6"));
        long order = procurement.createPurchaseOrder(admin, 1, "PO-MATCH-PACK", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "PACK",
                        new BigDecimal("10.00"), "Pack receipt snapshot test")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved pack receipt snapshot");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-PO-MATCH-PACK", TODAY);

        var firstRequest = List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "PACK", null, null));
        var secondRequest = List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("6"), "PACK", null, null));
        long first = procurement.recordReceipt(admin, 1, order, "MATCH-PACK-1", "MATCH-PACK-RCV-1",
                TODAY, firstRequest);
        long second = procurement.recordReceipt(admin, 1, order, "MATCH-PACK-2", "MATCH-PACK-RCV-2",
                TODAY, secondRequest);
        int auditCountBeforeReads = auditCount();
        int receiptLineCountBeforeReads = jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt_line "
                + "WHERE entity_id = 1 AND purchase_order_id = ?", Integer.class, order);
        BigDecimal receivedQuantityBeforeReads = procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().receivedQuantity();

        PurchaseReceiptMatchingSnapshot firstSnapshot = procurement.receiptMatchingSnapshot(admin, 1, first);
        PurchaseReceiptMatchingSnapshot secondSnapshot = procurement.receiptMatchingSnapshot(admin, 1, second);

        assertEquals(new BigDecimal("24.000000"), firstSnapshot.lines().getFirst().baseQuantity());
        assertEquals(new BigDecimal("36.000000"), secondSnapshot.lines().getFirst().baseQuantity());
        assertEquals(auditCountBeforeReads, auditCount());
        assertEquals(receiptLineCountBeforeReads, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt_line "
                + "WHERE entity_id = 1 AND purchase_order_id = ?", Integer.class, order));
        assertEquals(receivedQuantityBeforeReads, procurement.purchaseOrder(admin, 1, order)
                .lines().getFirst().receivedQuantity());

        assertEquals(1, jdbc.update("UPDATE catalog_unit SET factor_to_base = ? WHERE entity_id = ? AND code = ?",
                new BigDecimal("8.00000000"), 1, "PACK"));
        assertEquals(firstSnapshot, procurement.receiptMatchingSnapshot(admin, 1, first));
        assertEquals(secondSnapshot, procurement.receiptMatchingSnapshot(admin, 1, second));
        assertEquals(first, procurement.recordReceipt(admin, 1, order, "MATCH-PACK-1", "MATCH-PACK-RCV-1",
                TODAY, firstRequest));
        assertEquals(firstSnapshot, procurement.receiptMatchingSnapshot(admin, 1, first));
    }

    /** PC-018: foreign-currency source evidence is HELD and never posts stock or a journal. */
    @Test
    void foreignCurrencyReceiptMatchingSnapshotIsHeldWithoutPostingEffects() {
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY, new BigDecimal("0.90000000"));
        long order = acknowledgedOrder("PO-MATCH-USD", BigDecimal.ONE, "USD", new BigDecimal("12.00"));
        long receipt = procurement.recordReceipt(admin, 1, order, "MATCH-USD-SOURCE", "MATCH-USD-RCV",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        int auditCount = auditCount();

        PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(admin, 1, receipt);

        assertEquals("USD", snapshot.currency());
        assertEquals(PurchaseReceiptValuationStatus.HELD, snapshot.lines().getFirst().valuationStatus());
        assertEquals("USD", snapshot.lines().getFirst().currency());
        assertEquals(new BigDecimal("12.0000"), snapshot.lines().getFirst().sourceUnitPrice());
        assertEquals(new BigDecimal("12.00"), snapshot.lines().getFirst().sourceExtension());
        assertEquals(auditCount, auditCount());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = 1",
                Integer.class));
    }

    /** PC-018: matching evidence is administrator-only and scoped to the requested entity. */
    @Test
    void receiptMatchingSnapshotEnforcesViewerAndEntityBoundaries() {
        long order = acknowledgedOrder("PO-MATCH-ACCESS", BigDecimal.ONE, "EUR", new BigDecimal("8.00"));
        long receipt = procurement.recordReceipt(admin, 1, order, "MATCH-ACCESS-SOURCE", "MATCH-ACCESS-RCV",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        Actor viewer = platform.localActor("viewer");
        platform.createLegalEntity(admin, "MATCH-OTHER", "Other matching books", "GBP");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("MATCH-OTHER")).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class,
                () -> procurement.receiptMatchingSnapshot(viewer, 1, receipt));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.receiptMatchingSnapshot(admin, otherEntity, receipt));
    }

    /** PC-018: a later over-receipt rolls back every earlier line snapshot and quantity update. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void failedMultiLineReceiptRollsBackItsSnapshotsAndOrderQuantities() {
        long order = acknowledgedPurchaseOrderWithTwoLines();
        int auditsBefore = auditCount();

        assertThrows(IllegalArgumentException.class, () -> procurement.recordReceipt(admin, 1, order,
                "MATCH-ROLLBACK-SOURCE", "MATCH-ROLLBACK-RCV", TODAY, List.of(
                        new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null),
                        new PurchaseReceiptLineRequest(2, new BigDecimal("1.1"), "EA", null, null))));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt "
                + "WHERE entity_id = 1 AND source_key = 'MATCH-ROLLBACK-SOURCE'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_receipt_line "
                + "WHERE entity_id = 1 AND purchase_order_id = ?", Integer.class, order));
        assertEquals(BigDecimal.ZERO.setScale(6), jdbc.queryForObject("SELECT SUM(received_quantity) "
                + "FROM procurement_purchase_order_line WHERE entity_id = 1 AND purchase_order_id = ?",
                BigDecimal.class, order));
        assertEquals(auditsBefore, auditCount());
    }

    private long acknowledgedOrder(String reference, BigDecimal quantity, String currency, BigDecimal price) {
        long order = procurement.createPurchaseOrder(admin, 1, reference, supplierOne, currency, TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", price, "Receipt snapshot test")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved receipt snapshot");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-" + reference, TODAY);
        return order;
    }

    private long acknowledgedPurchaseOrderWithTwoLines() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-MATCH-ROLLBACK", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                                new BigDecimal("10.00"), "First snapshot line"),
                        new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                                new BigDecimal("11.00"), "Second snapshot line")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved receipt rollback");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-MATCH-ROLLBACK", TODAY);
        return order;
    }

    /** PROC-AMEND-02: the maximum accepted reason survives both immutable snapshot and history. */
    @Test
    void maximumAmendmentReasonFitsHistoryAndPreservesOriginalSnapshot() {
        long order = procurement.createPurchaseOrder(admin, 1, "PO-REASON", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("4.00"), "Amendment reason")));
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, amended, "Approved");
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
        procurement.approvePurchaseOrder(procurementApprover, 1, recovery, "Approved");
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
        procurement.approveRequisition(procurementApprover, 1, sourced, "Within purchasing limit");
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

    /** PROC-PIPELINE-01: committed remaining net includes only positive lines and stays per currency. */
    @Test
    void purchasePipelineAggregatesAmendedPartialReceiptsAndExcludesUncommittedOrZeroLines() {
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY, new BigDecimal("0.90000000"));
        long approved = procurement.createPurchaseOrder(admin, 1, "PIPE-APPROVED", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("10.00"), "Approved pipeline order")));
        procurement.submitPurchaseOrder(admin, 1, approved);
        procurement.approvePurchaseOrder(procurementApprover, 1, approved, "Approved pipeline order");
        long acknowledged = acknowledgedOrder("PIPE-ACK-EUR", new BigDecimal("4"), "EUR",
                new BigDecimal("8.00"));

        long partial = procurement.createPurchaseOrder(admin, 1, "PIPE-PARTIAL", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA",
                                new BigDecimal("5.00"), "Amended line"),
                        new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                                new BigDecimal("100.00"), "Fully received line")));
        procurement.submitPurchaseOrder(admin, 1, partial);
        procurement.approvePurchaseOrder(procurementApprover, 1, partial, "Approved pipeline order");
        procurement.acknowledgePurchaseOrder(admin, 1, partial, "ACK-PIPE-PARTIAL", TODAY);
        procurement.amendPurchaseOrderLine(admin, 1, partial, 1, new BigDecimal("12"),
                new BigDecimal("3.75"), "Supplier repriced the open commitment");
        procurement.setLandedCostEstimate(admin, 1, partial, 1, new BigDecimal("25.00"), "Freight estimate");
        procurement.recordReceipt(admin, 1, partial, "PIPE-PARTIAL-RECEIPT", "PIPE-PARTIAL-RCV", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null),
                        new PurchaseReceiptLineRequest(2, BigDecimal.ONE, "EA", null, null)));

        long submitted = procurement.createPurchaseOrder(admin, 1, "PIPE-SUBMITTED", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA",
                        new BigDecimal("100.00"), "Not yet approved")));
        procurement.submitPurchaseOrder(admin, 1, submitted);
        long usd = acknowledgedOrder("PIPE-USD", new BigDecimal("3"), "USD", new BigDecimal("5.50"));

        var partialBeforeRead = procurement.purchaseOrder(admin, 1, partial);
        int historyBeforeRead = procurement.history(admin, 1, "ORDER", partial).size();
        int auditBeforeRead = auditCount();
        List<PurchasePipelineLine> pipeline = procurement.purchasePipeline(admin, 1);

        assertEquals(2, pipeline.size());
        assertEquals("EUR", pipeline.get(0).currency());
        assertEquals(3, pipeline.get(0).orderCount());
        assertEquals(0, new BigDecimal("82.00").compareTo(pipeline.get(0).remainingNet()));
        assertEquals("USD", pipeline.get(1).currency());
        assertEquals(1, pipeline.get(1).orderCount());
        assertEquals(0, new BigDecimal("16.50").compareTo(pipeline.get(1).remainingNet()));
        assertEquals(partialBeforeRead, procurement.purchaseOrder(admin, 1, partial));
        assertEquals(historyBeforeRead, procurement.history(admin, 1, "ORDER", partial).size());
        assertEquals(auditBeforeRead, auditCount());
        assertEquals(pipeline, procurement.purchasePipeline(platform.localActor("viewer"), 1));
        assertThrows(UnsupportedOperationException.class, pipeline::clear);
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, submitted).status());
        assertEquals("PARTIALLY_RECEIVED", procurement.purchaseOrder(admin, 1, partial).status());
        assertEquals("ACKNOWLEDGED", procurement.purchaseOrder(admin, 1, acknowledged).status());
        assertEquals("ACKNOWLEDGED", procurement.purchaseOrder(admin, 1, usd).status());
    }

    /** PROC-PIPELINE-02: the aggregate reads only the authorized entity's committed orders. */
    @Test
    void purchasePipelineIsEntityScopedAndRequiresEntityReadAccess() {
        platform.createLegalEntity(admin, "PIPELINE-OTHER", "Other pipeline entity", "GBP");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("PIPELINE-OTHER")).findFirst().orElseThrow().id();
        long otherSupplier = crm.createAccount(admin, otherEntity, "PIPELINE-SUPPLIER", "Pipeline Supplier",
                AccountType.ORGANIZATION, null, null, "PIPELINE-VENDOR");
        catalog.createFamily(admin, otherEntity, "PIPELINE-FAMILY", "Pipeline parts");
        catalog.createCategory(admin, otherEntity, "PIPELINE-CATEGORY", "Pipeline category", null);
        catalog.createUnit(admin, otherEntity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long otherSku = catalog.createProduct(admin, otherEntity, "PIPELINE-SKU", "Pipeline item",
                "PIPELINE-FAMILY", "PIPELINE-CATEGORY", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(admin, otherEntity, otherSku, CatalogLifecycle.ACTIVE);
        long otherOrder = procurement.createPurchaseOrder(admin, otherEntity, "PIPELINE-OTHER-PO", otherSupplier,
                "GBP", TODAY, List.of(new PurchaseOrderLineRequest(otherSku, new BigDecimal("2"), "EA",
                        new BigDecimal("7.00"), "Other entity commitment")));
        procurement.submitPurchaseOrder(admin, otherEntity, otherOrder);
        procurement.approvePurchaseOrder(procurementApprover, otherEntity, otherOrder, "Approved other entity order");

        assertTrue(procurement.purchasePipeline(admin, 1).isEmpty());
        List<PurchasePipelineLine> otherPipeline = procurement.purchasePipeline(admin, otherEntity);
        assertEquals(1, otherPipeline.size());
        assertEquals("GBP", otherPipeline.getFirst().currency());
        assertEquals(1, otherPipeline.getFirst().orderCount());
        assertEquals(0, new BigDecimal("14.00").compareTo(otherPipeline.getFirst().remainingNet()));

        Actor viewer = platform.localActor("viewer");
        assertTrue(procurement.purchasePipeline(viewer, 1).isEmpty());
        platform.setViewerEntityAccess(admin, otherEntity, false);
        assertThrows(SecurityException.class, () -> procurement.purchasePipeline(viewer, otherEntity));
    }

    /** PROC-RECEIPT-SUMMARY-01: receipt dates, currencies and source valuation states remain distinct. */
    @Test
    @Transactional
    void purchaseReceiptSummaryGroupsInclusiveDatesAndPreservesReturnIdentity() {
        long eurOrder = procurement.createPurchaseOrder(admin, 1, "RECEIPT-SUMMARY-EUR", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("0.3350"), "Rounded source price")));
        procurement.submitPurchaseOrder(admin, 1, eurOrder);
        procurement.approvePurchaseOrder(procurementApprover, 1, eurOrder, "Approved summary order");
        procurement.acknowledgePurchaseOrder(admin, 1, eurOrder, "ACK-RECEIPT-SUMMARY-EUR", TODAY);
        long firstReceipt = procurement.recordReceipt(admin, 1, eurOrder, "SUMMARY-EUR-A", "SUMMARY-RECEIPT-A",
                TODAY, List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        long unavailableReceipt = procurement.recordReceipt(admin, 1, eurOrder, "SUMMARY-EUR-B",
                "SUMMARY-RECEIPT-B", TODAY.plusDays(1),
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        jdbc.update("UPDATE procurement_receipt_line SET source_currency = NULL, source_unit_price = NULL, "
                        + "source_extension = NULL, valuation_status = 'UNAVAILABLE' "
                        + "WHERE entity_id = 1 AND receipt_id = ? AND line_number = 1",
                unavailableReceipt);
        long returned = procurement.returnToSupplier(admin, 1, firstReceipt, 1,
                "SUMMARY-RETURN", BigDecimal.ONE, TODAY.plusDays(2), "Return after report period");
        long reversal = procurement.reverseSupplierReturn(admin, 1, returned,
                "SUMMARY-REVERSAL", TODAY.plusDays(3), "Reverse return after report period");

        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY, new BigDecimal("0.90000000"));
        long usdOrder = procurement.createPurchaseOrder(admin, 1, "RECEIPT-SUMMARY-USD", supplierTwo, "USD", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                        new BigDecimal("5.00"), "Held source amount")));
        procurement.submitPurchaseOrder(admin, 1, usdOrder);
        procurement.approvePurchaseOrder(procurementApprover, 1, usdOrder, "Approved foreign-currency order");
        procurement.acknowledgePurchaseOrder(admin, 1, usdOrder, "ACK-RECEIPT-SUMMARY-USD", TODAY);
        procurement.recordReceipt(admin, 1, usdOrder, "SUMMARY-USD-A", "SUMMARY-RECEIPT-USD-A",
                TODAY.plusDays(1), List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        procurement.recordReceipt(admin, 1, usdOrder, "SUMMARY-USD-OUTSIDE", "SUMMARY-RECEIPT-USD-OUTSIDE",
                TODAY.plusDays(2), List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        long openPipelineOrder = acknowledgedOrder("RECEIPT-SUMMARY-PIPELINE", new BigDecimal("2"), "EUR",
                new BigDecimal("6.00"));

        int historyBeforeRead = procurement.history(admin, 1, "ORDER", eurOrder).size();
        int auditBeforeRead = auditCount();
        PurchaseReceiptSummary summary = procurement.purchaseReceiptSummary(admin, 1, TODAY, TODAY.plusDays(1));
        assertEquals(1, summary.entityId());
        assertEquals(TODAY, summary.fromDate());
        assertEquals(TODAY.plusDays(1), summary.toDate());
        assertEquals(3, summary.receiptCount());
        assertEquals(3, summary.lineCount());
        assertEquals(1, summary.availableLineCount());
        assertEquals(1, summary.heldLineCount());
        assertEquals(1, summary.unavailableLineCount());
        assertEquals(3, summary.groups().size());

        var available = summary.groups().stream().filter(group -> group.purchaseOrderId() == eurOrder
                && group.valuationStatus() == PurchaseReceiptValuationStatus.AVAILABLE).findFirst().orElseThrow();
        assertEquals("EUR", available.sourceCurrency());
        assertEquals(1, available.receiptCount());
        assertEquals(1, available.lineCount());
        assertEquals(new BigDecimal("0.34"), available.sourceExtension());
        assertEquals(1, available.supplierReturns().size());
        var returnEvidence = available.supplierReturns().getFirst();
        assertEquals(returned, returnEvidence.supplierReturnId());
        assertEquals(firstReceipt, returnEvidence.receiptId());
        assertEquals("SUMMARY-RETURN", returnEvidence.returnReference());
        assertEquals("REVERSED", returnEvidence.status());
        assertFalse(returnEvidence.financiallyPosted());
        assertEquals(reversal, returnEvidence.reversalId());
        assertEquals("SUMMARY-REVERSAL", returnEvidence.reversalReference());
        assertEquals(TODAY.plusDays(3), returnEvidence.reversedOn());

        var unavailable = summary.groups().stream().filter(group -> group.purchaseOrderId() == eurOrder
                && group.valuationStatus() == PurchaseReceiptValuationStatus.UNAVAILABLE)
                .findFirst().orElseThrow();
        assertNull(unavailable.sourceCurrency());
        assertNull(unavailable.sourceExtension());
        var held = summary.groups().stream().filter(group -> group.purchaseOrderId() == usdOrder).findFirst().orElseThrow();
        assertEquals(PurchaseReceiptValuationStatus.HELD, held.valuationStatus());
        assertEquals("USD", held.sourceCurrency());
        assertEquals(new BigDecimal("5.00"), held.sourceExtension());
        assertTrue(summary.groups().stream().noneMatch(group -> group.purchaseOrderId() == openPipelineOrder));
        assertEquals(1, procurement.purchasePipeline(admin, 1).size());
        assertEquals(new BigDecimal("12.00"), procurement.purchasePipeline(admin, 1).getFirst().remainingNet());
        assertEquals(summary, procurement.purchaseReceiptSummary(admin, 1, TODAY, TODAY.plusDays(1)));
        assertThrows(UnsupportedOperationException.class, summary.groups()::clear);
        assertEquals(historyBeforeRead, procurement.history(admin, 1, "ORDER", eurOrder).size());
        assertEquals(auditBeforeRead, auditCount());
        assertThrows(SecurityException.class, () -> procurement.purchaseReceiptSummary(
                platform.localActor("viewer"), 1, TODAY, TODAY.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.purchaseReceiptSummary(admin, 1, TODAY.plusDays(1), TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.purchaseReceiptSummary(admin, 1, null, TODAY));
        var empty = procurement.purchaseReceiptSummary(admin, 1, TODAY.plusDays(4), TODAY.plusDays(5));
        assertEquals(0, empty.receiptCount());
        assertTrue(empty.groups().isEmpty());
        platform.createLegalEntity(admin, "SUM-OTHER", "Other receipt summary", "GBP");
        long otherEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("SUM-OTHER")).findFirst().orElseThrow().id();
        assertEquals(0, procurement.purchaseReceiptSummary(admin, otherEntity, TODAY, TODAY.plusDays(1))
                .receiptCount());
    }

    /** PROC-PIPELINE-03: each outstanding source line rounds HALF_UP before currency aggregation. */
    @Test
    @Transactional
    void purchasePipelineRoundsEachLineBeforeSumming() {
        acknowledgedOrder("PIPE-ROUND-A", BigDecimal.ONE, "EUR", new BigDecimal("0.3350"));
        acknowledgedOrder("PIPE-ROUND-B", BigDecimal.ONE, "EUR", new BigDecimal("0.3350"));

        List<PurchasePipelineLine> pipeline = procurement.purchasePipeline(admin, 1);
        assertEquals(1, pipeline.size());
        assertEquals(2, pipeline.getFirst().orderCount());
        assertEquals(0, new BigDecimal("0.68").compareTo(pipeline.getFirst().remainingNet()));
    }

    /** PC-APPROVAL-DETAIL-01: off-page approvals remain reachable and keep current authorization/amount limits. */
    @Test
    void offPageRequisitionAndPurchaseOrderActionsRemainAdminAndLimitBound() throws Exception {
        platform.setEntityPageSize(admin, 1, 5);
        procurement.configure(admin, 1, new BigDecimal("1.00"), BigDecimal.ZERO);
        long requisition = procurement.createRequisition(admin, 1, "REQ-PAGED-TARGET", TODAY.plusDays(2), "EUR",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("0.25"))));
        for (int filler = 0; filler < 5; filler++) {
            procurement.createRequisition(admin, 1, "REQ-PAGED-FILLER-" + filler, TODAY.plusDays(2), "EUR",
                    List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", new BigDecimal("0.25"))));
        }

        long order = procurement.createPurchaseOrder(admin, 1, "PO-PAGED-TARGET", supplierOne, "EUR", TODAY,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("2.00"), "Above approval limit")));
        for (int filler = 0; filler < 5; filler++) {
            procurement.createPurchaseOrder(admin, 1, "PO-PAGED-FILLER-" + filler, supplierOne, "EUR", TODAY,
                    List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                            new BigDecimal("0.25"), "Within approval limit")));
        }

        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute("persona", "admin");
        adminSession.setAttribute("entityId", 1L);
        MockHttpSession approverSession = new MockHttpSession();
        approverSession.setAttribute("persona", "procurement-approver");
        approverSession.setAttribute("entityId", 1L);
        mvc.perform(get("/procurement").session(adminSession)
                        .param("text", "REQ-PAGED").param("requisitionStatus", "DRAFT")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/procurement/requisitions/" + requisition + "\"")));
        mvc.perform(get("/procurement").session(adminSession)
                        .param("text", "PO-PAGED").param("orderStatus", "DRAFT")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/procurement/orders/" + order + "\"")));

        MockHttpSession viewerSession = new MockHttpSession();
        viewerSession.setAttribute("persona", "viewer");
        viewerSession.setAttribute("entityId", 1L);
        mvc.perform(get("/procurement/requisitions/" + requisition).session(viewerSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/procurement/requisitions/" + requisition + "/submit"))));
        mvc.perform(post("/procurement/requisitions/" + requisition + "/submit").session(viewerSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals("DRAFT", procurement.requisition(admin, 1, requisition).status());

        mvc.perform(get("/procurement/requisitions/" + requisition).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "/procurement/requisitions/" + requisition + "/submit")));
        mvc.perform(post("/procurement/requisitions/" + requisition + "/submit").session(adminSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        mvc.perform(get("/procurement/requisitions/" + requisition).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "name=\"decision\" value=\"APPROVE\"")));
        mvc.perform(post("/procurement/requisitions/" + requisition + "/decision").session(approverSession)
                        .param("decision", "APPROVE").param("note", "Within administrator limit"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("APPROVED", procurement.requisition(admin, 1, requisition).status());

        mvc.perform(get("/procurement/orders/" + order).session(viewerSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/procurement/orders/" + order + "/submit"))));
        mvc.perform(post("/procurement/orders/" + order + "/submit").session(viewerSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals("DRAFT", procurement.purchaseOrder(admin, 1, order).status());

        mvc.perform(get("/procurement/orders/" + order).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "/procurement/orders/" + order + "/submit")));
        mvc.perform(post("/procurement/orders/" + order + "/submit").session(adminSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        mvc.perform(get("/procurement/orders/" + order).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "name=\"decision\" value=\"APPROVE\"")));
        mvc.perform(post("/procurement/orders/" + order + "/decision").session(approverSession)
                        .param("decision", "APPROVE").param("note", "Above configured limit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString(
                        "Purchase order exceeds the configured administrator approval limit")));
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, order).status());
        assertEquals(List.of("DRAFT", "SUBMITTED"), procurement.history(admin, 1, "ORDER", order).stream()
                .map(event -> event.status()).toList());
        mvc.perform(post("/procurement/orders/" + order + "/decision").session(adminSession)
                        .param("decision", "REJECT").param("note", "Approval limit exceeded"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("REJECTED", procurement.purchaseOrder(admin, 1, order).status());
    }

    /** PC-002/003: real control transitions and terminal contracts preserve scoped history and audit. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierControlAndContractBoundariesPreserveHistory() {
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        procurement.setSupplierBlocked(admin, 1, supplierOne, false, null);
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        for (String reason : java.util.Arrays.asList(null, " ", "X".repeat(241))) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.setSupplierBlocked(admin, 1, supplierOne, true, reason));
        }
        assertFalse(procurement.supplierBlocked(admin, 1, supplierOne));
        procurement.setSupplierBlocked(admin, 1, supplierOne, true, " Procurement review ");
        var controlHistory = procurement.history(admin, 1, "supplier", supplierOne);
        assertEquals("Procurement review", controlHistory.getFirst().note());
        procurement.setSupplierBlocked(admin, 1, supplierOne, true, null);
        assertEquals(controlHistory, procurement.history(admin, 1, "SUPPLIER", supplierOne));
        procurement.setSupplierBlocked(admin, 1, supplierOne, false, "Review complete");
        assertEquals(2, procurement.history(admin, 1, "SUPPLIER", supplierOne).size());

        for (LocalDate[] dates : List.of(new LocalDate[]{null, TODAY}, new LocalDate[]{TODAY, null},
                new LocalDate[]{TODAY, TODAY.minusDays(1)})) {
            assertThrows(IllegalArgumentException.class, () -> procurement.createSupplierContract(admin, 1,
                    supplierOne, "BOUNDARY-CONTRACT", "EUR", dates[0], dates[1]));
        }
        assertEquals(0, procurement.searchSupplierContracts(admin, 1, "", null, 0, 100).total());
        long contract = procurement.createSupplierContract(admin, 1, supplierOne,
                " boundary-contract ", "eur", TODAY, TODAY);
        var created = procurement.history(admin, 1, "CONTRACT", contract);
        procurement.changeSupplierContractStatus(admin, 1, contract, "draft");
        assertEquals(created, procurement.history(admin, 1, "CONTRACT", contract));
        procurement.changeSupplierContractStatus(admin, 1, contract, "active");
        assertThrows(IllegalArgumentException.class,
                () -> procurement.changeSupplierContractStatus(admin, 1, contract, "DRAFT"));
        procurement.changeSupplierContractStatus(admin, 1, contract, "CLOSED");
        var closed = procurement.history(admin, 1, "CONTRACT", contract);
        procurement.changeSupplierContractStatus(admin, 1, contract, "CLOSED");
        for (String target : java.util.Arrays.asList("ACTIVE", "DRAFT", "OPEN", null)) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.changeSupplierContractStatus(admin, 1, contract, target));
        }
        assertEquals(closed, procurement.history(admin, 1, "CONTRACT", contract));
        assertEquals(3, closed.size());
        assertThrows(IllegalArgumentException.class, () -> procurement.createSupplierContract(admin, 1,
                supplierOne, "BOUNDARY-CONTRACT", "EUR", TODAY, TODAY));
        long direct = procurement.createSupplierContract(admin, 1, supplierOne, "DIRECT-CLOSE", "GBP", TODAY, TODAY);
        procurement.changeSupplierContractStatus(admin, 1, direct, "CLOSED");
        assertEquals(2, procurement.history(admin, 1, "CONTRACT", direct).size());
    }

    /** PC-001/004/014: eligibility and invalid prices/units cannot replace a live supplier snapshot. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void supplierCatalogEligibilityAndInputBoundariesAreAtomic() {
        long item = procurement.setSupplierCatalogItem(admin, 1, supplierOne, skuId,
                "ELIGIBLE", "EA", BigDecimal.ZERO, "EUR", 0);
        var before = procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100);
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        for (int lead : new int[]{-1, 3651}) {
            assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                    supplierOne, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, "EUR", lead));
        }
        for (BigDecimal price : java.util.Arrays.asList(null, new BigDecimal("-0.0001"), new BigDecimal("0.00001"))) {
            assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                    supplierOne, skuId, "ELIGIBLE", "EA", price, "EUR", 7));
        }
        for (String unit : java.util.Arrays.asList(null, "bad unit", "U".repeat(21), "MISSING")) {
            assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                    supplierOne, skuId, "ELIGIBLE", unit, BigDecimal.ONE, "EUR", 7));
        }
        for (String currency : java.util.Arrays.asList(null, "JPY")) {
            assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                    supplierOne, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, currency, 7));
        }
        for (String code : java.util.Arrays.asList(null, "bad code", "C".repeat(61))) {
            assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                    supplierOne, skuId, code, "EA", BigDecimal.ONE, "EUR", 7));
        }
        assertThrows(SecurityException.class, () -> procurement.setSupplierCatalogItem(platform.localActor("viewer"),
                1, supplierOne, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, "EUR", 7));
        assertThrows(SecurityException.class, () -> procurement.configure(null, 1, BigDecimal.ONE, BigDecimal.ZERO));
        assertEquals(before, procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100));
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));

        long customer = crm.createAccount(admin, 1, "ONLY-CUSTOMER", "Customer only", AccountType.ORGANIZATION,
                null, "CUSTOMER-ONLY", null);
        assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                customer, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, "EUR", 7));
        procurement.setSupplierBlocked(admin, 1, supplierOne, true, "Qualification expired");
        assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                supplierOne, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, "EUR", 7));
        procurement.setSupplierBlocked(admin, 1, supplierOne, false, "Qualification renewed");
        catalog.changeLifecycle(admin, 1, skuId, CatalogLifecycle.DISCONTINUED);
        assertThrows(IllegalArgumentException.class, () -> procurement.setSupplierCatalogItem(admin, 1,
                supplierOne, skuId, "ELIGIBLE", "EA", BigDecimal.ONE, "EUR", 7));
        assertEquals(before, procurement.searchSupplierCatalog(admin, 1, "", null, 0, 100));
        crm.mergeAccounts(admin, 1, supplierTwo, supplierOne);
        assertThrows(IllegalArgumentException.class,
                () -> procurement.supplierBlocked(admin, 1, supplierTwo));
        assertEquals(item, before.entries().getFirst().id());
    }

    /** PC-005/014: policy validation leaves settings unchanged; weighted ratings use exact bounded scores. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void settingsAndSupplierRatingBoundariesPreservePriorValues() {
        procurement.configure(admin, 1, BigDecimal.ZERO, BigDecimal.ZERO);
        var settings = jdbc.queryForMap("SELECT approval_limit, over_receipt_percent FROM procurement_settings WHERE entity_id = 1");
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        for (BigDecimal amount : java.util.Arrays.asList(null, new BigDecimal("-0.01"), new BigDecimal("0.001"))) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.configure(admin, 1, amount, BigDecimal.ZERO));
        }
        for (BigDecimal percent : java.util.Arrays.asList(null, new BigDecimal("-0.01"),
                new BigDecimal("0.001"), new BigDecimal("100.01"))) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.configure(admin, 1, BigDecimal.ZERO, percent));
        }
        assertEquals(settings, jdbc.queryForMap("SELECT approval_limit, over_receipt_percent FROM procurement_settings WHERE entity_id = 1"));
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        procurement.configure(admin, 1, BigDecimal.ZERO, new BigDecimal("100.00"));
        assertEquals(new BigDecimal("100.00"), jdbc.queryForObject(
                "SELECT over_receipt_percent FROM procurement_settings WHERE entity_id = 1", BigDecimal.class));
        assertThrows(IllegalArgumentException.class, () -> procurement.supplierRating(admin, 1, supplierOne));
        for (int[] scores : List.of(new int[]{0, 3, 3}, new int[]{6, 3, 3}, new int[]{3, 0, 3},
                new int[]{3, 6, 3}, new int[]{3, 3, 0}, new int[]{3, 3, 6})) {
            assertThrows(IllegalArgumentException.class, () -> procurement.rateSupplier(admin, 1, supplierOne,
                    TODAY, scores[0], scores[1], scores[2], "Invalid score"));
        }
        assertThrows(IllegalArgumentException.class, () -> procurement.rateSupplier(admin, 1, supplierOne,
                null, 3, 3, 3, "Missing date"));
        assertThrows(IllegalArgumentException.class, () -> procurement.rateSupplier(admin, 1, supplierOne,
                TODAY, 3, 3, 3, "X".repeat(241)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_supplier_rating", Integer.class));
        procurement.rateSupplier(admin, 1, supplierOne, TODAY, 1, 1, 1, null);
        procurement.rateSupplier(admin, 1, supplierOne, TODAY.plusDays(1), 5, 5, 5, " ");
        var rating = procurement.supplierRating(admin, 1, supplierOne);
        assertEquals(2, rating.observationCount());
        assertEquals(3, rating.deliveryScore());
        assertEquals(3, rating.qualityScore());
        assertEquals(3, rating.serviceScore());
        assertEquals(new BigDecimal("3.00"), rating.weightedScore());
    }

    /** PC-005/006/010: invalid line sets leave no document/history and terminal requisitions stay terminal. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void requisitionAndOrderInputBoundariesLeaveNoPartialDocuments() {
        var line = new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", BigDecimal.ONE);
        for (List<ProcurementRequestLine> lines : java.util.Arrays.<List<ProcurementRequestLine>>asList(null, List.<ProcurementRequestLine>of(),
                java.util.Collections.singletonList(null), java.util.Collections.nCopies(101, line))) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.createRequisition(admin, 1, "REQ-BOUND", TODAY, "EUR", lines));
        }
        var orderLine = new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA", BigDecimal.ONE, "Item");
        for (List<PurchaseOrderLineRequest> lines : java.util.Arrays.<List<PurchaseOrderLineRequest>>asList(null, List.<PurchaseOrderLineRequest>of(),
                java.util.Collections.singletonList(null), java.util.Collections.nCopies(101, orderLine))) {
            assertThrows(IllegalArgumentException.class, () -> procurement.createPurchaseOrder(admin, 1,
                    "PO-BOUND", supplierOne, "EUR", TODAY, lines));
        }
        for (BigDecimal quantity : java.util.Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"),
                new BigDecimal("0.0000001"))) {
            assertThrows(IllegalArgumentException.class, () -> procurement.createRequisition(admin, 1,
                    "REQ-BOUND", TODAY, "EUR", List.of(new ProcurementRequestLine(skuId, quantity, "EA", BigDecimal.ONE))));
        }
        assertEquals(0, procurement.searchRequisitions(admin, 1, "", "", 0, 100).total());
        assertEquals(0, procurement.searchPurchaseOrders(admin, 1, "", "", 0, 100).total());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM procurement_history", Integer.class));
        long requisition = procurement.createRequisition(admin, 1, "REQ-BOUND", TODAY, "EUR", List.of(line));
        procurement.submitRequisition(admin, 1, requisition);
        procurement.cancelRequisition(admin, 1, requisition, "Not required");
        var cancelled = procurement.requisition(admin, 1, requisition);
        var history = procurement.history(admin, 1, "REQUISITION", requisition);
        assertEquals("CANCELLED", cancelled.status());
        assertEquals(new BigDecimal("0.000000"), cancelled.lines().getFirst().approvedQuantity());
        for (Runnable action : List.<Runnable>of(
                () -> procurement.submitRequisition(admin, 1, requisition),
                () -> procurement.approveRequisition(procurementApprover, 1, requisition, "Too late"),
                () -> procurement.rejectRequisition(admin, 1, requisition, "Too late"),
                () -> procurement.cancelRequisition(admin, 1, requisition, "Again"))) {
            assertThrows(IllegalArgumentException.class, action::run);
        }
        assertEquals(cancelled, procurement.requisition(admin, 1, requisition));
        assertEquals(history, procurement.history(admin, 1, "REQUISITION", requisition));
        long maximum = procurement.createRequisition(admin, 1, "REQ-MAX", TODAY, "EUR",
                java.util.Collections.nCopies(100, line));
        assertEquals(100, procurement.requisition(admin, 1, maximum).lines().size());
    }

    /** PC-007/008/009: RFQ invitations, bid completeness and terminal decisions are checked server-side. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void rfqAndBidEligibilityPreserveUnchangedSnapshotsOnRejection() {
        long req = procurement.createRequisition(admin, 1, "REQ-RULES", TODAY, "EUR",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE, "EA", BigDecimal.TEN)));
        assertThrows(IllegalArgumentException.class, () -> procurement.createRequestForQuote(admin, 1,
                "RFQ-RULES", req, TODAY, List.of(supplierOne, supplierTwo)));
        procurement.submitRequisition(admin, 1, req);
        procurement.approveRequisition(procurementApprover, 1, req, "Approved");
        for (List<Long> suppliers : java.util.Arrays.asList(null, List.<Long>of(), List.of(supplierOne),
                List.of(supplierOne, supplierOne), java.util.stream.LongStream.range(1, 22).boxed().toList())) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.createRequestForQuote(admin, 1, "RFQ-RULES", req, TODAY, suppliers));
        }
        long expired = procurement.createRequestForQuote(admin, 1, "RFQ-PAST", req, TODAY.minusDays(1),
                List.of(supplierOne, supplierTwo));
        assertThrows(IllegalArgumentException.class, () -> procurement.openRequestForQuote(admin, 1, expired));
        assertEquals("DRAFT", procurement.requestForQuote(admin, 1, expired).status());
        procurement.closeRequestForQuote(admin, 1, expired, "Window expired");
        long rfq = procurement.createRequestForQuote(admin, 1, "RFQ-RULES", req, TODAY,
                List.of(supplierOne, supplierTwo));
        var offer = new SupplierOfferLine(skuId, BigDecimal.ONE, "EA", BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class,
                () -> procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY, List.of(offer)));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-NO-AWARD", TODAY));
        procurement.openRequestForQuote(admin, 1, rfq);
        var open = procurement.requestForQuote(admin, 1, rfq);
        for (List<SupplierOfferLine> offers : java.util.Arrays.<List<SupplierOfferLine>>asList(null, List.<SupplierOfferLine>of(),
                java.util.Collections.singletonList(null), List.of(offer, offer),
                List.of(new SupplierOfferLine(skuId + 9999, BigDecimal.ONE, "EA", BigDecimal.ONE)),
                List.of(new SupplierOfferLine(skuId, BigDecimal.TEN, "EA", BigDecimal.ONE)),
                List.of(new SupplierOfferLine(skuId, BigDecimal.ONE, "PAIR", BigDecimal.ONE)))) {
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY, offers));
        }
        assertThrows(IllegalArgumentException.class,
                () -> procurement.submitBid(admin, 1, rfq, supplierOne, "USD", TODAY, List.of(offer)));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY.minusDays(1), List.of(offer)));
        assertTrue(procurement.bids(admin, 1, rfq).isEmpty());
        assertEquals(open, procurement.requestForQuote(admin, 1, rfq));
        long bid = procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY, List.of(offer));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.submitBid(admin, 1, rfq, supplierOne, "EUR", TODAY, List.of(offer)));
        procurement.withdrawBid(admin, 1, rfq, bid, "Withdrawn");
        assertThrows(IllegalArgumentException.class,
                () -> procurement.withdrawBid(admin, 1, rfq, bid, "Again"));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.selectBid(admin, 1, rfq, bid, "Cannot select a withdrawn bid"));
        procurement.closeRequestForQuote(admin, 1, rfq, "No remaining bid");
        var closed = procurement.history(admin, 1, "RFQ", rfq);
        procurement.closeRequestForQuote(admin, 1, rfq, null);
        assertEquals(closed, procurement.history(admin, 1, "RFQ", rfq));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.selectBid(admin, 1, rfq, bid, "Closed"));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.withdrawBid(admin, 1, rfq, bid, "Closed"));
    }

    /** PC-001/015: every public search enforces bounds, literal text, paging and entity scope. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void publicSearchAndDocumentReadsPreserveEntityScopeAndImmutableSnapshots() {
        procurement.createSupplierContract(admin, 1, supplierOne, "READ-CONTRACT", "EUR", TODAY, TODAY);
        procurement.setSupplierCatalogItem(admin, 1, supplierOne, skuId, "READ-CATALOG", "EA", BigDecimal.ONE, "EUR", 1);
        long rfq = openRfqWithTwoBids("RFQ-READ");
        long req = procurement.requestForQuote(admin, 1, rfq).requisitionId();
        long bid = procurement.bids(admin, 1, rfq).getFirst().id();
        procurement.selectBid(admin, 1, rfq, bid, "Approved comparison");
        long order = procurement.createPurchaseOrderFromAward(admin, 1, rfq, "PO-READ", TODAY);
        procurement.submitPurchaseOrder(admin, 1, order);
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Approved");
        procurement.acknowledgePurchaseOrder(admin, 1, order, "ACK-READ", TODAY);
        long receipt = procurement.recordReceipt(admin, 1, order, "read-source", "READ-RECEIPT", TODAY,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("2"), "EA", null, null)));
        long returned = procurement.returnToSupplier(admin, 1, receipt, 1, "READ-RETURN", BigDecimal.ONE, TODAY, "Returned");
        platform.createLegalEntity(admin, "PROC-EMPTY", "Other procurement books", "GBP");
        long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("PROC-EMPTY"))
                .findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(admin, other, false);
        Actor viewer = platform.localActor("viewer");
        List<java.util.function.Function<ProcurementSearchInput, org.kitchensink.erp.procurement.api.ProcurementPage<?>>> searches = List.of(
                f -> procurement.searchSupplierContracts(f.actor(), f.entityId(), f.text(), null, f.page(), f.size()),
                f -> procurement.searchSupplierCatalog(f.actor(), f.entityId(), f.text(), null, f.page(), f.size()),
                f -> procurement.searchRequisitions(f.actor(), f.entityId(), f.text(), null, f.page(), f.size()),
                f -> procurement.searchRequestsForQuote(f.actor(), f.entityId(), f.text(), null, f.page(), f.size()),
                f -> procurement.searchPurchaseOrders(f.actor(), f.entityId(), f.text(), null, f.page(), f.size()),
                f -> procurement.searchReceipts(f.actor(), f.entityId(), f.text(), f.page(), f.size()),
                f -> procurement.searchSupplierReturns(f.actor(), f.entityId(), f.text(), f.page(), f.size()));
        for (var search : searches) {
            var first = search.apply(new ProcurementSearchInput(viewer, 1, "", 0, 1));
            assertEquals(1, first.total());
            assertEquals(1, first.entries().size());
            assertFalse(first.hasNext());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            var afterLast = search.apply(new ProcurementSearchInput(admin, 1, "", 1, 1));
            assertEquals(1, afterLast.total());
            assertTrue(afterLast.entries().isEmpty());
            assertFalse(afterLast.hasNext());
            assertTrue(search.apply(new ProcurementSearchInput(admin, 1, "", 1000, 100)).entries().isEmpty());
            assertEquals(0, search.apply(new ProcurementSearchInput(admin, other, "", 0, 100)).total());
            for (String text : List.of("%", "_", "Z".repeat(100))) {
                assertEquals(0, search.apply(new ProcurementSearchInput(admin, 1, text, 0, 100)).total());
            }
            for (ProcurementSearchInput input : List.of(new ProcurementSearchInput(admin, 1, null, 0, 10),
                    new ProcurementSearchInput(admin, 1, "Z".repeat(101), 0, 10),
                    new ProcurementSearchInput(admin, 1, "", -1, 10),
                    new ProcurementSearchInput(admin, 1, "", 1001, 10),
                    new ProcurementSearchInput(admin, 1, "", 0, 0),
                    new ProcurementSearchInput(admin, 1, "", 0, 101))) {
                assertThrows(IllegalArgumentException.class, () -> search.apply(input));
            }
            assertThrows(SecurityException.class,
                    () -> search.apply(new ProcurementSearchInput(viewer, other, "", 0, 10)));
            assertThrows(SecurityException.class,
                    () -> search.apply(new ProcurementSearchInput(null, 1, "", 0, 10)));
        }
        assertEquals(List.of(procurement.requisition(viewer, 1, req)),
                procurement.searchRequisitions(viewer, 1, "proc-sku", "approved", 0, 10).entries());
        assertEquals(List.of(procurement.requestForQuote(viewer, 1, rfq)),
                procurement.searchRequestsForQuote(viewer, 1, "supplier one", "awarded", 0, 10).entries());
        assertEquals(List.of(procurement.purchaseOrder(viewer, 1, order)),
                procurement.searchPurchaseOrders(viewer, 1, "supplier one", "partially_received", 0, 10).entries());
        assertEquals(List.of(procurement.receipt(viewer, 1, receipt)),
                procurement.searchReceipts(viewer, 1, "read-source", 0, 10).entries());
        for (java.util.function.LongConsumer read : List.<java.util.function.LongConsumer>of(
                entity -> procurement.requisition(admin, entity, req),
                entity -> procurement.requestForQuote(admin, entity, rfq),
                entity -> procurement.purchaseOrder(admin, entity, order),
                entity -> procurement.purchaseOrderAmendments(admin, entity, order),
                entity -> procurement.receipt(admin, entity, receipt),
                entity -> procurement.bids(admin, entity, rfq))) {
            assertThrows(IllegalArgumentException.class, () -> read.accept(other));
        }
        for (var identity : java.util.Map.of("REQUISITION", req, "RFQ", rfq, "BID", bid,
                "ORDER", order, "RECEIPT", receipt, "RETURN", returned).entrySet()) {
            var history = procurement.history(viewer, 1, identity.getKey(), identity.getValue());
            assertFalse(history.isEmpty());
            assertThrows(UnsupportedOperationException.class, history::clear);
            assertThrows(IllegalArgumentException.class,
                    () -> procurement.history(admin, other, identity.getKey(), identity.getValue()));
        }
        assertThrows(IllegalArgumentException.class, () -> procurement.history(admin, 1, "INVALID", order));
        assertEquals(new BigDecimal("2.000000"), procurement.purchaseOrder(admin, 1, order).lines().getFirst().receivedQuantity());
        assertEquals(new BigDecimal("1.000000"), procurement.purchaseOrder(admin, 1, order).lines().getFirst().returnedQuantity());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
    }

    /** Test-only search request used to run the same externally visible bounds against all seven APIs. */
    private record ProcurementSearchInput(Actor actor, long entityId, String text, int page, int size) {}

    /** PC-005/010: dated selection reads past a full page of future Pricing observations. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void datedFxSelectionReadsPastFirstPricingPageAndPreservesApprovalSnapshots() {
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(60), new BigDecimal("0.80000000"));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(31), new BigDecimal("0.90000000"));
        for (int day = 1; day <= 101; day++) {
            pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.plusDays(day), new BigDecimal("0.95000000"));
        }
        long req = procurement.createRequisition(admin, 1, "REQ-FX-HISTORY", TODAY.plusDays(5), "USD",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.TEN, "EA", BigDecimal.TEN)));
        long order = procurement.createPurchaseOrder(admin, 1, "PO-FX-HISTORY", supplierOne, "USD",
                TODAY.minusDays(60), List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.TEN, "EA",
                        BigDecimal.TEN, "Historical commitment")));
        procurement.submitRequisition(admin, 1, req);
        procurement.submitPurchaseOrder(admin, 1, order);
        assertEquals(new BigDecimal("90.00"), jdbc.queryForObject(
                "SELECT functional_amount FROM procurement_requisition WHERE id = ?", BigDecimal.class, req));
        assertEquals(new BigDecimal("0.90000000"), jdbc.queryForObject(
                "SELECT approval_fx_rate FROM procurement_requisition WHERE id = ?", BigDecimal.class, req));
        assertEquals(new BigDecimal("80.00"), jdbc.queryForObject(
                "SELECT functional_amount FROM procurement_purchase_order WHERE id = ?", BigDecimal.class, order));
        assertEquals(new BigDecimal("0.80000000"), jdbc.queryForObject(
                "SELECT approval_fx_rate FROM procurement_purchase_order WHERE id = ?", BigDecimal.class, order));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY, new BigDecimal("0.99000000"));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(59), new BigDecimal("0.98000000"));
        procurement.configure(admin, 1, new BigDecimal("90.00"), BigDecimal.ZERO);
        procurement.approveRequisition(procurementApprover, 1, req, "At captured limit");
        procurement.approvePurchaseOrder(procurementApprover, 1, order, "Within captured limit");
        assertEquals("APPROVED", procurement.requisition(admin, 1, req).status());
        assertEquals("APPROVED", procurement.purchaseOrder(admin, 1, order).status());
        assertEquals(new BigDecimal("80.00"), jdbc.queryForObject(
                "SELECT functional_amount FROM procurement_purchase_order WHERE id = ?", BigDecimal.class, order));
    }

    /** PC-005/010: no eligible historical FX leaves drafts unchanged and explicit corrections allow recovery. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DirtiesContext
    void missingDatedFxBeyondFirstPagePreservesDraftAndRecovers() {
        for (int day = 1; day <= 101; day++) {
            pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.plusDays(day), new BigDecimal("0.95000000"));
        }
        long req = procurement.createRequisition(admin, 1, "REQ-FX-RECOVER", TODAY.plusDays(5), "USD",
                List.of(new ProcurementRequestLine(skuId, BigDecimal.TEN, "EA", BigDecimal.TEN)));
        long order = procurement.createPurchaseOrder(admin, 1, "PO-FX-RECOVER", supplierOne, "USD",
                TODAY.minusDays(50), List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.TEN, "EA",
                        BigDecimal.TEN, "Awaiting dated observation")));
        var reqBefore = procurement.requisition(admin, 1, req);
        var orderBefore = procurement.purchaseOrder(admin, 1, order);
        var reqHistory = procurement.history(admin, 1, "REQUISITION", req);
        var orderHistory = procurement.history(admin, 1, "ORDER", order);
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        assertThrows(IllegalArgumentException.class, () -> procurement.submitRequisition(admin, 1, req));
        assertThrows(IllegalArgumentException.class, () -> procurement.submitPurchaseOrder(admin, 1, order));
        assertEquals(reqBefore, procurement.requisition(admin, 1, req));
        assertEquals(orderBefore, procurement.purchaseOrder(admin, 1, order));
        assertEquals(reqHistory, procurement.history(admin, 1, "REQUISITION", req));
        assertEquals(orderHistory, procurement.history(admin, 1, "ORDER", order));
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY, new BigDecimal("0.90000000"));
        procurement.submitRequisition(admin, 1, req);
        assertEquals("SUBMITTED", procurement.requisition(admin, 1, req).status());
        assertThrows(IllegalArgumentException.class, () -> procurement.submitPurchaseOrder(admin, 1, order));
        assertEquals(orderBefore, procurement.purchaseOrder(admin, 1, order));
        pricing.setFxRate(admin, 1, "USD", "EUR", TODAY.minusDays(50), new BigDecimal("0.80000000"));
        procurement.submitPurchaseOrder(admin, 1, order);
        assertEquals("SUBMITTED", procurement.purchaseOrder(admin, 1, order).status());
        assertEquals(new BigDecimal("80.00"), jdbc.queryForObject(
                "SELECT functional_amount FROM procurement_purchase_order WHERE id = ?", BigDecimal.class, order));
        assertEquals(2, procurement.history(admin, 1, "ORDER", order).size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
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
