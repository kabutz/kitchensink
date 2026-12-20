<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Durable partial output reports and production genealogy — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-264 / issue #930, under #742 and #154.
- **Status:** **PROPOSED, documentation only.** No Manufacturing output-report API, work-order-linked finished receipt/WIP posting or output-cost split is integrated.
- **Baseline:** `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.
- **Source proposals:** Finance #361 blob `5553c6880e030c14bf50b2d67dd76658bb96ff49`; Manufacturing #774 blob `ca38beb4658b6db02119d17fb48c28ccc15a5d30`. Neither is an adopted posting policy.
- **Related pending work:** #842 / PR #945 (`9a744c13a36e6351012cf2d168e5760c0acce190`) and #929 / PR #944 (`9ffff47d355d6900b3f5ce833f22624f1babd190`) are unmerged; #931 is `status:review`. This proposal does not rely on them.

## 1. Scope and current evidence

An output report is actual-production evidence, distinct from component-issue
`ProductionRun`s. One work order may have many runs and partial reports; one
report may use verified inputs from several runs. Neither proves receipt.

Integrated sources at the baseline:

- `WorkOrderProductionService` releases, records issue runs and confirms frozen
  operations; `ProductionRunLine` preserves verified movement/line, BOM line,
  SKU, unit, quantity, lot/serial, bin and FIFO `extendedCost`.
- Inventory `issue`/`movement` owns stock and movement lines. `openTraceSnapshot`/
  `traceBatch` gives bounded cost/currency/return-line evidence, but no
  work-order/run link or WIP/output allocation.
- `confirmOperation`/`costAllocations` snapshots actual labor/overhead and
  applied rates; `ProductionCostCalculator` previews caller-supplied costs.
- Inventory `postReceipt` makes FIFO layers from caller cost, without WIP proof
  or journals. Workflow `issueComponents` coordinates issues only
  (`legal_entity` → Inventory → work-order row). Quality's supplied
  `QualityLotGenealogyLink` is not verified output evidence; #380 remains blocked.

Specs `14-manufacturing.md`, `06-inventory.md`, `15-quality.md`,
`23-workflow.md` and `05-accounting.md` define future production, stock,
genealogy, transaction and journal requirements, not availability. Architecture
`00-architecture.md` §58 assigns movement to Inventory, journals to Accounting
and coupled posting to Workflow.

## 2. Candidate report, identity and permissions

The immutable entity-scoped report header snapshots generated ID, work order,
per-order sequence, request key/fingerprint, business date, actor and UTC time.
Candidate unique keys are `(entityId, requestKey)` and
`(entityId, workOrderId, sequenceNumber)`. Candidate commands are
`recordOutputReport(Actor, entityId, workOrderId, request)` and
`outputReport(Actor, entityId, reportId)`. Writes require ADMIN/entity access;
reads require entity access. Any broader production role needs owner approval.

Each line records frozen SKU/base unit, exact quantity and disposition
(`GOOD`, `SCRAP` or `REWORK`). Input allocations link report lines to same-entity
`ProductionRunLine`s and exact `(movementId, movementLineNumber)` with allocated
quantity and source-cost result. Reports can span runs and split a run line;
references, SKU or caller IDs alone never prove work-order linkage.

A good-output link records the successful Inventory `postReceipt` movement/
line, canonical SKU, base quantity, lot/serial, date and cost. Inventory owns
those identities; Manufacturing persists the link. Quality #380 reads source-
to-output links through APIs, not supplied `QualityLotGenealogyLink`s. Retain
scrap/rework evidence even when it creates no good-stock receipt.

An exact request-key retry returns saved links without second effects; changed
reuse rejects. Different keys identify reports; the work-order lock serializes
sequence and remaining-capacity checks.

## 3. Partial quantities, genealogy and rework

Use the work order's captured Catalog base unit and exact decimal quantities.
Candidate cumulative reported quantity is `good + scrap + rework` and cannot
exceed planned output. Define:

```
remaining planned quantity = planned quantity - cumulative reported quantity
```

Reject negative quantities, unit mismatch, empty dispositions and over-output
under the work-order lock. Overproduction needs an approved plan amendment.
Remaining planned quantity and remaining WIP cost are distinct; unreported
quantity cannot erase issued material or actual labor/overhead.

Candidate rework rule: count units once against plan, retain them as pending
WIP, then reclassify the referenced quantity to good or scrap without new
capacity. Event shape and Quality approvals are owner decisions; never count
rework twice or silently treat it as good output.

## 4. Actual source costs and unresolved split

Use only exact Inventory issue-line `extendedCost` and accepted Manufacturing
labor/overhead allocation IDs, amounts and currency. Never use BOM/standard
cost, scheduled minutes, current valuation, zero as a missing source or a cost
supplied by the report caller. Do not add a Manufacturing source-line counter:
the latest #361 correction proposes one Inventory-owned quantity/cents stream
for production allocations and WIP-linked returns, superseding its earlier
exclusive `PRODUCTION`/`RETURN` wording. For source quantity `Q`, cost `C` and
cumulative quantity `q`, its proposed increment is
`HALF_UP(C × q / Q, 2) - prior cumulative allocation`. This source-line rule
does not decide how actual costs divide among good, scrap, rework and WIP.

Two split choices need owner review; neither is selected here:

1. Explicit authorized allocation of each material/labor/overhead source to
   good, scrap, pending rework and residual WIP, with quantity/cents checks.
2. An approved deterministic quantity or operation driver with stable event
   ordering, cumulative rounding and the residual retained in WIP. A BOM ratio
   or output count must not be assumed to reflect actual use/effort.

The #361 fixture is illustrative only: `5 EA / EUR 50.00` issued; a partial
report says `3 EA` good, `1 EA` scrap, `1 EA` unreported. It allocates
`4 EA / EUR 40.00` to the report and leaves `1 EA / EUR 10.00` in WIP. Its
`EUR 24.00` labor, `EUR 8.00` overhead and `EUR 54.00 / EUR 18.00` good/scrap
split are example values, not a general formula. Its `2 EA / EUR 0.01` case
must conserve the cent whichever serialized source-line event commits first.
No account role, ID or journal mapping is authorized by these examples.

## 5. Ownership, transaction and reversal limits

Manufacturing owns reports and their immutable source/output evidence;
Inventory owns movements, source-line state, receipt, lots/serials and FIFO
layers; Workflow owns cross-module authorization/orchestration and source/result
provenance; Quality owns inspections/holds; Accounting alone owns journals.
No foreign-table writes or lower-module dependency on Workflow.
Workflow must couple report, verified source allocations, finished receipt,
Manufacturing snapshot/marks and Platform audit in one `REQUIRED` transaction.
Failure leaves no partial report, movement, layer, mark, WIP result or audit.
A report is not available stock; only successful Inventory receipt changes it.

The caller owns the legal-entity lock; Manufacturing only locks its work-order
row. Inventory owns source-line locks and sorts multiple lines by identity. The
relative source-line/work-order lock order must be agreed with Workflow and
Inventory against the existing component-issue coordinator before coding;
callers must not take these locks in opposite orders.

Section 10.2 of #774 proposes report-specific Workflow marks for actual
operation-cost allocations. #842 is currently blocked; PR #945 is open but
unmerged, so its mark is not integrated. A mark identifies which report
consumed an allocation; it does not create an output report, receipt, genealogy
link or good/scrap/rework/WIP monetary split. #774 §11.1 requires at least one
frozen operation and a consumed output-report mark for completion; the
zero-cost bypass is deleted. A no-route/pre-freeze order cannot complete even
if a report exists; zero-minute allocations still require a mark.

Reports and posted stock events are immutable. Do not delete reports, unmark
consumed allocations, adjust away receipts or rewrite FIFO layers. Reversal
before any receipt/consumption effect may be considered only for a separately
defined unposted state. After a movement, Quality action or cost mark, reject
ordinary reversal and require an owner-approved compensating transaction.
Inventory exposes no generic finished-receipt reversal; return-to-WIP/scrap
compensation remains unresolved in #361.

## 6. Required regressions and Planning questions

Future acceptance tests must cover:

- Multiple issue runs and partial reports per work order; exact source-line
  links, same-entity validation and source-quantity/cents conservation.
- Exact replay without side effects, changed-key rejection and concurrent
  reports competing for the last planned quantity.
- Failure after each participant rolls back report, source allocation, receipt,
  layer, mark and audit; restart preserves all links/results.
- Output-to-input and finished movement/line/lot/serial genealogy; output
  reversal after receipt/mark rejects; unreported output/cost remains WIP.
- No-route/pre-freeze completion rejects even if a report exists; zero-minute
  confirmations still need consumed allocations; all #774 completion gates.

Planning should secure exact-revision decisions from Manufacturing, Finance,
Logistics/Inventory, Integration/Workflow, Quality and Core before decomposing
implementation. Resolve these owner questions:

1. Rework: count once/reclassify how; which Quality approvals apply?
2. Which actual-cost split, and who owns its evidence, cents and variance?
3. Which Inventory source API/Workflow event and lock order are trusted?
4. Which receipt contract preserves exact value for bulk/lot/serial? #931 is in
   review; do not decide its valuation boundary here.
5. May reports precede receipts; how handle no-route output and compensation?
6. Which immutable input/output/lot/serial links should #380 expose, and who
   owns them?

Until decisions and producer APIs/transactions are integrated, records, split
rules and completion remain **PROPOSED**, not `AVAILABLE`. No receipt, WIP
posting, account mapping or end-to-end implementation is claimed.