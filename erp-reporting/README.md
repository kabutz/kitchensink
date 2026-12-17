<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Reporting module

AI-generated educational example. Not production software.

This standalone module implements the accepted `ReportingService.financialDashboard`
query and read-only report views. It composes the authorized
`PlatformService.legalEntity`, `AccountingService.profitAndLoss`, and
`AccountingService.balanceSheet` queries. It does not own accounting data,
persist snapshots, write audit events, or query another module's tables.

The session-selected local persona and entity are used for all three routes:
`GET /reporting/financial-dashboard` renders the statements and date controls,
`GET /reporting/financial-dashboard.csv` downloads the same rows and totals,
and `GET /reporting/financial-dashboard/print` renders a print-friendly copy.
All accept optional `startsOn`, `endsOn`, and `asOf` ISO dates. Defaults are
year-to-date through the entity-local current date; invalid ranges are rejected.
CSV text cells are quoted and guarded against spreadsheet-formula execution,
and HTML values are rendered with Thymeleaf escaping. No source-document links
or drilldown are provided.

The P&L bounds are inclusive posting dates. `CURRENT-RESULT` in the balance
sheet remains cumulative through `asOf`, not the selected P&L range; the
Accounting balance-sheet total remains its balance-check residual. Amounts and
functional currency are passed through from Accounting without conversion.
The public query validates `startsOn <= endsOn <= asOf` and reads all components
in one read-only repeatable-read transaction of its own, so it does not join a
weaker ambient transaction. The concurrent-posting test exercises this boundary
from an outer read-committed transaction.

Only `org.kitchensink.erp.reporting.api` is exported. Spring Boot discovers the
internal service and route configuration through the module's auto-configuration
metadata. Its business dependencies remain Foundation, Platform and Accounting.
No migration is required.