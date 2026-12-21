// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Public entity-scoped fictional workforce commands and queries. */
public interface WorkforceService {
    /**
     * Creates an entity-unique fictional team.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reference entity-unique fictional reference
     * @param name fictional team label
     * @return new team identifier
     */
    long createTeam(Actor actor, long entityId, String reference, String name);

    /**
     * Creates an illustrative employee with no bank, government or tax details.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param teamId team in the same entity
     * @param reference entity-unique fictional employee reference
     * @param displayName fictional display label
     * @param hourlyRate exact nonnegative four-decimal illustrative rate
     * @param annualLeaveDays annual calendar-year allowance in weekdays
     * @return new employee identifier
     */
    long createEmployee(Actor actor, long entityId, long teamId, String reference, String displayName,
                        BigDecimal hourlyRate, int annualLeaveDays);

    /**
     * Updates an active employee's team and fictional display label; rate and leave changes are guarded by history.
     * An hourly rate cannot change after any time entry, and an annual allowance cannot change after a leave request.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId employee to update
     * @param teamId entity-owned team
     * @param displayName fictional display label
     * @param hourlyRate illustrative hourly rate at four decimal places
     * @param annualLeaveDays annual weekday allowance
     * @param reason fictional explanation recorded in Workforce history
     * @return the updated employee snapshot
     */
    WorkforceEmployee updateEmployeeProfile(Actor actor, long entityId, long employeeId, long teamId,
                                             String displayName, BigDecimal hourlyRate, int annualLeaveDays,
                                             String reason);

    /**
     * Lists active and inactive employee snapshots in stable ID order.
     * @param actor administrator because rates are present
     * @param entityId owning legal entity
     * @return employees scoped to the entity
     */
    List<WorkforceEmployee> employees(Actor actor, long entityId);

    /**
     * Reads entity-wide scheduled, approved-leave and approved-worked seconds from one current-state snapshot.
     * Shift time is clipped to local calendar midnights in the entity's current time zone; full reversals are
     * subtracted without changing the approved source entries.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @return exact source seconds, current time zone and snapshot generation instant
     * @throws IllegalArgumentException for invalid dates, an unrepresentable end boundary or a missing entity
     * @throws SecurityException if actor is not an administrator or cannot access the entity
     * @throws IllegalStateException if source shifts overlap or contain invalid intervals or time precision
     */
    WorkforceUtilizationTotals workforceUtilizationTotals(Actor actor, long entityId,
                                                          LocalDate startsOn, LocalDate endsOn);

    /**
     * Reads a bounded employee detail page in stable employee-ID order from one current-state snapshot.
     * This is administrator-only and does not include rates, payroll data or historical/as-of reconstruction.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @param page zero-based page index
     * @param size page size from 1 to 100
     * @return the selected employee rows and whether another page exists
     * @throws IllegalArgumentException for invalid dates, page or size, or a missing entity
     * @throws SecurityException if actor is not an administrator or cannot access the entity
     * @throws IllegalStateException if source shifts overlap or contain invalid intervals or time precision
     */
    WorkforceUtilizationEmployeePage workforceUtilizationEmployeePage(Actor actor, long entityId,
                                                                        LocalDate startsOn, LocalDate endsOn,
                                                                        int page, int size);

    /**
     * Records an immutable fictional skill assessment for an active employee. Reassessments use a later
     * assessment date; an exact idempotency-key replay returns the original snapshot.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId active employee in the selected entity
     * @param skillReference stable uppercase skill code
     * @param skillName fictional skill label
     * @param proficiencyLevel illustrative level
     * @param assessedOn assessment date, not in the future
     * @param validUntil optional inclusive validity date, not before the assessment date
     * @param idempotencyKey entity-scoped request replay key
     * @return the new or exactly replayed assessment snapshot
     */
    WorkforceSkillAssessment recordSkillAssessment(Actor actor, long entityId, long employeeId,
                                                    String skillReference, String skillName,
                                                    WorkforceSkillLevel proficiencyLevel, LocalDate assessedOn,
                                                    LocalDate validUntil, String idempotencyKey);

    /**
     * Lists immutable employee skill assessments newest first.
     * @param actor administrator because employee qualification records are restricted
     * @param entityId owning legal entity
     * @param employeeId employee in the selected entity
     * @return assessment history, including expired and superseded records
     */
    List<WorkforceSkillAssessment> skillAssessments(Actor actor, long entityId, long employeeId);

    /**
     * Deactivates an employee without deleting historical Workforce records.
     * Deactivation is blocked while future shifts or submitted approvals remain; repeating it is harmless.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId employee to deactivate
     * @param reason fictional explanation recorded in Workforce history
     * @return the retained inactive employee record
     */
    WorkforceEmployee deactivateEmployee(Actor actor, long entityId, long employeeId, String reason);

    /**
     * Lists entity-owned teams in stable ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @return teams scoped to the entity
     */
    List<WorkforceTeam> teams(Actor actor, long entityId);

    /**
     * Schedules a shift after enforcing no overlap, 11-hour rest and 12-hour maximum duration.
     * Exactly 11 hours of rest and exactly 12 hours of work are permitted. Checks apply before
     * and after existing scheduled shifts, regardless of insertion order. Employee-scoped locking
     * serializes conflicting requests; an exact duplicate interval is rejected as overlap.
     * The shift, history and audit commit together; a failed audit leaves no scheduled shift.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId active entity-owned employee
     * @param startsAt local planned start
     * @param endsAt local planned end
     * @return scheduled shift
     */
    WorkforceShift scheduleShift(Actor actor, long entityId, long employeeId,
                                 LocalDateTime startsAt, LocalDateTime endsAt);

    /**
     * Cancels an unworked scheduled shift.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param shiftId shift to cancel
     * @param reason cancellation note
     * @return cancelled shift
     */
    WorkforceShift cancelShift(Actor actor, long entityId, long shiftId, String reason);

    /**
     * Lists entity shifts in stable start-time/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @return entity-scoped shifts
     */
    List<WorkforceShift> shifts(Actor actor, long entityId);

    /**
     * Requests weekday leave, reserving balance while approval is pending.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId active entity-owned employee
     * @param reference entity-unique leave reference
     * @param startsOn inclusive start date
     * @param endsOn inclusive end date in the same calendar year
     * @param reason fictional request reason
     * @param idempotencyKey stable exact-payload replay key
     * @return submitted leave request
     */
    WorkforceLeaveRequest requestLeave(Actor actor, long entityId, long employeeId, String reference,
                                        LocalDate startsOn, LocalDate endsOn, String reason,
                                        String idempotencyKey);

    /**
     * Approves or rejects a submitted leave request and records the decision.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param leaveRequestId request to decide
     * @param decision APPROVED or REJECTED
     * @param note decision explanation
     * @return updated request
     */
    WorkforceLeaveRequest decideLeave(Actor actor, long entityId, long leaveRequestId,
                                      WorkforceApprovalStatus decision, String note);

    /**
     * Lists leave requests in stable start-date/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @return entity-scoped leave requests
     */
    List<WorkforceLeaveRequest> leaveRequests(Actor actor, long entityId);

    /**
     * Calculates current-year allowance, submitted reservations, approved use and remaining balance.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId entity-owned employee
     * @return whole-weekday balance for the clock's current calendar year
     */
    WorkforceLeaveBalance leaveBalance(Actor actor, long entityId, long employeeId);

    /**
     * Records a submitted exact-hours timesheet line; project/task are references, not foreign keys.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId active entity-owned employee
     * @param reference entity-unique time reference
     * @param workDate date worked, not in the future
     * @param hours positive exact decimal hours at two places
     * @param projectReference optional opaque project reference
     * @param taskReference optional opaque task reference requiring a project reference
     * @param idempotencyKey stable exact-payload replay key
     * @return submitted Workforce-owned time entry
     */
    WorkforceTimeEntry recordTimeEntry(Actor actor, long entityId, long employeeId, String reference,
                                       LocalDate workDate, BigDecimal hours,
                                       String projectReference, String taskReference, String idempotencyKey);

    /**
     * Corrects a submitted time entry before approval, retaining immutable before/after values and a reason.
     * Approved or rejected entries and entries in a payroll-locked period cannot receive new corrections.
     * Concurrent exact-key retries return one retained before/after snapshot without repeating
     * source changes, history or audit. A prior exact correction retry remains available after
     * approval; it does not edit the approved line. Changed replay payloads are rejected.
     * Source updates, correction snapshot, history and audit roll back together on failure.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param timeEntryId submitted line to correct
     * @param correctedWorkDate corrected date worked, not in the future
     * @param correctedHours positive exact decimal hours at two places
     * @param correctedProjectReference optional opaque project reference
     * @param correctedTaskReference optional opaque task reference requiring a project reference
     * @param reason fictional explanation recorded with the immutable correction snapshot
     * @param idempotencyKey stable exact-payload replay key
     * @return the immutable correction snapshot
     */
    WorkforceTimeEntryCorrection correctSubmittedTimeEntry(Actor actor, long entityId, long timeEntryId,
                                                            LocalDate correctedWorkDate, BigDecimal correctedHours,
                                                            String correctedProjectReference,
                                                            String correctedTaskReference, String reason,
                                                            String idempotencyKey);

    /**
     * Approves or rejects a submitted line after leave, daily and weekly working-time checks.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param timeEntryId submitted line
     * @param decision APPROVED or REJECTED
     * @param note decision explanation
     * @return updated time entry
     */
    WorkforceTimeEntry decideTimeEntry(Actor actor, long entityId, long timeEntryId,
                                       WorkforceApprovalStatus decision, String note);

    /**
     * Lists timesheet lines in stable date/ID order.
     * @param actor administrator because records include employee references
     * @param entityId owning legal entity
     * @return entity-scoped time entries
     */
    List<WorkforceTimeEntry> timeEntries(Actor actor, long entityId);

    /**
     * Lists immutable correction snapshots for one entity-owned time entry in stable creation order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param timeEntryId source line
     * @return correction history for the selected source line
     */
    List<WorkforceTimeEntryCorrection> timeEntryCorrections(Actor actor, long entityId, long timeEntryId);

    /**
     * Fully reverses one approved time line without changing its historical approval or source values.
     * An active payroll preview blocks reversal without consuming the key; retrying the same key after releasing
     * the period can succeed. Exact retries return the immutable record, which future payroll previews exclude.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param timeEntryId approved Workforce source line
     * @param reason fictional explanation retained with the reversal
     * @param idempotencyKey entity-scoped exact-payload replay key
     * @return immutable reversal including the original approved source values
     */
    WorkforceTimeEntryReversal reverseApprovedTimeEntry(Actor actor, long entityId, long timeEntryId,
                                                         String reason, String idempotencyKey);

    /**
     * Lists immutable reversal snapshots for one entity-owned time entry in stable creation order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param timeEntryId source line
     * @return zero or one full reversal record
     */
    List<WorkforceTimeEntryReversal> timeEntryReversals(Actor actor, long entityId, long timeEntryId);

    /**
     * Creates a submitted single-line expense claim; illustrative limits and receipt reference apply.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param employeeId active entity-owned employee
     * @param reference entity-unique claim reference
     * @param incurredOn non-future incurred date
     * @param category fictional category
     * @param description safe fictional description
     * @param receiptReference fictional receipt lookup reference
     * @param amount positive exact two-decimal amount, capped at 500.00 entity currency
     * @param idempotencyKey stable exact-payload replay key
     * @return submitted claim
     */
    WorkforceExpenseClaim submitExpenseClaim(Actor actor, long entityId, long employeeId,
                                             String reference, LocalDate incurredOn, String category,
                                             String description, String receiptReference, BigDecimal amount,
                                             String idempotencyKey);

    /**
     * Approves or rejects a submitted expense claim; no reimbursement or journal is posted.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param claimId claim to decide
     * @param decision APPROVED or REJECTED
     * @param note decision explanation
     * @return updated claim
     */
    WorkforceExpenseClaim decideExpenseClaim(Actor actor, long entityId, long claimId,
                                             WorkforceApprovalStatus decision, String note);

    /**
     * Lists expense claims in stable incurred-date/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @return entity-scoped claims
     */
    List<WorkforceExpenseClaim> expenseClaims(Actor actor, long entityId);

    /**
     * Snapshots approved, unconsumed claims for one complete month into a reimbursement source preview. Exact entity,
     * period and key retries return the stored run; reusing the key for another period is rejected. A rolled-back
     * generation leaves the key available. After cancellation the same key returns the retained cancelled run, so
     * a replacement snapshot requires a new key. Generation requires all claims resolved and locks the month until
     * cancellation or reversal; a reversed posting never makes its claims available again. No payment or journal is
     * created by Workforce.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param periodStartsOn first day of a month
     * @param periodEndsOn last day of the same month
     * @param idempotencyKey stable exact-period replay key
     * @return draft reimbursement calculation, not a payment or journal
     */
    WorkforceExpenseReimbursementRun generateExpenseReimbursementPreview(
            Actor actor, long entityId, LocalDate periodStartsOn, LocalDate periodEndsOn, String idempotencyKey);

    /**
     * Approves the reimbursement preview as a register snapshot only; exact retries return the approved run without
     * another transition. No payout or journal is initiated.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reimbursementRunId draft preview to approve
     * @return approved non-posting snapshot
     */
    WorkforceExpenseReimbursementRun approveExpenseReimbursementPreview(
            Actor actor, long entityId, long reimbursementRunId);

    /**
     * Cancels and retains an active draft/approved reimbursement preview, releasing the period for a fresh snapshot.
     * Externally posted or reversed sources cannot be cancelled. An exact
     * retry by the same administrator and reason returns the cancelled run; original claim lines remain immutable.
     * A replacement snapshot uses a new idempotency key.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reimbursementRunId preview to cancel
     * @param reason fictional cancellation explanation
     * @return retained cancelled preview
     */
    WorkforceExpenseReimbursementRun cancelExpenseReimbursementPreview(
            Actor actor, long entityId, long reimbursementRunId, String reason);

    /**
     * Records a same-entity, correctly sourced Accounting journal against an approved reimbursement snapshot.
     * The journal must be posted on the snapshot's final date. This source-owner command never creates a journal;
     * its marker and durable claim consumption join the caller's REQUIRED transaction.
     * @param actor administrator recording the source transition
     * @param entityId owning legal entity
     * @param reimbursementRunId approved source snapshot
     * @param journalId posted Accounting journal with the expected source identity
     * @param postedOn journal date, required to equal the snapshot's final date
     * @return the persisted posted source, including for an exact retry
     * @throws IllegalArgumentException for a missing/foreign/mismatched journal or invalid date
     * @throws IllegalStateException for an unapproved source or conflicting/consumed claim
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforceExpenseReimbursementRun recordExpenseReimbursementPosting(
            Actor actor, long entityId, long reimbursementRunId, long journalId, LocalDate postedOn);

    /**
     * Records the Accounting reversal linked to a posted reimbursement source without releasing its claims.
     * The linked original and reversal journals are checked through Accounting's public API.
     * @param actor administrator recording the source transition
     * @param entityId owning legal entity
     * @param reimbursementRunId posted source snapshot
     * @param reversalJournalId posted reversal linked to the source journal
     * @param reversedOn reversal journal date
     * @param reason exact reversal reason retained for retries and history
     * @return the persisted reversed source, including for an exact retry
     * @throws IllegalArgumentException for a missing, foreign, or incorrectly linked journal
     * @throws IllegalStateException for a source that is not posted or a conflicting retry
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforceExpenseReimbursementRun recordExpenseReimbursementReversal(
            Actor actor, long entityId, long reimbursementRunId, long reversalJournalId,
            LocalDate reversedOn, String reason);

    /**
     * Lists monthly reimbursement source snapshots, including external posting and reversal markers.
     * @param actor administrator because amounts and claim references are sensitive
     * @param entityId owning legal entity
     * @return entity-scoped reimbursement snapshots
     */
    List<WorkforceExpenseReimbursementRun> expenseReimbursementRuns(Actor actor, long entityId);

    /**
     * Reads one reimbursement snapshot owned by the selected entity.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reimbursementRunId preview identifier
     * @return reimbursement preview
     */
    WorkforceExpenseReimbursementRun expenseReimbursementRun(Actor actor, long entityId,
                                                               long reimbursementRunId);

    /**
     * Lists immutable approved claim snapshots included in a reimbursement preview.
     * @param actor administrator because claim values are sensitive
     * @param entityId owning legal entity
     * @param reimbursementRunId preview identifier
     * @return source claim lines in incurred-date/ID order
     */
    List<WorkforceExpenseReimbursementLine> expenseReimbursementLines(
            Actor actor, long entityId, long reimbursementRunId);

    /**
     * Creates a unique monthly payroll source snapshot from approved time entries. An exact entity/key/period
     * retry returns the saved run; reusing the key for another period or generating a second active run is rejected.
     * A period with a retained source requires its explicit reopen/replacement operation. The run, calculation lines,
     * active period lock, history and audit commit in one transaction; this method creates no journal or payment.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param periodStartsOn first day of a month
     * @param periodEndsOn last day of the same month
     * @param idempotencyKey stable period replay key
     * @return draft simulation, not a journal or payment
     * @throws IllegalArgumentException for an invalid period/key or changed key payload
     * @throws IllegalStateException when the period is locked or has a retained source, submitted time remains,
     *                                or no approved hours exist
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun generatePayrollPreview(Actor actor, long entityId, LocalDate periodStartsOn,
                                               LocalDate periodEndsOn, String idempotencyKey);

    /**
     * Approves the simulated payroll snapshot without posting a journal or initiating payment. Repeated approval
     * returns the already-approved run without another state transition.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param payrollRunId draft monthly simulation
     * @return approved simulation
     * @throws IllegalArgumentException when the run does not belong to the entity
     * @throws IllegalStateException when the run is not the active draft for its period
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun approvePayrollPreview(Actor actor, long entityId, long payrollRunId);

    /**
     * Cancels an active draft or approved simulation and releases its period without deleting the snapshot;
     * externally posted or reversed sources cannot be cancelled.
     * Exact retries by the same administrator and reason return the cancelled run; status, period lock, history and
     * audit are updated atomically, and no financial reversal is needed.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param payrollRunId active preview to cancel
     * @param reason fictional cancellation explanation retained for audit
     * @return cancelled historical preview
     * @throws IllegalStateException when the run is not active or a retry changes the cancellation reason
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun cancelPayrollPreview(Actor actor, long entityId, long payrollRunId, String reason);

    /**
     * Records the validated external Accounting journal against an approved payroll source snapshot.
     * Only the snapshot's final date is accepted; this method never creates a journal.
     * @param actor administrator recording the source transition
     * @param entityId owning legal entity
     * @param payrollRunId approved source snapshot
     * @param journalId posted Accounting journal with the expected source identity
     * @param postedOn journal date, required to equal the snapshot's final date
     * @return the persisted posted source, including for an exact retry
     * @throws IllegalArgumentException for a missing/foreign/mismatched journal or invalid date
     * @throws IllegalStateException for an unapproved source or conflicting retry
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun recordPayrollPosting(
            Actor actor, long entityId, long payrollRunId, long journalId, LocalDate postedOn);

    /**
     * Retains a linked Accounting reversal on a posted payroll source without changing the original markers.
     * @param actor administrator recording the source transition
     * @param entityId owning legal entity
     * @param payrollRunId posted source snapshot
     * @param reversalJournalId posted reversal linked to the source journal
     * @param reversedOn reversal journal date
     * @param reason exact reversal reason retained for retries and history
     * @return the persisted reversed source, including for an exact retry
     * @throws IllegalArgumentException for a missing, foreign, or incorrectly linked journal
     * @throws IllegalStateException for a source that is not posted or a conflicting retry
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun recordPayrollReversal(
            Actor actor, long entityId, long payrollRunId, long reversalJournalId,
            LocalDate reversedOn, String reason);

    /**
     * Recalculates a fresh draft from currently approved time after cancelling the latest preview for the period.
     * The prior run and lines remain unchanged; only the latest cancelled run can be replaced. An exact entity/key
     * retry returns the replacement, while a new key cannot create a second active run. The new lines, period lock,
     * history and audit commit together.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param cancelledRunId latest cancelled preview to replace
     * @param idempotencyKey stable exact-period replacement replay key
     * @return the new draft preview linked to the cancelled run
     * @throws IllegalArgumentException for an invalid key or changed key payload
     * @throws IllegalStateException when the run is not the latest cancellation, the period is locked, submitted
     *                                time remains unresolved, or no approved hours exist
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun reopenPayrollPreview(Actor actor, long entityId, long cancelledRunId,
                                             String idempotencyKey);

    /**
     * Creates a new payroll snapshot linked to an immutable reversed run; it never reopens or edits that source.
     * An exact entity/key retry returns the saved replacement; a different key cannot create another child.
     * @param actor administrator creating the replacement snapshot
     * @param entityId owning legal entity
     * @param reversedRunId latest reversed source to replace
     * @param idempotencyKey stable replay key for this replacement
     * @return a fresh draft linked to the reversed run
     * @throws IllegalArgumentException for an invalid key or changed key payload
     * @throws IllegalStateException when the source is not the latest reversed run or the period is locked
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkforcePayrollRun replaceReversedPayrollPreview(
            Actor actor, long entityId, long reversedRunId, String idempotencyKey);

    /**
     * Lists monthly payroll source snapshots, including external posting and reversal markers.
     * @param actor administrator because totals are sensitive
     * @param entityId owning legal entity
     * @return entity-scoped payroll snapshots
     */
    List<WorkforcePayrollRun> payrollRuns(Actor actor, long entityId);

    /**
     * Reads one entity-owned payroll snapshot.
     * @param actor administrator because totals are sensitive
     * @param entityId owning legal entity
     * @param payrollRunId payroll snapshot to read
     * @return payroll snapshot
     */
    WorkforcePayrollRun payrollRun(Actor actor, long entityId, long payrollRunId);

    /**
     * Lists immutable employee calculation lines for a simulated payroll snapshot.
     * @param actor administrator because employee costs are sensitive
     * @param entityId owning legal entity
     * @param payrollRunId payroll snapshot
     * @return employee calculation lines in stable ID order
     */
    List<WorkforcePayrollLine> payrollLines(Actor actor, long entityId, long payrollRunId);

    /**
     * Books an employee for a service ticket after skill, time-zone, leave, shift and overlap checks.
     * Exact key replays return the original appointment; the employee row is locked for the whole transaction.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param request immutable booking request
     * @return the booked (or replayed) appointment
     * @throws SecurityException for a non-administrator or inaccessible entity
     * @throws IllegalArgumentException for malformed input, foreign references or a changed replay payload
     * @throws IllegalStateException for an ineligible employee or an availability conflict
     */
    WorkforceServiceAppointment createServiceAppointment(
            Actor actor, long entityId, WorkforceServiceAppointmentRequest request);

    /**
     * Reads one entity-owned service appointment.
     * @param actor actor authorized for the entity
     * @param entityId owning legal entity
     * @param appointmentId appointment to read
     * @return the appointment snapshot
     * @throws IllegalArgumentException if it does not exist in the entity
     */
    WorkforceServiceAppointment serviceAppointment(Actor actor, long entityId, long appointmentId);

    /**
     * Cancels a booked appointment, retaining it and releasing the employee interval.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param appointmentId appointment to cancel
     * @param externalKey caller-canonical cancellation key
     * @param reason required cancellation reason
     * @return the cancelled (or replayed) appointment
     * @throws IllegalStateException if it was already cancelled under a different key
     */
    WorkforceServiceAppointment cancelServiceAppointment(
            Actor actor, long entityId, long appointmentId, String externalKey, String reason);
}