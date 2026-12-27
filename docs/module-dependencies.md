<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Module dependencies

AI-generated educational example. Not production software.

## Registered runtime graph

The root Maven reactor currently registers foundation, platform, CRM, Catalog,
Manufacturing, Quality, Pricing, Projects, Accounting, Reporting, Workforce, Assets, Inventory,
Procurement, Quotations, Sales, Fulfillment, Workflow, Service, Subscriptions,
Storefront, Receivables, Payables, Treasury, Risk, Demo Data, app and acceptance-tests.
Its direct first-party JPMS edges are:

| Module | Direct first-party dependencies |
| --- | --- |
| foundation | none |
| platform | foundation |
| crm | foundation, platform |
| catalog | foundation, platform |
| manufacturing | foundation, platform, catalog |
| quality | foundation, platform, inventory, procurement, catalog |
| pricing | foundation, platform, crm, catalog |
| projects | foundation, platform, crm, catalog, pricing |
| accounting | foundation, platform |
| reporting | foundation, platform, accounting, inventory, risk, projects, workforce, service, quotations, sales, receivables, fulfillment, procurement, payables, manufacturing, quality, subscriptions, workflow |
| workforce | foundation, platform, accounting |
| assets | foundation, platform, catalog, accounting |
| inventory | foundation, platform, catalog |
| procurement | foundation, platform, crm, catalog, pricing, inventory |
| quotations | foundation, platform, crm, catalog, pricing, inventory |
| sales | foundation, platform, crm, catalog, pricing, inventory, quotations |
| fulfillment | foundation, platform, catalog, inventory, sales |
| workflow | foundation, platform, fulfillment, accounting, pricing, receivables, service, workforce, subscriptions, payables, treasury, projects, manufacturing, inventory, assets, sales, storefront, catalog, procurement, quality |
| service | foundation, platform, crm, catalog, inventory, sales, fulfillment |
| subscriptions | foundation, platform, crm |
| storefront | foundation, platform, crm, catalog, pricing, inventory |
| receivables | foundation, platform, crm, catalog, pricing, accounting, sales, fulfillment |
| payables | foundation, platform, crm, pricing, accounting, procurement |
| treasury | foundation, platform, accounting, receivables, payables |
| risk | foundation, platform, crm, accounting, inventory, procurement, sales, receivables, payables, treasury, pricing |
| demo-data | foundation, platform, accounting, crm, catalog, pricing, inventory, procurement, quotations, sales, fulfillment, receivables, payables, treasury, projects, workforce, storefront, risk, workflow, assets, subscriptions, service, quality, manufacturing |
| app | foundation, platform, crm, catalog, manufacturing, quality, pricing, projects, accounting, reporting, workforce, assets, inventory, procurement, quotations, sales, fulfillment, workflow, service, subscriptions, storefront, receivables, payables, treasury, risk, demo-data |
| acceptance-tests | app, accounting, assets, catalog, crm, foundation, fulfillment, inventory, manufacturing, payables, platform, pricing, procurement, projects, quality, receivables, reporting, sales, service, storefront, subscriptions, treasury, workflow, workforce |

Maven tests run `ModuleRegistrationConsistencyTest` in `erp-app` to verify every
registered JPMS edge against this table, check app Maven/JPMS/configuration
wiring, and fail on cycles in either declared dependency graph. App Failsafe
runs `ModuleResourceCollisionIT` after packaging to check first-party JARs in
`target/distribution/lib` for duplicate namespaced `META-INF/kitchensink`
resources; the shared root `META-INF/kitchensink/LICENSE` is intentionally
excluded.

These are direct dependencies declared in module descriptors, not transitive
permission to access another module's internal packages or tables. The current
feature modules use public APIs and keep their own persistence. Procurement's
Inventory dependency remains unused by Procurement receipt persistence.
Workflow now coordinates purchase-receipt posting through public Procurement,
Catalog, Inventory and Accounting APIs; recording a Procurement receipt by
itself still does not create a stock movement. The app registers
`PurchaseReceiptPostingWorkflowService`; the Workflow-to-Procurement edge is
one-way, and Procurement does not read Workflow. Workflow's current slices also
coordinate shipment stock-cost posting, Service billing, Subscription billing,
approved Workforce payroll and reimbursement posting, fixed-asset capitalization of verified
Payables expense lines, and the Storefront checkout source to Sales
order/reservation handoff (none of those modules depends on Workflow).
Quality consumes Workflow's public recall evidence provider for persisted recall
reports. Workflow combines its actual production genealogy with Inventory movement
snapshots and Fulfillment delivered-proof/customer snapshots through their public
contracts; the Workflow-to-Quality dependency is one-way, and the composed
evidence preserves each source's independent cutoff rather than claiming a global
cross-module snapshot.
Quotations' Inventory
dependency is likewise reserved for future orchestration; quote acceptance
does not reserve stock. Inventory owns physical quantities and cost layers.
Sales records order and reservation references through Inventory's public
contract; Fulfillment coordinates picking, shipment and return receiving
through Sales and Inventory. Accounting owns journals and has no direct
business-module dependencies. Receivables and Payables own their respective
subledgers and single-module posting flows; Treasury coordinates public APIs
from Accounting, Receivables and Payables; Risk consumes public read APIs only.
Finance module implementation and ownership evidence is recorded in
`docs/agents/finance/handoff.md`. Demo Data is registered as an opt-in,
fictional seed module; it writes through public module commands, including
Accounting's opening-balance operation, in each ordered part transaction and
owns only its seed manifest. Retail's B2C history reads published products and
uses non-posting Storefront price previews, then creates independent Sales orders
through Sales and completes their fulfillment and Receivables history; it does
not consume or promote Storefront checkout simulations. Workflow coordinates
shipment confirmation and stock-cost posting with Fulfillment and Accounting,
purchase-receipt posting through Procurement, Catalog, Inventory and Accounting,
Service billing through Service, Pricing and Receivables, and approved payroll
and reimbursement posting through Workforce and Accounting. Demo Data consumes
Workflow's public purchase-receipt posting contract for purchase-history receipts;
Inventory and Accounting retain ownership of the resulting movement and journals.
Supplier settlement consumes Payables' invoice and proposal contracts, Workflow's
executable payment batch, Treasury's statement matching, and Accounting's mapped
balances; each module retains ownership of its records.
Demo Data consumes Quality's public receipt-inspection and nonconformance operations;
Quality applies quarantine through Inventory's public hold contract, and Inventory
retains ownership of stock quantities and FIFO value.
The ordered Manufacturing recipe-supply part consumes Manufacturing's public BOM,
routing, work-center and rate APIs. It purchases traceable component lots through
Procurement and posts the receipt through Workflow; Inventory remains the stock
owner, and supplier settlement matches the part's isolated PO reference.
Reporting is registered as a read-only consumer of public Foundation, Platform,
Accounting, Inventory, Risk, Projects, Workforce, Service, Quotations, Sales, Receivables,
Fulfillment, Procurement, Payables, Manufacturing, Quality, Subscriptions and
Workflow APIs. Its quality-defects report reads Quality's aggregate-only
entity-authorized source snapshot and does not join source cases to inspection
plans or read owner tables. Its cash-conversion report reads Accounting's current mapped trial
balances and P&L, Receivables' dated gross credit-sales aggregate, and all
bounded Payables gross invoice/credit groups in one read-only repeatable-read
snapshot; it does not write owner records or query owner tables. Its
recurring-revenue report combines Subscriptions' effective-date
contract snapshot with Workflow's recorded billing outcomes and Receivables'
posted adjustment documents; it reports MRR/ARR separately from document-date
net billings. Its Sales report combines
Sales-owned submitted-order, order-line and immutable-origin snapshots with
Receivables' posted Sales documents and linked Accounting reversal evidence, and
Fulfillment's physical received-return cohort; Reporting does not query owner tables.
Workforce owns its utilization source aggregate
and bounded employee pages; Reporting derives and renders administrator-facing
summaries and detail without querying Workforce tables. Quote conversion reads
the complete accepted cohort in bounded owner pages, combines it with Sales-owned
batch summaries in an independent REPEATABLE_READ
snapshot, and preserves each quote's original currency without aggregating amounts.
Procurement owns the current open PO pipeline and receipt-date source-value summary;
Payables owns the bounded posted PO invoice/credit aggregate. Reporting composes
these reads in one read-only repeatable-read snapshot and keeps historical document
spend, current commitments, and receipt evidence separate, without querying owner
tables or claiming GL reconciliation. Projects owns its project/task and
cost-snapshot records. Workforce owns workforce operations and immutable
payroll and reimbursement snapshots; payroll calculations are illustrative,
and Workflow posts only approved snapshots to Accounting. Assets owns its asset
register and non-posting accounting previews, and records append-only evidence
for already-posted capitalization journals through Accounting's public API.
Only capitalization and its exact Accounting reversal are recordable; Assets
does not create journals or depend on Workflow. Subscriptions owns immutable
entity-scoped service plans, CRM-linked contracts, effective-dated rate
snapshots, usage, lifecycle history and non-posting renewal previews. Its
`contractsAsOf` snapshot returns active contracts and their effective rates in
deterministic order. Previews do not create receivables or journals; Workflow
owns the recorded invoice/no-charge outcome, while Receivables owns invoices
and posted credit/debit notes.
* `SubscriptionBillingWorkflowService.searchSubscriptionBillingResults` reads
  bounded invoice-date and result-recorded-time slices of immutable
  `INVOICED`/`NO_CHARGE` outcomes, including the preview service-period dates and
  posted invoice snapshot. Reporting uses this read only; it does not execute
  billing commands or jobs.
* `ReceivablesService.searchPostedSubscriptionInvoiceAdjustments` reads bounded
  Subscription-linked credit/debit documents by their own inclusive document
  dates and exposes the original Accounting journal posting instant for cutoff
  filtering. Receivables remains the document and posting-evidence owner.
Storefront reads Catalog, CRM and Inventory through their public APIs and uses
Pricing for authoritative quote calculations. It currently has no Sales edge:
approved simulations remain pending and create neither Sales orders nor
Inventory reservations until Workflow owns checkout orchestration.
Service records installed-asset lineage, tickets, maintenance plans, RMAs and
ticket-linked parts through Service-owned tables and public module APIs; it
delegates physical stock issues to Inventory and does not write Inventory
tables directly. Service also exposes completed billable work and owns the
immutable invoice/no-charge link created by Workflow; it does not depend on
Receivables or create invoices itself.
Third-party JPMS edges are omitted from this first-party graph.

## Registered Quality module

Quality is registered in the root reactor and canonical application.
`QualityConfiguration` is explicitly imported by the app; Quality's `V15001`–
`V15004` migrations are discovered through its unique Flyway resource path.
Receipt inspection reads posted receipts through `InventoryService.receipt`;
Procurement remains the public supplier identity owner. Quality writes only its
own plan/results.

## Registered Reporting module

Reporting is registered in the root reactor and canonical application. Its
Spring Boot auto-configuration metadata exposes the actual `ReportingService`
from the named module; the financial dashboard, inventory aging, on-hand turns, overdue balance,
project margin, workforce utilization, manufacturing yield, procurement spend,
recurring revenue, cash-conversion, and sales order-intake reports compose
Platform and owner-module public queries without owning migrations or querying
owner-module tables. Manufacturing owns
the immutable-output yield source snapshot; Reporting derives quantity-only
first-pass rates without inferring Quality acceptance, Inventory receipts, or
production costs.

The Sales order-intake report consumes Sales' token-bound submitted-order cohort
and adjustment-event reads, preserving first-submission line net and separately
dated adjustment deltas without reading Sales tables or combining currencies.

Procurement spend consumes posted PO invoice/credit aggregates from Payables and
current pipeline/receipt evidence from Procurement in one read-only repeatable-read
snapshot.

Cash conversion uses the current mapped ledger balance basis and entity
functional currency, not historical mapping or FX data. It derives COGS from
Accounting P&L activity and uses gross dated posted Receivables/Payables
documents; it does not include payments, receipt accruals, WIP, or physical-stock
reconciliation.

On-hand turns uses Inventory's complete daily FIFO valuation series and
Accounting's historical COGS role/source period read, in one read-only
repeatable-read snapshot. It averages end-of-day physical on-hand value across
every inclusive day, divides net posted COGS by that average, excludes in-transit
value, and reports unavailable evidence or undefined/negative ratios explicitly;
this is distinct from DIO's current mapped ledger-balance basis.

## Registered Workflow module

Core registers the standalone Workflow module and application composition for
the implemented shipment-posting, purchase-receipt, Service-billing,
Subscription-billing, Workforce-posting, fixed-asset, checkout and production-run
slices. Its
configuration is discovered from `AutoConfiguration.imports`; the public API
is exported by the named module, and the app includes the Workflow JPMS
dependency and namespaced Flyway location. Shipment posting consumes
Fulfillment effects and Accounting journals; purchase-receipt posting reads
Procurement's immutable valuation snapshot and Catalog conversion, then
coordinates Inventory and Accounting through their public APIs. Service billing
uses Service, Pricing and Receivables; Workforce posting uses Accounting and
records durable markers through Workforce's API. The production-run workflow
issues work-order components through Inventory's public `issue` API and records
the verified run through Manufacturing's `WorkOrderProductionService`; Workflow
also supplies Manufacturing's `ProductionIssueEvidence` port over
`InventoryService.movement`, so Manufacturing gains no Inventory edge
(`docs/agents/manufacturing/quality-recall-contract.md`, issue #720). Workflow
owns durable cross-module links in its own migrations, including
`V23011__purchase_receipt_posting_links.sql`; owner-specific source and effect
records remain owned by their modules. The shipment contract is recorded in
`docs/agents/integration/workflow-shipment-posting-contract.md`.

## Shared public contracts

Foundation publishes additive contracts for positive `EntityId`, exact
currency-tagged `Money`, exact unit-tagged `Quantity`, bounded `PageRequest`
and immutable `Page<T>`, plus the append-only `AuditTrail` interface.
`PlatformService` implements `AuditTrail`. Existing module API signatures are
unchanged and may continue to use their established primitive IDs and page
DTOs until a compatibility change is separately reviewed. Business dates use
`LocalDate`, event times use UTC `Instant`, and time-dependent services use an
injected `Clock`.

The shared APIs available in this checkout include:

* `PlatformService`: `LegalEntity legalEntity(Actor, long)`,
  `void recordAuditEvent(Actor, String)` and
  `FiscalPeriod requireOpenFiscalPeriodForPosting(Actor, long, LocalDate)`,
  `List<FiscalYear> fiscalYears(Actor, long)`,
  `Optional<FiscalYear> fiscalYearOn(Actor, long, LocalDate)` and
  `void createFiscalYear(Actor, long, String, LocalDate, LocalDate)`. Fiscal
  years are explicit entity-owned ranges, independent of posting periods, with
  no calendar-year fallback. The fiscal guard locks the matching inclusive
  open period in the caller's transaction.
* `AccountingService.postBalancedBatch(Actor, long, PostingBatchRequest)` returns
  a `PostingBatch` for one entity and journal date. It accepts 1–100 balanced
  journals, uses a stable entity/source-type/source-reference key for the full
  request, and rolls back the batch and all journal/audit writes if any child
  fails. `postingBatch` and `searchPostingBatches` expose persisted results.
  Implemented with V05003, this additive consumer contract remains PROPOSED
  pending review; it adds no module dependency.
* `CrmService`: `CrmAccount account(Actor, long, long)`,
  `CrmAccountPage searchAccounts(Actor, long, String, int, int)` and
  `void setCreditStatus(Actor, long, long, CreditStatus)`. CRM data is
  entity-scoped; account references remain resolvable after merge.
* `CatalogService`: `CatalogSku sku(Actor, long, long)`,
  `CatalogPage<CatalogSku> searchChannelSkus(Actor, long, CatalogChannel,
  String, int, int)` and the additive facet overload
  `searchChannelSkus(Actor, long, CatalogChannel, String, String, String,
  int, int)`, `CatalogUnit unit(Actor, long, String)` and
  `BigDecimal convertQuantity(Actor, long, BigDecimal, String, String)`.
  Conversion uses Catalog's entity-owned units and rounds once to six places
  HALF_UP.
* `PricingService`: `PricingQuoteResult simulate(Actor, long,
  PricingQuoteRequest)`, `BigDecimal contractPrice(Actor, long, long, long,
  LocalDate)` and `PricingTaxRule taxRule(Actor, long, String, LocalDate)`.
  Simulation is transient and does not reserve stock or post financial effects.
* `InventoryService`: `long reserve(Actor, long, String, long, BigDecimal,
  String, LocalDate, String, String)` and
  `long fulfillReservation(Actor, long, long)`. Inventory remains the sole
  owner of reservation quantities and stock issues.
* `ProcurementService.supplierBlocked(Actor, long, long)` validates an
  entity-owned supplier through Procurement and reports its current block
  state. Quality uses it to validate a new supplier complaint; a blocked
  supplier can still have complaint history, and Quality performs no
  Procurement writes.
* `PurchaseReceiptPostingWorkflowService.postReceipt(Actor, long, long, long)`
  uses the immutable recorded receipt valuation snapshot,
  rejects nonfunctional-currency and unavailable values, then coordinates one
  Inventory receipt/movement and per-line Accounting accruals with durable
  Workflow-owned links; Procurement does not depend on Workflow.
* `SalesService`: `long createOrderFromQuote(Actor, long, String, long,
  LocalDate, List<SalesQuoteLineRequest>)`,
  `long reserveLine(Actor, long, long, int, String, BigDecimal, LocalDate,
  String, String)` and `long fulfillReservation(Actor, long, long, String)`.
  Sales preserves accepted quote snapshots, idempotent reservation/fulfillment
  keys and shipped-quantity reconciliation; billing candidates do not create
  invoices.
* `SubscriptionService`: `createPlan(Actor, long, String, String, BigDecimal,
  String, BigDecimal, BigDecimal, BigDecimal)`,
  `createContract(Actor, long, String, long, long, LocalDate)`,
  `changePlan(Actor, long, long, long, LocalDate, String)`,
  `cancelContract(Actor, long, long, LocalDate, String)`,
  `recordUsage(Actor, long, long, LocalDate, String, BigDecimal, LocalDate)`
  and catch-up `previewRenewals(Actor, long, LocalDate)`. Queries include
  `searchPlans`, `contract`, `searchContracts`, `searchBillingPreviews`,
  `contractsAsOf`, `usage`, `rateHistory` and `history`; `contractsAsOf` returns
  active contracts and their latest effective rates in deterministic order.
  Rates and amounts use explicit currencies, usage quantities are exact, and
  previews are `PREVIEW` only: they never post invoices or journals. Workflow
  records billing outcomes and Receivables owns invoices and posted notes.
* `SubscriptionBillingWorkflowService.searchSubscriptionBillingResults` reads
  bounded invoice-date and result-recorded-time slices of immutable
  `INVOICED`/`NO_CHARGE` outcomes, including the preview service-period dates and
  posted invoice snapshot. Reporting uses this read only; it does not execute
  billing commands or jobs.
* `ReceivablesService.searchPostedSubscriptionInvoiceAdjustments` reads bounded
  Subscription-linked credit/debit documents by their own inclusive document
  dates and exposes the original Accounting journal posting instant for cutoff
  filtering. Receivables remains the document and posting-evidence owner.
* `StorefrontService`: `searchProducts(Actor, long, String, int, int)` and
  the additive family/category facet overload
  `searchProducts(Actor, long, String, String, String, int, int)`,
  `product(Actor, long, long)`, `cart(Actor, long)`,
  `setCartQuantity(Actor, long, long, BigDecimal)`,
  `removeCartLine(Actor, long, long)`, `wishlist(Actor, long)`,
  `addToWishlist(Actor, long, long)`, `removeFromWishlist(Actor, long, long)`,
  `previewCart(Actor, long, Long, long, String, String, String, LocalDate)` returning
  `PricingQuoteResult`,
  `simulateCheckout(Actor, long, String, Long, long, String, String, String,
  LocalDate, StorefrontPaymentOutcome)` returning `StorefrontCheckout`,
  `searchCheckouts(Actor, long, int, int)` and
  `rebuildCartFromCheckout(Actor, long, long)`. Storefront owns its
  persona/entity cart, wish-list and immutable checkout snapshots. A declined
  simulation creates no order; an approved one is `APPROVED_PENDING_WORKFLOW`
  and does not post payment or reserve inventory.
* `DemoDataService`: `DemoRun seed(Actor, DemoProfile, LocalDate)` and
  `Optional<DemoRun> current(Actor)`. It is administrator-only and global to the
  local installation; the explicit SMALL/MEDIUM profile and fixed reference
  date identify a versioned repeatable recipe. Exact retries return the
  immutable manifest; a changed profile/date is rejected. Seeding is opt-in,
  uses public module commands in per-part transactions, and writes only Demo Data's
  V25001 control/manifest/scenario, V25002 progress table, V25003 Sales/Receivables
  counts, V25004 Payables, V25005 fixed assets, V25006 subscriptions, V25007 returns,
  V25008 Service ticket counts, and V25009 Manufacturing production-order counts.

These signatures are the public API declarations in the current revision; the
named module descriptors primarily export each module's `api` package. Service
also qualified-exports `org.kitchensink.erp.service.loader` only to
`org.kitchensink.erp.demodata` for explicitly dated seed operations such as
`ServiceTicketLoaderService.openTicketAsOf` and `transitionAsOf`; these are not
ordinary-user or web operations. Contract changes must be additive or
accompanied by reviewed consumer updates and tests. Consumers must not import
`internal` or `web` packages.

## Registration and migration protocol

A feature owner supplies its module POM, named descriptor, exported public
contracts, implementation, namespaced migration resources, tests and a
checkpoint note. Core registers a module by adding it to root `pom.xml`, its
dependency to `erp-app/pom.xml` and `erp-app/src/main/java/module-info.java`,
and its explicit composition/configuration in the app. Core updates this graph
and the startup boundary check in the same registration checkpoint. A
registered module is not thereby considered complete.

Each prompt owns `Vxx001`–`Vxx999` under a unique
`META-INF/kitchensink/<module>/db/migration/` path. Current migration heads
are Platform V01026, CRM V02002, Catalog V03001, Pricing V04001, Accounting
V05003, Inventory V06001, Procurement V07001–V07004, Quotations V08001, Sales
V09001, Fulfillment V10001, Receivables V11001, Payables V12001,
Treasury V13001–V13002, Manufacturing V14001–V14004, Service V16001–V16011,
Projects V17001–V17005, Workforce V18001–V18005, Assets V19001–V19002,
Subscriptions V20001, Risk V22001, Workflow V23001–V23011, and Demo Data
V25001–V25009. Applied migrations are immutable; add a new version for
corrections. Storefront owns V21001–V21999 and currently ends at V21002. The
canonical application uses
`spring.flyway.out-of-order=true` with migration validation and checksum
validation enabled. This permits a newly registered migration in a lower
reserved range to apply after higher-version migrations already present in an
upgraded database; a fresh database still applies all discovered migrations in
version order, while the late migration is recorded as `OUT_OF_ORDER` on the
upgrade path.

Out-of-order execution does not relax migration ownership or immutability.
Within its reserved range, each module's migrations remain append-only and
strictly increasing, and a new version must be greater than every migration
already published for that module on `master`. A migration may reference only
objects owned by its module or by lower-range modules in its declared
dependencies; it must not rely on tables owned by a later-range module. Seed
and data migrations, including Demo Data V25001–V25009, must work whether a late
lower-range migration runs before them on a fresh install or after them on an
upgrade.

Before registering a late-arriving module, verify both a fresh install and an
upgrade from the previous integrated revision. Their schemas must have the same
tables, columns, types, nullability, defaults, constraints and indexes,
ignoring Flyway `installed_rank`, timestamps and `OUT_OF_ORDER` state. Keep
validation enabled so edits to applied migrations fail checksum validation;
never rename, renumber or edit an applied migration. Do not use
`ignore-migration-patterns`, `repair`, `baseline`, `clean` or production target
overrides to bypass migration history. The Manufacturing registration in this
Core slice uses this policy for V14001–V14004, and Service uses it for
V16001–V16011; neither registration changes its applied migrations.

The prior integrated revision already included Projects V17001–V17005,
Workforce V18001 and Assets V19001, as well as Demo Data V25001. Accounting
V05003 and Workforce V18002–V18005 arrived after that higher version. The Java
25 clean verify at `f238226` applied 63 registered migrations on a fresh
packaged database, through V25001; that run did not test a late-migration
upgrade. `ManufacturingFlywayRegistrationTest` compares fresh and licensed
V25001-baseline Manufacturing DDL and validates out-of-order history on restart.
`ServiceFlywayRegistrationTest` compares fresh and licensed V25001-baseline
Service DDL, checks migration checksums and validates out-of-order history on
restart. Manufacturing V14001–V14004 and Service V16001–V16011 are registered
in the root app and explicit Flyway locations. Quality V15001–V15004 remains
unregistered. Quality V15003–V15004 add receipt-line plan/result evidence and
remove an unused cost copy; Service V16005–V16007 add RMA and Inventory issue
links.
Verify both fresh and previous-`V25001` schema equivalence when registering
each module; keep validation enabled and never edit an applied migration or
use `repair`/`baseline` as a workaround.
