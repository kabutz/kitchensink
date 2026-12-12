# Agent 06 — Manufacturing, Quality and Service status

AI-generated educational example. Not production software.

## Current continuation

- Service installed-asset contract proposal: `d17efae`; initial asset implementation: `91f34b3`; asset concurrency fix: `6596606`; diagnostic-ticket contract proposal: `e8cb76f`; diagnostic-ticket implementation: `f3e887d`.
- `JdbcInstalledAssetService` validates delivered shipment status, exact serialized issue, Sales line, CRM buyer, serial Catalog policy and latest Inventory trace before persisting immutable source/warranty snapshots, history and Platform audit.
- `JdbcServiceTicketService` persists evidenced SLA/calendar snapshots, warranty-at-opening classification, append-only ticket state/work-note history and exact SLA status. `V16003` uses the shared `V16002` entity lock; no parts, stock or financial effects are made.
- `/service/assets`, `/service/tickets`, and their detail routes render registration/search, non-posting coverage/SLA views and administrator-only estimate previews. `V16001`–`V16003` apply in the isolated Service tests; the estimate does not persist or post effects.
- The ticket detail adds an administrator-only, flash-only estimate preview using the opening warranty snapshot and same-entity active Catalog parts. It computes exact pre-tax amounts only; no quote/history, work authorization, stock effect or invoice is created.
- `ServiceDispatchPlanner` now provides a deterministic, non-persisting eligibility preview over caller-supplied skill/booking snapshots; it chooses the lowest-ID skilled technician without an overlapping half-open booking. It does not verify ticket/entity/Workforce data and makes no reservation or assignment.
- Asset, ticket, estimate and dispatch-preview contracts remain PROPOSED for cross-module consumption; canonical app registration, Flyway ordering and live upstream integration remain outstanding. Catalog still publishes no warranty term; coverage dates/evidence are operator-provided.
- Manufacturing now has module-owned BOM revision/search and multilevel explosion pages at `/manufacturing/boms` and `/manufacturing/boms/explosion`; the page writes only through the persisted `BomRevisionService` and Catalog APIs and does not affect stock or orders. `MFG-BOM-UI-01–02` exercise persisted multi-level create/preview, malformed input, and viewer rejection.
- `/manufacturing/schedule` now lists same-entity centers/routes, offers audited admin work-center and route-revision forms, and previews complete allocations or all-or-nothing capacity shortages from supplied windows. `MFG-SCHED-UI-01–04` verify page setup, bounds, entity denial, shortages and no reservation/order/audit effects.
- After the safe master sync, Inventory adds an authorized movement lookup and terminal transfer reversal; Logistics still marks partial reservation consumption and general inspection quarantine as open contracts, so neither dependent stock workflow is unblocked.

## Checkpoint

- Branch: `feature/manufacturing`
- Manufacturing draft-work-order contract proposal base: `5f66701`; persisted implementation commit: `ae37fc8`; page implementation commit: `a8347ac`.
- Current synchronized base: merge commit `cdfbef6`, with `origin/master` at parent `71b5a90`; the feature branch has no commits behind `origin/master`.
- Manufacturing BOM-to-MRP continuation base: `695ebfe`; implementation commit: `6fa37e9`.
- Earlier master-sync merge: `1206b6d`, second parent `4326cf6` (`origin/master`).
- Latest verification runtime: Amazon Corretto `25.0.4.1`; Java 25 is available and used explicitly for Maven builds.
- Routing implementation checkpoint base: `8f6e792` (published routing contract proposal).
- Persisted routing and schedule-preview implementation commit: `b25bc2a`.
- Persisted BOM implementation commit: `f70e919`.
- Verified BOM checkpoint commit: `e519393`
- Verified MRP checkpoint commit: `50c510e`; contract proposal: `5c94567`
- Verified capacity schedule checkpoint commit: `e9dafbd`; contract proposal: `ee3ff6e`
- Verified Quality/Service checkpoint commit: `11ef323`; contracts proposed in `5114d12`.
- Verified work-order transition checkpoint commit: `548154b`; contract proposal: `3a62f3a`.
- Verified production cost preview checkpoint commit: `5b3f476`; contract proposal is in the same commit.
- Persisted BOM (`V14001`), routing/work-center (`V14002`) and draft work-order (`V14003`) services and integration tests are implemented. The pure BOM-to-MRP preview is implemented at `6fa37e9`; all new/cross-module contracts remain PROPOSED pending owner review.
- Worktree: `/Users/heinz/git/kitchensink-manufacturing`
- Assigned HTTP port: 8085; no application server started.
- BOM revision/explosion page implementation commit: `7a0a0b2`; latest Java 25 standalone verification passed 64 tests with 96.9% line and 86.0% branch coverage.
- Scheduling/configuration page implementation commit: `c223123`; latest Java 25 standalone verification passed 68 tests with 97.1% line and 86.9% branch coverage.
- Service estimate-preview implementation commit: `4b82968`; dispatch eligibility-preview commit: `fe205fe`; latest Java 25 standalone verification passed 41 tests with 98.4% line and 94.7% branch coverage.
- Synchronized base `cdfbef6` includes Core/Integration, Inventory, Logistics, Workforce and QA work. Root/app POMs, app JPMS and Flyway properties still omit Manufacturing, Quality and Service; the merged Inventory contract still has no partial reservation consume or general quarantine/release API.
- The persisted draft-work-order commit is `ae37fc8`; page commit `a8347ac`; Service proposals `d17efae` and `e8cb76f`; asset implementation `91f34b3`; asset concurrency fix `6596606`; ticket implementation `f3e887d`; dispatch rule `fe205fe`. Publish only to `origin/feature/manufacturing`.
- Manufacturing, Quality and Service remain unregistered in the root Maven reactor and canonical application.

## Module inventory

| Module | State | Evidence and remaining work |
| --- | --- | --- |
| Manufacturing | PARTIAL | Provides pure BOM explosion, combined BOM-to-MRP planning, MRP netting, capacity scheduling and production cost-preview rules; entity-scoped BOM revisions (`V14001`), routings/work centers (`V14002`) and draft work orders (`V14003`) use Catalog and Platform APIs. Drafts snapshot active Catalog SKUs and immutable multilevel BOM paths; audited configuration, idempotency, entity/role access, bounded search, rollback and validation are tested. BOM editor/explosion, scheduling/configuration and work-order pages are tested but await Core root/app registration and navigation. Capacity preview uses caller-supplied windows only; production release/start/completion, Inventory/Accounting effects and genealogy remain unimplemented. |
| Quality | PARTIAL | Standalone `erp-quality` implements deterministic sample-size and cumulative finding rules. Inventory receipt/stock APIs have no general quarantine dimension; Fulfillment inspection/quarantine is specific to returned goods, and Manufacturing has no released production batch/serial lineage. Persistent inspection, release, recall and UI remain blocked on source and stock-boundary contracts. |
| Service | PARTIAL | `erp-service` implements inclusive warranty/SLA rules, delivered-shipment installed-asset persistence (`V16001`), diagnostic ticket/SLA persistence (`V16003`) with shared entity write serialization (`V16002`), a non-persisting estimate preview, and a pure dispatch eligibility preview over caller-provided skill/booking snapshots. Service validates exact Fulfillment/Sales/CRM/Catalog/Inventory lineage, persists entity-owned warranty/SLA snapshots and append-only history, and provides concurrent idempotency, audit rollback, bounded search and module-owned pages. Contracts remain PROPOSED; canonical app registration, authoritative roster integration/persisted dispatch, parts rollback, repair/return outcomes, persisted quote/approval and billing remain incomplete. |

## Changed files

- `erp-manufacturing/pom.xml`, JPMS descriptor and `api` package: pure BOM/planning/cost APIs, persisted BOM/routing contracts and work-center DTOs; direct public dependencies are Foundation, Catalog and Platform.
- `erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/internal/JdbcBomRevisionService.java`, configuration, and `V14001__manufacturing_bom_revisions.sql`: entity-scoped immutable persistence, Catalog validation, Platform audit and pure explosion adapter.
- `erp-manufacturing/src/test/java/org/kitchensink/erp/manufacturing/internal/BomRevisionServiceTest.java`: idempotency, ownership, audit, multilevel explosion, cycle, catalog/unit/search validation and partial-write rollback coverage.
- `JdbcRoutingService`, `ManufacturingConfiguration`, and `V14002__manufacturing_routings_and_work_centers.sql`: entity-scoped work centers and immutable routes; Catalog/center validation, Platform audit, idempotency, effective routing and non-reserving capacity preview.
- `RoutingServiceTest` and `RoutingContractsTest`: persistence, effectivity, exact retries, entity/role access, search, deterministic schedule preview, rollback and value-object validation.
- `erp-manufacturing/src/test/java/org/kitchensink/erp/manufacturing/api/BomExplosionCalculatorTest.java`: deterministic revision/effectivity, multilevel, scrap, cycle, unit and invalid-input coverage.
- MRP public snapshot/result DTOs, `MrpPlanner` and `MrpPlannerTest`: pure dated supply/demand netting, safety-stock/lot sizing and overdue-supply rejection.
- Routing and capacity DTOs, `CapacityScheduler` and `CapacitySchedulerTest`: backward date-level schedule preview, capacity conflicts and whole-order tentative-load rollback.
- `WorkOrderLifecycle`, state/command enums and `WorkOrderLifecycleTest`: pure descriptive state transitions without coupled production effects.
- `ProductionCostCalculator`, cost request/input/report DTOs and `ProductionCostCalculatorTest`: exact material/labor/overhead variance preview plus good/scrap/unreported planned-output conservation; no Inventory reads or financial posting.
- `BomMrpPlanner`, `BomMrpPlanRequest`, `ProductionRequirement`, result DTOs and `BomMrpPlannerTest`: pure multilevel BOM explosion feeding dated MRP demand/netting with stable per-production references; no stock or order mutations.
- `WorkOrderService`, `JdbcWorkOrderService`, immutable work-order/material/history APIs and `V14003__manufacturing_draft_work_orders.sql`: entity-scoped, idempotent draft creation/cancellation with frozen path-level BOM lineage and no stock/accounting effects.
- `WorkOrderServiceTest` and `WorkOrderContractsTest`: multilevel snapshot persistence, retry conflicts, cancellation/idempotency, entity/role ownership, literal bounded pagination, deterministic timestamps, overflow rejection, DTO validation and transactional rollback.
- `ManufacturingController`, `work-orders.html`, `work-order-detail.html` and explicit MVC/JPMS dependencies: module-owned list/detail views and admin-only draft create/cancel handlers; Core registration and canonical navigation are still needed.
- `ManufacturingControllerTest`: real Thymeleaf rendering, viewer/admin controls, route errors, persisted draft submission, cancellation and blank-reason rejection.
- `BomRevisionController`, `bom-revisions.html` and `bom-explosion.html`: module-owned effective-dated Catalog-backed revision editor, bounded list/search and read-only multilevel explosion preview; MVC tests cover persistence, nested requirements, malformed rows and viewer rejection.
- `SchedulingController`, `schedule-preview.html` and `ManufacturingControllerTest`: module-owned work-center and routing forms, persisted route listing, explicit-snapshot schedule/shortage preview and tested bounds/entity isolation/no-reservation behavior.
- `erp-quality`: isolated named module, `InspectionSamplingCalculator`, tests and rule/blocker guide.
- `erp-service`: installed-asset/ticket APIs, `JdbcInstalledAssetService`, `JdbcServiceTicketService`, shared entity lock, `V16001`–`V16003`, pure warranty/SLA/estimate/dispatch-preview rules, module-owned asset/ticket/estimate UI and isolated H2/MockMvc/rule tests.
- `erp-manufacturing/README.md`: current scope, formulas, rule/test matrix and limitations.
- `docs/agents/manufacturing/contracts.md`: pure BOM/MRP, persisted BOM/routing/work-order APIs and UI, and proposed Service preview contract; cross-module acceptance remains PROPOSED.
- `docs/agents/manufacturing/handoff.md`: Core registration request, Logistics/Workflow stock-contract blocker and downstream Quality/Service dependencies.

## Verification

- Earlier Java 25 standalone verification after merge `1206b6d`: 49 tests; 1262/1289 lines (97.9%) and 617/722 branches (85.5%).
- Earlier Manufacturing Java 25 verification for the BOM editor continuation: 64 tests passed (0 failures/errors/skips); JAR/Javadocs generated, 1627/1679 lines (96.9%) and 807/938 branches (86.0%). All 29 module/test migrations applied.
- Latest Manufacturing command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" PATH="$(/usr/libexec/java_home -v 25)/bin:$PATH" ./mvnw -B -f erp-manufacturing/pom.xml -Dmaven.repo.local=/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/junie-session-261212-000453-1brd/m2 clean verify javadoc:javadoc` — PASS; 68 tests, 0 failures/errors/skips; 1723/1775 lines (97.1%) and 852/980 branches (86.9%); JAR/Javadocs generated and all 29 migrations applied. SchedulingController has 94/96 lines and 42/42 branches covered.
- Refreshed Service prerequisite command after master merge: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" PATH="$(/usr/libexec/java_home -v 25)/bin:$PATH" ./mvnw -B -Dmaven.repo.local=/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/junie-session-261212-000453-1brd/m2 -pl erp-foundation,erp-platform,erp-crm,erp-catalog,erp-inventory,erp-sales,erp-fulfillment -am install` — PASS; 10 reactor modules, 123 tests, 0 failures/errors/skips; latest public artifacts installed to the isolated repository.
- Earlier Java 27 verification after merge commit `4d82279` passed 45 tests and generated a report, but JaCoCo 0.8.14 logged unsupported class-file major 71 for JDK classes; this was resolved for current verification by explicitly running Java 25, without changing the pinned JaCoCo version.
- IntelliJ targeted build after the merge for the Manufacturing descriptor/configuration/controller and controller tests: PASS; no problems reported.
- IntelliJ build for `SchedulingController` and `ManufacturingControllerTest`: PASS, no problems. Inspections reported both files outside project content roots, so no lint results are claimed.
- After installing the current parent, Foundation, Platform and Catalog into `target/manufacturing-m2repo`, Foundation passed 4 tests and Catalog passed 13 tests (0 failures/errors/skips); Platform had no tests. All prerequisite artifacts installed successfully.
- IntelliJ builds for `JdbcRoutingService.java`, `RoutingServiceTest.java`, `RoutingContractsTest.java` and `RoutingRevision.java`: PASS; no problems reported.
- `./mvnw -f erp-quality/pom.xml clean verify javadoc:javadoc`: PASS; 6 tests, 0 failures/errors/skips; 100% line coverage (39/39), 100% branch coverage (50/50), no Javadoc warnings.
- Earlier Service Java 25 verification: 30 tests, 0 failures/errors/skips; 860/869 lines (99.0%) and 483/500 branches (96.6%).
- Latest prerequisite install, using a fresh isolated Maven repository: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" PATH="$(/usr/libexec/java_home -v 25)/bin:$PATH" ./mvnw -B -Dmaven.repo.local=/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/junie-session-261212-000453-1brd/m2-service-dispatch -pl erp-foundation,erp-platform,erp-crm,erp-catalog,erp-inventory,erp-sales,erp-fulfillment -am install` — PASS; 10 reactor modules, 123 tests, 0 failures/errors/skips.
- Latest Service command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" PATH="$(/usr/libexec/java_home -v 25)/bin:$PATH" ./mvnw -B -f erp-service/pom.xml -Dmaven.repo.local=/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/junie-session-261212-000453-1brd/m2-service-dispatch clean verify javadoc:javadoc` — PASS; 41 tests, 0 failures/errors/skips; 1078/1095 lines (98.4%) and 644/680 branches (94.7%); JAR/Javadocs generated without Javadoc warnings; fresh H2 applied `V16001`–`V16003`. Maven warned about deprecated `sun.misc.Unsafe` and Mockito/Byte Buddy dynamic agent attachment.
- IDE targeted build of dispatch APIs and tests: PASS, no problems. IDE inspections were not run.
- Root reactor, canonical-app launch/navigation, canonical security/CSRF behavior and end-to-end production/Inventory/Quality/Service checks remain unverified because Core has not registered these modules; isolated tests used public API doubles for upstream reads and rendered module-owned pages.
- Current `erp-app` Flyway locations omit Manufacturing and Service; architecture lists registered migrations through `V22001`, above Manufacturing `V14001`–`V14999` and Service `V16001`–`V16999`. Core/Integration must coordinate discovery/order for Service `V16001`–`V16003` and verify fresh and prior-revision upgrades; do not enable out-of-order discovery, rewrite migrations, baseline or repair as a workaround.
- Live MRP integration is also blocked: `InventoryBalance` has no quarantine disposition, and `PurchaseOrder`/`PurchaseOrderLine` expose no supplier-confirmed availability date. `SupplierCatalogItem.leadDays` is an estimate, not dated confirmed supply; Manufacturing only supports pure caller-supplied snapshots.
- After local master sync `2b436ee` (including `origin/master` `141217c` and the existing owner merge of Manufacturing), standalone verification passed on the updated feature branch; the app registration gap remains.

## Blockers and next actions

1. Core: register `erp-manufacturing`, `erp-quality` and `erp-service` in root/app POMs, app `module-info.java`, composition, Flyway paths and startup boundary checks; add canonical navigation for `/manufacturing/boms`, `/manufacturing/schedule`, `/manufacturing/work-orders`, `/service/assets` and `/service/tickets`, then verify root-app CSRF/role behavior. No Core-owned files were changed here.
2. Core/Integration: publish a deterministic migration discovery and upgrade plan for Manufacturing `V14001`–`V14003` and Service `V16001`–`V16003` against the existing database head; verify both fresh and prior-revision upgrades without enabling `outOfOrder`, baseline, repair or rewriting applied migrations.
3. Inventory/Quality/Logistics and Procurement: publish accepted usable-stock snapshots that prove quarantine/expiry exclusion and entity-scoped outstanding PO lines with supplier-confirmed availability dates. Define reservation/issue/rollback ownership before production effects; `docs/agents/manufacturing/contracts.md` records exact MRP data gaps and required tests.
4. Continue Manufacturing: draft work orders persist with immutable BOM lineage, and module-owned BOM revision/explosion, scheduling/configuration and work-order pages are tested. Canonical app registration/navigation and release/start/completion remain unfinished. BOM-to-MRP, cost variance and schedule previews still use caller-supplied supply, policy, actual-cost and capacity snapshots. Logistics/Workflow acceptance is needed before component reservation/issue, WIP and finished receipt; Inventory/Accounting own physical and ledger posting.
5. Quality: pure sample-finding rules are implemented; owners must provide receipt/production/shipment genealogy and a general entity-scoped quarantine/release boundary that atomically excludes held stock. Keep Fulfillment's existing returned-goods inspection separate; do not claim general incoming/in-process/final inspection, CAPA or recall without the contracts.
6. Service: installed-asset and diagnostic-ticket workflows are implemented in `f3e887d`; the non-persisting estimate and dispatch eligibility previews are standalone-verified (`fe205fe`). Asset contract proposal is `d17efae` and ticket/dispatch proposals remain PROPOSED. Core must register the module and coordinate `V16001`–`V16003` discovery before integrated use. Authoritative Workforce roster reads and persisted dispatch, parts reserve/consume/rollback, repair returns, persisted quotes/customer approval and billing remain incomplete; chargeable billing remains Finance/Workflow-owned.