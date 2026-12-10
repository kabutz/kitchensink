# Implementation status

AI-generated educational example. Not production software.

## Walking-skeleton checkpoint

The local skeleton has named foundation, platform, app and acceptance-test
modules, with a flat distribution assembled under `erp-app/target/distribution`.
It provides a fictional organization, viewer/admin session persona selection,
an administrator-only organization rename, append-only-through-the-service
audit history, CSRF protection, a Flyway migration, H2 and a Thymeleaf page
with local Bootstrap. Prompt 01 is in progress: administrator audit search,
basic legal entity creation, renaming, selection and viewer membership; a local
entity/persona-scoped notification inbox with search; entity display time zones,
organization units, locations, number series, fiscal calendar configuration,
synchronous configuration snapshots and local database-backed attachments. This
is not a production security boundary or an ERP feature baseline.

| Module | Current scope and test status |
| --- | --- |
| foundation | Actor contract; exercised by application and acceptance tests |
| platform | Basic organization and units, audit search, legal entities, display time zones, locations, notifications, number series, fiscal calendar, configuration snapshots and local attachments; role, validation, transaction and concurrency checks |
| app | Composition, session, security, dashboard and controls for implemented platform features; tested via HTTP |
| acceptance-tests | Named test module; packaged-JVM HTTP/restart test and coverage gate |
| distribution | Flat jar directory and Unix/Windows launch/reset scripts; Unix launch and reset guard checked |
| crm, catalog, pricing, accounting, inventory, procurement | Not started |
| quotations, sales, fulfillment, receivables, payables, treasury | Not started |
| manufacturing, quality, service, projects, workforce, assets | Not started |
| subscriptions, storefront, risk, workflow, reporting, demo-data | Not started |

## Verified results

With Amazon Corretto 25.0.4.1, `./mvnw -B -q clean verify javadoc:javadoc javadoc:aggregate`
passed: twenty-five database/service tests and one subprocess acceptance test; no failures or
skips. The subprocess runs the actual named-module application, verifies the
named first-party modules, checks Bootstrap, CSRF, session roles, rename and
audit search, paging, access denial, entity creation and selection, notification
isolation, read state and paginated search, time zones, locations, number series,
fiscal periods, configuration snapshots and local attachments, and restarts against
a temporary file database. The JDBC tests check transaction rollback of changes
and audit records, idempotent and concurrent numbering and membership changes,
fiscal-period boundaries and concurrent overlapping creations, and concurrent
hierarchy moves.
`./scripts/run.sh` was separately started with an in-memory database and
served the page; the reset script rejected invocation without confirmation.
Windows scripts were not executed on this macOS host.

The aggregate JaCoCo report at
`erp-acceptance-tests/target/site/jacoco-aggregate/` includes the application
test and instrumented subprocess: 686/718 lines (95.5%) and 301/316 branches
(95.3%) overall; platform 457/457 lines and 283/294 branches. The acceptance
test enforces the specified overall and platform thresholds for the current
three runtime modules. Extend this gate when adding modules. The current
source has 2,314 physical Java lines in the three runtime modules, five screens,
twenty-nine documented rules, and twenty-six tests. These figures are far below the
aspirational final scope and are not a measure of ERP completeness.

The per-module Javadoc output is in each module's
`target/reports/apidocs/` and the aggregate in `target/reports/apidocs/`.
The generated Apache Maven Wrapper scripts retain their upstream license
notices; Bootstrap's MIT license accompanies the distribution.

## Decisions and open work

The dependency and reflection choices, including the required
`--add-modules ALL-MODULE-PATH` resolution and interface transaction proxies,
are recorded in `docs/decisions/0001-modular-runtime.md`. H2 is pinned to
2.3.232 for the version supported by the selected Flyway. The previous
in-memory-only migration probe was moved into platform before any persistent
demo database was created.

The skeleton does not satisfy the final course baseline: the remaining platform
capabilities and all business modules remain, as do the financial reference
case, extensive test matrix, full user/developer documentation and actual
distribution dependency-license review. Mutation testing and a Windows run
have not been performed. The current runtime graph check covers the initial
first-party dependencies, not future modules. Document and test each new
dependency edge and extend the coverage gate and acceptance suite as modules
are implemented. Continue `specs/01-platform.md` in vertical slices. Generalized
actor/entity membership and authorization beyond the two demo personas,
additional settings, broader job execution and failure history, and their
required tests and UI remain unimplemented. Organizational units lack staff links,
and their status is informational. Locations lack integration with stock
workflows. Fiscal periods do not yet
enforce posting controls. The dashboard shows only the latest 100 notifications;
the separate search page provides bounded pagination. Attachments lack permanent
deletion, versioning and business-document links; the job console does not yet
retain failed runs or schedule jobs. Do not mark platform complete until its
gates are met. Migrations V01002 through V01017 were appended; existing
migrations were not changed.
