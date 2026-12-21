<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
AI-generated educational example. Not production software.

# Proposed workforce utilization measure

**Work package:** KS-24-009 / issue #910

**Status: PROPOSED — Reporting has no accepted workforce-utilization definition or source aggregate API.**

Core and Integration reviewed proposal blob `acf39189b6a656d089ddbb564f1976948c2e4f1c`, present at then-current `origin/master` `187da749f6cd30393450db726c98ac61dabd48d6`. Source statements below are revalidated against current integrated `origin/master` `a91dc1ac821d8912ec63ac2577ce8bcd72e7cc2c`. This is a contract proposal only: no implementation, schema, payroll data, or approval claim is included.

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

`WorkforceShift` stores entity-local `LocalDateTime` values without per-shift zone or offset evidence; existing shift scheduling measures local wall-clock duration. `PlatformService.entityTimeZone` checks entity access and returns the current zone, which can later change. Use that current zone for the reporting period, but do not reconstruct elapsed DST time or historical zones from shift records. Label the unit as scheduled wall-clock hours in the current zone; this proposal makes no actual elapsed-time or historical/as-of claim. Core must decide whether any future requirement warrants persisting per-shift zone/offset evidence and the migration needed to support it.

Exclude `CANCELLED` shifts in the current state; include approved entries and subtract any full reversal present at generation time, even when it was recorded after the work date. Regenerating after a reversal or cancellation can therefore change a historical date range. The Workforce aggregate must compute `S`, `L`, `W`, reversal state, the current entity zone, and `generatedAt` within one read-only `REPEATABLE_READ` source snapshot; Reporting must preserve the owner-generated timestamp unchanged. Each administrator detail-page request is a separate current-state snapshot. Stable employee-ID ordering does not promise cross-request pagination consistency, and records may move between requests. `WorkforceTimeEntry` has no approval instant and `WorkforceShift` has no cancellation instant; generic history does not expose a typed public state query that reconstructs those records at an earlier `asOf`. Label this a current-state reconstruction with `generatedAt`, not an as-of historical snapshot. A reversal after generation changes only a later run.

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

Reject null dates, `startsOn > endsOn`, invalid page/size values, and inaccessible entities. Deny viewer access to utilization totals by default: a whole-entity aggregate can identify an employee in a one-person entity even without employee fields. Employee detail remains administrator-only. Viewer totals may be enabled only after Workforce and Integration owners accept an explicit suppression rule; until then, viewer HTML, print, and CSV must not expose totals. No suppression threshold or rule is assumed here.

Current `WorkforceService.shifts`, `leaveRequests`, and `timeEntries` return unpaged entity lists and are administrator-only; `timeEntryReversals` is administrator-only and fetched one entry at a time (zero or one record per entry). The proposed Workforce aggregate must batch reversal state inside Workforce. Reporting has no workforce-utilization method and must not enumerate those source lists, read Workforce tables directly, or call administrator-only reads with a synthetic actor.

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
| Workforce | `org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals org.kitchensink.erp.workforce.api.WorkforceService.workforceUtilizationTotals(Actor,long,LocalDate,LocalDate)` | Entity-scoped source aggregation for the full date range; returns only `S`, `L`, `W` (exact seconds), current zone, and generation instant from one read-only `REPEATABLE_READ` snapshot. The owner query batches reversal state. Viewer access to totals is denied by default until Workforce and Integration accept an explicit suppression policy; the DTO never includes employee IDs, names, shift rows, employee counts, or payroll fields. |
| Workforce | `org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage org.kitchensink.erp.workforce.api.WorkforceService.workforceUtilizationEmployeePage(Actor,long,LocalDate,LocalDate,int,int)` | Administrator-only, stable employee-ID ordering, bounded page (maximum 100), `hasNext`, and per-employee `S/L/W`; it must apply the same formula and entity scope. |
| Integration / Reporting | `org.kitchensink.erp.reporting.api.WorkforceUtilizationReport org.kitchensink.erp.reporting.api.ReportingService.workforceUtilization(Actor,long,LocalDate,LocalDate)` and `org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage org.kitchensink.erp.reporting.api.ReportingService.workforceUtilizationEmployeePage(Actor,long,LocalDate,LocalDate,int,int)` | Return the whole-entity summary independently of the selected administrator detail page. Preserve Workforce's `generatedAt` unchanged. Validate `PlatformService.legalEntity` access and every returned aggregate and row `entityId`; no cross-entity/group totals. Deny viewer HTML/print/CSV totals by default until an accepted suppression rule exists; administrator drilldown is separately authorized. The direct Reporting-to-Workforce edge is architecturally permitted and acyclic, but is not registered in the Reporting Maven/JPMS descriptors or `docs/module-dependencies.md`; adding it requires an authorized implementation issue. |

The exact DTOs and error rules remain `PROPOSED`, but the read-snapshot contract is required: compute `S`, `L`, `W`, reversal state, current zone, and `generatedAt` inside one read-only Workforce `REPEATABLE_READ` snapshot, then preserve that timestamp in Reporting. Summary totals cover the full requested range, independently of the selected detail page. Each bounded administrator detail request is its own current-state snapshot; stable ordering does not promise cross-request pagination consistency. CSV/export uses the same authorization and entity scope as HTML. No persistence migration is needed for this live current-state measure. A true historical `asOf` report requires typed public history evidence; Workforce and Core must decide whether existing generic events suffice or append-only evidence and a migration are needed. Do not infer prior states from current rows.

The architecture permits an acyclic Reporting-to-Workforce edge, but the current Reporting Maven dependency, `erp-reporting/module-info.java`, and `docs/module-dependencies.md` do not register it. This proposal does not add that edge; only an authorized implementation issue may update and verify those registrations.

## Evidence, tests, and decisions

Current sources: [`WorkforceService`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceService.java) defines the entity-scoped reads and role requirements; [`WorkforceShift`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceShift.java), [`WorkforceLeaveRequest`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceLeaveRequest.java), [`WorkforceTimeEntry`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceTimeEntry.java), and [`WorkforceTimeEntryReversal`](../../../erp-workforce/src/main/java/org/kitchensink/erp/workforce/api/WorkforceTimeEntryReversal.java) define the available fields. [`specs/24-reporting.md`](../../../specs/24-reporting.md) requires KPI denominators, zero-data, as-of date, timezone, paging, drilldown, and no employee cross-entity leakage.

Existing regression references: [`WorkforceServiceTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceServiceTest.java) methods `shiftPlannerRejectsOverlapInsufficientRestAndExcessDuration` and `leaveRequestsReserveWeekdaysAndApprovedLeaveBlocksTime`; [`WorkforceAttendanceSafeguardsTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceAttendanceSafeguardsTest.java) methods `shiftBoundariesAndScopeAreEnforcedWithoutPartialWrites` and `concurrentOverlappingShiftsHaveOneWinnerAndAuditFailureAllowsRetry`; [`WorkforceRecoveryRegressionTest`](../../../erp-workforce/src/test/java/org/kitchensink/erp/workforce/internal/WorkforceRecoveryRegressionTest.java) method `lockedTimeReversalCanRetrySameKeyAfterCancellationAndReopen`; [`ReportingCrossEntityIsolationTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingCrossEntityIsolationTest.java) method `reportsDistinctValuesFromEachIndependentlyPopulatedEntity`; [`ReportingFinancialDashboardTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingFinancialDashboardTest.java) method `enforcesViewerEntityAccessBeforeReturningStatements`; and [`ReportingProjectMarginTest`](../../../erp-reporting/src/test/java/org/kitchensink/erp/reporting/internal/ReportingProjectMarginTest.java) methods `pagesOneHundredAndOneProjectsWithoutDuplicates` and `rendersSelectedPageAndDeniesNonAdministratorAcrossAllRoutes`.

New integrated regressions must cover: exact start/end midnight clipping and cross-midnight shifts; cancelled versus scheduled shifts; approved, pending, rejected, weekend, and overlapping leave; reversal before/after generation; `0%`, above-100%, and zero-denominator output; empty entities; overlap data-quality failure; default denial of viewer totals across HTML/print/CSV; administrator stable paging/drilldown; denied entity access and foreign source rows; and HTML/print/CSV consistency. Only if owners later accept a suppression rule should tests cover the permitted aggregate, with no employee detail. Reversal tests must assert that the approved source remains approved while its full reversal is subtracted.

- **Workforce (owner-only):** choose (A) the proposed current-status, full-weekday leave semantics and entity-scoped aggregate/detail reads with batched reversal state, or (B) different explicit source semantics and a matching owner API before approval. Reporting must not infer this contract from administrator list reads.
- **Integration (owner-only):** choose (A) keep totals administrator-only until a suppression rule is accepted, or (B) approve an explicit suppression rule before enabling viewer totals. Administrator employee detail remains separate and bounded.
- **Core (owner-only):** choose (A) accept current-zone wall-clock hours only as a current-state period proxy with no elapsed-DST or historical/as-of claim, or (B) require persisted per-shift zone/offset evidence and any needed migration before making those claims.

Until these owners accept the definitions and public read contracts, the measure remains `PROPOSED`; no payroll, rates, or employee-level viewer reporting is authorized here.