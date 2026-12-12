# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/core` / `/Users/heinz/git/kitchensink-core`.
- Current synchronized revision: `b1924a2bd2264bf686c6616f47f53820677244de`
  on `feature/core`; the worktree was clean before this documentation update.
- Last complete verification recorded for unchanged runtime code:
  `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`; later synchronized revisions
  include owner changes and the current revision is covered by the failed
  pinned run recorded below.
- A pinned `clean verify` against the current synchronized revision failed in
  the Finance/QA-owned Accounting reversal regression test; details are below.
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
| Accounting, Inventory, Procurement, Fulfillment | OUTSIDE CURRENT CORE SLICE | Registered modules; Finance and Logistics own implementation. Current global status and dependency map distinguish partial source from cross-module blockers. The Financial postings note records that Accounting uses the Platform fiscal-period guard. |
| Receivables, Payables, Treasury, Risk | OUTSIDE CURRENT CORE SLICE | Registered Finance-owned modules, all PARTIAL pending cross-module acceptance. QA-0001 is independently VERIFIED. |
| Projects, Workforce, Assets | OUTSIDE CURRENT CORE SLICE | Registered Operations-owned modules, all PARTIAL. Projects migrations extend through V17005; upgrade from a previous integrated revision remains unverified because these versions are below V22001. |
| Manufacturing, Quality, Service | OUTSIDE CURRENT CORE SLICE | Standalone module sources exist but are not registered in the current root reactor or canonical app composition. Manufacturing migrations V14001–V14002 are below V22001; registration awaits an agreed and tested migration-upgrade path. |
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
- `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B clean verify` from
  an archive of exact revision `b1924a2bd2264bf686c6616f47f53820677244de`:
  failed in `erp-accounting`; 20 tests, 1 failure, 0 errors, 0 skipped.
  `AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated`
  expects reversal after account deactivation, but the service rejects the
  inactive account. Packaged acceptance did not run. This Finance/QA-owned
  failure is recorded, not changed by Core.
- Last recorded root result at `e2e61e2`: 312 Surefire tests and 13 Failsafe
  acceptance tests; 0 failures, 0 errors, 0 skipped. The full command and runtime
  evidence are recorded in `docs/implementation-status.md` and the UI handoff.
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

Reconcile any new owner handoffs and keep the Projects migration head at
V17005. Spec 00's dependency list is the allowed direct-edge graph, so a
phased Workflow slice may declare only the allowed edges it actually uses;
the current shipment proposal's Foundation, Platform, Fulfillment and
Accounting edges are allowed. Do not register or implement that proposal until
Finance/Logistics accept the contract and route boundary, Integration supplies
the module source, and the migration-upgrade path is verified. Platform prompt
01 remains partial; Storefront checkout and subscription billing still require
accepted Workflow/Receivables contracts. Do not add a competing posting or
order-creation path.
