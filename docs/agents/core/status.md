# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/core` / `/Users/heinz/git/kitchensink-core`.
- Current checkout revision: `ec6d06a4e8547845209d4153590f45d58c0d1314`.
- Last complete verification recorded for unchanged runtime code:
  `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`; subsequent `ec6d06a` changes are
  documentation-only.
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
| Projects, Workforce, Assets | OUTSIDE CURRENT CORE SLICE | Registered Operations-owned modules, all PARTIAL. Dependency graph, migration heads and global status now reflect their current registration. |
| Manufacturing, Quality, Service | OUTSIDE CURRENT CORE SLICE | Standalone module sources exist but are not registered in the current root reactor or canonical app composition. Their owner retains implementation and integration responsibility. |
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
- Last recorded root result at `e2e61e2`: 312 Surefire tests and 13 Failsafe
  acceptance tests; 0 failures, 0 errors, 0 skipped. The full command and runtime
  evidence are recorded in `docs/implementation-status.md` and the UI handoff.
- A new `./mvnw -B clean verify` was started on this continuation but stopped
  after concurrent clean builds were observed in other worktrees; it produced
  no complete verification result. Do not treat it as a pass.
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

No independent cross-module integration work is ready: Platform prompt 01
remains partial at the explicit ownership boundaries, and Storefront checkout
and subscription billing require Workflow/Receivables contracts. Continue only
after the owning agents publish/accept those contracts. Do not add a competing
posting or order-creation path.
