<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Agent 01 — Core handoff

AI-generated educational example. Not production software.

## Current Core handoff — f238226

- Assigned worktree/branch: `/Users/heinz/git/kitchensink-core` /
  `feature/core`. Verified source revision:
  `f2382269aadcb5656a9a85ef3f14d1228908b425`, synchronized with
  `origin/feature/core`.
- The existing foundation, Platform, CRM, Catalog, Pricing, Quotations, Sales,
  Subscriptions and Storefront contracts remain available in the checkout. Their
  public signatures and semantics are documented below and in
  `docs/module-dependencies.md`.
- Accounting now also exposes atomic batch posting and persisted batch queries
  under V05003. `AccountingService.postBalancedBatch(Actor, long,
  PostingBatchRequest)` returns the saved `PostingBatch`; identical retries
  return the persisted batch and any invalid child rolls back the full
  transaction. The additive consumer contract remains PROPOSED pending review;
  it does not add a module edge.
- The root reactor/app already register Projects, Workforce and Assets. The
  dependency table records their actual JPMS edges and Projects migrations
  through V17005 (plus Workforce V18001–V18005 and Assets V19001). Their
  contracts/source are present but those Operations modules remain PARTIAL;
  see `docs/agents/operations/handoff.md` for owner-reported acceptance gaps.
  The prior integrated revision already included Projects through V17005,
  Workforce V18001 and Assets V19001, as well as Demo Data V25001. Workforce
  migrations V18002–V18005 and Accounting V05003 arrived after that higher
  version. The latest clean verification confirms fresh discovery, not upgrade
  behavior from a database whose history already includes V25001.
- Manufacturing, Quality and Service now have standalone source in this
  revision but remain absent from root POM, app POM/JPMS, composition and
  canonical navigation. Manufacturing V14001–V14003 and Service V16001–V16003
  are below V25001, so registration awaits an owner-approved, verified
  migration-upgrade path. Manufacturing's cross-module APIs and Service's
  installed-asset/ticket contracts remain PROPOSED; see the Manufacturing
  handoff and `service-asset-contract.md` / `service-ticket-contract.md`.
- Finance modules (Accounting, Receivables, Payables, Treasury, Risk) and
  Logistics modules (Inventory, Procurement, Fulfillment) remain owner-owned and
  PARTIAL. Their current handoffs document incomplete cross-module accounting,
  coverage or acceptance work; Core made no changes to their source.
- QA records Treasury `QA-0001` as VERIFIED. `docs/financial-postings.md` was
  corrected: `JdbcAccountingService.postDraft` calls the Platform posting-period
  guard; coordinated cross-module posting remains pending Workflow.
- Platform prompt 01 remains PARTIAL. Remaining staff/stock/fiscal-period
  orchestration belongs at public module/Workflow boundaries; background
  scheduling, extra job types, attachment deletion/versioning and unrestricted
  outbound-network testing are not claimed. Storefront checkout and subscription
  billing still await Workflow/Receivables; no alternate posting path was added.
- Pinned Java 25 `./mvnw -B clean verify` on exact revision `f238226`:
  384 Surefire and 13 Failsafe tests passed, with zero failures, errors or
  skips. The named-module distribution applied 63 migrations through V25001
  on a fresh database; the inactive-account reversal regression passes.
  This does not verify upgrades from an integrated DB with V25001 already
  applied before Accounting V05003 and Workforce V18002–V18005 arrived. The
  standalone Manufacturing, Quality and Service projects were not part of the
  root reactor.
- `.github/copilot-instructions.md` now points to the applicable role
  specification for the shared parallel-development contract; the previously
  referenced standalone `specs/agents/00-shared-contract.md` does not exist.
  Integration has published an unaccepted shipment-posting Workflow proposal;
  Workflow and Reporting remain unregistered. Demo Data is registered with
  V25001 and its opt-in SMALL profile; broader scenarios remain partial.
- Current Foundation signatures remain `EntityId(long)`, `Money(BigDecimal,
  Currency)`, `Quantity(BigDecimal, String)`, `PageRequest(int, int)`,
  `Page<T>(List<T>, PageRequest, boolean)` and
  `AuditTrail.recordAuditEvent(Actor, String)`. Existing Core-owned CRM,
  Catalog, Pricing, Quotations, Sales, Subscription and Storefront signatures
  remain recorded in `docs/module-dependencies.md`; no new Core API change was
  introduced in this integration checkpoint.
- Service proposes `InstalledAssetService.registerFromDeliveredShipment`,
  `installedAsset`, `searchInstalledAssets`, `evaluateWarranty` and
  `ServiceTicketService.openTicket`, `ticket`, `searchTickets`, `transition`,
  `addWorkNote`, `slaStatus`. These are documented proposals only, not accepted
  integrated contracts.

## Workflow registration decision

Spec 00 describes the module map as the direct allowed dependency graph. A
phased Workflow module may therefore declare a subset of those allowed edges
when its current implementation uses only that subset; it need not declare
unused edges from the eventual orchestrator. The proposed Foundation,
Platform, Fulfillment and Accounting edges are allowed. The proposal is still
not accepted: Finance and Logistics must review its public contract and route
boundary, Integration must supply the module source, and the migration-upgrade
path must be agreed and verified before Core registers it. Workflow migrations
are reserved at V23001–V23999; none currently exists.

The proposed Reporting phase-one edges—Foundation, Platform and Accounting—
are also a permitted subset of spec 00's graph, and its read-only query needs
no migration. Core review does not accept the report contract on Finance's
behalf: Finance must confirm statement labels and totals, and the implementation
must prove the proposed read snapshot against the actual transaction manager.
Reporting remains unregistered until those reviews and its implementation
acceptance are complete.

The public foundation signatures remain: `EntityId(long)`, `Money(BigDecimal,
Currency)`, `Quantity(BigDecimal, String)`, `PageRequest(int, int)`,
`Page<T>(List<T>, PageRequest, boolean)` and `AuditTrail.recordAuditEvent(Actor,
String)`. Core module registration protocol and migration ownership are in
`docs/module-dependencies.md`. Incoming agents should use the current
`feature/core` revision after the owner makes this checkpoint available.

## Foundation contracts checkpoint

The original additive foundation and architecture checkpoint is
`42f57ca41dc0a900d06224ca890d525f8d74498c` on `master`, based on
`16edff5a74faaed8de5af7254879f4acc808d6e3`. The revision is committed locally;
it has not been pushed or merged into the other worktree branches. Please make
this revision available to incoming agents before they consume the new
foundation contracts. The unrelated untracked `scripts/sync-worktrees.sh` was
left untouched at that checkpoint.

## Contracts available at this SHA

Foundation public API in `org.kitchensink.erp.foundation.api`:

- `EntityId(long value)` requires a positive persisted key.
- `Money(BigDecimal amount, Currency currency)` is exact; `add`, `subtract`
  and `multiply(BigDecimal)` do not round; `rounded(int, RoundingMode)` makes
  the rounding decision explicit. Mixed-currency addition/subtraction fails.
- `Quantity(BigDecimal amount, String unitCode)` preserves exact signed
  quantities, normalizes ASCII unit codes to uppercase and rejects arithmetic
  across different units. Catalog remains the owner of unit definitions and
  conversion factors.
- `PageRequest(int page, int size)` bounds zero-based pages to 0–1000 and sizes
  to 1–100. `Page<T>(List<T> items, PageRequest request, boolean hasNext)`
  defensively copies its items.
- `AuditTrail.recordAuditEvent(Actor actor, String description)` is the shared
  append-only write contract. `org.kitchensink.erp.platform.api.PlatformService`
  extends it; audit calls retain Platform authorization and participate in the
  caller transaction.
- Time convention: business dates are `LocalDate`, event timestamps are UTC
  `Instant`, and time-dependent behavior uses an injected `Clock`.

The existing Platform, CRM, Catalog and Pricing contracts are available.
`PlatformService` extends the additive `AuditTrail` contract, and Catalog now
also has a backward-compatible family/category channel-search overload
documented in the latest checkpoint below. Relevant service signatures and
semantics are listed in `docs/module-dependencies.md`. In particular:

- `PlatformService.legalEntity(Actor, long)`,
  `recordAuditEvent(Actor, String)` and
  `requireOpenFiscalPeriodForPosting(Actor, long, LocalDate)`.
- `CrmService.account(Actor, long, long)`,
  `searchAccounts(Actor, long, String, int, int)` and
  `setCreditStatus(Actor, long, long, CreditStatus)`.
- `CatalogService.sku(Actor, long, long)`,
  `searchChannelSkus(Actor, long, CatalogChannel, String, int, int)`,
  `unit(Actor, long, String)` and
  `convertQuantity(Actor, long, BigDecimal, String, String)`.
- `PricingService.simulate(Actor, long, PricingQuoteRequest)`,
  `contractPrice(Actor, long, long, long, LocalDate)` and
  `taxRule(Actor, long, String, LocalDate)`.
- Existing commercial consumers include `SalesService.createOrderFromQuote`,
  `reserveLine` and `fulfillReservation`; `InventoryService.reserve` and
  `fulfillReservation` remain the stock-owner operations.

The new typed values are published for future use; existing consumers must not
silently change from primitive IDs or module-specific paging DTOs. Any such
signature migration needs an explicit compatibility review and consumer tests.
There is no new migration or database ownership in foundation.

## Dependency and migration handoff

The exact currently registered direct first-party graph, ownership notes and
registration procedure are in `docs/module-dependencies.md`. Root
registration consists of root `pom.xml`, app `pom.xml`, app `module-info.java`,
app configuration/composition and the named-module startup boundary check.
Feature owners own their module POM, descriptor, API, source, migration,
controllers, views and feature tests.

Current migration heads and reserved ranges are documented in
`docs/module-dependencies.md`: Platform V01025, CRM V02002, Catalog V03001,
Pricing V04001, Accounting V05001, Inventory V06001, Procurement V07001,
Quotations V08001, Sales V09001 and Fulfillment V10001. Continue within each
prompt's Vxx001–Vxx999 block, use its namespaced resource path, and never edit
an applied migration.

The root reactor currently includes Fulfillment. Its source, migration and
packaged acceptance scenario are present and pass, despite the old status
table's “Not started” entry; the global status now records PARTIAL because its
owner must reconcile scope/completion. Do not create a competing Fulfillment
module or edit its files during handoff.

## Ownership and pending work

- Platform prompt 01 remains partial; see the global implementation status and
  `docs/agents/core/status.md`.
- CRM, Catalog, Pricing, Quotations and Sales are present and tested in the
  current revision. Do not regenerate those modules.
- Financial/stock cross-module effects remain owned by Workflow prompt 23;
  no second posting path was introduced.
- Incoming Finance, Logistics, Manufacturing, Operations, UI, QA and
  Integration agents retain their assigned module and presentation ownership.
  The current Core checkpoint changes no files in those modules.
- At this checkpoint, the clean Java 25 reactor plus Javadocs passed with
  140 Surefire and 11 Failsafe tests, zero failures/errors/skips.

Review order: make the checkpoint commit available first; review the foundation
contracts and dependency map; then proceed with Platform prompt 01. No branch
merge, push or edits in another worktree were performed.

## Subscriptions prompt 20 checkpoint

The Subscriptions slice is implemented and verified in the current `feature/core`
worktree; its contracts and verification are recorded below. This does not
complete the wider Core assignment: Platform prompt 01 remains partial and
Storefront prompt 21 remains partial.

### Public contract

`org.kitchensink.erp.subscriptions.api.SubscriptionService` is exported by
`org.kitchensink.erp.subscriptions`. Its commands are:

- `createPlan(Actor, long, String, String, BigDecimal, String, BigDecimal,
  BigDecimal, BigDecimal)` — creates an immutable entity-scoped plan; exact
  retries return the existing ID and changed terms under the same code fail.
  Concurrent exact retries also return the persisted ID; conflicting concurrent
  terms fail rather than leaking a uniqueness exception or creating duplicate
  rows.
- `createContract(Actor, long, String, long, long, LocalDate)` — snapshots the
  CRM account and selected plan at the service start date.
- `changePlan(Actor, long, long, long, LocalDate, String)` and
  `cancelContract(Actor, long, long, LocalDate, String)` — enforce
  non-retroactive effective dates and preserve immutable rate/lifecycle history.
- `recordUsage(Actor, long, long, LocalDate, String, BigDecimal, LocalDate)` —
  records exact period usage under a stable retry key.
- `previewRenewals(Actor, long, LocalDate)` — creates chronological,
  idempotent catch-up previews through an inclusive date no later than today.

Queries are `searchPlans`, `contract`, `searchContracts`,
`searchBillingPreviews`, `usage`, `rateHistory` and `history`; searches return
subscription paging DTOs and reads remain entity-scoped. The module currently
declares direct first-party dependencies only on Foundation, Platform and CRM.
It does not write CRM tables or create Receivables invoices, Accounting
journals, payments or external notices. Renewal records and local notices are
transactional, explicitly non-posting previews.

### Registration, migration and verification

Core registration adds `erp-subscriptions` to the root reactor and app POM,
the app module descriptor and explicit composition; Flyway discovers migration
`V20001` under
`META-INF/kitchensink/subscriptions/db/migration/`; the startup boundary check,
local navigation and dependency map include the module. The build uses the
actual named-module distribution.

The latest Java 25 `./mvnw -B clean verify` passed with 366 Surefire and 13
Failsafe acceptance tests, zero failures/errors/skips. The fresh packaged
database applied 61 registered migrations through V25001, including Workforce
V18002–V18004; upgrade behavior for those late lower-version migrations remains
unverified. `JdbcSubscriptionService` coverage is 399/401 lines (99.5%) and
157/176 branches (89.2%); the packaged test enforces the combined 90%/85%
service floor. `SubscriptionConcurrencyTest` covers exact and conflicting
concurrent create requests against real H2 transactions. The packaged scenario
verifies exact retries, overage pricing, catch-up and leap-year dates, plan
changes, cancellation and
proration, scheduled cancellation, Viewer denial and persistence after
restarting the named-module JVM.

Receivables and Workflow integration remains pending their owners; do not add a
second invoice or posting path. The acceptance scenario does not claim
concurrent duplicate-request coverage or multi-currency conversion. Do not
stage the existing `.idea` changes or the unrelated pre-staged
`scripts/sync-worktrees.sh` with this checkpoint.

## Latest Core commercial checkpoint — Storefront search facets

Commit `a89e282bf5500867a7d3fc89b1c226a82d00387f` is the latest verified
Catalog/Storefront slice on `master`. It is committed locally and has not been
pushed. The Java 25 command
`JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B clean verify` passed:
301 Surefire tests and 13 Failsafe acceptance tests, with no failures, errors
or skips. The focused Catalog/Storefront test run also passed (13 Catalog and
5 Storefront module tests).

Additive public signatures:

- `CatalogService.searchChannelSkus(Actor, long, CatalogChannel, String, String,
  String, int, int)` accepts text, family code, category code, page and size.
  The pre-existing overload remains available and delegates with blank facets.
- `StorefrontService.searchProducts(Actor, long, String, String, String, int,
  int)` accepts text, family code, category code, page and size. Its previous
  overload also remains available.

Optional facet codes are normalized case-insensitively and validated. Blank
facets are ignored; malformed codes fail explicitly; unknown valid codes return
no matches. Catalog applies both filters before pagination. Storefront exposes
the facets as query parameters and selector controls and preserves them in
pagination links. No migration or root registration change was needed.
Checkout remains a pending-Workflow simulation: this slice adds no Sales order,
payment posting or stock reservation.

The reported `V05002` Flyway validation failure was resolved for the default
demo database after the user reset it. The application responds with HTTP 200
at `http://127.0.0.1:8080/`, confirming startup with the fresh migration
history. A second launch attempt failed only because the already-running
instance holds the H2 file lock. No migration was repaired, ignored or run out
of order.
