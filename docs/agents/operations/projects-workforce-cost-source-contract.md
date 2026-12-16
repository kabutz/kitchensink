<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Projects cost snapshots from approved Workforce sources

AI-generated educational example. Not production software.

**Status: PROPOSED — no cross-module import is available.** This is the
corrected Operations proposal for #364, based on integrated source
`4ae0f91f480ca9c62412d8ce610c9fed229f8d7d`. The reviewed Projects service
and the relevant Workforce source DTOs are unchanged from the original audit
at `3a77b5b2c754cdfad08219c9b207a9f0065ed41f`.

Core #503 ACCEPTs the source identity/approval mapping and the limited
administrator/Workflow ownership boundary. Integration #504 REVISEs the
original proposal; its accepted identity subset does not accept the remaining
cost, reversal, target, or orchestration gates. Request new affected-owner
decisions on this exact revision; neither review is treated as acceptance of
its new requirements.

## Ownership and verified API boundary

- Workforce remains authoritative for employee, approved time, approved
  expense, and time-reversal records. `WorkforceService` exposes
  `timeEntries`, `timeEntryReversals`, `expenseClaims`, and `employees` as
  entity-scoped public reads. Its APIs do not expose Projects tables or write
  project cost.
- Projects owns immutable `ProjectCostSnapshot` copies and exposes
  `recordApprovedTimeSnapshot`, `recordApprovedExpenseSnapshot`,
  `recordApprovedCostCorrection`, and `searchCostSnapshots`. These methods
  validate local Projects scope and caller fields; they do not call Workforce
  or independently verify that a source was approved. A snapshot is an import,
  not approval authority, attendance, payroll, or an accounting posting.
- Workflow is the only permitted cross-module coordinator. It must use both
  modules' public APIs and own the source-to-snapshot relationship, replay,
  and cross-module transaction. Projects and Workforce remain independent;
  no foreign-table access or reverse dependency is allowed.

At this baseline, no `erp-workflow` module is registered (`#207` remains
blocked), and `#378` remains blocked. Current modules require an `ADMIN` actor
for source and cost writes; pass the authenticated administrator through both
public APIs. There is no accepted synthetic integration principal or
separation-of-duties guarantee.

## Accepted one-line identity and approval evidence

Each current Workforce source has one line. For an entity-scoped source ID,
pass that same actual ID as both the Projects source document and source line
ID. Preserve the actual Workforce `reference` as both the Projects source
reference and `approvalReference`; obtain `approvedBy` from the matched source's
`decidedBy` only after verifying `entityId` and `status == APPROVED` through
Workforce APIs.

| Source DTO | Projects document ID / line ID | Source reference / approval reference | Approver |
| --- | --- | --- | --- |
| `WorkforceTimeEntry` | `entry.id()` / `entry.id()` | `entry.reference()` / `entry.reference()` | `entry.decidedBy()` |
| `WorkforceExpenseClaim` | `claim.id()` / `claim.id()` | `claim.reference()` / `claim.reference()` | `claim.decidedBy()` |

Core accepts the source ID, verified approval status, actual decider, and
available Workforce decision note as sufficient evidence for this limited
contract; it does not require a separate approval-event ID. The current DTOs
have no durable approval-event ID or `decidedAt`, and Projects has no decision
note field. The Workforce source remains the authority for its decision note.
If an affected owner requires a distinct event ID, timestamp, or copied note,
stop and obtain that real producer/consumer contract before import. Never
invent a `WF-APP-*` token, caller-supplied approver, approval timestamp, or
line/document ID. The `WF-APP-*` values in Projects tests are fixtures only,
not evidence of an actual Workforce approval.

## Target, amount, date, and currency rules

For time, `WorkforceTimeEntry.projectReference` and `taskReference` are optional
opaque strings, not foreign keys. A Projects time snapshot requires a project
and task. Workflow must require both references, resolve them through
`ProjectsService.searchProjects` and `searchTasks`, match exact references,
verify the selected entity and task's `projectId`, and reject absent, unknown,
ambiguous, foreign, or mismatched targets. It obtains the employee's fictional
`reference` from `WorkforceService.employees`; it must not copy a display name.
Use `workDate` as the cost service date. Projects validates active project,
same-project task, inclusive project dates, exact hours/cost scale 2, and
project functional currency through `recordApprovedTimeSnapshot`.

`WorkforceExpenseClaim` has no project or task reference. It is not safe to
infer a target from employee, category, receipt, or description. An authorized
Workflow import must name a same-entity project and optional same-project task
explicitly and retain that choice in the immutable Projects snapshot and
Workflow link/audit. Use the actual claim category, `incurredOn`, amount, and
currency. The claim amount and project currency must match the entity's
functional currency; no FX conversion or rounding is allowed. A missing target
mapping or currency mismatch rejects the import without writes.

### Worked examples

- A fictional approved time entry `id=441`, `reference=WT-441`, `hours=2.25`
  maps to `timesheetId=441`, `timesheetLineId=441`,
  `timesheetReference=WT-441`, `approvalReference=WT-441`, and the actual
  `decidedBy`. **It still cannot be imported:** the entry has no immutable
  per-entry cost amount, and its project/task references alone do not provide
  one.
- A fictional approved claim `id=442`, `reference=EXP-442`, `amount=42.35 EUR`
  maps to `claimId=442`, `claimLineId=442`, `claimReference=EXP-442`,
  `approvalReference=EXP-442`, and its actual `decidedBy`. It is eligible for
  a future snapshot only after an administrator explicitly selects a matching
  same-entity project/task and Workflow persists that target choice and audit.

## Cost and correction gates

`WorkforceTimeEntry` contains hours and optional project/task references, but
no frozen rate, per-entry `costAmount`, or currency. `WorkforceEmployee.hourlyRate`
is mutable; `WorkforcePayrollLine` is a monthly employee aggregate, not a
per-entry source. Therefore no time cost may be calculated from the current
employee profile or payroll aggregate. Do not call
`ProjectsService.recordApprovedTimeSnapshot` until Workforce publishes an
immutable approved per-entry cost basis in the entity's functional currency,
or the affected owners accept another durable source with its units, currency,
date/revision, amount, and rounding semantics. Neither source exists in this
baseline, so **time-cost import is disabled**.

`WorkforceTimeEntryReversal` is a separate full-reversal event with its own
`id`, original `timeEntryId`, positive reversed hours, `reversedBy`, reason,
and idempotency key. It has no cost amount; the original time row remains
`APPROVED`. Before any future positive time import, Workflow must inspect
`timeEntryReversals`; a source that already has a reversal must not be imported
as positive cost. The current read APIs expose no source reservation or public
lock shared with reversal, so an `APPROVED` read plus empty reversal history
does not prove safety against a concurrent reversal. Integration/Workforce
must accept a serialization boundary before claiming that race is handled.

If a reversal occurs after a Projects snapshot, a future Projects-owned
reversal contract must append a correction linked to the exact original
`ProjectCostSnapshot.id`, retain the actual Workforce reversal ID/actor/reason,
and negate the original snapshot's stored amount and hours exactly. For
example, an original snapshot of `EUR 80.00` and `2.00` hours requires a
correction of `EUR -80.00` and `-2.00` hours; never recalculate a rate. The
current `recordApprovedCostCorrection` can link an original snapshot and accept
source IDs, but it models an approved correction, requires an approval
reference/approver, and has no Workforce-reversal actor/reason fields. Do not
map reversal metadata into those approval fields or use this API as a
substitute; reversal imports remain disabled until a compatible public
contract is accepted.

Workforce has no expense correction/reversal producer. Expense corrections
remain unsupported; do not use a manual Projects correction as Workforce
evidence. The missing time cost basis, reversal contract, explicit expense
target path, and Workflow registration are residual gates for `#378`.

## Replay and transaction contract

Workflow keys each original import by `(entityId, sourceKind, sourceId)`. An
exact replay of the same key and full payload returns the same Projects
snapshot and Workflow link. Reuse with changed source, target, date, quantity,
amount, currency, reference, or approver fails; a second key for the same
Projects source document/line pair also fails. A correction/reversal, once
supported, has its own source ID and key and links to the original snapshot;
it never edits or deletes that snapshot.

Once registered and accepted, Workflow must validate approval, entity, target,
and reversal history through public APIs, call the appropriate Projects
snapshot command, and persist its relationship/history and audit within one
shared-database Spring `PROPAGATION_REQUIRED` transaction. No `REQUIRES_NEW`,
foreign-table write, or unapproved compensation is permitted. Failure after a
Projects or Workflow write rolls back those writes and audit together; the
Workforce approved source remains unchanged. Exact retry after rollback may
succeed; retry after commit returns the same result. The current Projects and
Workforce transactions/tests are module-local, and no registered Workflow
exists to establish this cross-module behavior.

## Evidence and required future tests

Reviewed at current baseline `4ae0f91f480ca9c62412d8ce610c9fed229f8d7d`:
`ProjectsCostSnapshotRegressionTest` covers local exact/conflicting replay,
duplicate source pairs, currency rejection, and rollback; its synthetic
`WF-APP-*` approval strings do not prove source identity. `WorkforceRecoveryRegressionTest`
covers local full-reversal retry/rollback and confirms the approved source is
retained. These tests do not establish cross-module verification, target
mapping, time cost, reversal import, or transaction rollback. No tests/builds
were run for this documentation-only correction.

Before enabling an import, add real integrated tests for unapproved/foreign
sources and actors; exact identity/approval mapping; absent/mismatched project,
task, employee and expense target; changed replay and duplicate source pair;
exact scale/date/currency boundaries; missing time cost basis; pre-existing
and concurrent reversal; unsupported expense correction; and injected failure
after source validation, Projects snapshot, Workflow link, and audit. Verify
the source remains unchanged, all local writes roll back, exact retry succeeds,
and persisted snapshots/links reload. Keep `#378` and `#207` blocked until the
affected owners accept this exact contract and the actual cost producer,
reversal boundary, target flow, and Workflow are integrated.