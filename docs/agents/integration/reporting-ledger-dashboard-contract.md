<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed Reporting contract: ledger dashboard

AI-generated educational example. Not production software.

**Status: PROPOSED — not accepted or registered.** This is a read-only first
slice for review, not a claim that the Reporting module, dashboard, or KPI suite
exists. The proposal uses the published Platform and Accounting contracts in
this checkout; Core and Finance review is required before implementation.

## Existing public behavior

- `PlatformService.legalEntity(Actor, long)` resolves an entity the actor may
  access and returns its stable code, display name, and functional currency.
- `AccountingService.profitAndLoss(Actor, long, LocalDate, LocalDate)` returns
  account rows and a total for an inclusive posting-date range. Revenue is
  positive and expenses are negative in the returned rows; the total is their
  sum, in functional currency, rounded by Accounting to two decimals.
- `AccountingService.balanceSheet(Actor, long, LocalDate)` returns posted
  asset, liability, and equity rows through an inclusive as-of posting date,
  plus the `CURRENT-RESULT` row. Its `FinancialStatement.total` is the
  Accounting balance-check amount (expected to be zero), not a total-assets
  KPI.
- The statement APIs use business `LocalDate` values; they do not accept a
  timezone, perform currency conversion, expose source-document drilldown, or
  read another entity's data. They include posted/reversed journal activity as
  implemented by Accounting.

These are API and source observations, not packaged Reporting behavior or an
end-to-end reconciliation test. The complete KPI suite, exports, dashboard UI,
and source-document drilldown remain unimplemented.

## Proposed contract

**Proposed public interface:**
`org.kitchensink.erp.reporting.api.ReportingService`

```java
package org.kitchensink.erp.reporting.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

public interface ReportingService {
    FinancialDashboard financialDashboard(Actor actor, long entityId,
                                          LocalDate startsOn, LocalDate endsOn,
                                          LocalDate asOf);
}
```

Proposed response DTO:

```java
package org.kitchensink.erp.reporting.api;

import java.time.LocalDate;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.platform.api.LegalEntity;

public record FinancialDashboard(LegalEntity entity, LocalDate startsOn,
                                 LocalDate endsOn, LocalDate asOf,
                                 FinancialStatement profitAndLoss,
                                 FinancialStatement balanceSheet) {}
```

The API is a query only: it does not persist snapshots, write audit records,
post journals, or modify source modules. It calls the two public Accounting
queries and the Platform entity query; it never queries foreign tables. A
successful response must preserve the exact entity and dates supplied, and
both statements must match the requested entity and the entity's functional
currency. The response is assembled in one read-only transaction; a
repeatable-read snapshot is proposed so concurrent postings cannot make its
components observe different committed states. Core must confirm transaction
configuration and the app's single-database boundary.

## Semantics and validation

- `startsOn` and `endsOn` are inclusive journal posting dates for profit and
  loss; `asOf` is an inclusive posting-date cutoff for the balance sheet. Require
  non-null dates and `startsOn <= endsOn <= asOf`. Invalid ranges fail with
  `IllegalArgumentException`; inaccessible or unknown entities retain the
  Platform/Accounting authorization and not-found behavior.
- Dates are accounting business dates, not event timestamps. No timezone
  conversion or end-of-day interpretation is performed. A future date is not
  silently changed to the current date.
- All displayed money is in the single legal entity's functional currency.
  There is no cross-entity aggregation, translation, or FX. Preserve Accounting
  amounts and rounding; Reporting must not round, recalculate, or relabel the
  balance-sheet check as total assets.
- P&L rows and the total represent Accounting's inclusive-period result;
  expenses are negative and income positive. Balance-sheet rows are the
  Accounting as-of values and include its current-result row. A zero-activity
  entity still returns the source statements and zero-valued rows for its
  configured accounts; no fabricated demo values or hidden empty-state defaults
  are added.
- The first slice exposes account rows only. It must not show broken links or
  claim document-level drilldown until Accounting publishes a source-detail
  query with entity, account, date, and paging semantics.
- `FinancialDashboard` contains immutable `LegalEntity` and
  `FinancialStatement` values; Accounting's statement DTO already defensively
  copies its rows. No broader pageable report or export API is proposed until
  its sort, filter, pagination, and consistency behavior is specified.

## Initial acceptance expectations

Add focused service and named-module distribution tests after registration:

1. For an entity with no journals, request a valid date range and assert the
   exact entity/currency/date fields, zero P&L totals, zero balance check, and
   no fabricated rows or amounts.
2. Post known income and expense journals inside and outside inclusive period
   boundaries; assert exact source rows and total. Post a balance-sheet journal
   on the `asOf` date and another after it; assert only the former contributes.
3. Use a legal entity with a different functional currency; prove no currency
   mixing or conversion. A viewer with access to one entity must be denied
   another entity, and failures must reveal no statement rows.
4. Reject null dates, inverted ranges, and `endsOn` after `asOf`; verify no
   writes or audit entries occur. Under concurrent posting, verify the
   dashboard's statement components use the agreed read snapshot.
5. Compare both dashboard statements to `AccountingService` results for the
   same actor, entity, and dates. For any future HTML/CSV renderer, assert that
   rendered totals match these DTOs, CSV cells are escaped, and date boundaries
   remain unchanged.

This slice deliberately does not claim inventory turns/aging, sales by
channel/customer/product, OTIF, manufacturing yield, quality defects, service
SLA, workforce utilization, project margin, recurring revenue, cash conversion,
risk KPIs, safe downloadable CSV, printable HTML, or document drilldown. Each
requires additional owned public read contracts and separately documented
denominators, date cutoffs, entity/currency semantics, and tests. Do not query
their module tables to fill gaps.

## Proposed registration and owner decisions

- Proposed Maven artifact `org.kitchensink.erp:erp-reporting` and JPMS module
  `org.kitchensink.erp.reporting`. The first query slice needs direct first-party
  dependencies on Foundation, Platform, and Accounting; all are permitted by
  spec 24. That spec lists allowed dependencies, not mandatory edges; this
  slice does not propose requiring unused modules. Core should confirm the
  actual phase-one graph and update root/app wiring and named-module proof
  before implementation.
- Export only `org.kitchensink.erp.reporting.api`; keep composition and web
  implementation packages internal. The initial query requires no schema or
  migration; reserve `V24001`–`V24999` for a later persisted report/export job
  only if an accepted requirement needs persistence.
- No dashboard route is proposed until app registration and UI ownership agree
  on navigation and the intended no-data presentation. Future exports must
  serialize the same authorized DTO/query results, not run parallel SQL.
- **Core:** decide phased registration, read-only transaction/snapshot support,
  module composition, and graph updates.
- **Finance:** confirm the exposed statement fields and the meaning of
  `FinancialStatement.total` on both statement types as dashboard labels.
- **UI:** review eventual screen, printable HTML, and CSV work after the query
  contract is accepted; no UI behavior is claimed by this proposal.

No contract has been accepted, no Reporting source or migration exists, and no
module registration, UI route, or KPI implementation is included here.