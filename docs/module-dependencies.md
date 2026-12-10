# Module dependencies

AI-generated educational example. Not production software.

The implemented direct first-party graph now includes `app -> crm`, `app ->
platform`, `app -> foundation`, `crm -> platform`, `crm -> foundation`, and
`platform -> foundation`. CRM uses platform's entity-access and append-only
audit API; platform does not depend on CRM. Acceptance tests depend on public
contracts and exercise the packaged process. Other dependencies are third-party
framework modules. Startup checks these first-party dependency boundaries; the
full planned graph is in `specs/00-architecture.md`.
