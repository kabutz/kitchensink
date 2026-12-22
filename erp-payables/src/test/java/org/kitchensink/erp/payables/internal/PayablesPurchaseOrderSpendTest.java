// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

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
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableCreditLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests the bounded posted PO document aggregate using only module APIs. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_purchase_order_spend;DB_CLOSE_DELAY=-1",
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
@Transactional
@Rollback
class PayablesPurchaseOrderSpendTest {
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

    private String suffix;
    private long supplierId;
    private long skuId;
    private String taxCategory;

    /** Creates the public-module fixtures needed to post matched PO invoices and credits. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException exception) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
        supplierId = crm.createAccount(ADMIN, 1, "AP-SPEND-SUP-" + suffix,
                "Spend supplier " + suffix, AccountType.ORGANIZATION, null, null,
                "AP-SPEND-VENDOR-" + suffix);
        String family = "AP-SPEND-FAM-" + suffix;
        String category = "AP-SPEND-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Spend family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Spend category " + suffix, null);
        try {
            catalog.unit(ADMIN, 1, "EA");
        } catch (IllegalArgumentException exception) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AP-SPEND-SKU-" + suffix, "Spend item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "VAT20-SPEND-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Spend VAT " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
    }

    /** Preserves invoice and credit document dates, excludes non-PO/unposted events, and reports allocation coverage. */
    @Test
    void groupsPostedPoInvoicesAndCreditsByIndependentDocumentDates() {
        LocalDate fromDate = LocalDate.of(2030, 7, 1);
        LocalDate toDate = LocalDate.of(2030, 7, 31);
        PurchaseOrderFixture orderA = receivedOrder("A", new BigDecimal("5"), new BigDecimal("10.00"),
                new BigDecimal("5"));
        long invoiceA1 = supplierInvoice(orderA, "A1", fromDate, new BigDecimal("3"),
                new BigDecimal("10.00"), true, true, true);
        long invoiceA2 = supplierInvoice(orderA, "A2", fromDate, new BigDecimal("2"),
                new BigDecimal("10.00"), false, true, true);
        creditNote(invoiceA1, "A1-IN", toDate, BigDecimal.ONE, true);
        creditNote(invoiceA2, "A2-AFTER", toDate.plusDays(1), BigDecimal.ONE, true);
        creditNote(invoiceA2, "A2-DRAFT", fromDate.plusDays(10), new BigDecimal("0.25"), false);

        PurchaseOrderFixture orderB = receivedOrder("B", new BigDecimal("2"), new BigDecimal("20.00"),
                new BigDecimal("2"));
        long invoiceB = supplierInvoice(orderB, "B1", toDate, new BigDecimal("2"),
                new BigDecimal("20.00"), false, true, true);
        creditNote(invoiceB, "B-DRAFT", fromDate.plusDays(10), new BigDecimal("0.5"), false);

        PurchaseOrderFixture orderC = receivedOrder("C", BigDecimal.ONE, new BigDecimal("30.00"), BigDecimal.ONE);
        long oldInvoiceC = supplierInvoice(orderC, "C1", fromDate.minusDays(1), BigDecimal.ONE,
                new BigDecimal("30.00"), false, true, true);
        creditNote(oldInvoiceC, "C-IN", fromDate, BigDecimal.ONE, true);

        PurchaseOrderFixture orderBefore = receivedOrder("BEFORE", BigDecimal.ONE,
                new BigDecimal("18.00"), BigDecimal.ONE);
        long invoiceBefore = supplierInvoice(orderBefore, "BEFORE", fromDate.minusDays(1), BigDecimal.ONE,
                new BigDecimal("18.00"), false, true, true);
        creditNote(invoiceBefore, "BEFORE", fromDate.minusDays(1), BigDecimal.ONE, true);

        PurchaseOrderFixture orderD = receivedOrder("D", BigDecimal.ONE, new BigDecimal("40.00"), BigDecimal.ONE);
        supplierInvoice(orderD, "D-MATCHED", fromDate.plusDays(5), BigDecimal.ONE,
                new BigDecimal("40.00"), false, true, false);
        PurchaseOrderFixture orderE = receivedOrder("E", BigDecimal.ONE, new BigDecimal("25.00"), BigDecimal.ONE);
        long cancelledInvoice = supplierInvoice(orderE, "E-CANCELLED", fromDate.plusDays(5), BigDecimal.ONE,
                new BigDecimal("25.00"), false, false, false);
        payables.cancelDraft(ADMIN, 1, cancelledInvoice, "Cancelled before posting");

        long expenseInvoice = payables.createExpenseInvoice(ADMIN, 1, "AP-SPEND-EXP-" + suffix,
                "AP-SPEND-EXP-KEY-" + suffix, supplierId, fromDate.plusDays(5), "AP-SPEND-EXP-NO-" + suffix,
                "EUR", "Office supplies", List.of(new ExpenseLineRequest("Office supplies",
                        new BigDecimal("100.00"), taxCategory)));
        payables.submitForApproval(ADMIN, 1, expenseInvoice, null);
        payables.approve(ADMIN, 1, expenseInvoice, "Approve expense exclusion fixture");
        payables.postInvoice(ADMIN, 1, expenseInvoice);
        creditNote(expenseInvoice, "EXPENSE", fromDate.plusDays(6), new BigDecimal("0.5"), true);
        creditNote(expenseInvoice, "EXPENSE-DRAFT", fromDate.plusDays(7), new BigDecimal("0.25"), false);

        var beforePayment = payables.searchPostedPurchaseOrderSpend(VIEWER, 1, fromDate, toDate, 0, 10);
        long paymentId = payables.recordPayment(ADMIN, 1, "AP-SPEND-PAY-" + suffix,
                "AP-SPEND-PAY-KEY-" + suffix, supplierId, new BigDecimal("12.00"), "EUR", toDate);
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceA1, new BigDecimal("12.00"));
        var firstPage = payables.searchPostedPurchaseOrderSpend(VIEWER, 1, fromDate, toDate, 0, 2);

        assertEquals(beforePayment.entries(), payables.searchPostedPurchaseOrderSpend(
                VIEWER, 1, fromDate, toDate, 0, 10).entries());
        assertEquals(4, firstPage.total());
        assertEquals(2, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertAggregate(firstPage.entries().get(0), orderA, 2, 1,
                new BigDecimal("50.00"), new BigDecimal("10.00"), new BigDecimal("60.00"),
                new BigDecimal("10.00"), new BigDecimal("2.00"), new BigDecimal("12.00"),
                new BigDecimal("40.00"), 2, 1, 1, 1, 1, 0);
        assertAggregate(firstPage.entries().get(1), orderB, 1, 0,
                new BigDecimal("40.00"), new BigDecimal("8.00"), new BigDecimal("48.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("40.00"), 1, 0, 1, 0, 0, 0);

        var lastPage = payables.searchPostedPurchaseOrderSpend(VIEWER, 1, fromDate, toDate, 1, 2);
        assertEquals(4, lastPage.total());
        assertEquals(2, lastPage.entries().size());
        assertFalse(lastPage.hasNext());
        var creditOnly = lastPage.entries().getFirst();
        assertAggregate(creditOnly, orderC, 0, 1,
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("30.00"), new BigDecimal("6.00"), new BigDecimal("36.00"),
                new BigDecimal("-30.00"), 0, 0, 0, 0, 0, 0);
        var expenseSpend = lastPage.entries().getLast();
        assertEquals(PurchaseOrderSpendAggregate.SpendType.NON_PO_EXPENSE, expenseSpend.spendType());
        assertNull(expenseSpend.purchaseOrderId());
        assertNull(expenseSpend.purchaseOrderReference());
        assertEquals(1, expenseSpend.postedInvoiceCount());
        assertEquals(new BigDecimal("120.00"), expenseSpend.postedInvoiceGrossAmount());
        assertEquals(1, expenseSpend.postedCreditCount());
        assertEquals(new BigDecimal("60.00"), expenseSpend.postedCreditGrossAmount());
        assertEquals(new BigDecimal("50.00"), expenseSpend.postedNetSpend());
        assertEquals(0, expenseSpend.invoiceLineCount());
        assertEquals(0, expenseSpend.receiptAllocationCount());

        var empty = payables.searchPostedPurchaseOrderSpend(VIEWER, 1,
                LocalDate.of(2031, 1, 1), LocalDate.of(2031, 1, 31), 0, 10);
        assertEquals(0, empty.total());
        assertTrue(empty.entries().isEmpty());
        assertFalse(empty.hasNext());
        assertThrows(IllegalArgumentException.class, () -> payables.searchPostedPurchaseOrderSpend(
                VIEWER, 1, toDate, fromDate, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> payables.searchPostedPurchaseOrderSpend(
                VIEWER, 1, fromDate, toDate, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> payables.searchPostedPurchaseOrderSpend(
                VIEWER, 1, fromDate, toDate, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> payables.searchPostedPurchaseOrderSpend(
                ADMIN, Long.MAX_VALUE, fromDate, toDate, 0, 10));
    }

    /** Creates a received and approved purchase order for one aggregate group. */
    private PurchaseOrderFixture receivedOrder(String token, BigDecimal ordered, BigDecimal unitPrice,
                                               BigDecimal received) {
        String reference = "AP-SPEND-PO-" + token + "-" + suffix;
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, reference, supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, ordered, "EA", unitPrice, reference)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within approval limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + token + "-" + suffix, DATE);
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "AP-SPEND-RCV-" + token + "-" + suffix,
                "AP-SPEND-RCV-KEY-" + token + "-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, received, "EA", null, null)));
        return new PurchaseOrderFixture(orderId, receiptId, reference);
    }

    /** Creates and optionally matches/posts one PO invoice using either a receipt allocation or no allocation. */
    private long supplierInvoice(PurchaseOrderFixture order, String token, LocalDate invoiceDate,
                                 BigDecimal quantity, BigDecimal unitPrice, boolean allocateReceipt,
                                 boolean match, boolean post) {
        Long receiptId = allocateReceipt ? order.receiptId() : null;
        Integer receiptLineNumber = allocateReceipt ? 1 : null;
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-SPEND-INV-" + token + "-" + suffix,
                "AP-SPEND-INV-KEY-" + token + "-" + suffix, supplierId, order.orderId(), invoiceDate,
                "AP-SPEND-SUP-INV-" + token + "-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory,
                        receiptId, receiptLineNumber)));
        if (match) {
            payables.matchInvoice(ADMIN, 1, invoiceId);
        }
        if (post) {
            payables.postInvoice(ADMIN, 1, invoiceId);
        }
        return invoiceId;
    }

    /** Creates a credit against one invoice line and optionally posts it. */
    private long creditNote(long invoiceId, String token, LocalDate creditDate,
                            BigDecimal quantity, boolean post) {
        long creditId = payables.createCreditNote(ADMIN, 1, "AP-SPEND-CREDIT-" + token + "-" + suffix,
                "AP-SPEND-CREDIT-KEY-" + token + "-" + suffix, invoiceId, creditDate,
                List.of(new PayableCreditLineRequest(1, quantity)));
        if (post) {
            payables.postCreditNote(ADMIN, 1, creditId);
        }
        return creditId;
    }

    /** Checks amount, grouping, and allocation-coverage snapshots for one expected PO row. */
    private void assertAggregate(PurchaseOrderSpendAggregate aggregate, PurchaseOrderFixture order,
                                 long invoiceCount, long creditCount,
                                 BigDecimal invoiceNet, BigDecimal invoiceTax, BigDecimal invoiceGross,
                                 BigDecimal creditNet, BigDecimal creditTax, BigDecimal creditGross,
                                 BigDecimal netSpend, long invoiceLineCount, long allocatedLineCount,
                                 long unallocatedLineCount, long allocationCount,
                                 long sourceAmountCount, long missingSourceAmountCount) {
        assertEquals(1, aggregate.entityId());
        assertEquals(PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER, aggregate.spendType());
        assertEquals(supplierId, aggregate.supplierId());
        assertEquals(order.orderId(), aggregate.purchaseOrderId());
        assertEquals(order.reference(), aggregate.purchaseOrderReference());
        assertEquals("EUR", aggregate.currency());
        assertEquals(invoiceCount, aggregate.postedInvoiceCount());
        assertEquals(creditCount, aggregate.postedCreditCount());
        assertEquals(invoiceNet, aggregate.postedInvoiceNetAmount());
        assertEquals(invoiceTax, aggregate.postedInvoiceTaxAmount());
        assertEquals(invoiceGross, aggregate.postedInvoiceGrossAmount());
        assertEquals(creditNet, aggregate.postedCreditNetAmount());
        assertEquals(creditTax, aggregate.postedCreditTaxAmount());
        assertEquals(creditGross, aggregate.postedCreditGrossAmount());
        assertEquals(netSpend, aggregate.postedNetSpend());
        assertEquals(invoiceLineCount, aggregate.invoiceLineCount());
        assertEquals(allocatedLineCount, aggregate.invoiceLinesWithReceiptAllocations());
        assertEquals(unallocatedLineCount, aggregate.invoiceLinesWithoutReceiptAllocations());
        assertEquals(allocationCount, aggregate.receiptAllocationCount());
        assertEquals(sourceAmountCount, aggregate.receiptAllocationsWithSourceAmount());
        assertEquals(missingSourceAmountCount, aggregate.receiptAllocationsWithoutSourceAmount());
    }

    /** Identifiers used to verify grouping by purchase order. */
    private record PurchaseOrderFixture(long orderId, long receiptId, String reference) {}
}