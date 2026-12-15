<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/core` / `/Users/heinz/git/kitchensink-core`.
- Current verified source revision: `f2382269aadcb5656a9a85ef3f14d1228908b425`
  on `feature/core`, synchronized with `origin/feature/core`; the Java 25 full
  reactor and packaged acceptance run passed at this exact revision.
- The previous pinned build failure for inactive-account journal reversal was
  resolved by Finance commit `efcab89`; the regression passes in the current
  full reactor build.
- The prior Catalog/Storefront facet slice remains available and unchanged.
  The latest integrated revision adds Operations lifecycle work and standalone
  Manufacturing, Quality and Service sources. Those three modules remain
  unregistered in the root reactor and canonical app.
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
| Accounting, Inventory, Procurement, Fulfillment | OUTSIDE CURRENT CORE SLICE | Registered modules; Finance and Logistics own implementation. Accounting V05003 adds atomic idempotent posting batches and persisted batch queries; the additive consumer contract remains PROPOSED pending review. Current global status and dependency map distinguish partial source from cross-module blockers. |
| Receivables, Payables, Treasury, Risk | OUTSIDE CURRENT CORE SLICE | Registered Finance-owned modules, all PARTIAL pending cross-module acceptance. QA-0001 is independently VERIFIED. |
| Projects, Workforce, Assets | OUTSIDE CURRENT CORE SLICE | Registered Operations-owned modules, all PARTIAL. Projects migrations extend through V17005; Workforce extends through V18005, including approved-claim reimbursement previews; Assets adds a current cost-center report. Late migrations V18002–V18005 postdate the prior integrated V25001; upgrade behavior remains unverified. |
| Manufacturing, Quality, Service | OUTSIDE CURRENT CORE SLICE | Standalone module sources exist but are not registered in the current root reactor or canonical app composition. Manufacturing migrations V14001–V14003 and Service migrations V16001–V16003 are below V25001; registration awaits owner review and an agreed, tested migration-upgrade path. |
| Subscriptions | VERIFIED | Prompt 20 implementation and registration are present in the current branch. V20001, public API, JDBC service, web workflow and documentation are present; service coverage is 99.5% lines / 89.2% branches. Concurrent exact plan/contract create retries return original IDs; conflicting plan terms fail without duplicate rows. Renewals remain non-posting previews. |
| Storefront | PARTIAL | Prompt 21 B2C catalog, cart, wish list and checkout simulation/history are present; Catalog-owned family/category facets are now wired through service, controller and UI. Approved simulations remain pending Workflow and do not create Sales orders or reserve stock. |
| Demo Data | PARTIAL / REGISTERED | `erp-demo-data` is wired into the root and app with V25001, an explicit opt-in seed loader and `/demo-data` UI. The SMALL recipe and idempotent retry are verified by its owner; larger profile performance and broad transaction histories remain open. |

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
- Fixed concurrent exact-retry races in Subscriptions plan and contract
  creation. Real-H2 concurrency tests cover exact retries and conflicting plan
  terms; no migration or public API signature change was needed.
- Reconciled the current Operations and standalone Manufacturing/Quality/Service
  inventory, migration heads, and latest full-verification evidence across the
  Core handoff, dependency map, and global implementation status. No production
  code, public API, module edge, or root/app registration changed in this
  documentation checkpoint.
- Verified the newly integrated source at `f238226` with a clean Java 25
  reactor/package run and refreshed the Core status, migration heads and
  late-migration caveat. Added the Accounting V05003 posting-batch consumer
  contract to the dependency map as PROPOSED and updated the global Accounting
  scope and Catalog branch-coverage measurement. The clean run does not
  establish upgrade behavior for migration versions added below V25001.

## Verification

- Java runtime: Amazon Corretto 25.0.4.1; Maven Wrapper 3.9.11.
- `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` on
  `f2382269aadcb5656a9a85ef3f14d1228908b425`: **384 Surefire and 13 Failsafe
  tests passed**, with 0 failures, errors or skips. All 13 packaged named-module
  distribution tests passed. The fresh packaged database applied **63
  registered migrations through V25001**, including Accounting V05003 and
  Workforce V18002–V18005.
- This clean-database run does not verify upgrading an existing database that
  already applied V25001 with later-arriving Accounting V05003 and Workforce
  V18002–V18005.
  Manufacturing V14001–V14003 and Service V16001–V16003 remain unregistered
  and were not part of this reactor or packaged run.
- The aggregate app/platform/foundation JaCoCo report remains 1643/1723 lines
  (95.4%) and 797/1007 branches (79.1%); Platform is 875/876 lines (99.9%) and
  570/603 branches (94.5%). These are the report's aggregate scope, not a
  whole-business-module coverage result. The clean verify does not run Javadoc.
- `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` on
  `4f726b470bef8b8e3cd97695249e8efcf67a44b2`: **337 Surefire and 13 Failsafe
  tests passed**, with 0 failures, errors or skips. This includes the packaged
  named-module distribution; its fresh-database path applied 58 migrations
  through V25001. Finance's inactive-account reversal regression passes.
  The run does not verify an upgrade from a previous integrated DB with V25001
  already applied before Workforce V18002–V18003 arrived.
- Focused Platform persistence, numbering and job-history tests from the
  preceding checkpoint: 52 passed. The focused Catalog/Storefront reactor test
  run passed, including 13 Catalog and 5 Storefront module tests.
- `JdbcCatalogService`: 698/727 lines (96.0%) and 304/356 branches (85.4%),
  meeting the 90%/85% service floor.
- `JdbcSubscriptionService`: 399/401 lines (99.5%) and 157/176 branches
  (89.2%). The packaged acceptance suite enforces 90% line / 85% branch after
  combining module unit and distribution execution data; the gate passed.
- `SubscriptionConcurrencyTest` verifies simultaneous exact retries for plans
  and contracts and rejection of conflicting concurrent plan terms.
- Current aggregate app/platform/foundation report: 1643/1723 lines (95.4%)
  and 797/1007 branches (79.1%); platform is 875/876 lines (99.9%) and
  570/603 branches (94.5%). The aggregate clears spec 00's 80% line / 70%
  branch targets for this report scope only; it is not an all-business-module
  coverage result.
- `git diff --check` — passed.

## Next Core action

Keep Projects through V17005 and Workforce through V18005 in the graph; include
Accounting V05003. Coordinate a deterministic upgrade path for these migrations
that arrived after the integrated V25001 before claiming persistent-database
upgrade support. Do not register or implement the proposed Workflow shipment
slice until Finance/Logistics accept the contract and route boundary, Integration
supplies the module source, and migration ordering is verified. Platform prompt
01 remains partial; Storefront checkout and subscription billing still require
accepted Workflow/Receivables contracts. Do not add a competing posting or
order-creation path.
