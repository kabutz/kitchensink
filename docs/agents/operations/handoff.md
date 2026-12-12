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
| Registration request | Core review: Projects was registered in commit `c657007`, Workforce in `978e947`, and Assets in `d9813bd`, all in separate root/app registration commits. Update `docs/module-dependencies.md` and coordinate Projects V17001–V17003 / Workforce V18001 / Assets V19001 discovery and upgrade ordering against the V22001 head. |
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

### Workforce API and lifecycle — PROPOSED

| Item | Proposal |
| --- | --- |
| Module | `erp-workforce` / `org.kitchensink.erp.workforce`; implementation commit `ac3975d`; migration `V18001`–`V18999` in `META-INF/kitchensink/workforce/db/migration/`. |
| API | `org.kitchensink.erp.workforce.api.WorkforceService`: `createTeam`, `createEmployee`, `employees`, `teams`, `scheduleShift`, `cancelShift`, `shifts`, `requestLeave`, `decideLeave`, `leaveRequests`, `leaveBalance`, `recordTimeEntry`, `decideTimeEntry`, `timeEntries`, `submitExpenseClaim`, `decideExpenseClaim`, `expenseClaims`, `generatePayrollPreview`, `approvePayrollPreview`, `payrollRun`, `payrollRuns`, and `payrollLines`. API is entity-scoped; all stored data is fictional. |
| Edges | Direct dependency edges are foundation, platform and Accounting only. Workforce does not import Projects; project/task references in time entries remain opaque. Projects imports only accepted, approved snapshots through its separate proposed contract. |
| Workforce rules | Shift duration <=12 hours; no overlapping scheduled shifts and >=11 hours between shifts. Leave requests are inclusive weekdays within one calendar year, exclude no modeled holidays and reserve balance while submitted. Timesheets cap at 12 hours/day and 48 hours per Monday–Sunday week; approved leave blocks time. |
| Expense rules | One line per claim, required receipt reference, exact two-decimal amount, illustrative cap 500.00 in entity currency. Approval does not reimburse or post. |
| Payroll example | Monthly register sums approved hours per employee. Gross = `roundHalfUp(hours * illustrative hourly rate, 2)`; illustrative withholding = `roundHalfUp(gross * 0.10, 2)`; net = gross − withholding. A draft preview locks the period; `APPROVED` remains a simulation and never posts a journal, files tax or sends payment. |
| Role/privacy | Current demo actors provide only `ADMIN`/`VIEWER`; all workforce rows and hourly/payroll data are admin-only. No bank, tax or government identifiers are collected. This is a demo boundary, not a production HR privacy claim. |
| Transaction/posting | Workforce owns employee/team, shift, leave, time, expense and payroll register writes plus history and Platform audit atomically. Accounting is a dependency but no final journal or reimbursement occurs without accepted Finance/Workflow contracts. |
| Consumer expectations | Integration/Reporting may review and propose changes, but must treat this API and the Projects time/expense snapshot payload as PROPOSED until accepted/merged. Downstream must preserve Workforce source IDs and approvals, use entity currency, and never duplicate attendance/time or expense ownership in Projects. |

### Workforce/Projects timesheet boundary — PROPOSED

Projects currently exposes proposed commands to import immutable snapshots from approved Workforce timesheet/expense lines. These are costing/billable snapshots only, not attendance or payroll time. Workforce remains authoritative for employee identity, attendance, leave, timesheets and expense claims; direct allocation references and event/orchestration semantics remain pending review. No duplicate cross-module timesheet record should be created.

### Assets register and depreciation — PROPOSED / REGISTER PREVIEWS IMPLEMENTED; POSTING BLOCKED

| Item | Proposal |
| --- | --- |
| Module | `erp-assets` / `org.kitchensink.erp.assets`; direct dependencies foundation, platform, Catalog, Accounting only; migration range `V19001`–`V19999`. |
| Implementation | Module and tests committed as `eb4cf9a`; Core registration commit `d9813bd` is separate. API/consumer acceptance remains pending. |
| Public API | `org.kitchensink.erp.assets.api.AssetService` proposal: `registerAcquisition`, `activateAsset`, `searchAssets`, `asset`, `previewDepreciation`, `approveDepreciationPreview`, `reviseEstimates`, `transferAsset`, `recordImpairment`, `recordMaintenance`, `disposeAsset`, `closeAssetPeriod`, and `registerSummary`. Acquisition references a same-entity Catalog SKU via `CatalogService.sku`; cost-center transfers resolve through Accounting's public cost-center API. |
| Depreciation | Monthly schedule supports `STRAIGHT_LINE` and `DECLINING_BALANCE`; dates are inclusive. Straight-line monthly base = `(cost − residual) / usefulLifeMonths`; declining balance monthly base = opening carrying value × annualRate / 12. Both are prorated by in-service days / calendar-month days for partial periods, rounded HALF_UP to cents per asset-period, and capped at carrying value less residual. Final period is clamped to exact depreciable base. |
| Estimates and events | Estimate changes are prospective and effective-dated; already generated previews are immutable. Impairment is a separately approved decrease to carrying value, never a depreciation row. Transfers are within one entity/cost center; cross-entity movement requires intercompany orchestration and is out of this proposal. Disposal prevents future depreciation and records non-posting proceeds/gain-loss estimates. |
| Posting boundary | Finance confirms `AccountRole` currently exposes only CASH, AR, AP, INVENTORY, RECEIPT_ACCRUAL, VAT, REVENUE, COGS and EXPENSE—no specific fixed-asset, accumulated-depreciation or disposal gain/loss roles. Request Finance/Core mappings before final posting. No mapping is invented and no asset/depreciation journal is posted in this slice. Register/depreciation states must be labeled PREVIEW/NOT_POSTED until Workflow accepts atomic posting ownership. |
| Required tests | Exact depreciable base and accumulated depreciation, partial-period/residual rounding, both methods, estimate revision effective dates, impairment cap, no depreciation after disposal, duplicate run retry/changed-key conflict, period close lock, entity isolation, transaction rollback, and Catalog/Accounting public-API validation. |
| Consumer expectations | Finance/Core must confirm account-role additions and fixed-asset posting map; Integration/Workflow must confirm source keys and transaction boundary. Keep this proposal PROPOSED and safe-register/previews only until accepted. |

## Dependencies and unresolved integrations

- CRM, Catalog, Pricing, Accounting, and shared UI fragment contracts are present in this checkout; source IDs and exact dependencies are described in `docs/module-dependencies.md` and the UI handoff.
- Integration/Reporting has no published consuming contract in this worktree. No external acceptance or merge is implied by this proposal.
- Workflow prompt 23 is not registered. Project milestone billing, workforce payroll journals, and asset depreciation journals remain non-posting previews until their owner-approved source mappings and transactional orchestration are available.
- Accounting account roles for payroll/fixed assets must be checked with Finance before posting implementations; Operations will not extend Accounting-owned types or create a parallel journal path.
- Shared UI owner: add Projects `/projects` and Workforce `/workforce` navigation entries under the published People & Projects group. Routes/screens already render through shared UI fragments; do not duplicate the shell.

## Requested review order

1. Core review registration commits `c657007` / `978e947` and update the dependency graph/migration order.
2. UI add the Projects and Workforce navigation links.
3. Integration and Reporting review both APIs and the Projects/Workforce time-allocation boundary.
4. Finance/Core accept fixed-asset role mappings and the Assets preview contract.
5. Finance/Integration confirm payroll/fixed-asset posting mappings and Workflow source-key/transaction semantics before any final posting operation.
