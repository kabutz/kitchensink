// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.api.BankTransfer;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies realized FX gain/loss postings, replay, entity isolation and rollback recovery. */
@SpringBootTest(classes = TreasuryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_fx_settlement;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration"
})
class TreasuryFxSettlementTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private TreasuryService treasury;
    @Autowired private AccountingService accounting;
    @MockitoSpyBean private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long eurBankId;
    private long usdBankId;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        eurBankId = treasury.createBankAccount(ADMIN, 1, "FX-EUR-" + suffix,
                "FX settlement EUR " + suffix, "EUR", "SIM-FX-EUR-" + suffix);
        usdBankId = treasury.createBankAccount(ADMIN, 1, "FX-USD-" + suffix,
                "FX settlement USD " + suffix, "USD", "SIM-FX-USD-" + suffix);
        setBookBalance(1, eurBankId, new BigDecimal("500.00"));
        setBookBalance(1, usdBankId, new BigDecimal("0.00"));
    }

    @Test
    void oneCentFxLossAndGainPersistBalancedLinesAndRetryExactlyOnce() {
        int transferCount = count("treasury_transfer", 1);
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        String lossReference = "FX-LOSS-" + suffix;
        String lossKey = "FX-LOSS-KEY-" + suffix;
        long lossId = createTransfer(ADMIN, 1, lossReference, lossKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00");
        assertEquals(lossId, createTransfer(ADMIN, 1, lossReference, lossKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00"));
        assertThrows(IllegalArgumentException.class, () -> createTransfer(ADMIN, 1, lossReference, lossKey,
                eurBankId, usdBankId, "100.00", "110.00", "100.01", "100.02"));

        BankTransfer loss = treasury.transfer(VIEWER, 1, lossId);
        assertEquals("0.01", loss.fxDifference().toPlainString());
        assertEquals(lossReference, loss.reference());
        assertEquals(lossKey, loss.sourceKey());
        assertEquals(DATE, loss.transferDate());
        assertEquals("100.01", loss.functionalFrom().toPlainString());
        assertEquals("100.00", loss.functionalTo().toPlainString());
        assertEquals(1, countBySourceKey("treasury_transfer", 1, lossKey));
        assertFxJournal(accounting.journal(VIEWER, 1, loss.fxJournalId()), lossKey,
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE).id(),
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id(), "0.01");

        String gainReference = "FX-GAIN-" + suffix;
        String gainKey = "FX-GAIN-KEY-" + suffix;
        long gainId = createTransfer(ADMIN, 1, gainReference, gainKey, eurBankId, usdBankId,
                "50.00", "55.00", "50.00", "50.01");
        assertEquals(gainId, createTransfer(ADMIN, 1, gainReference, gainKey, eurBankId, usdBankId,
                "50.00", "55.00", "50.00", "50.01"));
        assertThrows(IllegalArgumentException.class, () -> createTransfer(ADMIN, 1, gainReference, gainKey,
                eurBankId, usdBankId, "50.00", "55.00", "50.02", "50.01"));

        BankTransfer gain = treasury.transfer(VIEWER, 1, gainId);
        assertEquals("-0.01", gain.fxDifference().toPlainString());
        assertEquals(DATE, gain.transferDate());
        assertEquals("50.00", gain.functionalFrom().toPlainString());
        assertEquals("50.01", gain.functionalTo().toPlainString());
        assertEquals(1, countBySourceKey("treasury_transfer", 1, gainKey));
        assertFxJournal(accounting.journal(VIEWER, 1, gain.fxJournalId()), gainKey,
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id(),
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.REVENUE).id(), "0.01");

        assertEquals(transferCount + 2, count("treasury_transfer", 1));
        assertEquals(journalCount + 2, count("accounting_journal", 1));
        assertEquals(journalLineCount + 4, count("accounting_journal_line", 1));
        assertEquals(new BigDecimal("350.00"), treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(new BigDecimal("165.00"), treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());
    }

    @Test
    void zeroFxDifferencePersistsTransferWithoutJournal() {
        int transferCount = count("treasury_transfer", 1);
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        String reference = "FX-ZERO-" + suffix;
        String sourceKey = "FX-ZERO-KEY-" + suffix;

        long transferId = createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                "25.00", "27.50", "25.00", "25.00");
        assertEquals(transferId, createTransfer(ADMIN, 1, reference, sourceKey,
                eurBankId, usdBankId, "25.00", "27.50", "25.00", "25.00"));

        BankTransfer transfer = treasury.transfer(VIEWER, 1, transferId);
        assertEquals("0.00", transfer.fxDifference().toPlainString());
        assertNull(transfer.fxJournalId());
        assertEquals(1, countBySourceKey("treasury_transfer", 1, sourceKey));
        assertEquals(transferCount + 1, count("treasury_transfer", 1));
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(new BigDecimal("475.00"), treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(new BigDecimal("27.50"), treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());
    }

    @Test
    void lateAuditFailureRollsBackFxPostingAndAllowsExactlyOnceRetry() {
        String reference = "FX-RECOVER-" + suffix;
        String sourceKey = "FX-RECOVER-KEY-" + suffix;
        String auditDescription = "Treasury transfer " + reference + " created fxDiff=0.01";
        int transferCount = count("treasury_transfer", 1);
        int journalCount = count("accounting_journal", 1);
        int journalLineCount = count("accounting_journal_line", 1);
        int auditCountBeforeFailure = auditCount();
        BigDecimal eurBefore = treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance();
        BigDecimal usdBefore = treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance();
        failNextAudit(auditDescription);

        assertThrows(DataIntegrityViolationException.class,
                () -> createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                        "100.00", "110.00", "100.01", "100.00"));

        assertEquals(transferCount, count("treasury_transfer", 1));
        assertEquals(journalCount, count("accounting_journal", 1));
        assertEquals(journalLineCount, count("accounting_journal_line", 1));
        assertEquals(auditCountBeforeFailure, auditCount());
        assertEquals(eurBefore, treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(usdBefore, treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());

        long transferId = createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00");
        int auditCountAfterCommit = auditCount();
        assertEquals(transferId, createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00"));
        assertEquals(transferCount + 1, count("treasury_transfer", 1));
        assertEquals(journalCount + 1, count("accounting_journal", 1));
        assertEquals(journalLineCount + 2, count("accounting_journal_line", 1));
        assertNotEquals(auditCountBeforeFailure, auditCountAfterCommit);
        assertEquals(auditCountAfterCommit, auditCount());
        BankTransfer saved = treasury.transfer(VIEWER, 1, transferId);
        assertEquals("0.01", saved.fxDifference().toPlainString());
        assertFxJournal(accounting.journal(VIEWER, 1, saved.fxJournalId()), sourceKey,
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE).id(),
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id(), "0.01");
        assertEquals(new BigDecimal("400.00"), treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(new BigDecimal("110.00"), treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());
    }

    @Test
    void sourceKeysAreEntityScopedAndViewerCannotCreateTransfers() {
        String reference = "FX-ENTITY-" + suffix;
        String sourceKey = "FX-ENTITY-KEY-" + suffix;
        int transferCount = count("treasury_transfer", 1);
        BigDecimal eurBefore = treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance();
        BigDecimal usdBefore = treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance();
        assertThrows(SecurityException.class, () -> createTransfer(VIEWER, 1, reference, sourceKey,
                eurBankId, usdBankId, "100.00", "110.00", "100.01", "100.00"));
        assertEquals(transferCount, count("treasury_transfer", 1));
        assertEquals(eurBefore, treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(usdBefore, treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());

        long firstTransferId = createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00");
        EntityLedger other = createEntityLedger();
        long otherEurBankId = treasury.createBankAccount(ADMIN, other.entityId(), "FX-OTHER-EUR-" + suffix,
                "FX other entity EUR " + suffix, "EUR", "SIM-FX-OTHER-EUR-" + suffix);
        long otherUsdBankId = treasury.createBankAccount(ADMIN, other.entityId(), "FX-OTHER-USD-" + suffix,
                "FX other entity USD " + suffix, "USD", "SIM-FX-OTHER-USD-" + suffix);
        setBookBalance(other.entityId(), otherEurBankId, new BigDecimal("500.00"));
        setBookBalance(other.entityId(), otherUsdBankId, new BigDecimal("0.00"));
        long secondTransferId = createTransfer(ADMIN, other.entityId(), reference, sourceKey,
                otherEurBankId, otherUsdBankId, "50.00", "55.00", "50.00", "50.02");

        assertNotEquals(firstTransferId, secondTransferId);
        assertEquals(firstTransferId, createTransfer(ADMIN, 1, reference, sourceKey, eurBankId, usdBankId,
                "100.00", "110.00", "100.01", "100.00"));
        assertEquals(secondTransferId, createTransfer(ADMIN, other.entityId(), reference, sourceKey,
                otherEurBankId, otherUsdBankId, "50.00", "55.00", "50.00", "50.02"));
        assertEquals(1, countBySourceKey("treasury_transfer", 1, sourceKey));
        assertEquals(1, countBySourceKey("treasury_transfer", other.entityId(), sourceKey));
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(ADMIN, 1, secondTransferId));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.transfer(ADMIN, other.entityId(), firstTransferId));

        BankTransfer first = treasury.transfer(VIEWER, 1, firstTransferId);
        BankTransfer second = treasury.transfer(VIEWER, other.entityId(), secondTransferId);
        assertEquals(1, first.entityId());
        assertEquals(other.entityId(), second.entityId());
        assertFxJournal(accounting.journal(VIEWER, 1, first.fxJournalId()), sourceKey,
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE).id(),
                accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id(), "0.01");
        assertFxJournal(accounting.journal(VIEWER, other.entityId(), second.fxJournalId()), sourceKey,
                other.cashAccountId(), other.revenueAccountId(), "0.02");
        assertEquals(new BigDecimal("400.00"), treasury.bankAccount(VIEWER, 1, eurBankId).bookBalance());
        assertEquals(new BigDecimal("110.00"), treasury.bankAccount(VIEWER, 1, usdBankId).bookBalance());
        assertEquals(new BigDecimal("450.00"),
                treasury.bankAccount(VIEWER, other.entityId(), otherEurBankId).bookBalance());
        assertEquals(new BigDecimal("55.00"),
                treasury.bankAccount(VIEWER, other.entityId(), otherUsdBankId).bookBalance());
    }

    private EntityLedger createEntityLedger() {
        String code = "FXE-" + suffix;
        platform.createLegalEntity(ADMIN, code, "FX settlement entity " + suffix, "EUR");
        long entityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class, code);
        platform.createFiscalPeriod(ADMIN, entityId, "FY30", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        long cash = accounting.createAccount(ADMIN, entityId, "1000", "Cash",
                AccountType.ASSET, null);
        long expense = accounting.createAccount(ADMIN, entityId, "6000", "FX loss",
                AccountType.EXPENSE, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "4000", "FX gain",
                AccountType.REVENUE, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.EXPENSE, expense);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        return new EntityLedger(entityId, cash, expense, revenue);
    }

    private long createTransfer(Actor actor, long entityId, String reference, String sourceKey,
                                long fromBankAccountId, long toBankAccountId, String fromAmount,
                                String toAmount, String functionalFrom, String functionalTo) {
        return treasury.createTransfer(actor, entityId, reference, sourceKey, fromBankAccountId,
                toBankAccountId, new BigDecimal(fromAmount), new BigDecimal(toAmount),
                new BigDecimal(functionalFrom), new BigDecimal(functionalTo), DATE);
    }

    private void assertFxJournal(JournalEntry journal, String sourceKey, long debitAccountId,
                                 long creditAccountId, String amount) {
        BigDecimal value = new BigDecimal(amount);
        assertEquals("FX-TRANSFER", journal.sourceType());
        assertEquals(sourceKey, journal.sourceReference());
        assertEquals(DATE, journal.journalDate());
        assertEquals(2, journal.lines().size());
        assertLine(journal.lines().get(0), debitAccountId, value, new BigDecimal("0.00"));
        assertLine(journal.lines().get(1), creditAccountId, new BigDecimal("0.00"), value);
        assertEquals(value, journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(value, journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private void assertLine(JournalLine line, long accountId, BigDecimal debit, BigDecimal credit) {
        assertEquals(accountId, line.accountId());
        assertEquals(debit, line.debit());
        assertEquals(credit, line.credit());
    }

    private void setBookBalance(long entityId, long bankAccountId, BigDecimal balance) {
        jdbc.update("UPDATE treasury_bank_account SET book_balance = ? WHERE entity_id = ? AND id = ?",
                balance, entityId, bankAccountId);
    }

    private int count(String table, long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private int countBySourceKey(String table, long entityId, String sourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE entity_id = ? AND source_key = ?", Integer.class, entityId, sourceKey);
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

    private record EntityLedger(long entityId, long cashAccountId, long expenseAccountId,
                                long revenueAccountId) {}
}
