// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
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
import org.kitchensink.erp.payables.api.PayableCreditLineRequest;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableDisputeStatus;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocationRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayableReturnCreditLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.payables.api.SupplierStatement;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.test.context.transaction.TestTransaction;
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
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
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
        ensureProcurementApprover();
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

    private void ensureProcurementApprover() {
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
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
        var balanceAfterInvoicePost = accounting.trialBalance(VIEWER, 1, DATE);
        assertThrows(IllegalArgumentException.class, () -> payables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(balanceAfterInvoicePost, accounting.trialBalance(VIEWER, 1, DATE));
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

    /** Supplier invoice headers and line snapshots reject invalid values before insertion. */
    @Test
    void supplierInvoiceInputValidationMatrix() {
        long orderId = receivedOrder(new BigDecimal("3"), new BigDecimal("40.00"));
        var validLine = new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                new BigDecimal("40.00"), taxCategory, null, null);
        assertSupplierInvoiceRejected(orderId, "Bad reference", "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, List.of(validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, null,
                DATE, "AP-INPUT-SUP-" + suffix, List.of(validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, null, List.of(validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                null, "AP-INPUT-SUP-" + suffix, List.of(validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, null);
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, List.of());
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, java.util.Collections.nCopies(41, validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, null, new BigDecimal("40.00"), taxCategory,
                        null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ZERO, new BigDecimal("40.00"),
                        taxCategory, null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("-1.00"),
                        taxCategory, null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.0000001"),
                        taxCategory, null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(99, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, List.of(validLine, validLine));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        "NO-TAX-" + suffix, null, null)));
        assertSupplierInvoiceRejected(orderId, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, Long.MAX_VALUE, null)));
        assertSupplierInvoiceRejected(Long.MAX_VALUE, "AP-INPUT-" + suffix, "AP-INPUT-KEY-" + suffix,
                DATE, "AP-INPUT-SUP-" + suffix, List.of(validLine));
    }

    /** Invoices require an invoiceable purchase order owned by the same supplier. */
    @Test
    void supplierInvoiceOrderSupplierAndStatusAreChecked() {
        var line = List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                new BigDecimal("40.00"), taxCategory, null, null));
        long pendingOrder = procurement.createPurchaseOrder(ADMIN, 1, "AP-PO-PENDING-" + suffix,
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "Unapproved purchase")));
        assertSupplierInvoiceRejected(pendingOrder, "AP-PENDING-INVOICE-" + suffix,
                "AP-PENDING-INVOICE-KEY-" + suffix, DATE, "AP-PENDING-SUP-" + suffix, line);

        long otherSupplier = crm.createAccount(ADMIN, 1, "AP-PO-OTHER-SUP-" + suffix,
                "Other order supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-PO-OTHER-VENDOR-" + suffix);
        long otherOrder = procurement.createPurchaseOrder(ADMIN, 1, "AP-PO-OTHER-" + suffix,
                otherSupplier, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "Other supplier purchase")));
        assertSupplierInvoiceRejected(otherOrder, "AP-OTHER-SUPPLIER-INVOICE-" + suffix,
                "AP-OTHER-SUPPLIER-INVOICE-KEY-" + suffix, DATE,
                "AP-OTHER-SUPPLIER-SUP-" + suffix, line);
        long noVendorIdentifier = crm.createAccount(ADMIN, 1, "AP-NO-VENDOR-ID-" + suffix,
                "Missing vendor identifier " + suffix, AccountType.ORGANIZATION, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-NO-VENDOR-INVOICE-" + suffix, "AP-NO-VENDOR-INVOICE-KEY-" + suffix,
                noVendorIdentifier, pendingOrder, DATE, "AP-NO-VENDOR-SUP-" + suffix, line));
        long mergedSupplier = crm.createAccount(ADMIN, 1, "AP-MERGED-SUPPLIER-" + suffix,
                "Merged supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-MERGED-VENDOR-" + suffix);
        long mergeTarget = crm.createAccount(ADMIN, 1, "AP-MERGE-TARGET-" + suffix,
                "Supplier merge target " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-MERGE-TARGET-VENDOR-" + suffix);
        crm.mergeAccounts(ADMIN, 1, mergedSupplier, mergeTarget);
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-MERGED-INVOICE-" + suffix, "AP-MERGED-INVOICE-KEY-" + suffix,
                mergedSupplier, pendingOrder, DATE, "AP-MERGED-INVOICE-SUP-" + suffix, line));
    }

    /** Match tolerances accept their inclusive range; invalid precision and limits reject. */
    @Test
    void payableSettingsValidateToleranceAndApprovalBoundaries() {
        var defaults = payables.settings(VIEWER, 1);
        assertThrows(IllegalArgumentException.class, () -> payables.settings(null, 1));
        assertThrows(IllegalArgumentException.class, () -> payables.settings(VIEWER, 0));
        assertThrows(IllegalArgumentException.class, () -> payables.configure(null, 1,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertEquals(BigDecimal.ZERO.setScale(4), defaults.quantityTolerancePercent());
        assertEquals(BigDecimal.ZERO.setScale(4), defaults.priceTolerancePercent());
        assertEquals(new BigDecimal("10000.00"), defaults.approvalLimit());
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, null, BigDecimal.ZERO, new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, new BigDecimal("-0.01"), BigDecimal.ZERO,
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, new BigDecimal("100.01"), BigDecimal.ZERO,
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, new BigDecimal("1.00001"), BigDecimal.ZERO,
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, null, new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("-0.01"),
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("100.01"),
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("1.00001"),
                        new BigDecimal("10000.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, null));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.001")));
        assertThrows(SecurityException.class,
                () -> payables.configure(VIEWER, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        payables.configure(ADMIN, 1, new BigDecimal("100.0000"), new BigDecimal("100.0000"), BigDecimal.ZERO);
        var boundary = payables.settings(VIEWER, 1);
        assertEquals(new BigDecimal("100.0000"), boundary.quantityTolerancePercent());
        assertEquals(new BigDecimal("100.0000"), boundary.priceTolerancePercent());
        assertEquals(new BigDecimal("0.00"), boundary.approvalLimit());
        String entityCode = "AP-DEF-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Default payables settings " + suffix, "EUR");
        long noSettingsEntity = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);
        var fallback = payables.settings(VIEWER, noSettingsEntity);
        assertEquals(BigDecimal.ZERO.setScale(4), fallback.quantityTolerancePercent());
        assertEquals(BigDecimal.ZERO.setScale(4), fallback.priceTolerancePercent());
        assertEquals(new BigDecimal("10000.00"), fallback.approvalLimit());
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

    /** A receipt and price tolerance admit exact configured boundaries. */
    @Test
    void matchAcceptsExactQuantityAndPriceToleranceBoundaries() {
        payables.configure(ADMIN, 1, new BigDecimal("20.0000"), new BigDecimal("25.0000"),
                new BigDecimal("10000.00"));
        long orderId = partiallyReceivedOrder(new BigDecimal("5"), new BigDecimal("3"),
                new BigDecimal("40.00"), "TOLERANCE");
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-TOLERANCE-" + suffix,
                "AP-TOLERANCE-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-TOLERANCE-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        var matched = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, matched.status());
        assertEquals(PayableMatchStatus.MATCHED, matched.matchStatus());
        assertEquals(new BigDecimal("1.000000"), matched.lines().getFirst().quantityVariance());
        assertEquals(new BigDecimal("40.00"), matched.lines().getFirst().priceVarianceAmount());
    }

    /** Quantity and price exceptions are both retained before an explicit override. */
    @Test
    void matchRecordsQuantityAndPriceExceptionsTogether() {
        long orderId = partiallyReceivedOrder(new BigDecimal("5"), new BigDecimal("3"),
                new BigDecimal("40.00"), "COMBINED-EXCEPTION");
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-COMBINED-EXC-" + suffix,
                "AP-COMBINED-EXC-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-COMBINED-EXC-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        var exception = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.EXCEPTION, exception.status());
        assertEquals(new BigDecimal("2.000000"), exception.lines().getFirst().quantityVariance());
        assertEquals(new BigDecimal("50.00"), exception.lines().getFirst().priceVarianceAmount());
        assertTrue(exception.lines().getFirst().matchReason().contains("Quantity exceeds"));
        assertTrue(exception.lines().getFirst().matchReason().contains("Price variance exceeds"));
        payables.submitForApproval(ADMIN, 1, invoiceId, "Accepted with a documented supplier correction");
        payables.approve(ADMIN, 1, invoiceId, "Override reviewed");
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** Matched invoices above the approval limit require an explicit approval transition. */
    @Test
    void matchedInvoiceRequiresApprovalAboveLimit() {
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20.00"));
        long orderId = receivedOrder(BigDecimal.ONE, new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-APPROVAL-REQUIRED-" + suffix,
                "AP-APPROVAL-REQUIRED-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-APPROVAL-REQUIRED-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.MATCHED, payables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.approve(ADMIN, 1, invoiceId, "Approve before submission"));
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        assertEquals(PayableInvoiceStatus.PENDING_APPROVAL, payables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.submitForApproval(ADMIN, 1, invoiceId, null));
        payables.approve(ADMIN, 1, invoiceId, "Above-limit invoice reviewed");
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** Rejection resets matching state, permits re-match, and preserves the approval gate. */
    @Test
    void rejectedInvoiceCanBeCorrectedAndResubmitted() {
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20.00"));
        long orderId = receivedOrder(BigDecimal.ONE, new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-REJECT-" + suffix,
                "AP-REJECT-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-REJECT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        assertThrows(IllegalArgumentException.class, () -> payables.reject(ADMIN, 1, invoiceId, " "));
        payables.reject(ADMIN, 1, invoiceId, "Quantity needs correction");
        var rejected = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.DRAFT, rejected.status());
        assertEquals(PayableMatchStatus.UNMATCHED, rejected.matchStatus());
        assertEquals(BigDecimal.ZERO.setScale(6), rejected.lines().getFirst().matchedQuantity());
        assertThrows(IllegalArgumentException.class,
                () -> payables.reject(ADMIN, 1, invoiceId, "Already rejected"));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Corrected invoice accepted");
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** Zero-cost PO lines are explicit price exceptions; their credit mirrors without accrual. */
    @Test
    void zeroCostPurchaseOrderVarianceCanBeOverriddenAndCredited() {
        long orderId = receivedOrder(BigDecimal.ONE, BigDecimal.ZERO);
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ZERO-COST-" + suffix,
                "AP-ZERO-COST-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-ZERO-COST-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("10.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        assertTrue(payables.invoice(VIEWER, 1, invoiceId).lines().getFirst()
                .matchReason().contains("PO unit price is zero"));
        payables.submitForApproval(ADMIN, 1, invoiceId, "Approved sample material cost");
        payables.approve(ADMIN, 1, invoiceId, "Sample cost approved");
        payables.postInvoice(ADMIN, 1, invoiceId);
        long creditId = payables.createCreditNote(ADMIN, 1, "AP-ZERO-COST-CREDIT-" + suffix,
                "AP-ZERO-COST-CREDIT-KEY-" + suffix, invoiceId, DATE,
                List.of(new PayableCreditLineRequest(1, BigDecimal.ONE)));
        payables.postCreditNote(ADMIN, 1, creditId);
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** An explicit exception override must produce an approved invoice that can post. */
    @Test
    void exceptionOverrideCanBeApprovedAndPosted() {
        long orderId = receivedOrder(new BigDecimal("5"), new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-OVERRIDE-" + suffix,
                "AP-OVERRIDE-KEY-" + suffix, supplierId, orderId, DATE, "SUP-OVERRIDE-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.EXCEPTION, payables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.submitForApproval(ADMIN, 1, invoiceId, " "));

        payables.submitForApproval(ADMIN, 1, invoiceId, "Accepted 25% price variance");
        payables.approve(ADMIN, 1, invoiceId, "Approved exception override");
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, 1, invoiceId).status());
        assertEquals(PayableMatchStatus.MATCHED, payables.invoice(VIEWER, 1, invoiceId).matchStatus());
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** Credit notes reserve line capacity, release it on cancellation, and post exact remainders. */
    @Test
    void creditNotesReserveCancelAndPostRemainder() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("3"), new BigDecimal("40.00"));
        var creditLines = List.of(new PayableCreditLineRequest(1, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-INVALID-" + suffix, "AP-CREDIT-INVALID-KEY-" + suffix,
                invoiceId, null, creditLines));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-INVALID-" + suffix, "AP-CREDIT-INVALID-KEY-" + suffix,
                invoiceId, DATE, null));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-INVALID-" + suffix, "AP-CREDIT-INVALID-KEY-" + suffix,
                invoiceId, DATE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-INVALID-" + suffix, "AP-CREDIT-INVALID-KEY-" + suffix,
                invoiceId, DATE, java.util.Collections.nCopies(41, creditLines.getFirst())));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-INVALID-" + suffix, "AP-CREDIT-INVALID-KEY-" + suffix,
                invoiceId, DATE, List.of(new PayableCreditLineRequest(1, BigDecimal.ZERO))));

        String creditReference = "AP-CREDIT-ONE-" + suffix;
        String creditSource = "AP-CREDIT-ONE-KEY-" + suffix;
        long creditId = payables.createCreditNote(ADMIN, 1, creditReference, creditSource,
                invoiceId, DATE, creditLines);
        assertEquals(creditId, payables.createCreditNote(ADMIN, 1, creditReference, creditSource,
                invoiceId, DATE, creditLines));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                creditReference + "-REPLAY", creditSource, invoiceId, DATE, creditLines));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                creditReference, creditSource, invoiceId, DATE,
                List.of(new PayableCreditLineRequest(1, new BigDecimal("2")))));
        assertThrows(IllegalArgumentException.class, () -> payables.createCreditNote(ADMIN, 1,
                "AP-CREDIT-OVER-" + suffix, "AP-CREDIT-OVER-KEY-" + suffix, invoiceId, DATE,
                List.of(new PayableCreditLineRequest(1, new BigDecimal("3")))));
        long cancelledId = payables.createCreditNote(ADMIN, 1, "AP-CREDIT-CANCEL-" + suffix,
                "AP-CREDIT-CANCEL-KEY-" + suffix, invoiceId, DATE, creditLines);
        var page = payables.searchCreditNotes(VIEWER, 1, "AP-CREDIT-", PayableCreditStatus.DRAFT, 0, 1);
        assertEquals(2, page.total());
        assertTrue(page.hasNext());
        payables.cancelCreditDraft(ADMIN, 1, cancelledId, "Duplicate draft withdrawn");
        assertEquals(PayableCreditStatus.CANCELLED, payables.creditNote(VIEWER, 1, cancelledId).status());
        assertEquals(2, payables.creditHistory(VIEWER, 1, cancelledId).size());
        assertThrows(IllegalArgumentException.class, () -> payables.postCreditNote(ADMIN, 1, cancelledId));

        payables.postCreditNote(ADMIN, 1, creditId);
        assertEquals(new BigDecimal("96.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        var balanceAfterCreditPost = accounting.trialBalance(VIEWER, 1, DATE);
        assertThrows(IllegalArgumentException.class, () -> payables.postCreditNote(ADMIN, 1, creditId));
        assertEquals(balanceAfterCreditPost, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(new BigDecimal("96.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        long remainderCredit = payables.createCreditNote(ADMIN, 1, "AP-CREDIT-REMAINDER-" + suffix,
                "AP-CREDIT-REMAINDER-KEY-" + suffix, invoiceId, DATE,
                List.of(new PayableCreditLineRequest(1, new BigDecimal("2"))));
        payables.postCreditNote(ADMIN, 1, remainderCredit);
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** Installment schedules replace atomically and carry the final rounding cent. */
    @Test
    void paymentScheduleReplacementBalancesAndValidatesBounds() {
        payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("1.0000"), new BigDecimal("10000.00"));
        long invoiceId = postedMatchedInvoice(new BigDecimal("3"), new BigDecimal("40.01"));
        payables.createPaymentSchedule(ADMIN, 1, invoiceId, 3, DATE.plusDays(10), 30);
        var firstSchedule = payables.paymentSchedule(VIEWER, 1, invoiceId);
        assertEquals(3, firstSchedule.size());
        assertEquals(new BigDecimal("48.01"), firstSchedule.getFirst().amount());
        assertEquals(new BigDecimal("48.02"), firstSchedule.getLast().amount());
        assertEquals(DATE.plusDays(10), firstSchedule.getFirst().dueDate());
        assertEquals(DATE.plusDays(70), firstSchedule.getLast().dueDate());

        payables.createPaymentSchedule(ADMIN, 1, invoiceId, 2, DATE, 0);
        var replacement = payables.paymentSchedule(VIEWER, 1, invoiceId);
        assertEquals(2, replacement.size());
        assertEquals(new BigDecimal("72.02"), replacement.getFirst().amount());
        assertEquals(new BigDecimal("72.02"), replacement.getLast().amount());
        assertEquals(DATE, replacement.getLast().dueDate());
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, invoiceId, 0, DATE, 30));
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, invoiceId, 25, DATE, 30));
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, invoiceId, 2, null, 30));
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, invoiceId, 2, DATE, -1));
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, invoiceId, 2, DATE, 366));
        long draftOrder = receivedOrder(new BigDecimal("2"), new BigDecimal("40.00"));
        long draftInvoice = payables.createSupplierInvoice(ADMIN, 1, "AP-SCHEDULE-DRAFT-" + suffix,
                "AP-SCHEDULE-DRAFT-KEY-" + suffix, supplierId, draftOrder, DATE,
                "AP-SCHEDULE-DRAFT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> payables.createPaymentSchedule(ADMIN, 1, draftInvoice, 1, DATE, 0));
        long approvedOrder = receivedOrder(new BigDecimal("4"), new BigDecimal("40.00"));
        long approvedInvoice = payables.createSupplierInvoice(ADMIN, 1, "AP-SCHEDULE-APPROVED-" + suffix,
                "AP-SCHEDULE-APPROVED-KEY-" + suffix, supplierId, approvedOrder, DATE,
                "AP-SCHEDULE-APPROVED-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, approvedInvoice);
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, 1, approvedInvoice).status());
        payables.createPaymentSchedule(ADMIN, 1, approvedInvoice, 1, DATE, 0);
        assertEquals(1, payables.paymentSchedule(VIEWER, 1, approvedInvoice).size());
        assertThrows(SecurityException.class,
                () -> payables.createPaymentSchedule(VIEWER, 1, invoiceId, 2, DATE, 30));
    }

    /** Receipt-line invoices clear the immutable receipt-time source amount after a PO price amendment. */
    @Test
    void receiptLineInvoiceClearsReceiptTimeAmountAfterPoPriceAmendment() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("10.00"));
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId,
                "AP-SOURCE-RCV-" + suffix, "AP-SOURCE-RCV-REF-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        procurement.amendPurchaseOrderLine(ADMIN, 1, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Reprice only the outstanding order quantity");
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-SOURCE-INV-" + suffix,
                "AP-SOURCE-INV-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-SOURCE-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"),
                        new BigDecimal("12.00"), taxCategory, receiptId, 1)));

        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);

        var journal = accounting.journal(VIEWER, 1, payables.invoice(VIEWER, 1, invoiceId).journalId());
        var accrual = accounting.requireMappedAccount(VIEWER, 1, AccountRole.RECEIPT_ACCRUAL);
        var inputVat = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT);
        var expense = accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE);
        var payable = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE);

        var savedLine = payables.invoice(VIEWER, 1, invoiceId).lines().getFirst();
        assertEquals(1, savedLine.receiptAllocations().size());
        assertEquals(new BigDecimal("4.000000"), savedLine.receiptAllocations().getFirst().matchedBaseQuantity());
        assertEquals(new BigDecimal("40.00"),
                savedLine.receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(accrual.id(), journal.lines().get(0).accountId());
        assertEquals(new BigDecimal("40.00"), journal.lines().get(0).debit());
        assertEquals(4, journal.lines().size());
        assertEquals(inputVat.id(), journal.lines().get(1).accountId());
        assertEquals(new BigDecimal("9.60"), journal.lines().get(1).debit());
        assertEquals(expense.id(), journal.lines().get(2).accountId());
        assertEquals(new BigDecimal("8.00"), journal.lines().get(2).debit());
        assertEquals(payable.id(), journal.lines().get(3).accountId());
        assertEquals(new BigDecimal("57.60"), journal.lines().get(3).credit());
    }

    @Test
    void oneInvoiceLineCanAllocateAcrossReceiptsAndClearTheirSourceAmounts() {
        RepricedReceipts receipts = repricedReceipts();
        List<PayableInvoiceReceiptAllocationRequest> allocations = List.of(
                new PayableInvoiceReceiptAllocationRequest(receipts.firstReceiptId(), 1,
                        new BigDecimal("4")),
                new PayableInvoiceReceiptAllocationRequest(receipts.secondReceiptId(), 1,
                        new BigDecimal("6")));
        List<PayableInvoiceLineRequest> lines = List.of(new PayableInvoiceLineRequest(1,
                new BigDecimal("10"), new BigDecimal("12.00"), taxCategory, null, null, allocations));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-MULTI-" + suffix,
                "AP-MULTI-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-MULTI-" + suffix, lines);
        assertEquals(invoiceId, payables.createSupplierInvoice(ADMIN, 1, "AP-MULTI-" + suffix,
                "AP-MULTI-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-MULTI-" + suffix, lines));

        List<PayableInvoiceLineRequest> changedAllocations = List.of(new PayableInvoiceLineRequest(1,
                new BigDecimal("10"), new BigDecimal("12.00"), taxCategory, null, null,
                List.of(new PayableInvoiceReceiptAllocationRequest(receipts.firstReceiptId(), 1,
                                new BigDecimal("3")),
                        new PayableInvoiceReceiptAllocationRequest(receipts.secondReceiptId(), 1,
                                new BigDecimal("7")))));
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-MULTI-" + suffix, "AP-MULTI-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-MULTI-" + suffix, changedAllocations));

        payables.matchInvoice(ADMIN, 1, invoiceId);
        var matched = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, matched.status());
        assertEquals(new BigDecimal("8.00"), matched.lines().getFirst().priceVarianceAmount());
        assertEquals(new BigDecimal("40.00"),
                matched.lines().getFirst().receiptAllocations().get(0).functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("72.00"),
                matched.lines().getFirst().receiptAllocations().get(1).functionalCurrencySourceAmount());

        payables.postInvoice(ADMIN, 1, invoiceId);
        var journal = accounting.journal(VIEWER, 1, payables.invoice(VIEWER, 1, invoiceId).journalId());
        var accrual = accounting.requireMappedAccount(VIEWER, 1, AccountRole.RECEIPT_ACCRUAL);
        var inputVat = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT);
        var expense = accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE);
        var payable = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE);
        assertEquals(new BigDecimal("112.00"), journal.lines().get(0).debit());
        assertEquals(accrual.id(), journal.lines().get(0).accountId());
        assertEquals(inputVat.id(), journal.lines().get(1).accountId());
        assertEquals(new BigDecimal("24.00"), journal.lines().get(1).debit());
        assertEquals(expense.id(), journal.lines().get(2).accountId());
        assertEquals(new BigDecimal("8.00"), journal.lines().get(2).debit());
        assertEquals(payable.id(), journal.lines().get(3).accountId());
        assertEquals(new BigDecimal("144.00"), journal.lines().get(3).credit());
    }

    @Test
    void splitInvoicesClearTheOriginalAndAmendedReceiptValues() {
        RepricedReceipts receipts = repricedReceipts();
        long firstInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-SPLIT1-" + suffix,
                "AP-SPLIT1-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-SPLIT1-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"), new BigDecimal("12.00"),
                        taxCategory, receipts.firstReceiptId(), 1)));
        payables.matchInvoice(ADMIN, 1, firstInvoiceId);
        payables.postInvoice(ADMIN, 1, firstInvoiceId);

        long secondInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-SPLIT2-" + suffix,
                "AP-SPLIT2-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-SPLIT2-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("6"), new BigDecimal("12.00"),
                        taxCategory, receipts.secondReceiptId(), 1)));
        payables.matchInvoice(ADMIN, 1, secondInvoiceId);
        payables.postInvoice(ADMIN, 1, secondInvoiceId);

        var firstLine = payables.invoice(VIEWER, 1, firstInvoiceId).lines().getFirst();
        var secondLine = payables.invoice(VIEWER, 1, secondInvoiceId).lines().getFirst();
        assertEquals(new BigDecimal("40.00"),
                firstLine.receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("72.00"),
                secondLine.receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("40.00"), accounting.journal(VIEWER, 1,
                payables.invoice(VIEWER, 1, firstInvoiceId).journalId()).lines().getFirst().debit());
        assertEquals(new BigDecimal("72.00"), accounting.journal(VIEWER, 1,
                payables.invoice(VIEWER, 1, secondInvoiceId).journalId()).lines().getFirst().debit());
    }

    @Test
    void cumulativeReceiptAllocationRoundsToCentsWithoutLosingTheSourceTotal() {
        long orderId = acknowledgedOrder(new BigDecimal("3"), new BigDecimal("0.3333"));
        long receiptId = recordReceipt(orderId, new BigDecimal("3"), "ROUND");
        BigDecimal[] expectedAmounts = {new BigDecimal("0.33"), new BigDecimal("0.34"),
                new BigDecimal("0.33")};

        for (int index = 0; index < expectedAmounts.length; index++) {
            String token = Integer.toString(index + 1);
            long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ROUND-" + token + "-" + suffix,
                    "AP-ROUND-KEY-" + token + "-" + suffix, supplierId, orderId, DATE,
                    "SUP-ROUND-" + token + "-" + suffix,
                    List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("0.3333"),
                            taxCategory, receiptId, 1)));
            payables.matchInvoice(ADMIN, 1, invoiceId);
            var allocation = payables.invoice(VIEWER, 1, invoiceId).lines().getFirst()
                    .receiptAllocations().getFirst();
            assertEquals(expectedAmounts[index], allocation.functionalCurrencySourceAmount());
        }
        assertEquals(new BigDecimal("1.00"), jdbc.queryForObject(
                "SELECT SUM(functional_currency_source_amount) FROM payables_invoice_receipt_allocation "
                        + "WHERE entity_id = 1 AND procurement_receipt_id = ?",
                BigDecimal.class, receiptId));
    }

    @Test
    void releasedReceiptAllocationDoesNotDistortLaterCumulativeRounding() {
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        long orderId = acknowledgedOrder(new BigDecimal("3"), new BigDecimal("0.3333"));
        long receiptId = recordReceipt(orderId, new BigDecimal("3"), "ROUND-RELEASE");
        long firstInvoiceId = createSmallReceiptInvoice(orderId, receiptId, "ROUND-RELEASE-1");
        payables.matchInvoice(ADMIN, 1, firstInvoiceId);
        payables.submitForApproval(ADMIN, 1, firstInvoiceId, null);
        payables.reject(ADMIN, 1, firstInvoiceId, "Release the first source allocation.");

        long secondInvoiceId = createSmallReceiptInvoice(orderId, receiptId, "ROUND-RELEASE-2");
        payables.matchInvoice(ADMIN, 1, secondInvoiceId);
        long thirdInvoiceId = createSmallReceiptInvoice(orderId, receiptId, "ROUND-RELEASE-3");
        payables.matchInvoice(ADMIN, 1, thirdInvoiceId);
        payables.matchInvoice(ADMIN, 1, firstInvoiceId);

        assertEquals(new BigDecimal("0.33"), payables.invoice(VIEWER, 1, firstInvoiceId).lines().getFirst()
                .receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("0.33"), payables.invoice(VIEWER, 1, secondInvoiceId).lines().getFirst()
                .receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("0.34"), payables.invoice(VIEWER, 1, thirdInvoiceId).lines().getFirst()
                .receiptAllocations().getFirst().functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("1.00"), jdbc.queryForObject(
                "SELECT SUM(functional_currency_source_amount) FROM payables_invoice_receipt_allocation "
                        + "WHERE entity_id = 1 AND procurement_receipt_id = ?",
                BigDecimal.class, receiptId));
    }

    @Test
    void invoiceQuantityBeyondItsReceiptAllocationIsAnExceptionAndCannotClearExtraAccrual() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("10.00"));
        long receiptId = recordReceipt(orderId, new BigDecimal("4"), "OVER-INVOICE");
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-OVER-" + suffix,
                "AP-ALLOC-OVER-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ALLOC-OVER-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"), new BigDecimal("10.00"),
                        taxCategory, receiptId, 1)));

        payables.matchInvoice(ADMIN, 1, invoiceId);
        var exception = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.EXCEPTION, exception.status());
        assertEquals(new BigDecimal("4.000000"), exception.lines().getFirst().matchedQuantity());
        assertEquals(new BigDecimal("1.000000"), exception.lines().getFirst().quantityVariance());
        assertEquals(new BigDecimal("40.00"), exception.lines().getFirst().receiptAllocations()
                .getFirst().functionalCurrencySourceAmount());

        payables.submitForApproval(ADMIN, 1, invoiceId, "Accept only the received quantity for clearing.");
        assertEquals(new BigDecimal("4.000000"),
                payables.invoice(VIEWER, 1, invoiceId).lines().getFirst().matchedQuantity());
        payables.approve(ADMIN, 1, invoiceId, "Approved with receipt quantity exception.");
        payables.postInvoice(ADMIN, 1, invoiceId);
        var journal = accounting.journal(VIEWER, 1, payables.invoice(VIEWER, 1, invoiceId).journalId());
        assertEquals(new BigDecimal("40.00"), journal.lines().getFirst().debit());
        assertEquals(new BigDecimal("10.00"), journal.lines().get(2).debit());
    }

    @Test
    void receiptLineCannotBeMatchedBeyondItsCumulativeBaseQuantity() {
        long orderId = acknowledgedOrder(new BigDecimal("4"), new BigDecimal("10.00"));
        long receiptId = recordReceipt(orderId, new BigDecimal("4"), "CUMULATIVE");
        long firstInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-CUM1-" + suffix,
                "AP-ALLOC-CUM1-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ALLOC-CUM1-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("3"), new BigDecimal("10.00"),
                        taxCategory, receiptId, 1)));
        payables.matchInvoice(ADMIN, 1, firstInvoiceId);
        long secondInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-CUM2-" + suffix,
                "AP-ALLOC-CUM2-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ALLOC-CUM2-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"), new BigDecimal("10.00"),
                        taxCategory, receiptId, 1)));

        assertThrows(IllegalArgumentException.class, () -> payables.matchInvoice(ADMIN, 1, secondInvoiceId));

        var firstAllocation = payables.invoice(VIEWER, 1, firstInvoiceId).lines().getFirst()
                .receiptAllocations().getFirst();
        var secondInvoice = payables.invoice(VIEWER, 1, secondInvoiceId);
        assertEquals(new BigDecimal("30.00"), firstAllocation.functionalCurrencySourceAmount());
        assertEquals(PayableInvoiceStatus.DRAFT, secondInvoice.status());
        assertNull(secondInvoice.lines().getFirst().receiptAllocations()
                .getFirst().functionalCurrencySourceAmount());
    }

    @Test
    void failedMultiReceiptMatchRollsBackEarlierAllocationUpdates() {
        RepricedReceipts receipts = repricedReceipts();
        long blockerInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-LOCK-" + suffix,
                "AP-ALLOC-LOCK-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-ALLOC-LOCK-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("6"), new BigDecimal("12.00"),
                        taxCategory, receipts.secondReceiptId(), 1)));
        payables.matchInvoice(ADMIN, 1, blockerInvoiceId);
        List<PayableInvoiceLineRequest> lines = List.of(new PayableInvoiceLineRequest(1,
                new BigDecimal("10"), new BigDecimal("12.00"), taxCategory, null, null,
                List.of(new PayableInvoiceReceiptAllocationRequest(receipts.firstReceiptId(), 1,
                                new BigDecimal("4")),
                        new PayableInvoiceReceiptAllocationRequest(receipts.secondReceiptId(), 1,
                                new BigDecimal("6")))));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-ROLLBACK-" + suffix,
                "AP-ALLOC-ROLLBACK-KEY-" + suffix, supplierId, receipts.orderId(), DATE,
                "SUP-ALLOC-ROLLBACK-" + suffix, lines);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        assertThrows(IllegalArgumentException.class, () -> payables.matchInvoice(ADMIN, 1, invoiceId));

        var savedInvoice = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.DRAFT, savedInvoice.status());
        assertNull(savedInvoice.lines().getFirst().receiptAllocations().get(0)
                .functionalCurrencySourceAmount());
        assertNull(savedInvoice.lines().getFirst().receiptAllocations().get(1)
                .functionalCurrencySourceAmount());
        assertEquals(new BigDecimal("72.00"), payables.invoice(VIEWER, 1, blockerInvoiceId)
                .lines().getFirst().receiptAllocations().getFirst().functionalCurrencySourceAmount());
    }

    @Test
    void unavailableReceiptValuationKeepsLegacyPoPriceClearing() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("10.00"));
        long receiptId = recordReceipt(orderId, new BigDecimal("4"), "LEGACY");
        procurement.amendPurchaseOrderLine(ADMIN, 1, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Reprice the open purchase order line");
        jdbc.update("UPDATE procurement_receipt_line SET base_quantity = NULL, source_currency = NULL, "
                        + "source_unit_price = NULL, source_extension = NULL, valuation_status = 'UNAVAILABLE' "
                        + "WHERE entity_id = 1 AND receipt_id = ? AND line_number = 1",
                receiptId);
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-LEGACY-" + suffix,
                "AP-ALLOC-LEGACY-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ALLOC-LEGACY-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"), new BigDecimal("12.00"),
                        taxCategory, receiptId, 1)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);

        var invoice = payables.invoice(VIEWER, 1, invoiceId);
        var journal = accounting.journal(VIEWER, 1, invoice.journalId());
        assertTrue(invoice.lines().getFirst().receiptAllocations().isEmpty());
        assertEquals(new BigDecimal("48.00"), journal.lines().getFirst().debit());
        assertEquals(3, journal.lines().size());
    }

    @Test
    void heldAndForeignPurchaseOrderReceiptAllocationsAreRejected() {
        var source = receivedOrderWithReceipt(BigDecimal.ONE, new BigDecimal("10.00"));
        jdbc.update("UPDATE procurement_receipt_line SET valuation_status = 'HELD' "
                        + "WHERE entity_id = 1 AND receipt_id = ? AND line_number = 1",
                source.receiptId());
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-ALLOC-HELD-" + suffix, "AP-ALLOC-HELD-KEY-" + suffix, supplierId,
                source.orderId(), DATE, "SUP-ALLOC-HELD-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("10.00"),
                        taxCategory, source.receiptId(), 1))));

        long otherOrderId = acknowledgedOrder(BigDecimal.ONE, new BigDecimal("10.00"));
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-ALLOC-FOREIGN-" + suffix, "AP-ALLOC-FOREIGN-KEY-" + suffix, supplierId,
                otherOrderId, DATE, "SUP-ALLOC-FOREIGN-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("10.00"),
                        taxCategory, null, null,
                        List.of(new PayableInvoiceReceiptAllocationRequest(source.receiptId(), 1,
                                BigDecimal.ONE))))));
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
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 99999,
                "AP-ISO-" + suffix, "AP-ISO-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ISO-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null))));
        assertThrows(SecurityException.class, () -> payables.createSupplierInvoice(VIEWER, 1,
                "AP-ISO-" + suffix, "AP-ISO-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-ISO-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null))));
        assertThrows(IllegalArgumentException.class, () -> payables.invoice(VIEWER, 99999, invoiceId));

        ReceivedOrder receipt = receivedOrderWithReceipt(BigDecimal.ONE, new BigDecimal("40.00"));
        long allocatedInvoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-ALLOC-ISO-" + suffix,
                "AP-ALLOC-ISO-KEY-" + suffix, supplierId, receipt.orderId(), DATE,
                "SUP-ALLOC-ISO-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, receipt.receiptId(), 1)));
        String otherEntityCode = "AP-ALLOC-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Allocation isolation " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherEntityCode);
        assertThrows(IllegalArgumentException.class,
                () -> payables.invoice(VIEWER, otherEntityId, allocatedInvoiceId));
        assertThrows(IllegalArgumentException.class,
                () -> procurement.receiptMatchingSnapshot(ADMIN, otherEntityId, receipt.receiptId()));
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
                "AP-SRC-REPLAY-" + suffix, "AP-SRC-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-SRC-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"),
                        new BigDecimal("40.00"), taxCategory, null, null))));
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-SRC-OTHER-" + suffix, "AP-SRC-KEY-" + suffix, supplierId, orderId, DATE,
                "SUP-SRC-OTHER-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("1"),
                        new BigDecimal("40.00"), taxCategory, null, null))));
    }

    @Test
    void legacyInvoiceRetryRetainsThePreAllocationPayloadHash() throws NoSuchAlgorithmException {
        long orderId = receivedOrder(BigDecimal.ONE, new BigDecimal("40.00"));
        String reference = "AP-LEGACY-HASH-" + suffix;
        String sourceKey = "AP-LEGACY-HASH-KEY-" + suffix;
        String supplierNumber = "SUP-LEGACY-HASH-" + suffix;
        List<PayableInvoiceLineRequest> lines = List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                new BigDecimal("40.00"), taxCategory, null, null));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, reference, sourceKey,
                supplierId, orderId, DATE, supplierNumber, lines);
        String legacyLinePayload = "1:1:40:" + taxCategory + "::";
        String legacyPayload = supplierId + "|" + orderId + "|" + DATE + "|" + supplierNumber
                + "|" + List.of(legacyLinePayload);
        String legacyHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(legacyPayload.getBytes(StandardCharsets.UTF_8)));
        jdbc.update("UPDATE payables_invoice SET payload_hash = ? WHERE entity_id = 1 AND id = ?",
                legacyHash, invoiceId);

        assertEquals(invoiceId, payables.createSupplierInvoice(ADMIN, 1, reference, sourceKey,
                supplierId, orderId, DATE, supplierNumber, lines));
    }

    /** Receipt references are checked against both the purchase order and its invoice line. */
    @Test
    void supplierInvoiceReceiptReferencesAreValidated() {
        var firstReceipt = receivedOrderWithReceipt(new BigDecimal("5"), new BigDecimal("40.00"));
        var otherReceipt = receivedOrderWithReceipt(BigDecimal.ONE, new BigDecimal("40.00"));
        var explicitReceiptLine = List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                new BigDecimal("40.00"), taxCategory, firstReceipt.receiptId(), 1));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-RECEIPT-EXACT-" + suffix,
                "AP-RECEIPT-EXACT-KEY-" + suffix, supplierId, firstReceipt.orderId(), DATE,
                "AP-RECEIPT-EXACT-SUP-" + suffix, explicitReceiptLine);
        payables.matchInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, 1, invoiceId).status());
        assertEquals(firstReceipt.receiptId(), payables.invoice(VIEWER, 1, invoiceId)
                .lines().getFirst().receiptId());

        long receiptOnlyInvoice = payables.createSupplierInvoice(ADMIN, 1,
                "AP-RECEIPT-ONLY-" + suffix, "AP-RECEIPT-ONLY-KEY-" + suffix,
                supplierId, firstReceipt.orderId(), DATE, "AP-RECEIPT-ONLY-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, firstReceipt.receiptId(), null)));
        payables.matchInvoice(ADMIN, 1, receiptOnlyInvoice);
        assertEquals(PayableInvoiceStatus.APPROVED,
                payables.invoice(VIEWER, 1, receiptOnlyInvoice).status());
        var invoices = payables.searchInvoices(VIEWER, 1, "AP-RECEIPT-", null, 0, 1);
        assertEquals(2, invoices.total());
        assertTrue(invoices.hasNext());
        assertEquals(2, payables.searchInvoices(VIEWER, 1, "", PayableInvoiceStatus.APPROVED,
                0, 10).total());

        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-RECEIPT-OTHER-" + suffix, "AP-RECEIPT-OTHER-KEY-" + suffix,
                supplierId, firstReceipt.orderId(), DATE, "AP-RECEIPT-OTHER-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, otherReceipt.receiptId(), 1))));
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                "AP-RECEIPT-LINE-" + suffix, "AP-RECEIPT-LINE-KEY-" + suffix,
                supplierId, firstReceipt.orderId(), DATE, "AP-RECEIPT-LINE-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, firstReceipt.receiptId(), 99))));
    }

    /** Dispute blocks allocation; resolve allows payment. */
    @Test
    void disputeBlocksAllocationUntilResolved() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"));
        long payId = payables.recordPayment(ADMIN, 1, "AP-DSP-PAY-" + suffix, "AP-DSP-PAY-KEY-" + suffix,
                supplierId, new BigDecimal("96.00"), "EUR", DATE);
        assertThrows(IllegalArgumentException.class, () -> payables.openDispute(ADMIN, 1, invoiceId, " "));
        long disputeId = payables.openDispute(ADMIN, 1, invoiceId, "Quantity short delivery.");
        long secondDisputeId = payables.openDispute(ADMIN, 1, invoiceId, "Supplier requested recheck.");
        assertTrue(payables.invoice(VIEWER, 1, invoiceId).disputed());
        assertEquals(PayableDisputeStatus.OPEN, payables.dispute(VIEWER, 1, disputeId).status());
        var openPage = payables.searchDisputes(VIEWER, 1, invoiceId, PayableDisputeStatus.OPEN, 0, 1);
        assertEquals(2, openPage.total());
        assertTrue(openPage.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("96.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.resolveDispute(ADMIN, 1, disputeId, " ", false));
        payables.resolveDispute(ADMIN, 1, disputeId, "Credit note agreed separately.", false);
        assertTrue(payables.invoice(VIEWER, 1, invoiceId).disputed());
        assertThrows(IllegalArgumentException.class,
                () -> payables.resolveDispute(ADMIN, 1, disputeId, "Already resolved", false));
        payables.resolveDispute(ADMIN, 1, secondDisputeId, "Quantity confirmed.", false);
        assertEquals(false, payables.invoice(VIEWER, 1, invoiceId).disputed());
        payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("96.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** Allocation validates supplier, both balances and duplicate invoice allocations. */
    @Test
    void paymentAllocationLimitsAndSearchAreEnforced() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"));
        long paymentId = payables.recordPayment(ADMIN, 1, "AP-ALLOC-PRIMARY-" + suffix,
                "AP-ALLOC-PRIMARY-KEY-" + suffix, supplierId, new BigDecimal("100.00"), "EUR", DATE);
        long otherSupplier = crm.createAccount(ADMIN, 1, "AP-ALLOC-OTHER-SUP-" + suffix,
                "Other payable supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-ALLOC-OTHER-SUP-ID-" + suffix);
        long otherPayment = payables.recordPayment(ADMIN, 1, "AP-ALLOC-OTHER-PAY-" + suffix,
                "AP-ALLOC-OTHER-PAY-KEY-" + suffix, otherSupplier, BigDecimal.ONE, "EUR", DATE);
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, otherPayment, invoiceId, BigDecimal.ONE));

        long partialPayment = payables.recordPayment(ADMIN, 1, "AP-ALLOC-PARTIAL-" + suffix,
                "AP-ALLOC-PARTIAL-KEY-" + suffix, supplierId, new BigDecimal("2.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, partialPayment, invoiceId, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, partialPayment, invoiceId, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("101.00")));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("96.00")));
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("95.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(PayablePaymentStatus.PARTIALLY_ALLOCATED, payables.payment(VIEWER, 1, paymentId).status());

        var page = payables.searchPayments(VIEWER, 1, "AP-ALLOC-", null, 0, 1);
        assertEquals(3, page.total());
        assertTrue(page.hasNext());
        assertEquals(1, payables.searchPayments(VIEWER, 1, "", PayablePaymentStatus.UNALLOCATED,
                0, 10).total());
        assertTrue(payables.searchPayments(VIEWER, 1, "AP-ALLOC-PRIMARY-" + suffix,
                PayablePaymentStatus.PARTIALLY_ALLOCATED, 0, 10).entries().stream()
                .anyMatch(payment -> payment.id() == paymentId));
        assertThrows(IllegalArgumentException.class,
                () -> payables.searchPayments(VIEWER, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> payables.searchPayments(VIEWER, 1, "", null, 0, 101));
    }

    /** Supplier payment references are idempotent and amount/date/currency validation is bounded. */
    @Test
    void supplierPaymentValidationAndSearch() {
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, null, "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, BigDecimal.ZERO, "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, new BigDecimal("-1.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, new BigDecimal("1.001"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, BigDecimal.ONE, "EURO", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, BigDecimal.ONE, "EUR", null));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "Bad reference", "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, BigDecimal.ONE, "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                "AP-PAY-INVALID-" + suffix, null, supplierId, BigDecimal.ONE, "EUR", DATE));
        assertThrows(SecurityException.class, () -> payables.recordPayment(VIEWER, 1,
                "AP-PAY-INVALID-" + suffix, "AP-PAY-INVALID-KEY-" + suffix,
                supplierId, BigDecimal.ONE, "EUR", DATE));

        String reference = "AP-PAY-IDEM-" + suffix;
        String sourceKey = "AP-PAY-IDEM-KEY-" + suffix;
        long paymentId = payables.recordPayment(ADMIN, 1, reference, sourceKey,
                supplierId, new BigDecimal("10.00"), "EUR", DATE);
        assertEquals(paymentId, payables.recordPayment(ADMIN, 1, reference, sourceKey,
                supplierId, new BigDecimal("10.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                reference, sourceKey, supplierId, new BigDecimal("11.00"), "EUR", DATE));
        payables.recordPayment(ADMIN, 1, "AP-PAY-SECOND-" + suffix, "AP-PAY-SECOND-KEY-" + suffix,
                supplierId, new BigDecimal("12.00"), "EUR", DATE);
        var page = payables.searchPayments(VIEWER, 1, "AP-PAY", null, 0, 1);
        assertEquals(2, page.total());
        assertTrue(page.hasNext());
        assertEquals(2, payables.searchPayments(VIEWER, 1, "", PayablePaymentStatus.UNALLOCATED,
                1, 1).total());
        assertTrue(payables.searchPayments(VIEWER, 1, "AP_PAY%", null, 0, 10).entries().isEmpty());
        assertEquals(0, payables.searchPayments(VIEWER, 1, "x".repeat(101), null, 0, 10).total());
        assertThrows(IllegalArgumentException.class,
                () -> payables.searchPayments(VIEWER, 1, "", null, 0, 0));
    }

    /** Resolving a dispute may explicitly clear an exception and restore posting eligibility. */
    @Test
    void disputeResolutionCanClearMatchException() {
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"));
        long orderId = receivedOrder(new BigDecimal("5"), new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-DISPUTE-EXC-" + suffix,
                "AP-DISPUTE-EXC-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-DISPUTE-EXC-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        long disputeId = payables.openDispute(ADMIN, 1, invoiceId, "Supplier price challenged.");
        payables.resolveDispute(ADMIN, 1, disputeId, "Accepted with approval override.", true);

        var resolved = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.PENDING_APPROVAL, resolved.status());
        assertEquals(PayableMatchStatus.MATCHED, resolved.matchStatus());
        assertEquals(PayableMatchStatus.MATCHED, resolved.lines().getFirst().matchStatus());
        assertEquals(new BigDecimal("5.000000"), resolved.lines().getFirst().matchedQuantity());
        assertEquals(PayableDisputeStatus.RESOLVED, payables.dispute(VIEWER, 1, disputeId).status());
        assertEquals(1, payables.searchDisputes(VIEWER, 1, invoiceId,
                PayableDisputeStatus.RESOLVED, 0, 10).total());
        payables.approve(ADMIN, 1, invoiceId, "Approve resolved exception");
        payables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(VIEWER, 1, invoiceId).status());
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
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-REPLAY-" + suffix, "AP-EXP-KEY-" + suffix, supplierId, DATE,
                "SUP-EXP-" + suffix, "EUR", "Office supplies",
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

    /** Expense invoice boundaries and zero-rated posting omit the VAT ledger line. */
    @Test
    void expenseInvoiceValidationAndZeroRatedPosting() {
        pricing.createTaxCategory(ADMIN, 1, "AP-VAT0-" + suffix, "Zero-rated AP " + suffix);
        pricing.createTaxRule(ADMIN, 1, "AP-VAT0-" + suffix, BigDecimal.ZERO, false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        var validLine = new ExpenseLineRequest("Office service", new BigDecimal("50.00"),
                "AP-VAT0-" + suffix);
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, null));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null,
                java.util.Collections.nCopies(41, validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "Bad reference", "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, null, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, null,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EURO", null, List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, Long.MAX_VALUE, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null, List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", "x".repeat(161), List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null,
                List.of(new ExpenseLineRequest(" ", BigDecimal.ONE, "AP-VAT0-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null,
                List.of(new ExpenseLineRequest("Office service", BigDecimal.ZERO, "AP-VAT0-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null,
                List.of(new ExpenseLineRequest("Office service", new BigDecimal("50.001"),
                        "AP-VAT0-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-INVALID-" + suffix, "AP-EXP-INVALID-KEY-" + suffix, supplierId, DATE,
                "AP-EXP-INVALID-SUP-" + suffix, "EUR", null,
                List.of(new ExpenseLineRequest("Office service", BigDecimal.ONE, "NO-TAX-" + suffix))));

        String reference = "AP-EXP-ZERO-" + suffix;
        String sourceKey = "AP-EXP-ZERO-KEY-" + suffix;
        String supplierNumber = "AP-EXP-ZERO-SUP-" + suffix;
        long invoiceId = payables.createExpenseInvoice(ADMIN, 1, reference, sourceKey, supplierId, DATE,
                supplierNumber, "EUR", "Zero-rated office", List.of(validLine));
        assertEquals(invoiceId, payables.createExpenseInvoice(ADMIN, 1, reference, sourceKey,
                supplierId, DATE, supplierNumber, "EUR", "Zero-rated office", List.of(validLine)));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                reference, sourceKey, supplierId, DATE, supplierNumber, "EUR", "Zero-rated office",
                List.of(new ExpenseLineRequest("Office service", new BigDecimal("51.00"),
                        "AP-VAT0-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> payables.createExpenseInvoice(ADMIN, 1,
                "AP-EXP-DUP-" + suffix, "AP-EXP-DUP-KEY-" + suffix, supplierId, DATE,
                supplierNumber, "EUR", "Zero-rated office", List.of(validLine)));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).taxAmount());
        assertThrows(IllegalArgumentException.class, () -> payables.matchInvoice(ADMIN, 1, invoiceId));
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Zero-rated invoice accepted");
        payables.postInvoice(ADMIN, 1, invoiceId);
        TrialBalanceRow expense = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow();
        TrialBalanceRow ap = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("2000")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("50.00"), expense.debitBalance());
        assertEquals(new BigDecimal("50.00"), ap.creditBalance());
    }

    /** Proposal execution validates refreshed invoice state and groups payments by supplier. */
    @Test
    void paymentProposalExecutionGroupsSuppliersAndRejectsStaleState() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        long disputedProposal = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-DISPUTE-" + suffix,
                "AP-PROP-DISPUTE-KEY-" + suffix, DATE, supplierId, List.of(invoiceId));
        long disputeId = payables.openDispute(ADMIN, 1, invoiceId, "Supplier payment question.");
        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(ADMIN, 1,
                disputedProposal, "AP-DISPUTE-PAY-" + suffix, "AP-DISPUTE-PAY-KEY-" + suffix, DATE));
        payables.resolveDispute(ADMIN, 1, disputeId, "Invoice confirmed for settlement.", false);
        payables.cancelPaymentProposal(ADMIN, 1, disputedProposal);

        long staleProposal = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-STALE-" + suffix,
                "AP-PROP-STALE-KEY-" + suffix, DATE, supplierId, List.of(invoiceId));
        long partialPayment = payables.recordPayment(ADMIN, 1, "AP-MULTI-PART-PAY-" + suffix,
                "AP-MULTI-PART-PAY-KEY-" + suffix, supplierId, BigDecimal.ONE, "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, partialPayment, invoiceId, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(ADMIN, 1,
                staleProposal, "AP-STALE-PAY-" + suffix, "AP-STALE-PAY-KEY-" + suffix, DATE));
        payables.cancelPaymentProposal(ADMIN, 1, staleProposal);

        long otherSupplier = crm.createAccount(ADMIN, 1, "AP-GROUP-SUP-" + suffix,
                "Grouped supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-GROUP-VENDOR-" + suffix);
        long otherOrder = procurement.createPurchaseOrder(ADMIN, 1, "AP-GROUP-PO-" + suffix,
                otherSupplier, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "Second supplier item")));
        procurement.submitPurchaseOrder(ADMIN, 1, otherOrder);
        procurement.approvePurchaseOrder(APPROVER, 1, otherOrder, "Within supplier limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, otherOrder, "AP-GROUP-ACK-" + suffix, DATE);
        procurement.recordReceipt(ADMIN, 1, otherOrder, "AP-GROUP-REC-" + suffix,
                "AP-GROUP-REC-KEY-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        postPriorReceiptAccrual(new BigDecimal("40.00"), "GROUPED");
        long otherInvoice = payables.createSupplierInvoice(ADMIN, 1, "AP-GROUP-INV-" + suffix,
                "AP-GROUP-INV-KEY-" + suffix, otherSupplier, otherOrder, DATE,
                "AP-GROUP-SUP-INV-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, otherInvoice);
        payables.postInvoice(ADMIN, 1, otherInvoice);

        long proposalId = payables.createPaymentProposal(ADMIN, 1, "AP-MULTI-PROPOSAL-" + suffix,
                "AP-MULTI-PROPOSAL-KEY-" + suffix, DATE, null, List.of(otherInvoice, invoiceId));
        assertEquals(proposalId, payables.createPaymentProposal(ADMIN, 1, "AP-MULTI-PROPOSAL-" + suffix,
                "AP-MULTI-PROPOSAL-KEY-" + suffix, DATE, null, List.of(invoiceId, otherInvoice)));
        assertEquals(new BigDecimal("95.00"), payables.paymentProposal(VIEWER, 1, proposalId).totalAmount());
        assertTrue(payables.executePaymentProposal(ADMIN, 1, proposalId,
                "AP-MULTI-SETTLE-" + suffix, "AP-MULTI-SETTLE-KEY-" + suffix, DATE) > 0);
        assertEquals(PaymentProposalStatus.EXECUTED,
                payables.paymentProposal(VIEWER, 1, proposalId).status());
        var payments = payables.searchPayments(VIEWER, 1, "AP-MULTI-SETTLE-", null, 0, 10);
        assertEquals(2, payments.total());
        assertTrue(payments.entries().stream().allMatch(payment ->
                payment.status() == PayablePaymentStatus.ALLOCATED));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, otherInvoice).openBalance());
    }

    /** Payment proposal execute allocates fully; sourceKey idempotent; cancel draft works. */
    @Test
    void paymentProposalExecuteIdempotentAndCancel() {
        long invoiceId = postedMatchedInvoice(new BigDecimal("5"), new BigDecimal("40.00"));
        long proposalId = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix,
                "AP-PROP-KEY-" + suffix, DATE, supplierId, List.of(invoiceId));
        assertEquals(proposalId, payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix,
                "AP-PROP-KEY-" + suffix, DATE, supplierId, List.of(invoiceId)));
        jdbc.update("UPDATE payables_payment_proposal SET payload_hash = NULL WHERE entity_id = 1 AND id = ?",
                proposalId);
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-" + suffix, "AP-PROP-KEY-" + suffix, DATE.plusDays(1),
                supplierId, List.of(invoiceId)));
        assertEquals(proposalId, payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix,
                "AP-PROP-KEY-" + suffix, DATE, supplierId, List.of(invoiceId)));
        assertEquals(64, jdbc.queryForObject("SELECT payload_hash FROM payables_payment_proposal "
                + "WHERE entity_id = 1 AND id = ?", String.class, proposalId).length());
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-" + suffix, "AP-PROP-KEY-" + suffix, DATE.plusDays(1),
                supplierId, List.of(invoiceId)));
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

    /** Proposals reject invalid sets and invoice states while supporting an optional supplier filter. */
    @Test
    void paymentProposalValidatesInvoiceSetAndEligibility() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, null));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, List.of()));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, java.util.Collections.nCopies(101, invoiceId)));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, List.of(invoiceId, invoiceId)));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, java.util.Arrays.asList((Long) null)));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, supplierId, List.of(Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                null, supplierId, List.of(invoiceId)));

        long otherSupplier = crm.createAccount(ADMIN, 1, "AP-PROP-OTHER-SUP-" + suffix,
                "Other proposal supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-PROP-OTHER-VENDOR-" + suffix);
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-INVALID-" + suffix, "AP-PROP-INVALID-KEY-" + suffix,
                DATE, otherSupplier, List.of(invoiceId)));
        long draftOrder = receivedOrder(new BigDecimal("2"), new BigDecimal("40.00"));
        long draftInvoice = payables.createSupplierInvoice(ADMIN, 1, "AP-PROP-DRAFT-" + suffix,
                "AP-PROP-DRAFT-KEY-" + suffix, supplierId, draftOrder, DATE,
                "AP-PROP-DRAFT-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-DRAFT-" + suffix, "AP-PROP-DRAFT-PROPOSAL-KEY-" + suffix,
                DATE, supplierId, List.of(draftInvoice)));

        long proposalId = payables.createPaymentProposal(ADMIN, 1, "AP-PROP-ANY-SUP-" + suffix,
                "AP-PROP-ANY-SUP-KEY-" + suffix, DATE, null, List.of(invoiceId));
        payables.cancelPaymentProposal(ADMIN, 1, proposalId);
        long disputeId = payables.openDispute(ADMIN, 1, invoiceId, "Invoice under review.");
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-DISPUTED-" + suffix, "AP-PROP-DISPUTED-KEY-" + suffix,
                DATE, null, List.of(invoiceId)));
        payables.resolveDispute(ADMIN, 1, disputeId, "Invoice confirmed.", false);
        long paymentId = payables.recordPayment(ADMIN, 1, "AP-PROP-SETTLE-" + suffix,
                "AP-PROP-SETTLE-KEY-" + suffix, supplierId, new BigDecimal("48.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("48.00"));
        assertThrows(IllegalArgumentException.class, () -> payables.createPaymentProposal(ADMIN, 1,
                "AP-PROP-SETTLED-" + suffix, "AP-PROP-SETTLED-KEY-" + suffix,
                DATE, null, List.of(invoiceId)));
    }

    /** Supplier statement includes invoice and payment activity with running balance. */
    @Test
    void supplierStatementLines() {
        long oldOrder = receivedOrder(new BigDecimal("2"), new BigDecimal("40.00"));
        long oldInvoice = payables.createSupplierInvoice(ADMIN, 1, "AP-STMT-OLD-" + suffix,
                "AP-STMT-OLD-KEY-" + suffix, supplierId, oldOrder, DATE.minusDays(10),
                "AP-STMT-OLD-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"),
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, oldInvoice);
        payables.postInvoice(ADMIN, 1, oldInvoice);
        long invoiceId = postedMatchedInvoice(new BigDecimal("1"), new BigDecimal("40.00"));
        long payId = payables.recordPayment(ADMIN, 1, "AP-STMT-PAY-" + suffix,
                "AP-STMT-PAY-KEY-" + suffix, supplierId, new BigDecimal("48.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, payId, invoiceId, new BigDecimal("48.00"));
        SupplierStatement statement = payables.supplierStatement(VIEWER, 1, supplierId,
                DATE.minusDays(1), DATE.plusDays(1));
        assertEquals(new BigDecimal("96.00"), statement.openingBalance());
        assertEquals(new BigDecimal("96.00"), statement.closingBalance());
        assertEquals(2, statement.lines().size());
        assertTrue(statement.lines().stream().anyMatch(line -> "INVOICE".equals(line.documentType())));
        assertTrue(statement.lines().stream().anyMatch(line -> "PAYMENT".equals(line.documentType())));
        assertEquals(new BigDecimal("96.00"), payables.supplierOpenBalance(VIEWER, 1, supplierId));

        long emptySupplier = crm.createAccount(ADMIN, 1, "AP-STMT-EMPTY-" + suffix,
                "No activity supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-STMT-EMPTY-VENDOR-" + suffix);
        SupplierStatement empty = payables.supplierStatement(VIEWER, 1, emptySupplier, DATE, DATE);
        assertEquals(new BigDecimal("0.00"), empty.openingBalance());
        assertEquals(new BigDecimal("0.00"), empty.closingBalance());
        assertTrue(empty.lines().isEmpty());
        assertEquals(new BigDecimal("0.00"), payables.supplierOpenBalance(VIEWER, 1, emptySupplier));
        assertThrows(IllegalArgumentException.class,
                () -> payables.supplierStatement(VIEWER, 1, supplierId, DATE, DATE.minusDays(1)));
    }

    /** Aging classifies invoices at every due-date boundary. */
    @Test
    void payableAgingBucketsUseExactDayBoundaries() {
        postedInvoiceDueOn("C", DATE);
        postedInvoiceDueOn("D1", DATE.minusDays(1));
        postedInvoiceDueOn("D30", DATE.minusDays(30));
        postedInvoiceDueOn("D31", DATE.minusDays(31));
        postedInvoiceDueOn("D60", DATE.minusDays(60));
        postedInvoiceDueOn("D61", DATE.minusDays(61));
        postedInvoiceDueOn("D90", DATE.minusDays(90));
        postedInvoiceDueOn("D91", DATE.minusDays(91));

        var aging = payables.aging(VIEWER, 1, DATE);
        assertEquals(1, aging.stream().filter(bucket -> bucket.code().name().equals("CURRENT"))
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(2, aging.stream().filter(bucket -> bucket.code().name().equals("DAYS_1_30"))
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(2, aging.stream().filter(bucket -> bucket.code().name().equals("DAYS_31_60"))
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(2, aging.stream().filter(bucket -> bucket.code().name().equals("DAYS_61_90"))
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(1, aging.stream().filter(bucket -> bucket.code().name().equals("DAYS_90_PLUS"))
                .findFirst().orElseThrow().invoiceCount());
    }

    /** Cancel draft works; posted invoices cannot be cancelled. */
    @Test
    void cancelDraftButNotPosted() {
        long orderId = receivedOrder(new BigDecimal("1"), new BigDecimal("40.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-CAN-" + suffix,
                "AP-CAN-KEY-" + suffix, supplierId, orderId, DATE, "SUP-CAN-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> payables.openDispute(ADMIN, 1, invoiceId, "Draft invoice dispute"));
        assertThrows(IllegalArgumentException.class, () -> payables.cancelDraft(ADMIN, 1, invoiceId, " "));
        payables.cancelDraft(ADMIN, 1, invoiceId, "Supplier withdrew.");
        assertEquals(PayableInvoiceStatus.CANCELLED, payables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class,
                () -> payables.cancelDraft(ADMIN, 1, invoiceId, "Already cancelled"));
        long postedId = payables.createSupplierInvoice(ADMIN, 1, "AP-CAN2-" + suffix,
                "AP-CAN2-KEY-" + suffix, supplierId, orderId, DATE, "SUP-CAN2-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, postedId);
        payables.postInvoice(ADMIN, 1, postedId);
        assertThrows(IllegalArgumentException.class,
                () -> payables.cancelDraft(ADMIN, 1, postedId, "Too late."));
        assertThrows(IllegalArgumentException.class,
                () -> payables.matchInvoice(ADMIN, 1, postedId));
    }

    private void assertSupplierInvoiceRejected(long orderId, String reference, String sourceKey,
                                               LocalDate invoiceDate, String supplierInvoiceNumber,
                                               List<PayableInvoiceLineRequest> lines) {
        assertThrows(IllegalArgumentException.class, () -> payables.createSupplierInvoice(ADMIN, 1,
                reference, sourceKey, supplierId, orderId, invoiceDate, supplierInvoiceNumber, lines));
    }

    private long postedInvoiceDueOn(String token, LocalDate dueDate) {
        BigDecimal quantity = BigDecimal.ONE;
        BigDecimal unitPrice = new BigDecimal("40.00");
        long orderId = receivedOrder(quantity, unitPrice);
        postPriorReceiptAccrual(new BigDecimal("40.00"), "AGING-" + token);
        LocalDate invoiceDate = dueDate.minusDays(30);
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-AGE-" + suffix + "-" + token,
                "AP-AGE-KEY-" + suffix + "-" + token, supplierId, orderId, invoiceDate,
                "AP-AGE-SUP-" + suffix + "-" + token,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long postedMatchedInvoice(BigDecimal quantity, BigDecimal unitPrice) {
        return postedMatchedInvoice(quantity, unitPrice, "BASE");
    }

    private long postedMatchedInvoice(BigDecimal quantity, BigDecimal unitPrice, String accrualToken) {
        long orderId = receivedOrder(quantity, unitPrice);
        BigDecimal net = quantity.multiply(unitPrice).setScale(2);
        postPriorReceiptAccrual(net, accrualToken);
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-POST-" + suffix + "-" + quantity,
                "AP-POST-KEY-" + suffix + "-" + quantity, supplierId, orderId, DATE,
                "SUP-POST-" + suffix + "-" + quantity,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long postedMatchedInvoiceForSupplier(long targetSupplierId, String token,
                                                BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AP-MIX-PO-" + suffix + "-" + token,
                targetSupplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice,
                        "Mixed supplier invoice " + token)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId,
                "AP-MIX-ACK-" + suffix + "-" + token, DATE);
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-MIX-REC-" + suffix + "-" + token,
                "AP-MIX-REC-KEY-" + suffix + "-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
        postPriorReceiptAccrual(quantity.multiply(unitPrice).setScale(2), "M" + RUN.incrementAndGet());
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-MIX-INV-" + suffix + "-" + token,
                "AP-MIX-INV-KEY-" + suffix + "-" + token, targetSupplierId, orderId, DATE,
                "AP-MIX-SUP-" + suffix + "-" + token,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long createProposal(String token, List<Long> invoiceIds) {
        return payables.createPaymentProposal(ADMIN, 1, "AP-PROP-" + suffix + "-" + token,
                "AP-PROP-KEY-" + suffix + "-" + token, DATE, null, invoiceIds);
    }

    private void insertProposalReversal(long entityId, long proposalId, long originalPaymentId) {
        jdbc.update("INSERT INTO payables_payment_proposal_reversal (entity_id, proposal_id, "
                        + "original_payment_id, reversal_journal_id, reversal_reference, reversal_date, "
                        + "reason, payload_hash, reversed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, proposalId, originalPaymentId, Long.MAX_VALUE, "PB-REV-" + proposalId,
                DATE, "Composite-link rejection", "0".repeat(64), ADMIN.id());
    }

    /** Accounting reversals retain the Payables source but do not change the AP subledger. */
    @Test
    void accountingReversalOfPayablesJournalPreservesSourceAndLeavesSubledgerUntouched() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        var invoice = payables.invoice(VIEWER, 1, invoiceId);
        var original = accounting.journal(VIEWER, 1, invoice.journalId());
        var accrual = accounting.requireMappedAccount(VIEWER, 1, AccountRole.RECEIPT_ACCRUAL);
        var inputVat = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT);
        var payable = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE);

        assertEquals("POSTED", invoice.status().name());
        assertEquals(new BigDecimal("48.00"), invoice.grossAmount());
        assertEquals(new BigDecimal("48.00"), invoice.openBalance());
        assertEquals("SUPPLIER-INVOICE", original.sourceType());
        assertEquals(invoice.reference(), original.sourceReference());
        assertEquals("POSTED", original.status().name());
        assertEquals(3, original.lines().size());
        assertEquals(accrual.id(), original.lines().getFirst().accountId());
        assertEquals(new BigDecimal("40.00"), original.lines().getFirst().debit());
        assertEquals(new BigDecimal("0.00"), original.lines().getFirst().credit());
        assertEquals(inputVat.id(), original.lines().get(1).accountId());
        assertEquals(new BigDecimal("8.00"), original.lines().get(1).debit());
        assertEquals(new BigDecimal("0.00"), original.lines().get(1).credit());
        assertEquals(payable.id(), original.lines().get(2).accountId());
        assertEquals(new BigDecimal("0.00"), original.lines().get(2).debit());
        assertEquals(new BigDecimal("48.00"), original.lines().get(2).credit());

        String otherEntityCode = "AP-REV-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other AP entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherEntityCode);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journal(ADMIN, otherEntityId, invoice.journalId()));
        assertThrows(IllegalArgumentException.class,
                () -> payables.invoice(ADMIN, otherEntityId, invoiceId));
        assertThrows(SecurityException.class, () -> payables.postInvoice(VIEWER, 1, invoiceId));
        assertThrows(SecurityException.class, () -> accounting.reverseJournal(VIEWER, 1,
                invoice.journalId(), "AP-REVERSAL-" + suffix, DATE.plusDays(1), "Correction"));

        int journalCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1",
                Integer.class);
        assertThrows(IllegalArgumentException.class, () -> payables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(journalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));

        String reversalReference = "AP-REVERSAL-" + suffix;
        String reason = "Supplier invoice correction";
        long reversalId = accounting.reverseJournal(ADMIN, 1, invoice.journalId(), reversalReference,
                DATE.plusDays(1), reason);
        assertEquals(reversalId, accounting.reverseJournal(ADMIN, 1, invoice.journalId(), reversalReference,
                DATE.plusDays(1), reason));
        assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, 1,
                invoice.journalId(), reversalReference + "-CHANGED", DATE.plusDays(1), reason));
        assertEquals(journalCount + 1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));

        var reversedOriginal = accounting.journal(VIEWER, 1, invoice.journalId());
        var reversal = accounting.journal(VIEWER, 1, reversalId);
        assertEquals("REVERSED", reversedOriginal.status().name());
        assertEquals(reversalId, reversedOriginal.reversedById());
        assertEquals(invoice.journalId(), reversal.reversalOfId());
        assertEquals("REVERSAL", reversal.sourceType());
        assertEquals("JOURNAL-" + invoice.journalId(), reversal.sourceReference());
        assertEquals("POSTED", reversal.status().name());
        assertEquals(original.lines().size(), reversal.lines().size());
        for (int index = 0; index < original.lines().size(); index++) {
            assertEquals(original.lines().get(index).accountId(), reversal.lines().get(index).accountId());
            assertEquals(original.lines().get(index).debit(), reversal.lines().get(index).credit());
            assertEquals(original.lines().get(index).credit(), reversal.lines().get(index).debit());
        }

        TrialBalanceRow payableBalance = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1)).stream()
                .filter(row -> row.accountId() == payable.id()).findFirst().orElseThrow();
        assertEquals(new BigDecimal("48.00"), payableBalance.debitTotal());
        assertEquals(new BigDecimal("48.00"), payableBalance.creditTotal());
        assertEquals("POSTED", payables.invoice(VIEWER, 1, invoiceId).status().name());
        assertEquals(new BigDecimal("48.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** Supplier credit notes reverse AP through the owning subledger and Accounting source contract. */
    @Test
    void supplierCreditNotePostsInverseJournalAndReducesOpenBalance() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        var invoice = payables.invoice(VIEWER, 1, invoiceId);
        var original = accounting.journal(VIEWER, 1, invoice.journalId());
        long creditId = payables.createCreditNote(ADMIN, 1, "AP-CREDIT-" + suffix,
                "AP-CREDIT-KEY-" + suffix, invoiceId, DATE.plusDays(1),
                List.of(new PayableCreditLineRequest(1, BigDecimal.ONE)));
        var draftCredit = payables.creditNote(VIEWER, 1, creditId);
        assertEquals("DRAFT", draftCredit.status().name());
        assertEquals(new BigDecimal("48.00"), draftCredit.grossAmount());
        assertThrows(SecurityException.class, () -> payables.postCreditNote(VIEWER, 1, creditId));

        int journalCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1",
                Integer.class);
        payables.postCreditNote(ADMIN, 1, creditId);
        assertThrows(IllegalArgumentException.class, () -> payables.postCreditNote(ADMIN, 1, creditId));
        assertEquals(journalCount + 1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));

        var credit = payables.creditNote(VIEWER, 1, creditId);
        var creditJournal = accounting.journal(VIEWER, 1, credit.journalId());
        var payable = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE);
        var accrual = accounting.requireMappedAccount(VIEWER, 1, AccountRole.RECEIPT_ACCRUAL);
        var inputVat = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT);
        assertEquals("POSTED", credit.status().name());
        assertEquals("SUPPLIER-INVOICE", original.sourceType());
        assertEquals(invoice.reference(), original.sourceReference());
        assertEquals("SUPPLIER-CREDIT", creditJournal.sourceType());
        assertEquals(credit.reference(), creditJournal.sourceReference());
        assertEquals(3, creditJournal.lines().size());
        assertEquals(payable.id(), creditJournal.lines().getFirst().accountId());
        assertEquals(new BigDecimal("48.00"), creditJournal.lines().getFirst().debit());
        assertEquals(new BigDecimal("0.00"), creditJournal.lines().getFirst().credit());
        assertEquals(accrual.id(), creditJournal.lines().get(1).accountId());
        assertEquals(new BigDecimal("0.00"), creditJournal.lines().get(1).debit());
        assertEquals(new BigDecimal("40.00"), creditJournal.lines().get(1).credit());
        assertEquals(inputVat.id(), creditJournal.lines().get(2).accountId());
        assertEquals(new BigDecimal("0.00"), creditJournal.lines().get(2).debit());
        assertEquals(new BigDecimal("8.00"), creditJournal.lines().get(2).credit());

        var correctedInvoice = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals("POSTED", correctedInvoice.status().name());
        assertEquals(new BigDecimal("0.00"), correctedInvoice.openBalance());
        TrialBalanceRow payableBalance = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1)).stream()
                .filter(row -> row.accountId() == payable.id()).findFirst().orElseThrow();
        assertEquals(new BigDecimal("48.00"), payableBalance.debitTotal());
        assertEquals(new BigDecimal("48.00"), payableBalance.creditTotal());
    }

    /** A return credit must reverse receipt-time accrual, not the amended PO price. */
    @Test
    void returnCreditReversesExactReceiptAllocationAndInvoiceVariance() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("10.00"));
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "AP-RETURN-RECEIPT-" + suffix,
                "AP-RETURN-RECEIPT-KEY-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        procurement.amendPurchaseOrderLine(ADMIN, 1, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Amend outstanding PO price after the receipt");
        var inventoryAccount = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY);
        var receiptAccrualAccount = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL);
        long receiptJournalId = accounting.postBalanced(ADMIN, 1, "AP-RETURN-ACC-" + suffix,
                "PROCUREMENT-RECEIPT", "RECEIPT:" + receiptId + ":LINE:1", DATE,
                "Supplier receipt inventory accrual",
                List.of(new JournalLineRequest(inventoryAccount.id(), new BigDecimal("40.00"), BigDecimal.ZERO,
                                null, "Procurement receipt line 1"),
                        new JournalLineRequest(receiptAccrualAccount.id(), BigDecimal.ZERO,
                                new BigDecimal("40.00"), null, "Procurement receipt line 1")));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-RETURN-INVOICE-" + suffix,
                "AP-RETURN-INVOICE-KEY-" + suffix, supplierId, orderId, DATE,
                "AP-RETURN-SUPPLIER-INVOICE-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"), new BigDecimal("12.00"),
                        taxCategory, receiptId, 1)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        long supplierReturnId = procurement.returnToSupplier(ADMIN, 1, receiptId, 1,
                "AP-RETURN-" + suffix, new BigDecimal("2"), DATE.plusDays(1), "Return two received units");

        String creditReference = "AP-RETURN-CREDIT-" + suffix;
        String creditSourceKey = "AP-RETURN-CREDIT-KEY-" + suffix;
        var returnCreditLines = List.of(new PayableReturnCreditLineRequest(supplierReturnId, 1,
                new BigDecimal("2")));
        long creditId = payables.createReturnCreditNote(ADMIN, 1, creditReference,
                creditSourceKey, invoiceId, DATE.plusDays(1), returnCreditLines);
        assertEquals(creditId, payables.createReturnCreditNote(ADMIN, 1, creditReference,
                creditSourceKey, invoiceId, DATE.plusDays(1), returnCreditLines));
        assertThrows(IllegalArgumentException.class, () -> payables.createReturnCreditNote(ADMIN, 1,
                creditReference, creditSourceKey, invoiceId, DATE.plusDays(1),
                List.of(new PayableReturnCreditLineRequest(supplierReturnId + 9999, 1, new BigDecimal("2")))));
        long genericCreditId = payables.createCreditNote(ADMIN, 1,
                "AP-RETURN-GENERIC-CREDIT-" + suffix, "AP-RETURN-GENERIC-CREDIT-KEY-" + suffix,
                invoiceId, DATE.plusDays(1), List.of(new PayableCreditLineRequest(1, BigDecimal.ONE)));
        assertEquals(PayableCreditStatus.DRAFT, payables.creditNote(VIEWER, 1, genericCreditId).status());
        payables.cancelCreditDraft(ADMIN, 1, genericCreditId, "Keep generic credit separate from return credit");
        payables.postCreditNote(ADMIN, 1, creditId);

        var credit = payables.creditNote(VIEWER, 1, creditId);
        var journal = accounting.journal(VIEWER, 1, credit.journalId());
        var accounts = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1));
        var accrual = accounting.requireMappedAccount(VIEWER, 1, AccountRole.RECEIPT_ACCRUAL);
        var expense = accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE);
        var inputVat = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT);
        var payable = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE);

        assertTrue(supplierReturnId > 0);
        assertEquals(new BigDecimal("24.00"), credit.netAmount());
        assertEquals(new BigDecimal("4.80"), credit.taxAmount());
        assertEquals(new BigDecimal("28.80"), credit.grossAmount());
        assertEquals(supplierReturnId, credit.lines().getFirst().supplierReturnId());
        assertEquals(receiptId, credit.lines().getFirst().procurementReceiptId());
        assertEquals(1, credit.lines().getFirst().receiptLineNumber());
        assertEquals(receiptJournalId, credit.lines().getFirst().receiptAccrualJournalId());
        assertEquals(new BigDecimal("2.000000"), credit.lines().getFirst().returnBaseQuantity());
        assertEquals(new BigDecimal("20.00"), credit.lines().getFirst().receiptSourceAccrualAmount());
        assertEquals(accrual.id(), journal.lines().get(1).accountId());
        assertEquals(new BigDecimal("20.00"), journal.lines().get(1).credit());
        assertEquals(inputVat.id(), journal.lines().get(2).accountId());
        assertEquals(new BigDecimal("4.80"), journal.lines().get(2).credit());
        assertEquals(expense.id(), journal.lines().get(3).accountId());
        assertEquals(new BigDecimal("4.00"), journal.lines().get(3).credit());
        assertEquals(payable.id(), journal.lines().getFirst().accountId());
        assertEquals(new BigDecimal("28.80"), journal.lines().getFirst().debit());
        assertEquals(new BigDecimal("28.80"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("4.00"), accounts.stream()
                .filter(row -> row.accountId() == expense.id()).findFirst().orElseThrow().creditTotal());
    }

    @Test
    void reservationAndReversalCompositeKeysRejectMismatchedMissingAndForeignSources() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        long unrelatedInvoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"),
                "X" + suffix);
        long proposalId = createProposal("COMPOSITE", List.of(invoiceId));
        var reservation = payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId,
                "AP-BATCH-COMPOSITE-" + suffix);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO payables_payment_proposal_reservation_invoice "
                        + "(entity_id, reservation_id, proposal_id, invoice_id, amount) VALUES (?, ?, ?, ?, ?)",
                1, reservation.id(), proposalId, unrelatedInvoiceId, new BigDecimal("1.00")));

        var payment = payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                "AP-BATCH-COMPOSITE-" + suffix, DATE);
        long unrelatedPaymentId = payables.recordPayment(ADMIN, 1, "AP-COMPOSITE-DECOY-" + suffix,
                "AP-COMPOSITE-DECOY-KEY-" + suffix, supplierId,
                new BigDecimal("1.00"), "EUR", DATE);
        assertThrows(DataIntegrityViolationException.class,
                () -> insertProposalReversal(1, proposalId, unrelatedPaymentId));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertProposalReversal(1, proposalId, Long.MAX_VALUE));

        String otherEntityCode = "AP-X-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Composite-link entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherEntityCode);
        assertThrows(DataIntegrityViolationException.class,
                () -> insertProposalReversal(otherEntityId, proposalId, payment.id()));
        assertEquals(PaymentProposalStatus.EXECUTED, payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertTrue(payables.paymentProposalReversal(VIEWER, 1, proposalId).isEmpty());
    }

    @Test
    void paymentProposalReservationBlocksDirectEffectsAndReleaseIsIdempotent() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        long proposalId = createProposal("RESERVE", List.of(invoiceId));
        long paymentId = payables.recordPayment(ADMIN, 1, "AP-RES-PAY-" + suffix,
                "AP-RES-PAY-KEY-" + suffix, supplierId, new BigDecimal("48.00"), "EUR", DATE);
        String reservationReference = "AP-BATCH-RES-" + suffix;

        var reservation = payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId,
                reservationReference);
        assertEquals(PaymentProposalReservationStatus.RESERVED, reservation.status());
        assertEquals(List.of(invoiceId), reservation.invoiceIds());
        assertEquals(reservation, payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId,
                reservationReference));
        assertEquals(reservation, payables.paymentProposalReservation(VIEWER, 1, proposalId).orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, proposalId, reservationReference + "-OTHER"));
        assertThrows(SecurityException.class, () -> payables.reservePaymentProposalForBatch(
                VIEWER, 1, proposalId, reservationReference));
        assertThrows(IllegalArgumentException.class,
                () -> payables.cancelPaymentProposal(ADMIN, 1, proposalId));
        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(
                ADMIN, 1, proposalId, "AP-DIRECT-" + suffix, "AP-DIRECT-KEY-" + suffix, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("48.00")));
        assertEquals(new BigDecimal("48.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());

        payables.releasePaymentProposalReservation(ADMIN, 1, proposalId, reservationReference,
                "Batch was cancelled");
        payables.releasePaymentProposalReservation(ADMIN, 1, proposalId, reservationReference,
                "Batch was cancelled");
        assertThrows(IllegalArgumentException.class, () -> payables.releasePaymentProposalReservation(
                ADMIN, 1, proposalId, reservationReference, "Changed release reason"));
        var released = payables.paymentProposalReservation(VIEWER, 1, proposalId).orElseThrow();
        assertEquals(PaymentProposalReservationStatus.RELEASED, released.status());
        assertEquals(List.of(invoiceId), released.invoiceIds());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) "
                + "FROM payables_payment_proposal_reservation_history WHERE entity_id = 1 "
                + "AND proposal_id = ? AND event_type = 'RELEASED'", Integer.class, proposalId));

        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("48.00"));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    @Test
    void reservedExecutionPostsOneBalancedPaymentAcrossInvoicesInStableOrder() {
        long firstInvoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        long secondInvoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"),
                "B" + suffix);
        long proposalId = createProposal("MULTI", List.of(secondInvoiceId, firstInvoiceId));
        String reservationReference = "AP-BATCH-MULTI-" + suffix;

        var reservation = payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId,
                reservationReference);
        assertEquals(List.of(firstInvoiceId, secondInvoiceId), reservation.invoiceIds());
        var payment = payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                reservationReference, DATE);

        assertEquals(new BigDecimal("144.00"), payment.amount());
        assertEquals(List.of(firstInvoiceId, secondInvoiceId), payment.allocations().stream()
                .map(allocation -> allocation.invoiceId()).toList());
        assertEquals(new BigDecimal("48.00"), payment.allocations().getFirst().amount());
        assertEquals(new BigDecimal("96.00"), payment.allocations().get(1).amount());
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, firstInvoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, secondInvoiceId).openBalance());
        var journal = accounting.journal(VIEWER, 1, payment.journalId());
        assertEquals("SUPPLIER-PAYMENT", journal.sourceType());
        assertEquals(new BigDecimal("144.00"), journal.lines().stream().map(line -> line.debit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("144.00"), journal.lines().stream().map(line -> line.credit())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(payment, payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                reservationReference, DATE));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment WHERE entity_id = 1 "
                + "AND source_key = ?", Integer.class, payment.sourceKey()));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_allocation "
                + "WHERE entity_id = 1 AND payment_id = ?", Integer.class, payment.id()));
    }

    @Test
    void reservedExecutionAndReversalAreIdempotentAndExposeEffectiveStatus() {
        long invoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"));
        long proposalId = createProposal("REVERSAL", List.of(invoiceId));
        String reservationReference = "AP-BATCH-REV-" + suffix;
        payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId, reservationReference);

        var payment = payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                reservationReference, DATE.plusDays(2));
        assertEquals("PB-PAY-" + proposalId, payment.reference());
        assertEquals(PayablePaymentStatus.ALLOCATED, payment.status());
        assertEquals(payment, payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                reservationReference, DATE.plusDays(2)));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment WHERE entity_id = 1 "
                + "AND source_key = ?", Integer.class, payment.sourceKey()));
        assertEquals(PaymentProposalReservationStatus.CONSUMED,
                payables.paymentProposalReservation(VIEWER, 1, proposalId).orElseThrow().status());
        assertThrows(IllegalArgumentException.class, () -> payables.executeReservedPaymentProposal(
                ADMIN, 1, proposalId, reservationReference, DATE.plusDays(3)));

        String reason = "Batch payment correction";
        var reversal = payables.reverseExecutedPaymentProposal(ADMIN, 1, proposalId, payment.id(),
                reservationReference, DATE.plusDays(4), reason);
        assertEquals(payment.id(), reversal.payablePaymentId());
        assertEquals(payment.journalId(), reversal.originalJournalId());
        assertEquals(1, reversal.allocationReversals().size());
        assertEquals(invoiceId, reversal.allocationReversals().getFirst().invoiceId());
        assertEquals(new BigDecimal("48.00"), reversal.allocationReversals().getFirst().amount());
        assertEquals(reversal, payables.reverseExecutedPaymentProposal(ADMIN, 1, proposalId,
                payment.id(), reservationReference, DATE.plusDays(4), reason));
        assertThrows(IllegalArgumentException.class, () -> payables.reverseExecutedPaymentProposal(
                ADMIN, 1, proposalId, payment.id(), reservationReference, DATE.plusDays(4),
                "Changed reversal reason"));
        assertThrows(IllegalArgumentException.class, () -> payables.reverseExecutedPaymentProposal(
                ADMIN, 1, proposalId, payment.id(), reservationReference + "-OTHER",
                DATE.plusDays(4), reason));
        assertThrows(IllegalArgumentException.class, () -> payables.reverseExecutedPaymentProposal(
                ADMIN, 1, proposalId, Long.MAX_VALUE, reservationReference, DATE.plusDays(4), reason));
        assertThrows(IllegalArgumentException.class,
                () -> payables.cancelPaymentProposal(ADMIN, 1, proposalId));
        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(
                ADMIN, 1, proposalId, "AP-POST-REVERSED-" + suffix,
                "AP-POST-REVERSED-KEY-" + suffix, DATE.plusDays(5)));
        assertThrows(IllegalArgumentException.class, () -> payables.executeReservedPaymentProposal(
                ADMIN, 1, proposalId, reservationReference, DATE.plusDays(5)));
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, proposalId, reservationReference));
        assertThrows(IllegalArgumentException.class, () -> payables.allocatePayment(
                ADMIN, 1, payment.id(), invoiceId, new BigDecimal("1.00")));

        var effectiveProposal = payables.paymentProposal(VIEWER, 1, proposalId);
        assertEquals(PaymentProposalStatus.REVERSED, effectiveProposal.status());
        assertEquals(payment.id(), effectiveProposal.paymentId());
        assertEquals(reversal, payables.paymentProposalReversal(VIEWER, 1, proposalId).orElseThrow());
        var reversedSearch = payables.searchPaymentProposals(VIEWER, 1,
                "AP-PROP-" + suffix + "-REVERSAL", PaymentProposalStatus.REVERSED, 0, 10);
        assertEquals(1, reversedSearch.total());
        assertEquals(PaymentProposalStatus.REVERSED, reversedSearch.entries().getFirst().status());
        assertEquals(0, payables.searchPaymentProposals(VIEWER, 1, "AP-PROP-" + suffix + "-REVERSAL",
                PaymentProposalStatus.EXECUTED, 0, 10).total());
        assertEquals("EXECUTED", jdbc.queryForObject("SELECT status FROM payables_payment_proposal "
                + "WHERE entity_id = 1 AND id = ?", String.class, proposalId));
        assertEquals(payment.id(), jdbc.queryForObject("SELECT payment_id FROM payables_payment_proposal "
                + "WHERE entity_id = 1 AND id = ?", Long.class, proposalId));
        assertEquals(PayablePaymentStatus.ALLOCATED, payables.payment(VIEWER, 1, payment.id()).status());
        assertEquals(new BigDecimal("48.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals("REVERSED", accounting.journal(VIEWER, 1, payment.journalId()).status().name());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_allocation_reversal "
                + "WHERE entity_id = 1 AND reversal_id = ?", Integer.class, reversal.id()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1 AND id = ?", Integer.class, reversal.reversalJournalId()));

        long replacementProposalId = createProposal("REOPENED", List.of(invoiceId));
        assertEquals(PaymentProposalStatus.DRAFT,
                payables.paymentProposal(VIEWER, 1, replacementProposalId).status());
    }

    @Test
    void reservationRevalidatesSourceBalancesDisputesCurrencyAndSupplier() {
        long disputedInvoiceId = postedMatchedInvoice(BigDecimal.ONE, new BigDecimal("40.00"),
                "D" + suffix);
        long disputedProposalId = createProposal("DISPUTED", List.of(disputedInvoiceId));
        long disputeId = payables.openDispute(ADMIN, 1, disputedInvoiceId, "Verify supplier charge");
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, disputedProposalId, "AP-BATCH-DISPUTED-" + suffix));
        assertTrue(payables.paymentProposalReservation(VIEWER, 1, disputedProposalId).isEmpty());

        long staleInvoiceId = postedMatchedInvoice(new BigDecimal("2"), new BigDecimal("40.00"),
                "S" + suffix);
        long staleProposalId = createProposal("STALE", List.of(staleInvoiceId));
        long partialPaymentId = payables.recordPayment(ADMIN, 1, "AP-STALE-PAY-" + suffix,
                "AP-STALE-PAY-KEY-" + suffix, supplierId, new BigDecimal("1.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, partialPaymentId, staleInvoiceId, new BigDecimal("1.00"));
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, staleProposalId, "AP-BATCH-STALE-" + suffix));
        assertTrue(payables.paymentProposalReservation(VIEWER, 1, staleProposalId).isEmpty());

        long foreignCurrencyInvoiceId = postedMatchedInvoice(new BigDecimal("3"), new BigDecimal("40.00"),
                "G" + suffix);
        long foreignCurrencyProposalId = createProposal("FOREIGN-CURRENCY", List.of(foreignCurrencyInvoiceId));
        jdbc.update("UPDATE payables_invoice SET currency = 'GBP' WHERE entity_id = 1 AND id = ?",
                foreignCurrencyInvoiceId);
        jdbc.update("UPDATE payables_payment_proposal SET currency = 'GBP' WHERE entity_id = 1 AND id = ?",
                foreignCurrencyProposalId);
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, foreignCurrencyProposalId, "AP-BATCH-GBP-" + suffix));
        assertTrue(payables.paymentProposalReservation(VIEWER, 1, foreignCurrencyProposalId).isEmpty());

        long otherSupplierId = crm.createAccount(ADMIN, 1, "AP-MIX-SUP-" + suffix,
                "AP mixed supplier " + suffix, AccountType.ORGANIZATION, null, null,
                "AP-MIX-VENDOR-" + suffix);
        long firstInvoiceId = postedMatchedInvoice(new BigDecimal("4"), new BigDecimal("40.00"),
                "M" + suffix);
        long secondInvoiceId = postedMatchedInvoiceForSupplier(otherSupplierId, "MIXED-" + suffix,
                new BigDecimal("5"), new BigDecimal("40.00"));
        long mixedProposalId = createProposal("MIXED-SUPPLIERS", List.of(firstInvoiceId, secondInvoiceId));
        assertThrows(IllegalArgumentException.class, () -> payables.reservePaymentProposalForBatch(
                ADMIN, 1, mixedProposalId, "AP-BATCH-MIXED-" + suffix));
        assertTrue(payables.paymentProposalReservation(VIEWER, 1, mixedProposalId).isEmpty());

        payables.resolveDispute(ADMIN, 1, disputeId, "Verified", false);
    }

    private long receivedOrder(BigDecimal quantity, BigDecimal unitPrice) {
        return receivedOrderWithReceipt(quantity, unitPrice).orderId();
    }

    private long partiallyReceivedOrder(BigDecimal ordered, BigDecimal received, BigDecimal unitPrice,
                                        String token) {
        long orderId = acknowledgedOrder(ordered, unitPrice);
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-PART-REC-" + suffix + "-" + token,
                "AP-PART-REC-KEY-" + suffix + "-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, received, "EA", null, null)));
        return orderId;
    }

    private ReceivedOrder receivedOrderWithReceipt(BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = acknowledgedOrder(quantity, unitPrice);
        String token = suffix + "-" + quantity.toPlainString() + "-" + RUN.incrementAndGet();
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId,
                "AP-RCV-" + token,
                "AP-RCV-REF-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
        return new ReceivedOrder(orderId, receiptId);
    }

    private long recordReceipt(long orderId, BigDecimal quantity, String token) {
        String unique = suffix + "-" + token + "-" + RUN.incrementAndGet();
        return procurement.recordReceipt(ADMIN, 1, orderId, "AP-R-" + unique,
                "AP-R-REF-" + unique, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
    }

    private long createSmallReceiptInvoice(long orderId, long receiptId, String token) {
        String unique = token + "-" + suffix;
        return payables.createSupplierInvoice(ADMIN, 1, "AP-" + unique, "AP-KEY-" + unique,
                supplierId, orderId, DATE, "SUP-" + unique,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("0.3333"),
                        taxCategory, receiptId, 1)));
    }

    private RepricedReceipts repricedReceipts() {
        long orderId = acknowledgedOrder(new BigDecimal("10"), new BigDecimal("10.00"));
        long firstReceiptId = recordReceipt(orderId, new BigDecimal("4"), "REPRICE-FIRST");
        procurement.amendPurchaseOrderLine(ADMIN, 1, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Reprice the remaining purchase-order quantity");
        long secondReceiptId = recordReceipt(orderId, new BigDecimal("6"), "REPRICE-SECOND");
        return new RepricedReceipts(orderId, firstReceiptId, secondReceiptId);
    }

    private record ReceivedOrder(long orderId, long receiptId) {}

    private record RepricedReceipts(long orderId, long firstReceiptId, long secondReceiptId) {}

    private long acknowledgedOrder(BigDecimal quantity, BigDecimal unitPrice) {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1,
                "AP-PO-" + suffix + "-" + quantity.toPlainString() + "-" + RUN.incrementAndGet(),
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice,
                        "AP line " + suffix)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + suffix, DATE);
        return orderId;
    }

    private void postPriorReceiptAccrual(BigDecimal amount) {
        postPriorReceiptAccrual(amount, "BASE");
    }

    private void postPriorReceiptAccrual(BigDecimal amount, String token) {
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        String reference = "AP-ACC-" + suffix + "-" + token;
        accounting.postBalanced(ADMIN, 1, reference, "RECEIPT-ACCRUAL", reference,
                DATE, "Educational prior receipt accrual for AP test",
                List.of(new JournalLineRequest(inventory, amount, BigDecimal.ZERO.setScale(2), null,
                                "Inventory receipt"),
                        new JournalLineRequest(accrual, BigDecimal.ZERO.setScale(2), amount, null,
                                "Receipt accrual")));
    }
}
