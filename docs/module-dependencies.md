# Module dependencies

AI-generated educational example. Not production software.

The implemented direct first-party graph is `app -> platform`, `app ->
foundation`, and `platform -> foundation`. Acceptance tests depend on their
public modules and exercise the packaged process. Other dependencies are
third-party framework modules. Startup checks that platform reads foundation
and cannot read app; the full planned graph is in `specs/00-architecture.md`.
