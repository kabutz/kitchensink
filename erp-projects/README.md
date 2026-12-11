# Projects

AI-generated educational example. Not production software.

## Included slice

This module provides an entity-scoped project portfolio, CRM customer snapshots, budget ceilings, work-breakdown tasks and zero-lag dependency graphs, task execution states, milestone acceptance, non-posting billing eligibility previews, and management cost rollups from approved Workforce snapshots. Its public contracts are in `org.kitchensink.erp.projects.api`; JDBC persistence and transaction ownership are private. Project screens use the shared `platform/layout` and fragments.

Project, schedule, milestone and snapshot mutations require the local demo administrator. Each mutation appends project history and Platform audit atomically. Reads validate the selected entity; salary-related cost details and summaries are administrator-only. CRM customer data is checked through `CrmService`, never by foreign table access.

## Rules and test traceability

| Rule | Deterministic behavior | Test evidence |
| --- | --- | --- |
| PRJ-001 Entity and role scope | Writes require `ADMIN`; IDs are constrained by entity/project; customers must be same-entity, unmerged CRM customers. Cost summaries are administrator-only. | `entityAndRoleChecksAreEnforcedOnCommandsAndReads`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-002 Creation idempotency | Entity-scoped exact replay returns the original project; changed payload is rejected. | `createsProjectWithExactBudgetAndIdempotentReplay`, `rejectsChangedIdempotencyPayloadAndInvalidBudgetOrDateRange` |
| PRJ-003 Inclusive schedule dates | Project/task dates are inclusive; child ranges fit the parent; milestone due dates fit the project. | `enforcesProjectParentAndTaskDateBoundariesAndExactHours`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole` |
| PRJ-004 Exact amounts and hours | Budgets/costs use nonnegative exact `DECIMAL(19,2)` inputs; planned and approved hours use exact `DECIMAL(9,2)`; excess precision is rejected rather than rounded. | `createsProjectWithExactBudgetAndIdempotentReplay`, `enforcesProjectParentAndTaskDateBoundariesAndExactHours`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-005 Dependency graph | Self-links/cycles are rejected; exact duplicates replay; predecessor end must be strictly before successor start; graph changes serialize by project lock. | `dependencyEdgesAreIdempotentCycleSafeAndDateConstrained` |
| PRJ-006 Task lifecycle | Only `PLANNED -> IN_PROGRESS -> COMPLETE` is allowed; predecessors must be complete before starting, and children before completing a parent. | `taskLifecycleEnforcesPredecessorAndChildCompletion` |
| PRJ-007 Milestone approval | A milestone needs linked tasks and every linked task complete; accepted snapshots include task scope and cannot be changed. | `milestoneAcceptanceAndBillingPreviewAreTaskGatedTransactionalAndIdempotent`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole` |
| PRJ-008 Workforce source snapshots | Only immutable imported records with explicit Workforce source IDs and approval references are represented; exact retry is idempotent and corrections cannot reverse more than the original. | `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-009 Cost estimates | Approved cost is the signed sum of snapshots; variance = cost − budget; remaining = budget − cost; estimated margin = accepted milestone amount − cost. No ledger effect. | `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-010 Billing eligibility | One positive-amount preview per accepted milestone; same-key retry returns the original; no invoice, receivable or journal is created. | `milestoneAcceptanceAndBillingPreviewAreTaskGatedTransactionalAndIdempotent`, `milestoneValidatesScopeDatesCurrencyAmountAndAdminRole` |
| PRJ-011 Search and paging | Literal project/task/milestone queries use stable ID order and bounded zero-based pages; cost snapshots are similarly paged. | `searchesProjectsLiterallyWithStableBoundedPages`, `approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections` |
| PRJ-012 Transaction and screens | Audit/history roll back with owned writes; portfolio and project detail render using shared UI fragments. | `auditAndProjectCreateRollBackTogether`, `portfolioRendersThroughThePublishedPlatformShell`, `projectDetailRendersTaskAndMilestoneWorkflow` |

## Lifecycle, data and calculations

- Projects start `ACTIVE`; only active projects accept schedule, milestone and approved-cost snapshot changes. Tasks transition `PLANNED -> IN_PROGRESS -> COMPLETE`; `COMPLETE` is terminal. Dependency edges are immutable after either task starts. Milestones transition `PLANNED -> ACCEPTED`; acceptance records an effective date, note, administrator, idempotency key and immutable complete-task snapshot.
- A milestone has a fixed amount in entity functional currency, not a Pricing SKU quote. Example: `750.0` is stored as `750.00`; `750.001` is rejected. A zero amount can be accepted but cannot produce a billing preview. The preview state is always `PREVIEW` and is never final billing.
- Workforce owns employee identity, attendance, timesheets, leave, expense claims and approval. Projects stores only immutable approved source snapshots with source document/line IDs, approval reference and approver reference. A correction is a separate signed negative snapshot referencing its original; it cannot cumulatively exceed original hours or cost.
- Costs and hours are exact decimals at two places; no FX conversion or rounding occurs. Snapshot currency must match the project entity currency. Example: 5.00 approved hours costing EUR 400.00, EUR 120.00 approved expenses, and a EUR -20.00 approved correction yield EUR 500.00 actual cost.
- For project budget EUR 1,250.00, accepted milestone amount EUR 950.00 and approved cost EUR 500.00: variance is `500.00 - 1250.00 = -750.00`; remaining budget is `1250.00 - 500.00 = 750.00`; estimated margin is `950.00 - 500.00 = 450.00`. This is a management estimate, not accounting profit or a journal balance.
- Core schema: `projects_project` stores CRM/customer snapshots and budget; `projects_task` and `projects_task_dependency` store the work breakdown and graph; `projects_history` stores append-only module events; `projects_milestone`, `projects_milestone_task`, and `projects_milestone_task_snapshot` store milestone scope/acceptance; `projects_billing_preview` stores non-posting eligibility; `projects_cost_snapshot` stores imported Workforce snapshot/correction rows. Projects never writes CRM, Workforce, Accounting, Receivables or Payroll tables.

## Operator guide and limitations

Open `/projects`, select a legal entity and create an active project for an available CRM customer. On `/projects/{projectId}`, add tasks and dependencies, start/complete task work, add milestones, link completed tasks, record acceptance, and capture a billing preview. Administrators can inspect imported cost snapshots and budget/margin estimates. The preview and rollups are explicitly non-posting; Workforce source records must first be approved through its own workflow.

Still incomplete: task resource allocation; direct Workforce approval/orchestration and source verification; project change requests; cost allocation from employee rates; final billable progress/invoice integration; reversals of accepted milestones; navigation link in the shared UI (requested from UI owner). No employee master, local attendance, timesheet entry, expense claim, reimbursement or payroll record is created here. This slice has no seed employees or source snapshots; test records use fictional references only.

## Integration and verification

The contract proposals in `docs/agents/operations/handoff.md` remain `PROPOSED` until accepted and merged by consumers. Integration/Workflow must pass source approval evidence and exact IDs/currency. Finance/Integration own final posting. No cross-module write or accounting effect is implemented.

Migrations `V17001`–`V17003` are append-only and use the Projects-reserved range. Fresh module database tests exercise all three migrations. The current integrated migration head reaches `V22001`; applying these lower versions to a previously migrated persistent database needs an explicit Core/Integration migration-order plan. No out-of-order mode, repair, reset or rewrite is used. Upgrade verification and packaged module-path acceptance remain pending.

Verification performed: `./mvnw -pl erp-projects -am -Dtest=ProjectsServiceTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed 15 tests; `./mvnw -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 3 tests; `./mvnw -pl erp-projects -am compile javadoc:javadoc` succeeded. The module JaCoCo report measured 721/801 lines covered (90.0%) and 270/314 branches covered (86.0%). JaCoCo 0.8.14 logs non-fatal instrumentation errors for JDK class-file major version 71. Full root `clean verify`, upgrade migration tests and named-module distribution launch were not run; the IDE build endpoint timed out.
