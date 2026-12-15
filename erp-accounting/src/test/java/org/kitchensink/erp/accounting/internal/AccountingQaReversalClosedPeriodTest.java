// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks that a closed-period reversal leaves the posted ledger unchanged. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_closed_period_reversal;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaReversalClosedPeriodTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** A reversal dated in a closed period must not create a partial journal or link. */
    @Test
    void rejectedClosedPeriodReversalLeavesOriginalPostedAndUnchanged() {
        platform.createFiscalPeriod(ADMIN, 1, "QA-FY30", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals("QA-FY30")).findFirst().orElseThrow().id();
        long cashId = account("1000");
        long revenueId = account("4000");
        long originalId = accounting.postBalanced(ADMIN, 1, "QA-ORIGINAL", "MANUAL",
                "QA-ORIGINAL-SOURCE", DATE, "Original posting",
                List.of(new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));

        assertTrue(accounting.closePeriod(ADMIN, 1, periodId, "QA close").closed());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reverseJournal(ADMIN, 1, originalId, "QA-REVERSAL",
                        DATE.plusDays(1), "Closed period correction"));

        var original = accounting.journal(VIEWER, 1, originalId);
        assertEquals(JournalStatus.POSTED, original.status());
        assertNull(original.reversedById());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                        + "WHERE entity_id = 1 AND source_type = 'REVERSAL' AND source_reference = ?",
                Integer.class, "JOURNAL-" + originalId));
        var cash = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1)).stream()
                .filter(row -> row.accountId() == cashId).findFirst().orElseThrow();
        assertEquals(new BigDecimal("25.00"), cash.debitTotal());
        assertEquals(new BigDecimal("0.00"), cash.creditTotal());
    }

    /** A platform fiscal close rejects new effects but permits a linked reversal in a later open period. */
    @Test
    void platformClosedPeriodRejectsPostingAndAllowsLaterPeriodReversal() {
        LocalDate originalDate = LocalDate.of(2040, 6, 15);
        long closedPeriodId = createPeriod("QA-FY40", LocalDate.of(2040, 1, 1), LocalDate.of(2040, 12, 31));
        long cashId = createAccount("QA40-CASH", AccountType.ASSET);
        long revenueId = createAccount("QA40-REV", AccountType.REVENUE);
        List<JournalLineRequest> lines = List.of(
                new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO, null, "Cash debit"),
                new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"), null, "Revenue credit"));
        long originalId = accounting.postBalanced(ADMIN, 1, "QA-FY40-ORIGINAL", "MANUAL",
                "QA-FY40-ORIGINAL-SOURCE", originalDate, "Original posting", lines);
        int journalCount = journalCount(1);

        assertTrue(accounting.closePeriod(ADMIN, 1, closedPeriodId, "Close original accounting period").closed());
        platform.closeFiscalPeriod(ADMIN, 1, closedPeriodId);
        assertTrue(platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.id() == closedPeriodId).findFirst().orElseThrow().closed());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "QA-FY40-NEW", "MANUAL", "QA-FY40-NEW-SOURCE", originalDate, "Closed-period posting", lines));
        assertEquals(journalCount, journalCount(1));

        long draftId = accounting.createDraft(ADMIN, 1, "QA-FY40-DRAFT", "MANUAL",
                "QA-FY40-DRAFT-SOURCE", originalDate, "Draft in closed period", lines);
        assertThrows(IllegalArgumentException.class, () -> accounting.postDraft(ADMIN, 1, draftId));
        assertEquals(JournalStatus.DRAFT, accounting.journal(VIEWER, 1, draftId).status());
        assertEquals(1, accounting.journalHistory(VIEWER, 1, draftId).size());
        accounting.cancelDraft(ADMIN, 1, draftId, "Leave closed-period draft unposted");

        assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, 1, originalId,
                "QA-FY40-REVERSAL", originalDate.plusDays(1), "Closed-period correction"));
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, originalId).status());
        assertNull(accounting.journal(VIEWER, 1, originalId).reversedById());
        assertEquals(0, reversalCount(1, "JOURNAL-" + originalId));
        assertEquals(originalId, accounting.postBalanced(ADMIN, 1, "QA-FY40-ORIGINAL", "MANUAL",
                "QA-FY40-ORIGINAL-SOURCE", originalDate, "Original posting", lines));

        long laterPeriodId = createPeriod("QA-FY41", LocalDate.of(2041, 1, 1), LocalDate.of(2041, 12, 31));
        LocalDate reversalDate = LocalDate.of(2041, 1, 1);
        long reversalId = accounting.reverseJournal(ADMIN, 1, originalId,
                "QA-FY41-REVERSAL", reversalDate, "Late-period correction");
        var reversedOriginal = accounting.journal(VIEWER, 1, originalId);
        var reversal = accounting.journal(VIEWER, 1, reversalId);
        assertEquals(JournalStatus.REVERSED, reversedOriginal.status());
        assertEquals(reversalId, reversedOriginal.reversedById());
        assertEquals(originalId, reversal.reversalOfId());
        assertEquals(new BigDecimal("25.00"), reversal.lines().getFirst().credit());
        assertEquals(new BigDecimal("25.00"), reversal.lines().getLast().debit());
        assertTrue(accounting.periodCloses(VIEWER, 1).stream()
                .anyMatch(close -> close.fiscalPeriodId() == closedPeriodId && close.closed()));
        assertEquals(new BigDecimal("25.00"), row(cashId, LocalDate.of(2040, 12, 31)).debitBalance());
        assertEquals(new BigDecimal("0.00"), row(cashId, reversalDate).debitBalance());
        assertEquals(new BigDecimal("0.00"), row(cashId, reversalDate).creditBalance());

        platform.closeFiscalPeriod(ADMIN, 1, laterPeriodId);
        assertEquals(reversalId, accounting.reverseJournal(ADMIN, 1, originalId,
                "QA-FY41-REVERSAL", reversalDate, "Late-period correction"));
        assertEquals(1, reversalCount(1, "JOURNAL-" + originalId));
    }

    /** Reversal dates cannot move a correction before the journal being corrected. */
    @Test
    void reversalRejectsDateBeforeOriginalButAllowsSameDayCorrection() {
        LocalDate originalDate = LocalDate.of(2042, 6, 15);
        createPeriod("QA-FY42", LocalDate.of(2042, 1, 1), LocalDate.of(2042, 12, 31));
        long cashId = createAccount("QA42-CASH", AccountType.ASSET);
        long revenueId = createAccount("QA42-REV", AccountType.REVENUE);
        long originalId = accounting.postBalanced(ADMIN, 1, "QA-FY42-ORIGINAL", "MANUAL",
                "QA-FY42-ORIGINAL-SOURCE", originalDate, "Original posting",
                List.of(new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO, null, "Cash debit"),
                        new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));
        int historyCount = accounting.journalHistory(VIEWER, 1, originalId).size();

        assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, 1, originalId,
                "QA42-BACK", originalDate.minusDays(1), "Backdated correction"));
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, originalId).status());
        assertEquals(historyCount, accounting.journalHistory(VIEWER, 1, originalId).size());
        assertEquals(0, reversalCount(1, "JOURNAL-" + originalId));

        long reversalId = accounting.reverseJournal(ADMIN, 1, originalId,
                "QA42-SAME", originalDate, "Same-day correction");
        assertEquals(JournalStatus.REVERSED, accounting.journal(VIEWER, 1, originalId).status());
        assertEquals(originalDate, accounting.journal(VIEWER, 1, reversalId).journalDate());
        assertEquals(new BigDecimal("0.00"), row(cashId, originalDate).debitBalance());
        assertEquals(new BigDecimal("0.00"), row(cashId, originalDate).creditBalance());
    }

    /** Reversal writes remain restricted to the owning entity and administrator persona. */
    @Test
    void reversalRejectsViewerAndForeignEntityWithoutChangingOriginal() {
        LocalDate date = LocalDate.of(2043, 6, 15);
        createPeriod("QA-FY43", LocalDate.of(2043, 1, 1), LocalDate.of(2043, 12, 31));
        long cashId = createAccount("QA43-CASH", AccountType.ASSET);
        long revenueId = createAccount("QA43-REV", AccountType.REVENUE);
        long originalId = accounting.postBalanced(ADMIN, 1, "QA-FY43-ORIGINAL", "MANUAL",
                "QA-FY43-ORIGINAL-SOURCE", date, "Original posting",
                List.of(new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));
        platform.createLegalEntity(ADMIN, "QA-REVERSAL-OTHER", "Other books", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-REVERSAL-OTHER")).findFirst().orElseThrow().id();
        int historyCount = accounting.journalHistory(VIEWER, 1, originalId).size();

        assertThrows(SecurityException.class, () -> accounting.reverseJournal(VIEWER, 1, originalId,
                "QA-FY43-DENIED", date, "Viewer must not reverse"));
        assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, otherEntityId,
                originalId, "QA-FY43-CROSS-ENTITY", date, "Wrong entity"));
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, originalId).status());
        assertEquals(historyCount, accounting.journalHistory(VIEWER, 1, originalId).size());
        assertEquals(0, reversalCount(1, "JOURNAL-" + originalId));
        assertEquals(0, reversalCount(otherEntityId, "JOURNAL-" + originalId));
    }

    /** Posting and a Platform fiscal close serialize without partial journal state. */
    @Test
    void platformFiscalCloseAndDraftPostingSerialize() throws Exception {
        LocalDate date = LocalDate.of(2044, 6, 15);
        long periodId = createPeriod("QA-FY44", LocalDate.of(2044, 1, 1), LocalDate.of(2044, 12, 31));
        long cashId = createAccount("QA44-CASH", AccountType.ASSET);
        long revenueId = createAccount("QA44-REV", AccountType.REVENUE);
        long draftId = accounting.createDraft(ADMIN, 1, "QA-FY44-RACE", "MANUAL",
                "QA-FY44-RACE-SOURCE", date, "Concurrent Platform close and post",
                List.of(new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO, null, "Cash debit"),
                        new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));
        BigDecimal balanceBefore = row(cashId, date).debitBalance();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var post = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    accounting.postDraft(ADMIN, 1, draftId);
                    return true;
                } catch (IllegalArgumentException closedPeriod) {
                    return false;
                }
            });
            var close = executor.submit(() -> {
                ready.countDown();
                start.await();
                platform.closeFiscalPeriod(ADMIN, 1, periodId);
                return null;
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean posted = post.get(10, TimeUnit.SECONDS);
            close.get(10, TimeUnit.SECONDS);

            assertTrue(platform.fiscalPeriods(ADMIN, 1).stream()
                    .filter(period -> period.id() == periodId).findFirst().orElseThrow().closed());
            assertEquals(posted ? JournalStatus.POSTED : JournalStatus.DRAFT,
                    accounting.journal(VIEWER, 1, draftId).status());
            assertEquals(posted ? 2 : 1, accounting.journalHistory(VIEWER, 1, draftId).size());
            BigDecimal expectedBalance = posted ? balanceBefore.add(new BigDecimal("25.00")) : balanceBefore;
            assertEquals(expectedBalance, row(cashId, date).debitBalance());
        }
    }

    /** Creates a distinct Platform fiscal period for one regression scenario. */
    private long createPeriod(String name, LocalDate startsOn, LocalDate endsOn) {
        platform.createFiscalPeriod(ADMIN, 1, name, startsOn, endsOn);
        return platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals(name)).findFirst().orElseThrow().id();
    }

    /** Counts persisted journal headers for transaction rollback assertions. */
    private int journalCount(long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?",
                Integer.class, entityId);
    }

    /** Counts reversal headers associated with one original source journal. */
    private int reversalCount(long entityId, String sourceReference) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                        + "WHERE entity_id = ? AND source_type = 'REVERSAL' AND source_reference = ?",
                Integer.class, entityId, sourceReference);
    }

    /** Creates an isolated account so regression balances do not depend on test order. */
    private long createAccount(String code, AccountType type) {
        return accounting.createAccount(ADMIN, 1, code, code + " test account", type, null);
    }

    /** Reads one account's trial-balance row through an inclusive date. */
    private org.kitchensink.erp.accounting.api.TrialBalanceRow row(long accountId, LocalDate asOf) {
        return accounting.trialBalance(VIEWER, 1, asOf).stream()
                .filter(entry -> entry.accountId() == accountId).findFirst().orElseThrow();
    }

    /** Resolves a seeded account within the sample legal entity. */
    private long account(String code) {
        return jdbc.queryForObject("SELECT id FROM accounting_account WHERE entity_id = 1 AND code = ?",
                Long.class, code);
    }
}