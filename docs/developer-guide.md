<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Developer guide

AI-generated educational example. Not production software.

This guide is the repository-level navigation and setup reference. Feature
behavior belongs to the owning module's README and functional specification;
this guide does not replace those contracts. Start with the
[architecture](architecture.md), [module dependency overview](module-dependencies.md),
[data ownership guide](data-ownership.md),
[business rules](business-rules.md), and the [acceptance matrix](acceptance-matrix.md).

## Set up the development environment

Use the Maven wrapper and a supported JDK. The project compiles for Java 25
without preview features; the root enforcer currently accepts JDK 25–27. The
verified local environment for this documentation work is macOS 26.7.3 on
Apple silicon with Amazon Corretto 25.0.4.1 and Maven Wrapper 3.9.11. The
repository includes Windows launch and reset scripts, but Windows execution is
not claimed here.

```sh
./mvnw -B -pl erp-app -am package
```

In IntelliJ IDEA, open the repository root as a Maven project, select JDK 25
for the project and Maven importer, then reload the Maven reactor. An IDE
incremental build is convenient, but does not replace Maven module-path and
Failsafe verification.

## Repository and module map

The root `pom.xml` registers 23 reactor modules, including `erp-app` (the
composition root) and `erp-acceptance-tests`. Each business module owns its
public API, implementation, persistence, web layer, migrations, tests and
README. Read the corresponding guide before changing that module.

| Module | Module guide |
| --- | --- |
| `erp-foundation` | [README](../erp-foundation/README.md) |
| `erp-platform` | [README](../erp-platform/README.md) |
| `erp-crm` | [README](../erp-crm/README.md) |
| `erp-catalog` | [README](../erp-catalog/README.md) |
| `erp-pricing` | [README](../erp-pricing/README.md) |
| `erp-projects` | [README](../erp-projects/README.md) |
| `erp-accounting` | [README](../erp-accounting/README.md) |
| `erp-workforce` | [README](../erp-workforce/README.md) |
| `erp-assets` | [README](../erp-assets/README.md) |
| `erp-inventory` | [README](../erp-inventory/README.md) |
| `erp-procurement` | [README](../erp-procurement/README.md) |
| `erp-quotations` | [README](../erp-quotations/README.md) |
| `erp-sales` | [README](../erp-sales/README.md) |
| `erp-fulfillment` | [README](../erp-fulfillment/README.md) |
| `erp-receivables` | [README](../erp-receivables/README.md) |
| `erp-payables` | [README](../erp-payables/README.md) |
| `erp-treasury` | [README](../erp-treasury/README.md) |
| `erp-risk` | [README](../erp-risk/README.md) |
| `erp-subscriptions` | [README](../erp-subscriptions/README.md) |
| `erp-storefront` | [README](../erp-storefront/README.md) |
| `erp-demo-data` | [README](../erp-demo-data/README.md) |
| `erp-acceptance-tests` | [README](../erp-acceptance-tests/README.md) |
| `erp-manufacturing` | [README](../erp-manufacturing/README.md) — standalone, not registered in the reactor |
| `erp-quality` | [README](../erp-quality/README.md) — standalone, not registered in the reactor |
| `erp-service` | [README](../erp-service/README.md) — standalone, not registered in the reactor |

The `erp-app` source module has no separate README; its composition and
runtime boundary are described below and in `erp-app/pom.xml` and
`erp-app/src/main/java/module-info.java`. Do not register the three standalone
modules or add root/app dependencies without a Core-owned issue and an
approved migration-upgrade plan.

## Maven reactor and JPMS runtime

Maven dependency declarations and `module-info.java` `requires` clauses must
agree. Modules export only their public `api` packages; consumers must not
import another module's `internal`, `web`, or persistence package. The root
`pom.xml` and module descriptor are the build/runtime declarations. Use
`docs/module-dependencies.md` as an overview; if it differs from a module POM
or descriptor, do not infer a new edge—ask Core to reconcile the graph.

`erp-app` explicitly imports feature configuration and checks first-party
module names and dependency boundaries at startup. The canonical distribution
contains ordinary jars under `erp-app/target/distribution/lib` and launches on
the module path. Use the supplied launchers rather than treating an IDE
classpath run as JPMS verification:

```sh
./scripts/run.sh
```

The runtime uses `--add-modules ALL-MODULE-PATH` for automatic third-party
modules. This does not open first-party modules. Spring reflection access is
granted through narrow `opens` declarations in the relevant descriptors; do
not add `open module`, broad `ALL-UNNAMED`, or blanket exports to work around a
module error. Jars use the namespaced `META-INF/kitchensink/` resources so
Flyway and template lookups work in the flat distribution.

## Ownership and cross-module boundaries

- `foundation` owns shared value contracts. `platform` owns organizations,
  legal entities, local personas, audit and platform services.
- Each feature module owns its tables and migrations. Use its exported public
  service API for reads and commands; never write a foreign module's tables.
- `accounting` alone owns journals; `inventory` alone owns physical quantities
  and cost layers. Workflows that need both must coordinate public APIs in one
  transaction and use stable source IDs; do not create duplicate posting paths.
- `erp-app` is the composition root. Do not make a lower-level module depend
  on the app or on acceptance tests. `workflow` and `reporting` remain
  unregistered proposals; previews must be labeled as non-posting.
- Module owners approve changes to their POM, descriptor, API, controllers,
  templates, migration, tests and module README. Core owns the root reactor,
  app wiring, architecture records and global status. Integration owns the
  acceptance module and its role documentation; use an issue/handoff for
  cross-owner changes.

For schema ownership and current table responsibilities, consult
[`docs/data-ownership.md`](data-ownership.md) and the
[data dictionary](data-dictionary.md). Migration files belong under
`src/main/resources/META-INF/kitchensink/<module>/db/migration/` in the
module's reserved `Vxx001`–`Vxx999` range. Applied migrations are immutable.
Coordinate discovery and test both fresh-database and previous-integrated
database paths before changing ordering. Never use Flyway `repair`, baseline,
or `outOfOrder` to conceal a failure.

Issue #304 authorizes a one-time SPDX-comment-only change to the previously
applied migrations. The licensed migrations establish a new baseline; later
versioned migrations must again remain immutable and new migrations must
contain their SPDX header from creation. See the [operator guide](operator-guide.md#transition-to-the-licensed-migration-baseline)
for the development-database transition and its administrative safeguards.

Run `./scripts/check-licenses.sh` before submitting changes. It requires
Python 3.11 or later and Git; it examines tracked files, staged additions
and non-ignored new files without rewriting them. If changes are staged, it
also checks the full index snapshot separately, including metadata and required
documents. Run its regression cases
with `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest scripts.test_check_licenses`.
Third-party Maven Wrapper scripts and the unmodified GNU and Bootstrap
license texts are explicit exceptions; other formats without safe inline
comments use `REUSE.toml`. Unresolved third-party or ownership questions must
be reviewed, not silently exempted.

For a source distribution, commit all deployment changes and run
`./scripts/create-source-archive.sh <commit> /absolute/path/kitchensink-source.tar.gz`.
The archive uses the exact commit, not uncommitted changes, and excludes the
tracked IDE configuration and Python bytecode. Inspect it before publishing
for credentials, databases and unrelated private material, while retaining
the Corresponding Source, build and installation materials and applicable
third-party notices. Record the commit and configure the deployment's
corresponding-source URL to offer the matching archive or equivalent source.
The license checker requires a Git checkout; it does not operate on a bare
source archive. The dependency inventories remain preliminary and do not
establish redistribution compliance.

## Business data conventions

- Use `BigDecimal` for monetary and quantity values; money always carries an
  explicit ISO currency and follows the module's documented rounding boundary.
  Never use binary floating-point for money.
- Use `LocalDate` for business dates, UTC `Instant` for event timestamps, and
  an injected `Clock` for time-dependent behavior. Render dates using the
  entity's timezone where applicable.
- Validate entity ownership on every command and query. Use deterministic
  fixtures, stable references, idempotency keys, prepared SQL and safe sort
  allowlists.
- Model lifecycle transitions explicitly. Posted financial and stock events
  are immutable; correct them through referenced reversals or compensating
  records. Keep transactions atomic when effects are coupled.

These are educational examples, not jurisdictional accounting, tax, payroll,
legal or security advice. Do not use real personal data, credentials, bank
details or live service endpoints.

## Tests and verification

Run the smallest useful reactor slice while developing, and use `verify` for
integration tests configured through Failsafe:

```sh
./mvnw -B -pl erp-sales -am verify
./mvnw -B -pl erp-acceptance-tests -am verify
./mvnw -B javadoc:aggregate
```

`erp-acceptance-tests` packages and launches the named-module distribution
against isolated temporary data, then exercises HTTP/session/CSRF behavior and
restart persistence. See its [module README](../erp-acceptance-tests/README.md)
and [`docs/acceptance-matrix.md`](acceptance-matrix.md). The root release gate
is `./mvnw -B clean verify`; run it unfiltered and retain all failures/skips in
the report. The last recorded root run on `1520560` timed out in
`DistributionIT.pricingQuotePersistsAcrossRestart` after a long Storefront
scenario (12/13 packaged tests passed; the isolated retry passed). A later
focused acceptance attempt on `6107031` failed
`AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated`
(19/20 Accounting tests passed) before the packaged module ran. These are
historical results, not current green
evidence; the acceptance matrix records their exact scope and tested revisions.
This documentation issue did not rerun the application suites. Do not use
`-DskipTests` or rely on compilation alone.

Tests must not access the default `data/kitchensink` database. Use the existing
isolated H2/Flyway test wiring, fixed clocks and independent temporary database
names. Cover observable positive/negative paths, authorization, entity
isolation, rollback, persistence, idempotency and concurrency as applicable.
After edits, review the complete diff and run `git diff --check`.

Existing integration points worth extending rather than duplicating:

| Behavior | Existing regression coverage |
| --- | --- |
| Demo seed authorization, invalid parameters, rollback, concurrency, exact retry and operator routes | `DemoDataServiceTest#seedRollbackRecoveryConcurrentRetryAndRealPages` |
| Medium size records and replay | `DemoDataMediumProfileTest#mediumProfileCreatesDeclaredVolumeAndCuratedTransactions` |
| Loader engine: sizes, end date, progress, resume, repeat, determinism | `DemoLoadEngineTest`; `DemoDataDeterminismTest`; `DemoDataSeedSafetyTest`; `DemoLoadTimingTest` |
| Packaged entity/access boundary, Inventory retry/rollback, and Accounting source-key rollback | `DistributionIT#platformEntityIsolationPersistsAcrossRetryAndRestart`; `DistributionIT#inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart`; `DistributionIT#accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart` |
| Packaged JPMS startup, HTTP/CSRF flows, and broader scenario gaps | `erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java`; [`acceptance matrix`](acceptance-matrix.md) |

Use the owning feature module's tests for monetary calculations, state
transitions, entity isolation and retry behavior. The list above is a navigation
aid, not a claim that every end-to-end business workflow is complete.

## Javadoc and documentation

The root build pins `maven-javadoc-plugin`; run the
`./mvnw -B -pl erp-app -am javadoc:aggregate` command for the aggregate output.
The latest measured run completed with `BUILD SUCCESS`, zero Javadoc errors and
100 missing-`@param` warnings across 14 `erp-crm` API records. The
[#245 audit evidence](agents/integration/javadoc-provenance-audit.md) records
the historical run and full field list; rerun the aggregate goal after source
changes. Route remaining source/doclint findings to their owning modules rather
than weakening doclint. Keep Javadocs useful: describe parameters,
returns, exceptions, units, state invariants, side effects and transaction
semantics rather than repeating method names. New Java source needs the project
AI-provenance comment and module-level `package-info.java` where appropriate.

Use each module's README for its local behavior and business rules. This guide
is an index, not authority to change module-owned documentation. Release and
acceptance claims belong in their assigned issue and approved Integration
handoff; do not update Core-owned global status without explicit ownership.