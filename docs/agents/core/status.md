# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `master`
- Base revision: `16edff5a74faaed8de5af7254879f4acc808d6e3`
- Existing Core commits: `42f57ca41dc0a900d06224ca890d525f8d74498c` and
  `b11f7a98b0286836768644030d1f7ac1f5cbb172`.
- Current verified slice: Subscriptions prompt 20 is implemented and the full
  Java 25 verification passes. Its source and registration changes are pending
  a coherent commit at this status revision.
- Overall Agent 01 scope remains in progress: Platform prompt 01 is partial
  and Storefront prompt 21 has not started. Do not mark Core complete.
- The checkout has unrelated `.idea` modifications and a pre-existing staged
  `scripts/sync-worktrees.sh`; neither is part of the Subscriptions change.

## Module inventory

| Module/scope | State | Evidence and remaining work |
| --- | --- | --- |
| foundation | AVAILABLE | `Actor`, `EntityId`, exact `Money` and `Quantity`, bounded `PageRequest`/`Page<T>`, and `AuditTrail` are published. Four focused JUnit tests cover precision, explicit rounding, currency/unit boundaries, immutable paging and positive IDs. New contracts are additive; existing module APIs still use their established primitive IDs and page DTOs. |
| platform | PARTIAL | Existing local identity, entity, audit, hierarchy, notification, location, fiscal calendar, number series, attachments and job-history implementation remains. Prompt 01 is not complete; see `docs/implementation-status.md` for known deferred behavior. `PlatformService` implements the foundation `AuditTrail` contract. |
| CRM, Catalog, Pricing | AVAILABLE | Current public APIs and implementation are present in this revision and were exercised by the full reactor and packaged module-path acceptance suite. Public surface and dependency notes are in `docs/module-dependencies.md`; no feature implementation was regenerated or altered. |
| Quotations, Sales | AVAILABLE | Existing implementation and tests remain unchanged. Order, quote, reservation, fulfillment and billing-allocation boundaries are recorded in the existing status and dependency documents. |
| Accounting, Inventory, Procurement, Fulfillment | OUTSIDE CURRENT CORE SLICE | Source and migrations exist in the checkout. Their owners retain implementation ownership; no source files in these modules were changed. Fulfillment is registered and its current tree contains a public API, implementation, UI and V10001 migration, but the prior global table incorrectly said “Not started”; it is now marked PARTIAL pending confirmation by its owner. |
| Subscriptions | VERIFIED | Prompt 20 implementation and root registration are in the current worktree. V20001, public API, JDBC service, web workflow and documentation are present; three database/service tests and one packaged module-path acceptance scenario pass. Service coverage is 99.5% lines / 89.2% branches; the packaged coverage gate is 90% / 85%. Renewals remain non-posting previews. |
| Storefront | NOT STARTED | Prompt 21 remains assigned to Core and is not implemented. |

## Changes in checkpoint

- Added documented, exact foundation money and quantity contracts, positive
  entity IDs, bounded immutable paging, and the append-only audit interface.
- `PlatformService` extends `AuditTrail` without changing existing method
  signatures or behavior.
- Updated architecture, dependency/migration protocol and global implementation
  status; see `docs/module-dependencies.md`.
- Added Subscriptions prompt 20 with entity-scoped immutable plans, contracts
  and rate snapshots, idempotent usage, lifecycle history and catch-up renewal
  previews. Root reactor, named-module distribution, app composition, Flyway
  discovery, startup boundary checks and home navigation register the module.
- Subscription invoice and ledger effects remain unimplemented by design;
  Receivables and Workflow own those integrations.

## Verification

- Java runtime: Amazon Corretto 25.0.4.1; Maven Wrapper 3.9.11.
- `./mvnw -B clean verify javadoc:javadoc javadoc:aggregate` — passed.
- Javadocs and aggregate Javadocs generated; Maven reported 100 warnings,
  primarily missing documentation tags in existing public records.
- Surefire: 143 tests; 0 failures, 0 errors, 0 skipped.
- Failsafe: 12 packaged acceptance tests; 0 failures, 0 errors, 0 skipped.
- `JdbcSubscriptionService`: 387/389 lines (99.5%) and 157/176 branches
  (89.2%). The packaged acceptance suite enforces 90% line / 85% branch after
  combining module unit and distribution execution data; the gate passed.
- Aggregate app/platform/foundation report: 1491/1551 lines (96.1%) and
  701/815 branches (86.0%); platform is 875/876 lines (99.9%) and 570/603
  branches (94.5%).
- `git diff --check` — passed after restoring `DistributionIT.java` to its
  existing formatting while retaining the Subscription scenario and coverage
  assertions.

## Next Core action

Continue Platform prompt 01 requirements and its test/doc matrix without
changing UI-owned assets, then implement the still-pending Storefront scope.
Keep Workflow prompt 23 effects as pending integration rather than adding a
competing posting path. The current Subscriptions changes still need their
coherent commit and handoff SHA recorded.
