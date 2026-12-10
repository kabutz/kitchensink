# Implementation status

AI-generated educational example. Not production software.

## Walking-skeleton checkpoint

The local skeleton has named foundation, platform, app and acceptance-test
modules, with a flat distribution assembled under `erp-app/target/distribution`.
It provides a fictional organization, viewer/admin session persona selection,
an administrator-only organization rename, append-only-through-the-service
audit history, CSRF protection, a Flyway migration, H2 and a Thymeleaf page
with local Bootstrap. This is not a production security boundary or an ERP
feature baseline. No feature prompts 01–25 have been started.

| Module | Current scope and test status |
| --- | --- |
| foundation | Actor contract; exercised by application and acceptance tests |
| platform | Minimal organization and audit operations; migration, role, validation and transaction checks |
| app | Composition, session, security and one rendered screen; tested via HTTP |
| acceptance-tests | Named test module; packaged-JVM HTTP/restart test and coverage gate |
| distribution | Flat jar directory and Unix/Windows launch/reset scripts; Unix launch and reset guard checked |
| crm, catalog, pricing, accounting, inventory, procurement | Not started |
| quotations, sales, fulfillment, receivables, payables, treasury | Not started |
| manufacturing, quality, service, projects, workforce, assets | Not started |
| subscriptions, storefront, risk, workflow, reporting, demo-data | Not started |

## Verified results

With Amazon Corretto 25.0.4.1, `./mvnw -B -q clean verify` passed: four
database/service tests and one subprocess acceptance test; no failures or
skips. The subprocess runs the actual named-module application, verifies the
named first-party modules, checks Bootstrap, CSRF, session roles, rename and
audit, and restarts against a temporary file database. The JDBC test checks
that a transaction proxy rolls back both the organization update and audit.
`./scripts/run.sh` was separately started with an in-memory database and
served the page; the reset script rejected invocation without confirmation.
Windows scripts were not executed on this macOS host.

The aggregate JaCoCo report at
`erp-acceptance-tests/target/site/jacoco-aggregate/` includes the application
test and instrumented subprocess: 66/69 lines (95.7%) and 26/30 branches
(86.7%) overall; platform 22/22 lines and 12/12 branches. The acceptance
test enforces the specified overall and platform thresholds for the current
three runtime modules. Extend this gate when adding modules. The current
source has 390 physical lines in the three runtime modules, one screen, six
documented skeleton rules, and five tests. These figures are far below the
aspirational final scope and are not a measure of ERP completeness.

`./mvnw -B -q clean verify javadoc:javadoc javadoc:aggregate` also passed;
the per-module output is in each module's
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

The skeleton does not satisfy the final course baseline: full platform
capabilities and all business modules remain, as do the financial reference
case, extensive test matrix, full user/developer documentation and actual
distribution dependency-license review. Mutation testing and a Windows run
have not been performed. The current runtime graph check covers the initial
first-party dependencies, not future modules. Document and test each new
dependency edge and extend the coverage gate and acceptance suite as modules
are implemented. The next backlog is `specs/01-platform.md`; implement it in
vertical slices and do not mark it complete until its own gates are met.
