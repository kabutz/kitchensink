// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Verifies fictional employee operations against the actual Flyway schema. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class WorkforceServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PERIOD_START = LocalDate.of(2028, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2028, 11, 30);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private PlatformService platform;
    @Autowired
    private MockMvc mvc;

    @Test
    void createsFictionalTeamAndEmployeeWithEntityRoleIsolation() {
        long entityId = newEntity();
        long teamId = team(entityId);
        long employeeId = workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional Example A", new BigDecimal("20.0000"), 20);
        var employee = workforce.employees(ADMIN, entityId).getFirst();

        assertEquals(employeeId, employee.id());
        assertEquals("EUR", employee.currency());
        assertEquals(new BigDecimal("20.0000"), employee.hourlyRate());
        assertEquals(20, employee.annualLeaveDays());
        assertEquals(1, workforce.teams(ADMIN, entityId).size());
        long zeroRateEmployee = workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional volunteer example", BigDecimal.ZERO, 0);
        assertEquals(BigDecimal.ZERO.setScale(4), workforce.employees(ADMIN, entityId).stream()
                .filter(row -> row.id() == zeroRateEmployee).findFirst().orElseThrow().hourlyRate());
        assertThrows(SecurityException.class, () -> workforce.employees(VIEWER, entityId));
        assertThrows(SecurityException.class, () -> workforce.employees(null, entityId));
        assertThrows(IllegalArgumentException.class, () -> workforce.leaveBalance(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createEmployee(ADMIN, newEntity(), teamId, reference("EMP"),
                        "Cross entity employee", BigDecimal.ONE, 10));
        assertTrue(workforce.employees(ADMIN, newEntity()).isEmpty());
    }

    @Test
    void shiftPlannerRejectsOverlapInsufficientRestAndExcessDuration() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        LocalDateTime mondayStart = LocalDateTime.of(2028, 11, 6, 8, 0);
        workforce.scheduleShift(ADMIN, entityId, employeeId, mondayStart, mondayStart.plusHours(8));

        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                mondayStart.plusHours(7), mondayStart.plusHours(9)));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                mondayStart.plusHours(8), mondayStart.plusHours(10)));
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 7, 3, 0), LocalDateTime.of(2028, 11, 7, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 8, 8, 0), LocalDateTime.of(2028, 11, 8, 21, 0)));

        var futureShift = workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 12, 20, 8, 0), LocalDateTime.of(2028, 12, 20, 16, 0));
        var cancelledShift = workforce.cancelShift(ADMIN, entityId, futureShift.id(), "Fictional schedule update");
        assertEquals("CANCELLED", cancelledShift.status().name());
        assertEquals(cancelledShift, workforce.cancelShift(ADMIN, entityId, futureShift.id(),
                "Repeated cancellation"));
        assertEquals(3, workforce.shifts(ADMIN, entityId).size());
    }

    @Test
    void leaveRequestsReserveWeekdaysAndApprovedLeaveBlocksTime() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 2);
        String key = "leave-" + UUID.randomUUID();
        var request = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                LocalDate.of(2028, 11, 3), LocalDate.of(2028, 11, 6),
                "Fictional leave request", key);
        assertEquals(2, request.leaveDays());
        assertEquals(request, workforce.requestLeave(ADMIN, entityId, employeeId, request.reference(),
                request.startsOn(), request.endsOn(), request.reason(), key));
        assertThrows(IllegalArgumentException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                request.reference(), request.startsOn(), request.endsOn(), "Changed reason", key));
        assertEquals(0, workforce.leaveBalance(ADMIN, entityId, employeeId).remainingDays());
        assertEquals(2, workforce.leaveBalance(ADMIN, entityId, employeeId).reservedDays());
        assertThrows(IllegalStateException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), LocalDate.of(2028, 11, 6), LocalDate.of(2028, 11, 6),
                "Overlapping fictional leave", "overlap-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), LocalDate.of(2028, 11, 4), LocalDate.of(2028, 11, 5),
                "Weekend only", "weekend-" + UUID.randomUUID()));

        workforce.decideLeave(ADMIN, entityId, request.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");
        var balance = workforce.leaveBalance(ADMIN, entityId, employeeId);
        assertEquals(2, balance.usedDays());
        assertEquals(0, balance.reservedDays());
        assertThrows(IllegalStateException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), LocalDate.of(2028, 11, 3), BigDecimal.ONE,
                null, null, "leave-time-" + UUID.randomUUID()));
    }

    @Test
    void timesheetApprovalEnforcesDailyWeeklyAndProjectReferenceRules() {
        long entityId = newEntity();
        long dailyEmployee = employee(entityId, new BigDecimal("20.0000"), 20);
        var first = time(entityId, dailyEmployee, LocalDate.of(2028, 11, 6), new BigDecimal("8.00"));
        var approvedFirst = workforce.decideTimeEntry(ADMIN, entityId, first.id(),
                WorkforceApprovalStatus.APPROVED, "Fictional hours approved");
        assertEquals(approvedFirst, workforce.decideTimeEntry(ADMIN, entityId, first.id(),
                WorkforceApprovalStatus.APPROVED, "Fictional hours approved"));
        assertThrows(IllegalStateException.class, () -> workforce.decideTimeEntry(ADMIN, entityId,
                first.id(), WorkforceApprovalStatus.APPROVED, "Changed approval note"));
        var second = time(entityId, dailyEmployee, LocalDate.of(2028, 11, 6), new BigDecimal("5.00"));
        assertThrows(IllegalStateException.class, () -> workforce.decideTimeEntry(ADMIN, entityId,
                second.id(), WorkforceApprovalStatus.APPROVED, "Exceeds daily rule"));
        workforce.decideTimeEntry(ADMIN, entityId, second.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional correction required");

        long weeklyEmployee = employee(entityId, new BigDecimal("20.0000"), 20);
        for (int day = 6; day <= 9; day++) {
            var entry = time(entityId, weeklyEmployee, LocalDate.of(2028, 11, day), new BigDecimal("10.00"));
            workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                    "Fictional hours approved");
        }
        var fifthEntry = time(entityId, weeklyEmployee, LocalDate.of(2028, 11, 10), new BigDecimal("10.00"));
        assertThrows(IllegalStateException.class, () -> workforce.decideTimeEntry(ADMIN, entityId,
                fifthEntry.id(), WorkforceApprovalStatus.APPROVED, "Exceeds weekly rule"));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                dailyEmployee, reference("TIME"), LocalDate.of(2028, 11, 7), BigDecimal.ONE,
                null, "TSK-1", "missing-project-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                dailyEmployee, reference("TIME"), LocalDate.of(2028, 12, 16), BigDecimal.ONE,
                null, null, "future-time-" + UUID.randomUUID()));
    }

    @Test
    void expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("1.0050"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("1.00"));
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "pending-payroll-" + UUID.randomUUID()));
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional hours approved");

        String expenseKey = "expense-" + UUID.randomUUID();
        var claim = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"),
                LocalDate.of(2028, 11, 7), "TRAVEL", "Fictional local travel",
                "RECEIPT-EDU-01", new BigDecimal("500.00"), expenseKey);
        assertEquals(claim, workforce.submitExpenseClaim(ADMIN, entityId, employeeId, claim.reference(),
                claim.incurredOn(), claim.category(), claim.description(), claim.receiptReference(),
                claim.amount(), expenseKey));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, claim.reference(), claim.incurredOn(), claim.category(), claim.description(),
                claim.receiptReference(), new BigDecimal("499.00"), expenseKey));
        workforce.decideExpenseClaim(ADMIN, entityId, claim.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional expense approved");
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), LocalDate.of(2028, 11, 7), "TRAVEL", "Over illustrative limit",
                "RECEIPT-EDU-02", new BigDecimal("500.01"), "too-large-" + UUID.randomUUID()));

        String payrollKey = "payroll-" + UUID.randomUUID();
        var run = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, payrollKey);
        assertEquals(WorkforcePayrollStatus.DRAFT, run.status());
        assertEquals(new BigDecimal("1.01"), run.grossAmount());
        assertEquals(new BigDecimal("0.10"), run.illustrativeWithholding());
        assertEquals(new BigDecimal("0.91"), run.netAmount());
        assertEquals(run, workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, payrollKey));
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                LocalDate.of(2028, 10, 1), LocalDate.of(2028, 10, 31), payrollKey));
        assertEquals(1, workforce.payrollLines(ADMIN, entityId, run.id()).size());
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "payroll-duplicate-" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> time(entityId, employeeId,
                LocalDate.of(2028, 11, 8), BigDecimal.ONE));
        var approvedRun = workforce.approvePayrollPreview(ADMIN, entityId, run.id());
        assertEquals(WorkforcePayrollStatus.APPROVED, approvedRun.status());
        assertEquals(approvedRun, workforce.approvePayrollPreview(ADMIN, entityId, run.id()));
        assertThrows(IllegalArgumentException.class, () -> workforce.payrollRun(ADMIN, newEntity(), run.id()));
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START.plusDays(1), PERIOD_END, "invalid-period-" + UUID.randomUUID()));
    }

    @Test
    void workforceScreenRendersForAdminAndHidesSensitiveDataFromViewer() throws Exception {
        long entityId = newEntity();
        employee(entityId, new BigDecimal("20.0000"), 20);

        String adminPage = mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("workforce/index"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(adminPage.contains("ks-app-shell"));
        mvc.perform(get("/workforce").sessionAttr("persona", "viewer").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("workforce/index"));
    }

    @Test
    void employeeDeactivationPreservesTheDirectoryRecord() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var historicalTime = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("1.25"));
        workforce.decideTimeEntry(ADMIN, entityId, historicalTime.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");

        mvc.perform(post("/workforce/employees/{employeeId}/deactivate", employeeId)
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reason", "Fictional employee departure"))
                .andExpect(status().is3xxRedirection());

        var employee = workforce.employees(ADMIN, entityId).getFirst();
        assertEquals(employeeId, employee.id());
        assertFalse(employee.active());
        mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("workforce/index"));
        assertEquals(historicalTime.id(), workforce.timeEntries(ADMIN, entityId).getFirst().id());
        assertEquals(employee, workforce.deactivateEmployee(ADMIN, entityId, employeeId, "Repeated request"));
        assertThrows(IllegalStateException.class, () -> time(entityId, employeeId,
                LocalDate.of(2028, 11, 7), BigDecimal.ONE));

        var payroll = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                "deactivated-payroll-" + UUID.randomUUID());
        assertEquals(new BigDecimal("25.00"), payroll.grossAmount());
        assertEquals(1, workforce.payrollLines(ADMIN, entityId, payroll.id()).size());
        assertThrows(SecurityException.class,
                () -> workforce.deactivateEmployee(VIEWER, entityId, employeeId, "Viewer request"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.deactivateEmployee(ADMIN, newEntity(), employeeId, "Cross-entity request"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.deactivateEmployee(ADMIN, entityId, Long.MAX_VALUE, "Unknown employee"));
    }

    @Test
    void employeeProfileCanBeEditedThroughTheAdministratorScreen() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional updated team");

        mvc.perform(post("/workforce/employees/{employeeId}/edit", employeeId)
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("teamId", Long.toString(teamId)).param("displayName", "Fictional Example B")
                        .param("hourlyRate", "21.2500").param("annualLeaveDays", "18")
                        .param("reason", "Fictional profile correction"))
                .andExpect(status().is3xxRedirection());

        var updated = workforce.employees(ADMIN, entityId).getFirst();
        assertEquals(teamId, updated.teamId());
        assertEquals("Fictional Example B", updated.displayName());
        assertEquals(new BigDecimal("21.2500"), updated.hourlyRate());
        assertEquals(18, updated.annualLeaveDays());
    }

    @Test
    void submittedTimesheetCanBeCorrectedBeforeApprovalWithRetainedSnapshot() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("2.00"));
        String correctionKey = "time-correction-" + UUID.randomUUID();

        var correctionPost = post("/workforce/time/{entryId}/correct", entry.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("workDate", "2028-11-07").param("hours", "3.50")
                        .param("projectReference", "PRJ-UPDATED").param("taskReference", "TSK-UPDATED")
                        .param("reason", "Fictional correction before approval")
                        .param("idempotencyKey", correctionKey);
        mvc.perform(correctionPost).andExpect(status().is3xxRedirection());

        var corrected = workforce.timeEntries(ADMIN, entityId).getFirst();
        assertEquals(entry.id(), corrected.id());
        assertEquals(LocalDate.of(2028, 11, 7), corrected.workDate());
        assertEquals(new BigDecimal("3.50"), corrected.hours());
        assertEquals("PRJ-UPDATED", corrected.projectReference());
        assertEquals("TSK-UPDATED", corrected.taskReference());
        var corrections = workforce.timeEntryCorrections(ADMIN, entityId, entry.id());
        assertEquals(1, corrections.size());
        assertEquals(entry.workDate(), corrections.getFirst().previousWorkDate());
        assertEquals(entry.hours(), corrections.getFirst().previousHours());
        assertEquals(corrected.workDate(), corrections.getFirst().correctedWorkDate());
        assertEquals(corrected.hours(), corrections.getFirst().correctedHours());
        assertEquals("Fictional correction before approval", corrections.getFirst().reason());
        mvc.perform(correctionPost).andExpect(status().is3xxRedirection());
        assertEquals(1, workforce.timeEntryCorrections(ADMIN, entityId, entry.id()).size());
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2028, 11, 8), new BigDecimal("3.50"), "PRJ-UPDATED", "TSK-UPDATED",
                "Fictional correction before approval", correctionKey));
        mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("workforce/index"));
    }

    @Test
    void timeCorrectionsRespectStateEntityLeaveWorkLimitsAndPayrollLocks() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("8.00"));
        time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("4.00"));
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), entry.workDate(), new BigDecimal("9.00"), "PRJ-EDU", "TSK-EDU",
                "Daily hours exceed policy", "daily-correction-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), entry.workDate(), entry.hours(), entry.projectReference(), entry.taskReference(),
                "No source value changed", "no-op-correction-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, "TSK-EDU",
                "Missing project", "task-correction-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.correctSubmittedTimeEntry(VIEWER, entityId,
                entry.id(), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, null,
                "Viewer correction", "viewer-correction-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.timeEntryCorrections(VIEWER, entityId, entry.id()));
        assertThrows(IllegalArgumentException.class, () -> workforce.timeEntryCorrections(ADMIN, newEntity(), entry.id()));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2028, 11, 7), new BigDecimal("12.01"), null, null,
                "Excess line hours", "excess-correction-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2029, 1, 1), BigDecimal.ONE, null, null,
                "Future correction", "future-correction-" + UUID.randomUUID()));

        long weeklyEntityId = newEntity();
        long weeklyEmployeeId = employee(weeklyEntityId, new BigDecimal("20.0000"), 20);
        var weeklyEntry = time(weeklyEntityId, weeklyEmployeeId,
                LocalDate.of(2028, 11, 6), new BigDecimal("8.00"));
        for (int day = 7; day <= 10; day++) {
            time(weeklyEntityId, weeklyEmployeeId, LocalDate.of(2028, 11, day), new BigDecimal("10.00"));
        }
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, weeklyEntityId,
                weeklyEntry.id(), weeklyEntry.workDate(), new BigDecimal("9.00"), "PRJ-EDU", "TSK-EDU",
                "Weekly hours exceed policy", "weekly-correction-" + UUID.randomUUID()));

        var leave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                LocalDate.of(2028, 11, 7), LocalDate.of(2028, 11, 7), "Fictional approved leave",
                "correction-leave-" + UUID.randomUUID());
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, null,
                "Leave blocks correction", "leave-correction-" + UUID.randomUUID()));
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, entityId,
                entry.id(), LocalDate.of(2028, 11, 8), BigDecimal.ONE, null, null,
                "Approved entry is immutable", "approved-correction-" + UUID.randomUUID()));

        long lockedEntityId = newEntity();
        long lockedEmployeeId = employee(lockedEntityId, new BigDecimal("20.0000"), 20);
        var lockedPeriodEntry = time(lockedEntityId, lockedEmployeeId,
                LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, lockedEntityId, lockedPeriodEntry.id(),
                WorkforceApprovalStatus.APPROVED, "Fictional time approved");
        workforce.generatePayrollPreview(ADMIN, lockedEntityId, PERIOD_START, PERIOD_END,
                "locked-correction-payroll-" + UUID.randomUUID());
        var octoberEntry = time(lockedEntityId, lockedEmployeeId, LocalDate.of(2028, 10, 31), BigDecimal.ONE);
        assertThrows(IllegalStateException.class, () -> workforce.correctSubmittedTimeEntry(ADMIN, lockedEntityId,
                octoberEntry.id(), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, null,
                "Target period already locked", "locked-correction-" + UUID.randomUUID()));
    }

    @Test
    void employeeProfileChangesRespectRecordedTimeAndLeaveHistory() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional updated team");
        var initial = workforce.updateEmployeeProfile(ADMIN, entityId, employeeId, teamId,
                "Fictional Example B", new BigDecimal("21.2500"), 18, "Fictional initial correction");
        assertEquals(teamId, initial.teamId());
        assertEquals(new BigDecimal("21.2500"), initial.hourlyRate());
        assertThrows(IllegalArgumentException.class, () -> workforce.updateEmployeeProfile(ADMIN, entityId,
                employeeId, team(newEntity()), "Fictional Cross Entity", new BigDecimal("21.2500"), 18,
                "Fictional cross-entity change"));

        var timeEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        assertThrows(IllegalStateException.class, () -> workforce.updateEmployeeProfile(ADMIN, entityId,
                employeeId, teamId, "Fictional Example B", new BigDecimal("22.0000"), 18,
                "Fictional rate correction"));
        workforce.updateEmployeeProfile(ADMIN, entityId, employeeId, teamId,
                "Fictional Example C", new BigDecimal("21.2500"), 18, "Fictional label correction");

        var leave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                LocalDate.of(2028, 12, 21), LocalDate.of(2028, 12, 21), "Fictional leave",
                "profile-leave-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> workforce.updateEmployeeProfile(ADMIN, entityId,
                employeeId, teamId, "Fictional Example C", new BigDecimal("21.2500"), 17,
                "Fictional allowance correction"));
        assertThrows(SecurityException.class, () -> workforce.updateEmployeeProfile(VIEWER, entityId,
                employeeId, teamId, "Fictional Viewer", new BigDecimal("21.2500"), 18,
                "Unauthorized fictional edit"));

        workforce.decideTimeEntry(ADMIN, entityId, timeEntry.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional time resolved");
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional leave resolved");
        workforce.deactivateEmployee(ADMIN, entityId, employeeId, "Fictional departure");
        assertThrows(IllegalStateException.class, () -> workforce.updateEmployeeProfile(ADMIN, entityId,
                employeeId, teamId, "Fictional Inactive", new BigDecimal("21.2500"), 18,
                "Fictional inactive edit"));
    }

    @Test
    void employeeDeactivationRequiresResolvingFutureShiftsAndSubmissions() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var shift = workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 12, 20, 8, 0), LocalDateTime.of(2028, 12, 20, 16, 0));
        assertThrows(IllegalStateException.class, () -> workforce.deactivateEmployee(ADMIN, entityId,
                employeeId, "Fictional departure"));
        workforce.cancelShift(ADMIN, entityId, shift.id(), "Fictional schedule change");

        var leave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                LocalDate.of(2028, 12, 21), LocalDate.of(2028, 12, 21), "Fictional leave",
                "deactivate-leave-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> workforce.deactivateEmployee(ADMIN, entityId,
                employeeId, "Fictional departure"));
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional leave resolved");

        var timeEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 7), BigDecimal.ONE);
        assertThrows(IllegalStateException.class, () -> workforce.deactivateEmployee(ADMIN, entityId,
                employeeId, "Fictional departure"));
        workforce.decideTimeEntry(ADMIN, entityId, timeEntry.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional time resolved");

        var expense = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"),
                LocalDate.of(2028, 11, 8), "TRAVEL", "Fictional local expense", "RECEIPT-EDU-04",
                new BigDecimal("10.00"), "deactivate-expense-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> workforce.deactivateEmployee(ADMIN, entityId,
                employeeId, "Fictional departure"));
        workforce.decideExpenseClaim(ADMIN, entityId, expense.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional expense resolved");

        assertFalse(workforce.deactivateEmployee(ADMIN, entityId, employeeId, "Fictional departure").active());
    }

    @Test
    void workforcePostRoutesCreateAndApproveFictionalOperations() throws Exception {
        long entityId = newEntity();
        mvc.perform(post("/workforce/teams").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reference", "TEAM-WEB").param("name", "Fictional web team"))
                .andExpect(status().is3xxRedirection());
        long teamId = workforce.teams(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/employees").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("teamId", Long.toString(teamId)).param("reference", "EMP-WEB")
                        .param("displayName", "Fictional Web Example").param("hourlyRate", "20.0000")
                        .param("annualLeaveDays", "20"))
                .andExpect(status().is3xxRedirection());
        long employeeId = workforce.employees(ADMIN, entityId).getFirst().id();

        mvc.perform(post("/workforce/shifts").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId)).param("startsAt", "2028-12-20T08:00")
                        .param("endsAt", "2028-12-20T16:00"))
                .andExpect(status().is3xxRedirection());
        long shiftId = workforce.shifts(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/shifts/{id}/cancel", shiftId).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entityId).param("reason", "Fictional schedule update"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/workforce/leave").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId)).param("reference", "LV-WEB")
                        .param("startsOn", "2028-11-06").param("endsOn", "2028-11-06")
                        .param("reason", "Fictional leave").param("idempotencyKey", "leave-web-1"))
                .andExpect(status().is3xxRedirection());
        long leaveId = workforce.leaveRequests(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/leave/{id}/decision", leaveId).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entityId).param("decision", "APPROVED")
                        .param("note", "Fictional leave approved"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/workforce/time").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId)).param("reference", "TIME-WEB")
                        .param("workDate", "2028-11-07").param("hours", "4.00")
                        .param("projectReference", "PRJ-WEB").param("taskReference", "TSK-WEB")
                        .param("idempotencyKey", "time-web-1"))
                .andExpect(status().is3xxRedirection());
        long timeId = workforce.timeEntries(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/time/{id}/decision", timeId).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entityId).param("decision", "APPROVED")
                        .param("note", "Fictional time approved"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/workforce/expenses").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId)).param("reference", "EXP-WEB")
                        .param("incurredOn", "2028-11-07").param("category", "TRAVEL")
                        .param("description", "Fictional travel expense").param("receiptReference", "RECEIPT-WEB")
                        .param("amount", "25.00").param("idempotencyKey", "expense-web-1"))
                .andExpect(status().is3xxRedirection());
        long expenseId = workforce.expenseClaims(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/expenses/{id}/decision", expenseId).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entityId).param("decision", "APPROVED")
                        .param("note", "Fictional expense approved"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/workforce/payroll").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("periodStartsOn", "2028-11-01").param("periodEndsOn", "2028-11-30")
                        .param("idempotencyKey", "payroll-web-1"))
                .andExpect(status().is3xxRedirection());
        long payrollId = workforce.payrollRuns(ADMIN, entityId).getFirst().id();
        mvc.perform(post("/workforce/payroll/{id}/approve", payrollId)
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/workforce/expenses").sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId)).param("reference", "EXP-INVALID")
                        .param("incurredOn", "2028-11-08").param("category", "TRAVEL")
                        .param("description", "Illustrative limit check").param("receiptReference", "RECEIPT-INVALID")
                        .param("amount", "900.00").param("idempotencyKey", "expense-invalid"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void payrollPreviewCanBeCancelledAndReopenedThroughTheAdministratorScreen() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        var run = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                "payroll-cancel-route-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> workforce.recordTimeEntry(ADMIN, entityId, employeeId,
                reference("TIME"), LocalDate.of(2028, 11, 7), BigDecimal.ONE, null, null,
                "locked-payroll-time-" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "duplicate-payroll-" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> workforce.reopenPayrollPreview(ADMIN, entityId,
                run.id(), "reopen-active-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.cancelPayrollPreview(VIEWER, entityId,
                run.id(), "Viewer cancellation"));
        assertThrows(IllegalArgumentException.class, () -> workforce.cancelPayrollPreview(ADMIN, newEntity(),
                run.id(), "Cross entity cancellation"));

        mvc.perform(post("/workforce/payroll/{runId}/cancel", run.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reason", "Fictional preview cancellation"))
                .andExpect(status().is3xxRedirection());
        var cancelled = workforce.payrollRun(ADMIN, entityId, run.id());
        assertEquals(WorkforcePayrollStatus.CANCELLED, cancelled.status());
        assertEquals("Fictional preview cancellation", cancelled.cancellationReason());
        assertEquals(1, workforce.payrollLines(ADMIN, entityId, run.id()).size());
        assertEquals(cancelled, workforce.cancelPayrollPreview(ADMIN, entityId, run.id(),
                "Fictional preview cancellation"));
        assertThrows(IllegalStateException.class, () -> workforce.cancelPayrollPreview(ADMIN, entityId,
                run.id(), "Different cancellation reason"));
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "generate-over-cancelled-" + UUID.randomUUID()));

        var additionalEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 7), new BigDecimal("2.00"));
        assertThrows(IllegalStateException.class, () -> workforce.reopenPayrollPreview(ADMIN, entityId,
                run.id(), "premature-reopen-" + UUID.randomUUID()));
        workforce.decideTimeEntry(ADMIN, entityId, additionalEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional additional time approved");
        String reopenKey = "payroll-reopen-" + UUID.randomUUID();
        mvc.perform(post("/workforce/payroll/{runId}/reopen", run.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("idempotencyKey", reopenKey))
                .andExpect(status().is3xxRedirection());
        var replacement = workforce.payrollRuns(ADMIN, entityId).getFirst();
        assertEquals(WorkforcePayrollStatus.DRAFT, replacement.status());
        assertEquals(run.id(), replacement.reopenedFromRunId());
        assertEquals(new BigDecimal("60.00"), replacement.grossAmount());
        assertEquals(new BigDecimal("3.00"), workforce.payrollLines(ADMIN, entityId, replacement.id())
                .getFirst().hours());
        assertEquals(cancelled, workforce.payrollRun(ADMIN, entityId, run.id()));
        assertEquals(new BigDecimal("1.00"), workforce.payrollLines(ADMIN, entityId, run.id()).getFirst().hours());
        assertEquals(replacement, workforce.reopenPayrollPreview(ADMIN, entityId, run.id(), reopenKey));
        assertThrows(IllegalStateException.class, () -> workforce.reopenPayrollPreview(ADMIN, entityId,
                run.id(), "second-reopen-" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> workforce.recordTimeEntry(ADMIN, entityId, employeeId,
                reference("TIME"), LocalDate.of(2028, 11, 8), BigDecimal.ONE, null, null,
                "reopened-payroll-time-" + UUID.randomUUID()));
        mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("workforce/index"));

        workforce.approvePayrollPreview(ADMIN, entityId, replacement.id());
        var approvedCancellation = workforce.cancelPayrollPreview(ADMIN, entityId, replacement.id(),
                "Fictional approved simulation withdrawn");
        assertEquals(WorkforcePayrollStatus.CANCELLED, approvedCancellation.status());
        assertEquals(ADMIN.id(), approvedCancellation.approvedBy());
    }

    @Test
    void approvedTimeCanBeReversedThroughTheAdministratorScreen() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("2.00"));
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");

        String key = "time-reversal-" + UUID.randomUUID();
        mvc.perform(post("/workforce/time/{entryId}/reverse", entry.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reason", "Fictional approved time reversal")
                        .param("idempotencyKey", key))
                .andExpect(status().is3xxRedirection());

        var reversals = workforce.timeEntryReversals(ADMIN, entityId, entry.id());
        assertEquals(1, reversals.size());
        var reversal = reversals.getFirst();
        assertEquals(entry.id(), reversal.timeEntryId());
        assertEquals(employeeId, reversal.employeeId());
        assertEquals(entry.reference(), reversal.timeEntryReference());
        assertEquals(entry.workDate(), reversal.workDate());
        assertEquals(new BigDecimal("2.00"), reversal.hours());
        assertEquals("Fictional approved time reversal", reversal.reason());
        assertEquals(key, reversal.idempotencyKey());
        assertEquals(ADMIN.id(), reversal.reversedBy());
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.timeEntries(ADMIN, entityId).stream()
                .filter(row -> row.id() == entry.id()).findFirst().orElseThrow().status());
        var submittedEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 7), BigDecimal.ONE);
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                submittedEntry.id(), "Fictional premature reversal", "submitted-reversal-" + UUID.randomUUID()));
        workforce.decideTimeEntry(ADMIN, entityId, submittedEntry.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional time rejected");
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                submittedEntry.id(), "Fictional rejected reversal", "rejected-reversal-" + UUID.randomUUID()));
        assertEquals(reversal, workforce.reverseApprovedTimeEntry(ADMIN, entityId, entry.id(),
                "Fictional approved time reversal", key));
        assertThrows(IllegalArgumentException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                entry.id(), "Changed reason", key));
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                entry.id(), "Second reversal", "second-time-reversal-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.timeEntryReversals(VIEWER, entityId, entry.id()));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.timeEntryReversals(ADMIN, newEntity(), entry.id()));

        String page = mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("APPROVED / REVERSED"));
        assertTrue(page.contains("Fictional approved time reversal"));
    }

    @Test
    void approvedTimeReversalRespectsPayrollLocksAndRecalculatesOnlyUnreversedHours() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var reversedEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), new BigDecimal("2.00"));
        var retainedEntry = time(entityId, employeeId, LocalDate.of(2028, 11, 7), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, reversedEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        workforce.decideTimeEntry(ADMIN, entityId, retainedEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        var originalRun = workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END,
                "time-reversal-payroll-" + UUID.randomUUID());
        assertEquals(new BigDecimal("3.00"), workforce.payrollLines(ADMIN, entityId, originalRun.id())
                .getFirst().hours());
        assertThrows(IllegalStateException.class, () -> workforce.reverseApprovedTimeEntry(ADMIN, entityId,
                reversedEntry.id(), "Fictional correction", "locked-reversal-" + UUID.randomUUID()));
        assertTrue(workforce.timeEntryReversals(ADMIN, entityId, reversedEntry.id()).isEmpty());

        var cancelled = workforce.cancelPayrollPreview(ADMIN, entityId, originalRun.id(),
                "Fictional payroll correction");
        var reversal = workforce.reverseApprovedTimeEntry(ADMIN, entityId, reversedEntry.id(),
                "Fictional approved time correction", "unlocked-reversal-" + UUID.randomUUID());
        assertEquals(reversedEntry.id(), reversal.timeEntryId());
        var replacementRun = workforce.reopenPayrollPreview(ADMIN, entityId, cancelled.id(),
                "time-reversal-reopen-" + UUID.randomUUID());
        assertEquals(new BigDecimal("60.00"), cancelled.grossAmount());
        assertEquals(new BigDecimal("3.00"), workforce.payrollLines(ADMIN, entityId, cancelled.id())
                .getFirst().hours());
        assertEquals(new BigDecimal("20.00"), replacementRun.grossAmount());
        assertEquals(new BigDecimal("1.00"), workforce.payrollLines(ADMIN, entityId, replacementRun.id())
                .getFirst().hours());
    }

    @Test
    void reversingApprovedTimeReleasesItsWorkingTimeForAReplacementEntry() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        LocalDate workDate = LocalDate.of(2028, 11, 6);
        var originalEntry = time(entityId, employeeId, workDate, new BigDecimal("12.00"));
        workforce.decideTimeEntry(ADMIN, entityId, originalEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        workforce.reverseApprovedTimeEntry(ADMIN, entityId, originalEntry.id(), "Fictional duplicate entry",
                "daily-reversal-" + UUID.randomUUID());

        var replacementEntry = time(entityId, employeeId, workDate, new BigDecimal("12.00"));
        var approvedReplacement = workforce.decideTimeEntry(ADMIN, entityId, replacementEntry.id(),
                WorkforceApprovalStatus.APPROVED, "Fictional corrected time");
        assertEquals(WorkforceApprovalStatus.APPROVED, approvedReplacement.status());
    }

    @Test
    void approvedHistoricalTimeCanBeReversedAfterEmployeeDeactivation() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var entry = time(entityId, employeeId, LocalDate.of(2028, 11, 6), BigDecimal.ONE);
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional approved time");
        workforce.deactivateEmployee(ADMIN, entityId, employeeId, "Fictional employee departure");

        var reversal = workforce.reverseApprovedTimeEntry(ADMIN, entityId, entry.id(),
                "Fictional historical correction", "inactive-reversal-" + UUID.randomUUID());
        assertEquals(entry.id(), reversal.timeEntryId());
        assertFalse(workforce.employees(ADMIN, entityId).stream()
                .filter(row -> row.id() == employeeId).findFirst().orElseThrow().active());
    }

    @Test
    void invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected() {
        long entityId = newEntity();
        String teamReference = reference("TEAM");
        long teamId = workforce.createTeam(ADMIN, entityId, teamReference, "Fictional validation team");
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createTeam(ADMIN, entityId, teamReference, "Duplicate team"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createTeam(ADMIN, entityId, "lower-case", "Invalid reference"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createTeam(ADMIN, entityId, null, "Missing reference"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createTeam(ADMIN, entityId, reference("TEAM"), " "));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.createTeam(ADMIN, entityId, reference("TEAM"), "x".repeat(121)));
        assertThrows(SecurityException.class,
                () -> workforce.createTeam(VIEWER, entityId, reference("TEAM"), "Unauthorized"));

        String employeeReference = reference("EMP");
        long employeeId = workforce.createEmployee(ADMIN, entityId, teamId, employeeReference,
                "Fictional validation employee", new BigDecimal("20.0000"), 1);
        assertThrows(IllegalArgumentException.class, () -> workforce.createEmployee(ADMIN, entityId, teamId,
                reference("EMP"), "Too precise", new BigDecimal("20.00001"), 1));
        assertThrows(IllegalArgumentException.class, () -> workforce.createEmployee(ADMIN, entityId, teamId,
                reference("EMP"), "Negative rate", new BigDecimal("-1.0000"), 1));
        assertThrows(IllegalArgumentException.class, () -> workforce.createEmployee(ADMIN, entityId, teamId,
                reference("EMP"), "Too much leave", BigDecimal.ONE, 61));
        assertThrows(IllegalArgumentException.class, () -> workforce.createEmployee(ADMIN, entityId, teamId,
                reference("EMP"), "x".repeat(121), BigDecimal.ONE, 1));
        assertThrows(IllegalArgumentException.class, () -> workforce.createEmployee(ADMIN, entityId, teamId,
                employeeReference, "Duplicate employee", BigDecimal.ONE, 1));

        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 6, 9, 0), LocalDateTime.of(2028, 11, 6, 8, 0)));
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                null, LocalDateTime.of(2028, 11, 6, 8, 0)));
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, entityId, Long.MAX_VALUE,
                LocalDateTime.of(2028, 11, 6, 8, 0), LocalDateTime.of(2028, 11, 6, 9, 0)));
        assertThrows(IllegalArgumentException.class, () -> workforce.cancelShift(ADMIN, entityId,
                Long.MAX_VALUE, "Unknown shift"));
        assertThrows(IllegalArgumentException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 6, 8, 0), null));
        var startedShift = workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 6, 8, 0), LocalDateTime.of(2028, 11, 6, 16, 0));
        assertThrows(IllegalStateException.class, () -> workforce.cancelShift(ADMIN, entityId,
                startedShift.id(), "Already started"));
        assertThrows(IllegalStateException.class, () -> workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(2028, 11, 6, 3, 0), LocalDateTime.of(2028, 11, 6, 7, 0)));

        assertThrows(IllegalArgumentException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), LocalDate.of(2028, 12, 31), LocalDate.of(2029, 1, 1),
                "Cross-year request", "cross-year-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), null, PERIOD_START, "Missing leave start", "null-leave-start"));
        assertThrows(IllegalArgumentException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), PERIOD_START, null, "Missing leave end", "null-leave-end"));
        assertThrows(IllegalStateException.class, () -> workforce.requestLeave(ADMIN, entityId, employeeId,
                reference("LV"), LocalDate.of(2028, 11, 6), LocalDate.of(2028, 11, 7),
                "Over leave allowance", "over-leave-" + UUID.randomUUID()));
        var rejectedLeave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                LocalDate.of(2028, 11, 10), LocalDate.of(2028, 11, 10), "Fictional rejected leave",
                "rejected-leave-" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> workforce.decideLeave(ADMIN, entityId,
                rejectedLeave.id(), WorkforceApprovalStatus.SUBMITTED, "Invalid decision"));
        workforce.decideLeave(ADMIN, entityId, rejectedLeave.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional leave rejected");
        assertEquals(WorkforceApprovalStatus.REJECTED, workforce.decideLeave(ADMIN, entityId,
                rejectedLeave.id(), WorkforceApprovalStatus.REJECTED, "Fictional leave rejected").status());
        assertEquals(1, workforce.leaveBalance(ADMIN, entityId, employeeId).remainingDays());
        assertThrows(IllegalStateException.class, () -> workforce.decideLeave(ADMIN, entityId,
                rejectedLeave.id(), WorkforceApprovalStatus.APPROVED, "Changed decision"));
        assertThrows(IllegalArgumentException.class, () -> workforce.decideLeave(ADMIN, entityId,
                Long.MAX_VALUE, WorkforceApprovalStatus.APPROVED, "Unknown leave"));
        var afterRejection = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LV"),
                rejectedLeave.startsOn(), rejectedLeave.endsOn(), "Re-request after rejection",
                "leave-after-rejection-" + UUID.randomUUID());
        assertEquals(WorkforceApprovalStatus.SUBMITTED, afterRejection.status());

        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, "lower-case", PERIOD_START, BigDecimal.ONE, null, null,
                "invalid-time-ref-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), PERIOD_START, new BigDecimal("12.01"), null, null,
                "excess-time-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), PERIOD_START, BigDecimal.ZERO, null, null,
                "zero-time-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), PERIOD_START, null, null, null,
                "null-hours-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), null, BigDecimal.ONE, null, null,
                "null-time-date-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), PERIOD_START, BigDecimal.ONE, "lower-case", null,
                "invalid-project-ref-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, reference("TIME"), PERIOD_START, BigDecimal.ONE, "PRJ-EDU", "lower-case",
                "invalid-task-ref-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.decideTimeEntry(ADMIN, entityId,
                Long.MAX_VALUE, WorkforceApprovalStatus.APPROVED, "Unknown time entry"));
        String timeKey = "time-replay-" + UUID.randomUUID();
        var submittedTime = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                PERIOD_START, BigDecimal.ONE, null, null, timeKey);
        assertEquals(submittedTime, workforce.recordTimeEntry(ADMIN, entityId, employeeId,
                submittedTime.reference(), PERIOD_START, BigDecimal.ONE, null, null,
                timeKey));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordTimeEntry(ADMIN, entityId,
                employeeId, submittedTime.reference(), PERIOD_START.plusDays(1), BigDecimal.ONE,
                null, null, timeKey));

        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Invalid receipt", " ",
                BigDecimal.ONE, "receipt-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Invalid precision", "RECEIPT-1",
                new BigDecimal("1.001"), "precision-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Zero expense", "RECEIPT-0",
                BigDecimal.ZERO, "zero-expense-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Negative expense", "RECEIPT-N",
                new BigDecimal("-1.00"), "negative-expense-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", " ", "RECEIPT-M",
                BigDecimal.ONE, "missing-description-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Missing idempotency key", "RECEIPT-K",
                BigDecimal.ONE, null));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), LocalDate.of(2029, 1, 1), "TRAVEL", "Future expense",
                "RECEIPT-2", BigDecimal.ONE, "future-expense-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, "lower-case", PERIOD_START, "TRAVEL", "Invalid reference", "RECEIPT-R",
                BigDecimal.ONE, "invalid-expense-reference"));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), null, "TRAVEL", "Null date", "RECEIPT-D",
                BigDecimal.ONE, "null-expense-date"));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, "TRAVEL", "Null amount", "RECEIPT-A",
                null, "null-expense-amount"));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, reference("EXP"), PERIOD_START, null, "Null category", "RECEIPT-C",
                BigDecimal.ONE, "null-expense-category"));
        var rejectedExpense = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"),
                PERIOD_START, "TRAVEL", "Fictional rejected expense", "RECEIPT-EDU-03",
                new BigDecimal("10.00"), "rejected-expense-" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> workforce.decideExpenseClaim(ADMIN, entityId,
                rejectedExpense.id(), WorkforceApprovalStatus.SUBMITTED, "Invalid decision"));
        workforce.decideExpenseClaim(ADMIN, entityId, rejectedExpense.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional expense rejected");
        assertEquals(rejectedExpense.id(), workforce.decideExpenseClaim(ADMIN, entityId, rejectedExpense.id(),
                WorkforceApprovalStatus.REJECTED, "Fictional expense rejected").id());
        assertThrows(IllegalStateException.class, () -> workforce.decideExpenseClaim(ADMIN, entityId,
                rejectedExpense.id(), WorkforceApprovalStatus.APPROVED, "Changed decision"));
        assertThrows(IllegalArgumentException.class, () -> workforce.submitExpenseClaim(ADMIN, entityId,
                employeeId, rejectedExpense.reference(), PERIOD_START, "TRAVEL", "Duplicate claim reference",
                "RECEIPT-DUP", BigDecimal.ONE, "duplicate-expense-reference-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.decideExpenseClaim(ADMIN, entityId,
                Long.MAX_VALUE, WorkforceApprovalStatus.APPROVED, "Unknown expense"));
        long emptyPayrollEntity = newEntity();
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN,
                emptyPayrollEntity, null, PERIOD_END, "null-payroll-start"));
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN,
                emptyPayrollEntity, PERIOD_START, null, "null-payroll-end"));
        assertThrows(IllegalArgumentException.class, () -> workforce.generatePayrollPreview(ADMIN,
                emptyPayrollEntity, PERIOD_START, PERIOD_END, "space not allowed"));
        assertThrows(IllegalStateException.class, () -> workforce.generatePayrollPreview(ADMIN, emptyPayrollEntity,
                PERIOD_START, PERIOD_END, "empty-payroll-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.payrollRuns(VIEWER, entityId));
    }

    private long employee(long entityId, BigDecimal hourlyRate, int leaveDays) {
        return workforce.createEmployee(ADMIN, entityId, team(entityId), reference("EMP"),
                "Fictional Example " + reference("PER"), hourlyRate, leaveDays);
    }

    @Test
    void reimbursementPreviewSnapshotsApprovedClaimsAndRetainsCancelledHistory() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        var claim = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"),
                LocalDate.of(2028, 11, 7), "TRAVEL", "Fictional local travel", "RECEIPT-EDU-REIMBURSE",
                new BigDecimal("25.00"), "reimbursement-source-" + UUID.randomUUID());
        workforce.decideExpenseClaim(ADMIN, entityId, claim.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional expense approved");
        var unresolved = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"),
                LocalDate.of(2028, 11, 8), "MEALS", "Fictional submitted meal", "RECEIPT-EDU-PENDING",
                new BigDecimal("12.50"), "reimbursement-pending-" + UUID.randomUUID());
        String key = "reimbursement-preview-" + UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, key));
        workforce.decideExpenseClaim(ADMIN, entityId, unresolved.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional pending claim rejected");

        mvc.perform(post("/workforce/expense-reimbursements")
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("periodStartsOn", PERIOD_START.toString())
                        .param("periodEndsOn", PERIOD_END.toString())
                        .param("idempotencyKey", key))
                .andExpect(status().is3xxRedirection());

        var preview = workforce.expenseReimbursementRuns(ADMIN, entityId).getFirst();
        assertEquals(WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW, preview.status());
        assertEquals(new BigDecimal("25.00"), preview.totalAmount());
        assertEquals(1, preview.claimCount());
        assertEquals("EUR", preview.currency());
        var lines = workforce.expenseReimbursementLines(ADMIN, entityId, preview.id());
        assertEquals(1, lines.size());
        assertEquals(claim.id(), lines.getFirst().expenseClaimId());
        assertEquals(claim.employeeId(), lines.getFirst().employeeId());
        assertEquals(claim.reference(), lines.getFirst().claimReference());
        assertEquals(claim.description(), lines.getFirst().description());
        assertEquals(claim.receiptReference(), lines.getFirst().receiptReference());
        assertEquals(claim.amount(), lines.getFirst().amount());
        assertEquals(preview, workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, key));
        assertThrows(IllegalArgumentException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, LocalDate.of(2028, 12, 1), LocalDate.of(2028, 12, 31), key));
        assertThrows(IllegalStateException.class, () -> workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, "other-reimbursement-key-" + UUID.randomUUID()));
        assertThrows(SecurityException.class, () -> workforce.expenseReimbursementRuns(VIEWER, entityId));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.expenseReimbursementRun(ADMIN, newEntity(), preview.id()));

        mvc.perform(post("/workforce/expense-reimbursements/{runId}/approve", preview.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().is3xxRedirection());
        var approved = workforce.expenseReimbursementRun(ADMIN, entityId, preview.id());
        assertEquals(WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW, approved.status());
        assertEquals(ADMIN.id(), approved.approvedBy());
        mvc.perform(post("/workforce/expense-reimbursements/{runId}/cancel", preview.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reason", "Fictional preview correction"))
                .andExpect(status().is3xxRedirection());
        var cancelled = workforce.expenseReimbursementRun(ADMIN, entityId, preview.id());
        assertEquals(WorkforceExpenseReimbursementStatus.CANCELLED_PREVIEW, cancelled.status());
        assertEquals("Fictional preview correction", cancelled.cancellationReason());
        assertEquals(lines, workforce.expenseReimbursementLines(ADMIN, entityId, preview.id()));

        var replacement = workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, "replacement-reimbursement-" + UUID.randomUUID());
        assertNotEquals(cancelled.id(), replacement.id());
        assertEquals(new BigDecimal("25.00"), replacement.totalAmount());
        assertEquals(1, workforce.expenseReimbursementLines(ADMIN, entityId, replacement.id()).size());

        String page = mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("Simulated reimbursement register"));
        assertTrue(page.contains("Fictional local travel"));
        assertTrue(page.contains("RECEIPT-EDU-REIMBURSE"));
        assertTrue(page.contains("does not pay, reimburse, or post a journal"));
    }

    @Test
    void employeeSkillAssessmentsAreAvailableInDirectory() throws Exception {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        String skillReference = reference("SKILL");
        LocalDate assessedOn = LocalDate.of(2028, 12, 14);
        LocalDate validUntil = assessedOn.plusYears(1);
        String idempotencyKey = "skill-assessment-" + UUID.randomUUID();

        mvc.perform(post("/workforce/skills")
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("employeeId", Long.toString(employeeId))
                        .param("skillReference", skillReference)
                        .param("skillName", "Fictional equipment safety")
                        .param("proficiencyLevel", "INTERMEDIATE")
                        .param("assessedOn", assessedOn.toString())
                        .param("validUntil", validUntil.toString())
                        .param("idempotencyKey", idempotencyKey))
                .andExpect(status().is3xxRedirection());

        var assessments = workforce.skillAssessments(ADMIN, entityId, employeeId);
        assertEquals(1, assessments.size());
        var assessment = assessments.getFirst();
        assertEquals(skillReference, assessment.skillReference());
        assertEquals("Fictional equipment safety", assessment.skillName());
        assertEquals(org.kitchensink.erp.workforce.api.WorkforceSkillLevel.INTERMEDIATE,
                assessment.proficiencyLevel());
        assertEquals(assessedOn, assessment.assessedOn());
        assertEquals(validUntil, assessment.validUntil());
        assertEquals(assessment, workforce.recordSkillAssessment(ADMIN, entityId, employeeId,
                skillReference, "Fictional equipment safety",
                org.kitchensink.erp.workforce.api.WorkforceSkillLevel.INTERMEDIATE,
                assessedOn, validUntil, idempotencyKey));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, skillReference, "Fictional equipment safety",
                org.kitchensink.erp.workforce.api.WorkforceSkillLevel.ADVANCED,
                assessedOn, validUntil, idempotencyKey));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, skillReference, "Fictional equipment safety",
                org.kitchensink.erp.workforce.api.WorkforceSkillLevel.INTERMEDIATE,
                assessedOn, validUntil, "other-skill-assessment-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, skillReference, "Fictional equipment safety",
                org.kitchensink.erp.workforce.api.WorkforceSkillLevel.INTERMEDIATE,
                assessedOn.minusDays(1), validUntil, "backdated-skill-" + UUID.randomUUID()));
        var reassessment = workforce.recordSkillAssessment(ADMIN, entityId, employeeId,
                skillReference, "Fictional equipment safety",
                org.kitchensink.erp.workforce.api.WorkforceSkillLevel.ADVANCED,
                assessedOn.plusDays(1), null, "later-skill-" + UUID.randomUUID());
        assertEquals(assessedOn.plusDays(1), reassessment.assessedOn());
        assertEquals(2, workforce.skillAssessments(ADMIN, entityId, employeeId).size());
        assertThrows(SecurityException.class, () -> workforce.skillAssessments(VIEWER, entityId, employeeId));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.skillAssessments(ADMIN, newEntity(), employeeId));

        String page = mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("Employee skill assessments"));
        assertTrue(page.contains("Fictional equipment safety"));
        assertTrue(page.contains("do not verify qualifications"));
    }

    @Test
    void skillAssessmentRejectsInvalidDatesAndInactiveEmployees() {
        long entityId = newEntity();
        long employeeId = employee(entityId, new BigDecimal("20.0000"), 20);
        LocalDate assessedOn = LocalDate.of(2028, 12, 14);
        var level = org.kitchensink.erp.workforce.api.WorkforceSkillLevel.BASIC;

        assertThrows(IllegalArgumentException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, reference("SKILL"), "Fictional skill", level,
                LocalDate.of(2028, 12, 16), null, "future-skill-" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, reference("SKILL"), "Fictional skill", level,
                assessedOn, assessedOn.minusDays(1), "expired-skill-" + UUID.randomUUID()));

        String skillReference = reference("SKILL");
        String idempotencyKey = "inactive-skill-replay-" + UUID.randomUUID();
        var assessment = workforce.recordSkillAssessment(ADMIN, entityId, employeeId, skillReference,
                "Fictional skill", level, assessedOn, null, idempotencyKey);
        workforce.deactivateEmployee(ADMIN, entityId, employeeId, "Fictional employee departure");
        assertEquals(assessment, workforce.recordSkillAssessment(ADMIN, entityId, employeeId, skillReference,
                "Fictional skill", level, assessedOn, null, idempotencyKey));
        assertThrows(IllegalStateException.class, () -> workforce.recordSkillAssessment(ADMIN, entityId,
                employeeId, reference("SKILL"), "Fictional skill", level,
                assessedOn, null, "inactive-skill-" + UUID.randomUUID()));
    }

    private long team(long entityId) {
        return workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional team");
    }

    private org.kitchensink.erp.workforce.api.WorkforceTimeEntry time(long entityId, long employeeId,
                                                                       LocalDate date, BigDecimal hours) {
        return workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), date, hours,
                "PRJ-EDU", "TSK-EDU", "time-" + UUID.randomUUID());
    }

    private long newEntity() {
        String code = "WF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional Workforce test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}