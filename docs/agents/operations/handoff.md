# Agent 07 — Operations handoff

AI-generated educational example. Not production software.

## Contract proposals

### Projects public API — PROPOSED

| Item | Proposal |
| --- | --- |
| Module | `erp-projects` / `org.kitchensink.erp.projects` |
| Direct dependencies | foundation, platform, CRM, Catalog, Pricing only |
| Migration range | `V17001`–`V17999`, under `META-INF/kitchensink/projects/db/migration/` |
| Implementation commit | `3a02172` adds the module and migrations `V17001`–`V17003`; consumer acceptance of this public API remains pending. |
| Initial API | `org.kitchensink.erp.projects.api.ProjectsService` provides project creation/read/search, task creation/search, dependency mutation/read, task state transitions, milestone creation/link/search/acceptance, billing previews, and approved Workforce cost snapshot imports/rollups. Exact signatures remain proposed below until consumer review. |
| DTO semantics | Project/task IDs are stable module-owned `long`s. Project and task references are entity-unique. Budget and milestone amounts are nonnegative; approved cost corrections are explicit signed negative entries. Currency is the owning entity functional currency. Hours are exact decimal hours (scale 2); dates are inclusive `LocalDate`s. Paging is zero-based, size 1–100. |
| State/errors | Project starts `ACTIVE` (later lifecycle transitions remain additive). Reads require an actor with selected-entity access; writes require administrator. Invalid values/references use `IllegalArgumentException`, forbidden actor uses `SecurityException`, invalid lifecycle/schedule operations use `IllegalStateException`. |
| Entity scope | Every query and write includes the owning entity ID and rejects cross-entity project, task, customer, or dependency references. CRM `CrmService.account(actor, entityId, accountId)` validates project customers; no CRM-owned tables are read or written directly. |
| Scheduling | Task start/end must be within inclusive project dates; end cannot precede start. Dependency predecessor must finish strictly before successor starts; duplicate edges are idempotent; self-edges and cycles are rejected. Graph writes serialize by locking the project row. |
| Idempotency | Project creation uses a required idempotency key scoped by entity; exact same payload returns the existing ID, changed payload under the key is rejected. Unique project/task references are stable conflict keys. |
| Transaction ownership | Projects owns and commits its project/task/dependency records. No cross-module writes or journal/invoice effects. Public CRM/Catalog/Pricing read/validation APIs are used where needed. Billing and financial posting stay explicit eligibility/preview until Integration/Workflow publishes an accepted orchestration contract. |
| Registration request | Core review: registration was committed separately as `c657007` in `pom.xml`, `erp-app/pom.xml`, `erp-app/src/main/java/module-info.java`, `erp-app/src/main/java/org/kitchensink/erp/app/KitchenSinkApplication.java`, and `erp-app/src/main/resources/application.properties`. Update `docs/module-dependencies.md` and coordinate Projects V17001–V17003 discovery/upgrade ordering against the V22001 head. |
| Consumer expectations | Integration/Reporting may review and propose changes, but must treat this API as PROPOSED until accepted and merged. Stable IDs, entity scope, zero-lag scheduling and no-posting semantics are part of this proposal. |

### Milestone acceptance and billing eligibility — PROPOSED

| Item | Proposal |
| --- | --- |
| Task lifecycle | `ProjectTaskStatus` is `PLANNED`, `IN_PROGRESS`, or `COMPLETE`; allowed transitions are `PLANNED -> IN_PROGRESS -> COMPLETE`. Completing a task requires all dependency predecessors and child tasks to be complete. Complete tasks are immutable. |
| Milestone API | Add entity/project-scoped `createMilestone`, `linkMilestoneTask`, `searchMilestones`, `milestoneTasks`, and `acceptMilestone` operations to `ProjectsService`. A milestone has an entity-unique reference, name, inclusive due date within project dates, exact nonnegative two-decimal fixed contract amount, and inherited entity currency. |
| Acceptance | `ProjectMilestoneStatus` is `PLANNED -> ACCEPTED`; acceptance is administrator-only, requires one or more linked tasks and all linked tasks `COMPLETE`, records an effective date, note and idempotency key, then snapshots the accepted milestone and task references. No reversal is offered in this slice. |
| Billing preview | Add `createMilestoneBillingPreview(Actor,long,long,long,String)` and a scoped read. A preview is allowed only for an accepted milestone with a positive amount, snapshots the accepted amount/currency/date and has state `PREVIEW` only. One snapshot per milestone; exact same key replays the original, a different key is rejected to prevent duplicate billable progress. Finance/Integration still own any invoice or posting. |
| Currency and rounding | Milestone fixed contract amount uses the project/entity functional currency and must be exactly representable to two decimals; no rounding or FX conversion occurs. Example: `750.0` is stored as `750.00`; `750.001` is rejected. |
| Transaction ownership | Task transition, milestone acceptance, immutable snapshot, project history and Platform audit are committed atomically by Projects. Billing preview writes no receivable, invoice, journal or payment record. |
| Consumer expectations | Integration/Reporting may review and propose changes, but must treat these additions as PROPOSED until accepted and merged. The fixed amount is a contract snapshot, not a Pricing SKU quote or final receivable. |

### Approved Workforce cost snapshots — PROPOSED

| Item | Proposal |
| --- | --- |
| Ownership | Workforce remains authoritative for employee timesheets and expense claims. Projects stores immutable, approved source snapshots only; it creates no attendance, timesheet, expense-claim, reimbursement, payroll, journal or invoice records. No Projects-to-Workforce dependency is added. |
| Project API | Add `recordApprovedTimeSnapshot(Actor,long,long,long,long,long,String,String,LocalDate,BigDecimal,BigDecimal,String,String,String,String)`, `recordApprovedExpenseSnapshot(Actor,long,long,Long,long,long,String,String,LocalDate,BigDecimal,String,String,String,String)`, `recordApprovedCostCorrection(Actor,long,long,long,long,long,String,String,String,BigDecimal,BigDecimal,String)`, `searchCostSnapshots(Actor,long,long,int,int)`, and `costSummary(Actor,long,long)`. The signatures represent task ID, Workforce source document/line IDs, source reference, stable fictional employee/category references, service date, exact hours/amount, source approval reference and approver reference, as applicable. |
| Source semantics | Time and expense snapshot imports must only be invoked after Workforce approval. Source module is fixed to `WORKFORCE`; entity/project/task ownership is revalidated by Projects, while Integration supplies durable source IDs, approval reference and approver reference. Missing/rejected/unapproved Workforce records are not representable as approved snapshots. |
| Amounts and units | Hours are positive exact decimal hours at scale 2. Costs use nonnegative `BigDecimal` at scale 2 and the project entity's functional currency; no FX or rounding conversion is performed. Expense snapshots have no hours. Employee and expense category are fictional references, not names or credentials. |
| Idempotency and correction | A snapshot is unique by entity/source module/source document/source line and by entity/idempotency key; exact payload replay returns the original, changed payload/key reuse is rejected. Corrections are append-only, signed negative hours/cost with explicit original snapshot and distinct Workforce correction source IDs; cumulative reversal cannot exceed original values. |
| Rollups | Approved project cost is the sum of immutable time/expense/correction snapshots. Budget variance = approved cost − project budget; remaining budget = project budget − approved cost. Estimated margin = accepted milestone amount − approved project cost. These are management estimates, not accounting results. |
| Transaction/posting | Projects owns snapshot rows, correction rows, history and Platform audit atomically. Finance/Integration own final posting; snapshot import and rollups never create journal, payroll, reimbursement or receivable effects. |
| Consumer expectations | Integration/Workflow and Reporting must review this proposal and keep it PROPOSED until accepted and merged. The caller must pass source approval evidence and use exact entity currency; no alternative project-local timesheet/expense entry API is proposed. |

### Workforce/Projects timesheet boundary — PROPOSED

Projects currently exposes proposed commands to import immutable snapshots from approved Workforce timesheet/expense lines. These are costing/billable snapshots only, not attendance or payroll time. Workforce remains authoritative for employee identity, attendance, leave, timesheets and expense claims; direct allocation references and event/orchestration semantics remain pending review. No duplicate cross-module timesheet record should be created.

## Dependencies and unresolved integrations

- CRM, Catalog, Pricing, Accounting, and shared UI fragment contracts are present in this checkout; source IDs and exact dependencies are described in `docs/module-dependencies.md` and the UI handoff.
- Integration/Reporting has no published consuming contract in this worktree. No external acceptance or merge is implied by this proposal.
- Workflow prompt 23 is not registered. Project milestone billing, workforce payroll journals, and asset depreciation journals remain non-posting previews until their owner-approved source mappings and transactional orchestration are available.
- Accounting account roles for payroll/fixed assets must be checked with Finance before posting implementations; Operations will not extend Accounting-owned types or create a parallel journal path.
- Shared UI owner: add a Projects navigation entry to `/projects` under the published People & Projects group. Routes/screens already render through shared UI fragments; do not duplicate the shell.

## Requested review order

1. Core review the separate local registration commit and update the dependency graph/migration order.
2. UI add the Projects navigation link.
3. Integration and Reporting review the Projects API and the Projects/Workforce time-allocation boundary.
4. Finance/Integration confirm payroll/fixed-asset posting mappings and Workflow source-key/transaction semantics before any final posting operation.
