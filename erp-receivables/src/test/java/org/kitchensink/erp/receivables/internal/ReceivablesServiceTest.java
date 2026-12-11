// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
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
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.DunningLevel;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Exercises AR invoice, credit, payment, aging and posting rules against H2/Flyway. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_service;DB_CLOSE_DELAY=-1",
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
@Transactional
@Rollback
class ReceivablesServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long accountId;
    private long skuId;
    private long priceBookId;

    /** Creates customer, 20% VAT price book item at 70, fiscal period and stock helpers. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = crm.createAccount(ADMIN, 1, "AR-CUST-" + suffix, "AR Customer " + suffix,
                AccountType.ORGANIZATION, null, "AR-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        String family = "AR-FAM-" + suffix;
        String category = "AR-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "AR family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "AR category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AR-SKU-" + suffix, "AR pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, 1, "VAT20-" + suffix, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, "VAT20-" + suffix, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "AR-BOOK-" + suffix, "AR book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("70.00"), "VAT20-" + suffix);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    /** Reference AR slice: 3 @ 70 + 20% VAT = 252, post, pay 100+152, AR clears. */
    @Test
    void referenceArSliceInvoicePaymentAndTrialBalance() {
        long orderId = shipOrder(new BigDecimal("3"));
        var lines = List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-INV-" + suffix,
                "AR-INV-KEY-" + suffix, orderId, DATE, lines);
        assertEquals(invoiceId, receivables.createSalesInvoice(ADMIN, 1, "AR-INV-" + suffix,
                "AR-INV-KEY-" + suffix, orderId, DATE, lines));
        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertEquals(new BigDecimal("210.00"), draft.netAmount());
        assertEquals(new BigDecimal("42.00"), draft.taxAmount());
        assertEquals(new BigDecimal("252.00"), draft.grossAmount());
        assertEquals(new BigDecimal("0.00"), draft.openBalance());
        assertEquals("1100", accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_RECEIVABLE).code());
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertEquals(new BigDecimal("252.00"), posted.openBalance());
        assertEquals(DATE.plusDays(30), posted.dueDate());
        assertEquals(new BigDecimal("3.000000"), sales.order(VIEWER, 1, orderId).lines().getFirst()
                .invoicedQuantity());
        long pay1 = receivables.recordPayment(ADMIN, 1, "AR-PAY-1-" + suffix, "AR-PAY-KEY-1-" + suffix,
                accountId, new BigDecimal("100.00"), "EUR", DATE);
        assertEquals(pay1, receivables.recordPayment(ADMIN, 1, "AR-PAY-1-" + suffix,
                "AR-PAY-KEY-1-" + suffix, accountId, new BigDecimal("100.00"), "EUR", DATE));
        receivables.allocatePayment(ADMIN, 1, pay1, invoiceId, new BigDecimal("100.00"));
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        long pay2 = receivables.recordPayment(ADMIN, 1, "AR-PAY-2-" + suffix, "AR-PAY-KEY-2-" + suffix,
                accountId, new BigDecimal("152.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, pay2, invoiceId, new BigDecimal("152.00"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), receivables.customerOpenBalance(VIEWER, 1, accountId));
        assertEquals(ReceivablePaymentStatus.ALLOCATED, receivables.payment(VIEWER, 1, pay2).status());
        TrialBalanceRow ar = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), ar.debitBalance());
        assertEquals(new BigDecimal("0.00"), ar.creditBalance());
    }

    /** Partial invoice is allowed; over-billing billable quantity is rejected. */
    @Test
    void partialInvoiceAndOverBillRejection() {
        long orderId = shipOrder(new BigDecimal("5"));
        long first = receivables.createSalesInvoice(ADMIN, 1, "AR-PART-" + suffix,
                "AR-PART-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, first);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-OVER-" + suffix, "AR-OVER-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("4"), null))));
        long second = receivables.createSalesInvoice(ADMIN, 1, "AR-REST-" + suffix,
                "AR-REST-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        assertEquals(new BigDecimal("252.00"), receivables.invoice(VIEWER, 1, second).grossAmount());
    }

    /** Conflicting payload for the same source key is rejected. */
    @Test
    void duplicateSourceKeyConflict() {
        long orderId = shipOrder(new BigDecimal("3"));
        receivables.createSalesInvoice(ADMIN, 1, "AR-DUP-" + suffix, "AR-DUP-KEY-" + suffix,
                orderId, DATE, List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-DUP-OTHER-" + suffix, "AR-DUP-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("1"), null))));
    }

    /** Credit note cannot exceed invoice; posting reduces open balance. */
    @Test
    void creditNoteCannotExceedInvoiceAndReducesOpenBalance() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-CR-INV-" + suffix,
                "AR-CR-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CR-BAD-" + suffix, "AR-CR-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("4")))));
        long creditId = receivables.createCreditNote(ADMIN, 1, "AR-CR-" + suffix,
                "AR-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("1"))));
        assertEquals(creditId, receivables.createCreditNote(ADMIN, 1, "AR-CR-" + suffix,
                "AR-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("1")))));
        assertEquals(new BigDecimal("84.00"), receivables.creditNote(VIEWER, 1, creditId).grossAmount());
        receivables.postCreditNote(ADMIN, 1, creditId);
        assertEquals(ReceivableCreditStatus.POSTED, receivables.creditNote(VIEWER, 1, creditId).status());
        assertEquals(new BigDecimal("168.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("1.000000"), receivables.invoice(VIEWER, 1, invoiceId).lines()
                .getFirst().creditedQuantity());
    }

    /** Entity isolation and VIEWER write denial. */
    @Test
    void entityIsolationAndViewerCannotWrite() {
        long orderId = shipOrder(new BigDecimal("1"));
        assertThrows(SecurityException.class, () -> receivables.createSalesInvoice(VIEWER, 1,
                "AR-VIEW-" + suffix, "AR-VIEW-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null))));
        assertThrows(SecurityException.class, () -> receivables.configurePaymentTerms(VIEWER, 1, 15));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ISO-" + suffix,
                "AR-ISO-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertThrows(SecurityException.class, () -> receivables.writeOffInvoice(VIEWER, 1, invoiceId,
                "AR-WO-V-" + suffix, "AR-WO-V-KEY-" + suffix, new BigDecimal("1.00"), DATE, "nope"));
        assertThrows(SecurityException.class, () -> receivables.createDebitNote(VIEWER, 1,
                "AR-DN-V-" + suffix, "AR-DN-V-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE))));
        assertThrows(SecurityException.class, () -> receivables.runDunningSimulation(VIEWER, 1, DATE,
                "AR-DUN-V-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> receivables.invoice(VIEWER, 99999, invoiceId));
        assertEquals(30, receivables.paymentTermsDays(VIEWER, 1));
        var statement = receivables.customerStatement(VIEWER, 1, accountId, DATE.minusDays(1), DATE);
        assertEquals(accountId, statement.accountId());
    }

    /** Partial then full write-off posts EXPENSE/AR and is idempotent on source key. */
    @Test
    void writeOffPartialThenRemainderAndIdempotent() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-WO-INV-" + suffix,
                "AR-WO-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long first = receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-1-" + suffix,
                "AR-WO-KEY-1-" + suffix, new BigDecimal("100.00"), DATE, "Partial bad debt");
        assertEquals(first, receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-1-" + suffix,
                "AR-WO-KEY-1-" + suffix, new BigDecimal("100.00"), DATE, "Partial bad debt"));
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
        receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-2-" + suffix,
                "AR-WO-KEY-2-" + suffix, new BigDecimal("152.00"), DATE, "Remainder");
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
        TrialBalanceRow expense = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow();
        assertTrue(expense.debitBalance().compareTo(new BigDecimal("252.00")) >= 0);
        assertTrue(receivables.invoiceHistory(VIEWER, 1, invoiceId).stream()
                .anyMatch(event -> event.note().contains("Write-off")));
    }

    /** Debit note increases open balance and posts a balanced CUSTOMER-DEBIT journal. */
    @Test
    void debitNoteIncreasesOpenBalanceAndPostsJournal() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-DN-INV-" + suffix,
                "AR-DN-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long debitId = receivables.createDebitNote(ADMIN, 1, "AR-DN-" + suffix,
                "AR-DN-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        assertEquals(debitId, receivables.createDebitNote(ADMIN, 1, "AR-DN-" + suffix,
                "AR-DN-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE))));
        assertEquals(new BigDecimal("84.00"), receivables.debitNote(VIEWER, 1, debitId).grossAmount());
        receivables.postDebitNote(ADMIN, 1, debitId);
        assertEquals(ReceivableDebitStatus.POSTED, receivables.debitNote(VIEWER, 1, debitId).status());
        assertEquals(new BigDecimal("336.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        TrialBalanceRow ar = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("336.00"), ar.debitBalance());
    }

    /** Dunning simulation assigns L1/L2/L3 from days overdue thresholds. */
    @Test
    void dunningSimulationAssignsLevels() {
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        long orderL1 = shipOrder(new BigDecimal("1"));
        long invL1 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L1-" + suffix,
                "AR-DUN-L1-KEY-" + suffix, orderL1, DATE.minusDays(5),
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invL1);
        long orderL2 = shipOrder(new BigDecimal("2"));
        long invL2 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L2-" + suffix,
                "AR-DUN-L2-KEY-" + suffix, orderL2, DATE.minusDays(35),
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, invL2);
        long orderL3 = shipOrder(new BigDecimal("3"));
        long invL3 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L3-" + suffix,
                "AR-DUN-L3-KEY-" + suffix, orderL3, DATE.minusDays(70),
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invL3);
        var notices = receivables.simulateDunning(VIEWER, 1, DATE);
        assertEquals(DunningLevel.L1, notices.stream().filter(n -> n.invoiceId() == invL1).findFirst()
                .orElseThrow().level());
        assertEquals(DunningLevel.L2, notices.stream().filter(n -> n.invoiceId() == invL2).findFirst()
                .orElseThrow().level());
        assertEquals(DunningLevel.L3, notices.stream().filter(n -> n.invoiceId() == invL3).findFirst()
                .orElseThrow().level());
        long runId = receivables.runDunningSimulation(ADMIN, 1, DATE, "AR-DUN-RUN-" + suffix);
        assertEquals(runId, receivables.runDunningSimulation(ADMIN, 1, DATE, "AR-DUN-RUN-" + suffix));
        assertTrue(receivables.dunningRun(VIEWER, 1, runId).noticeCount() >= 3);
        long draftId = receivables.createSalesInvoice(ADMIN, 1, "AR-PREV-" + suffix,
                "AR-PREV-KEY-" + suffix, shipOrder(new BigDecimal("4")), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        var preview = receivables.previewInvoicePosting(VIEWER, 1, draftId);
        assertTrue(preview.stream().anyMatch(line -> line.role().equals("ACCOUNTS_RECEIVABLE")));
    }

    /** Draft cancel works; posted invoices cannot be cancelled. */
    @Test
    void cancelDraftButNotPosted() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-CAN-" + suffix,
                "AR-CAN-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.cancelDraft(ADMIN, 1, invoiceId, "Customer withdrew.");
        assertEquals(ReceivableInvoiceStatus.CANCELLED, receivables.invoice(VIEWER, 1, invoiceId).status());
        long postedId = receivables.createSalesInvoice(ADMIN, 1, "AR-CAN2-" + suffix,
                "AR-CAN2-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, postedId);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDraft(ADMIN, 1, postedId, "Too late."));
    }

    /** Aging buckets classify overdue open balances. */
    @Test
    void agingBucketsWithOverdueInvoice() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-AGE-" + suffix,
                "AR-AGE-KEY-" + suffix, orderId, DATE.minusDays(45),
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var buckets = receivables.aging(VIEWER, 1, DATE);
        var overdue = buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.DAYS_31_60)
                .findFirst().orElseThrow();
        assertTrue(overdue.amount().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(overdue.invoiceCount() >= 1);
        assertTrue(receivables.collectionsQueue(VIEWER, 1, "AR-AGE-" + suffix, 0, 10).total() >= 1);
    }

    /** Pro forma cannot post until converted; GL posts after convert. */
    @Test
    void proFormaRejectsPostUntilConvertedThenPosts() {
        var lines = List.of(new ManualInvoiceLineRequest(null, "Pro forma consulting", BigDecimal.ONE,
                new BigDecimal("100.00"), "VAT20-" + suffix));
        long invoiceId = receivables.createProFormaInvoice(ADMIN, 1, "AR-PF-" + suffix,
                "AR-PF-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines);
        assertEquals(invoiceId, receivables.createProFormaInvoice(ADMIN, 1, "AR-PF-" + suffix,
                "AR-PF-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines));
        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertTrue(draft.proForma());
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertTrue(rejected.getMessage().toLowerCase().contains("pro forma"));
        assertTrue(receivables.invoice(VIEWER, 1, invoiceId).proForma());
        receivables.convertProForma(ADMIN, 1, invoiceId);
        assertFalse(receivables.invoice(VIEWER, 1, invoiceId).proForma());
        assertTrue(receivables.invoiceHistory(VIEWER, 1, invoiceId).stream()
                .anyMatch(event -> event.note().toLowerCase().contains("pro forma converted")));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertTrue(posted.journalId() != null && posted.journalId() > 0);
        assertEquals(new BigDecimal("120.00"), posted.openBalance());
    }

    /** Posting failure (missing role mapping) rolls back invoice status. */
    @Test
    void postingFailureRollsBackInvoiceStatus() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-RB-" + suffix,
                "AR-RB-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        accounting.clearAccountMapping(ADMIN, 1, AccountRole.OUTPUT_VAT);
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(ReceivableInvoiceStatus.DRAFT, receivables.invoice(VIEWER, 1, invoiceId).status());
        assertEquals(new BigDecimal("0.000000"), sales.order(VIEWER, 1, orderId).lines().getFirst()
                .invoicedQuantity());
    }

    private long shipOrder(BigDecimal quantity) {
        String token = suffix + "-" + quantity.toPlainString() + "-" + RUN.incrementAndGet();
        long bin = stockBin(token);
        receive(bin, quantity.add(new BigDecimal("1")).toPlainString(), token);
        long orderId = sales.createOrder(ADMIN, 1, "AR-SO-" + token,
                accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservation = sales.reserveLine(ADMIN, 1, orderId, 1, "AR-RSV-" + token,
                quantity, DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservation, "AR-FUL-" + token);
        return orderId;
    }

    private long stockBin(String token) {
        long warehouse = inventory.createWarehouse(ADMIN, 1, "AR-WH-" + token,
                "AR warehouse " + token, null);
        return inventory.createBin(ADMIN, 1, warehouse, "MAIN", "Main bin");
    }

    private void receive(long binId, String quantity, String token) {
        long receipt = inventory.createReceipt(ADMIN, 1, "AR-RCV-" + token, binId, DATE,
                "AR test stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal("20.00"), null, null, List.of(), "AR test stock")));
        inventory.postReceipt(ADMIN, 1, receipt);
    }
}
