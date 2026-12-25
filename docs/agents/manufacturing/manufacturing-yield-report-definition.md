<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed manufacturing yield report definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-420 / issue #1336.
- **Status:** **PROPOSED, documentation only.** This defines a quantity-based report; no Manufacturing aggregate, Reporting API, route, or persisted report is implemented here.
- **Issue baseline:** `origin/master` `aa6795a5`.
- **Core/Finance review baseline:** `origin/master` `34d92f4d4616b97c6ccb48b560ea27b567ad039c` (reviewed target blob `c84a5005b403c9d5297e390e920250141b55594f`).
- **Current evidence baseline (rechecked for #1405):** `origin/master` `73b775fba3d07227c037bafb31ddd46fcb5efa57`.
- **Specification anchors:** [Prompt 24 — Reporting](../../../specs/24-reporting.md#functional-requirements), [Prompt 14 — Manufacturing](../../../specs/14-manufacturing.md#functional-requirements), and [architecture dependency map](../../../specs/00-architecture.md#dependency-map).
- **Related definition:** [Service SLA report definition](service-sla-report-definition.md) (#1223), followed for owner-module sources, date and snapshot semantics, zero states, worked example, and bounded implementation slices.
- **Scope:** Report recorded manufacturing output quantities by finished SKU and captured base unit. Do not claim Quality acceptance, whole-lot performance, or production cost.

## Existing source and exact gap

| Owner | Current public evidence | Boundary for this report |
| --- | --- | --- |
| Manufacturing work orders | [`WorkOrderService.workOrder` and `searchWorkOrders`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderService.java); [`WorkOrder`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrder.java) snapshots planned quantity, finished SKU, and base unit. | Search is by literal reference/SKU and current order state, with bounded pages; it has no output-date filter. Planned quantity is a target, not actual output, and is not the yield denominator. |
| Manufacturing output | [`WorkOrderProductionService.recordOutputReport` and `outputReport`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderProductionService.java); [`OutputReport`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/OutputReport.java), [`OutputReportLine`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/OutputReportLine.java), and [`OutputDisposition`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/OutputDisposition.java). | Integrated `V14010` reports preserve immutable `GOOD`, `SCRAP`, and `REWORK` quantities, their SKU/base-unit snapshots, `businessDate`, and `recordedAt`. `outputReport` reads one report by ID; there is no public entity/date population query or quantity aggregate. |
| Component issues | `WorkOrderProductionService.productionRun` and `searchProductionRuns`; immutable `ProductionRunLine` records actual Inventory issue quantities and costs. | These are consumed-component inputs, potentially in different units from the finished SKU. Do not use material issue quantity as finished output, yield denominator, or cost allocated to output. |
| Production cost | `WorkOrderProductionService.costAllocations`; `OutputReport.operationAllocationIds`; optional [`OutputReportReceiptLink`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/OutputReportReceiptLink.java). | Cost allocations expose labor/overhead amounts by ID, but the report does not allocate those amounts to good, scrap, rework, or residual WIP. Input links preserve material quantities, not output cost shares. Optional receipt links describe already-posted Inventory facts and are not a complete output-cost allocation. |
| Platform | `PlatformService.legalEntity(actor, entityId)` and `PlatformService.entityTimeZone(actor, entityId)`. | Supplies entity access, functional-currency context for future cost reports, and the current zone for date defaults/display. Quantity yield has no currency. |
| Reporting | `ReportingService` and existing entity-scoped report patterns. | Reporting currently has no direct Manufacturing dependency in its POM or JPMS descriptor and no yield query. Prompt 24 and the architecture dependency map allow Reporting to depend on Manufacturing; the new read must remain Manufacturing-owned. |

`OutputReport` is actual production evidence, distinct from `ProductionRun`
component-issue evidence. Its `businessDate` is an immutable `LocalDate`, and
each output line records an exact quantity and one Manufacturing disposition.
The current public read is by report ID only; a Reporting page walk over work
orders cannot discover or consistently aggregate all output reports in a date
range. A Manufacturing-owned aggregate read is missing.

`GOOD` means conforming production output eligible for a separately coordinated
Inventory receipt. It is not proof of a Quality approval, a posted receipt, or
available stock. Do not derive production yield from BOM expected scrap, planned
minutes, finished receipts, or component-issue quantities.

## Recommended report: reported first-pass production yield

Name the first report **Reported first-pass production yield**. It describes
the initial disposition of Manufacturing-reported finished quantities. It is
not a final-quality yield, accepted-output value, or yield against an input
material quantity.

### Population and date/unit rules

1. Require one accessible legal entity and recommend administrator-only access
   to this entity-wide production summary. Return no report request keys,
   operator IDs, material source lines, serials, or receipt/bin details.
2. Accept inclusive `startsOn` and `endsOn` `LocalDate` values with
   `startsOn <= endsOn`; recommend a year-to-date default through the
   entity-local current date and a maximum 366-day interval. Reject an end date
   after the entity-local date at report generation.
3. Use `OutputReport.businessDate` for the production-date cohort. It is already
   a `LocalDate`; do not convert it from `recordedAt` through UTC or the entity
   zone, and do not substitute `WorkOrder.requiredOn` or `recordedAt`.
   Include reports with business dates in the inclusive range and
   `recordedAt <= generatedAt`.
4. Capture one `generatedAt` and a consistent Manufacturing `sourceSnapshotAt`.
   The yield is a read of currently persisted immutable reports at that source
   snapshot, not an issued/frozen report. A later backdated output report may
   change a rerun of the same business-date range; disclose this limitation.
5. Group quantities by finished `skuId`, captured `skuCode`, and captured
   `unitCode`. Report one row per SKU/base-unit group; do not add unlike units
   or average product-level percentages into an entity-wide total. Resolve the
   entity zone once for defaults and display; it does not reinterpret the
   stored business dates.
6. Include output reports regardless of the work order's current state. The
   report event is the production evidence; a later state change does not
   rewrite its quantities or disposition.

### Measures, denominator, and empty data

For each SKU/base-unit group in the selected period, let:

- `G`: sum of `OutputReportLine.quantity` where disposition is `GOOD`.
- `S`: sum of the same quantity where disposition is `SCRAP`.
- `R`: sum of the same quantity where disposition is `REWORK`.
- `T = G + S + R`: total reported output quantity, in that group's captured
  base unit.

Report these values and rates independently:

- **Reported first-pass good yield:** `100 × G / T`.
- **Reported scrap rate:** `100 × S / T`.
- **Reported rework rate:** `100 × R / T`.

Keep `G`, `S`, `R`, and `T` as exact `BigDecimal` quantities; do not round
individual output lines or quantities before aggregation. Display percentages
to two decimal places using decimal arithmetic and `HALF_UP`. For a populated
row, `T > 0`, `0 <= G,S,R <= T`, and `G + S + R = T`; the three percentages
sum to 100% before display rounding. The denominator is reported output
quantity, not planned work-order quantity, BOM quantity, or component issue
quantity.

Treat `REWORK` as non-good on the first pass and count its original reported
quantity once in `R`. Do not add a later Quality-approved reclassification as
new production quantity. The current immutable output-report contract does
not expose a completed rework reclassification event; therefore this report
must remain explicitly first-pass and must not claim final disposition yield.
The separate rework lifecycle in #742 is a prerequisite for any later report
that needs rework to move from pending WIP into final good or scrap totals.

If the selected period has no output reports, return no SKU rows and an
explicit `NO_REPORTED_OUTPUT` state; display rates as not applicable, not
`0.00%`. If a group has `T > 0` and `G = 0`, its good yield is a real
`0.00%`; zero scrap or rework over a positive `T` is also `0.00%`. A failed,
unauthorized, missing, or inconsistent source read is an error, never an empty
period. Do not use a zero quantity to hide missing or unavailable cost evidence.

Currency is **not applicable** to this quantity-only report. Include no
currency selector, FX conversion, cost, or monetary total. If a separate cost
report is approved after #742, keep cost amounts in the selected entity's
functional currency; do not aggregate currencies or infer an FX rate.

## Cost measures gated by #742

Issue #742 remains `status:blocked`. Its explicit-allocation policy is an
accepted owner decision, but the cost-conservation and finished-output value
implementation is not integrated. The integrated output report stores input
quantities and operation-allocation IDs, not cost shares by output disposition.
`ProductionRunLine.extendedCost` is input-line cost, not the cost of a good,
scrap, or rework output line. An optional posted-receipt link is not a complete
or generally available output valuation.

Exclude these measures until #742 and its Inventory, Workflow, Manufacturing,
and Accounting dependencies are implemented and integrated:

- accepted or finished-good output value and monetary yield;
- material, labor, and overhead cost assigned to `GOOD`, `SCRAP`, or `REWORK`;
- cost per good unit, scrap cost, rework cost, and residual WIP cost;
- production cost variance or any cost-based yield/variance ratio; and
- any WIP/finished-goods valuation or journal/COGS amount inferred from the
  quantity report.

Do not substitute BOM/standard cost, scheduled minutes, raw component costs,
current Inventory valuation, or zero for missing output-cost evidence. When
those measures are later authorized, use explicit source allocations and
conserved exact-cent values per the accepted #742 decisions and
[`output-report-contract.md`](output-report-contract.md); do not introduce a
competing cost stream or expose financially incomplete values as final.

## Worked example

Assume one entity reports two production output events during 1–20 December
2026 in zone `Europe/Berlin`. The report is generated at
`2026-12-21T11:00:00Z` (12:00 in Berlin). The zone supplies the default end
date and report display; the already-recorded `businessDate` values are
compared as local dates without UTC conversion. Both events are for captured
SKU `P-100`, base unit `EA`, and one work order whose planned output is 100 EA:

| Business date | Output event | `GOOD` | `SCRAP` | `REWORK` |
| --- | --- | ---: | ---: | ---: |
| 2026-12-02 | First report | 30 EA | 5 EA | 5 EA |
| 2026-12-15 | Second report | 40 EA | 5 EA | 15 EA |
| **Period totals** |  | **70 EA** | **10 EA** | **20 EA** |

Thus `T = 70 + 10 + 20 = 100 EA`; reported first-pass good yield is
`100 × 70 / 100 = 70.00%`, scrap rate is `10.00%`, and rework rate is
`20.00%`. The work order's planned 100 EA is shown only as context; it is not
the denominator. `GOOD` is Manufacturing's recorded disposition, not proof
that Quality accepted or Inventory received all 70 EA. No currency or cost
total follows from these quantities.

If the period contains no output events, the report returns
`NO_REPORTED_OUTPUT` and not-applicable rates. If it contains only 10 EA of
`SCRAP`, `T = 10 EA` and reported good yield is `0.00%`; this is distinct from
no output data.

## Proposed Manufacturing producer contract

Manufacturing should own one entity-authorized, read-only aggregate over its
immutable output-report population. A proposed signature on
`org.kitchensink.erp.manufacturing.api.WorkOrderProductionService` is:

```java
ManufacturingYieldSnapshot yieldSnapshot(
    Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn, Instant generatedAt);
```

The proposed `org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot`
contains the entity, inclusive business-date range, `generatedAt`,
`sourceSnapshotAt`, and immutable
`org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow` values of
`(skuId, skuCode, unitCode, goodQuantity, scrapQuantity, reworkQuantity)`.
Quantities are exact `BigDecimal` values in the captured base `unitCode`; the
snapshot has no currency or cost field. Use one Manufacturing-owned read-only
`REPEATABLE_READ` transaction; apply entity authorization, date bounds, and the
`recordedAt <= generatedAt` cutoff inside that owner read. Return aggregates
only, with no free-form or line-level source details. An empty row list is a
valid no-output source result for Reporting to map to `NO_REPORTED_OUTPUT`; it
is not an idempotent command and has no write or audit effects. An invalid
entity, date range, or future `generatedAt` raises `IllegalArgumentException`,
lack of entity access raises `SecurityException`, and inconsistent persisted
evidence fails closed as `IllegalStateException`. The proposed API is not
currently available: `outputReport` reads one report by ID, and
`searchWorkOrders` cannot supply an output-report date cohort.

Reporting resolves `entityTimeZone` through Platform for its date defaults and
display, calls the proposed Manufacturing aggregate once, calculates the
percentages, and renders the same result in HTML, print, and CSV. Add a direct
Reporting-to-Manufacturing Maven/JPMS edge only in a separately assigned
Reporting slice. Do not query Manufacturing tables from Reporting or depend
on `#742` for the quantity-only first-pass report.

## Owner-approved decisions for the quantity report

The owner approved all seven decisions below as written in the [#218 owner
decision](https://github.com/kabutz/kitchensink/issues/218#issuecomment-7944776206).
This approval covers the proposed reported first-pass quantity report only; it
does not authorize implementation or approve broader measures.

| Decision | Approved decision | Reason / consequence |
| --- | --- | --- |
| What does “yield” mean? | Use reported first-pass good quantity divided by all reported `GOOD + SCRAP + REWORK` quantity. | This has a clear same-unit denominator and keeps rework visible instead of calling pending rework good. |
| How should rework be counted? | Count its original quantity once as non-good in first-pass yield; do not count later reclassification as new output. Defer final yield until the approved rework event exists. | Current reports are immutable and do not expose a reclassification event; counting both would double-count units. |
| Which date selects output? | Use immutable `OutputReport.businessDate` inclusively; cap `recordedAt` at `generatedAt`. | Business date is the recorded production date; `recordedAt` is entry time and `WorkOrder.requiredOn` is a plan date. |
| What can be aggregated? | Show one row per finished SKU and captured base unit; do not sum across unlike units or average unweighted percentages. | Quantities such as EA and KG are not additive, and a product-level denominator must remain auditable. |
| Does `GOOD` mean quality accepted or receipted? | No; label it “reported good” and keep receipt/Quality disposition separate. | The existing output record captures Manufacturing disposition, not final QA acceptance or a stock effect. |
| Which cost KPIs belong here? | None; defer every cost allocation, value, variance, and monetary yield measure to #742 and its integrated dependencies. | Current outputs lack conserved per-disposition costs; optional receipt links cannot fill the whole population. |
| Who can view it and what is empty? | Recommend administrator-only aggregate output; no rows means `NO_REPORTED_OUTPUT`, while a positive denominator with zero good output is a real zero rate. | The measure is entity-wide production data; empty source and a zero numerator have different meanings. |

No additional Manufacturing or Reporting write operation is needed for this
read-only quantity definition. Separate owner approval is required before
defining or implementing broader quality-accepted yield, final rework yield,
planned-attainment KPI, cross-unit totals, or cost measures. Cost measures also
remain gated by #742 and its integrated dependencies.

## Bounded implementation slices and estimates

These are future implementation estimates, not work authorized by this
documentation issue. No new migration is assumed for an aggregate over
existing output-report rows; Planning should assess whether a date index is
needed before the producer slice.

| Slice | Owning module / boundary | Estimated production LOC | Estimated test LOC | Required evidence |
| --- | --- | ---: | ---: | --- |
| 1. Manufacturing yield source snapshot | Manufacturing public API and owner read; entity/date scope, per-SKU/unit totals, consistent source time | 110–170 | 160–240 | Date boundaries, `recordedAt` cutoff, all dispositions, cumulative work-order reports counted once, unit grouping, entity denial, empty source, source integrity, and concurrent/reloaded snapshot. |
| 2. Reporting contract and calculation | Reporting API/service, Manufacturing Maven/JPMS edge, date defaults and percentage states | 120–190 | 180–280 | Exact numerator/denominator and rounding, no cross-unit aggregation, zone/display semantics, no-output state, source errors, entity isolation, and no cost/Quality inference. |
| 3. Read-only report experience | Reporting route, template, print and CSV using the same result | 100–160 | 140–220 | Date controls, administrator access, row-level units, HTML/print/CSV agreement, escaped/formula-safe CSV, useful empty state, and no source-line detail or state-changing action. |

The estimated total is 330–520 production LOC and 480–740 test LOC across
independently reviewable issues, below the shared 1,000-line planning ceiling.
Keep cost integration separately blocked by #742 and its native dependencies;
do not add incomplete cost fields to the quantity API.

## Verification boundary

This issue changes documentation only. It adds no API, formula implementation,
route, persistence, migration, or tests; application tests are not claimed.
Before a later implementation, verify the proposed producer contract against
current Manufacturing and Reporting APIs and add database-backed tests for
the listed boundaries. This definition does not complete the broader Prompt
24 manufacturing yield/cost or Prompt 14 production-cost requirements.

## Cost-definition handoff for issue #1532 (append-only)

The cost exclusions above describe this **quantity-only** yield report and the
source gate at its earlier baseline. At the #1532 baseline, #1206 supplies
immutable accepted output values and cost shares, while #1053 and #1055 supply
the Workflow finished-receipt and WIP-journal effects. A separate proposed
cost report is now defined in
[`manufacturing-cost-report-definition.md`](manufacturing-cost-report-definition.md).
The yield report remains quantity-only; this note supersedes only the earlier
cost-source gate as a reason not to define a separate report. Implementation
still requires the owner reads and decisions in the new proposal; this note
does not claim issue #742 complete, approve a cost-standard source, or
authorize any application implementation.