<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Projects

AI-generated educational example. Not production software.

## Included slice

This module provides an entity-scoped project portfolio, CRM customer snapshots, immutable project baselines, budget change requests, work-breakdown tasks and zero-lag dependency graphs, task execution states, immutable task resource-allocation plans, milestone acceptance, non-posting billing eligibility previews, and management cost rollups from approved Workforce snapshots. Its public contracts are in `org.kitchensink.erp.projects.api`; JDBC persistence and transaction ownership are private. Project screens use the shared `platform/layout` and fragments.

Project, schedule, resource-allocation, change-request, milestone and snapshot mutations require the local demo administrator. Each mutation appends project history and Platform audit atomically. Reads validate the selected entity; salary-related cost details and summaries are administrator-only. CRM customer data is checked through `CrmService`, never by foreign table access.

## Rules and test traceability

| Rule | Deterministic behavior | Test evidence |
| --- | --- | --- |
| PRJ-001 Entity and role scope | Writes require `ADMIN`; IDs are constrained by entity/project; customers must be same-entity, unmerged CRM customers. Cost summaries are administrator-only. | `entityAndRoleChecksAreEnforcedOnCommandsAndReads`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole`, `changeRequestValidationAndRoleBoundariesAreEnforced`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-002 Creation idempotency | Entity-scoped exact replay returns the original project; changed payload is rejected. | `createsProjectWithExactBudgetAndIdempotentReplay`, `rejectsChangedIdempotencyPayloadAndInvalidBudgetOrDateRange` |
| PRJ-003 Inclusive schedule dates | Project/task dates are inclusive; child ranges fit the parent; milestone due dates fit the project. | `enforcesProjectParentAndTaskDateBoundariesAndExactHours`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole` |
| PRJ-004 Exact amounts and hours | Budgets/costs use nonnegative exact `DECIMAL(19,2)` inputs; signed change-request deltas are exact at two decimals; planned, allocated and approved hours use exact `DECIMAL(9,2)`; excess precision is rejected rather than rounded. | `createsProjectWithExactBudgetAndIdempotentReplay`, `enforcesProjectParentAndTaskDateBoundariesAndExactHours`, `resourceAllocationsAreTaskBoundedExactIdempotentAndSearchable`, `changeRequestValidationAndRoleBoundariesAreEnforced`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-005 Dependency graph | Self-links/cycles are rejected; exact duplicates replay; predecessor end must be strictly before successor start; graph changes serialize by project lock. | `dependencyEdgesAreIdempotentCycleSafeAndDateConstrained` |
| PRJ-006 Task lifecycle | Only `PLANNED -> IN_PROGRESS -> COMPLETE` is allowed; predecessors must be complete before starting, and children before completing a parent. | `taskLifecycleEnforcesPredecessorAndChildCompletion` |
| PRJ-007 Milestone approval | A milestone needs linked tasks and every linked task complete; accepted snapshots include task scope and cannot be changed. | `milestoneAcceptanceAndBillingPreviewAreTaskGatedTransactionalAndIdempotent`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole`, `projectDetailRendersTaskAndMilestoneWorkflow` |
| PRJ-008 Workforce source snapshots | Only immutable imported records with explicit Workforce source IDs and approval references are represented; exact retry is idempotent and corrections cannot reverse more than the original. | `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-009 Cost estimates | Approved cost is the signed sum of snapshots; variance = cost − budget; remaining = budget − cost; estimated margin = accepted milestone amount − cost. No ledger effect. | `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections`, `projectDetailRendersTaskAndMilestoneWorkflow` |
| PRJ-010 Billing eligibility | One positive-amount preview per accepted milestone; same-key retry returns the original; no invoice, receivable or journal is created. | `milestoneAcceptanceAndBillingPreviewAreTaskGatedTransactionalAndIdempotent`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole`, `projectDetailRendersTaskAndMilestoneWorkflow`, packaged restart replay |
| PRJ-011 Search and paging | Literal project/task/milestone/allocation/change-request queries use stable ID order and bounded zero-based pages; cost snapshots are similarly paged. | `searchesProjectsLiterallyWithStableBoundedPages`, `resourceAllocationsAreTaskBoundedExactIdempotentAndSearchable`, `projectChangeRequestsApplyApprovedAdjustmentsAndPreserveBaseline`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-012 Transaction and screens | Audit/history roll back with owned writes; portfolio and project detail render using shared UI fragments. | `auditAndProjectCreateRollBackTogether`, `resourceAllocationWriteRollsBackWithItsProjectRecord`, `projectChangeRequestsApplyApprovedAdjustmentsAndPreserveBaseline`, `portfolioRendersThroughThePublishedPlatformShell`, `projectDetailRendersTaskAndMilestoneWorkflow` |
| PRJ-013 Resource allocation plans | Immutable references assign exact hours to active same-project tasks; dates fit the task and total allocated hours cannot exceed the estimate. Resource references are opaque and do not create or validate Workforce records. | `resourceAllocationsAreTaskBoundedExactIdempotentAndSearchable`, `resourceAllocationFormSubmitsAPlanningRecord` |
| PRJ-014 Project change requests | One submitted request at a time; signed exact budget deltas and end-date extensions are applied only on approval; baseline budget/end remain immutable, and exact retries do not duplicate updates. | `projectChangeRequestsApplyApprovedAdjustmentsAndPreserveBaseline`, `changeRequestValidationAndRoleBoundariesAreEnforced`, `changeRequestFormsSubmitAndApproveProjectAmendments` |

## Lifecycle, data and calculations

- Projects start `ACTIVE`; only active projects accept schedule, resource-allocation, change-request, milestone and approved-cost snapshot changes. Tasks transition `PLANNED -> IN_PROGRESS -> COMPLETE`; `COMPLETE` is terminal. Dependency edges are immutable after either task starts. Milestones transition `PLANNED -> ACCEPTED`; acceptance records an effective date, note, administrator, idempotency key and immutable complete-task snapshot.
- Resource allocation plans are immutable after creation. They reference a same-project task and opaque uppercase resource reference, fit the inclusive task dates, and are limited in aggregate to the task's planned hours. Example: an 8.00-hour task accepts 3.50 and 4.50 hours; another 0.01 is rejected. This is a task-level cap, not a calendar-capacity calculation; overlaps across different tasks are not evaluated because the opaque reference has no availability contract.
- A project change request captures the original budget/end date and the current pre-approval values. The one-at-a-time lifecycle is `SUBMITTED -> APPROVED` or `SUBMITTED -> REJECTED`; edits, withdrawal and reversal are not offered. Approval applies `current budget + signed budget delta` and extends or retains the end date; rejection changes neither current values nor baseline. Example: a EUR 1,250.00 baseline plus an approved EUR 250.00 delta yields a current EUR 1,500.00 ceiling while baseline remains EUR 1,250.00. Inputs are exact two-decimal project-currency amounts, with no rounding or FX conversion. The local demo role model permits any administrator to submit and resolve; separation of duties is not enforced.
- A milestone has a fixed amount in entity functional currency, not a Pricing SKU quote. Example: `750.0` is stored as `750.00`; `750.001` is rejected. A zero amount can be accepted but cannot produce a billing preview. The preview state is always `PREVIEW` and is never final billing.
- Workforce owns employee identity, attendance, timesheets, leave, expense claims and approval. Projects stores only immutable approved source snapshots with source document/line IDs, approval reference and approver reference. A correction is a separate signed negative snapshot referencing its original; it cannot cumulatively exceed original hours or cost.
- Costs and hours are exact decimals at two places; no FX conversion or rounding occurs. Snapshot currency must match the project entity currency. Example: 5.00 approved hours costing EUR 400.00, EUR 120.00 approved expenses, and a EUR -20.00 approved correction yield EUR 500.00 actual cost.
- For project budget EUR 1,250.00, accepted milestone amount EUR 950.00 and approved cost EUR 500.00: variance is `500.00 - 1250.00 = -750.00`; remaining budget is `1250.00 - 500.00 = 750.00`; estimated margin is `950.00 - 500.00 = 450.00`. This is a management estimate, not accounting profit or a journal balance.
- Core schema: `projects_project` stores CRM/customer snapshots, current budget/schedule and immutable baseline values; `projects_change_request` stores approval snapshots; `projects_task`, `projects_task_dependency` and `projects_resource_allocation` store the work breakdown, graph and planning allocations; `projects_history` stores append-only module events; `projects_milestone`, `projects_milestone_task`, and `projects_milestone_task_snapshot` store milestone scope/acceptance; `projects_billing_preview` stores non-posting eligibility; `projects_cost_snapshot` stores imported Workforce snapshot/correction rows. Projects never writes CRM, Workforce, Accounting, Receivables or Payroll tables.

## Operator guide and limitations

Open `/projects`, select a legal entity and create an active project for an available CRM customer. On `/projects/{projectId}`, add tasks and dependencies, assign planned resource hours, submit and resolve budget/schedule change requests, start/complete task work, add milestones, link completed tasks, record acceptance, and capture a billing preview. Administrators can inspect imported cost snapshots and budget/margin estimates. The allocation plan is not Workforce attendance or a timesheet; the preview and rollups are explicitly non-posting, and Workforce source records must first be approved through its own workflow.

Still incomplete: direct Workforce approval/orchestration and source verification; cost allocation from employee rates; final billable progress/invoice integration; reversals of accepted milestones; navigation link in the shared UI (requested from UI owner). Resource references are caller-supplied planning identifiers and are not looked up in Workforce. No employee master, local attendance, timesheet entry, expense claim, reimbursement or payroll record is created here. This slice has no seed employees or source snapshots; test records use fictional references only.

## Integration and verification

The contract proposals in `docs/agents/operations/handoff.md` remain `PROPOSED` until accepted and merged by consumers. Integration/Workflow must pass source approval evidence and exact IDs/currency. Finance/Integration own final posting. No cross-module write or accounting effect is implemented.

Migrations `V17001`–`V17006` are append-only and use the Projects-reserved range. Fresh module database tests exercise these migrations. The current integrated migration head reaches `V22001`; applying these lower versions to a previously migrated persistent database needs an explicit Core/Integration migration-order plan. No out-of-order mode, repair, reset or rewrite is used. The packaged module-path restart scenario now exercises milestone billing replay and profitability persistence; upgrade from an older migration baseline remains KS-17-004 (#178).

Verification performed: `./mvnw -pl erp-projects -am -Dtest=ProjectsServiceTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed 21 tests; module JaCoCo measured 952/1,042 lines covered (91.4%) and 335/400 branches covered (83.8%). `JdbcProjectsService` measured 832/844 lines (98.6%) and 323/378 branches (85.4%). `./mvnw -pl erp-projects -am compile javadoc:javadoc` succeeded with non-fatal documentation warnings. A prior `./mvnw clean verify` passed all 23 reactor modules, including 13 acceptance tests (0 failures/errors/skips); JaCoCo 0.8.14 logged non-fatal instrumentation errors for JDK class-file major version 71. For KS-17-003, the focused Projects command passed 21 tests, `./mvnw -B -pl erp-app -am package` succeeded for 23 modules, and `packaged-safeguards.py` passed its file-database restart, replay, report and Viewer-denial checks. Persistent-database upgrade migration tests remain unrun.

## KS-17-001 safeguards regression evidence

`ProjectsSafeguardsTest` extends the PRJ-005, PRJ-012 and PRJ-014 matrix:

| Scenario | Persisted outcome |
| --- | --- |
| Concurrent exact dependency submissions | One edge, history event and audit; adjacent one-day tasks are valid. |
| Self-link, cycle, same-day overlap, foreign project/entity or Viewer write | Rejected without changing the project's graph/history. |
| Dependency replay after work starts | Returns the stored edge; a new edge involving started work is rejected. |
| Concurrent exact change submission/approval | One request and one approved delta, with one approval history/audit event. |
| Successive approvals of +250.00 then -1500.00 | EUR 1250.00 becomes EUR 1500.00 then EUR 0.00; baseline remains EUR 1250.00 with its original end date. A further -0.01 is rejected. |
| Old submission/decision replay after later approvals | Returns the same request with its current decision; no delta or history is repeated. Changed payload/decision/note is rejected. |
| Late dependency/submission/approval audit failure | Owned rows, schedule, budget and history roll back; a subsequent retry succeeds once. |

Each service command commits independently; reads reload persisted rows. The audit
spy injects only the final failure and leaves scheduling, arithmetic and JDBC real.
No runtime algorithm, public signature or migration changes were needed.

After building the distribution, run the real HTTP/file-database restart scenario. It covers task and budget safeguards plus milestone acceptance, billing-preview replay, and the profitability report:

```bash
JAVA_HOME="$(/usr/libexec/java_home -v 25)" python3 erp-projects/src/test/scripts/packaged-safeguards.py
```

This stdlib-only test uses the actual JPMS application on Operations port 8086,
a temporary database and fictional records. It creates a customer/project/tasks,
checks dependency replay/cycle rejection, approves a budget/end-date change,
completes and accepts a milestone, and captures its non-posting billing preview.
After process restart it checks exact current/baseline and profitability values,
retries the accepted milestone and preview without duplicates, and verifies
Viewer denial and report visibility. Both subprocesses are stopped and the
temporary database is removed. It verifies restart of the current schema;
upgrade from an older migration baseline remains KS-17-004 (#178).

## Cost snapshot source kind (V17006)

Approved cost snapshots are keyed by `(entityId, sourceModule, sourceKind, sourceDocumentId, sourceLineId)`, so a
Workforce time entry and an expense claim with the same numeric ID are distinct sources. `recordApprovedTimeSnapshot`
requires `ProjectCostSourceKind.TIME_ENTRY` and `recordApprovedExpenseSnapshot` requires `EXPENSE_CLAIM`; a mismatched
or missing kind is rejected. Corrections carry kind `CORRECTION` and keep their own source IDs. `V17006` backfills legacy
rows from `cost_type` only (`TIME`→`TIME_ENTRY`, `EXPENSE`→`EXPENSE_CLAIM`, `CORRECTION`→`CORRECTION`). Projects still
has no Workforce dependency and no import path; time entries still lack an immutable cost amount.
