# Module dependencies

AI-generated educational example. Not production software.

The implemented direct first-party graph includes `app -> inventory`, `app -> accounting`,
`app -> pricing`, `app -> catalog`, `app -> crm`, `app -> platform`, `app ->
foundation`, `accounting -> platform`, `accounting -> foundation`, `pricing ->
catalog`, `pricing -> crm`, `pricing -> platform`, `pricing -> foundation`,
`catalog -> platform`, `catalog -> foundation`, `crm -> platform`, `crm ->
foundation`, `inventory -> catalog`, `inventory -> platform`,
`inventory -> foundation`, and `platform -> foundation`. Inventory uses the
public Catalog SKU/unit and Platform entity/audit/location contracts and has no
Accounting dependency. Accounting uses the public Platform
entity, audit and fiscal-period contracts and has no direct business-module
dependencies. Pricing uses the public CRM account
and Catalog SKU APIs and Platform's entity-access and audit APIs; it does not
access their tables. Catalog and CRM use Platform APIs; Platform does not
depend on business modules. Acceptance tests depend on the app and public
contracts and exercise the packaged process. Other dependencies are
third-party framework modules. Startup checks first-party dependency
boundaries; the full planned graph is in `specs/00-architecture.md`.
