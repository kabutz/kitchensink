<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed Reporting contract: ledger dashboard

AI-generated educational example. Not production software.

**Status: PROPOSED — not accepted or registered.** This is a read-only first
slice for review, not a claim that the Reporting module, dashboard, or KPI suite
exists. Core #346 accepted the phase-one graph and repeatable-read feasibility
but requested the cumulative-result clarification; Finance #347 conditionally
accepted the remaining Accounting semantics and requested the same clarification.
This revision remains proposed until both explicitly accept its exact wording;
#216 must remain blocked until then.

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
successful response must preserve the exact entity and dates supplied, and
both statements must match the requested entity and the entity's functional
currency. The response is assembled in one read-only transaction; a
repeatable-read snapshot is proposed so concurrent postings cannot make its
components observe different committed states. Core #346 confirms the design
is technically feasible with the current wiring, subject to the transaction
boundary below; no Reporting snapshot behavior exists until implementation
and its concurrent-posting test are integrated.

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
A future `ReportingService.financialDashboard` must be a public proxied
`@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)` entry
point, with all component reads joining the same transaction. Do not use
`REQUIRES_NEW` between reads or join a weaker ambient transaction. The future
implementation must test a posting committed between component reads and
prove one repeatable-read snapshot; this proposal does not claim that behavior
is implemented or tested. `spring.aop.proxy-target-class=false` selects
interface-based proxies, so the public `ReportingService` interface is the
transaction boundary callers must enter through.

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

## Initial acceptance expectations

Add focused service and named-module distribution tests after registration:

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

## Proposed registration and owner decisions

- Proposed Maven artifact `org.kitchensink.erp:erp-reporting` and JPMS module
  `org.kitchensink.erp.reporting`. The first query slice proposes only the
  direct first-party dependencies Foundation, Platform, and Accounting. They
  are permitted by spec 24; that specification lists allowed edges, not
  mandatory dependencies, so this slice does not require unused modules.
- The exported API exposes `Actor` (Foundation), `LegalEntity` (Platform), and
  `FinancialStatement` (Accounting). The proposed JPMS descriptor therefore
  uses `requires transitive` for those three modules so consumers can read all
  public API types. Current `erp-accounting/module-info.java` has a transitive
  Foundation edge and a direct Platform edge; `erp-app/module-info.java`
  directly requires Foundation, Platform, and Accounting. These existing
  edges do not register Reporting: the root POM and app descriptor currently
  contain no Reporting module or requirement. Core must accept this exact
  consumer-readability choice before a later registration change.
- Export only `org.kitchensink.erp.reporting.api`; keep composition and web
  implementation packages internal. The initial query requires no schema or
  migration; reserve `V24001`–`V24999` for a later persisted report/export job
  only if an accepted requirement needs persistence.
- No dashboard route is proposed until app registration and UI ownership agree
  on navigation and the intended no-data presentation. Future exports must
  serialize the same authorized DTO/query results, not run parallel SQL.
- **Core:** review at source `36e157b8279631426c3d2291664a0cc70de3d82f`
  accepted the phase-one dependency subset and repeatable-read design as
  technically feasible, while requiring the cumulative-result clarification.
  This exact revision still needs explicit acceptance; registration and app
  composition remain later work.
- **Finance:** review at source `a2e13184e51acdba656fe682c559585e868d0d1e`
  conditionally accepted the remaining statement semantics and required the
  same cumulative-result correction. This exact revision still needs explicit
  acceptance. Any display omission or relabel remains a separate UI decision.
- **UI:** review eventual screen, printable HTML, and CSV work after the query
  contract is accepted; no UI behavior is claimed by this proposal.

The revised contract remains unaccepted and unregistered; no Reporting source
or migration, module registration, UI route, or KPI implementation is included.
The Core and Finance reviews were source/test inspections only; their comments
report no application test execution. The revised contract SHA and explicit
accept/revise outcomes must be recorded on #346, #347, and #216 before #216
implementation proceeds.