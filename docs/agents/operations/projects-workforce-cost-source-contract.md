<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Projects cost snapshots from approved Workforce sources

AI-generated educational example. Not production software.

**Status: PROPOSED — no Projects/Workforce cost-import workflow is available.**
This is the corrected Operations proposal for #364, checked against current
integrated source `6636d03faf1ed8214a277aa14c34f797d38af96c`. Core #591
accepted the previous document blob
`f1d4cb4ba7088c96668719427d87090461152c60` at
`da322b95a298a3b22bebc2bc5fd9f1908d1220ab` within its stated scope;
Integration #592 revised that same revision because Projects source uniqueness
does not distinguish overlapping Workforce time-entry and expense-claim IDs.
This correction addresses that finding; neither prior decision accepts this
exact revision. Request fresh exact-revision decisions from Core, Integration,
Projects, and Workforce before treating this contract as accepted.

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

The `erp-workflow` module is registered and included in the application's JPMS
graph, but it has no JPMS dependency on Projects or Workforce and exports no
cost-source import API. Therefore it does not provide the Projects/Workforce
orchestration needed by `#378`, which remains blocked pending accepted
semantics and actual source/coordinator capabilities. Both modules require an
`ADMIN` actor for source and cost writes; pass the authenticated administrator
through their public APIs. There is no accepted synthetic integration
principal or separation-of-duties guarantee.

## Source kind, identity, and approval evidence

Each current Workforce time entry and expense claim has one line. Their tables
generate IDs independently, so an entity can validly have a time entry and an
expense claim with the same numeric ID. Passing that actual ID as both the
Projects source document and source line ID preserves the source ID but does
not distinguish the two source kinds.

At the reviewed baseline, `ProjectsService.recordApprovedTimeSnapshot` and
`recordApprovedExpenseSnapshot` accept source document/line IDs but no explicit
source kind, and `ProjectCostSnapshot` does not expose one. Migration
`V17003__projects_approved_cost_snapshots.sql` constrains `source_module` to
`WORKFORCE` and uniquely keys `(entity_id, source_module, source_document_id,
source_line_id)`; `cost_type` is not part of that key. The current service also
hardcodes `WORKFORCE` in its lookup and insert. Thus two same-entity sources
with the same numeric document/line IDs collide even when their source DTOs
and references differ. A Workflow key containing source kind alone does not
fix the Projects-side collision.

The proposed future contract requires a stable, explicit source-kind
discriminator for each import, at least `TIME_ENTRY` and `EXPENSE_CLAIM` under
the `WORKFORCE` source module. The discriminator must be present in the public
Projects command and returned snapshot identity, participate in replay
comparison, and be persisted in the durable source key
`(entityId, sourceModule, sourceKind, sourceDocumentId, sourceLineId)`. The
exact Java representation belongs to the Projects owner; this proposal adds
no API. Do not infer the persisted source kind solely from the method name,
`cost_type`, source reference, or a Workflow-only relationship. A same-entity
time entry and expense claim with equal numeric IDs are distinct sources; an
exact replay of either returns its own snapshot, while a changed payload or a
same-kind duplicate submitted under a second key is a conflict. Any future
schema change must use a new migration and preserve existing snapshots;
applied `V17003` is immutable.

Preserve the actual Workforce `reference` as both the Projects source
reference and `approvalReference`; obtain `approvedBy` from the matched source's
`decidedBy` only after verifying `entityId` and `status == APPROVED` through
Workforce APIs.

| Source DTO | Proposed source kind | Projects document ID / line ID | Source reference / approval reference | Approver |
| --- | --- | --- | --- |
| `WorkforceTimeEntry` | `TIME_ENTRY` | `entry.id()` / `entry.id()` | `entry.reference()` / `entry.reference()` | `entry.decidedBy()` |
| `WorkforceExpenseClaim` | `EXPENSE_CLAIM` | `claim.id()` / `claim.id()` | `claim.reference()` / `claim.reference()` | `claim.decidedBy()` |

Core #591's prior, limited decision accepted the source ID, verified approval
status, actual decider, and available Workforce decision note without requiring
a separate approval-event ID. That decision does not accept the new source-kind
key. The current DTOs have no durable approval-event ID or `decidedAt`, and
Projects has no decision note field. The Workforce source remains the authority
for its decision note.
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
  maps to `sourceKind=TIME_ENTRY`, `timesheetId=441`, `timesheetLineId=441`,
  `timesheetReference=WT-441`, `approvalReference=WT-441`, and the actual
  `decidedBy`. A fictional approved claim in the same entity may also have
  `id=441`; it maps to `sourceKind=EXPENSE_CLAIM`, `claimId=441`,
  `claimLineId=441`, and its own reference/approver. They are distinct sources
  only when the source kind participates in the Projects public and persisted
  identity; the current document/line key would collide. **The time entry
  still cannot be imported:** it has no immutable per-entry cost amount, and
  its project/task references alone do not provide one.
- The claim remains eligible for a future snapshot only after an administrator
  explicitly selects a matching same-entity project/task and Workflow persists
  that target choice and audit.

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
target path, and Projects/Workforce Workflow import path are residual gates
for `#378`.

## Replay and transaction contract

Workflow keys each original import by `(entityId, sourceKind, sourceId)`. An
exact replay of the same key and full payload returns the same Projects
snapshot and Workflow link. Projects must independently persist and enforce
the typed source key `(entityId, WORKFORCE, sourceKind, sourceDocumentId,
sourceLineId)`; a Workflow key cannot replace this Projects-owned uniqueness.
Reuse with changed source kind, source, target, date, quantity, amount,
currency, reference, or approver fails. A second idempotency key for the same
typed Projects source key also fails, while different source kinds with the
same numeric document/line IDs remain distinct. A correction/reversal, once
supported, has its own source ID and key and links to the original snapshot;
it never edits or deletes that snapshot.

Once an accepted Projects/Workforce Workflow coordinator is implemented, it
must validate approval, entity, target, and reversal history through public
APIs, call the appropriate Projects snapshot command, and persist its
relationship/history and audit within one shared-database Spring
`PROPAGATION_REQUIRED` transaction. No `REQUIRES_NEW`,
foreign-table write, or unapproved compensation is permitted. Failure after a
Projects or Workflow write rolls back those writes and audit together; the
Workforce approved source remains unchanged. Exact retry after rollback may
succeed; retry after commit returns the same result. The current Projects and
Workforce transactions/tests are module-local. The registered Workflow module
does not coordinate these modules or establish this cross-module behavior.

## Evidence and required future tests

Reviewed at current integrated baseline `6636d03faf1ed8214a277aa14c34f797d38af96c`:
`V18001__workforce_core.sql` gives time entries and expense claims independent
identity columns. `V17003__projects_approved_cost_snapshots.sql` and
`JdbcProjectsService` omit source kind from the source key. The existing
`ProjectsCostSnapshotRegressionTest` covers local exact/conflicting replay,
duplicate source pairs, currency rejection, and rollback, but uses different
IDs for its same-entity time and expense rows; it does not cover the collision
or typed replay. Its synthetic `WF-APP-*` approval strings do not prove source
identity. `WorkforceRecoveryRegressionTest` covers local full-reversal
retry/rollback and confirms the approved source is retained. These tests do
not establish cross-module verification, target mapping, time cost, reversal
import, or transaction rollback.

Before enabling an import, add real integrated tests for unapproved/foreign
sources and actors; exact identity/approval mapping; absent/mismatched project,
task, employee and expense target; changed replay and duplicate source pair;
exact scale/date/currency boundaries; and the source-kind collision case: for
one entity, a time entry and an expense claim with the same numeric ID and line
ID are both stored as distinct typed sources, each exact replay returns its
own snapshot, and changed or same-kind duplicate replays fail. Verify the kind
persists after reload, changed payloads fail, and a duplicate same-kind source
under another idempotency key is rejected. Add any schema upgrade coverage in
a new migration, never by editing `V17003`. Also cover missing time cost basis; pre-existing
and concurrent reversal; unsupported expense correction; and injected failure
after source validation, Projects snapshot, Workflow link, and audit. Verify
the source remains unchanged, all local writes roll back, exact retry succeeds,
and persisted snapshots/links reload. Keep `#378` blocked until the affected
owners accept this exact contract and the actual cost producer, reversal
boundary, target flow, and Projects/Workforce Workflow integration are
available.

### Correction KS-REC-191 — reversible Workforce approver mapping

Status: **PROPOSED**. This append-only correction supersedes the earlier direct
`decidedBy()` to `approvedBy` mapping and worked examples where they conflict.
It changes no application code, public API, Projects validation rule, or
database schema. The source reference, approval reference, and source IDs remain
the actual values returned by Workforce.

#### Mapping rule

For a verified, same-entity Workforce source with `status == APPROVED`, Workflow
must map the source's actual non-null `decidedBy` value to the Projects
`approvedBy` field as `ASCII_UPPER(decidedBy)`; in Java, use
`decidedBy.toUpperCase(Locale.ROOT)`. The source value must match Platform's
local-persona identifier alphabet
`[a-z0-9][a-z0-9_-]{0,39}`; do not trim, case-normalize before validation, or
substitute another actor. Projects accepts `[A-Z0-9][A-Z0-9_-]{0,39}`. The
alphabets differ only by ASCII letter case, so this mapping preserves length
and is a bijection from the complete Platform identifier domain onto the
Projects reference domain. Its exact inverse for a mapped value is
`ASCII_LOWER(approvedBy)`; in Java, use `approvedBy.toLowerCase(Locale.ROOT)`
to recover the original `decidedBy` value.

Apply the mapping only at the Workflow-to-Projects boundary, after validating
the source's entity and approval status. `approvedBy` is the reversible
representation of the actual Workforce decider, not a replacement approver.
Never derive it from the Workflow caller, a display name, a hard-coded or
synthetic identifier, or any value other than the matched source's
`decidedBy`. Reject a null or malformed source value; do not invent a fallback.

| Workforce `decidedBy` | Projects `approvedBy` | Inverse result |
| --- | --- | --- |
| `admin` | `ADMIN` | `admin` |
| `workflow_bot-2` | `WORKFLOW_BOT-2` | `workflow_bot-2` |
| `a_9` | `A_9` | `a_9` |

For example, an approved claim with `reference=EXP-441` and `decidedBy=admin`
keeps `approvalReference=EXP-441` and passes `approvedBy=ADMIN` to Projects;
lower-casing that mapped value recovers `admin`. The earlier example's
`decidedBy()` value is therefore not copied verbatim into `approvedBy`.

Workflow must apply this deterministic mapping before building the Projects
command and use the mapped `approvedBy` in the complete replay comparison. An
exact retry of the same approved source therefore presents the same mapped
value; a changed approver changes the payload and must conflict. Do not compare
raw lowercase `decidedBy` against the mapped Projects field or bypass Projects'
existing validation. For the mapping function, reject `null`, `Admin`,
`-admin`, whitespace, and values longer than 40 characters; do not silently
repair them.

This proposal does not widen Projects' alphabet or authorize import. Request
exact-blob `ACCEPT` or `REVISE` decisions from Core and Integration on #378
after publishing the correction. Keep #378 blocked until the affected owners
accept the applicable contract and the required producers and Workflow import
are implemented and integrated.