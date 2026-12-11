# Module dependencies

AI-generated educational example. Not production software.

## Registered runtime graph

The root Maven reactor currently registers foundation, platform, CRM, Catalog,
Pricing, Accounting, Inventory, Procurement, Quotations, Sales, Fulfillment,
app and acceptance-tests. Its direct first-party JPMS edges are:

| Module | Direct first-party dependencies |
| --- | --- |
| foundation | none |
| platform | foundation |
| crm | foundation, platform |
| catalog | foundation, platform |
| pricing | foundation, platform, crm, catalog |
| accounting | foundation, platform |
| inventory | foundation, platform, catalog |
| procurement | foundation, platform, crm, catalog, pricing, inventory |
| quotations | foundation, platform, crm, catalog, pricing, inventory |
| sales | foundation, platform, crm, catalog, pricing, inventory, quotations |
| fulfillment | foundation, platform, catalog, inventory, sales |
| app | foundation, platform, crm, catalog, pricing, accounting, inventory, procurement, quotations, sales, fulfillment |
| acceptance-tests | app, catalog |

These are direct dependencies declared in module descriptors, not transitive
permission to access another module's internal packages or tables. The current
feature modules use public APIs and keep their own persistence. Procurement's
Inventory dependency is reserved for Workflow prompt 23; its receipts and
returns do not currently create stock movements. Quotations' Inventory
dependency is likewise reserved for future orchestration; quote acceptance
does not reserve stock. Inventory owns physical quantities and cost layers.
Sales records order and reservation references through Inventory's public
contract; Fulfillment coordinates picking, shipment and return receiving
through Sales and Inventory. Accounting owns journals and has no direct
business-module dependencies. Workflow, reporting and demo-data are not yet
registered. Third-party JPMS edges are omitted from this first-party graph.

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
  `FiscalPeriod requireOpenFiscalPeriodForPosting(Actor, long, LocalDate)`.
  The fiscal guard locks the matching inclusive open period in the caller's
  transaction.
* `CrmService`: `CrmAccount account(Actor, long, long)`,
  `CrmAccountPage searchAccounts(Actor, long, String, int, int)` and
  `void setCreditStatus(Actor, long, long, CreditStatus)`. CRM data is
  entity-scoped; account references remain resolvable after merge.
* `CatalogService`: `CatalogSku sku(Actor, long, long)`,
  `CatalogPage<CatalogSku> searchChannelSkus(Actor, long, CatalogChannel,
  String, int, int)`, `CatalogUnit unit(Actor, long, String)` and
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
* `SalesService`: `long createOrderFromQuote(Actor, long, String, long,
  LocalDate, List<SalesQuoteLineRequest>)`,
  `long reserveLine(Actor, long, long, int, String, BigDecimal, LocalDate,
  String, String)` and `long fulfillReservation(Actor, long, long, String)`.
  Sales preserves accepted quote snapshots, idempotent reservation/fulfillment
  keys and shipped-quantity reconciliation; billing candidates do not create
  invoices.

These signatures are the public API declarations in the current revision; the
named module descriptors export only each module's `api` package. Contract
changes must be additive or accompanied by reviewed consumer updates and
tests. Consumers must not import `internal` or `web` packages.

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
are Platform V01025, CRM V02002, Catalog V03001, Pricing V04001, Accounting
V05001, Inventory V06001, Procurement V07001, Quotations V08001, Sales
V09001 and Fulfillment V10001. Applied migrations are immutable; add a new
version for corrections. Coordinate deterministic global discovery and fresh
database plus upgrade verification. Do not enable out-of-order discovery,
repair, baseline or migration rewrites to conceal an ordering problem.
