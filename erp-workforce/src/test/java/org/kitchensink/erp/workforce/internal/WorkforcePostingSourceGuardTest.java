// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Workforce source-state guards against actual Accounting journals and persistent transactions. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_source_guard_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class WorkforcePostingSourceGuardTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PERIOD_START = LocalDate.of(2028, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2028, 11, 30);
    private static final LocalDate REVERSAL_DATE = LocalDate.of(2028, 12, 1);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private AccountingService accounting;
    @Autowired
    private PlatformService platform;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void payrollPostingValidatesSourceAndReversalCreatesLinkedReplacement() {
        long entityId = newEntity();
        approvedTime(entityId);
        var draft = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key("payroll"));
        var approved = workforce.approvePayrollPreview(ADMIN, entityId, draft.id());

        long wrongSourceJournal = journal(entityId, reference("JRN"), "OTHER-SOURCE", "RUN:" + draft.id(),
                PERIOD_END);
        assertThrows(IllegalArgumentException.class, () -> workforce.recordPayrollPosting(ADMIN, entityId,
                draft.id(), wrongSourceJournal, PERIOD_END));
        assertEquals(WorkforcePayrollStatus.APPROVED, workforce.payrollRun(ADMIN, entityId, draft.id()).status());
        assertThrows(SecurityException.class, () -> workforce.recordPayrollPosting(VIEWER, entityId,
                draft.id(), wrongSourceJournal, PERIOD_END));

        long foreignEntityId = newEntity();
        long foreignJournal = journal(foreignEntityId, reference("JRN"), "WORKFORCE-PAYROLL",
                "RUN:" + draft.id(), PERIOD_END);
        assertThrows(IllegalArgumentException.class, () -> workforce.recordPayrollPosting(ADMIN, entityId,
                draft.id(), foreignJournal, PERIOD_END));

        long dateMismatchEntityId = newEntity();
        approvedTime(dateMismatchEntityId);
        var dateMismatchDraft = workforce.generatePayrollPreview(ADMIN, dateMismatchEntityId,
                PERIOD_START, PERIOD_END, key("date-mismatch"));
        workforce.approvePayrollPreview(ADMIN, dateMismatchEntityId, dateMismatchDraft.id());
        long dateMismatchJournal = journal(dateMismatchEntityId,
                "WP" + Long.toString(dateMismatchDraft.id(), 36).toUpperCase(), "WORKFORCE-PAYROLL",
                "RUN:" + dateMismatchDraft.id(), PERIOD_END.minusDays(1));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordPayrollPosting(ADMIN,
                dateMismatchEntityId, dateMismatchDraft.id(), dateMismatchJournal, PERIOD_END));
        assertEquals(WorkforcePayrollStatus.APPROVED, workforce.payrollRun(ADMIN, dateMismatchEntityId,
                dateMismatchDraft.id()).status());

        long journalId = payrollJournal(approved);
        assertThrows(IllegalArgumentException.class, () -> workforce.recordPayrollPosting(ADMIN, entityId,
                draft.id(), journalId, PERIOD_END.minusDays(1)));
        var posted = workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END);
        assertEquals(WorkforcePayrollStatus.POSTED, posted.status());
        assertEquals(journalId, posted.postedJournalId());
        assertEquals(PERIOD_END, posted.postedOn());
        assertEquals(posted, workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END));
        assertThrows(IllegalStateException.class,
                () -> workforce.cancelPayrollPreview(ADMIN, entityId, draft.id(), "Fictional cancel posted payroll"));
        assertThrows(IllegalStateException.class,
                () -> workforce.reopenPayrollPreview(ADMIN, entityId, draft.id(), key("invalid-reopen")));

        String reason = "Fictional payroll correction";
        long reversalId = accounting.reverseJournal(ADMIN, entityId, journalId,
                reversalReference(journalId), REVERSAL_DATE, reason);
        assertThrows(IllegalArgumentException.class, () -> workforce.recordPayrollReversal(ADMIN, entityId,
                draft.id(), reversalId, PERIOD_END.minusDays(1), reason));
        assertEquals(WorkforcePayrollStatus.POSTED, workforce.payrollRun(ADMIN, entityId, draft.id()).status());
        var reversed = workforce.recordPayrollReversal(ADMIN, entityId, draft.id(), reversalId, REVERSAL_DATE, reason);
        assertEquals(WorkforcePayrollStatus.REVERSED, reversed.status());
        assertEquals(journalId, reversed.postedJournalId());
        assertEquals(PERIOD_END, reversed.postedOn());
        assertEquals(reversalId, reversed.reversalJournalId());
        assertEquals(REVERSAL_DATE, reversed.reversedOn());
        assertEquals(reason, reversed.reversalReason());
        assertEquals(reversed, workforce.recordPayrollReversal(ADMIN, entityId, draft.id(), reversalId,
                REVERSAL_DATE, reason));
        assertEquals(reversed, workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END));
        assertThrows(IllegalStateException.class,
                () -> workforce.cancelPayrollPreview(ADMIN, entityId, draft.id(), "Fictional cancel reversal"));
        assertThrows(IllegalStateException.class,
                () -> workforce.reopenPayrollPreview(ADMIN, entityId, draft.id(), key("invalid-reopen-reversed")));

        var replacement = workforce.replaceReversedPayrollPreview(ADMIN, entityId, draft.id(), key("replacement"));
        assertNotEquals(draft.id(), replacement.id());
        assertEquals(draft.id(), replacement.replacementForRunId());
        assertEquals(WorkforcePayrollStatus.DRAFT, replacement.status());
        assertEquals(replacement, workforce.replaceReversedPayrollPreview(ADMIN, entityId, draft.id(),
                replacement.idempotencyKey()));
        var retained = workforce.payrollRun(ADMIN, entityId, draft.id());
        assertEquals(WorkforcePayrollStatus.REVERSED, retained.status());
        assertEquals(approved.grossAmount(), retained.grossAmount());
        assertEquals(journalId, retained.postedJournalId());
    }

    @Test
    void reimbursementConsumptionSurvivesReversalAndExcludesTheClaimFromLaterSnapshots() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        var firstClaim = approvedClaim(entityId, employeeId, LocalDate.of(2028, 11, 7), new BigDecimal("25.00"));
        var secondClaim = approvedClaim(entityId, employeeId, LocalDate.of(2028, 11, 8), new BigDecimal("12.50"));
        var draft = workforce.generateExpenseReimbursementPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                key("reimbursement"));
        var approved = workforce.approveExpenseReimbursementPreview(ADMIN, entityId, draft.id());
        long journalId = reimbursementJournal(approved);

        var posted = workforce.recordExpenseReimbursementPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END);
        assertEquals(WorkforceExpenseReimbursementStatus.POSTED, posted.status());
        assertEquals(journalId, posted.postedJournalId());
        assertEquals(PERIOD_END, posted.postedOn());
        assertEquals(List.of(firstClaim.id(), secondClaim.id()), workforce.expenseReimbursementLines(ADMIN,
                entityId, draft.id()).stream().map(line -> line.expenseClaimId()).toList());
        assertEquals(posted, workforce.recordExpenseReimbursementPosting(ADMIN, entityId, draft.id(),
                journalId, PERIOD_END));
        assertThrows(IllegalStateException.class, () -> workforce.cancelExpenseReimbursementPreview(ADMIN,
                entityId, draft.id(), "Fictional cancel posted claims"));

        String reason = "Fictional reimbursement correction";
        long reversalId = accounting.reverseJournal(ADMIN, entityId, journalId,
                reversalReference(journalId), REVERSAL_DATE, reason);
        var reversed = workforce.recordExpenseReimbursementReversal(ADMIN, entityId, draft.id(), reversalId,
                REVERSAL_DATE, reason);
        assertEquals(WorkforceExpenseReimbursementStatus.REVERSED, reversed.status());
        assertEquals(journalId, reversed.postedJournalId());
        assertEquals(reversalId, reversed.reversalJournalId());
        assertEquals(reversed, workforce.recordExpenseReimbursementReversal(ADMIN, entityId, draft.id(),
                reversalId, REVERSAL_DATE, reason));
        assertThrows(IllegalStateException.class, () -> workforce.recordExpenseReimbursementReversal(ADMIN,
                entityId, draft.id(), reversalId, REVERSAL_DATE, "Changed reversal reason"));

        var unconsumedClaim = approvedClaim(entityId, employeeId, LocalDate.of(2028, 11, 9),
                new BigDecimal("7.25"));
        var nextPreview = workforce.generateExpenseReimbursementPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                key("next-reimbursement"));
        assertEquals(WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW, nextPreview.status());
        assertEquals(1, nextPreview.claimCount());
        assertEquals(new BigDecimal("7.25"), nextPreview.totalAmount());
        assertEquals(List.of(unconsumedClaim.id()), workforce.expenseReimbursementLines(ADMIN, entityId,
                nextPreview.id()).stream().map(line -> line.expenseClaimId()).toList());
        assertEquals(reversed, workforce.recordExpenseReimbursementPosting(ADMIN, entityId, draft.id(),
                journalId, PERIOD_END));
    }

    @Test
    void sourceMarkerAndAccountingJournalRollBackTogetherInTheRequiredTransaction() {
        long entityId = newEntity();
        approvedTime(entityId);
        var draft = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key("rollback"));
        var approved = workforce.approvePayrollPreview(ADMIN, entityId, draft.id());
        int auditCount = platform.audit(ADMIN).size();
        long[] journalId = new long[1];

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            journalId[0] = payrollJournal(approved);
            workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId[0], PERIOD_END);
            status.setRollbackOnly();
        });

        assertTrue(journalId[0] > 0);
        assertThrows(IllegalArgumentException.class, () -> accounting.journal(ADMIN, entityId, journalId[0]));
        var persisted = workforce.payrollRun(ADMIN, entityId, draft.id());
        assertEquals(WorkforcePayrollStatus.APPROVED, persisted.status());
        assertNull(persisted.postedJournalId());
        assertEquals(auditCount, platform.audit(ADMIN).size());
    }

    @Test
    void concurrentExactPayrollPostingReturnsOnePersistedSourceMarker() throws Exception {
        long entityId = newEntity();
        approvedTime(entityId);
        var draft = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key("concurrent"));
        var approved = workforce.approvePayrollPreview(ADMIN, entityId, draft.id());
        long journalId = payrollJournal(approved);
        int auditCount = platform.audit(ADMIN).size();
        var barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END);
            });
            Future<?> second = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return workforce.recordPayrollPosting(ADMIN, entityId, draft.id(), journalId, PERIOD_END);
            });
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(WorkforcePayrollStatus.POSTED, workforce.payrollRun(ADMIN, entityId, draft.id()).status());
        assertEquals(auditCount + 1, platform.audit(ADMIN).size());
    }

    private void approvedTime(long entityId) {
        long employeeId = employee(entityId);
        var time = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                LocalDate.of(2028, 11, 6), BigDecimal.ONE, null, null, key("time"));
        workforce.decideTimeEntry(ADMIN, entityId, time.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional payroll source approved");
    }

    private long employee(long entityId) {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional source-guard team");
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional source-guard employee", new BigDecimal("20.0000"), 20);
    }

    private org.kitchensink.erp.workforce.api.WorkforceExpenseClaim approvedClaim(
            long entityId, long employeeId, LocalDate incurredOn, BigDecimal amount) {
        var claim = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"), incurredOn,
                "TRAVEL", "Fictional source-guard travel", reference("RCPT"), amount, key("claim"));
        return workforce.decideExpenseClaim(ADMIN, entityId, claim.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional source-guard claim approved");
    }

    private long payrollJournal(org.kitchensink.erp.workforce.api.WorkforcePayrollRun run) {
        return journal(run.entityId(), "WP" + Long.toString(run.id(), 36).toUpperCase(), "WORKFORCE-PAYROLL",
                "RUN:" + run.id(), run.periodEndsOn());
    }

    private long reimbursementJournal(
            org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun run) {
        return journal(run.entityId(), "WR" + Long.toString(run.id(), 36).toUpperCase(), "WF-REIMBURSEMENT",
                "RUN:" + run.id(), run.periodEndsOn());
    }

    private long journal(long entityId, String reference, String sourceType, String sourceReference, LocalDate date) {
        long debitId = accounting.createAccount(ADMIN, entityId, reference("EXP"), "Fictional source expense",
                AccountType.EXPENSE, null);
        long creditId = accounting.createAccount(ADMIN, entityId, reference("LIAB"), "Fictional source liability",
                AccountType.LIABILITY, null);
        return accounting.postBalanced(ADMIN, entityId, reference, sourceType, sourceReference, date,
                "Fictional Workforce source journal", List.of(
                        new JournalLineRequest(debitId, new BigDecimal("1.00"), BigDecimal.ZERO,
                                null, "Fictional debit"),
                        new JournalLineRequest(creditId, BigDecimal.ZERO, new BigDecimal("1.00"),
                                null, "Fictional credit")));
    }

    private long newEntity() {
        String code = reference("WFSRC");
        platform.createLegalEntity(ADMIN, code, "Fictional Workforce source-guard entity", "EUR");
        long entityId = platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
        platform.createFiscalPeriod(ADMIN, entityId, reference("FY"),
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
        return entityId;
    }

    private static String key(String prefix) {
        return prefix + ":" + UUID.randomUUID();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static String reversalReference(long journalId) {
        return "WX" + Long.toString(journalId, 36).toUpperCase();
    }
}