// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Independently checks match and payment-allocation boundaries through public APIs. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_qa_match_allocation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration"
})
class PayablesQaMatchAllocationBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PayablesService payables;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long supplierId;
    private long skuId;
    private String taxCategory;

    /** Creates entity-owned supplier, SKU, tax and fiscal-period fixtures. */
    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = crm.createAccount(ADMIN, 1, "AP-QA-SUP-" + suffix, "Payables QA supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "AP-QA-VENDOR-" + suffix);
        String family = "AP-QA-FAM-" + suffix;
        String category = "AP-QA-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Payables QA family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Payables QA category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AP-QA-SKU-" + suffix, "Payables QA item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "AP-QA-VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent QA " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
    }

    private void ensureProcurementApprover() {
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
    }

    /** Exact tolerance limits match; a later receipt can resolve and rematch an earlier exception. */
    @Test
    void matchBoundariesAndChangedReceiptRematch() {
        payables.configure(ADMIN, 1, new BigDecimal("20.0000"), new BigDecimal("25.0000"),
                new BigDecimal("10000.00"));
        long toleranceOrder = acknowledgedOrder("TOLERANCE", new BigDecimal("5"), new BigDecimal("40.00"));
        receive(toleranceOrder, "TOLERANCE-1", new BigDecimal("3"));
        long toleranceInvoice = supplierInvoice("TOLERANCE", toleranceOrder,
                new BigDecimal("4"), new BigDecimal("50.00"));

        assertThrows(SecurityException.class, () -> payables.matchInvoice(VIEWER, 1, toleranceInvoice));
        assertThrows(IllegalArgumentException.class, () -> payables.matchInvoice(ADMIN, 99999, toleranceInvoice));
        assertEquals(PayableInvoiceStatus.DRAFT, payables.invoice(VIEWER, 1, toleranceInvoice).status());

        payables.matchInvoice(ADMIN, 1, toleranceInvoice);
        var exactBoundary = payables.invoice(VIEWER, 1, toleranceInvoice);
        var exactLine = exactBoundary.lines().getFirst();
        assertEquals(PayableInvoiceStatus.APPROVED, exactBoundary.status());
        assertEquals(PayableMatchStatus.MATCHED, exactBoundary.matchStatus());
        assertEquals(PayableMatchStatus.MATCHED, exactLine.matchStatus());
        assertEquals(new BigDecimal("1.000000"), exactLine.quantityVariance());
        assertEquals(new BigDecimal("40.00"), exactLine.priceVarianceAmount());
        assertEquals(new BigDecimal("4.000000"), exactLine.matchedQuantity());
        assertNull(exactLine.matchReason());

        payables.configure(ADMIN, 1, new BigDecimal("20.0000"), new BigDecimal("10.0000"),
                new BigDecimal("10000.00"));
        long combinedOrder = acknowledgedOrder("COMBINED", new BigDecimal("5"), new BigDecimal("40.00"));
        receive(combinedOrder, "COMBINED-1", new BigDecimal("3"));
        long combinedInvoice = supplierInvoice("COMBINED", combinedOrder,
                new BigDecimal("5"), new BigDecimal("50.00"));
        payables.matchInvoice(ADMIN, 1, combinedInvoice);

        var combined = payables.invoice(VIEWER, 1, combinedInvoice);
        var combinedLine = combined.lines().getFirst();
        assertEquals(PayableInvoiceStatus.EXCEPTION, combined.status());
        assertEquals(PayableMatchStatus.EXCEPTION, combined.matchStatus());
        assertEquals(new BigDecimal("2.000000"), combinedLine.quantityVariance());
        assertEquals(new BigDecimal("50.00"), combinedLine.priceVarianceAmount());
        assertTrue(combinedLine.matchReason().contains("Quantity exceeds"));
        assertTrue(combinedLine.matchReason().contains("Price variance exceeds"));

        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
        long rematchOrder = acknowledgedOrder("REMATCH", new BigDecimal("5"), new BigDecimal("40.00"));
        receive(rematchOrder, "REMATCH-1", new BigDecimal("2"));
        long rematchInvoice = supplierInvoice("REMATCH", rematchOrder,
                new BigDecimal("3"), new BigDecimal("40.00"));
        payables.matchInvoice(ADMIN, 1, rematchInvoice);

        var beforeAdditionalReceipt = payables.invoice(VIEWER, 1, rematchInvoice);
        assertEquals(PayableInvoiceStatus.EXCEPTION, beforeAdditionalReceipt.status());
        assertEquals(BigDecimal.ZERO.setScale(6), beforeAdditionalReceipt.lines().getFirst().matchedQuantity());
        assertTrue(beforeAdditionalReceipt.lines().getFirst().matchReason().contains("Quantity exceeds"));

        receive(rematchOrder, "REMATCH-2", BigDecimal.ONE);
        payables.matchInvoice(ADMIN, 1, rematchInvoice);

        var afterAdditionalReceipt = payables.invoice(VIEWER, 1, rematchInvoice);
        var rematchedLine = afterAdditionalReceipt.lines().getFirst();
        assertEquals(PayableInvoiceStatus.APPROVED, afterAdditionalReceipt.status());
        assertEquals(PayableMatchStatus.MATCHED, afterAdditionalReceipt.matchStatus());
        assertEquals(new BigDecimal("3.000000"), rematchedLine.matchedQuantity());
        assertEquals(new BigDecimal("0.000000"), rematchedLine.quantityVariance());
        assertNull(rematchedLine.matchReason());
    }

    /** Failed overages and duplicate pairs leave committed payment and invoice state unchanged. */
    @Test
    void allocationBoundariesPreservePairUniquenessAndBalances() {
        long invoiceId = postedInvoice("ALLOCATION", new BigDecimal("2"), new BigDecimal("40.00"));
        long paymentId = payables.recordPayment(ADMIN, 1, "AP-QA-PAY-" + suffix,
                "AP-QA-PAY-KEY-" + suffix, supplierId, new BigDecimal("100.00"), "EUR", DATE);
        var initialPayment = payables.payment(VIEWER, 1, paymentId);
        var initialInvoice = payables.invoice(VIEWER, 1, invoiceId);
        var initialHistory = payables.paymentHistory(VIEWER, 1, paymentId);

        assertEquals(new BigDecimal("96.00"), initialInvoice.openBalance());
        assertThrows(SecurityException.class,
                () -> payables.allocatePayment(VIEWER, 1, paymentId, invoiceId, new BigDecimal("20.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 99999, paymentId, invoiceId, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("97.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("101.00")));
        assertEquals(initialPayment, payables.payment(VIEWER, 1, paymentId));
        assertEquals(initialInvoice, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(initialHistory, payables.paymentHistory(VIEWER, 1, paymentId));

        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("20.00"));
        var afterPartial = payables.payment(VIEWER, 1, paymentId);
        var invoiceAfterPartial = payables.invoice(VIEWER, 1, invoiceId);
        var historyAfterPartial = payables.paymentHistory(VIEWER, 1, paymentId);
        assertEquals(PayablePaymentStatus.PARTIALLY_ALLOCATED, afterPartial.status());
        assertEquals(new BigDecimal("20.00"), afterPartial.allocatedAmount());
        assertEquals(new BigDecimal("80.00"), afterPartial.remainingAmount());
        assertEquals(1, afterPartial.allocations().size());
        assertEquals(new BigDecimal("76.00"), invoiceAfterPartial.openBalance());

        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("10.00")));
        assertEquals(afterPartial, payables.payment(VIEWER, 1, paymentId));
        assertEquals(invoiceAfterPartial, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(historyAfterPartial, payables.paymentHistory(VIEWER, 1, paymentId));

        long separatePaymentId = payables.recordPayment(ADMIN, 1, "AP-QA-PAY-SECOND-" + suffix,
                "AP-QA-PAY-SECOND-KEY-" + suffix, supplierId, new BigDecimal("76.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, separatePaymentId, invoiceId, new BigDecimal("76.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(PayablePaymentStatus.ALLOCATED, payables.payment(VIEWER, 1, separatePaymentId).status());
    }

    private long acknowledgedOrder(String token, BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AP-QA-PO-" + suffix + "-" + token,
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice, "QA match boundary")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId,
                "AP-QA-ACK-" + suffix + "-" + token, DATE);
        return orderId;
    }

    private void receive(long orderId, String token, BigDecimal quantity) {
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-QA-RCV-" + suffix + "-" + token,
                "AP-QA-RCV-KEY-" + suffix + "-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
    }

    private long supplierInvoice(String token, long orderId, BigDecimal quantity, BigDecimal unitPrice) {
        String reference = "AP-QA-INV-" + suffix + "-" + token;
        return payables.createSupplierInvoice(ADMIN, 1, reference, reference + "-KEY", supplierId,
                orderId, DATE, "AP-QA-SUP-" + suffix + "-" + token,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
    }

    private long postedInvoice(String token, BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = acknowledgedOrder(token, quantity, unitPrice);
        receive(orderId, token + "-RCV", quantity);
        long invoiceId = supplierInvoice(token, orderId, quantity, unitPrice);
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }
}