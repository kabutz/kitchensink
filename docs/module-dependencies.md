# Module dependencies

AI-generated educational example. Not production software.

The implemented direct first-party graph now includes `app -> catalog`, `app
-> crm`, `app -> platform`, `app -> foundation`, `catalog -> platform`,
`catalog -> foundation`, `crm -> platform`, `crm -> foundation`, and
`platform -> foundation`. Catalog and CRM use platform's entity-access and
append-only audit APIs; platform does not depend on either business module.
Catalog has no direct CRM dependency and does not access CRM internals.
Acceptance tests depend on the app and public contracts and exercise the
packaged process. Other dependencies are third-party framework modules.
Startup checks these first-party dependency boundaries; the full planned graph
is in `specs/00-architecture.md`.
