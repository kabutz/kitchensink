// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.web;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementLine;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceEmployee;
import org.kitchensink.erp.workforce.api.WorkforceLeaveBalance;
import org.kitchensink.erp.workforce.api.WorkforcePayrollLine;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceSkillAssessment;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntryCorrection;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntryReversal;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpSession;

/** Server-rendered directory, scheduling, approvals, expenses and simulated payroll operations. */
@Controller
public class WorkforceController {
    private final WorkforceService workforce;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates the Workforce web adapter. */
    public WorkforceController(WorkforceService workforce, PlatformService platform,
                               @Qualifier("workforceClock") Clock clock) {
        this.workforce = workforce;
        this.platform = platform;
        this.clock = clock;
    }

    /** Displays fictional employee operations and non-posting payroll previews. */
    @GetMapping("/workforce")
    public String index(HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        addShell(actor, entityId, session, model);
        if (actor.role() != Actor.Role.ADMIN) {
            model.addAttribute("canManage", false);
            model.addAttribute("error", "Workforce and payroll details are restricted to administrators.");
            model.addAttribute("teams", List.of());
            model.addAttribute("employees", List.of());
            model.addAttribute("leaveBalances", Map.of());
            model.addAttribute("skillAssessments", List.of());
            model.addAttribute("shifts", List.of());
            model.addAttribute("leaveRequests", List.of());
            model.addAttribute("timeEntries", List.of());
            model.addAttribute("expenseClaims", List.of());
            model.addAttribute("expenseReimbursementRuns", List.of());
            model.addAttribute("expenseReimbursementLines", Map.of());
            model.addAttribute("payrollRuns", List.of());
            return "workforce/index";
        }
        List<WorkforceEmployee> employees = workforce.employees(actor, entityId);
        Map<Long, WorkforceLeaveBalance> balances = new HashMap<>();
        List<WorkforceSkillAssessment> skillAssessments = new ArrayList<>();
        for (WorkforceEmployee employee : employees) {
            balances.put(employee.id(), workforce.leaveBalance(actor, entityId, employee.id()));
            skillAssessments.addAll(workforce.skillAssessments(actor, entityId, employee.id()));
        }
        model.addAttribute("teams", workforce.teams(actor, entityId));
        model.addAttribute("employees", employees);
        model.addAttribute("leaveBalances", balances);
        model.addAttribute("skillAssessments", skillAssessments);
        model.addAttribute("shifts", workforce.shifts(actor, entityId));
        model.addAttribute("leaveRequests", workforce.leaveRequests(actor, entityId));
        List<WorkforceTimeEntry> timeEntries = workforce.timeEntries(actor, entityId);
        Map<Long, List<WorkforceTimeEntryCorrection>> timeCorrections = new HashMap<>();
        Map<Long, List<WorkforceTimeEntryReversal>> timeReversals = new HashMap<>();
        for (WorkforceTimeEntry entry : timeEntries) {
            timeCorrections.put(entry.id(), workforce.timeEntryCorrections(actor, entityId, entry.id()));
            timeReversals.put(entry.id(), workforce.timeEntryReversals(actor, entityId, entry.id()));
        }
        model.addAttribute("timeEntries", timeEntries);
        model.addAttribute("timeCorrections", timeCorrections);
        model.addAttribute("timeReversals", timeReversals);
        model.addAttribute("expenseClaims", workforce.expenseClaims(actor, entityId));
        List<WorkforceExpenseReimbursementRun> reimbursementRuns = workforce.expenseReimbursementRuns(actor, entityId);
        Map<Long, List<WorkforceExpenseReimbursementLine>> reimbursementLines = new HashMap<>();
        for (WorkforceExpenseReimbursementRun run : reimbursementRuns) {
            reimbursementLines.put(run.id(), workforce.expenseReimbursementLines(actor, entityId, run.id()));
        }
        model.addAttribute("expenseReimbursementRuns", reimbursementRuns);
        model.addAttribute("expenseReimbursementLines", reimbursementLines);
        List<WorkforcePayrollRun> payrollRuns = workforce.payrollRuns(actor, entityId);
        Map<Long, List<WorkforcePayrollLine>> payrollLines = new HashMap<>();
        for (WorkforcePayrollRun run : payrollRuns) {
            payrollLines.put(run.id(), workforce.payrollLines(actor, entityId, run.id()));
        }
        model.addAttribute("payrollRuns", payrollRuns);
        model.addAttribute("payrollLines", payrollLines);
        model.addAttribute("canManage", true);
        String nonce = UUID.randomUUID().toString();
        model.addAttribute("leaveKey", "leave-" + nonce);
        model.addAttribute("skillAssessmentKey", "skill-assessment-" + nonce);
        model.addAttribute("timeKey", "time-" + nonce);
        model.addAttribute("timeCorrectionNonce", nonce);
        model.addAttribute("timeReversalNonce", nonce);
        model.addAttribute("expenseKey", "expense-" + nonce);
        model.addAttribute("expenseReimbursementKey", "expense-reimbursement-" + nonce);
        model.addAttribute("payrollKey", "payroll-" + nonce);
        model.addAttribute("payrollReopenNonce", nonce);
        LocalDate today = LocalDate.now(clock);
        model.addAttribute("today", today);
        model.addAttribute("payrollStart", today.withDayOfMonth(1));
        model.addAttribute("payrollEnd", today.with(java.time.temporal.TemporalAdjusters.lastDayOfMonth()));
        model.addAttribute("expenseReimbursementStart", today.withDayOfMonth(1));
        model.addAttribute("expenseReimbursementEnd", today.with(java.time.temporal.TemporalAdjusters.lastDayOfMonth()));
        return "workforce/index";
    }

    /** Creates a fictional team. */
    @PostMapping("/workforce/teams")
    public String createTeam(@RequestParam String reference, @RequestParam String name,
                             HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Team created.", () -> workforce.createTeam(
                actor(session), selectedEntityId(session), reference, name));
    }

    /** Creates a fictional employee. */
    @PostMapping("/workforce/employees")
    public String createEmployee(@RequestParam long teamId, @RequestParam String reference,
                                 @RequestParam String displayName, @RequestParam BigDecimal hourlyRate,
                                 @RequestParam int annualLeaveDays, HttpSession session,
                                 RedirectAttributes redirect) {
        return action(session, redirect, "Fictional employee created.", () -> workforce.createEmployee(
                actor(session), selectedEntityId(session), teamId, reference, displayName,
                hourlyRate, annualLeaveDays));
    }

    /** Updates fictional employee details without rewriting locked history. */
    @PostMapping("/workforce/employees/{employeeId}/edit")
    public String updateEmployeeProfile(@PathVariable long employeeId, @RequestParam long teamId,
                                        @RequestParam String displayName, @RequestParam BigDecimal hourlyRate,
                                        @RequestParam int annualLeaveDays, @RequestParam String reason,
                                        HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Fictional employee profile updated.",
                () -> workforce.updateEmployeeProfile(actor(session), selectedEntityId(session), employeeId,
                        teamId, displayName, hourlyRate, annualLeaveDays, reason));
    }

    /** Deactivates an employee after outstanding work and approvals have been resolved. */
    @PostMapping("/workforce/employees/{employeeId}/deactivate")
    public String deactivateEmployee(@PathVariable long employeeId, @RequestParam String reason,
                                     HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Employee deactivated; historical records are retained.",
                () -> workforce.deactivateEmployee(actor(session), selectedEntityId(session), employeeId, reason));
    }

    /** Records a dated, illustrative skill assessment without verifying a qualification. */
    @PostMapping("/workforce/skills")
    public String recordSkillAssessment(@RequestParam long employeeId, @RequestParam String skillReference,
                                        @RequestParam String skillName,
                                        @RequestParam WorkforceSkillLevel proficiencyLevel,
                                        @RequestParam LocalDate assessedOn,
                                        @RequestParam(required = false) LocalDate validUntil,
                                        @RequestParam String idempotencyKey, HttpSession session,
                                        RedirectAttributes redirect) {
        return action(session, redirect, "Fictional skill assessment recorded.",
                () -> workforce.recordSkillAssessment(actor(session), selectedEntityId(session), employeeId,
                        skillReference, skillName, proficiencyLevel, assessedOn, validUntil, idempotencyKey));
    }

    /** Schedules a shift subject to overlap, rest and duration rules. */
    @PostMapping("/workforce/shifts")
    public String scheduleShift(@RequestParam long employeeId, @RequestParam LocalDateTime startsAt,
                                @RequestParam LocalDateTime endsAt, HttpSession session,
                                RedirectAttributes redirect) {
        return action(session, redirect, "Shift scheduled.", () -> workforce.scheduleShift(
                actor(session), selectedEntityId(session), employeeId, startsAt, endsAt));
    }

    /** Cancels a future scheduled shift. */
    @PostMapping("/workforce/shifts/{shiftId}/cancel")
    public String cancelShift(@PathVariable long shiftId, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Shift cancelled.", () -> workforce.cancelShift(
                actor(session), selectedEntityId(session), shiftId, reason));
    }

    /** Submits weekday leave for approval. */
    @PostMapping("/workforce/leave")
    public String requestLeave(@RequestParam long employeeId, @RequestParam String reference,
                               @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                               @RequestParam String reason, @RequestParam String idempotencyKey,
                               HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Leave request submitted.", () -> workforce.requestLeave(
                actor(session), selectedEntityId(session), employeeId, reference, startsOn, endsOn,
                reason, idempotencyKey));
    }

    /** Approves or rejects a leave request. */
    @PostMapping("/workforce/leave/{leaveId}/decision")
    public String decideLeave(@PathVariable long leaveId, @RequestParam WorkforceApprovalStatus decision,
                              @RequestParam String note, HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Leave decision recorded.", () -> workforce.decideLeave(
                actor(session), selectedEntityId(session), leaveId, decision, note));
    }

    /** Records a submitted timesheet line with optional project/task references. */
    @PostMapping("/workforce/time")
    public String recordTime(@RequestParam long employeeId, @RequestParam String reference,
                             @RequestParam LocalDate workDate, @RequestParam BigDecimal hours,
                             @RequestParam(defaultValue = "") String projectReference,
                             @RequestParam(defaultValue = "") String taskReference,
                             @RequestParam String idempotencyKey, HttpSession session,
                             RedirectAttributes redirect) {
        return action(session, redirect, "Timesheet line submitted.", () -> workforce.recordTimeEntry(
                actor(session), selectedEntityId(session), employeeId, reference, workDate, hours,
                projectReference, taskReference, idempotencyKey));
    }

    /** Corrects a submitted timesheet line while retaining the previous values and explanation. */
    @PostMapping("/workforce/time/{entryId}/correct")
    public String correctTime(@PathVariable long entryId, @RequestParam LocalDate workDate,
                              @RequestParam BigDecimal hours,
                              @RequestParam(defaultValue = "") String projectReference,
                              @RequestParam(defaultValue = "") String taskReference,
                              @RequestParam String reason, @RequestParam String idempotencyKey,
                              HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Submitted timesheet corrected; previous values are retained.",
                () -> workforce.correctSubmittedTimeEntry(actor(session), selectedEntityId(session), entryId,
                        workDate, hours, projectReference, taskReference, reason, idempotencyKey));
    }

    /** Fully reverses approved time while retaining the source approval and values. */
    @PostMapping("/workforce/time/{entryId}/reverse")
    public String reverseTime(@PathVariable long entryId, @RequestParam String reason,
                              @RequestParam String idempotencyKey,
                              HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Approved timesheet reversed; original entry retained.",
                () -> workforce.reverseApprovedTimeEntry(actor(session), selectedEntityId(session), entryId,
                        reason, idempotencyKey));
    }

    /** Approves or rejects a submitted timesheet line. */
    @PostMapping("/workforce/time/{entryId}/decision")
    public String decideTime(@PathVariable long entryId, @RequestParam WorkforceApprovalStatus decision,
                             @RequestParam String note, HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Timesheet decision recorded.", () -> workforce.decideTimeEntry(
                actor(session), selectedEntityId(session), entryId, decision, note));
    }

    /** Submits a one-line illustrative expense claim. */
    @PostMapping("/workforce/expenses")
    public String submitExpense(@RequestParam long employeeId, @RequestParam String reference,
                                @RequestParam LocalDate incurredOn, @RequestParam String category,
                                @RequestParam String description, @RequestParam String receiptReference,
                                @RequestParam BigDecimal amount, @RequestParam String idempotencyKey,
                                HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Expense claim submitted; no reimbursement has been made.",
                () -> workforce.submitExpenseClaim(actor(session), selectedEntityId(session), employeeId,
                        reference, incurredOn, category, description, receiptReference, amount, idempotencyKey));
    }

    /** Approves or rejects an expense claim without posting reimbursement. */
    @PostMapping("/workforce/expenses/{claimId}/decision")
    public String decideExpense(@PathVariable long claimId, @RequestParam WorkforceApprovalStatus decision,
                                @RequestParam String note, HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Expense claim decision recorded; no reimbursement has been made.",
                () -> workforce.decideExpenseClaim(actor(session), selectedEntityId(session), claimId,
                        decision, note));
    }

    /** Generates a non-posting monthly reimbursement snapshot from approved claims. */
    @PostMapping("/workforce/expense-reimbursements")
    public String generateExpenseReimbursement(@RequestParam LocalDate periodStartsOn,
                                               @RequestParam LocalDate periodEndsOn,
                                               @RequestParam String idempotencyKey,
                                               HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Expense reimbursement preview created; no payment or posting occurred.",
                () -> workforce.generateExpenseReimbursementPreview(actor(session), selectedEntityId(session),
                        periodStartsOn, periodEndsOn, idempotencyKey));
    }

    /** Simulates approval of a reimbursement register without initiating payment. */
    @PostMapping("/workforce/expense-reimbursements/{runId}/approve")
    public String approveExpenseReimbursement(@PathVariable long runId, HttpSession session,
                                              RedirectAttributes redirect) {
        return action(session, redirect, "Expense reimbursement preview approved; no payment or posting occurred.",
                () -> workforce.approveExpenseReimbursementPreview(actor(session), selectedEntityId(session), runId));
    }

    /** Cancels an active reimbursement register while retaining its immutable snapshot. */
    @PostMapping("/workforce/expense-reimbursements/{runId}/cancel")
    public String cancelExpenseReimbursement(@PathVariable long runId, @RequestParam String reason,
                                             HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Expense reimbursement preview cancelled; snapshot retained and period released.",
                () -> workforce.cancelExpenseReimbursementPreview(actor(session), selectedEntityId(session),
                        runId, reason));
    }

    /** Generates one non-posting monthly payroll calculation. */
    @PostMapping("/workforce/payroll")
    public String generatePayroll(@RequestParam LocalDate periodStartsOn, @RequestParam LocalDate periodEndsOn,
                                  @RequestParam String idempotencyKey, HttpSession session,
                                  RedirectAttributes redirect) {
        return action(session, redirect, "Simulated payroll preview created; no journal or payment.",
                () -> workforce.generatePayrollPreview(actor(session), selectedEntityId(session),
                        periodStartsOn, periodEndsOn, idempotencyKey));
    }

    /** Approves a simulated payroll register without posting financial effects. */
    @PostMapping("/workforce/payroll/{runId}/approve")
    public String approvePayroll(@PathVariable long runId, HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Simulated payroll preview approved; no journal or payment.",
                () -> workforce.approvePayrollPreview(actor(session), selectedEntityId(session), runId));
    }

    /** Cancels an active simulated payroll preview while retaining its calculation snapshot. */
    @PostMapping("/workforce/payroll/{runId}/cancel")
    public String cancelPayroll(@PathVariable long runId, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Payroll preview cancelled; snapshot retained and period released.",
                () -> workforce.cancelPayrollPreview(actor(session), selectedEntityId(session), runId, reason));
    }

    /** Recalculates a fresh non-posting preview from the current approved time records. */
    @PostMapping("/workforce/payroll/{runId}/reopen")
    public String reopenPayroll(@PathVariable long runId, @RequestParam String idempotencyKey,
                                HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Fresh simulated payroll preview created; earlier snapshots are retained.",
                () -> workforce.reopenPayrollPreview(actor(session), selectedEntityId(session), runId,
                        idempotencyKey));
    }

    private String action(HttpSession session, RedirectAttributes redirect, String success, Runnable operation) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/workforce";
    }

    private void addShell(Actor actor, long entityId, HttpSession session, Model model) {
        LegalEntity selected;
        try {
            selected = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            entityId = 1L;
            session.setAttribute("entityId", entityId);
            selected = platform.legalEntity(actor, entityId);
        }
        var entityPage = platform.searchLegalEntities(actor, "", 0, 10);
        List<LegalEntity> entities = new ArrayList<>(entityPage.entries());
        long selectedId = selected.id();
        if (entities.stream().noneMatch(entity -> entity.id() == selectedId)) {
            entities.add(selected);
        }
        var personaPage = platform.searchSelectablePersonas("", 0, 10);
        List<?> personaChoices = new ArrayList<>(personaPage.entries());
        model.addAttribute("actor", actor);
        model.addAttribute("currentPersona", platform.selectablePersona(actor.id()));
        model.addAttribute("personaChoices", personaChoices);
        model.addAttribute("selectedEntity", selected);
        model.addAttribute("entities", entities);
        model.addAttribute("unreadCount", platform.searchNotifications(actor, selected.id(), "",
                NotificationReadStatus.UNREAD, 0, 100).entries().size());
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        try {
            return platform.localActor(selected instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            return platform.localActor("viewer");
        }
    }

    private long selectedEntityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        return selected instanceof Long id ? id : 1L;
    }
}