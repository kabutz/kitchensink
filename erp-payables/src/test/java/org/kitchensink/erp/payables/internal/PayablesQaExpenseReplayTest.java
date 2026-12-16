// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Independently verifies Payables expense replay and its accounting boundary. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_qa_expense_replay;DB_CLOSE_DELAY=-1",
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
class PayablesQaExpenseReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PayablesService payables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long supplierId;
    private String taxCategory;

    /** Creates the supplier, open fiscal period and exclusive 20% VAT fixture. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = crm.createAccount(ADMIN, 1, "AP-EXP-REPLAY-SUP-" + suffix,
                "Expense replay supplier " + suffix, AccountType.ORGANIZATION,
                null, null, "AP-EXP-REPLAY-VENDOR-" + suffix);
        taxCategory = "AP-EXP-REPLAY-VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Expense replay VAT " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    /** Identical retries return one invoice and one exact expense posting; changed payloads reject. */
    @Test
    void expenseReplayPreservesInvoiceAndAccountingAmounts() {
        String reference = "AP-EXP-REPLAY-" + suffix;
        String sourceKey = reference + "-KEY";
        String supplierNumber = reference + "-SUP";
        BigDecimal netAmount = new BigDecimal("100.00");
        long invoiceId = createExpense(ADMIN, 1, reference, sourceKey, supplierNumber, netAmount);

        assertEquals(invoiceId, createExpense(ADMIN, 1, reference, sourceKey, supplierNumber, netAmount));
        PayableInvoice draft = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(reference, draft.reference());
        assertEquals(sourceKey, draft.sourceKey());
        assertEquals(PayableInvoiceKind.EXPENSE, draft.invoiceKind());
        assertEquals(PayableInvoiceStatus.DRAFT, draft.status());
        assertEquals(PayableMatchStatus.MATCHED, draft.matchStatus());
        assertEquals(new BigDecimal("100.00"), draft.netAmount());
        assertEquals(new BigDecimal("20.00"), draft.taxAmount());
        assertEquals(new BigDecimal("120.00"), draft.grossAmount());
        assertEquals(new BigDecimal("0.00"), draft.openBalance());
        assertNull(draft.journalId());
        assertEquals(1, draft.lines().size());
        assertEquals(new BigDecimal("100.00"), draft.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("20.00"), draft.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("120.00"), draft.lines().getFirst().grossAmount());

        assertThrows(IllegalArgumentException.class,
                () -> createExpense(ADMIN, 1, reference + "-CHANGED", sourceKey, supplierNumber, netAmount));
        assertThrows(IllegalArgumentException.class,
                () -> createExpense(ADMIN, 1, reference, sourceKey, supplierNumber,
                        new BigDecimal("101.00")));
        assertEquals(draft, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(1, payables.searchInvoices(VIEWER, 1, reference, null, 0, 10).total());

        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Approve expense replay test");
        payables.postInvoice(ADMIN, 1, invoiceId);
        PayableInvoice posted = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, posted.status());
        assertEquals(new BigDecimal("120.00"), posted.openBalance());
        assertNotNull(posted.journalId());
        assertPostedExpenseAmounts(posted);

        var balanceAfterPosting = accounting.trialBalance(VIEWER, 1, DATE);
        assertEquals(invoiceId, createExpense(ADMIN, 1, reference, sourceKey, supplierNumber, netAmount));
        assertThrows(IllegalArgumentException.class, () -> payables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(balanceAfterPosting, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(1, payables.searchInvoices(VIEWER, 1, reference, null, 0, 10).total());
    }

    /** Expense creation requires write access and invoice IDs cannot cross legal-entity boundaries. */
    @Test
    void expenseCreationEnforcesPermissionAndEntityIsolation() {
        String deniedReference = "AP-EXP-DENIED-" + suffix;
        assertThrows(SecurityException.class, () -> createExpense(VIEWER, 1, deniedReference,
                deniedReference + "-KEY", deniedReference + "-SUP", new BigDecimal("100.00")));
        assertEquals(0, payables.searchInvoices(VIEWER, 1, deniedReference, null, 0, 10).total());

        String reference = "AP-EXP-ENTITY-" + suffix;
        long invoiceId = createExpense(ADMIN, 1, reference, reference + "-KEY", reference + "-SUP",
                new BigDecimal("100.00"));
        String otherEntityCode = "AP-EXP-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Expense replay entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> payables.invoice(ADMIN, otherEntityId, invoiceId));

        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class, () -> payables.invoice(VIEWER, otherEntityId, invoiceId));
        assertEquals(1, payables.searchInvoices(VIEWER, 1, reference, null, 0, 10).total());
    }

    /** A failure after GL insertion rolls back the journal and leaves the approved invoice retryable. */
    @Test
    void expensePostingRollsBackLedgerWhenPayablesUpdateFails() {
        String reference = "AP-EXP-ROLLBACK-" + suffix;
        String sourceKey = reference + "-KEY";
        String supplierNumber = reference + "-SUP";
        BigDecimal netAmount = new BigDecimal("100.00");
        long invoiceId = createExpense(ADMIN, 1, reference, sourceKey, supplierNumber, netAmount);
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Approve rollback test");
        PayableInvoice approved = payables.invoice(VIEWER, 1, invoiceId);
        var balanceBeforePosting = accounting.trialBalance(VIEWER, 1, DATE);
        String constraint = "QA_REJECT_POSTED_" + suffix;

        jdbc.execute("ALTER TABLE payables_invoice ADD CONSTRAINT " + constraint
                + " CHECK (id <> " + invoiceId + " OR status <> 'POSTED')");
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> payables.postInvoice(ADMIN, 1, invoiceId));
        } finally {
            jdbc.execute("ALTER TABLE payables_invoice DROP CONSTRAINT " + constraint);
        }

        assertEquals(approved, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(balanceBeforePosting, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(invoiceId, createExpense(ADMIN, 1, reference, sourceKey, supplierNumber, netAmount));

        payables.postInvoice(ADMIN, 1, invoiceId);
        PayableInvoice posted = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, posted.status());
        assertEquals(new BigDecimal("120.00"), posted.openBalance());
        assertPostedExpenseAmounts(posted);
    }

    private long createExpense(Actor actor, long entityId, String reference, String sourceKey,
                               String supplierNumber, BigDecimal netAmount) {
        return payables.createExpenseInvoice(actor, entityId, reference, sourceKey, supplierId, DATE,
                supplierNumber, "EUR", "Office supplies", List.of(
                        new ExpenseLineRequest("Stationery pack", netAmount, taxCategory)));
    }

    private void assertPostedExpenseAmounts(PayableInvoice invoice) {
        var journal = accounting.journal(VIEWER, 1, invoice.journalId());
        assertEquals("SUPPLIER-EXPENSE", journal.sourceType());
        assertEquals(invoice.reference(), journal.sourceReference());
        assertEquals("POSTED", journal.status().name());
        assertEquals(3, journal.lines().size());

        long expenseAccountId = accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE).id();
        long vatAccountId = accounting.requireMappedAccount(VIEWER, 1, AccountRole.INPUT_VAT).id();
        long payableAccountId = accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE).id();
        var expenseLine = journal.lines().stream().filter(line -> line.accountId() == expenseAccountId)
                .findFirst().orElseThrow();
        var vatLine = journal.lines().stream().filter(line -> line.accountId() == vatAccountId)
                .findFirst().orElseThrow();
        var payableLine = journal.lines().stream().filter(line -> line.accountId() == payableAccountId)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("100.00"), expenseLine.debit());
        assertEquals(new BigDecimal("0.00"), expenseLine.credit());
        assertEquals(new BigDecimal("20.00"), vatLine.debit());
        assertEquals(new BigDecimal("0.00"), vatLine.credit());
        assertEquals(new BigDecimal("0.00"), payableLine.debit());
        assertEquals(new BigDecimal("120.00"), payableLine.credit());
    }
}