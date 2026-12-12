# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `master`
- Verified implementation revision: `a89e282bf5500867a7d3fc89b1c226a82d00387f`
  on `master` (local commit; not pushed).
- Current verified slice: additive Catalog family/category facets are available
  to Storefront search, with a Java 25 full reactor verification. The exact
  contract and checkpoint details are recorded in `handoff.md`.
- Overall Agent 01 scope remains in progress: Platform prompt 01 is partial and
  Storefront prompt 21 remains partial pending Workflow integration and other
  requirements. Do not mark Core complete.

## Module inventory

| Module/scope | State | Evidence and remaining work |
| --- | --- | --- |
| foundation | AVAILABLE | `Actor`, `EntityId`, exact `Money` and `Quantity`, bounded `PageRequest`/`Page<T>`, and `AuditTrail` are published. Four focused JUnit tests cover precision, explicit rounding, currency/unit boundaries, immutable paging and positive IDs. New contracts are additive; existing module APIs still use their established primitive IDs and page DTOs. |
| platform | PARTIAL | Existing local identity, entity, audit, hierarchy, notification, location, fiscal calendar, number series, attachments and job-history implementation remains. Prompt 01 is not complete; see `docs/implementation-status.md` for known deferred behavior. `PlatformService` implements the foundation `AuditTrail` contract. |
| CRM, Catalog, Pricing | AVAILABLE | Current APIs and implementations were exercised by full reactor and packaged module-path acceptance tests. Catalog now exposes an additive channel-search family/category facet overload; filtering occurs before pagination and is covered by Catalog and Storefront tests. |
| Quotations, Sales | AVAILABLE | Existing implementation and tests remain unchanged. Order, quote, reservation, fulfillment and billing-allocation boundaries are recorded in the existing status and dependency documents. |
| Accounting, Inventory, Procurement, Fulfillment | OUTSIDE CURRENT CORE SLICE | Source and migrations exist in the checkout. Their owners retain implementation ownership; no source files in these modules were changed. Fulfillment is registered and its current tree contains a public API, implementation, UI and V10001 migration, but the prior global table incorrectly said “Not started”; it is now marked PARTIAL pending confirmation by its owner. |
| Subscriptions | VERIFIED | Prompt 20 implementation and registration are present in master. V20001, public API, JDBC service, web workflow and documentation are present; service coverage is 99.5% lines / 89.2% branches. Renewals remain non-posting previews. |
| Storefront | PARTIAL | Prompt 21 B2C catalog, cart, wish list and checkout simulation/history are present; Catalog-owned family/category facets are now wired through service, controller and UI. Approved simulations remain pending Workflow and do not create Sales orders or reserve stock. |

## Changes in checkpoint

- Added backward-compatible family/category facet overloads to Catalog and
  Storefront public search APIs. Catalog normalizes optional codes and filters
  eligible channel SKUs in SQL before `LIMIT/OFFSET`; the original overloads
  remain unchanged for existing callers.
- Wired facet controls and pagination state through Storefront's controller and
  page. Added service, Catalog, MVC and rule-matrix coverage plus updated public
  contract, module and global status documentation.
- No migration or root registration change was needed. Catalog and Storefront
  continue to own their respective persistence; checkout remains a safe
  pending-Workflow simulation.

## Verification

- Java runtime: Amazon Corretto 25.0.4.1; Maven Wrapper 3.9.11.
- `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B clean verify` — passed.
- Surefire: 301 tests; 0 failures, 0 errors, 0 skipped.
- Failsafe: 13 packaged acceptance tests; 0 failures, 0 errors, 0 skipped.
- Focused Platform persistence, numbering and job-history tests from the
  preceding checkpoint: 52 passed. The focused Catalog/Storefront reactor test
  run passed, including 13 Catalog and 5 Storefront module tests.
- `JdbcCatalogService`: 698/727 lines (96.0%) and 303/356 branches (85.1%),
  meeting the 90%/85% service floor.
- `JdbcSubscriptionService`: 387/389 lines (99.5%) and 157/176 branches
  (89.2%). The packaged acceptance suite enforces 90% line / 85% branch after
  combining module unit and distribution execution data; the gate passed.
- Aggregate app/platform/foundation report: 1491/1551 lines (96.1%) and
  701/815 branches (86.0%); platform is 875/876 lines (99.9%) and 570/603
  branches (94.5%).
- `git diff --check` — passed.

## Next Core action

Continue Platform prompt 01 against its remaining requirements and test/doc
matrix without changing UI-owned assets. Continue the ready, independent
Storefront prompt 21 work; keep Sales order/reservation orchestration pending
Workflow rather than adding a competing posting path. The default demo
database's V05002 startup failure was cleared by the user reset; its running
application was confirmed responding on port 8080.
