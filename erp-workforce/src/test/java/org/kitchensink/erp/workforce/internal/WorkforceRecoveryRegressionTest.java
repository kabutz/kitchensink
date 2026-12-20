// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseClaim;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntryReversal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies recoverable reimbursement and approved-time reversal flows through public Workforce APIs. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class WorkforceRecoveryRegressionTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PERIOD_START = LocalDate.of(2028, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2028, 11, 30);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private PlatformService platform;
    @Autowired
    private PlatformTransactionManager transactionManager;

    /** Verifies rollback, same-key retry, retained cancellation and fresh reimbursement snapshots. */
    @Test
    void reimbursementRollbackAndCancellationCanRecoverWithoutLosingClaimHistory() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        WorkforceExpenseClaim firstClaim = expense(entityId, employeeId, LocalDate.of(2028, 11, 7),
                new BigDecimal("25.00"));
        workforce.decideExpenseClaim(ADMIN, entityId, firstClaim.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional travel claim approved");
        String generationKey = "reimbursement-recovery:" + UUID.randomUUID();
        int auditCountBeforeGeneration = platform.audit(ADMIN).size();
        WorkforceExpenseReimbursementRun[] rolledBack = new WorkforceExpenseReimbursementRun[1];

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            rolledBack[0] = workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                    PERIOD_START, PERIOD_END, generationKey);
            status.setRollbackOnly();
        });
        assertTrue(rolledBack[0].id() > 0);
        assertTrue(workforce.expenseReimbursementRuns(ADMIN, entityId).isEmpty());
        assertEquals(auditCountBeforeGeneration, platform.audit(ADMIN).size());

        WorkforceExpenseReimbursementRun preview = workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, generationKey);
        assertEquals(WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW, preview.status());
        assertEquals(new BigDecimal("25.00"), preview.totalAmount());
        assertEquals(1, preview.claimCount());
        assertEquals(firstClaim.id(), workforce.expenseReimbursementLines(ADMIN, entityId, preview.id())
                .getFirst().expenseClaimId());
        int auditCountAfterGeneration = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterGeneration > auditCountBeforeGeneration);
        assertEquals(preview, workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, generationKey));
        assertEquals(auditCountAfterGeneration, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, LocalDate.of(2028, 10, 1), LocalDate.of(2028, 10, 31), generationKey));
        assertThrows(IllegalStateException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, "reimbursement-active-conflict:" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.expenseReimbursementRuns(VIEWER, entityId));
        assertThrows(SecurityException.class, () -> workforce.generateExpenseReimbursementPreview(VIEWER,
                entityId, PERIOD_START, PERIOD_END, "viewer-reimbursement:" + UUID.randomUUID()));

        long otherEntityId = newEntity();
        assertThrows(IllegalArgumentException.class,
                () -> workforce.expenseReimbursementRun(ADMIN, otherEntityId, preview.id()));
        assertThrows(SecurityException.class, () -> workforce.expenseReimbursementRun(VIEWER, entityId, preview.id()));

        String cancellationReason = "Fictional reimbursement snapshot correction";
        int auditCountBeforeCancellation = platform.audit(ADMIN).size();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            workforce.cancelExpenseReimbursementPreview(ADMIN, entityId, preview.id(), cancellationReason);
            status.setRollbackOnly();
        });
        assertEquals(preview, workforce.expenseReimbursementRun(ADMIN, entityId, preview.id()));
        var originalLines = workforce.expenseReimbursementLines(ADMIN, entityId, preview.id());
        assertEquals(1, originalLines.size());
        assertEquals(auditCountBeforeCancellation, platform.audit(ADMIN).size());
        assertThrows(IllegalStateException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, "reimbursement-cancel-rollback-conflict:" + UUID.randomUUID()));

        WorkforceExpenseReimbursementRun cancelled = workforce.cancelExpenseReimbursementPreview(ADMIN,
                entityId, preview.id(), cancellationReason);
        assertEquals(WorkforceExpenseReimbursementStatus.CANCELLED_PREVIEW, cancelled.status());
        int auditCountAfterCancellation = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterCancellation > auditCountBeforeCancellation);
        assertEquals(cancelled, workforce.cancelExpenseReimbursementPreview(ADMIN, entityId,
                preview.id(), cancellationReason));
        assertEquals(auditCountAfterCancellation, platform.audit(ADMIN).size());
        assertEquals(cancelled, workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, generationKey));
        assertEquals(originalLines, workforce.expenseReimbursementLines(ADMIN, entityId, preview.id()));

        WorkforceExpenseClaim secondClaim = expense(entityId, employeeId, LocalDate.of(2028, 11, 8),
                new BigDecimal("12.50"));
        workforce.decideExpenseClaim(ADMIN, entityId, secondClaim.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional second claim approved");
        String replacementKey = "reimbursement-replacement:" + UUID.randomUUID();
        WorkforceExpenseReimbursementRun replacement = workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, replacementKey);
        assertNotEquals(cancelled.id(), replacement.id());
        assertEquals(WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW, replacement.status());
        assertEquals(new BigDecimal("37.50"), replacement.totalAmount());
        assertEquals(2, replacement.claimCount());
        var replacementLines = workforce.expenseReimbursementLines(ADMIN, entityId, replacement.id());
        assertEquals(List.of(firstClaim.id(), secondClaim.id()), replacementLines.stream()
                .map(line -> line.expenseClaimId()).toList());
        int auditCountAfterReplacement = platform.audit(ADMIN).size();
        assertEquals(replacement, workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, replacementKey));
        assertEquals(auditCountAfterReplacement, platform.audit(ADMIN).size());
        assertEquals(originalLines, workforce.expenseReimbursementLines(ADMIN, entityId, preview.id()));
        assertThrows(IllegalStateException.class, () -> expense(entityId, employeeId,
                LocalDate.of(2028, 11, 9), BigDecimal.ONE));
    }

    /** Verifies a payroll-lock rejection does not consume a reversal key and recovery excludes reversed hours. */
    @Test
    void lockedTimeReversalCanRetrySameKeyAfterCancellationAndReopen() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        WorkforceTimeEntry reversedTime = time(entityId, employeeId, LocalDate.of(2028, 11, 6),
                new BigDecimal("2.00"));
        WorkforceTimeEntry retainedTime = time(entityId, employeeId, LocalDate.of(2028, 11, 7), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, reversedTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        workforce.decideTimeEntry(ADMIN, entityId, retainedTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        WorkforcePayrollRun originalRun = workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "reversal-lock-payroll:" + UUID.randomUUID());
        assertEquals(new BigDecimal("60.00"), originalRun.grossAmount());
        assertEquals(new BigDecimal("3.00"), workforce.payrollLines(ADMIN, entityId, originalRun.id())
                .getFirst().hours());

        String reversalKey = "locked-time-reversal:" + UUID.randomUUID();
        String reversalReason = "Fictional payroll-period correction";
        int auditCountBeforeLockedAttempt = platform.audit(ADMIN).size();
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), reversalReason, reversalKey));
        assertTrue(workforce.timeEntryReversals(ADMIN, entityId, reversedTime.id()).isEmpty());
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == reversedTime.id()).findFirst().orElseThrow().status());
        assertEquals(auditCountBeforeLockedAttempt, platform.audit(ADMIN).size());

        WorkforcePayrollRun cancelledRun = workforce.cancelPayrollPreview(ADMIN, entityId, originalRun.id(),
                "Fictional payroll correction");
        WorkforceTimeEntryReversal reversal = workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), reversalReason, reversalKey);
        assertEquals(reversedTime.id(), reversal.timeEntryId());
        assertEquals(reversalReason, reversal.reason());
        int auditCountAfterReversal = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterReversal > auditCountBeforeLockedAttempt);
        assertEquals(reversal, workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), reversalReason, reversalKey));
        assertEquals(auditCountAfterReversal, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), "Changed reason", reversalKey));
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), "Second reversal", "duplicate-reversal:" + UUID.randomUUID()));
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == reversedTime.id()).findFirst().orElseThrow().status());

        WorkforcePayrollRun replacementRun = workforce.reopenPayrollPreview(ADMIN, entityId, cancelledRun.id(),
                "reversal-replacement-payroll:" + UUID.randomUUID());
        assertEquals(WorkforcePayrollStatus.CANCELLED, workforce.payrollRun(ADMIN, entityId, originalRun.id()).status());
        assertEquals(new BigDecimal("60.00"), workforce.payrollRun(ADMIN, entityId, originalRun.id()).grossAmount());
        assertEquals(new BigDecimal("20.00"), replacementRun.grossAmount());
        assertEquals(new BigDecimal("1.00"), workforce.payrollLines(ADMIN, entityId, replacementRun.id())
                .getFirst().hours());
        assertEquals(1, workforce.timeEntryReversals(ADMIN, entityId, reversedTime.id()).size());
        int auditCountAfterReplacementPayroll = platform.audit(ADMIN).size();
        assertEquals(reversal, workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedTime.id(), reversalReason, reversalKey));
        assertEquals(auditCountAfterReplacementPayroll, platform.audit(ADMIN).size());
        assertThrows(SecurityException.class, () -> workforce.reverseApprovedTimeEntry(VIEWER, entityId,
                retainedTime.id(), "Fictional viewer reversal", "viewer-reversal:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.timeEntryReversals(ADMIN,
                newEntity(), reversedTime.id()));
    }

    /** Verifies a rolled-back reversal leaves the approved source and retry key available. */
    @Test
    void timeReversalRollbackLeavesSourceAndKeyAvailable() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        WorkforceTimeEntry source = time(entityId, employeeId, LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, source.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved source time");
        String key = "time-reversal-rollback:" + UUID.randomUUID();
        String reason = "Fictional reversal rollback";
        int auditCountBeforeRollback = platform.audit(ADMIN).size();
        WorkforceTimeEntryReversal[] rolledBack = new WorkforceTimeEntryReversal[1];

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            rolledBack[0] = workforce.reverseApprovedTimeEntry(ADMIN, entityId, source.id(), reason, key);
            status.setRollbackOnly();
        });
        assertTrue(rolledBack[0].id() > 0);
        assertTrue(workforce.timeEntryReversals(ADMIN, entityId, source.id()).isEmpty());
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == source.id()).findFirst().orElseThrow().status());
        assertEquals(auditCountBeforeRollback, platform.audit(ADMIN).size());

        WorkforceTimeEntryReversal reversal = workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                source.id(), reason, key);
        assertEquals(source.id(), reversal.timeEntryId());
        int auditCountAfterRetry = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterRetry > auditCountBeforeRollback);
        assertEquals(reversal, workforce.reverseApprovedTimeEntry(ADMIN, entityId, source.id(), reason, key));
        assertEquals(auditCountAfterRetry, platform.audit(ADMIN).size());
        assertEquals(1, workforce.timeEntryReversals(ADMIN, entityId, source.id()).size());
    }

    private WorkforceExpenseClaim expense(long entityId, long employeeId, LocalDate incurredOn, BigDecimal amount) {
        return workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"), incurredOn,
                "TRAVEL", "Fictional reimbursement recovery expense", reference("RECEIPT"), amount,
                "expense-recovery-source:" + UUID.randomUUID());
    }

    private WorkforceTimeEntry time(long entityId, long employeeId, LocalDate workDate, BigDecimal hours) {
        return workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), workDate,
                hours, null, null, "recovery-time:" + UUID.randomUUID());
    }

    private long employee(long entityId) {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional recovery team");
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional recovery employee", new BigDecimal("20.0000"), 20);
    }

    private long newEntity() {
        String code = reference("OPS");
        platform.createLegalEntity(ADMIN, code, "Fictional recovery entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}