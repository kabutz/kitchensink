// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks Workforce utilization reads using only their public service contracts. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_utilization_independent_qa;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.aop.proxy-target-class=false"
})
class WorkforceUtilizationIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate MONDAY = LocalDate.of(2028, 11, 6);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private PlatformService platform;

    @Test
    void handCalculatedSourceTotalsReconcileAcrossPagesAndRemainEntityScoped() {
        long entityId = newEntity("QA-WU-MAIN");
        platform.setEntityTimeZone(ADMIN, entityId, "Europe/Paris");
        long firstEmployee = employee(entityId);
        long secondEmployee = employee(entityId);
        long thirdEmployee = employee(entityId);

        workforce.scheduleShift(ADMIN, entityId, firstEmployee,
                LocalDateTime.of(MONDAY, LocalTime.of(9, 0)), LocalDateTime.of(MONDAY, LocalTime.of(17, 0)));
        workforce.scheduleShift(ADMIN, entityId, firstEmployee,
                LocalDateTime.of(TUESDAY, LocalTime.of(9, 0)), LocalDateTime.of(TUESDAY, LocalTime.of(12, 0)));
        workforce.scheduleShift(ADMIN, entityId, secondEmployee,
                LocalDateTime.of(MONDAY, LocalTime.of(22, 0)), LocalDateTime.of(TUESDAY, LocalTime.of(1, 0)));

        var leave = workforce.requestLeave(ADMIN, entityId, firstEmployee, reference("LEAVE"),
                TUESDAY, TUESDAY, "Fictional approved leave", reference("LEAVE-KEY"));
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");

        var approved = recordTime(entityId, firstEmployee, MONDAY, "2.25");
        var reversed = recordTime(entityId, firstEmployee, MONDAY, "0.75");
        workforce.decideTimeEntry(ADMIN, entityId, approved.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");
        workforce.decideTimeEntry(ADMIN, entityId, reversed.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved before reversal");
        workforce.reverseApprovedTimeEntry(ADMIN, entityId, reversed.id(), "Fictional duplicate entry",
                reference("REVERSAL"));
        var pending = recordTime(entityId, firstEmployee, MONDAY, "1.25");
        var rejected = recordTime(entityId, firstEmployee, MONDAY, "0.50");
        workforce.decideTimeEntry(ADMIN, entityId, rejected.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional time rejected");

        recordApprovedTime(entityId, secondEmployee, MONDAY, "3.25");
        recordApprovedTime(entityId, secondEmployee, TUESDAY, "1.00");
        recordApprovedTime(entityId, thirdEmployee, MONDAY.minusDays(1), "1.00");
        recordApprovedTime(entityId, thirdEmployee, TUESDAY.plusDays(1), "1.00");

        long otherEntityId = newEntity("QA-WU-OTHER");
        long foreignEmployee = employee(otherEntityId);
        workforce.scheduleShift(ADMIN, otherEntityId, foreignEmployee,
                LocalDateTime.of(MONDAY, LocalTime.of(8, 0)), LocalDateTime.of(MONDAY, LocalTime.of(16, 0)));
        recordApprovedTime(otherEntityId, foreignEmployee, MONDAY, "9.00");

        var totals = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, TUESDAY);
        assertEquals(entityId, totals.entityId());
        assertEquals(MONDAY, totals.startsOn());
        assertEquals(TUESDAY, totals.endsOn());
        assertEquals(ZoneId.of("Europe/Paris"), totals.timeZone());
        assertEquals(50_400, totals.scheduledSeconds()); // 14 scheduled hours
        assertEquals(10_800, totals.approvedLeaveScheduledSeconds()); // 3 scheduled weekday hours
        assertEquals(23_400, totals.approvedWorkedSeconds()); // 6.5 approved hours, after reversal
        assertEquals(39_600, totals.scheduledSeconds() - totals.approvedLeaveScheduledSeconds()); // 11 capacity hours

        var firstPage = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 0, 2);
        var secondPage = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 1, 2);
        assertEquals(List.of(firstEmployee, secondEmployee), firstPage.rows().stream()
                .map(row -> row.employeeId()).toList());
        assertEquals(List.of(thirdEmployee), secondPage.rows().stream().map(row -> row.employeeId()).toList());
        assertTrue(firstPage.hasNext());
        assertFalse(secondPage.hasNext());
        assertEquals(50_400, firstPage.rows().stream().mapToLong(row -> row.scheduledSeconds()).sum()
                + secondPage.rows().stream().mapToLong(row -> row.scheduledSeconds()).sum());
        assertEquals(10_800, firstPage.rows().stream().mapToLong(row -> row.approvedLeaveScheduledSeconds()).sum()
                + secondPage.rows().stream().mapToLong(row -> row.approvedLeaveScheduledSeconds()).sum());
        assertEquals(23_400, firstPage.rows().stream().mapToLong(row -> row.approvedWorkedSeconds()).sum()
                + secondPage.rows().stream().mapToLong(row -> row.approvedWorkedSeconds()).sum());
        assertEquals(39_600, firstPage.rows().get(0).scheduledSeconds());
        assertEquals(10_800, firstPage.rows().get(0).approvedLeaveScheduledSeconds());
        assertEquals(8_100, firstPage.rows().get(0).approvedWorkedSeconds());
        assertEquals(10_800, firstPage.rows().get(1).scheduledSeconds());
        assertEquals(15_300, firstPage.rows().get(1).approvedWorkedSeconds());
        assertEquals(0, secondPage.rows().getFirst().approvedWorkedSeconds());

        var otherTotals = workforce.workforceUtilizationTotals(ADMIN, otherEntityId, MONDAY, TUESDAY);
        assertEquals(28_800, otherTotals.scheduledSeconds());
        assertEquals(32_400, otherTotals.approvedWorkedSeconds());
        assertThrows(SecurityException.class,
                () -> workforce.workforceUtilizationTotals(VIEWER, entityId, MONDAY, TUESDAY));
        assertThrows(SecurityException.class,
                () -> workforce.workforceUtilizationEmployeePage(VIEWER, entityId, MONDAY, TUESDAY, 0, 2));
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(entry -> entry.id() == reversed.id()).findFirst().orElseThrow().status());
        assertEquals(WorkforceApprovalStatus.SUBMITTED, pending.status());
    }

    @Test
    void clipsInclusiveLocalDateRangeAtMidnightAndUsesLocalWallClockAcrossDst() {
        LocalDate springForward = LocalDate.of(2028, 3, 26);
        long entityId = newEntity("QA-WU-DST");
        platform.setEntityTimeZone(ADMIN, entityId, "Europe/Paris");

        long springShiftEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, springShiftEmployee,
                LocalDateTime.of(springForward, LocalTime.of(0, 0)), LocalDateTime.of(springForward, LocalTime.of(4, 0)));
        long crossingStartEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, crossingStartEmployee,
                LocalDateTime.of(springForward.minusDays(1), LocalTime.of(22, 0)),
                LocalDateTime.of(springForward, LocalTime.of(1, 30)));
        long crossingEndEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, crossingEndEmployee,
                LocalDateTime.of(springForward, LocalTime.of(22, 0)),
                LocalDateTime.of(springForward.plusDays(1), LocalTime.of(3, 0)));
        long endingAtStartEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, endingAtStartEmployee,
                LocalDateTime.of(springForward.minusDays(1), LocalTime.of(20, 0)),
                LocalDateTime.of(springForward, LocalTime.of(0, 0)));
        long startingAtEndEmployee = employee(entityId);
        workforce.scheduleShift(ADMIN, entityId, startingAtEndEmployee,
                LocalDateTime.of(springForward.plusDays(1), LocalTime.of(0, 0)),
                LocalDateTime.of(springForward.plusDays(1), LocalTime.of(4, 0)));

        var totals = workforce.workforceUtilizationTotals(ADMIN, entityId, springForward, springForward);
        assertEquals(ZoneId.of("Europe/Paris"), totals.timeZone());
        assertEquals(27_000, totals.scheduledSeconds()); // 4 + 1.5 + 2 local wall-clock hours
        assertEquals(0, totals.approvedLeaveScheduledSeconds());
        assertEquals(0, totals.approvedWorkedSeconds());

        var page = workforce.workforceUtilizationEmployeePage(ADMIN, entityId, springForward, springForward, 0, 10);
        assertEquals(totals.scheduledSeconds(), page.rows().stream()
                .mapToLong(row -> row.scheduledSeconds()).sum());
        assertEquals(14_400, page.rows().get(0).scheduledSeconds());
        assertFalse(page.hasNext());
    }

    private long newEntity(String prefix) {
        String code = reference(prefix);
        platform.createLegalEntity(ADMIN, code, "Fictional utilization QA entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private long employee(long entityId) {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional utilization team");
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional utilization employee", new BigDecimal("20.0000"), 20);
    }

    private WorkforceTimeEntry recordTime(long entityId, long employeeId, LocalDate workDate, String hours) {
        return workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), workDate,
                new BigDecimal(hours), null, null, reference("TIME-KEY"));
    }

    private void recordApprovedTime(long entityId, long employeeId, LocalDate workDate, String hours) {
        var entry = recordTime(entityId, employeeId, workDate, hours);
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}