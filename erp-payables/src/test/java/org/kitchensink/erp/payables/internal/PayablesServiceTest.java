// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableDisputeStatus;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.payables.api.SupplierStatement;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Exercises AP invoice match, post, payment and tolerance rules against H2/Flyway. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_service;DB_CLOSE_DELAY=-1",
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
class PayablesServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PayablesService payables;
    @Autowired private AccountingService accounting;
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

    /** Creates supplier, SKU, 20% VAT and fiscal period fixtures. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = crm.createAccount(ADMIN, 1, "AP-SUP-" + suffix, "AP Supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "AP-VENDOR-" + suffix);
        String family = "AP-FAM-" + suffix;
        String category = "AP-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "AP family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "AP category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AP-SKU-" + suffix, "AP part " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
    }

    /**
     * Reference AP slice: PO 10 @ 40, receipt 10, invoice 10 @ 40 + 20% VAT = 480.
     * Prior accrual journal Dr INVENTORY / Cr RECEIPT_ACCRUAL 400; AP clears accrual and AP with payment.
     */
    @Test
    void referenceApSliceMatchPostPaymentAndTrialBalance() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("40.00"));
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "AP-RCV-" + suffix,
                "AP-RCV-REF-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("10"), "EA", null, null)));
        assertTrue(receiptId > 0);
        postPriorReceiptAccrual(new BigDecimal("400.00"));
        var lines = List.of(new PayableInvoiceLineRequest(1, new BigDecimal("10"),
                new BigDecimal("40.00"), taxCategory, null, null));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-INV-" + suffix,
                "AP-INV-KEY-" + suffix, supplierId, orderId, DATE, "SUP-INV-" + suffix, lines);
        assertEquals(invoiceId, payables.createSupplierInvoice(ADMIN, 1, "AP-INV-" + suffix,
                "AP-INV-KEY-" + suffix, supplierId, orderId, DATE, "SUP-INV-" + suffix, lines));
        var draft = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.DRAFT, draft.status());
        assertEquals(PayableMatchStatus.UNMATCHED, draft.matchStatus());
        assertEquals(new BigDecimal("400.00"), draft.netAmount());
        assertEquals(new BigDecimal("80.00"), draft.taxAmount());
        assertEquals(new BigDecimal("480.00"), draft.grossAmount());
        payables.matchInvoice(ADMIN, 1, invoiceId);
        var matched = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, matched.status());
        assertEquals(PayableMatchStatus.MATCHED, matched.matchStatus());
        assertEquals("2000", accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE).code());
        payables.postInvoice(ADMIN, 1, invoiceId);
        var posted = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, posted.status());
        assertEquals(new BigDecimal("480.00"), posted.openBalance());
        long payId = payables.recordPayment(ADMIN, 1, "AP-PAY-" + suffix, "AP-PAY-KEY-" + suffix,
                supplierId, new BigDecimal("480.00"), "EUR", DATE);
        assertEquals(payId, payables.recordPayment(ADMIN, 1, "AP-PAY-" + suffix, "AP-PAY-KEY-" + suffix,
                supplierId, new BigDecimal("480.00"), "EUR", DATE));
        payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("480.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), payables.supplierOpenBalance(VIEWER, 1, supplierId));
        assertEquals(PayablePaymentStatus.ALLOCATED, payables.payment(VIEWER, 1, payId).status());
        TrialBalanceRow ap = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("2000")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), ap.debitBalance());
        assertEquals(new BigDecimal("0.00"), ap.creditBalance());
        TrialBalanceRow accrual = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("2100")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), accrual.debitBalance());
        assertEquals(new BigDecimal("0.00"), accrual.creditBalance());
    }

    /** Duplicate supplier invoice numbers per supplier are rejected. */
    @Test
    void duplicateSupplierInvoiceNumberRejected() {
        long orderId = receivedOrder(new BigDecimal("5"), new BigDecimal("40.00"));
        var lines = List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                new BigDecimal("40.00"), taxCategory, null, null));
        payables.createSupplierInvoice(ADMIN, 1, "AP-DUP-" + suffix, "AP-DUP-KEY-" + suffix,
                supplierId, orderId, DATE, "SAME-SUP-INV-" + suffix, lines);
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-DUP2-" + suffix, "AP-DUP-KEY-2-" + suffix, supplierId, orderId, DATE,
                "SAME-SUP-INV-" + suffix, lines));
    }

    /** Price outside tolerance marks EXCEPTION. */
    @Test
    void priceToleranceBreachCreatesException() {
        long orderId = receivedOrder(new BigDecimal("10"), new BigDecimal("40.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("1.0000"), new BigDecimal("10000.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-PX-" + suffix,
                "AP-PX-KEY-" + suffix, supplierId, orderId, DATE, "SUP-PX-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("10"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        var invoice = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.EXCEPTION, invoice.status());
        assertEquals(PayableMatchStatus.EXCEPTION, invoice.matchStatus());
        assertTrue(invoice.lines().getFirst().matchReason().contains("Price variance"));
    }

    /** Partial receipt supports partial invoice; remaining qty stays for a later invoice. */
    @Test
    void partialReceiptPartialInvoiceThenRemainder() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("40.00"));
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-PART-RCV-" + suffix,
                "AP-PART-RCV-REF-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        long first = payables.createSupplierInvoice(ADMIN, 1, "AP-PART1-" + suffix,
                "AP-PART1-KEY-" + suffix, supplierId, orderId, DATE, "SUP-PART1-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"),
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, first);
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, 1, first).status());
        // Over-invoice vs unmatched received yields EXCEPTION.
        long overId = payables.createSupplierInvoice(ADMIN, 1, "AP-PART-OVER-" + suffix,
                "AP-PART-OVER-KEY-" + suffix, supplierId, orderId, DATE, "SUP-PART-OVER-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("7"),
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, overId);
        assertEquals(PayableInvoiceStatus.EXCEPTION, payables.invoice(VIEWER, 1, overId).status());
        payables.cancelDraft(ADMIN, 1, overId, "Release overage hold.");
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-PART-RCV2-" + suffix,
                "AP-PART-RCV2-REF-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("6"), "EA", null, null)));
        long second = payables.createSupplierInvoice(ADMIN, 1, "AP-PART2-" + suffix,
                "AP-PART2-KEY-" + suffix, supplierId, orderId, DATE, "SUP-PART2-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("6"),
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, second);
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, 1, second).status());
    }

    /** Blocked suppliers cannot be invoiced. */
    @Test
    void blockedSupplierRejected() {
        long orderId = receivedOrder(new BigDecimal("2"), new BigDecimal("40.00"));
        procurement.setSupplierBlocked(ADMIN, 1, supplierId, true, "Insurance lapsed");
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-BLK-" + suffix, "AP-BLK-KEY-" + suffix, supplierId, orderId, DATE, "SUP-BLK-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"),
                        new BigDecimal("40.00"), taxCategory, null, null))));
    }

    /** VIEWER cannot write; entity isolation enforced. */
    @Test
    void entityIsolationAndViewerCannotWrite() {
        long orderId = receivedOrder(new BigDecimal("1"), new BigDecimal("40.00"));
        assertThrows(SecurityException.class, () -> payables.createSupplierInvoice(VIEWER, 1,
                "AP-VIEW-" + suffix, "AP-VIEW-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-VIEW-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null))));
        assertThrows(SecurityException.class, () -> payables.configure(VIEWER, 1, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("1.00")));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ISO-" + suffix,
                "AP-ISO-KEY-" + suffix, supplierId, orderId, DATE, "SUP-ISO-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        assertThrows(IllegalArgumentException.class, () -> payables.invoice(VIEWER, 99999, invoiceId));
        assertEquals(0, payables.settings(VIEWER, 1).quantityTolerancePercent().compareTo(BigDecimal.ZERO));
    }

    /** Conflicting payload for the same source key is rejected. */
    @Test
    void duplicateSourceKeyConflict() {
        long orderId = receivedOrder(new BigDecimal("3"), new BigDecimal("40.00"));
        payables.createSupplierInvoice(ADMIN, 1, "AP-SRC-" + suffix, "AP-SRC-KEY-" + suffix,
                supplierId, orderId, DATE, "SUP-SRC-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"),
                        new BigDecimal("40.00"), taxCategory, null, null)));
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-SRC-OTHER-" + suffix, "AP-SRC-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-SRC-OTHER-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("1"),
                        new BigDecimal("40.00"), taxCategory, null, null))));
    }

    /** Dispute blocks allocation; resolve allows payment. */
    @Test
    void disputeBlocksAllocationUntilResolved() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"));
        long payId = payables.recordPayment(ADMIN, 1, "AP-DSP-PAY-" + suffix, "AP-DSP-PAY-KEY-" + suffix,
                supplierId, new BigDecimal("96.00"), "EUR", DATE);
        long disputeId = payables.openDispute(ADMIN, 1, invoiceId, "Quantity short delivery.");
        assertTrue(payables.invoice(VIEWER, 1, invoiceId).disputed());
        assertEquals(PayableDisputeStatus.OPEN, payables.dispute(VIEWER, 1, disputeId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("96.00")));
        payables.resolveDispute(ADMIN, 1, disputeId, "Credit note agreed separately.", false);
        assertEquals(false, payables.invoice(VIEWER, 1, invoiceId).disputed());
        payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("96.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** Expense invoice posts Dr EXPENSE / Dr INPUT_VAT / Cr AP with balanced trial accounts. */
    @Test
    void expenseInvoicePostsExpenseVatAndAp() {
        long invoiceId = payables.createExpenseInvoice(ADMIN, 1, "AP-EXP-" + suffix,
                "AP-EXP-KEY-" + suffix, supplierId, DATE, "SUP-EXP-" + suffix, "EUR",
                "Office supplies",
                List.of(new ExpenseLineRequest("Stationery pack", new BigDecimal("100.00"), taxCategory)));
        var draft = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceKind.EXPENSE, draft.invoiceKind());
        assertEquals(PayableMatchStatus.MATCHED, draft.matchStatus());
        assertEquals(new BigDecimal("100.00"), draft.netAmount());
        assertEquals(new BigDecimal("20.00"), draft.taxAmount());
        assertEquals(new BigDecimal("120.00"), draft.grossAmount());
        assertEquals(invoiceId, payables.createExpenseInvoice(ADMIN, 1, "AP-EXP-" + suffix,
                "AP-EXP-KEY-" + suffix, supplierId, DATE, "SUP-EXP-" + suffix, "EUR",
                "Office supplies",
                List.of(new ExpenseLineRequest("Stationery pack", new BigDecimal("100.00"), taxCategory))));
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Expense approved");
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
        TrialBalanceRow expense = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("100.00"), expense.debitBalance());
        TrialBalanceRow vat = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("1300")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("20.00"), vat.debitBalance());
        TrialBalanceRow ap = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("2000")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("120.00"), ap.creditBalance());
    }

    /** Payment proposal execute allocates fully; sourceKey idempotent; cancel draft works. */
    @Test
    void paymentProposalExecuteIdempotentAndCancel() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("5"), new BigDecimal("40.00"));
        long proposalId = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix,
                "AP-PROP-KEY-" + suffix, DATE, supplierId, List.of(invoiceId));
        assertEquals(proposalId, payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix,
                "AP-PROP-KEY-" + suffix, DATE, supplierId, List.of(invoiceId)));
        assertEquals(PaymentProposalStatus.DRAFT, payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertEquals(new BigDecimal("240.00"),
                payables.paymentProposal(VIEWER, 1, proposalId).totalAmount());
        long cancelled = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-CAN-" + suffix,
                "AP-PROP-CAN-KEY-" + suffix, DATE, supplierId, List.of(invoiceId));
        payables.cancelPaymentProposal(ADMIN, 1, cancelled);
        assertEquals(PaymentProposalStatus.CANCELLED,
                payables.paymentProposal(VIEWER, 1, cancelled).status());
        long paymentId = payables.executePaymentProposal(ADMIN, 1, proposalId,
                "AP-PROP-PAY-" + suffix, "AP-PROP-PAY-KEY-" + suffix, DATE);
        assertEquals(PaymentProposalStatus.EXECUTED,
                payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(PayablePaymentStatus.ALLOCATED, payables.payment(VIEWER, 1, paymentId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.executePaymentProposal(ADMIN, 1, proposalId,
                        "AP-PROP-PAY2-" + suffix, "AP-PROP-PAY2-KEY-" + suffix, DATE));
    }

    /** Supplier statement includes invoice and payment activity with running balance. */
    @Test
    void supplierStatementLines() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("1"), new BigDecimal("40.00"));
        long payId = payables.recordPayment(ADMIN, 1, "AP-STMT-PAY-" + suffix,
                "AP-STMT-PAY-KEY-" + suffix, supplierId, new BigDecimal("48.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("48.00"));
        SupplierStatement statement = payables.supplierStatement(VIEWER, 1, supplierId,
                DATE.minusDays(1), DATE.plusDays(1));
        assertEquals(new BigDecimal("0.00"), statement.openingBalance());
        assertEquals(new BigDecimal("0.00"), statement.closingBalance());
        assertTrue(statement.lines().stream().anyMatch(line -> "INVOICE".equals(line.documentType())));
        assertTrue(statement.lines().stream().anyMatch(line -> "PAYMENT".equals(line.documentType())));
    }

    /** Cancel draft works; posted invoices cannot be cancelled. */
    @Test
    void cancelDraftButNotPosted() {
        long orderId = receivedOrder(new BigDecimal("1"), new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-CAN-" + suffix,
                "AP-CAN-KEY-" + suffix, supplierId, orderId, DATE, "SUP-CAN-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.cancelDraft(ADMIN, 1, invoiceId, "Supplier withdrew.");
        assertEquals(PayableInvoiceStatus.CANCELLED, payables.invoice(VIEWER, 1, invoiceId).status());
        long postedId = payables.createSupplierInvoice(ADMIN, 1, "AP-CAN2-" + suffix,
                "AP-CAN2-KEY-" + suffix, supplierId, orderId, DATE, "SUP-CAN2-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, postedId);
        payables.postInvoice(ADMIN, 1, postedId);
        assertThrows(IllegalArgumentException.class,
                () -> payables.cancelDraft(ADMIN, 1, postedId, "Too late."));
    }

    private long postedMatchedInvoice(BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = receivedOrder(quantity, unitPrice);
        BigDecimal net = quantity.multiply(unitPrice).setScale(2);
        postPriorReceiptAccrual(net);
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-POST-" + suffix + "-" + quantity,
                "AP-POST-KEY-" + suffix + "-" + quantity, supplierId, orderId, DATE,
                "SUP-POST-" + suffix + "-" + quantity,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long receivedOrder(BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = acknowledgedOrder(quantity, unitPrice);
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-RCV-" + suffix + "-" + quantity.toPlainString(),
                "AP-RCV-REF-" + suffix + "-" + quantity.toPlainString(), DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
        return orderId;
    }

    private long acknowledgedOrder(BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1,
                "AP-PO-" + suffix + "-" + quantity.toPlainString(), supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice,
                        "AP line " + suffix)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(ADMIN, 1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + suffix, DATE);
        return orderId;
    }

    private void postPriorReceiptAccrual(BigDecimal amount) {
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        accounting.postBalanced(ADMIN, 1, "AP-ACC-" + suffix, "RECEIPT-ACCRUAL", "AP-ACC-" + suffix,
                DATE, "Educational prior receipt accrual for AP test",
                List.of(new JournalLineRequest(inventory, amount, BigDecimal.ZERO.setScale(2), null,
                                "Inventory receipt"),
                        new JournalLineRequest(accrual, BigDecimal.ZERO.setScale(2), amount, null,
                                "Receipt accrual")));
    }
}
