# Workforce

AI-generated educational example. Not production software.

## Included slice

`erp-workforce` owns entity-scoped fictional teams/employees, scheduled shifts, weekday leave requests, employee timesheet lines, single-line expense claims, and monthly simulated payroll. `WorkforceService` is the published Java API; JDBC persistence, history, audit and transaction boundaries remain private. Employee, rate, approval and payroll screens use the shared Platform shell and fragments at `/workforce`.

All records are fictional. Employee data has no bank account, government ID, tax credential or payment destination. The current demo `Actor` model supports only `ADMIN` and `VIEWER`; all Workforce records and pay rates are administrator-only. Entity IDs are validated for every command and query.

## Rules and test traceability

| Rule | Deterministic behavior | Test evidence |
| --- | --- | --- |
| WF-001 Entity and role isolation | Commands and sensitive reads require administrator and constrain all IDs by selected entity. | `createsFictionalTeamAndEmployeeWithEntityRoleIsolation`, `workforceScreenRendersForAdminAndHidesSensitiveDataFromViewer` |
| WF-002 Fictional identities | Employee reference/display label only; no real identity, bank, tax or government data. Hourly rates use exact four-place decimal. | `createsFictionalTeamAndEmployeeWithEntityRoleIsolation`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-003 Shift scheduling | End must follow start; shift duration is at most 12 hours; no overlap and at least 11 hours of rest before/after any scheduled shift. Cancellation is only allowed before the shift starts. | `shiftPlannerRejectsOverlapInsufficientRestAndExcessDuration`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-004 Leave | Requests are one calendar year, weekdays only, and reserve an annual allowance while submitted. Approved days are used; rejected days release their reservation. Holidays are not modeled. | `leaveRequestsReserveWeekdaysAndApprovedLeaveBlocksTime`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-005 Time approval | Exact decimal hours, at most 12 per day and 48 per Monday–Sunday week. Approved leave blocks a time entry. Project/task references are opaque references, not foreign keys or authoritative project timesheets. | `timesheetApprovalEnforcesDailyWeeklyAndProjectReferenceRules`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-006 Expenses | One line per claim, required receipt reference, exact two-decimal amount, cap 500.00 in entity currency. Approval is not reimbursement. | `expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-007 Payroll preview | One monthly preview per entity/period, no submitted timesheet lines, stable source IDs, employee-level gross/withholding rounding; generated preview locks that period. | `expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks`, `invalidReferencesWorkingTimeDecisionsAndPayrollInputsAreRejected` |
| WF-008 No financial posting | `DRAFT` and `APPROVED` describe a simulated register only; there is no journal, payment, tax filing or reimbursement effect. | `expenseApprovalAndPayrollPreviewUseIllustrativeDeterministicRoundingAndLocks`, `workforcePostRoutesCreateAndApproveFictionalOperations` |
| WF-009 User screen | Shared layout renders employee/shift/leave/time/expense/payroll screens; the viewer sees no salary data. | `workforceScreenRendersForAdminAndHidesSensitiveDataFromViewer`, `workforcePostRoutesCreateAndApproveFictionalOperations` |
| WF-010 Employee deactivation | Deactivation retains the employee and history, blocks while future shifts or approvals are pending, and is harmless when repeated; inactive employees cannot receive new work, while already-approved time remains payroll-eligible. | `employeeDeactivationPreservesTheDirectoryRecord`, `employeeDeactivationRequiresResolvingFutureShiftsAndSubmissions` |
| WF-011 Employee profile changes | Active profiles can change team/display label; rate changes stop after any time entry and leave allowance changes stop after any leave request. The employee reference and currency remain stable. | `employeeProfileCanBeEditedThroughTheAdministratorScreen`, `employeeProfileChangesRespectRecordedTimeAndLeaveHistory` |
| WF-012 Submitted time correction | Only submitted lines can change; exact-key retries are harmless, conflicting payloads fail, and before/after values plus the fictional reason are retained. Leave, 12-hour daily, 48-hour weekly and payroll-period rules are rechecked. | `submittedTimesheetCanBeCorrectedBeforeApprovalWithRetainedSnapshot`, `timeCorrectionsRespectStateEntityLeaveWorkLimitsAndPayrollLocks` |

## Formulas and examples

- Shifts use entity-local `LocalDateTime`; no timezone/DST conversion is defined. For adjacent shifts, the gap must be at least `11:00`; an overlapping instant is rejected regardless of rest.
- Leave is inclusive weekdays (Monday–Friday), with no public holiday calendar. An annual allowance of 20 days and two submitted weekdays yields 18 remaining; after approval it yields 18 remaining and 2 used. Leave spanning calendar years is rejected; balance resets by calendar year.
- Timesheet hours are exact decimals at two places. Corrections are allowed only while submitted and retain an immutable before/after snapshot; approved/rejected source entries are not amended. No project task record is written. Workforce owns attendance/time approval; task/project references are optional identifiers for the integration handoff.
- Expense amount is exact `DECIMAL(19,2)`, positive and at most 500.00 functional-currency units. No tax treatment, expense journal, reimbursement, vendor or payment record is created.
- Payroll is monthly and sums approved time per employee. Formula: `gross = roundHalfUp(total approved hours × illustrative hourly rate, 2)`; `illustrative withholding = roundHalfUp(gross × 0.10, 2)`; `net = gross − illustrative withholding`. Example: 1.00 hour × 1.0050 rate = EUR 1.01 gross; 10% illustrative withholding = EUR 0.10; net = EUR 0.91. Rounding occurs per employee's monthly aggregate, not per timesheet row.
- Payroll withholding is an educational example only, not a tax rate or estimate. `APPROVED` is not a posted journal and does not authorize or initiate a bank payment. Creating even a draft preview locks the monthly period; there is no cancel/reopen operation in this slice.
- Employee deactivation is a terminal profile state in this slice; no reactivation operation exists. Cancel future scheduled shifts and resolve submitted leave, time and expense approvals first. Historical approved records are retained, and already-approved time remains available to a non-posting payroll preview.
- Employee profile changes are audited; the stable employee reference and entity currency cannot be changed. Rate changes after time history and allowance changes after leave history are rejected because there are no effective-dated pay rates or leave-entitlement snapshots.

## Integration boundary and limitations

Workforce owns the authoritative submitted/approved time and expense source records. Submitted-line corrections occur before approval and have no downstream financial effect; there is not yet a correction/reversal contract for approved time consumed by another module. Projects does not depend on Workforce; Integration/Workflow may pass approved source IDs to Projects' proposed immutable snapshot API. The Projects snapshot contract remains `PROPOSED` until accepted by Integration/Reporting. Project/task references in Workforce are not validated against Projects, avoiding a reverse dependency.

Accounting is an allowed module dependency, but no payroll/expense journal is created because Workflow and final mapping approval are not available. All payroll/tax and expense effects remain illustrative/draft. Remaining work includes named role separation beyond the demo administrator/viewer, approved-time correction/reversal integration, payroll preview cancel/reopen, working-time policy review, integration event/source proof, and a shared UI navigation entry.

Migrations `V18001`–`V18002` are append-only in Workforce's reserved `V18001`–`V18999` range. The current integrated migration head is `V22001`, so upgrade ordering for a persistent database requires Core/Integration coordination; no out-of-order mode or reset is used. Fresh module tests run the core and Workforce migrations.

Verification is recorded in `docs/agents/operations/status.md`; only commands actually run are listed there. Full root `clean verify` and named-module packaged launch remain pending.