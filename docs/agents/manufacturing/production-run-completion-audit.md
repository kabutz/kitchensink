<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Production-run completion audit

AI-generated educational example. Not production software.

## Audit basis and conclusion

**Integrated baseline:** `origin/master` `bfa4b936d8c3b2f3ccd47d4d8bffb3a42b93e766`.
Workflow genealogy PR #1545 (issue #380) is integrated at
`b263af75567ef654acaf0491e4407c1650e321ee`. QA acceptance PR #1544 is integrated
at `6c6b9beac9275eb43c84cbde006af3b0a1a17e61`.

**Decision:** A terminal production completion remains part of the owner-approved
#742 baseline; the entire `COMPLETE` operation is not absent, but the accepted
Workflow-owned atomic close is still missing. Keep #742 blocked and #154 open as
the execution/cost tracking package. Do not close #742 based only on the
existing Manufacturing state guard or the output/return acceptance chain.

The statement in the latest #742 comment and #1551 description that there is no
completion symbol in Manufacturing is outdated: public
`WorkOrderProductionService.complete(Actor, long, long)` is implemented and
tested. It is a transactional Manufacturing state transition, not the
cross-module final-WIP close. `WorkOrderState` explicitly documents that
`COMPLETED` does not receive finished stock. `ProductionRunWorkflowService`
currently exposes `issueComponents` only; no Workflow completion command
reconciles final WIP and invokes the Manufacturing transition in one close
transaction.

Owner decisions remain consistent with a close command: operation actual
minutes may be explicitly zero; an order without frozen routing cannot
complete; and the residual quantity/value remains WIP rather than being
silently zeroed or forced into a return. WIP material returns remain in scope
as their separate explicit Workflow operation.

## Integrated acceptance evidence

- **#1053 — accepted finished receipt:** Workflow posts good output through the
  Inventory-owned receipt path from verified Manufacturing output evidence.
  The existing output-report transaction rejects adopting an unrelated
  receipt, verifies the returned movement, and links the posted result.
- **#1054 — output-report orchestration:** Workflow records explicit source
  allocations, Inventory dispositions, the immutable Manufacturing report,
  consumed operation-cost marks, accounting postings and any good-output
  receipt in one transaction. Exact retries replay; changed payloads conflict.
- **#1055 — WIP, scrap and output postings:** material, labor, overhead,
  good-output, scrap and residual-WIP posting effects use the accepted owner
  sources and preserve the WIP/ledger balance. The unallocated remainder is
  retained, not treated as missing cost.
- **#1056 — composition:** the output path's module configuration, migrations
  and composed application wiring are registered and tested.
- **#1529 — WIP material return:** `WipMaterialReturnWorkflowService` persists
  a separately identified, hashed return event and calls Inventory's
  `receiveWipLinkedReturn` in the same transaction as the journal. Restockable
  and non-restockable outcomes consume the same Inventory source-line stream.
  Workflow migration `V23022` is integrated; the earlier return proposal's
  `PROPOSED` status is superseded by this implementation.
- **#1530 / PR #1544 — independent end-to-end acceptance:** the QA test-only
  change verifies component issue, operation confirmation, partial good/scrap/
  rework, receipt, both return outcomes, WIP conservation, replay, rollback and
  file-backed restart through public APIs. The acceptance does not call
  `WorkOrderProductionService.complete` and does not exercise completion racing
  a late output report. PR head `417bbad6fe8846cafc5d59ac6201a55e62584ed9`
  reports focused Maven verification passed.
- **#380 / PR #1545 — genealogy:** actual production genealogy reads are
  implemented in Workflow with stable bounded snapshots. The old #154
  prerequisite that #380 is still needed must be reconciled.

These integrated slices satisfy their bounded output, return, composition and
QA scopes. They do **not** make #742's final WIP close complete.

## Existing completion gate and remaining gap

`WorkOrderProductionService.complete` is `@Transactional` and locks the
work-order row. It currently:

- requires an `IN_PROGRESS` work order with frozen operations;
- requires one active confirmation for every frozen operation;
- rejects any active operation-cost allocation without a Workflow consumption
  mark and requires at least one marked allocation;
- records `COMPLETED` history and a Platform audit event atomically with the
  state update.

`WorkOrderProductionServiceTest.completionRequiresRoutedConfirmedAndConsumedOutput`
verifies that no-route work orders fail, and that zero-minute/zero-cost
confirmations still cannot complete until all allocations are consumed. Zero
minutes themselves are valid explicit actuals under the accepted contract.
`reverseConfirmation` rejects after completion or after either allocation is
consumed; tests cover both barriers. The completion-audit failure test verifies
rollback of the state/history/audit change.

That gate does not read or reconcile Workflow output/return events, Inventory
source-line dispositions, or the resulting WIP balance. Its “consumed output”
condition counts non-null `workflow_reference` marks; it does not itself read a
persisted output report. Nor does it persist a completion request key or final
WIP snapshot. The existing output and return commands are individually
transactional, not one terminal close with that gate.

The output-report path takes the entity lock, then its source/Manufacturing
locks, and rejects a work order that is no longer `IN_PROGRESS`. The standalone
Manufacturing completion method takes the work-order lock only. The row/state
checks protect a late report, but no regression test was found for the
completion-versus-output race, and there is no Workflow close command to
serialize the final WIP read with output and return writes. The terminal
Workflow command must follow the owner-approved order: `legal_entity`, sorted
Inventory source-line locks, then the work-order row; test both interleavings.

The accepted final-state rule is conservation, not forced liquidation: account
for good, scrap, pending rework, restockable/non-restockable returns and the
remaining WIP. The owner specifically decided that residual value remains in
WIP. A close must persist or otherwise return that reconciled remainder; it
must not manufacture a return, erase a residual, or treat a zero amount as
evidence that a source was absent.

## Remaining bounded work

### Implementation slice — Workflow terminal close

- **Owner:** Integration (Workflow), with Manufacturing, Inventory/Logistics
  and Finance/Accounting review; QA independently accepts the composed path.
- **Scope:** Add an entity-scoped Workflow close command with a stable request
  key and immutable result. In one `REQUIRED` transaction, acquire the agreed
  entity/source-line/work-order locks; read actual output, return and operation
  allocation evidence from their owning APIs; verify the accepted quantity and
  cost conservation, including pending rework and residual WIP; then invoke the
  existing `WorkOrderProductionService.complete`. Do not add a competing
  Manufacturing completion command, caller-supplied costs, implicit returns,
  stock adjustments, or variance UI.
- **Acceptance:** reject no-routing/unconfirmed orders and any missing,
  conflicting or inconsistent source evidence with no state, WIP, journal or
  audit effects; allow explicit zero-minute operations only with a real
  consumed output report; preserve residual WIP; return the identical result
  on exact retry and reject changed reuse; prevent late output/return writes
  from passing the close; preserve post-close reversal rejection; verify
  rollback and file-backed reload. Test both output/close race orderings using
  public module APIs and the shared transaction.
- **Migration:** Workflow is currently integrated through `V23023` (genealogy).
  If the close result/request key is persisted as proposed, `V23024` is only a
  candidate; Core must recheck global migration ordering when Planning publishes
  the implementation issue. Do not edit an applied migration.
- **Estimate:** 350–550 production LOC, 450–650 test LOC and 35–55 documentation
  LOC. This is one coherent cross-module transaction and stays within the
  100–750 production-LOC issue target; do not split stock/WIP and ledger
  consistency apart.

### Independent QA follow-up

After the Workflow slice is integrated, QA should independently exercise the
completion API in the composed application, including exact/conflicting retry,
entity/permission denial, injected rollback, restart, zero-minute/no-routing
guards, reversal limits and both late-output race orderings. Estimate: 0
production LOC and 300–450 test LOC; this is a test-only QA assignment, not a
second implementation slice.

## Planning reconciliation

- Keep #742 blocked until the Workflow close and its independent acceptance
  satisfy the remaining atomic `COMPLETE` and final-WIP criteria. Its statement
  that no Manufacturing completion method exists should be narrowed to the
  missing Workflow-level terminal close.
- Keep #154 as the broad execution/cost tracking package; remove #380 as a
  remaining prerequisite because PR #1545 is integrated. Preserve its separate
  cost-variance scope without making unrelated variance UI a close prerequisite.
- #742's title still says the owner cost-source decision is needed, although
  that decision is recorded in its body and effective-dated rates,
  confirmations and allocations are integrated. Planning should reconcile the
  title when updating the blocked aggregate.
- #742's older comment that return-proposal reviews were still pending is
  superseded: #1493–#1495 are closed and #1529 plus the QA acceptance are
  integrated. The existing manufacturing proposal documents retain those older
  baselines and should not be read as current API-availability evidence.

## Verification

This documentation-only audit inspected source and tests at
`origin/master` `bfa4b936d8c3b2f3ccd47d4d8bffb3a42b93e766`; application tests were
not run. PR #1544 reports its focused Maven verification passed. This audit
does not claim to have rerun that suite.