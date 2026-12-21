// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

/** Verifies the source-level workforce utilization contract against the migrated database. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_utilization;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.aop.proxy-target-class=false"
})
class WorkforceUtilizationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate MONDAY = LocalDate.of(2028, 11, 6);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);
    private static final Instant FIXED_INSTANT = Instant.parse("2028-12-15T12:00:00Z");
    private static final OffsetDateTime FIXED_OFFSET = FIXED_INSTANT.atOffset(ZoneOffset.UTC);

    @Autowired
    private WorkforceService workforce;
    @MockitoSpyBean
    private PlatformService platform;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void totalsAndEmployeePageUseTheSameSnapshotFormulaAndSubtractOneFullReversal() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(17, 0)));
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(TUESDAY, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(TUESDAY, java.time.LocalTime.of(17, 0)));
        var leave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"), TUESDAY, TUESDAY,
                "Fictional Tuesday leave", "utilization-leave-" + UUID.randomUUID());
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional weekday leave approved");
        approveTime(entityId, employeeId, MONDAY, new BigDecimal("4.00"));
        var reversedEntry = approveTime(entityId, employeeId, MONDAY, new BigDecimal("2.00"));

        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(TransactionDefinition.ISOLATION_REPEATABLE_READ,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            return invocation.callRealMethod();
        }).when(platform).entityTimeZone(ADMIN, entityId);

        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        outer.executeWithoutResult(status -> {
            var totals = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, TUESDAY);
            assertEquals(TransactionDefinition.ISOLATION_READ_COMMITTED,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            assertEquals(57_600, totals.scheduledSeconds());
            assertEquals(28_800, totals.approvedLeaveScheduledSeconds());
            assertEquals(21_600, totals.approvedWorkedSeconds());
            assertEquals(ZoneId.of("UTC"), totals.timeZone());
            assertEquals(FIXED_INSTANT, totals.generatedAt());

            var page = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 0, 10);
            assertEquals(List.of(employeeId), page.rows().stream()
                    .map(row -> row.employeeId()).toList());
            assertEquals(57_600, page.rows().getFirst().scheduledSeconds());
            assertEquals(28_800, page.rows().getFirst().approvedLeaveScheduledSeconds());
            assertEquals(21_600, page.rows().getFirst().approvedWorkedSeconds());
            assertEquals(FIXED_INSTANT, page.generatedAt());
            assertFalse(page.hasNext());
            assertEquals(TransactionDefinition.ISOLATION_READ_COMMITTED,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
        });

        workforce.reverseApprovedTimeEntry(ADMIN, entityId, reversedEntry.id(),
                "Fictional duplicate time entry", "utilization-reversal-" + UUID.randomUUID());
        var afterReversal = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, TUESDAY);
        assertEquals(14_400, afterReversal.approvedWorkedSeconds());
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == reversedEntry.id()).findFirst().orElseThrow().status());
    }

    @Test
    void clipsCrossMidnightShiftsAndExcludesBothExclusiveBoundariesAndCancelledShifts() {
        long entityId = newEntity();
        platform.setEntityTimeZone(ADMIN, entityId, "Europe/Paris");
        long crossingEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, crossingEmployee,
                LocalDateTime.of(MONDAY.minusDays(1), java.time.LocalTime.of(22, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(2, 0)));
        workforce.scheduleShift(ADMIN, entityId, crossingEmployee,
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(22, 0)),
                LocalDateTime.of(TUESDAY, java.time.LocalTime.of(2, 0)));
        long endingAtStart = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, endingAtStart,
                LocalDateTime.of(MONDAY.minusDays(1), java.time.LocalTime.of(20, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.MIDNIGHT));
        long startingAtEnd = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, startingAtEnd,
                LocalDateTime.of(TUESDAY, java.time.LocalTime.MIDNIGHT),
                LocalDateTime.of(TUESDAY, java.time.LocalTime.of(4, 0)));
        approveTime(entityId, crossingEmployee, MONDAY, new BigDecimal("3.00"));

        var oneDay = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, MONDAY);
        assertEquals(14_400, oneDay.scheduledSeconds());
        assertEquals(10_800, oneDay.approvedWorkedSeconds());
        assertEquals(ZoneId.of("Europe/Paris"), oneDay.timeZone());

        long cancelledEmployee = employee(entityId);
        var cancelled = workforce.scheduleShift(ADMIN, entityId, cancelledEmployee,
                LocalDateTime.of(2028, 12, 20, 8, 0), LocalDateTime.of(2028, 12, 20, 16, 0));
        workforce.cancelShift(ADMIN, entityId, cancelled.id(), "Fictional schedule change");
        long scheduledEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, scheduledEmployee,
                LocalDateTime.of(2028, 12, 20, 8, 0), LocalDateTime.of(2028, 12, 20, 16, 0));
        var currentShifts = workforce.workforceUtilizationTotals(ADMIN, entityId,
                LocalDate.of(2028, 12, 20), LocalDate.of(2028, 12, 20));
        assertEquals(28_800, currentShifts.scheduledSeconds());
    }

    @Test
    void onlyApprovedWeekdayLeaveSubtractsScheduledSecondsAndOverlappingLeaveIsCountedOnce() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        LocalDate wednesday = MONDAY.plusDays(2);
        LocalDate friday = MONDAY.plusDays(4);
        LocalDate saturday = MONDAY.plusDays(5);
        for (LocalDate day : List.of(MONDAY, TUESDAY, wednesday)) {
            workforce.scheduleShift(ADMIN, entityId, employeeId,
                    LocalDateTime.of(day, java.time.LocalTime.of(9, 0)),
                    LocalDateTime.of(day, java.time.LocalTime.of(17, 0)));
        }
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(saturday, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(saturday, java.time.LocalTime.of(13, 0)));

        workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"), MONDAY, MONDAY,
                "Fictional pending leave", "utilization-pending-" + UUID.randomUUID());
        var approved = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"), TUESDAY, TUESDAY,
                "Fictional approved leave", "utilization-approved-" + UUID.randomUUID());
        workforce.decideLeave(ADMIN, entityId, approved.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");
        var rejected = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"), wednesday, wednesday,
                "Fictional rejected leave", "utilization-rejected-" + UUID.randomUUID());
        workforce.decideLeave(ADMIN, entityId, rejected.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional leave rejected");
        var weekend = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"), friday, saturday,
                "Fictional Friday and weekend leave", "utilization-weekend-" + UUID.randomUUID());
        workforce.decideLeave(ADMIN, entityId, weekend.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional weekend boundary approved");
        insertDuplicateApprovedLeave(entityId, employeeId, TUESDAY);

        var totals = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, saturday);
        assertEquals(100_800, totals.scheduledSeconds());
        assertEquals(28_800, totals.approvedLeaveScheduledSeconds());
    }

    @Test
    void employeePagesAreStableBoundedAndEntityScopedAndBothReadsRequireAdministrator() {
        long entityId = newEntity();
        platform.setEntityTimeZone(ADMIN, entityId, "Europe/Paris");
        long first = employee(entityId);
        long second = employee(entityId);
        long third = employee(entityId);
        long otherEntity = newEntity();
        long foreignEmployee = employee(otherEntity);
        workforce.scheduleShift(ADMIN, entityId, second,
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(10, 0)));
        workforce.scheduleShift(ADMIN, otherEntity, foreignEmployee,
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(17, 0)));
        List<Long> stableIds = workforce.employees(ADMIN, entityId).stream()
                .map(employee -> employee.id()).toList();

        var firstPage = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, 0, 2);
        var secondPage = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, 1, 2);
        assertEquals(List.of(first, second), stableIds.subList(0, 2));
        assertEquals(List.of(first, second), firstPage.rows().stream()
                .map(row -> row.employeeId()).toList());
        assertEquals(List.of(third), secondPage.rows().stream().map(row -> row.employeeId()).toList());
        assertTrue(firstPage.hasNext());
        assertFalse(secondPage.hasNext());
        assertEquals(2, firstPage.size());
        assertEquals(0, firstPage.page());
        assertEquals(ZoneId.of("Europe/Paris"), firstPage.timeZone());
        assertEquals(3_600, firstPage.rows().get(1).scheduledSeconds());

        var totals = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, MONDAY);
        assertEquals(3_600, totals.scheduledSeconds());
        assertEquals(0, totals.approvedWorkedSeconds());
        assertThrows(SecurityException.class,
                () -> workforce.workforceUtilizationTotals(VIEWER, entityId, MONDAY, MONDAY));
        assertThrows(SecurityException.class,
                () -> workforce.workforceUtilizationEmployeePage(VIEWER, entityId, MONDAY, MONDAY, 0, 10));
        assertThrows(SecurityException.class,
                () -> workforce.workforceUtilizationTotals(null, entityId, MONDAY, MONDAY));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, Long.MAX_VALUE, MONDAY, MONDAY));

        long emptyEntity = newEntity();
        var emptyTotals = workforce.workforceUtilizationTotals(ADMIN, emptyEntity, MONDAY, MONDAY);
        var emptyPage = workforce.workforceUtilizationEmployeePage(ADMIN, emptyEntity, MONDAY, MONDAY, 0, 100);
        assertEquals(0, emptyTotals.scheduledSeconds());
        assertEquals(0, emptyTotals.approvedLeaveScheduledSeconds());
        assertEquals(0, emptyTotals.approvedWorkedSeconds());
        assertTrue(emptyPage.rows().isEmpty());
        assertFalse(emptyPage.hasNext());
    }

    @Test
    void rejectsInvalidDatesPagingAndOverlappingSourceIntervals() {
        long entityId = newEntity();
        long employeeId = employee(entityId);
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, null, MONDAY));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, null));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, TUESDAY, MONDAY));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, LocalDate.MAX, LocalDate.MAX));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, 0, 101));

        long fractionalEmployee = employee(entityId);
        insertShift(entityId, fractionalEmployee,
                LocalDateTime.of(MONDAY, LocalTime.of(9, 0, 0, 500_000_000)),
                LocalDateTime.of(MONDAY, LocalTime.of(10, 0, 0, 500_000_000)));
        assertThrows(IllegalStateException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, MONDAY));

        insertShift(entityId, employeeId, LocalDateTime.of(MONDAY, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(13, 0)));
        insertShift(entityId, employeeId, LocalDateTime.of(MONDAY, java.time.LocalTime.of(12, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(17, 0)));
        IllegalStateException totalsFailure = assertThrows(IllegalStateException.class,
                () -> workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, MONDAY));
        assertTrue(totalsFailure.getMessage().contains("Overlapping"));
        assertThrows(IllegalStateException.class,
                () -> workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, MONDAY, 0, 10));
    }

    private long employee(long entityId) {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional utilization team");
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional utilization employee", new BigDecimal("20.0000"), 20);
    }

    private org.kitchensink.erp.workforce.api.WorkforceTimeEntry approveTime(
            long entityId, long employeeId, LocalDate workDate, BigDecimal hours) {
        var entry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), workDate, hours,
                null, null, "utilization-time-" + UUID.randomUUID());
        return workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");
    }

    private void insertDuplicateApprovedLeave(long entityId, long employeeId, LocalDate date) {
        jdbc.update("""
                INSERT INTO workforce_leave_request (entity_id, employee_id, reference, starts_on, ends_on,
                    leave_days, reason, status, decided_by, decision_note, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, 1, ?, 'APPROVED', 'admin', ?, ?, 'admin', ?)
                """, entityId, employeeId, reference("LEAVE"), date, date, "Fictional duplicate approved leave",
                "Fictional duplicate approval", "utilization-duplicate-" + UUID.randomUUID(), FIXED_OFFSET);
    }

    private void insertShift(long entityId, long employeeId, LocalDateTime startsAt, LocalDateTime endsAt) {
        jdbc.update("""
                INSERT INTO workforce_shift (entity_id, employee_id, starts_at, ends_at, status, created_by, created_at)
                VALUES (?, ?, ?, ?, 'SCHEDULED', 'admin', ?)
                """, entityId, employeeId, startsAt, endsAt, FIXED_OFFSET);
    }

    private long newEntity() {
        String code = "WU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional utilization test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}