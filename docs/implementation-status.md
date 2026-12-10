# Implementation status

AI-generated educational example. Not production software.

## Walking-skeleton checkpoint

The local skeleton has named foundation, platform, app and acceptance-test
modules, with a flat distribution assembled under `erp-app/target/distribution`.
It provides a fictional organization, registered viewer/admin session persona selection,
an administrator-only organization rename, append-only-through-the-service
audit history, CSRF protection, a Flyway migration, H2 and a Thymeleaf page
with local Bootstrap. Prompt 01 is in progress: administrator audit search,
basic legal entity creation, renaming, selection, paged search and per-viewer membership; persona search, selection and paged administration; a local
entity/persona-scoped notification inbox with search; entity display time zones and page sizes,
organization units, locations, fiscal periods and number series with paged management and search,
synchronous configuration snapshots, readiness checks, interactive job failure history and local database-backed attachments with
optional location assignments, plus an optional repeatable platform sample. This
is not a production security boundary or an ERP feature baseline.

| Module | Current scope and test status |
| --- | --- |
| foundation | Actor contract; exercised by application and acceptance tests |
| platform | Basic organization and units, audit search, legal entities, display time zones, locations, notifications, number series, fiscal calendar, configuration snapshots, readiness checks, interactive job failure history and local attachments; role, validation, transaction and concurrency checks |
| app | Composition, session, security, dashboard and controls for implemented platform features; tested via HTTP |
| acceptance-tests | Named test module; packaged-JVM HTTP/restart test and coverage gate |
| distribution | Flat jar directory and Unix/Windows launch/reset scripts; Unix launch and reset guard checked |
| crm, catalog, pricing, accounting, inventory, procurement | Not started |
| quotations, sales, fulfillment, receivables, payables, treasury | Not started |
| manufacturing, quality, service, projects, workforce, assets | Not started |
| subscriptions, storefront, risk, workflow, reporting, demo-data | Not started |

## Verified results

With Amazon Corretto 25.0.4.1, `./mvnw -B -q clean verify javadoc:javadoc javadoc:aggregate`
passed: fifty database/service tests, two pure contract tests, one HTTP rendering test and two subprocess acceptance tests; no failures or
skips. The subprocess runs the actual named-module application, verifies the
named first-party modules, checks Bootstrap, CSRF, session roles, rename and
audit search, paging, access denial, entity creation, search and selection, notification
isolation, read state and paginated read-filtered search, persona creation, activation, roles, membership, paged management, off-page selection and notification recipients, time zones, configurable page sizes, paged unit, location, fiscal-period and number-series management and search,
fiscal periods and date lookup, configuration snapshots, readiness failure/recovery, failure-history access, local attachments, archive-status filters and off-page location links, optional sample creation and retries, and restarts against
a temporary file database. The JDBC tests check transaction rollback of changes
and audit records, idempotent and concurrent numbering and membership changes,
fiscal-period boundaries and concurrent overlapping creations, and concurrent
hierarchy moves, role changes concurrent with membership updates, fiscal
period closure concurrent with a guarded transaction, simultaneous sample
creation and concurrent standalone job failures. A database-backed test forces
both job types to fail and checks rollback, independent failure and audit
recording, ambient transaction rejection, error propagation and recovery. A
file-database test upgrades old job failures and checks diagnostic reference
persistence across restart. A migration test checks preservation of legacy viewer grants,
notification IDs, read timestamps and next ID. A separate packaged-JVM test
configures a loopback SMTP sink, sends a local notification, checks the inbox
and observes no connection to that sink during a bounded wait. It does not
monitor arbitrary destinations or prove the absence of all outbound traffic.
`./scripts/run.sh` was separately started with an in-memory database and
served the page; the reset script rejected invocation without confirmation.
Windows scripts were not executed on this macOS host.

The aggregate JaCoCo report at
`erp-acceptance-tests/target/site/jacoco-aggregate/` includes the application
test and instrumented subprocesses: 1360/1418 lines (95.9%) and 612/651 branches
(94.0%) overall; platform 870/870 lines and 567/597 branches. The acceptance
test enforces the specified overall and platform thresholds for the current
three runtime modules. Extend this gate when adding modules. The current
source has 4,442 physical Java lines in the three runtime modules, sixteen screens,
fifty-seven documented rules, and fifty-five tests. These figures are far below the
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
are implemented. Continue `specs/01-platform.md` in vertical slices. Additional
settings, broader job execution and failure capture, and their
required tests and UI remain unimplemented. Organizational units lack staff links,
and their status is informational. Locations lack integration with stock
workflows. The fiscal-period guard still needs integration into future posting
workflows. The dashboard shows only the latest 100 notifications;
the separate search page provides bounded pagination. Other dashboard lists
and job histories still need review for missing filters where applicable. Attachments lack permanent
deletion, versioning and business-document links; the job console retains failed
readiness outcomes and the standalone runner attempts to record unexpected runtime
failures, but cannot guarantee history when recording fails or the process
terminates. Transaction-joining service calls remain unmonitored, and jobs are
not scheduled.
Notification tests exercise database-local delivery, reject an email address
as a recipient and monitor one configured SMTP sink, but do not independently
monitor all outbound network activity.
Do not mark platform complete until its
gates are met. Migrations V01002 through V01025 were appended; existing
migrations were not changed.

Readiness outcomes and execution failures now have administrator-only,
entity-scoped filters applied before pagination, including failure reference
lookup. Audit search supports actor filtering, and location attachment search
combines filename and status filters. The current schema has a data dictionary
and implemented state-transition table. An explicit append-only regression test
checks prior audit events across several commands and rollback. A public
standalone job runner now records failures for direct standalone callers as
well as the console, while rejecting ambient transactions and preserving the
existing transaction-joining API. Continue reviewing platform operations and
cross-module contracts; these additions do not complete prompt 01.
