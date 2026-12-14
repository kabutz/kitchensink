// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesBillingLine;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies committed invoice, credit and payment replay, failure recovery and transaction boundaries. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_replay_boundary;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
class ReceivablesReplayBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @MockitoSpyBean private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private PricingService pricing;
    @Autowired private SalesService sales;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private String taxCategory;
    private long accountId;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1)
                .stream()
                .noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = createCustomer(1, "AR-RPL-CUSTOMER-" + suffix);
        taxCategory = createTaxCategory(1, "AR-RPL-VAT-" + suffix);
    }

    @Test
    void invoiceCreationRollbackReplayEntityScopeAndPermissions() {
        String reference = "AR-RPL-INV-" + suffix;
        String sourceKey = "AR-RPL-INV-KEY-" + suffix;
        int invoiceCount = count("receivables_invoice", 1);
        int lineCount = count("receivables_invoice_line", 1);
        int historyCount = count("receivables_invoice_history", 1);
        int auditCount = auditCount();
        String constraint = "reject_inv_draft_" + suffix;
        failNextAudit("Receivables invoice draft: " + reference);
        assertThrows(DataIntegrityViolationException.class,
                () -> createManualInvoice(1, accountId, taxCategory, reference, sourceKey));

        assertEquals(invoiceCount, count("receivables_invoice", 1));
        assertEquals(lineCount, count("receivables_invoice_line", 1));
        assertEquals(historyCount, count("receivables_invoice_history", 1));
        assertEquals(auditCount, auditCount());

        long invoiceId = createManualInvoice(1, accountId, taxCategory, reference, sourceKey);
        assertEquals(invoiceId, createManualInvoice(1, accountId, taxCategory, reference, sourceKey));
        var persisted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(reference, persisted.reference());
        assertEquals(ReceivableInvoiceStatus.DRAFT, persisted.status());
        assertEquals(new BigDecimal("300.00"), persisted.netAmount());
        assertEquals(new BigDecimal("60.00"), persisted.taxAmount());
        assertEquals(new BigDecimal("360.00"), persisted.grossAmount());
        assertEquals(1, persisted.lines().size());
        assertEquals(new BigDecimal("3.000000"), persisted.lines()
                .getFirst()
                .quantity());
        assertThrows(IllegalArgumentException.class,
                () -> createManualInvoice(1, accountId, taxCategory, reference + "-CHANGED", sourceKey));
        assertThrows(SecurityException.class,
                () -> receivables.createManualInvoice(VIEWER, 1, reference + "-VIEWER",
                        sourceKey + "-VIEWER", accountId, "EUR", DATE, "NL",
                        invoiceLines(taxCategory)));

        String entityCode = "AR-RPL-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Replay boundary " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);
        long otherAccountId = createCustomer(otherEntityId, "AR-RPL-OTHER-CUSTOMER-" + suffix);
        String otherTaxCategory = createTaxCategory(otherEntityId, "AR-RPL-OTHER-VAT-" + suffix);
        long otherInvoiceId = createManualInvoice(otherEntityId, otherAccountId, otherTaxCategory,
                reference + "-OTHER", sourceKey);
        assertNotEquals(invoiceId, otherInvoiceId);
        assertEquals(otherEntityId, receivables.invoice(VIEWER, otherEntityId, otherInvoiceId)
                .entityId());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.invoice(VIEWER, otherEntityId, invoiceId));
    }

    @Test
    void invoicePostingRollsBackLedgerAndDocumentThenRecovers() {
        String reference = "AR-RPL-POST-" + suffix;
        long invoiceId = createManualInvoice(1, accountId, taxCategory, reference,
                "AR-RPL-POST-KEY-" + suffix);
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        int historyCount = receivables.invoiceHistory(VIEWER, 1, invoiceId)
                .size();
        int auditCount = auditCount();
        failNextAudit("Receivables invoice posted: " + reference);
        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.postInvoice(ADMIN, 1, invoiceId));

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertNull(draft.journalId());
        assertNull(draft.dueDate());
        assertEquals(new BigDecimal("0.00"), draft.openBalance());
        assertEquals(historyCount, receivables.invoiceHistory(VIEWER, 1, invoiceId)
                .size());
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(auditCount, auditCount());

        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertEquals(DATE.plusDays(30), posted.dueDate());
        assertEquals(new BigDecimal("360.00"), posted.openBalance());
        assertJournalBalanced(posted.journalId(), new BigDecimal("360.00"));
    }

    @Test
    void paymentPostingRollsBackLedgerAndReceiptThenRecoversExactlyOnce() {
        String reference = "AR-RPL-PAYMENT-" + suffix;
        String sourceKey = "AR-RPL-PAYMENT-KEY-" + suffix;
        BigDecimal amount = new BigDecimal("100.00");
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        int paymentCount = count("receivables_payment", 1);
        int paymentHistoryCount = count("receivables_payment_history", 1);
        int auditCountBeforeFailure = auditCount();
        failNextAudit("Receivables payment recorded: " + reference);

        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.recordPayment(ADMIN, 1, reference, sourceKey, accountId,
                        amount, "EUR", DATE));

        assertEquals(paymentCount, count("receivables_payment", 1));
        assertEquals(paymentHistoryCount, count("receivables_payment_history", 1));
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(auditCountBeforeFailure, auditCount());

        long paymentId = receivables.recordPayment(ADMIN, 1, reference, sourceKey,
                accountId, amount, "EUR", DATE);
        assertEquals(paymentId, receivables.recordPayment(ADMIN, 1, reference, sourceKey,
                accountId, amount, "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                reference + "-CHANGED", sourceKey, accountId, amount, "EUR", DATE));

        var payment = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(ReceivablePaymentStatus.UNALLOCATED, payment.status());
        assertEquals(amount, payment.amount());
        assertEquals(amount, payment.remainingAmount());
        assertNotNull(payment.journalId());
        assertEquals(paymentCount + 1, count("receivables_payment", 1));
        assertEquals(paymentHistoryCount + 1, count("receivables_payment_history", 1));
        assertEquals(journalCount + 1, count("accounting_journal", 1));
        assertEquals(journalLineCount + 2, count("accounting_journal_line", 1));
        assertEquals(auditCountBeforeFailure + 3, auditCount());
        assertEquals(1, receivables.paymentHistory(VIEWER, 1, paymentId).size());

        var journal = accounting.journal(VIEWER, 1, payment.journalId());
        assertEquals("CUSTOMER-PAYMENT", journal.sourceType());
        assertEquals(reference, journal.sourceReference());
        assertEquals(2, journal.lines().size());
        var cash = accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH);
        var ar = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_RECEIVABLE);
        assertEquals(cash.id(), journal.lines().get(0).accountId());
        assertEquals(amount, journal.lines().get(0).debit());
        assertEquals(new BigDecimal("0.00"), journal.lines().get(0).credit());
        assertEquals(ar.id(), journal.lines().get(1).accountId());
        assertEquals(new BigDecimal("0.00"), journal.lines().get(1).debit());
        assertEquals(amount, journal.lines().get(1).credit());
    }

    @Test
    void salesInvoicePostingRollsBackSalesBillingAndRetriesExactlyOnce() {
        BigDecimal quantity = new BigDecimal("2");
        long orderId = createShippedSalesOrder(quantity);
        String reference = "AR-RPL-SALES-INV-" + suffix;
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, reference,
                "AR-RPL-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, quantity, null)));
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        int invoiceHistoryCount = receivables.invoiceHistory(VIEWER, 1, invoiceId).size();
        int salesHistoryCount = sales.history(VIEWER, 1, orderId).size();
        int auditCount = auditCount();
        assertEquals(new BigDecimal("0.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(new BigDecimal("2.000000"), billingLine(orderId).billableQuantity());

        failNextAudit("Receivables invoice posted: " + reference);
        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.postInvoice(ADMIN, 1, invoiceId));

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertNull(draft.journalId());
        assertEquals(invoiceHistoryCount, receivables.invoiceHistory(VIEWER, 1, invoiceId).size());
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(new BigDecimal("0.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(salesHistoryCount, sales.history(VIEWER, 1, orderId).size());
        assertEquals(new BigDecimal("2.000000"), billingLine(orderId).billableQuantity());
        assertEquals(auditCount, auditCount());

        receivables.postInvoice(ADMIN, 1, invoiceId);

        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertJournalBalanced(posted.journalId(), posted.grossAmount());
        assertEquals(invoiceHistoryCount + 1,
                receivables.invoiceHistory(VIEWER, 1, invoiceId).size());
        assertEquals(new BigDecimal("2.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(salesHistoryCount + 1, sales.history(VIEWER, 1, orderId).size());
        assertEquals(0, sales.billingCandidates(VIEWER, 1, "", 0, 100).entries().stream()
                .filter(line -> line.orderId() == orderId).count());
        int postedAuditCount = auditCount();

        int postedSalesHistoryCount = sales.history(VIEWER, 1, orderId).size();
        sales.recordInvoicedQuantity(ADMIN, 1, "INV-" + invoiceId + "-1", orderId, 1, quantity);
        assertEquals(new BigDecimal("2.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(postedSalesHistoryCount, sales.history(VIEWER, 1, orderId).size());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(new BigDecimal("2.000000"),
                sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(postedSalesHistoryCount, sales.history(VIEWER, 1, orderId).size());
        assertEquals(postedAuditCount, auditCount());
    }

    @Test
    void creditCreationAndPostingRollbackReplayAndRecover() {
        long invoiceId = createManualInvoice(1, accountId, taxCategory,
                "AR-RPL-CREDIT-INV-" + suffix, "AR-RPL-CREDIT-INV-KEY-" + suffix);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        String firstReference = "AR-RPL-CREDIT-" + suffix;
        String firstKey = "AR-RPL-CREDIT-KEY-" + suffix;
        long firstCreditId = createCredit(invoiceId, firstReference, firstKey);
        assertEquals(firstCreditId, createCredit(invoiceId, firstReference, firstKey));
        assertThrows(IllegalArgumentException.class,
                () -> createCredit(invoiceId, firstReference + "-CHANGED", firstKey));
        var firstCredit = receivables.creditNote(VIEWER, 1, firstCreditId);
        assertEquals(new BigDecimal("100.00"), firstCredit.netAmount());
        assertEquals(new BigDecimal("20.00"), firstCredit.taxAmount());
        assertEquals(new BigDecimal("120.00"), firstCredit.grossAmount());

        String recoveryReference = "AR-RPL-CREDIT-RECOVERY-" + suffix;
        String recoveryKey = "AR-RPL-CREDIT-RECOVERY-KEY-" + suffix;
        int creditCount = count("receivables_credit_note", 1);
        int lineCount = count("receivables_credit_line", 1);
        int historyCount = count("receivables_credit_history", 1);
        int auditCount = auditCount();
        failNextAudit("Receivables credit note draft: " + recoveryReference);
        assertThrows(DataIntegrityViolationException.class,
                () -> createCredit(invoiceId, recoveryReference, recoveryKey));
        assertEquals(creditCount, count("receivables_credit_note", 1));
        assertEquals(lineCount, count("receivables_credit_line", 1));
        assertEquals(historyCount, count("receivables_credit_history", 1));
        assertEquals(auditCount, auditCount());

        long creditId = createCredit(invoiceId, recoveryReference, recoveryKey);
        assertEquals(creditId, createCredit(invoiceId, recoveryReference, recoveryKey));
        var persistedCredit = receivables.creditNote(VIEWER, 1, creditId);
        assertEquals(recoveryReference, persistedCredit.reference());
        assertEquals(new BigDecimal("120.00"), persistedCredit.grossAmount());
        assertEquals(ReceivableCreditStatus.DRAFT, persistedCredit.status());
        assertThrows(SecurityException.class, () -> receivables.createCreditNote(VIEWER, 1,
                recoveryReference + "-VIEWER", recoveryKey + "-VIEWER", invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE))));

        var invoiceBeforeFailure = receivables.invoice(VIEWER, 1, invoiceId);
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        int invoiceHistoryCount = receivables.invoiceHistory(VIEWER, 1, invoiceId)
                .size();
        int creditHistoryCount = receivables.creditHistory(VIEWER, 1, creditId)
                .size();
        int auditBeforePost = auditCount();
        failNextAudit("Receivables credit note posted: " + recoveryReference);
        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.postCreditNote(ADMIN, 1, creditId));

        assertEquals(ReceivableCreditStatus.DRAFT,
                receivables.creditNote(VIEWER, 1, creditId).status());
        var invoiceAfterFailure = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(invoiceBeforeFailure.openBalance(), invoiceAfterFailure.openBalance());
        assertEquals(invoiceBeforeFailure.lines().getFirst().creditedQuantity(),
                invoiceAfterFailure.lines().getFirst().creditedQuantity());
        assertEquals(invoiceHistoryCount, receivables.invoiceHistory(VIEWER, 1, invoiceId)
                .size());
        assertEquals(creditHistoryCount, receivables.creditHistory(VIEWER, 1, creditId)
                .size());
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(auditBeforePost, auditCount());

        receivables.postCreditNote(ADMIN, 1, creditId);
        var postedCredit = receivables.creditNote(VIEWER, 1, creditId);
        assertEquals(ReceivableCreditStatus.POSTED, postedCredit.status());
        assertJournalBalanced(postedCredit.journalId(), new BigDecimal("120.00"));
        var updatedInvoice = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(new BigDecimal("240.00"), updatedInvoice.openBalance());
        assertEquals(new BigDecimal("1.000000"),
                updatedInvoice.lines().getFirst().creditedQuantity());
    }

    private long createCustomer(long entityId, String reference) {
        long id = crm.createAccount(ADMIN, entityId, reference, reference,
                AccountType.ORGANIZATION, null, reference + "-ID", null);
        crm.setCreditStatus(ADMIN, entityId, id, CreditStatus.APPROVED);
        return id;
    }

    private String createTaxCategory(long entityId, String code) {
        pricing.createTaxCategory(ADMIN, entityId, code, "Replay test VAT");
        pricing.createTaxRule(ADMIN, entityId, code, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        return code;
    }

    private long createManualInvoice(long entityId, long customerId, String category,
                                     String reference, String sourceKey) {
        return receivables.createManualInvoice(ADMIN, entityId, reference, sourceKey, customerId,
                "EUR", DATE, "NL", invoiceLines(category));
    }

    private List<ManualInvoiceLineRequest> invoiceLines(String category) {
        return List.of(new ManualInvoiceLineRequest(null, "Replay test valve",
                new BigDecimal("3"), new BigDecimal("100.00"), category));
    }

    private long createCredit(long invoiceId, String reference, String sourceKey) {
        return receivables.createCreditNote(ADMIN, 1, reference, sourceKey, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
    }

    private long createShippedSalesOrder(BigDecimal quantity) {
        String token = "AR-RPL-SHIPPED-" + suffix;
        String family = token + "-FAMILY";
        String category = token + "-CATEGORY";
        catalog.createFamily(ADMIN, 1, family, family);
        catalog.createCategory(ADMIN, 1, category, category, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, token + "-SKU", token + " product",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);

        long priceBookId = pricing.createPriceBook(ADMIN, 1, token + "-BOOK", token + " book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("100.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "NL", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, taxCategory);

        long warehouseId = inventory.createWarehouse(ADMIN, 1, token + "-WH",
                token + " warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, token + "-RCV", binId, DATE,
                "Replay boundary stock", List.of(new StockItemRequest(skuId,
                        quantity.add(BigDecimal.ONE), "EA", new BigDecimal("20.00"),
                        null, null, List.of(), "Replay boundary stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);

        long orderId = sales.createOrder(ADMIN, 1, token + "-ORDER", accountId, priceBookId,
                DATE, "NL", List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, token + "-RESERVATION",
                quantity, DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservationId, token + "-FULFILLMENT");
        return orderId;
    }

    private SalesBillingLine billingLine(long orderId) {
        return sales.billingCandidates(VIEWER, 1, "", 0, 100).entries().stream()
                .filter(line -> line.orderId() == orderId)
                .findFirst()
                .orElseThrow();
    }

    private void assertJournalBalanced(Long journalId, BigDecimal expectedTotal) {
        assertNotNull(journalId, "Posted document must have a journal.");
        BigDecimal debits = jdbc.queryForObject(
                "SELECT SUM(debit) FROM accounting_journal_line WHERE entity_id = 1 AND journal_id = ?",
                BigDecimal.class, journalId);
        BigDecimal credits = jdbc.queryForObject(
                "SELECT SUM(credit) FROM accounting_journal_line WHERE entity_id = 1 AND journal_id = ?",
                BigDecimal.class, journalId);
        assertEquals(0, expectedTotal.compareTo(debits));
        assertEquals(0, expectedTotal.compareTo(credits));
    }

    private int count(String table, long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private int auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    private void failNextAudit(String description) {
        doThrow(new DataIntegrityViolationException("Injected late audit failure"))
                .doCallRealMethod()
                .when(platform)
                .recordAuditEvent(ADMIN, description);
    }
}
