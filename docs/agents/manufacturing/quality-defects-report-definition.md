<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed quality defects and failed inspection report definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-419 / issue #1335; review correction KS-REC-438 / issue #1383.
- **Status:** **PROPOSED, documentation only.** This defines a report contract; no Quality aggregate, Reporting API, route, or persisted report is implemented here.
- **Issue baseline:** `origin/master` `aa6795a5b87e9970296ea241c83127cc23a4d90d`.
- **Reviewed baseline:** `origin/master` `34d92f4d4616b97c6ccb48b560ea27b567ad039c` was the prior review baseline for #1363/#1364.
- **Specification anchors:** [Prompt 24 — Reporting](../../../specs/24-reporting.md#functional-requirements) and [Prompt 15 — Quality](../../../specs/15-quality.md#functional-requirements).
- **Related definition:** [Service SLA report definition](service-sla-report-definition.md) (#1223), followed for source ownership, date conversion, aggregate consistency, zero-data states, implementation slices, and verification boundaries.
- **Scope:** One entity-scoped summary of persisted nonconformance cases and receipt-line sample findings. It is not a whole-lot, in-process, finished-product, supplier-performance, or cost report.

## Existing source and exact gap

| Owner | Current public evidence | Boundary for this report |
| --- | --- | --- |
| Quality records | [`QualityService.search`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityService.java), `record`, and `history`; [`QualityRecord`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityRecord.java) includes `createdAt`, current `status`, and an optional `sourceReference`. | `NONCONFORMANCE` is a case record, not a counted defective unit. Search is entity- and type-scoped with current-status/text filters and bounded pages, but has no creation-time filter or aggregate snapshot. `sourceReference` is opaque text, not a verified link to an inspection plan. Descriptions and references are not classification codes. |
| Receipt inspection | [`QualityInspectionPlanService`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityInspectionPlanService.java), [`QualityInspectionPlan`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityInspectionPlan.java), and [`QualityInspectionResult`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityInspectionResult.java). | Plans inspect one real posted Inventory receipt line. Each plan retains append-only result events with cumulative inspected and observed-defect counts and `recordedAt`; bounded plan search filters current finding state/text, not event dates. There is no period aggregate or stable snapshot across pages. This is receipt sampling, not in-process or final manufacturing inspection. |
| Quality disposition | [`QualityInspectionDispositionService`](../../../erp-quality/src/main/java/org/kitchensink/erp/quality/api/QualityInspectionDispositionService.java) and Inventory-owned hold results. | A `SAMPLE_REJECTED` finding is not itself a quarantine, stock rejection, or release decision. A disposition is a separate authorized operation; do not infer held quantity or available stock from an inspection outcome. |
| Platform | `PlatformService.legalEntity(actor, entityId)` and `PlatformService.entityTimeZone(actor, entityId)`. | Use `legalEntity` for entity authorization only. It does not contain a time zone; use `entityTimeZone` as the zone source and resolve the returned IANA ID once for the report. |
| Reporting | `ReportingService` and existing entity-scoped report patterns. | Reporting currently has no direct Quality dependency in its POM or JPMS descriptor and no Quality defect report. Add the direct dependency only in a separately assigned Reporting slice; do not query `quality_*` or Inventory tables from Reporting. |

Quality record status describes the current lifecycle of a nonconformance, while
an inspection finding describes a cumulative sample calculation. They are
different evidence streams. The current record contract has no defect code,
severity, affected-unit quantity, or typed inspection-plan foreign key; the
sample result is the only public source here that quantifies observed defective
sample units. Supplier complaints and CAPAs have their own record types and
must not be added to the nonconformance denominator or treated as extra defects.

The Quality module has the source data but lacks one entity-authorized,
date-filtered aggregate read that combines case counts and inspection result
events consistently. Calling `search` and `searchPlans` page by page would
leave date filtering and cross-page snapshot consistency to Reporting, and
would not produce a stable source result at one instant.

## Recommended report: Quality defects and failed inspections

Name the first report **Quality defects and failed inspections**. It is a
current, aggregate view of documented nonconformance cases and sampled receipt
inspection evidence. It does not claim that a sample represents every unit in
a lot or that every case corresponds to an inspection result.

### Population and date/time rules

1. Require an actor with access to one selected legal entity. Call
   `PlatformService.legalEntity(actor, entityId)` for entity authorization; its
   `LegalEntity` result is not the time-zone source. Recommend administrator-
   only access for the entity-wide summary. Return no case description,
   operator note, supplier name, receipt/lot/serial identifier, or other
   ticket-level/source-line detail.
2. Accept `startsOn` and `endsOn` as inclusive local dates. Resolve the
   entity's current time-zone ID once through
   `PlatformService.entityTimeZone(actor, entityId)`, convert it to a `ZoneId`,
   and include it in the report. Require `startsOn <= endsOn`; reject an
   `endsOn` after the entity-local date at the captured `generatedAt`.
3. Convert the selected dates to the half-open event interval
   `[startsOn.atStartOfDay(zone), endsOn.plusDays(1).atStartOfDay(zone))`.
   Use `QualityRecord.createdAt` for the nonconformance case cohort and each
   `QualityInspectionResult.recordedAt` for sample observations and inspection
   outcomes. Compute both boundaries using the zone; never add a fixed 24-hour
   duration to cross a daylight-saving transition.
4. Capture one `generatedAt` instant. Include only source events in the
   selected interval and no later than `generatedAt`. A case's status
   breakdown is its current Quality status in the Quality source snapshot;
   label those counts as of `sourceSnapshotAt`, not `generatedAt`, unless the
   Quality contract guarantees both instants are equal. This is not a
   historical status reconstructed for an arbitrary `asOf` date. Do not offer
   historical status reporting until Quality exposes that exact snapshot
   contract.
5. Read the complete Quality population and result histories in one
   Quality-owned consistent source snapshot and return its `sourceSnapshotAt`.
   A failed or unauthorized source read is an error, never a zero-data result.

The entity zone defines the date cohort only. Quality result timestamps are
instants, and report date conversion must not reinterpret a ticket or
inspection's stored business evidence. Platform and Quality are separate
owner-module reads; this proposal does not claim an atomic snapshot across
those APIs.

### Measures, denominators, and zero data

For events in the selected interval, define:

- `C`: distinct `NONCONFORMANCE` records by `createdAt`. Each record is one
  quality case, not one defective unit. Also return a breakdown of these cases
  by their current nonconformance status at `sourceSnapshotAt`: `OPEN`,
  `UNDER_REVIEW`, `ACTION_REQUIRED`, `RESOLVED`, or `CLOSED`.
- `I`: inspected sample units. For each cumulative result event, add
  `result.finding().inspectedUnits() - previousResult.finding().inspectedUnits()`;
  `previousResult` is the immediately preceding `resultNumber` in that plan's
  complete history, including events before `fromInclusive`. Use zero as the
  previous count only when the event is the plan's first result. Include the
  delta only when the current result's `recordedAt` is in the interval.
- `D`: observed defective sample units. For each cumulative result event, add
  `result.finding().observedDefects() - previousResult.finding().observedDefects()`;
  use the same complete-history predecessor and event-date inclusion rule as
  `I`. Cumulative snapshots must not be summed directly or previously observed
  units would be counted repeatedly.
- `P`: distinct plans whose terminal sample decision was recorded in the
  interval; terminal findings are `SAMPLE_ACCEPTABLE` and `SAMPLE_REJECTED`.
  A threshold-triggered `SAMPLE_REJECTED` is terminal even when
  `inspectedUnits < sampleUnits`; it belongs in `P` and is not an incomplete
  `IN_PROGRESS` outcome.
- `R`: plans in `P` whose terminal finding is `SAMPLE_REJECTED`. Count a plan
  once even if earlier nonterminal result events are also in range.

Report these independently:

- **Nonconformance cases:** `C`, with the current-status breakdown above. Do
  not convert free-form descriptions to defect categories or count a case as
  an additional sample unit. Label the breakdown as of `sourceSnapshotAt`.
- **Observed sample defect ratio:** `100 × D / I`, displayed to two decimal
  places using decimal arithmetic and `HALF_UP`. Aggregate integer numerators
  and denominators before division; this is a descriptive ratio of inspected
  sample units, not an estimate of every unit in the lot or enterprise.
- **Rejected sample rate:** `100 × R / P`, displayed to two decimal places
  using decimal arithmetic and `HALF_UP`. The denominator is terminal sample
  decisions; `OPEN` and `IN_PROGRESS` plans are excluded, but a plan rejected
  early at its threshold is included. The `InspectionSamplingCalculator`
  determines each terminal finding from that plan's saved policy. Its
  thresholds are educational examples, not an industry standard.

Require `0 <= D <= I` and `0 <= R <= P`. When `I > 0` and `D = 0`, report
`0.00%`; when `I = 0`, return a null/not-applicable ratio and
`NO_INSPECTED_UNITS`, not `0.00%`. When `P > 0` and `R = 0`, report `0.00%`;
when `P = 0`, return a null/not-applicable rate and
`NO_TERMINAL_SAMPLE_DECISIONS`. If both source populations and all denominators
are empty, also expose `NO_QUALITY_ACTIVITY`. An empty denominator for one measure
does not erase nonzero values in another. A missing, unauthorized, malformed,
or inconsistent source is an error rather than zero activity.

Currency is **not applicable**. These sources contain no approved defect-cost
valuation or FX evidence. Include no currency selector, FX conversion,
inventory cost, supplier charge, or monetary total; do not invent the cost of a
defect from a receipt or a free-form case description.

### Worked example

Assume the report zone is `Europe/Berlin`, and the inclusive dates are Friday
27 March through Monday 30 March 2026. The converted interval is
`[2026-03-26T23:00:00Z, 2026-03-30T22:00:00Z)`: the spring daylight-saving
change makes this a 95-hour interval, not four fixed 24-hour days. The report
is generated at `2026-03-31T10:00:00Z`.

Four nonconformance records were created in the interval. At
`sourceSnapshotAt`, two are `OPEN`, one is `UNDER_REVIEW`, and one is
`ACTION_REQUIRED`; therefore `C = 4`. These four case records remain separate
from inspection-unit measures. Assume the plans' effective sample size is five,
acceptance number is one, and rejection number is two: Plan A reaches the
rejection threshold early, Plan B completes within the acceptance number, Plan
C remains incomplete, and Plan D completes after a prior-period result.

| Plan | Cumulative result events in range | Terminal finding |
| --- | --- | --- |
| A | 2 inspected / 2 defects | `SAMPLE_REJECTED` |
| B | 5 inspected / 1 defect | `SAMPLE_ACCEPTABLE` |
| C | 2 inspected / 0 defects | `IN_PROGRESS` |
| D | 5 inspected / 2 defects (prior-period result: 3 / 1) | `SAMPLE_REJECTED` |

Plan A is terminally rejected when its second observed defect reaches the
rejection threshold, even though only two of five sample units were inspected.
It contributes `2 / 2` to `I / D` and counts in `P / R`. For Plan D, subtract
the immediately preceding result `3 / 1` from its in-range cumulative result
`5 / 2`, so only `2 / 1` contributes to this period. Thus
`I = 2 + 5 + 2 + 2 = 11` and `D = 2 + 1 + 0 + 1 = 4`; the observed sample
defect ratio is `100 × 4 / 11 = 36.36%`. Plans A, B and D have terminal
decisions, so `P = 3`, `R = 2`, and the rejected sample rate is
`100 × 2 / 3 = 66.67%`. Plan C contributes its observed event to `I` and `D`,
but not to the terminal outcome denominator. A rejected sample does not itself
prove a whole-lot rejection or an Inventory quarantine.

If the same interval contained four cases but no result events, the report
would still return `C = 4`; both inspection rates would be not applicable with
their independent empty states. It must not turn a source failure into that
example's zero inspection activity.

## Proposed Quality producer contract

Quality should own the source snapshot and return aggregates only. The proposed
method is `org.kitchensink.erp.quality.api.QualityService.qualityDefectSnapshot`,
returning `org.kitchensink.erp.quality.api.QualityDefectSnapshot`:

```java
QualityDefectSnapshot qualityDefectSnapshot(
    Actor actor, long entityId, Instant fromInclusive,
    Instant beforeExclusive, Instant generatedAt);
```

`QualityDefectSnapshot` would contain the entity, half-open instants,
`generatedAt`, `sourceSnapshotAt`, `C`, and the complete current-status map for
the cases counted by `C`, as of `sourceSnapshotAt` (including zero counts),
plus `I`, `D`, `P`, and `R`. It would validate positive entity identity,
non-null instants, a non-empty interval, nonnegative totals, status counts that
sum to `C`, and `D <= I`, `R <= P`. Use entity authorization and a single
Quality-owned read transaction. The new operation is a proposal, not an
available API; `QualityService.search` and `QualityInspectionPlanService`
remain bounded detail reads, not a consistent report source.

Reporting calls `PlatformService.entityTimeZone(actor, entityId)` for the entity
zone, validates local dates, converts them to these exact instants, calls the
public Quality source API once, calculates the two rates and renders the report.
Reporting must not page Quality APIs to
reconstruct one snapshot, join cases to plans by `sourceReference`, or read
Quality/Inventory tables directly.

## Owner decisions required before implementation

| Decision | Recommendation | Reason / consequence |
| --- | --- | --- |
| What does “defect” mean in the first report? | Show nonconformance case count separately from cumulative sampled defective units; do not merge or deduplicate the two. | A nonconformance has no typed defect count, and its optional `sourceReference` does not prove a link to an inspection plan. |
| What does a failed inspection mean? | Count terminal `SAMPLE_REJECTED` plans and divide by all terminal acceptable/rejected plans in the period. Label this “rejected sample rate.” | `SAMPLE_REJECTED` is an educational sampling result, not a whole-lot disposition or stock hold. |
| Which date and status model applies? | Use entity-local inclusive dates over case creation/result event instants; capture one `generatedAt` and label current case status as of `sourceSnapshotAt`. Do not offer historical `asOf` in the first version. | Existing reads do not provide a date-filtered consistent aggregate or historical status snapshot. |
| Should a failed sample count as rejected inventory? | No; show the Quality finding and any separately recorded disposition only if a later approved requirement needs it. | Quarantine/release is a distinct Quality-to-Inventory operation, not a calculator side effect. |
| Should costs or currency be included? | No currency or defect-cost measure. | Quality's public evidence contains no approved valuation, cost allocation, or FX source. |
| Who can view this entity-wide report? | Recommend local administrator access and aggregate-only output. | Descriptions, lot/serial references, and operator notes are not needed for the KPI and may reveal operational details. |

No additional Quality, Inventory, Finance, or Workflow write operation is
needed for this read-only definition. The owner must approve any broader
whole-lot defect estimate, source linkage, monetary valuation, or historical
status claim before implementation.

## Bounded implementation slices and estimates

These are future implementation estimates, not work authorized by this
documentation issue. No migration is expected for a read-only report.

| Slice | Owning module / boundary | Estimated production LOC | Estimated test LOC | Required evidence |
| --- | --- | ---: | ---: | --- |
| 1. Quality report source snapshot | Quality API and implementation; entity authorization, consistent aggregate, event deltas and status/outcome counts | 125–185 | 180–270 | Case type/date/status inclusion, exact event interval, cumulative delta arithmetic, terminal outcomes counted once, entity denial, zero populations, malformed evidence and consistent source snapshot. |
| 2. Reporting contract and calculation | Reporting API/service, Quality Maven/JPMS edge, date-zone conversion and report measures | 140–220 | 210–320 | Formula/denominator, exact rate rounding, DST boundaries, empty states, source errors, entity isolation, no case/plan join and no monetary data. |
| 3. Read-only report experience | Reporting route/template, printable output and safe CSV export | 125–205 | 170–270 | Date validation, local admin authorization, independent empty states, rendered/CSV agreement, CSV escaping and no sensitive source detail or state-changing action. |

The estimated total is 390–610 production LOC and 560–860 test LOC across
independently reviewable issues, subject to Planning's prerequisite checks and
the normal issue-size ceiling. Reporting's direct Quality dependency is allowed
by `specs/00-architecture.md` and Prompt 24; Quality must not depend on
Reporting. Stop and re-scope if an owner requires typed defect classification,
whole-lot estimation, or cost valuation rather than adding an unapproved
schema or inventing a substitute source.

## Verification boundary

This issue changes documentation only. It adds no API, formula implementation,
route, persistence, migration, or tests; application tests are not claimed.
Before a later implementation, verify the proposed API and formulas against the
current Quality/Reporting contracts and add database-backed tests for the
specified boundaries. Parent Reporting requirements remain broader than this
single report definition.