<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Reporting contract: ledger dashboard

AI-generated educational example. Not production software.

**Current contract status: ACCEPTED.** Core #455 and Finance #456 accepted the
exact proposal revision `41295f2cb09c20303da4888ba097763d12b31af0`, merged in
PR #418 and integrated at `origin/master` `79da33b94326902f81ed86ed0e7817e370f85fd3`.
The behavioral contract below remains normative; proposal-era review details
are historical. Issue #216 adds the standalone query module; root reactor and
application registration remain Core issue #360's follow-up.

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
  KPI. The returned statement has `startsOn == null` and `endsOn == asOf`;
  these are its own query bounds, not the dashboard's P&L range.
- Accounting computes `CURRENT-RESULT` from all posted/reversed P&L activity
  through `asOf` with no lower date bound. It is cumulative to that date, not
  the dashboard's selected `startsOn`–`endsOn` result or a fiscal-year result;
  the source description `Current period earnings` does not change that scope.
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
successful response preserves the exact entity and dates supplied, and both
statements match the requested entity and functional currency. The service
executes all component reads in one read-only repeatable-read transaction of
its own, so it does not join a weaker ambient transaction.

### Transaction boundary evidence

At the reviewed source revisions, `erp-app/pom.xml` pins Spring Boot 4.2.0 and
includes `spring-boot-starter-jdbc`; `application.properties` configures one
file-based H2 datasource. Boot JDBC auto-configuration supplies the
`JdbcTransactionManager` for the active datasource. No additional `DataSource`
bean or application-defined transaction-manager bean was found;
`DatabaseTest` injects the available `PlatformTransactionManager`.

`PlatformConfiguration` enables transaction management and injects the shared
`JdbcTemplate` into `JdbcPlatformService`. `AccountingConfiguration` injects
that same auto-configured `JdbcTemplate` and `PlatformService` into
`JdbcAccountingService`; both the entity lookup and statement queries use it.
`ReportingService.financialDashboard` is a public proxied
`@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)` entry
point with `Propagation.REQUIRES_NEW` for the whole dashboard operation. All
component reads join that one transaction; no new transaction is opened
between reads. Its H2 regression commits a posting between the P&L and balance
sheet reads while the caller has a `READ_COMMITTED` transaction, then verifies
the dashboard still reports the original repeatable-read snapshot.
`spring.aop.proxy-target-class=false` selects interface-based proxies, so the
public `ReportingService` interface is the transaction boundary callers enter.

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
- P&L rows and the total represent Accounting's inclusive `startsOn`–`endsOn`
  result; expenses are negative and income positive. In contrast, the
  balance-sheet `CURRENT-RESULT` row is cumulative P&L activity through
  `asOf`, with no lower bound. It may differ from the selected P&L result and
  must not be presented as that range or as fiscal-year earnings. Preserve the
  Accounting row, description, signs and currency; a future renderer must omit
  it or make its cumulative-through-`asOf` scope explicit under a separately
  reviewed presentation contract. A zero-activity entity still returns the
  source statements and zero-valued rows for its configured accounts; no
  fabricated demo values or hidden empty-state defaults are added.
- The first slice exposes account rows only. It must not show broken links or
  claim document-level drilldown until Accounting publishes a source-detail
  query with entity, account, date, and paging semantics.
- `FinancialDashboard` contains immutable `LegalEntity` and
  `FinancialStatement` values; Accounting's statement DTO already defensively
  copies its rows. No broader pageable report or export API is proposed until
  its sort, filter, pagination, and consistency behavior is specified.

## Behavioral acceptance and deferred packaging

The standalone module covers the service behaviors below. Application
registration and packaged distribution acceptance remain with Core issue #360:

1. For an entity with no journals, request a valid date range and assert the
   exact entity/currency/date fields, zero P&L totals, zero balance check, and
   no fabricated rows or amounts.
2. In an otherwise empty fixture with `asOf = endsOn`, post EUR 40 net income
   before `startsOn`, then EUR 300 income and EUR 50 expense inside the
   selected range. Assert the P&L source rows are +300/-50 and total 250,
   while `CURRENT-RESULT` is cumulative 40+300-50 = 290. Post a balanced
   balance-sheet journal on `asOf` and another after it; assert only the former
   contributes and the balance check remains zero.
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

## Registration status and owner decisions

- The standalone Maven artifact is `org.kitchensink.erp:erp-reporting`, with
  JPMS module `org.kitchensink.erp.reporting`. Its direct first-party
  dependencies are Foundation, Platform, and Accounting, all permitted by
  spec 24.
- The exported API exposes `Actor` (Foundation), `LegalEntity` (Platform), and
  `FinancialStatement` (Accounting); its descriptor uses `requires transitive`
  for those three modules. Only `org.kitchensink.erp.reporting.api` is
  exported; Spring composition remains internal.
- Spring Boot auto-configuration metadata is included in the standalone
  module. Root reactor and application registration remain owned by Core issue
  #360 and are deliberately outside Integration issue #216.
- The first query requires no schema or migration. No dashboard route, export,
  or broader KPI is included; future UI/export work must use the authorized
  DTO/query results and receive separate ownership and acceptance.
- Core #455 and Finance #456 accepted the exact contract revision recorded
  above; the cumulative `CURRENT-RESULT` clarification is part of that
  accepted contract. UI review remains separate from this query module.

Issue #216 implements the standalone `ReportingService.financialDashboard`
slice and its behavioral regression coverage. App registration and packaged
distribution acceptance remain follow-up work for Core issue #360.