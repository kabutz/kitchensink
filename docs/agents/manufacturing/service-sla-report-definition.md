<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed Service SLA report definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-373 / issue #1223, under #218.
- **Status:** **PROPOSED** for the end-to-end report. Issue #1297 adds the Service-owned SLA population query; the Reporting API, route, and persisted report remain unimplemented.
- **Evidence baseline:** `origin/master` `34e884c63fdd4d64c9818bea6ba155b4c587ae9a`.
- **Scope:** One entity-scoped Service SLA report, using public owner-module APIs only. It does not change Service ticket lifecycle or SLA agreements.

## Existing source and exact gap

`ServiceTicketService.slaStatus(actor, entityId, ticketId, measuredAt)` is an
entity-authorized, per-ticket query. It evaluates elapsed business time from
the ticket's `openedAt` through the caller's explicit `measuredAt`, using the
ticket's immutable `ServiceSlaPolicy` and `BusinessHoursCalendar` snapshots.
The calendar snapshot has one same-day local work window, working weekdays,
holidays, and its own `ZoneId`. Opens are included, closes are excluded, and
the target is met at equality; `breached` is true only when elapsed business
time is strictly greater than the target. Weekends, holidays, and time outside
the saved window contribute no time. The calculator returns exact `Duration`
values and does not use currency or rounding.

`ServiceTicket` also exposes its current state, opening instant, SLA evidence
reference, and append-only history. The history records opening, lifecycle
commands, and work notes; the public contract does not define a distinct
first-acknowledgement or first-response event. The SLA policy stores a target
duration but no target kind. Consequently the current API does not establish
whether the target is for acknowledgement, first response, repair start, or
resolution. `slaStatus` also has no ticket-state or stop-time input: evaluating
a completed ticket at a later time continues to count business time after its
completion.

The earlier population reads were insufficient for a report:

- `searchTickets` supports literal text and current-state filters with bounded
  pages; it has no opening-date filter or aggregate result.
- `ticketCountsByState` returns current entity-wide state counts, without a
  date range or SLA evaluation.
- `slaStatus` requires a separate ticket ID and measurement call. Walking
  `searchTickets` pages and calling it per ticket would make Reporting
  responsible for pagination, a large N+1 read, and a potentially inconsistent
  population.
- `ServiceTicketService.slaBacklog` supplies the Service-owned aggregate read
  for an entity, half-open opening-instant interval, and one measurement
  instant. It returns eligible and breached counts with the interval,
  measurement instant, and source snapshot time; it exposes no ticket details.
- `ReportingService` currently has no Service-backed SLA query. Its module
  descriptor and POM do not depend on `erp-service`.

Service owns the ticket, history, target and calendar evidence. Platform owns
the legal entity and its reporting time zone. The architecture permits
Reporting to depend directly on Service; Service must not depend on Reporting.
The root application already includes the Service module. The new aggregate is
source evidence only, not a finished report. Do not query `service_*` tables
from Reporting or infer SLA values from CRM, Inventory, billable-work, or
financial data.

## Recommended report: open-ticket SLA exposure

Name the first report **Open-ticket SLA exposure**. It is a point-in-time view
of the currently active ticket backlog, not a closed-period response or
resolution performance score.

### Population and date/time rules

1. Require an actor with access to one selected legal entity. Recommend
   administrator-only access for the entity-wide aggregate; return no customer,
   asset, serial, description, or work-note details.
2. Accept `startsOn` and `endsOn` as inclusive local dates. Resolve the entity's
   current `ZoneId` once through `PlatformService.legalEntity` and echo that
   zone in the report. Require `startsOn <= endsOn` and do not accept an end
   date after the entity-local date at report generation.
3. Convert the selected dates to the half-open opening-instant interval
   `[startsOn.atStartOfDay(zone), endsOn.plusDays(1).atStartOfDay(zone))`.
   Use `ServiceTicket.openedAt` for cohort selection. Do not use `openedOn` as
   the reporting date: Service derives that field in the ticket's SLA calendar
   zone for warranty evaluation, and different tickets may have different
   calendar zones.
4. Capture one exact `generatedAt` instant for the report. Include tickets
   opened inside the selected interval and no later than `generatedAt` whose
   state in the Service source snapshot is `OPEN`, `IN_PROGRESS`, or
   `WAITING_FOR_PARTS`. Exclude `COMPLETED_NO_PARTS`,
   `COMPLETED_WITH_PARTS`, and `CANCELLED`. This is a current-state report;
   do not accept an arbitrary historical `asOf` date unless Service first
   provides a state-as-of source read.
5. Evaluate every included ticket at that same `generatedAt` using its saved
   SLA calendar zone and policy. The report's entity zone controls date
   selection and display only; it must not replace or reinterpret a ticket's
   calendar snapshot. A missing or inconsistent required ticket snapshot is a
   source-integrity error, not a reason to silently omit that ticket.

`ServiceTicketService.slaBacklog` reads membership, current states, and SLA
evidence in one repeatable-read Service transaction and returns its
`sourceSnapshotAt` with the aggregate. Reporting must not join separate
ticket-page and status calls and label them as one instant. This remains a
Service-owned consistency boundary; the proposal does not claim an atomic
snapshot spanning separate owner APIs.

### Measures, denominator, and zero data

Let `N` be the number of tickets in the population above and `B` the number
whose `ServiceSlaEvaluation.breached()` is true at `generatedAt`.

- **Eligible open tickets (`N`):** the denominator; include only active states
  with their required evidenced SLA snapshots and openings in the selected
  range.
- **Breached open tickets (`B`):** eligible tickets whose elapsed business
  time is strictly greater than their own target at `generatedAt`.
- **Within-target open tickets:** `N - B`. Equality with the target remains
  within target, even though its remaining duration is zero.
- **Open-ticket breach rate:** `100 × B / N`, displayed to two decimal places
  using decimal arithmetic and `HALF_UP`. Do not calculate from rounded
  per-ticket values.
- **Zero eligible tickets:** return counts of zero, a null/not-applicable rate,
  and an explicit `NO_ELIGIBLE_TICKETS` state. Display “—”, not `0.00%`;
  there is no denominator. A failed, unauthorized, or missing source read is
  an error, never a zero-data result.

The report measures ticket counts and business durations. **Currency is not
applicable**: include no currency filter, FX rate, cost, charge, or monetary
total. Do not label the result as a service response-time or resolution-time
compliance rate. Do not add an “at risk” bucket until an owner-approved
threshold is supplied; the current contract defines breach, not a warning
window.

### Worked example

Assume the report zone is `Europe/Berlin`, and two active tickets fall inside
the inclusive local-date range Friday 3 April through Monday 6 April 2026.
The saved ticket calendars are Monday–Friday, 09:00–17:00, with no holidays.
The report is generated at `2026-04-06T09:00:00Z` (11:00 in Berlin).

| Ticket | Opened at | Target | Business time elapsed at report | Result |
| --- | --- | --- | --- | --- |
| A | `2026-04-03T14:30:00Z` (Friday 16:30 local) | 3 hours | 30 minutes Friday + 2 hours Monday = 2 hours 30 minutes | Within target; 30 minutes remain |
| B | `2026-04-06T07:30:00Z` (Monday 09:30 local) | 1 hour | 1 hour 30 minutes | Breached |

Thus `N = 2`, `B = 1`, within-target tickets `= 1`, and the breach rate is
`100 × 1 / 2 = 50.00%`. A ticket exactly at its target boundary is not
breached; the existing `ServiceSlaCalculatorTest` covers that boundary.

## Required owner-module reads

| Owner | Existing public source | Contract or remaining work |
| --- | --- | --- |
| Service | `ServiceTicketService.ticket`, `searchTickets`, `ticketCountsByState`, `slaStatus`, and `slaBacklog`; immutable ticket, SLA/calendar snapshots, and history | Issue #1297 provides the entity-authorized, date-filtered aggregate at one measurement instant. It returns eligible/breached counts, interval, measurement instant, and source snapshot time only; it exposes no customer/work-note fields and requires no new schema. |
| Platform | `PlatformService.legalEntity(actor, entityId)` | Already supplies entity access and the time zone used to interpret inclusive report dates. Resolve it once and include the resolved zone in the result. No new producer read is currently missing. |
| Reporting | `ReportingService` and existing entity-scoped report patterns | Add a read-only report API that validates dates, obtains the entity zone and Service snapshot through public APIs, and returns the definition above. Add the direct Service Maven/JPMS edge and wiring in Reporting; do not add a reverse edge or query foreign tables. |

The Service-owned aggregate operation accepts exact opening instants and the
common measurement instant, enforces entity authorization, and reads the
complete qualifying population in one transaction. It includes the denominator
and breach count so the returned result can be checked for `0 <= B <= N`;
Reporting owns report presentation, not Service tables. Its public contract is:

```java
ServiceSlaBacklogSnapshot slaBacklog(
    Actor actor, long entityId, Instant openedAtFromInclusive,
    Instant openedAtBeforeExclusive, Instant measuredAt);
```

Service exposes this signature through `ServiceTicketService.slaBacklog`.
Service remains authoritative for the source read and SLA evaluation;
Reporting remains the report-facing consumer. No Catalog, CRM, Inventory,
Workforce, Finance, or Workflow producer is needed for the defined measure.

## Owner decisions required before implementation

| Decision | Recommendation | Reason / consequence |
| --- | --- | --- |
| What event does the evidenced target measure? | Approve the first report only as open-ticket elapsed-time exposure at a captured instant. Do not describe it as response or resolution compliance. | The current policy has a duration but no target kind or response event. A closed-ticket KPI needs an explicit milestone and authoritative timestamp. |
| Which ticket states and date cohort define the denominator? | Use active states `OPEN`, `IN_PROGRESS`, and `WAITING_FOR_PARTS`, opened in the selected inclusive date range; exclude both completion states and `CANCELLED`. | This reports current backlog exposure. A completed-ticket cohort is a separate definition, not an implicit change of denominator. |
| Which zone defines the date filter? | Use the entity's current time zone captured once for the report period and display; always calculate SLA in each ticket's stored calendar zone. | `openedOn` is based on the ticket calendar and must not silently become an entity-wide reporting date. |
| Should a user request a historical `asOf`? | No for the first slice: capture `generatedAt` now and report the current active population. | The existing status method accepts an instant, but the current ticket read exposes current state; backdating only SLA elapsed time would misclassify which tickets were active then. A historical view needs Service to reconstruct state from history in the same source read. |
| Should the report expose small-cell details or an “at risk” band? | Keep the first view administrator-only and aggregate-only; omit an at-risk band. | Ticket-level customer/equipment data are unnecessary for this KPI, and no warning threshold is specified. Any drilldown or threshold needs separate approval and tests. |

No currency decision is needed for this definition. If the owner instead
requires completed-ticket performance, choose the precise event first (for
example, first response versus completed repair), whether cancelled/reopened
tickets count, and whether the applicable target is snapshotted per milestone.
Then add that event and denominator to a separately reviewed contract; do not
reinterpret this open-backlog measure.

## Bounded implementation slices and estimates

The remaining estimates are for later implementation slices; issue #1297 has
completed the Service producer read. Production and test lines are estimated
separately; no migration is expected for a read-only snapshot.

| Slice | Owning module / boundary | Estimated production LOC | Estimated test LOC | Required evidence |
| --- | --- | ---: | ---: | --- |
| 1. **Implemented by #1297 — Service SLA population snapshot** | Service API and implementation; entity/date-filtered source read, common measurement instant, minimal aggregate and source validation | 110–170 | 170–260 | Database-backed coverage includes active/terminal states, exact interval/measurement boundaries, entity isolation, saved timezone/holiday evidence, zero population, malformed source evidence and persistence reload. Existing calculator tests retain boundary/holiday/DST coverage. |
| 2. Reporting contract and calculation | Reporting API, DTO, service implementation, POM/JPMS edge and Spring wiring | 130–210 | 190–300 | Exact numerator/denominator, percentage rounding, `NO_ELIGIBLE_TICKETS`, date-zone conversion, source error propagation, entity isolation, no customer data and JPMS wiring. |
| 3. Read-only report experience | Reporting route/template, printable output and safe CSV export | 120–200 | 160–260 | Date validation, administrator authorization, empty state, table/print/CSV agreement, CSV escaping, and no ticket-level detail or state-changing action. |

The expected implementation is approximately 360–580 production LOC and
520–820 test LOC across independently reviewable slices, subject to the normal
issue-size ceiling and Planning's prerequisite checks. If the producer read
requires additional persistence or a different SLA event model, stop and
re-scope rather than adding an unapproved migration or inventing a substitute
source. Core/Integration should verify the Reporting-to-Service JPMS/reactor
edge and canonical route after the slices are accepted; no new stock, financial,
or cross-module write effect is involved.

## Verification boundary

This remains a proposal for the end-to-end report; it does not add the Reporting
API, route, or persisted report. Issue #1297 implements and tests the Service
population query. The focused SLA calculator tests cover strict target
equality, holidays, weekends, calendar-zone daylight-saving changes, and
invalid intervals; the new database-backed population tests cover the producer
read. No tests or application checks are claimed for Reporting integration
until that slice is implemented. Parent issue #218 remains blocked for its
other unscoped departmental reports; this proposal alone does not complete or
unblock that broader issue.