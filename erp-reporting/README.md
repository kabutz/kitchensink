<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Reporting module

AI-generated educational example. Not production software.

This standalone module implements the accepted first Reporting slice:
`ReportingService.financialDashboard`. It composes the authorized
`PlatformService.legalEntity`, `AccountingService.profitAndLoss`, and
`AccountingService.balanceSheet` queries. It does not own accounting data,
persist snapshots, write audit events, provide UI/export routes, or query
another module's tables.

The P&L bounds are inclusive posting dates. `CURRENT-RESULT` in the balance
sheet remains cumulative through `asOf`, not the selected P&L range; the
Accounting balance-sheet total remains its balance-check residual. Amounts and
functional currency are passed through from Accounting without conversion.
The public query validates `startsOn <= endsOn <= asOf` and reads all components
in one read-only repeatable-read transaction of its own, so it does not join a
weaker ambient transaction. The concurrent-posting test exercises this boundary
from an outer read-committed transaction.

Only `org.kitchensink.erp.reporting.api` is exported. Spring Boot discovers the
internal service configuration through the module's auto-configuration
metadata. Root reactor and application registration remain owned by Core issue
#360; until that work is integrated, this module is intentionally not listed in
the root POM or application module descriptor. No migration is required.