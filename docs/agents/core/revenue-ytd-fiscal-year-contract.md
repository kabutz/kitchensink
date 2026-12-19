<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Revenue YTD fiscal-year contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REQ0001-16 / issue #821. Parent epic #794; REQ-0001-R5 and D1 in `docs/agents/integration/dashboard-metric-sources.md`.
- **Status:** **PROPOSED, documentation only.** No API, application code, migration, seed data, or Reporting availability is added. These signatures and rules require exact-blob review by Finance and Integration after merge.
- **Evidence baseline:** `origin/master` `8da8e2ab`. The current `FiscalPeriod` contract and Platform implementation were checked at this revision. Dashboard correction PR #824 is pending and is not treated as integrated.

## Decision

Platform owns an explicit, entity-scoped fiscal-year calendar made of inclusive date ranges. Each configured range is the authoritative fiscal year for that entity; its label does not determine its dates. Do not derive a fiscal-year boundary from a fiscal-period name, the first period in a calendar year, a period's `startsOn`, or January 1.

A fiscal year is distinct from a `FiscalPeriod`. Periods remain the existing posting-control ranges and may be monthly, quarterly, annual-looking, or otherwise configured. They need not be consecutive, annual, or aligned to fiscal-year boundaries. Neither the new lookup nor Reporting should query or infer fiscal years from period rows.

An entity can have no configured fiscal year for a date. Gaps between configured ranges are allowed and mean the fiscal year is unknown for those dates; there is no calendar-year fallback. Explicit ranges preserve historical boundaries and can represent non-calendar starts and varying year lengths without retroactively changing prior years when a start-month setting changes.

For a requested `asOf` date covered by a configured fiscal year, Revenue YTD uses the inclusive accounting range from that fiscal year's `startsOn` through `asOf`. If no fiscal year covers `asOf`, Revenue YTD remains `NOT_YET_REPORTED` rather than reporting a guessed period or a zero.

## Proposed Platform API

Illustrative contracts in the existing exported `org.kitchensink.erp.platform.api` package; they are not implemented:

```java
public record FiscalYear(long id, String name, LocalDate startsOn, LocalDate endsOn) {}

List<FiscalYear> fiscalYears(Actor actor, long entityId);
Optional<FiscalYear> fiscalYearOn(Actor actor, long entityId, LocalDate date);
void createFiscalYear(Actor actor, long entityId, String name,
                      LocalDate startsOn, LocalDate endsOn);
```

- `fiscalYears` returns the entity's definitions ordered by `startsOn`, then ID. It follows the entity-access checks of `PlatformService.fiscalPeriods`.
- `fiscalYearOn` returns the unique range containing `date`, including either endpoint, or `Optional.empty()` when the date is uncovered. Like `fiscalPeriodOn`, it is an informational read: it neither locks nor authorizes a posting. Null dates are invalid; an unrecognized actor or inaccessible entity is rejected.
- `createFiscalYear` requires a Platform administrator, validates the entity, nonblank name, and `startsOn <= endsOn`, rejects duplicate entity/name and any inclusive date overlap, and records the existing Platform audit event. Ranges may be adjacent; gaps are valid.
- Definitions are immutable through this initial contract so a later setup change cannot silently rewrite the date range used by historical reports. A correction/amendment workflow is not defined here and must be designed separately rather than added as an unreviewed update path.

## Migration and persistence shape

Append a Platform-owned migration at the next unused version in the existing `V01001`–`V01999` block. At the reviewed baseline the latest Platform migration is `V01025`, so the proposed filename is `V01026__platform_fiscal_years.sql`; recheck the version before implementation. Do not edit `V01005__fiscal_period.sql` or backfill fiscal years from existing periods.

The new `fiscal_year` table should contain an identity primary key, `entity_id` referencing Platform's `legal_entity`, a bounded non-null `name`, inclusive non-null `starts_on` and `ends_on`, and a check that the start is not after the end. Add a unique constraint on `(entity_id, name)` and a lookup index on `(entity_id, starts_on, ends_on)`. Preserve the usual SQL SPDX header and immutable-migration convention.

The database check and unique key do not prevent overlapping ranges. As `createFiscalPeriod` does today, serialize creation by locking the owning `legal_entity` row in the transaction, check for overlap in Platform-owned storage, then insert and audit. No default row is inserted: absence of a covering row must remain observable as an empty lookup.

## Core ownership and Reporting consumption

Core owns the future Platform implementation: publish `FiscalYear` and the methods on `PlatformService`, implement entity-scoped authorization and persistence in `JdbcPlatformService`, append the migration, and cover the contract with Platform tests and Javadoc. The type belongs beside `FiscalPeriod`; Platform already exports the API package. No new Maven or JPMS edge is needed.

Reporting already has a direct dependency on Platform and receives `PlatformService` through its existing composition. Its future Revenue YTD path should call `fiscalYearOn(actor, entityId, asOf)`. An empty result maps to `NOT_YET_REPORTED`; otherwise Reporting passes `startsOn` and `asOf` to the public `AccountingService.profitAndLoss(actor, entityId, from, to)` read. It must not read Platform tables directly or derive the interval independently. This proposal does not claim that Revenue YTD or the reporting metric package is implemented or available.

## Implementation verification to require

When this proposal is accepted and implemented, tests should cover exact start/end dates, dates immediately outside a range, an uncovered gap and an entity with no configured range; reject invalid and overlapping ranges; prove entity isolation and authorization; and verify persistence after reload. Include adjacent fiscal years, a non-January start, fiscal periods that do not align with the configured year, and labels that do not encode dates. Reporting tests should prove that an uncovered `asOf` is not shown as zero and that a covered date uses exactly `[startsOn, asOf]` through the public Accounting API.

## References

- `erp-platform/src/main/java/org/kitchensink/erp/platform/api/FiscalPeriod.java` and `PlatformService.java` (`fiscalPeriods`, `fiscalPeriodOn`, `createFiscalPeriod`)
- `erp-platform/src/main/java/org/kitchensink/erp/platform/internal/JdbcPlatformService.java`
- `erp-platform/src/main/resources/META-INF/kitchensink/db/migration/V01005__fiscal_period.sql`
- `erp-reporting/src/main/java/org/kitchensink/erp/reporting/internal/ReportingAutoConfiguration.java`
- `docs/module-dependencies.md` (Reporting already depends directly on Platform)
- `specs/01-platform.md`, `specs/00-architecture.md`, and `specs/05-accounting.md`