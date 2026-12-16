// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies payroll replay, period locks, cancellation/reopen and transaction boundaries via public APIs. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class WorkforcePayrollReplayRegressionTest {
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

    /** Verifies payroll creation rollback, exact/conflicting replay and edits blocked by an active period. */
    @Test
    void payrollPreviewRollbackReplaysOnceAndLocksPeriodEdits() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        WorkforceTimeEntry approvedTime = time(entityId, employeeId, LocalDate.of(2028, 11, 6),
                BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, approvedTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional payroll time approved");
        String key = "payroll-rollback:" + UUID.randomUUID();
        int auditCountBeforeRollback = platform.audit(ADMIN).size();
        WorkforcePayrollRun[] rolledBack = new WorkforcePayrollRun[1];

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            rolledBack[0] = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key);
            status.setRollbackOnly();
        });
        assertTrue(rolledBack[0].id() > 0);
        assertEquals(WorkforcePayrollStatus.DRAFT, rolledBack[0].status());
        assertTrue(workforce.payrollRuns(ADMIN, entityId).isEmpty());
        assertEquals(auditCountBeforeRollback, platform.audit(ADMIN).size());

        WorkforcePayrollRun run = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key);
        assertEquals(WorkforcePayrollStatus.DRAFT, run.status());
        int auditCountAfterCreation = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterCreation > auditCountBeforeRollback);
        assertEquals(run, workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key));
        assertEquals(auditCountAfterCreation, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("20.00"), run.grossAmount());
        assertEquals(new BigDecimal("2.00"), run.illustrativeWithholding());
        assertEquals(new BigDecimal("18.00"), run.netAmount());
        assertEquals(1, workforce.payrollRuns(ADMIN, entityId).size());
        assertEquals(1, workforce.payrollLines(ADMIN, entityId, run.id()).size());
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                LocalDate.of(2028, 10, 1), LocalDate.of(2028, 10, 31), key));
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "payroll-other-key:" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> time(entityId, employeeId,
                LocalDate.of(2028, 11, 7), BigDecimal.ONE));

        WorkforceTimeEntry octoberTime = time(entityId, employeeId, LocalDate.of(2028, 10, 31), BigDecimal.ONE);
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                octoberTime.id(), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, null,
                "Fictional edit into locked payroll period", "payroll-edit-lock:" + UUID.randomUUID()));
        assertEquals(WorkforceApprovalStatus.SUBMITTED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == octoberTime.id()).findFirst().orElseThrow().status());

        int auditCountBeforeApprovalRollback = platform.audit(ADMIN).size();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            workforce.approvePayrollPreview(ADMIN, entityId, run.id());
            status.setRollbackOnly();
        });
        assertEquals(WorkforcePayrollStatus.DRAFT, workforce.payrollRun(ADMIN, entityId, run.id()).status());
        assertEquals(auditCountBeforeApprovalRollback, platform.audit(ADMIN).size());
        WorkforcePayrollRun approved = workforce.approvePayrollPreview(ADMIN, entityId, run.id());
        assertEquals(WorkforcePayrollStatus.APPROVED, approved.status());
        int auditCountAfterApproval = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterApproval > auditCountBeforeApprovalRollback);
        assertEquals(approved, workforce.approvePayrollPreview(ADMIN, entityId, run.id()));
        assertEquals(auditCountAfterApproval, platform.audit(ADMIN).size());

        long otherEntityId = newEntity();
        long otherEmployeeId = employee(otherEntityId);
        WorkforceTimeEntry otherTime = time(otherEntityId, otherEmployeeId, LocalDate.of(2028, 11, 6),
                BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, otherEntityId, otherTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional other-entity time approved");
        WorkforcePayrollRun otherEntityRun = workforce.generatePayrollPreview(ADMIN, otherEntityId,
                PERIOD_START, PERIOD_END, key);
        assertNotEquals(run.id(), otherEntityRun.id());
        assertEquals(otherEntityId, otherEntityRun.entityId());
        assertEquals(1, workforce.payrollRuns(ADMIN, otherEntityId).size());
        assertThrows(IllegalArgumentException.class, () -> workforce.payrollRun(ADMIN, otherEntityId, run.id()));
        assertThrows(SecurityException.class, () -> workforce.payrollRuns(VIEWER, entityId));
        assertThrows(SecurityException.class, () -> workforce.generatePayrollPreview(VIEWER, entityId,
                PERIOD_START, PERIOD_END, "viewer-payroll:" + UUID.randomUUID()));
    }

    /** Verifies cancellation/reopen rollback, lock release, latest-run replacement and immutable old lines. */
    @Test
    void cancelledPayrollPreviewReopensFromCurrentApprovedTimeAfterRollback() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        WorkforceTimeEntry originalTime = time(entityId, employeeId, LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, originalTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional initial payroll time approved");
        WorkforcePayrollRun run = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                "payroll-cancel-reopen:" + UUID.randomUUID());
        WorkforcePayrollRun approvedRun = workforce.approvePayrollPreview(ADMIN, entityId, run.id());
        int auditCountBeforeCancellation = platform.audit(ADMIN).size();
        String cancellationReason = "Fictional payroll preview correction";

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            workforce.cancelPayrollPreview(ADMIN, entityId, run.id(), cancellationReason);
            status.setRollbackOnly();
        });
        assertEquals(approvedRun, workforce.payrollRun(ADMIN, entityId, run.id()));
        assertEquals(auditCountBeforeCancellation, platform.audit(ADMIN).size());
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "payroll-still-locked:" + UUID.randomUUID()));

        WorkforcePayrollRun cancelled = workforce.cancelPayrollPreview(ADMIN, entityId, run.id(), cancellationReason);
        assertEquals(WorkforcePayrollStatus.CANCELLED, cancelled.status());
        assertEquals(cancellationReason, cancelled.cancellationReason());
        int auditCountAfterCancellation = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterCancellation > auditCountBeforeCancellation);
        assertEquals(cancelled, workforce.cancelPayrollPreview(ADMIN, entityId, run.id(), cancellationReason));
        assertEquals(auditCountAfterCancellation, platform.audit(ADMIN).size());
        assertThrows(IllegalStateException.class, () -> workforce.cancelPayrollPreview(ADMIN, entityId,
                run.id(), "Changed cancellation reason"));
        assertEquals(1, workforce.payrollLines(ADMIN, entityId, run.id()).size());
        assertEquals(new BigDecimal("1.00"), workforce.payrollLines(ADMIN, entityId, run.id()).getFirst().hours());

        WorkforceTimeEntry additionalTime = time(entityId, employeeId, LocalDate.of(2028, 11, 7),
                new BigDecimal("2.00"));
        String reopenKey = "payroll-reopen-rollback:" + UUID.randomUUID();
        assertThrows(IllegalStateException.class,
                () -> workforce.reopenPayrollPreview(ADMIN, entityId, run.id(), reopenKey));
        workforce.decideTimeEntry(ADMIN, entityId, additionalTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional additional payroll time approved");

        int auditCountBeforeReopen = platform.audit(ADMIN).size();
        WorkforcePayrollRun[] rolledBackReplacement = new WorkforcePayrollRun[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            rolledBackReplacement[0] = workforce.reopenPayrollPreview(ADMIN, entityId, run.id(), reopenKey);
            status.setRollbackOnly();
        });
        assertEquals(WorkforcePayrollStatus.DRAFT, rolledBackReplacement[0].status());
        assertEquals(1, workforce.payrollRuns(ADMIN, entityId).size());
        assertEquals(cancelled, workforce.payrollRun(ADMIN, entityId, run.id()));
        assertEquals(auditCountBeforeReopen, platform.audit(ADMIN).size());

        WorkforcePayrollRun replacement = workforce.reopenPayrollPreview(ADMIN, entityId, run.id(), reopenKey);
        assertEquals(WorkforcePayrollStatus.DRAFT, replacement.status());
        assertEquals(run.id(), replacement.reopenedFromRunId());
        assertEquals(new BigDecimal("60.00"), replacement.grossAmount());
        assertEquals(new BigDecimal("6.00"), replacement.illustrativeWithholding());
        assertEquals(new BigDecimal("54.00"), replacement.netAmount());
        assertEquals(new BigDecimal("3.00"), workforce.payrollLines(ADMIN, entityId, replacement.id())
                .getFirst().hours());
        int auditCountAfterReopen = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterReopen > auditCountBeforeReopen);
        assertEquals(replacement, workforce.reopenPayrollPreview(ADMIN, entityId, run.id(), reopenKey));
        assertEquals(auditCountAfterReopen, platform.audit(ADMIN).size());
        assertEquals(2, workforce.payrollRuns(ADMIN, entityId).size());
        assertEquals(cancelled, workforce.payrollRun(ADMIN, entityId, run.id()));
        assertEquals(new BigDecimal("1.00"), workforce.payrollLines(ADMIN, entityId, run.id()).getFirst().hours());
        assertThrows(IllegalStateException.class, () -> workforce.reopenPayrollPreview(ADMIN, entityId,
                run.id(), "payroll-second-reopen:" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> time(entityId, employeeId,
                LocalDate.of(2028, 11, 8), BigDecimal.ONE));

        long otherEntityId = newEntity();
        assertThrows(IllegalArgumentException.class, () -> workforce.reopenPayrollPreview(ADMIN,
                otherEntityId, run.id(), "payroll-wrong-entity:" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.reopenPayrollPreview(VIEWER,
                entityId, run.id(), "payroll-viewer-reopen:" + UUID.randomUUID()));
    }

    private long employee(long entityId) {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional payroll team");
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional payroll employee", new BigDecimal("20.0000"), 20);
    }

    private WorkforceTimeEntry time(long entityId, long employeeId, LocalDate workDate, BigDecimal hours) {
        return workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), workDate, hours,
                null, null, "payroll-time:" + UUID.randomUUID());
    }

    private long newEntity() {
        String code = "OPS-WF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional payroll test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}