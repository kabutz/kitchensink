// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;

/** WF-003/005/012 scheduling and submitted attendance safeguards with real committed SQL. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_attendance_safeguards;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration"
})
class WorkforceAttendanceSafeguardsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2028, 11, 6);
    private static final LocalDateTime SHIFT = LocalDateTime.of(2028, 12, 20, 8, 0);
    @Autowired private WorkforceService workforce;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private PlatformService platform;

    /** Exact 12-hour shifts and 11-hour gaps work in either insertion order; shorter rest fails. */
    @Test
    void shiftBoundariesAndScopeAreEnforcedWithoutPartialWrites() {
        long employee = employee("BOUNDARY");
        var middle = workforce.scheduleShift(ADMIN, 1, employee, SHIFT, SHIFT.plusHours(12));
        int history = history();
        int audit = audits();
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT.plusDays(3), SHIFT.plusDays(3).plusHours(12).plusSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT, SHIFT));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT.plusHours(23).minusSeconds(1), SHIFT.plusHours(24)));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT.minusHours(12), SHIFT.minusHours(11).plusSeconds(1)));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT.plusHours(1), SHIFT.plusHours(2)));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT, SHIFT.plusHours(12)));
        assertThrows(SecurityException.class, () -> workforce.scheduleShift(VIEWER, 1, employee,
                SHIFT.plusDays(4), SHIFT.plusDays(4).plusHours(1)));
        assertEquals(history, history());
        assertEquals(audit, audits());
        long otherEntity = otherEntity();
        history = history();
        audit = audits();
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, otherEntity,
                employee, SHIFT, SHIFT.plusHours(1)));
        assertTrue(workforce.shifts(ADMIN, otherEntity).isEmpty());
        assertEquals(history, history());
        assertEquals(audit, audits());
        workforce.scheduleShift(ADMIN, 1, employee, SHIFT.minusHours(12), SHIFT.minusHours(11));
        workforce.scheduleShift(ADMIN, 1, employee, SHIFT.plusHours(23), SHIFT.plusHours(24));
        assertEquals(3, workforce.shifts(ADMIN, 1).stream().filter(s -> s.employeeId() == employee).count());
        var cancelled = workforce.cancelShift(ADMIN, 1, middle.id(), "Fictional rescheduling");
        assertEquals(cancelled, workforce.cancelShift(ADMIN, 1, middle.id(), "Fictional rescheduling"));
        workforce.scheduleShift(ADMIN, 1, employee, SHIFT, SHIFT.plusHours(12));
        assertEquals(4, workforce.shifts(ADMIN, 1).stream().filter(s -> s.employeeId() == employee).count());
    }

    /** Two requests for the same interval cannot both pass an initially empty employee schedule. */
    @Test
    void concurrentOverlappingShiftsHaveOneWinnerAndAuditFailureAllowsRetry() throws Exception {
        long employee = employee("CONCURRENT-SHIFT");
        int history = history();
        int audit = audits();
        var outcomes = concurrently(() -> {
            try {
                workforce.scheduleShift(ADMIN, 1, employee, SHIFT, SHIFT.plusHours(8));
                return true;
            } catch (IllegalStateException overlap) {
                assertTrue(overlap.getMessage().contains("overlapping"));
                return false;
            }
        });
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, workforce.shifts(ADMIN, 1).stream().filter(s -> s.employeeId() == employee).count());
        assertEquals(history + 1, history());
        assertEquals(audit + 1, audits());
        failAudit("Workforce SHIFT_SCHEDULED");
        assertThrows(DataIntegrityViolationException.class, () -> workforce.scheduleShift(ADMIN, 1, employee,
                SHIFT.plusDays(2), SHIFT.plusDays(2).plusHours(8)));
        assertEquals(1, workforce.shifts(ADMIN, 1).stream().filter(s -> s.employeeId() == employee).count());
        assertEquals(history + 1, history());
        assertEquals(audit + 1, audits());
        workforce.scheduleShift(ADMIN, 1, employee, SHIFT.plusDays(2), SHIFT.plusDays(2).plusHours(8));
        assertEquals(history + 2, history());
        assertEquals(audit + 2, audits());
    }

    /** Same-key concurrent corrections retain one before/after record and replay after approval. */
    @Test
    void correctionReplayIsAtomicAndApprovedSourceCannotBeEdited() throws Exception {
        long employee = employee("CORRECT");
        var original = workforce.recordTimeEntry(ADMIN, 1, employee, "CORRECT-TIME", DATE,
                new BigDecimal("2.00"), "PRJ-A", "TASK-A", "correct-source");
        int history = history();
        int audit = audits();
        var corrections = concurrently(() -> workforce.correctSubmittedTimeEntry(ADMIN, 1, original.id(),
                DATE.plusDays(1), new BigDecimal("3.50"), "PRJ-B", "TASK-B", "Fictional correction", "correct"));
        var correction = corrections.getFirst();
        assertEquals(correction, corrections.getLast());
        assertEquals(original.workDate(), correction.previousWorkDate());
        assertEquals(new BigDecimal("2.00"), correction.previousHours());
        assertEquals("PRJ-A", correction.previousProjectReference());
        assertEquals("TASK-A", correction.previousTaskReference());
        assertEquals(DATE.plusDays(1), correction.correctedWorkDate());
        assertEquals(new BigDecimal("3.50"), correction.correctedHours());
        assertEquals(1, workforce.timeEntryCorrections(ADMIN, 1, original.id()).size());
        assertEquals(history + 1, history());
        assertEquals(audit + 1, audits());
        var approved = workforce.decideTimeEntry(ADMIN, 1, original.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approval");
        assertEquals(new BigDecimal("3.50"), approved.hours());
        assertEquals(DATE.plusDays(1), approved.workDate());
        assertEquals("PRJ-B", approved.projectReference());
        history = history();
        audit = audits();
        assertEquals(correction, workforce.correctSubmittedTimeEntry(ADMIN, 1, original.id(), DATE.plusDays(1),
                new BigDecimal("3.5"), "PRJ-B", "TASK-B", "Fictional correction", "correct"));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, 1,
                original.id(), DATE.plusDays(1), new BigDecimal("3.51"), "PRJ-B", "TASK-B",
                "Fictional correction", "correct"));
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, 1,
                original.id(), DATE, BigDecimal.ONE, null, null, "Cannot edit approved time", "after-approval"));
        assertThrows(SecurityException.class, () -> workforce.correctSubmittedTimeEntry(VIEWER, 1,
                original.id(), DATE.plusDays(1), new BigDecimal("3.50"), "PRJ-B", "TASK-B",
                "Fictional correction", "correct"));
        assertEquals(history, history());
        assertEquals(audit, audits());
        assertEquals(approved, workforce.timeEntries(ADMIN, 1).stream()
                .filter(t -> t.id() == original.id()).findFirst().orElseThrow());
    }

    /** Failed final audit restores both the source and correction history; identical retry recovers. */
    @Test
    void correctionAuditFailureRollsBackSourceAndRetainedSnapshot() {
        long employee = employee("RECOVERY");
        var original = workforce.recordTimeEntry(ADMIN, 1, employee, "RECOVERY-TIME", DATE,
                new BigDecimal("2.00"), null, null, "recovery-source");
        long otherEntity = otherEntity();
        int history = history();
        int audit = audits();
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN,
                otherEntity, original.id(), DATE.plusDays(1), new BigDecimal("4.00"), null, null,
                "Fictional corrected duration", "recover"));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, 1,
                original.id(), DATE, new BigDecimal("2.00"), null, null, "No change", "no-op"));
        failAudit("Workforce TIME_CORRECTED");
        assertThrows(DataIntegrityViolationException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN,
                1, original.id(), DATE.plusDays(1), new BigDecimal("4.00"), null, null,
                "Fictional corrected duration", "recover"));
        assertTrue(workforce.timeEntryCorrections(ADMIN, 1, original.id()).isEmpty());
        assertEquals(original, workforce.timeEntries(ADMIN, 1).stream()
                .filter(t -> t.id() == original.id()).findFirst().orElseThrow());
        assertEquals(history, history());
        assertEquals(audit, audits());
        var recovered = workforce.correctSubmittedTimeEntry(ADMIN, 1, original.id(), DATE.plusDays(1),
                new BigDecimal("4.00"), null, null, "Fictional corrected duration", "recover");
        assertEquals(original.hours(), recovered.previousHours());
        assertEquals(new BigDecimal("4.00"), recovered.correctedHours());
        assertEquals(List.of(recovered), workforce.timeEntryCorrections(ADMIN, 1, original.id()));
        assertEquals(history + 1, history());
        assertEquals(audit + 1, audits());
    }

    /** Creates deterministic fictional identities; every test uses an independent employee schedule. */
    private long employee(String reference) {
        long team = workforce.createTeam(ADMIN, 1, reference + "-TEAM", "Fictional team");
        return workforce.createEmployee(ADMIN, 1, team, reference, "Fictional employee", new BigDecimal("20.0000"), 20);
    }

    /** Uses a distinct accessible entity to exercise ownership independently of permissions. */
    private long otherEntity() {
        String code = "ATT-" + audits();
        platform.createLegalEntity(ADMIN, code, "Fictional other entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    /** Counts persisted module history across independently committed commands. */
    private int history() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workforce_history", Integer.class);
    }

    /** Counts persisted external audit rows to detect duplicate or partially committed events. */
    private int audits() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    /** Injects only the final audit failure, leaving Workforce validation and SQL real. */
    private void failAudit(String prefix) {
        doThrow(new DataIntegrityViolationException("Injected final audit failure")).doCallRealMethod()
                .when(platform).recordAuditEvent(eq(ADMIN), startsWith(prefix));
    }

    /** Releases two callers simultaneously and bounds readiness/result waits without sleeps. */
    private <T> List<T> concurrently(Callable<T> action) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<T> gated = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return action.call();
            };
            var first = executor.submit(gated);
            var second = executor.submit(gated);
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            return List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
    }
}
