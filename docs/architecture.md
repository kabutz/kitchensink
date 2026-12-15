<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Architecture

AI-generated educational example. Not production software.

The application is a single-process Spring Boot application and a single H2
database, with named JPMS modules and ordinary jar files on the module path.
`app` is the composition root. `foundation` defines the actor, entity
identifier, exact money and quantity, bounded paging, and audit contracts;
`platform` owns organization and audit operations, local configuration jobs,
notifications and attachments, and their Flyway migrations. The CRM module
owns entity-scoped accounts, contacts, addresses, leads, opportunities,
activities, campaigns, territories, notes and their histories. It invokes
platform's public API for entity authorization and shared audit writes, and
its own public account API when converting a lead. Opportunity outcomes do
not yet create sales or financial records; campaign activation and activities
have no outbound communication effects. The UI invokes public APIs;
persistence stays in its owning module. See
[module dependencies](module-dependencies.md) and
[data ownership](data-ownership.md).

The Catalog module owns entity-scoped product families, categories, units,
attributes, SKUs and variants, package/barcode records, product relationships,
local images and channel catalog publications. Catalog uses platform only for
entity authorization and shared audit events. Its publications are local
eligibility records: they do not publish externally, change prices, reserve
stock or create sales documents. See its module README for deterministic
conversion, lifecycle and import policies.

Runtime resolution uses `--add-modules ALL-MODULE-PATH`: Spring and several
dependencies are automatic modules, and otherwise dependencies such as
commons-logging are not resolved. This does not open first-party modules.
`app` and `platform` use qualified `opens` for Spring reflection. Interface
transaction proxies avoid a CGLIB class-definition failure on the module path.
Resources use `META-INF/kitchensink/` so framework resource lookup can find
them inside named jars. The app checks its first-party named modules at startup.
The local `/health` endpoint reads the platform data before returning `UP`.
The administrator audit search is a read-only platform API with bounded
pagination; the dashboard shows only the ten most recent audit events.

The role selector is a local simulation, not identity verification. All
personas are deliberately selectable. Spring Security supplies CSRF
protection; the platform service enforces its own role check. Avoid exposing
the application to untrusted users.

## Migration ownership and verification

The owning feature module supplies its SQL migrations under its namespaced
resource path and reserved version range. Core owns runtime registration: it
adds the module to the reactor and app composition, and its migration path to
`spring.flyway.locations` in the app. The
[registration and migration protocol](module-dependencies.md#registration-and-migration-protocol)
describes the exact ownership boundary; the canonical Flyway location list is
in [application.properties](../erp-app/src/main/resources/application.properties#L9).
For example, [Catalog migration V03001](../erp-catalog/src/main/resources/META-INF/kitchensink/catalog/db/migration/V03001__catalog_product_master.sql)
is owned by Catalog and lives in Catalog's namespaced resources.

Core and Integration verify both a fresh-database install and an upgrade from
the previous integrated revision together with the module owner. A successful
fresh install alone does not establish upgrade compatibility. Late-arriving
lower-version migration policy is tracked separately in [#305](https://github.com/kabutz/kitchensink/issues/305);
this ownership guide does not resolve that policy or approve an ordering
workaround.
