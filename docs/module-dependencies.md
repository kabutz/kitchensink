# Module dependencies

AI-generated educational example. Not production software.

The implemented direct first-party graph includes `app -> quotations`,
`app -> procurement`,
`app -> inventory`, `app -> accounting`, `app -> pricing`, `app -> catalog`,
`app -> crm`, `app -> platform`, `app -> foundation`, `procurement ->
foundation`, `procurement -> platform`, `procurement -> crm`, `procurement ->
catalog`, `procurement -> pricing`, `procurement -> inventory`, `accounting ->
platform`, `accounting -> foundation`, `pricing -> catalog`, `pricing -> crm`,
`pricing -> platform`, `pricing -> foundation`, `catalog -> platform`,
`catalog -> foundation`, `crm -> platform`, `crm -> foundation`, `inventory ->
catalog`, `inventory -> platform`, `inventory -> foundation`, and `platform ->
foundation`. Procurement uses public Platform, CRM, Catalog and Pricing
contracts and has no dependency on Accounting or app. Its Inventory edge is
reserved for Workflow prompt 23; receipts/returns currently do not change
stock. Inventory uses the
public Catalog SKU/unit and Platform entity/audit/location contracts and has no
Accounting dependency. Accounting uses the public Platform
entity, audit and fiscal-period contracts and has no direct business-module
dependencies. Pricing uses the public CRM account
and Catalog SKU APIs and Platform's entity-access and audit APIs; it does not
access their tables. Catalog and CRM use Platform APIs; Platform does not
depend on business modules. Acceptance tests depend on the app and public
contracts and exercise the packaged process. Other dependencies are
third-party framework modules. Quotations depends directly on foundation,
platform, CRM, Catalog, Pricing and Inventory, uses their public contracts and
has no dependency on Accounting or app. Its Inventory edge is reserved for
Workflow prompt 23; quote conversion previews currently do not change stock.
Startup checks first-party dependency
boundaries; the full planned graph is in `specs/00-architecture.md`.

Sales depends directly on foundation, Platform, CRM, Catalog, Pricing,
Inventory and Quotations through public APIs. It does not depend on Accounting,
Receivables or app. Inventory remains the owner of stock reservations and
movements; Sales records order linkage and quantity reconciliation. No
first-party reverse dependency was added.
