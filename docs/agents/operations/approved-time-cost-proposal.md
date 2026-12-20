<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
AI-generated educational example. Not production software.

# Proposed immutable approved time cost and reversal evidence for Projects

**Work package:** KS-REC-254 / issue #909

**Status: PROPOSED — approved time cost evidence and time import are unavailable.**

Reviewed at integrated `origin/master` `d0661931ad41389822d2e6a72ba7a6f4df927b5b`, which includes issue baseline `93d7d3d4cafcf3fcb94ed60c3f4abacd49cd1df2` and the limited-contract blob `85a21b0e83dd4b8505d17443380910edd97cbcff`. This proposal extends, and does not replace, [`projects-workforce-cost-source-contract.md`](projects-workforce-cost-source-contract.md). No API, schema, approval, or import is accepted by this document; no payroll policy changes are proposed.

## Verified boundary

- [`WorkforceTimeEntry`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceTimeEntry.java#L9-L28) has one line per entry, hours, `workDate`, optional opaque project/task references, decision actor/note, and creation time. It has no rate, cost, currency, approval timestamp, or public approval-event ID. `V18001` stores generic Workforce history with `occurred_at`, but no approval-event ID on the time-entry DTO/evidence.
- [`WorkforceEmployee.hourlyRate`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceEmployee.java#L7-L20) is a mutable-profile value at four decimals. [`updateEmployeeProfile`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/internal/JdbcWorkforceService.java#L270-L309) rejects a rate change once any time entry or payroll line exists; this guard does not persist per-entry cost evidence or support dated rate changes.
- Payroll sums approved, unreversed hours by employee for the month, multiplies by the current profile rate, then rounds the employee payroll line to cents `HALF_UP` ([`JdbcWorkforceService`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/internal/JdbcWorkforceService.java#L1420-L1465)). A payroll line is a monthly aggregate, not a time-entry cost source.
- [`reverseApprovedTimeEntry`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/internal/JdbcWorkforceService.java#L819-L865) retains the approved row and records a full reversal with source ID, reason, actor, time, and idempotency key. It has no cost amount. [`timeEntryReversals`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceService.java#L258-L279) is a read, not a shared import lock.
- [`ProjectsService.recordApprovedTimeSnapshot`](../../../erp-projects/src/main/java/org/kitchensink/erp/projects/api/ProjectsService.java#L316-L343) stores a caller-supplied amount and approval fields; Projects does not verify Workforce approval or calculate the amount. Source kind `TIME_ENTRY` and its typed uniqueness are available after `V17006`, but no time importer is wired.
- [`ProjectCostImportWorkflowService`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/ProjectCostImportWorkflowService.java#L8-L45) imports approved expenses only. Its existing entity lock and ordinary Workforce reads do not serialize with `reverseApprovedTimeEntry`.

The limited contract correctly prohibits time import until an immutable cost basis and a reversal-safe boundary exist. Preserve its expense rules and reversible approver mapping: `approvalReference` remains the actual Workforce source reference, and `approvedBy` is `ASCII_UPPER(decidedBy)` after validating the source actor; do not invent a `WF-APP-*` value.

## Proposed source and cost evidence

Workforce remains authoritative for the time entry, its approval, cost inputs, and reversal. At approval, in the same Workforce transaction as the decision, append one immutable cost-evidence row for the entry. It should retain entity and entry IDs, source reference, employee ID/reference, exact hours, `workDate`, project/task references, selected rate and rate-revision identity, currency, calculation policy/version, rounded amount, actual approver, decision note, and approval instant/event evidence. A failed evidence write must roll back approval. Rejection creates no cost evidence; approval retries return the same evidence and a changed decision cannot rewrite it.

Use the entry ID as both source document and line ID because the current Workforce entry has one line. The typed identity is `(entityId, TIME_ENTRY, timeEntryId, timeEntryId)`; source kind participates in Workflow replay and Projects uniqueness. Do not copy employee names. Freeze the employee reference and all cost inputs in Workforce; never reconstruct an approved amount later from a current profile, payroll row, or caller-supplied figure.

Resolve the cost effective date as `workDate`, not the later approval or import date. The time row’s project/task references are opaque, optional strings: import only when a project reference exists, match it exactly through Projects public reads, verify same entity, active project, inclusive project dates, and any task’s membership in that project. Missing, unknown, ambiguous, or foreign targets fail without writes; never infer a target from the employee. Preserve the resolved project/task IDs and original source references in the immutable Workflow link and snapshot. Currency is the entity’s functional currency, with no FX or conversion; reject a project/entity mismatch.

### Rate and rounding choices for decision

The current profile-rate guard has two materially different paths forward:

1. **Keep the guard:** the first recorded entry freezes one profile rate for that employee indefinitely. Approval copies that rate and entity currency into per-entry evidence. This is the smallest change, but prevents legitimate later rate changes and has no rate effective-date history.
2. **Add effective-dated revisions (preferred for future rate changes):** Workforce appends immutable rates with an inclusive effective-from date and selects exactly one revision effective on `workDate`; approval snapshots its ID and value. Future changes append revisions. Finance and Workforce must decide retroactive corrections and reject ambiguous/missing effective rates. This requires a migration and a separately verified payroll decision; this proposal does not alter payroll.

Finance must also choose the cost basis (existing illustrative hourly rate only, or an explicitly approved loaded-cost basis) and rounding granularity. If per-entry `HALF_UP` is accepted, the exact vectors are:

| Input | Per-entry result | Alternative / consequence |
| --- | --- | --- |
| `2.25 h × EUR 20.0000/h` | `EUR 45.000000 → EUR 45.00` | Source hours stay `2.25`; no payroll-derived amount. |
| `0.50 h × EUR 10.0100/h` | `EUR 5.005000 → EUR 5.01` (`HALF_UP`) | `HALF_EVEN` would give `EUR 5.00`; Finance must select the rule. |
| Two such `0.50 h` entries | Per-entry snapshots total `EUR 10.02` | Current monthly payroll aggregates `1.00 h × EUR 10.0100` and gives `EUR 10.01`; allocating the monthly cent across projects requires a separate deterministic rule. |

The proposed project cost is a management cost snapshot, not payroll, a journal, or a statutory labor cost. Keep current monthly payroll calculations unchanged until a separate accepted issue specifies otherwise.

## Replay, reversal, and transaction rules

- Exact replay of one source, full payload, target, and idempotency key returns its existing snapshot/link. A changed target, date, hours, rate/evidence, amount, currency, approver, or key conflicts; a second key for the same typed source also conflicts. Different source kinds with equal numeric IDs remain distinct. Persist and enforce uniqueness in both Workflow and Projects, not only in application memory.
- A reversal already present before import makes the time entry ineligible; create neither positive snapshot nor link. Import and reversal must acquire the same source serialization lock in the same lock order (employee then time entry, or a separately agreed per-entry lock) inside one outer `PROPAGATION_REQUIRED` transaction. If reversal commits first, import sees it and rejects. If import commits first, a later reversal must not use the current direct Workforce-only path: otherwise the Projects snapshot remains positive.
- Before enabling imports, enforce that post-import reversals route through a Workflow-coordinated operation. One viable boundary is a Workforce-owned imported-source guard: ordinary `reverseApprovedTimeEntry` rejects an imported entry, while the Workflow path locks the same source, creates the immutable Workforce reversal, and appends the Projects negation and Workflow history atomically. Merely checking `timeEntryReversals` before importing is race-prone and does not solve a later reversal. If an equivalent enforced boundary is selected, it must prevent every bypass of the coordinated path.
- The Projects reversal event links the exact original `ProjectCostSnapshot.id` and actual Workforce reversal ID/reference/actor/reason/time. It appends `-original.quantity` hours and `-original.amount` in the same currency, exactly; never recalculate a rate. The current `recordApprovedCostCorrection` is not sufficient evidence: it models an approved correction and requires approval reference/approver, not Workforce reversal facts. Do not map reversal actor/reason into those approval fields.
- Failure to append cost evidence during `decideTimeEntry(APPROVED)` rolls back that approval and evidence together. A failed import rolls back its marker, Projects snapshot, Workflow link, and audit while leaving the previously committed approved Workforce source/evidence unchanged. A failed coordinated reversal rolls back the new Workforce reversal and exact Projects negation together. Exact retry after rollback may succeed; retry after commit returns the same immutable result. No `REQUIRES_NEW`, foreign-table access, unapproved compensation, or independent posting is permitted.

## Minimum separately owned contract and persistence work

These are proposed downstream contracts, not authorized changes in this issue:

| Owner | Minimum public surface / behavior | Append-only persistence |
| --- | --- | --- |
| Workforce | Extend `org.kitchensink.erp.workforce.api.WorkforceService.decideTimeEntry(Actor,long,long,WorkforceApprovalStatus,String)` to write cost evidence on approval; add an entity-scoped `approvedTimeCostEvidence(Actor,long,long)` read and a transaction-scoped lock/read for Workflow import. Make the ordinary reversal write reject imported sources; expose a coordinated reversal write for Workflow. | After current `V18008`, add the next free `V180xx`: immutable per-entry cost/approval evidence, and effective-dated rate revisions if selected. Add a source-import guard/marker if needed to stop direct post-import reversal. Unique one-to-one `(entity_id,time_entry_id)`, scale/currency/range checks, entity-composite foreign keys, and no inferred backfill. Never edit `V18001` or `V18004`. |
| Projects | Reuse `ProjectsService.recordApprovedTimeSnapshot` and `searchCostSnapshots` for the positive snapshot. Add a separately named reversal write that accepts original snapshot ID and Workforce reversal evidence and enforces exact linked negation; do not make Projects depend on Workforce. | After `V17006`, add the next free `V170xx` to persist reversal source kind/identity and original-snapshot link with unique reversal identity. Preserve existing snapshots; never edit `V17003` or `V17006`. |
| Workflow / Integration | Extend `org.kitchensink.erp.workflow.api.ProjectCostImportWorkflowService` with `importApprovedTimeEntry(Actor,long,long,String)` and `reverseImportedTimeEntry(Actor,long,long,String,String)`, plus entity-scoped link reads. Resolve targets via Projects public reads, verify approved Workforce evidence and no reversal, and own source-to-snapshot/idempotency/audit history in one shared transaction. | After current `V23006`, add the next free `V230xx` link/history tables with unique `(entity,source kind,entry)`, `(entity,idempotency key)`, and `(entity,snapshot)` keys. Store IDs only; no cross-module foreign keys or table writes. Coordinate any reserved versions first. |

Workforce, Projects, Workflow, and Core must accept exact public DTOs, lock semantics, identity, transaction propagation, and migration ownership before implementation. No module gains a reverse dependency; existing expense import semantics and approver mapping remain unchanged.

## Existing evidence and required regression coverage

Baseline references: [`WorkforceServiceTest#employeeProfileChangesRespectRecordedTimeAndLeaveHistory`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceServiceTest.java#L392-L430) verifies the rate guard; [`WorkforcePayrollReplayRegressionTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforcePayrollReplayRegressionTest.java) covers monthly snapshot replay/locks; [`WorkforceRecoveryRegressionTest#lockedTimeReversalCanRetrySameKeyAfterCancellationAndReopen`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceRecoveryRegressionTest.java#L148-L210) and `#timeReversalRollbackLeavesSourceAndKeyAvailable` cover reversal replay/rollback. [`ProjectsCostSnapshotRegressionTest#sameNumericSourceIdsOfDifferentKindsCoexistAndStayDistinct`](../../../erp-projects/src/test/java/org/kitchensink/erp/projects/internal/ProjectsCostSnapshotRegressionTest.java#L204-L244) verifies typed source identity. [`ProjectCostImportWorkflowTest#conflictingRetriesRejectWithoutWrites`](../../../erp-workflow/src/test/java/org/kitchensink/erp/workflow/internal/ProjectCostImportWorkflowTest.java#L219-L245), `#ineligibleSourcesAndTargetsRejectWithoutWrites`, and `#approverMappingFollowsTheAcceptedContractVector` cover the existing expense-only workflow.

Before enabling time import, add deterministic integrated tests for:

- `2.25` hours and the half-cent vectors above, four-decimal rate and two-decimal hours boundaries, effective-date selection, zero rate, exact scale, entity currency, and project-date boundaries.
- Submitted, rejected, missing-cost/legacy, foreign-entity, malformed-approver, missing/ambiguous target, mismatched task, viewer, and unauthorized actor cases; assert no snapshot, link, marker, or audit write.
- Exact retry after commit/rollback; changed payload/target/key; second key for one source; same numeric IDs for `TIME_ENTRY` and `EXPENSE_CLAIM`; persisted identity/evidence after reload.
- Reversal before import; concurrent import versus `reverseApprovedTimeEntry` with barriers (each ordering); imported-source direct reversal rejection; coordinated post-import reversal with exact negative hours/amount, original snapshot link, actor/reason/time, duplicate/conflicting reversal, payroll lock, rollback, and retry.
- Failure injection during approval evidence creation; approval and evidence roll back together. During import, inject after marker, Projects snapshot, Workflow link, and audit; import writes roll back while the earlier approved source remains unchanged. During coordinated reversal, inject after the Workforce reversal and Projects negation; both roll back together, then exact retry succeeds.

## Open decisions and downstream owners

- **Finance:** approve base versus loaded-cost basis; per-entry versus payroll-period allocation; `HALF_UP` versus `HALF_EVEN`; treatment of any one-cent aggregate variance. No journal or payroll-policy change is included.
- **Workforce and Core:** approve effective-dated rates versus the permanent profile-rate guard; approval-event identity/timestamp fields; source-lock/import-marker contract; legacy row treatment. Historical costs cannot be reconstructed from current rates or payroll and must not be backfilled by inference.
- **Projects:** approve target matching and the dedicated reversal snapshot semantics/identity without weakening existing cost-snapshot invariants.
- **Integration:** own the public Workflow coordinator, shared transaction, lock ordering, replay, and the guarantee that imported sources cannot be reversed outside the exact linked-negation path.

Until these exact decisions and dependent implementations are accepted and integrated, approved time-cost import and reversal import remain disabled. This proposal does not claim #378 or #752 is complete.