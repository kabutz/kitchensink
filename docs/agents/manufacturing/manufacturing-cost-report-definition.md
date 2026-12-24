<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed manufacturing cost report definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-511 / issue #1532.
- **Status:** **PROPOSED, documentation only.** This defines report semantics and required owner reads; it adds no API, persistence, screen, migration, or posting.
- **Baseline:** `origin/master` `5408fab22c05d9ce0be74e0d26646b9014042768`.
- **Specification anchors:** [Prompt 24 — Reporting](../../../specs/24-reporting.md#functional-requirements), [Prompt 14 — Manufacturing](../../../specs/14-manufacturing.md#functional-requirements), [Prompt 05 — Accounting](../../../specs/05-accounting.md#functional-requirements), and [Prompt 23 — Workflow](../../../specs/23-workflow.md#functional-requirements).
- **Related definition:** [Manufacturing yield report definition](manufacturing-yield-report-definition.md). That report remains quantity-only; cost is a separate report.
- **Current source implementations:** issues #1206 (accepted output-value and cost-share evidence), #1053 (Workflow finished-output receipt), and #1055 (Workflow WIP journals) are present in this baseline. Umbrella issue #742 remains blocked on broader scope and is not declared complete here.
- **Open work not assumed:** PR #1539 (WIP material returns), PR #1537 (historical COGS attribution), and PR #1540 (Finance ledger-reconciliation definition) are unmerged. This definition neither depends on nor treats them as available APIs.

## 1. Scope and current evidence

Define an actual-cost report for Manufacturing-reported output, grouped by the
finished SKU and its captured base unit. Report actual material, labor, and
overhead assigned to good output per finished unit; actual cost assigned to
scrap; and rework cost retained in WIP as a separate amount. Show standard
variance only when a persisted, applicable standard is available. Do not use
BOM cost, planned minutes, current inventory valuation, or zero to fill a
missing actual source.

| Owner | Current public evidence | Boundary for this report |
| --- | --- | --- |
| Manufacturing output | [`WorkOrderProductionService.outputReport`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderProductionService.java) reads one immutable report; [`yieldSnapshot`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderProductionService.java) is a repeatable quantity-only aggregate. | There is no public date-cohort cost snapshot or output-report search. A new Manufacturing-owned aggregate is required; Reporting must not enumerate or query Manufacturing tables. |
| Manufacturing actuals | [`OutputReportLine`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/OutputReportLine.java) snapshots optional accepted value, Inventory material-disposition evidence, and operation-cost shares. [`WorkOrderProductionService.costAllocations`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderProductionService.java) returns authoritative allocation kind, amount, currency, reversal, and Workflow-consumption evidence. | Use the saved per-line source amounts and allocation kinds. Do not recompute cost from actual minutes, applied rates, component quantities, or caller payloads. Legacy lines can be `UNAVAILABLE`. |
| Workflow | [`OutputReportWorkflowService.recordOutputReport`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/OutputReportWorkflowService.java) records an accepted report and returns a [`WorkflowOutputReportResult`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/WorkflowOutputReportResult.java), including the optional finished-output receipt mapping. | The API is a command, not a report-population or WIP-posting query. The current public contract has no read of its durable WIP posting/no-journal evidence or receipt mapping by report/date. |
| Accounting | [`AccountingService.sourceJournals`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountingService.java), `journalsWithReversals`, `journal`, and `trialBalance` provide entity-scoped owner reads. | Accounting can verify journals for exact source keys, but Reporting needs a public Workflow read to discover and classify the corresponding output/WIP sources. Entity trial balance alone cannot attribute a balance to one SKU or output report. |
| Inventory | `OutputReportLine.materialDispositionEvidence` retains the exact optional `allocatedSourceCost` returned through the Inventory-owned WIP disposition path. [`FinishedOutputPostingResult`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/FinishedOutputPostingResult.java) maps good output lines to Inventory movement lines and exact costs. | Use those immutable source snapshots as evidence, not a later valuation query. Reporting must not read Inventory tables or add a competing cost stream. |
| Standards | [`ProductionCostCalculator`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/ProductionCostCalculator.java) accepts caller-supplied standard and actual inputs for a non-posting preview. | No persisted, effective-dated standard-cost source per finished SKU/base unit is available. The preview is not a report source and cannot justify variance. |
| Platform | `PlatformService.legalEntity` and `entityTimeZone` provide entity access, functional currency, and date defaults/display. | Use one entity and its functional currency; no currency conversion is defined here. |

At this baseline, the persisted output evidence is materially stronger than the
older [output-report proposal](output-report-contract.md): #1206 adds immutable
accepted values, material-cost evidence, operation shares, and explicit
residual-WIP shares; #1053 and #1055 add the Workflow receipt and WIP-journal
effects. The current cost source is still not queryable as a date-range report.
The earlier [labor/overhead source contract](production-cost-source-contract.md)
remains a historical proposal, not authority to replace integrated public
contracts or to claim a saved SKU standard.

## 2. Population, identity, and date rules

1. Require one accessible legal entity. Recommend administrator-only access to
   this entity-wide financial report. Return aggregate rows, not employee IDs,
   operator names, request keys, raw source lines, lots/serials, or bin details.
2. Accept inclusive `startsOn` and `endsOn` `LocalDate` values with
   `startsOn <= endsOn`; recommend a year-to-date default through the
   entity-local current date and a maximum 366-day interval. Reject an end date
   after the entity-local date at report generation.
3. Use immutable `OutputReport.businessDate` for the production-date cohort and
   include reports whose `recordedAt <= generatedAt`. Do not substitute
   `receiptDate`, operation `confirmedOn`, Inventory issue date, work-order due
   date, or current work-order status. A report may consume costs accumulated
   in earlier periods; attribute its output cost to its business date.
4. Capture one `generatedAt`. Each owner read supplies its own
   `sourceSnapshotAt`; disclose that Manufacturing, Workflow, and Accounting
   are separate module snapshots, not one globally atomic snapshot. Their
   immutable event identities and `generatedAt` cutoff must match before the
   report claims reconciliation.
5. Group by `(skuId, captured skuCode, captured unitCode)`. Never combine
   different SKUs or unlike base units, or average product-level unit costs.
   Resolve `entityTimeZone` once for date defaults/display; do not reinterpret
   the stored business date through UTC or the entity zone.
6. Include output reports regardless of later work-order state. An incomplete
   or unavailable source on any in-period report is surfaced as unavailable;
   it is not silently omitted from the population.

## 3. Measures and formulas

For each persisted output line `l`, define exact functional-currency amounts:

```text
M_l = sum of verified Inventory allocatedSourceCost for the line
L_l = sum of operationCostShares whose authoritative allocation kind is LABOR
O_l = sum of operationCostShares whose authoritative allocation kind is OVERHEAD
C_l = M_l + L_l + O_l
```

`M_l` is the cost explicitly assigned to this output line, not all material
issued to its work order; unallocated source cost remains WIP. It is available
only when every assigned material source has a present, verified amount. An
empty evidence list proves zero only when the owner read confirms the line has
no material allocation; an unavailable or missing source read is not an empty
zero. Classify each operation share by re-reading its
`ProductionCostAllocation` identity and `CostKind`; the line share contains an
amount and allocation ID, not a caller-trusted category. Reject reversed,
foreign, duplicated, missing, or differently marked allocation evidence.
Amounts remain exact cents; do not round source lines before summing.

For a SKU/base-unit group, let `Gq`, `Sq`, and `Rq` be the exact quantities of
`GOOD`, `SCRAP`, and `REWORK` lines. Sum category costs separately by
disposition:

- **Good actual material/labor/overhead:** `M_good`, `L_good`, and `O_good`.
- **Good actual cost:** `C_good = M_good + L_good + O_good`.
- **Actual good unit cost:** each good category amount and `C_good`, divided by
  `Gq`, only when `Gq > 0`.
- **Scrap cost:** `C_scrap = M_scrap + L_scrap + O_scrap`, shown separately by
  category and as a total. A scrap unit cost is applicable only when `Sq > 0`.
- **Rework cost retained in WIP:** show `M_rework + L_rework + O_rework`
  separately. Do not count it as good output cost or scrap expense; the
  integrated output journal releases good and scrap cost while rework and
  residual cost remain in WIP.

`OutputReportLine.acceptedValue` for a good line is an integrity check: it must
be present with `valueAvailability == AVAILABLE` and equal `C_l`. It is not a
second cost to add. The matching Inventory finished-receipt `extendedCost` is
corroborating evidence for good output, not another cost input. Scrap and
rework have no accepted-good value; their actual amounts come from their own
material evidence and operation shares.

Keep monetary totals in the entity's functional currency and exact cents. Do
not aggregate quantities or unit costs across groups. Calculate unit costs
from exact group totals and quantity, then display to four decimal places with
`HALF_UP`; this display rounding never feeds a total or variance.

### Standard variance

If an approved, persisted standard exists for the same entity, finished SKU,
base unit, currency, category, and output business date, calculate category
variance as:

```text
good category variance = actual good category cost - (saved standard per good unit × Gq)
total good variance = sum of category variances, only when every category standard is present
```

Positive variance is unfavorable; negative is favorable. Do not compare scrap
or rework cost to a good-unit standard unless the owner approves a separate
scrap/rework standard. A missing category standard makes that category and the
total variance `NOT_AVAILABLE`, not zero. The current
`ProductionCostCalculator` preview is explicitly caller-supplied and
non-persisted; no saved standard source exists at this baseline, so this
report's standard variance is `NOT_AVAILABLE` until the owner assigns and
integrates a standard-cost source.

## 4. Empty, zero, and unavailable states

- If there are no output reports in the selected period, return no SKU rows and
  `NO_REPORTED_OUTPUT`; monetary totals, unit costs, and variances are not
  applicable. This does not imply zero WIP or no costs accumulated in prior
  periods.
- If a good or scrap line has complete, authoritative source evidence whose
  exact amount is `0.00`, report that real zero. A zero-cent Workflow posting
  is valid only when the owner read proves its durable explicit no-journal
  event; absence of a journal alone is not proof of zero.
- If any in-period line lacks material cost, a valid operation allocation, or
  a required Workflow/Accounting source result, or any `GOOD` line lacks an
  available accepted value, return `UNAVAILABLE` for the report rather than
  omit the line or publish partial totals as complete. `SCRAP` and `REWORK`
  lines do not have an accepted-good value; their component evidence must
  still be complete. Never replace a missing amount with BOM cost, planned
  minutes, current FIFO valuation, or zero.
- If source amounts are complete and the owner evidence exists but a posted
  journal, receipt, reversal status, account snapshot, or currency disagrees,
  return ledger status `UNRECONCILED`; do not claim ledger agreement or show a
  final reconciled total. The source-cost calculation may remain `CALCULATED`
  for diagnosis, but its amounts must be visibly non-final.
- If all in-period source amounts and output-event journal/receipt checks agree,
  report actual cost as `CALCULATED` and ledger status separately as
  `RECONCILED`. With no output population, ledger status is `NOT_APPLICABLE`.
- If a group has no `GOOD` quantity but has scrap/rework, show its supported
  scrap/rework costs and mark good unit cost `NOT_APPLICABLE`; do not divide by
  zero or infer a good-unit cost.
- When no saved standard exists, actual-cost status can still be
  `CALCULATED`; variance is independently `NOT_AVAILABLE`.

## 5. Ledger agreement and accounting boundary

The report's ledger claim is per accepted output event, not a same-period net
change in the WIP account. Material issues and operation costs may have been
capitalized in earlier periods than the output report that consumes them.
Current Workflow posting behavior establishes these checks:

1. Workflow's accepted-output posting command applies the WIP sufficiency
   guard when the release is recorded. The report read verifies the immutable
   line amounts against the durable Workflow/Accounting event; it does not
   reconstruct a work-order WIP balance by summing input sources.
2. For each report, the posted WIP release must equal `good source value +
   scrap source cost`. Its debit to Inventory must equal good output value;
   its debit to `PRODUCTION_SCRAP_EXPENSE` must equal scrap cost. The WIP
   credit is the sum of those two amounts. Positive values require a posted
   balanced journal. Zero requires the durable Workflow no-journal result.
3. The good-line Inventory receipt mapping must match each accepted good
   quantity and `AcceptedOutputValue`; do not count receipt value a second
   time. Scrap and rework do not become finished-goods receipts.
4. Rework and residual WIP are not released by this output journal. A
   report-level rework amount is not a work-order closing WIP balance. WIP
   returns in PR #1539 are not integrated; do not claim a complete residual
   WIP balance until the Workflow/Inventory owner read includes those events.
5. Use Accounting's immutable journal/account snapshots and direct reversal
   evidence. Do not infer a report's ledger amount from the current chart,
   current WIP account mapping, aggregate trial balance, or COGS. COGS is a
   later sales/shipment cost and is outside this production report; PR #1537
   remains unmerged and is not a prerequisite.

These are output-event checks only, not a WIP subledger-to-control-account
reconciliation or a work-order/period closing WIP balance. That broader report
is separately proposed in Finance issue #1533 / PR #1540; do not claim its
balance coverage until the required public WIP carrying-value read exists.

`AccountingService.trialBalance` can be a broader control total, but it does
not identify one output report or SKU. The current `OutputReportWorkflowService`
is a command-only public API, and its WIP posting records are not publicly
queryable. A new Workflow owner read must expose stable posting identities,
amounts, `POSTED`/explicit-zero outcome, optional journal IDs, receipt links,
and reversal status; Reporting must pass those exact public keys to
`AccountingService.sourceJournals` or journal IDs to
`AccountingService.journalsWithReversals`. Do not hard-code private Workflow
source-reference strings or read Workflow/Accounting tables from Reporting.

## 6. Access, currency, and presentation

- Require a recognized `ADMIN` with access to the selected entity for the
  entity-wide financial report; recheck authorization in each owner read.
  Return no cross-entity data. Do not include employee/operator identifiers
  or underlying source-line descriptions in aggregate rows.
- Use only the entity functional currency captured by Manufacturing and
  confirmed by Platform. Show one currency per report; no FX conversion or
  multi-entity consolidation is defined here.
- Use `businessDate` for the date filter, and the entity zone only for default
  range and display. Show `generatedAt` plus each module's source snapshot time
  and a clear limitation that separate modules do not provide one global
  snapshot.
- Provide local HTML, print, and CSV views from the same immutable report
  result. Quote/escape CSV text and protect spreadsheet-formula prefixes.
  Aggregate rows can drill down to an authorized report detail through public
  owner APIs; do not invent a dead link or expose private source rows.
- Keep production cost separate from revenue, COGS, inventory aging, and the
  quantity-only yield report. Never label reported `GOOD` as Quality-approved
  or receipted unless its verified receipt evidence is also shown.

## 7. Worked example

Entity currency `EUR`; one finished SKU `P-100`, base unit `EA`; output report
business date `2026-12-10`; report generated `2026-12-11T09:00:00Z`. Its
accepted source allocations produce:

| Disposition | Quantity | Material | Labor | Overhead | Actual disposition cost |
| --- | ---: | ---: | ---: | ---: | ---: |
| `GOOD` | 8 EA | EUR 48.00 | EUR 32.00 | EUR 8.00 | EUR 88.00 |
| `SCRAP` | 2 EA | EUR 12.00 | EUR 8.00 | EUR 2.00 | EUR 22.00 |
| `REWORK` | 1 EA | EUR 6.00 | EUR 4.00 | EUR 1.00 | EUR 11.00 retained in WIP |

Reported good unit costs are EUR 6.00 material, EUR 4.00 labor, and EUR 1.00
overhead, or EUR 11.00 total per good EA. Scrap cost is EUR 22.00 total (EUR
11.00 per scrap EA). The EUR 11.00 rework amount stays in WIP; it is neither
good-unit cost nor scrap expense.

Assume the linked source postings contributed EUR 66.00 material, EUR 44.00
labor, and EUR 11.00 overhead to WIP. Total WIP debits are EUR 121.00. The
output-report journal debits Inventory EUR 88.00 and
`PRODUCTION_SCRAP_EXPENSE` EUR 22.00, and credits WIP EUR 110.00. EUR 11.00
remains in WIP for rework, assuming no other open work-order sources. The
finished-output receipt's extended cost must equal EUR 88.00; it corroborates
the good-line value and is not added again. Input WIP debits may predate the
report business date, so comparing only same-period WIP movement would be
incorrect.

No saved standard-cost source exists in the current baseline. If an approved
saved standard were EUR 10.50 per good EA effective on the report business
date, good-output standard cost would be EUR 84.00 and variance would be EUR
4.00 unfavorable. Until such a persisted standard is available, the report
must show variance `NOT_AVAILABLE`, not use this illustrative amount or zero.

## 8. Required owner reads

| Owner | Required read for a later implementation | Required behavior |
| --- | --- | --- |
| Manufacturing | Add a public `WorkOrderProductionService.costSnapshot(actor, entityId, startsOn, endsOn, generatedAt)` returning immutable totals by captured finished SKU/base unit, actual material/labor/overhead by disposition, `sourceSnapshotAt`, source-availability state, and the report identities needed for ledger verification. | One entity-authorized `REPEATABLE_READ` read of Manufacturing-owned reports and allocations. Validate share-to-allocation conservation and `recordedAt <= generatedAt`; do not query Inventory, Workflow, or Accounting tables. No migration is assumed for an aggregate over existing reports. |
| Workflow | Add a public read-only output/WIP posting snapshot keyed to the selected entity and Manufacturing report identities. | Read Workflow-owned receipt and WIP-posting results, including exact source identity, business date, amount, explicit zero/no-journal state, journal ID, and reversal outcome. Re-read Manufacturing/Inventory/Accounting only through their public APIs; do not expose Workflow tables or internal classes. |
| Accounting | Reuse `sourceJournals` and `journalsWithReversals` with stable keys/IDs returned by Workflow; add a bounded owner read only if current APIs cannot express the necessary as-of/reversal check. | Confirm posted journal status, source identity, functional currency, account-line amounts, and reversals. Missing/mismatched sources are unavailable or unreconciled, not zero. Do not query Accounting tables from Reporting. |
| Inventory | Reuse the material-cost snapshots embedded in `OutputReportLine` and receipt links returned by Workflow. | If revalidation is required, use an Inventory-owned public evidence read; do not recalculate accepted values from current FIFO layers or make Reporting depend on Inventory persistence. |
| Platform | Reuse `legalEntity`, `entityTimeZone`, and entity authorization. | Supply functional currency, zone, and access; no monetary or permission inference from caller-supplied data. |
| Manufacturing standard owner | No current read exists. If variance is approved, define a separate immutable/effective-dated standard-cost source by entity, SKU, base unit, currency, category, and date. | The owner must decide lifecycle, correction, and effective-date semantics before any variance field is populated. A caller-supplied preview is not a saved standard. |

Reporting composes these public owner reads; it adds no reverse module
dependency or cross-module table query. The report is not complete until each
required source returns a coherent result and the output-to-ledger checks
pass.

## 9. Owner choices with recommendations

| Decision | Recommendation | Owner and consequence |
| --- | --- | --- |
| Which date selects cost? | Use immutable output `businessDate` inclusively and cap accepted events at one `generatedAt`. | Manufacturing/Reporting; receipt, issue, and confirmation dates remain evidence, not the output cohort. |
| Which actual amounts count? | Use verified Inventory `allocatedSourceCost` plus authoritative `ProductionCostAllocation` shares by `CostKind`; reconcile a good line to `AcceptedOutputValue`. | Manufacturing/Inventory/Workflow; never recalculate from BOM, planned minutes, rate tables, current valuation, or caller input. |
| How is rework treated? | Report its assigned cost separately as pending WIP; do not classify it as good or scrap until an explicit approved reclassification exists. | Manufacturing/Quality/Workflow; no double counting or implied finished-goods receipt. |
| What is the standard? | Show variance only against an immutable/effective-dated saved standard; report `NOT_AVAILABLE` until that source is assigned. | Manufacturing and owner; the current preview inputs do not qualify. |
| What proves ledger agreement? | Reconcile each report's good+scrap release and receipt to its exact posted Workflow/Accounting events; keep rework/residual WIP separate. | Workflow/Accounting/Inventory; coordinate the pending Finance #1533 definition, but do not depend on PR #1540 until merged. |
| What can be summed? | Group by finished SKU and captured base unit, and show one functional currency. | Manufacturing/Reporting; no cross-unit or cross-currency totals. |
| Who may view it? | `ADMIN` with entity access; aggregate-only detail. | Platform/Reporting; a broader role requires explicit owner approval. |
| How are missing and zero values shown? | Explicit complete zero is `0.00`; absent source is `UNAVAILABLE`; valid no-output is `NO_REPORTED_OUTPUT`; matching output events are `RECONCILED`; a mismatch is `UNRECONCILED`. | Reporting/Accounting; never mask missing evidence with zero or a partial total. |
| How is unit cost rounded? | Sum exact cents first; divide exact group totals by exact quantity and round only display to four decimal places with `HALF_UP`. | Finance/Reporting; display rounding never feeds totals or variance. |

These are recommendations, not new owner-approved accounting policy. This
definition does not add COGS, standard-cost persistence, final rework
classification, residual work-order WIP valuation, or post-receipt
compensation. PR #1539's WIP-return path and PR #1537's COGS history remain
separate pending work.

## 10. Bounded implementation slices and estimates

These are future estimates, not work authorized by this documentation issue.
No new migration is assumed for the Manufacturing aggregate; Core must assign
any version if a later read genuinely needs persisted state.

| Slice | Owner/boundary | Estimated production LOC | Estimated test LOC | Required evidence |
| --- | --- | ---: | ---: | --- |
| 1. Manufacturing cost source snapshot | Manufacturing public API and owner read; date cohort, per-SKU/unit categories, exact source completeness | 150–220 | 180–280 | Good/scrap/rework shares, source conservation, legacy `UNAVAILABLE`, zero values, pre-period input, date cutoff, entity denial, restart/source integrity. |
| 2. Workflow/Accounting posting evidence | Workflow public read plus Accounting source/reversal reads; no private table access from Reporting | 120–180 | 180–260 | Positive and zero journal events, account/currency snapshots, report/receipt identity, missing/mismatched/reversed journal, transaction boundary. |
| 3. Reporting contract and calculation | Reporting API/service, source availability states, currency, unit cost, optional saved-standard read | 130–210 | 200–320 | Exact category totals, variance/no-standard states, generated-at and empty boundaries, ledger mismatch, entity isolation, no cross-unit aggregation. |
| 4. Read-only report experience | Reporting route, template, print and CSV using one report result | 100–160 | 140–220 | Entity/date controls, aggregate-only detail, useful empty/unavailable states, HTML/print/CSV agreement, formula-safe CSV, no write action. |

The initial report totals about **500–770 production LOC** and **700–1,080 test
LOC** across independently reviewable issues, below the shared 1,000-line
production planning ceiling. A persisted standard-cost source and its variance
history should be a separate bounded issue after owner decisions; it is not
included in these estimates or implied by the preview calculator.

## 11. Verification boundary

Issue #1532 changes documentation only. It adds no API, cost calculation,
route, persistence, migration, or test. No application test result is claimed.
Before a later implementation, verify every proposed public read against the
then-integrated Manufacturing, Workflow, Inventory, Accounting, and Platform
contracts, and add deterministic database-backed tests for the listed edge
cases. This definition does not complete Prompt 14 production-cost or Prompt
24 Reporting requirements.