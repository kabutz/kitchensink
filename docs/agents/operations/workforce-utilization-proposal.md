<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
AI-generated educational example. Not production software.

# Proposed workforce utilization measure

**Work package:** KS-24-009 / issue #910

**Status: PROPOSED — Reporting has no accepted workforce-utilization definition or source aggregate API.**

Reviewed at `origin/master` `afd7fbada2b3d99fa4991aef1501718a925805e9`, which includes source baseline `93d7d3d4cafcf3fcb94ed60c3f4abacd49cd1df2`. This is a contract proposal only: no implementation, schema, payroll data, or approval claim is included.

## Proposed measure

One report is for exactly one authorized legal entity and an inclusive `startsOn`–`endsOn` range of that entity’s local calendar dates. Use `PlatformService.entityTimeZone` for the entity’s current zone and clip scheduled shifts to the half-open local interval `[startsOn at 00:00, day after endsOn at 00:00)`. A shift ending at the upper boundary contributes its preceding interval; one starting there contributes nothing.

Define the period totals in exact seconds (scheduled shifts use local wall-clock duration; approved time uses `hours × 3,600`):

- `S`: duration of non-cancelled `SCHEDULED` shifts intersecting the window.
- `L`: the union of those scheduled intervals covered by approved leave dates for the same employee. Leave is whole weekdays; count only scheduled seconds on the leave dates, not `leaveDays × a presumed standard shift`. Pending/rejected leave and weekends do not reduce availability; overlapping leave dates subtract once.
- `A = max(0, S − L)`: scheduled availability after leave.
- `W`: exact seconds (`hours × 3,600`) from currently `APPROVED` time entries whose `workDate` is in the inclusive date range, less each fully reversed entry once if its reversal exists when the report is generated.
- `utilization = 100 × W / A`. Retain exact seconds for arithmetic; display hours to four decimals and the percentage to two decimals, using `HALF_UP` only for display. Do not clamp results to 100%.

If `A = 0`, the percentage is undefined (`null`, status `NO_SCHEDULED_AVAILABILITY`), not `0%` or infinity; still show `W`, `S`, and `L`. If `W > A`, show the value above 100% and the over-plan hours. The numerator is approved time by work date, not time allocated to a particular shift; this is a period-level proxy, not shift attendance or payroll.

Only `APPROVED` leave removes availability; the Workforce contract models inclusive Monday–Friday weekdays and no holiday calendar or partial-day leave. A full approved leave day removes all scheduled hours on that weekday for that employee. The report must not guess an eight-hour workday or subtract leave from unscheduled dates.

## Time, state, and history boundaries

`WorkforceShift` stores `LocalDateTime` without an offset; scheduling already measures local `Duration`. Use the same wall-clock arithmetic and never convert these values to UTC instants. DST gaps/repeated times and historical entity-zone changes are therefore not recoverable as actual elapsed time: label the unit as scheduled wall-clock hours and surface the current zone. If elapsed-time/DST accuracy is required, Workforce/Core must first approve and persist offset/zone evidence per shift.

Exclude `CANCELLED` shifts in the current state; include approved entries and subtract any full reversal present at generation time, even when it was recorded after the work date. Regenerating after a reversal or cancellation can therefore change a historical date range. `WorkforceTimeEntry` has no approval instant and `WorkforceShift` has no cancellation instant; generic history does not expose a typed public state query that reconstructs those records at an earlier `asOf`. Label this a current-state reconstruction with `generatedAt`, not an as-of historical snapshot. A reversal after generation changes only a later run.

`scheduleShift` rejects same-employee shift overlap, requires 11 hours’ rest, and caps a shift at 12 hours. If overlapping active intervals for one employee nevertheless appear in source data, fail with a data-quality error rather than double-counting them. Approved time entries have only a `workDate`, not a shift ID, so do not imply a one-to-one shift match.

## Worked outcomes

For entity `E-1` in `UTC`, range `2028-11-06` through `2028-11-07`:

| Source | Calculation |
| --- | --- |
| Monday shift `09:00–17:00`; Tuesday shift `09:00–17:00` | `S = 57,600 s = 16.0000 h` |
| Approved one-weekday leave on Tuesday | `L = 28,800 s = 8.0000 h`, so `A = 28,800 s = 8.0000 h` |
| Monday has `6.0000 h` (`21,600 s`) approved, including a `2.0000 h` (`7,200 s`) entry fully reversed before generation | `W = 21,600 − 7,200 = 14,400 s = 4.0000 h`; `utilization = 14,400 / 28,800 × 100 = 50.00%` |

Before that reversal, the same live calculation would show `21,600 / 28,800 × 100 = 75.00%`; a later rerun returns `50.00%`. The Tuesday leave does not remove any Monday time.

For a one-day range `2028-11-06`, a shift `2028-11-05 22:00–2028-11-06 02:00` contributes exactly `7,200 s = 2.0000 h` after clipping at local midnight. If `10,800 s = 3.0000 h` are approved for `workDate=2028-11-06`, the result is `150.00%` and `3,600 s = 1.0000 h` over plan; it is not capped. A shift `2028-11-06 22:00–2028-11-07 02:00` likewise contributes only `7,200 s = 2.0000 h` to that one-day range.

## Public API and Integration requirements

Reject null dates, `startsOn > endsOn`, invalid page/size values, and inaccessible entities. The viewer surface has no employee/team filters or subgroup drilldown; if a whole-entity total could identify one employee, Core/Integration must agree on suppression or deny viewer access before release.

Current `WorkforceService.shifts`, `leaveRequests`, and `timeEntries` return unpaged entity lists and are administrator-only; `timeEntryReversals` is fetched one entry at a time. Reporting has no workforce-utilization method. It must not read Workforce tables directly or call administrator-only reads with a synthetic actor.

Proposed public contract for owner review. `WorkforceUtilizationTotals` contains one `entityId`, date range, current `timeZone`, `generatedAt`, and exact `scheduledSeconds`, `approvedLeaveScheduledSeconds`, and `approvedWorkedSeconds`. `WorkforceUtilizationEmployeePage` contains only the requested administrator detail page, with stable employee identity and those three exact second totals per row, `page`, `size`, and `hasNext`. `WorkforceUtilizationReport` contains the whole-entity summary, nullable percentage/status, current zone, `generatedAt`, and a limitation note; `WorkforceUtilizationDetailPage` contains bounded administrator rows only.

Proposed signatures (all names and DTOs remain `PROPOSED`):

```java
org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals workforceUtilizationTotals(
        org.kitchensink.erp.foundation.api.Actor actor, long entityId,
        java.time.LocalDate startsOn, java.time.LocalDate endsOn);

org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage workforceUtilizationEmployeePage(
        org.kitchensink.erp.foundation.api.Actor actor, long entityId,
        java.time.LocalDate startsOn, java.time.LocalDate endsOn, int page, int size);

org.kitchensink.erp.reporting.api.WorkforceUtilizationReport workforceUtilization(
        org.kitchensink.erp.foundation.api.Actor actor, long entityId,
        java.time.LocalDate startsOn, java.time.LocalDate endsOn);

org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(
        org.kitchensink.erp.foundation.api.Actor actor, long entityId,
        java.time.LocalDate startsOn, java.time.LocalDate endsOn, int page, int size);
```

| Owner | Proposed query | Required semantics |
| --- | --- | --- |
| Workforce | `org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals org.kitchensink.erp.workforce.api.WorkforceService.workforceUtilizationTotals(Actor,long,LocalDate,LocalDate)` | Entity-scoped source aggregation for the full date range; returns only `S`, `L`, `W` (exact seconds), current zone, and generation instant. A viewer with access can receive these totals, never employee IDs, names, shift rows, employee counts, or payroll fields. The owner query batches reversal state. |
| Workforce | `org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage org.kitchensink.erp.workforce.api.WorkforceService.workforceUtilizationEmployeePage(Actor,long,LocalDate,LocalDate,int,int)` | Administrator-only, stable employee-ID ordering, bounded page (maximum 100), `hasNext`, and per-employee `S/L/W`; it must apply the same formula and entity scope. |
| Integration / Reporting | `org.kitchensink.erp.reporting.api.WorkforceUtilizationReport org.kitchensink.erp.reporting.api.ReportingService.workforceUtilization(Actor,long,LocalDate,LocalDate)` and `org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage org.kitchensink.erp.reporting.api.ReportingService.workforceUtilizationEmployeePage(Actor,long,LocalDate,LocalDate,int,int)` | Return the whole-entity summary independently of the optional administrator detail page. Validate `PlatformService.legalEntity` access and each returned `entityId`; no cross-entity/group totals. Viewer HTML/print/CSV contains aggregate values only; administrator drilldown is separately authorized. |

The exact DTOs, error rules, and transaction/read-snapshot boundary remain open for Core, Workforce, and Integration review. Summary totals must cover the whole requested range, never only the current detail page; pages must be stable, bounded, and complete without duplicate or skipped employees. CSV/export must use the same authorization and scope as HTML. No persistence migration is needed for this live current-state measure. A true historical `asOf` report requires a typed public event/history query; Workforce and Core must determine whether existing generic events suffice or append-only evidence and a migration are needed. Do not infer prior states from current rows.

## Evidence, tests, and decisions

Current sources: [`WorkforceService`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceService.java) defines the entity-scoped reads and role requirements; [`WorkforceShift`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceShift.java), [`WorkforceLeaveRequest`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceLeaveRequest.java), [`WorkforceTimeEntry`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceTimeEntry.java), and [`WorkforceTimeEntryReversal`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceTimeEntryReversal.java) define the available fields. [`specs/24-reporting.md`](../../../specs/24-reporting.md) requires KPI denominators, zero-data, as-of date, timezone, paging, drilldown, and no employee cross-entity leakage.

Existing regression references: [`WorkforceServiceTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceServiceTest.java) methods `shiftPlannerRejectsOverlapInsufficientRestAndExcessDuration` and `leaveRequestsReserveWeekdaysAndApprovedLeaveBlocksTime`; [`WorkforceAttendanceSafeguardsTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceAttendanceSafeguardsTest.java) methods `shiftBoundariesAndScopeAreEnforcedWithoutPartialWrites` and `concurrentOverlappingShiftsHaveOneWinnerAndAuditFailureAllowsRetry`; [`WorkforceRecoveryRegressionTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceRecoveryRegressionTest.java) method `lockedTimeReversalCanRetrySameKeyAfterCancellationAndReopen`; [`ReportingCrossEntityIsolationTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingCrossEntityIsolationTest.java) method `reportsDistinctValuesFromEachIndependentlyPopulatedEntity`; [`ReportingFinancialDashboardTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingFinancialDashboardTest.java) method `enforcesViewerEntityAccessBeforeReturningStatements`; and [`ReportingProjectMarginTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingProjectMarginTest.java) methods `pagesOneHundredAndOneProjectsWithoutDuplicates` and `rendersSelectedPageAndDeniesNonAdministratorAcrossAllRoutes`.

New integrated regressions must cover: exact start/end midnight clipping and cross-midnight shifts; cancelled versus scheduled shifts; approved, pending, rejected, weekend, and overlapping leave; reversal before/after generation; `0%`, above-100%, and zero-denominator output; empty entities; overlap data-quality failure; viewer aggregate with no employee detail; administrator stable paging/drilldown; denied entity access and foreign source rows; and HTML/print/CSV consistency. Reversal tests must assert that the approved source remains approved while its full reversal is subtracted.

- **Workforce:** confirm full-weekday leave subtraction, current-state status semantics, and provide bounded owner-owned aggregate/detail reads with batched reversal state.
- **Integration:** accept the KPI label/formula, report DTO and UI/export behavior, whole-range aggregate versus paged drilldown, and viewer/admin split.
- **Core:** decide whether current-zone wall-clock hours are acceptable or whether shift offsets and historical zone evidence are required before any elapsed-time or historical-as-of claim.

Until these owners accept the definitions and public read contracts, the measure remains `PROPOSED`; no payroll, rates, or employee-level viewer reporting is authorized here.