# Agent 01 — Core handoff

AI-generated educational example. Not production software.

## Available checkpoint

The verified additive foundation and architecture checkpoint is
`42f57ca41dc0a900d06224ca890d525f8d74498c` on `master`, based on
`16edff5a74faaed8de5af7254879f4acc808d6e3`. The revision is committed locally;
it has not been pushed or merged into the other worktree branches. Please make
this revision available to incoming agents before they consume the new
foundation contracts. The unrelated untracked `scripts/sync-worktrees.sh` was
left untouched.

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

The existing Platform, CRM, Catalog and Pricing contracts are available and
remain unchanged apart from the additive `AuditTrail` superinterface on
PlatformService. Relevant service signatures and semantics are listed in
`docs/module-dependencies.md`. In particular:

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
