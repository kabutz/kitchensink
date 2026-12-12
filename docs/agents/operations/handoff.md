# Agent 07 — Operations handoff

AI-generated educational example. Not production software.

## Contract proposals

### Projects public API — PROPOSED

| Item | Proposal |
| --- | --- |
| Module | `erp-projects` / `org.kitchensink.erp.projects` |
| Direct dependencies | foundation, platform, CRM, Catalog, Pricing only |
| Migration range | `V17001`–`V17999`, under `META-INF/kitchensink/projects/db/migration/` |
| Initial API | `org.kitchensink.erp.projects.api.ProjectsService` with `createProject(Actor,long,String,String,long,LocalDate,LocalDate,BigDecimal,String)`, `project(Actor,long,long)`, `searchProjects(Actor,long,String,ProjectStatus,int,int)`, `addTask(Actor,long,long,String,String,Long,LocalDate,LocalDate,BigDecimal)`, `searchTasks(Actor,long,long,String,int,int)`, `addTaskDependency(Actor,long,long,long,long)`, and `taskDependencies(Actor,long,long)`. Milestone/task-state/billing-preview methods described below are the next proposed additive slice. |
| DTO semantics | Project/task IDs are stable module-owned `long`s. Project and task references are entity-unique. Project currency is copied from the owning legal entity; all budget/cost amounts are nonnegative `BigDecimal`s in that currency. Hours are exact decimal hours (scale 2 in persisted inputs); dates are `LocalDate`, inclusive. Paging is zero-based, size 1–100. |
| State/errors | Project starts `ACTIVE` (later lifecycle transitions remain additive). Reads require an actor with selected-entity access; writes require administrator. Invalid values/references use `IllegalArgumentException`, forbidden actor uses `SecurityException`, invalid lifecycle/schedule operations use `IllegalStateException`. |
| Entity scope | Every query and write includes the owning entity ID and rejects cross-entity project, task, customer, or dependency references. CRM `CrmService.account(actor, entityId, accountId)` validates project customers; no CRM-owned tables are read or written directly. |
| Scheduling | Task start/end must be within inclusive project dates; end cannot precede start. Dependency predecessor must finish strictly before successor starts; duplicate edges are idempotent; self-edges and cycles are rejected. Graph writes serialize by locking the project row. |
| Idempotency | Project creation uses a required idempotency key scoped by entity; exact same payload returns the existing ID, changed payload under the key is rejected. Unique project/task references are stable conflict keys. |
| Transaction ownership | Projects owns and commits its project/task/dependency records. No cross-module writes or journal/invoice effects. Public CRM/Catalog/Pricing read/validation APIs are used where needed. Billing and financial posting stay explicit eligibility/preview until Integration/Workflow publishes an accepted orchestration contract. |
| Registration request | Core: add `erp-projects` to the reactor, `erp-app` dependencies and `module-info`, application composition/boundary checks, and Flyway discovery only after module APIs/configuration are committed. No change to those shared files is in this proposal. |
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

### Workforce/Projects timesheet boundary — PROPOSED

Projects time entries, when implemented, represent approved project/task allocation and project-cost/billable snapshots only; they are not attendance or payroll time. Workforce should remain authoritative for employee identity, attendance, leave and payroll hours, and may refer to a Projects allocation by explicit project/task/source IDs. No duplicate cross-module timesheet record should be created. Final signatures remain pending review of both module owners and Integration.

## Dependencies and unresolved integrations

- CRM, Catalog, Pricing, Accounting, and shared UI fragment contracts are present in this checkout; source IDs and exact dependencies are described in `docs/module-dependencies.md` and the UI handoff.
- Integration/Reporting has no published consuming contract in this worktree. No external acceptance or merge is implied by this proposal.
- Workflow prompt 23 is not registered. Project milestone billing, workforce payroll journals, and asset depreciation journals remain non-posting previews until their owner-approved source mappings and transactional orchestration are available.
- Accounting account roles for payroll/fixed assets must be checked with Finance before posting implementations; Operations will not extend Accounting-owned types or create a parallel journal path.

## Requested review order

1. Core review the module registration request once a concrete Projects module/configuration is ready.
2. Integration and Reporting review the Projects API and the Projects/Workforce time-allocation boundary.
3. Finance/Integration confirm payroll/fixed-asset posting mappings and Workflow source-key/transaction semantics before any final posting operation.
