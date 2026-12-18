<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workforce

AI-generated educational example. Not production software.

## Included slice

`erp-workforce` owns entity-scoped fictional teams/employees, immutable skill-assessment history, scheduled shifts, weekday leave requests, employee timesheet lines and their audit corrections/reversals, single-line expense claims, and monthly payroll source snapshots. `WorkforceService` is the published Java API; JDBC persistence, history, audit and transaction boundaries remain private. Employee, skill, rate, approval and payroll screens use the shared Platform shell and fragments at `/workforce`.

All records are fictional. Employee data has no bank account, government ID, tax credential or payment destination. The current demo `Actor` model supports only `ADMIN` and `VIEWER`; all Workforce records and pay rates are administrator-only. Entity IDs are validated for every command and query.

## Rules and test traceability

| Rule | Deterministic behavior | Test evidence |
| --- | --- | --- |
| WF-001 Entity and role isolation | Commands and sensitive reads require administrator and constrain all IDs by selected entity. | `createsFictionalTeamAndEmployeeWithEntityRoleIsolation`, `workforceScreenRendersForAdminAndHidesSensitiveDataFromViewer` |
| WF-002 Fictional identities | Employee reference/display label only; no real identity, bank, tax or government data. Hourly rates use exact four-place decimal. | `createsFictionalTeamAndEmployeeWithEntityRoleIsolation`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-003 Shift scheduling | End must follow start; shift duration is at most 12 hours; no overlap and at least 11 hours of rest before/after any scheduled shift. Cancellation is only allowed before the shift starts. | `shiftPlannerRejectsOverlapInsufficientRestAndExcessDuration`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-004 Leave | Requests are one calendar year, weekdays only, and reserve an annual allowance while submitted. Approved days are used; rejected days release their reservation. Holidays are not modeled. | `leaveRequestsReserveWeekdaysAndApprovedLeaveBlocksTime`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-005 Time approval | Exact decimal hours, at most 12 per day and 48 per Monday–Sunday week. Approved leave blocks a time entry. Project/task references are opaque references, not foreign keys or authoritative project timesheets. | `timesheetApprovalEnforcesDailyWeeklyAndProjectReferenceRules`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-006 Expenses | One line per claim, required receipt reference, exact two-decimal amount, cap 500.00 in entity currency. Approval is not reimbursement; approved claims may be copied into an immutable monthly snapshot only after all claims are resolved. A claim linked to an external posting remains consumed, including after reversal. | `expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks`, `reimbursementPreviewSnapshotsApprovedClaimsAndRetainsCancelledHistory`, `WorkforcePostingSourceGuardTest.reimbursementConsumptionSurvivesReversalAndExcludesTheClaimFromLaterSnapshots` |
| WF-007 Payroll preview | One active monthly preview per entity/period, no submitted time lines, stable source IDs, employee-level gross/withholding rounding; the active run locks that period. Concurrent identical entity/period/key requests replay the same run without duplicate effects; conflicting keys remain rejected. | `expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected`, `WorkforcePayrollReplayRegressionTest.payrollPreviewRollbackReplaysOnceAndLocksPeriodEdits`, `WorkforceQaConcurrentPayrollIdempotencyTest.concurrentRequestsWithSameKeyReturnTheSamePayrollRun` |
| WF-008 Journal ownership | Workforce never creates journals or payments. Its source commands only record a same-entity posted Accounting journal with the exact source identity/date; a linked reversal is retained and validated through Accounting. | `WorkforcePostingSourceGuardTest.payrollPostingValidatesSourceAndReversalCreatesLinkedReplacement`, `WorkforcePostingSourceGuardTest.sourceMarkerAndAccountingJournalRollBackTogetherInTheRequiredTransaction` |
| WF-009 User screen | Shared layout renders employee/shift/leave/time/expense/payroll screens; the viewer sees no salary data. | `workforceScreenRendersForAdminAndHidesSensitiveDataFromViewer`, `workforcePostRoutesCreateAndApproveFictionalOperations` |
| WF-010 Employee deactivation | Deactivation retains the employee and history, blocks while future shifts or approvals are pending, and is harmless when repeated; inactive employees cannot receive new work, while already-approved time remains payroll-eligible. | `employeeDeactivationPreservesTheDirectoryRecord`, `employeeDeactivationRequiresResolvingFutureShiftsAndSubmissions` |
| WF-011 Employee profile changes | Active profiles can change team/display label; rate changes stop after any time entry and leave allowance changes stop after any leave request. An unchanged submission after time/leave history returns the same snapshot without another audit event. The employee reference and currency remain stable. | `employeeProfileCanBeEditedThroughTheAdministratorScreen`, `employeeProfileChangesRespectRecordedTimeAndLeaveHistory`, `WorkforceEmployeeProfileTest.unchangedProfileSubmissionAfterTimeAndLeaveHistoryIsAnAuditNoOp` |
| WF-012 Submitted time correction | Only submitted lines can change; exact-key retries are harmless, conflicting payloads fail, and before/after values plus the fictional reason are retained. Leave, 12-hour daily, 48-hour weekly and payroll-period rules are rechecked. | `submittedTimesheetCanBeCorrectedBeforeApprovalWithRetainedSnapshot`, `timeCorrectionsRespectStateEntityLeaveWorkLimitsAndPayrollLocks` |
| WF-013 Payroll cancellation and replacement | Active draft/approved simulations can be cancelled without deleting snapshots; posted/reversed sources cannot be cancelled or reopened. A linked reversal releases the period, and a distinct new payroll snapshot may replace the latest reversed run. | `payrollPreviewCanBeCancelledAndReopenedThroughTheAdministratorScreen`, `WorkforcePayrollReplayRegressionTest.cancelledPayrollPreviewReopensFromCurrentApprovedTimeAfterRollback`, `WorkforcePostingSourceGuardTest.payrollPostingValidatesSourceAndReversalCreatesLinkedReplacement` |
| WF-014 Approved time reversal | An approved line can receive one immutable full-reversal event; the source remains approved and unchanged. Exact key/payload retries return the same event, active payroll locks block reversal, and a cancelled run can be regenerated without reversed hours. Historical reversal remains available after employee deactivation. | `approvedTimeCanBeReversedThroughTheAdministratorScreen`, `approvedTimeReversalRespectsPayrollLocksAndRecalculatesOnlyUnreversedHours`, `reversingApprovedTimeReleasesItsWorkingTimeForAReplacementEntry`, `approvedHistoricalTimeCanBeReversedAfterEmployeeDeactivation` |
| WF-015 Expense reimbursement source | One active entity/month snapshot includes exact approved, unconsumed claim lines only; any submitted claim blocks generation. Exact-key retries replay, cancellation retains lines, and posted claim consumption is durable through reversal and excluded from future snapshots. Workforce records but never creates the journal; corrected replacements of consumed claims remain unsupported until a linked replacement-claim contract exists. | `reimbursementPreviewSnapshotsApprovedClaimsAndRetainsCancelledHistory`, `WorkforcePostingSourceGuardTest.reimbursementConsumptionSurvivesReversalAndExcludesTheClaimFromLaterSnapshots` |
| WF-016 Fictional skill assessments | Administrator-only, entity-scoped history records a fictional skill label, BASIC/INTERMEDIATE/ADVANCED illustrative level, assessment date, and optional inclusive validity date. Dates cannot be future/backdated, exact-key retries replay even after deactivation, and assessments never verify a qualification or authorize work. | `employeeSkillAssessmentsAreAvailableInDirectory`, `skillAssessmentRejectsInvalidDatesAndInactiveEmployees` |
| WF-017 External posting markers | Exact same-entity Accounting source identity, journal date, currency, and reversal linkage are required; conflicts and non-admin calls fail. Source markers, claim consumption, history, and audit join the caller's REQUIRED transaction. | `WorkforcePostingSourceGuardTest` |

## Formulas and examples

- Shifts use entity-local `LocalDateTime`; no timezone/DST conversion is defined. For adjacent shifts, the gap must be at least `11:00`; an overlapping instant is rejected regardless of rest.
- Leave is inclusive weekdays (Monday–Friday), with no public holiday calendar. An annual allowance of 20 days and two submitted weekdays yields 18 remaining; after approval it yields 18 remaining and 2 used. Leave spanning calendar years is rejected; balance resets by calendar year.
- Timesheet hours are exact decimals at two places. Corrections are allowed only while submitted and retain an immutable before/after snapshot. An approved line may be fully reversed once; the audit event retains its source ID, employee, date, exact hours, optional project/task references, reason, actor and timestamp, while the approved source remains unchanged. Reversed hours are excluded from working-time totals and newly calculated payroll. Active payroll locks prevent reversal; cancel the preview before reversing and reopen from current approved, unreversed time. Reversal remains allowed for historical records after employee deactivation. Rejected lines cannot be reversed. No project task record is written. Workforce owns attendance/time approval; task/project references are optional identifiers for the integration handoff.
- Expense amount is exact `DECIMAL(19,2)`, positive and at most 500.00 functional-currency units. Workforce creates no tax, expense journal, vendor or payment record.
- A monthly reimbursement preview requires the first and last date of the same month and no submitted claims for that period; it snapshots only approved, previously unconsumed claims. The total is the exact sum of their two-decimal amounts (for example, 25.00 + 12.35 = 37.35), with no tax calculation, foreign-exchange conversion, or additional rounding. Cancellation retains prior lines and releases the period; an external posting records each claim under a unique entity/claim key, and reversal never frees that key. This module has no linked replacement-claim source contract, so a consumed claim cannot be corrected or reused here.
- Payroll is monthly and sums approved time per employee. Formula: `gross = roundHalfUp(total approved hours × illustrative hourly rate, 2)`; `illustrative withholding = roundHalfUp(gross × 0.10, 2)`; `net = gross − illustrative withholding`. Example: 1.00 hour × 1.0050 rate = EUR 1.01 gross; 10% illustrative withholding = EUR 0.10; net = EUR 0.91. Rounding occurs per employee's monthly aggregate, not per timesheet row.
- Payroll withholding is an educational example only, not a tax rate or estimate. `APPROVED` is not a posted journal and does not authorize or initiate a bank payment. Only an external journal with the run's expected source identity/date can be recorded; Workforce never creates it. Cancelling retains draft/approved lines and releases the period; a reversed source remains immutable, while a distinct replacement run links to it and recalculates current approved time.
- Employee deactivation is a terminal profile state in this slice; no reactivation operation exists. Cancel future scheduled shifts and resolve submitted leave, time and expense approvals first. Historical approved records are retained, and already-approved time remains available to a non-posting payroll preview.
- Employee profile changes are audited; the stable employee reference and entity currency cannot be changed. Rate changes after time history and allowance changes after leave history are rejected because there are no effective-dated pay rates or leave-entitlement snapshots.
- Skill assessment dates cannot be future-dated; a reassessment for the same employee and skill must be later than its previous assessment. `validUntil` is optional and inclusive, and cannot predate `assessedOn`. A missing expiry means no expiry date was recorded, not proof of indefinite qualification. Assessments are user-entered fictional history, not verified credentials, training completion, safety authorization or work eligibility; inactive employees retain history and exact idempotency replays.

## Integration boundary and limitations

Workforce owns the authoritative submitted/approved time and expense source records. Submitted-line corrections occur before approval, and approved-time reversal is exposed as a Workforce-owned audit event with explicit source IDs; neither operation posts or automatically alters another module's snapshot. Monthly reimbursement previews copy approved claim data into immutable lines; consumers must not interpret approval as payment or posting. Source-marker commands only record journals already posted through Accounting and validate a linked reversal; they never create journals or payments. Consumers must accept the source contracts and define downstream correction/reversal semantics before use. Projects does not depend on Workforce; Integration/Workflow may pass approved source IDs to Projects' proposed immutable snapshot API. The Projects snapshot contract remains `PROPOSED` until accepted by Integration/Reporting. Project/task references in Workforce are not validated against Projects, avoiding a reverse dependency.

Accounting is an allowed module dependency. Workforce does not create payroll/expense journals; source-owner commands can only record an already-posted Accounting journal and its linked reversal, with external Workflow orchestration and final mapping approval still outside this module. No payment or tax filing is initiated. Remaining work includes named role separation beyond the demo administrator/viewer, downstream recognition of submitted-time corrections and approved-time reversals, working-time policy review, integration event/source proof, and a shared UI navigation entry.

Migrations `V18001`–`V18008` are append-only in Workforce's reserved `V18001`–`V18999` range. The current integrated migration head is `V22001`, so upgrade ordering for a persistent database requires Core/Integration coordination; no out-of-order mode or reset is used. Fresh module tests run the core and Workforce migrations.

Verification is recorded in `docs/agents/operations/status.md`; only commands actually run are listed there. Full root `clean verify` and named-module packaged launch remain pending.

KS-18-003 recovery verification: `./mvnw -B -pl erp-workforce -am -Dtest=WorkforceServiceTest,WorkforceRecoveryRegressionTest,WorkforceQaConcurrentPayrollIdempotencyTest -Dsurefire.failIfNoSpecifiedTests=false verify javadoc:javadoc` passed all 26 tests and generated Javadocs; `./scripts/check-licenses.sh` inspected 1,530 files with 0 errors, and `git diff --check` passed. This targeted selection measured 1,110/1,161 lines (95.6%) and 434/548 branches (79.2%); `JdbcWorkforceService` measured 922/966 lines (95.4%) and 418/530 branches (78.9%). Branch coverage remains below the 85% target. Packaged restart was not run because this test-only/API-documentation slice changes no runtime behavior or migrations.
## KS-18-001 attendance safeguards

`WorkforceAttendanceSafeguardsTest` extends WF-003/005/012 with independently
committed commands and persisted reads:

| Scenario | Expected result |
| --- | --- |
| Exactly 12 hours of work and 11 hours of rest, inserted before/after an existing shift | Accepted; one second beyond maximum work or below minimum rest is rejected. |
| Concurrent identical intervals on an initially empty employee schedule | One request succeeds, one fails as overlap; one shift/history/audit is stored. The scheduling API has no idempotency key and rejects exact duplicates. |
| Cancel a future shift, then schedule its original interval again | Cancellation history remains and the new interval is usable when rest boundaries fit. |
| Concurrent exact-key submitted-time corrections | One before/after snapshot, one source update and one history/audit event. |
| Retry the correction after approval | Returns the retained snapshot without editing the approved source; a new correction or changed replay payload fails. |
| Foreign-entity/Viewer write or no-op correction | Rejected without partial state/history/audit changes. |
| Final audit failure while scheduling/correcting | Shift or source/snapshot/history rolls back; retry recovers once. |

The audit spy injects only the final external failure. Validation, employee locks,
arithmetic and JDBC remain real. Existing service logic already enforces these
cases; runtime algorithms, public signatures and immutable migrations are unchanged.

After assembling the distribution, run:

```bash
JAVA_HOME="$(/usr/libexec/java_home -v 25)" python3 erp-workforce/src/test/scripts/packaged-attendance.py
```

This stdlib-only HTTP test runs the JPMS application on port 8086 with a temporary
file H2 database and fictional team/employee. It verifies overlap rejection,
correction and history replay, then restarts the server and checks persisted
source/history, exact retry, approval immutability and Viewer denial. Both child
processes are stopped and the temporary database is removed. Dates are fixed;
attendance is historical and planned shifts are in 2099. No payroll, reimbursement,
journal, Projects source integration or older-baseline schema upgrade is exercised.

### KS-18-002 payroll replay regressions

`WorkforcePayrollReplayRegressionTest` exercises the public Workforce APIs against the real H2/Flyway schema. It verifies exact preview replay and conflicting-key rejection, entity-scoped keys and permissions, active-period time/edit locks, rollback/retry of generation and approval, cancellation lock release, reopen blocking for submitted time, rollback/retry of replacement creation, and preservation of the cancelled run and lines. Rollback checks compare the persisted runs and public audit view; exact retries must add no further audit entries. The tests do not create journals, payments or cross-module posting handoffs.

`./mvnw -B -pl erp-workforce -am -Dtest=WorkforceServiceTest,WorkforcePayrollReplayRegressionTest,WorkforceQaConcurrentPayrollIdempotencyTest -Dsurefire.failIfNoSpecifiedTests=false verify javadoc:javadoc` passed all 25 selected Workforce tests and generated Javadocs. This selection measured 1,106/1,161 Workforce lines (95.3%) and 430/548 branches (78.5%); `JdbcWorkforceService` measured 918/966 lines (95.0%) and 414/530 branches (78.1%). Branch coverage remains below the 85% business-logic target. No packaged launch or full-reactor verification was run because the scope changes tests and API documentation only.

## Service appointments (V18008)

`WorkforceService.createServiceAppointment`, `serviceAppointment` and `cancelServiceAppointment` implement the
Workforce-owned half of `docs/agents/operations/workforce-appointment-contract.md`: opaque same-entity ticket
reference, caller-canonical replay keys, skill-assessment evidence, entity-time-zone resolution (DST gaps and repeated
local times), containment in one `SCHEDULED` shift, leave and overlap checks, and one active appointment per ticket.
Create/cancel, `scheduleShift`, `cancelShift`, leave submission/approval and deactivation serialize on the employee
row; leave submission/approval, shift cancellation and deactivation are rejected while a conflicting appointment is
`BOOKED`. Service ticket validation, the Workflow coordinator and the Service transition guard remain separate
work packages and are not part of this module.
