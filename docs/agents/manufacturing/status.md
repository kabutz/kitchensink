# Agent 06 — Manufacturing, Quality and Service status

AI-generated educational example. Not production software.

## Current continuation

- Verified baseline: `4f726b4` on `feature/manufacturing`; local feature, remote feature and `origin/master` were aligned before this documentation change.
- Service source review found usable read-only serial lineage in `FulfillmentService.shipmentStockEffects` and `InventoryService.traceBatch`; the older blocker stating that no serial-to-shipment link exists is superseded.
- `docs/agents/manufacturing/service-asset-contract.md` proposes a delivered-shipment-based installed-asset slice. It is PROPOSED; Service still contains only pure warranty/SLA code and no asset persistence has been implemented in this checkpoint.
- Catalog does not publish warranty terms. The proposed registration records operator-entered dates and a required evidence reference; no term is fabricated.

## Checkpoint

- Branch: `feature/manufacturing`
- Manufacturing draft-work-order contract proposal base: `5f66701`; persisted implementation commit: `ae37fc8`; page implementation commit: `a8347ac`.
- Latest master synchronization: merge commit `2b436ee`, second parent `e2cf95d` (local `master`, containing `origin/master` `141217c`); no commits behind `origin/master`.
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
- Master contains Manufacturing source from the owner merge `141217c` plus Core demo-data, Finance, Operations, UI, Workforce and QA updates. Root/app POMs, app JPMS and Flyway properties still omit Manufacturing.
- The persisted draft-work-order commit is `ae37fc8`; page commit `a8347ac` and master sync `2b436ee` are on the assigned branch. Publish only to `origin/feature/manufacturing`.
- The module remains unregistered in the root Maven reactor and canonical application.

## Module inventory

| Module | State | Evidence and remaining work |
| --- | --- | --- |
| Manufacturing | PARTIAL | Provides pure BOM explosion, combined BOM-to-MRP planning, MRP netting, capacity scheduling, work-order transition and cost-preview rules; entity-scoped BOM revisions (`V14001`), routings/work centers (`V14002`) and draft work orders (`V14003`) use Catalog and Platform APIs. Drafts snapshot active finished SKUs and immutable multilevel BOM paths; create/cancel audit, idempotency, entity/role access, bounded search, rollback and validation are tested. Module-owned list/detail pages are tested but await Core root/app registration and navigation; release/start/completion, Inventory/Accounting effects and production genealogy remain unimplemented. |
| Quality | PARTIAL | Standalone `erp-quality` implements deterministic sample-size and cumulative finding rules. Inventory receipt/stock APIs have no general quarantine dimension; Fulfillment inspection/quarantine is specific to returned goods, and Manufacturing has no released production batch/serial lineage. Persistent inspection, release, recall and UI remain blocked on source and stock-boundary contracts. |
| Service | PARTIAL | Standalone `erp-service` implements inclusive warranty eligibility and business-hours SLA calculation. Current public Fulfillment stock-effect reads map a confirmed shipment to exact serial, Sales line, SKU and Inventory movement; Inventory trace reads can check whether that issue remains the latest physical event. Asset persistence is not implemented yet; Catalog still has no warranty term, and ticket, parts rollback, billing and UI workflows remain incomplete. |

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
- `erp-quality`: isolated named module, `InspectionSamplingCalculator`, tests and rule/blocker guide.
- `erp-service`: isolated named module, warranty/SLA calculators, tests and integration blocker guide.
- `erp-manufacturing/README.md`: current scope, formulas, rule/test matrix and limitations.
- `docs/agents/manufacturing/contracts.md`: pure BOM/MRP and persisted BOM/routing/work-order API semantics; cross-module acceptance remains PROPOSED.
- `docs/agents/manufacturing/handoff.md`: Core registration request, Logistics/Workflow stock-contract blocker and downstream Quality/Service dependencies.

## Verification

- Earlier Java 25 standalone verification after merge `1206b6d`: 49 tests; 1262/1289 lines (97.9%) and 617/722 branches (85.5%).
- Latest Java 25 standalone verification after merge `2b436ee`: `export JAVA_HOME=$(/usr/libexec/java_home -v 25); export PATH="$JAVA_HOME/bin:$PATH"; ./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed 62 tests (0 failures/errors/skips); JAR and Javadocs generated. JaCoCo report has 68 class rows: 1575/1616 lines (97.5%) and 797/922 branches (86.4%). All 29 migrations applied in Spring tests. Maven warnings: deprecated `sun.misc.Unsafe` use, Mockito/Byte Buddy agent attachment and a default Thymeleaf template directory that is not used by the namespaced test templates; no build errors.
- Earlier Java 27 verification after merge commit `4d82279` passed 45 tests and generated a report, but JaCoCo 0.8.14 logged unsupported class-file major 71 for JDK classes; this was resolved for current verification by explicitly running Java 25, without changing the pinned JaCoCo version.
- IntelliJ targeted build after the merge for the Manufacturing descriptor/configuration/controller and controller tests: PASS; no problems reported.
- After installing the current parent, Foundation, Platform and Catalog into `target/manufacturing-m2repo`, Foundation passed 4 tests and Catalog passed 13 tests (0 failures/errors/skips); Platform had no tests. All prerequisite artifacts installed successfully.
- IntelliJ builds for `JdbcRoutingService.java`, `RoutingServiceTest.java`, `RoutingContractsTest.java` and `RoutingRevision.java`: PASS; no problems reported.
- `./mvnw -f erp-quality/pom.xml clean verify javadoc:javadoc`: PASS; 6 tests, 0 failures/errors/skips; 100% line coverage (39/39), 100% branch coverage (50/50), no Javadoc warnings.
- `./mvnw -f erp-service/pom.xml clean verify javadoc:javadoc`: PASS; 9 tests, 0 failures/errors/skips; 100% line coverage (114/114), 98.1% branch coverage (102/104), no Javadoc warnings.
- IntelliJ inspections reported these files outside project content roots, so they were not analyzed there.
- Root reactor, canonical-app launch/navigation, canonical security/CSRF behavior and end-to-end production/Inventory/Quality checks remain unverified because Core has not registered this module; standalone Spring/MockMvc tests applied `V14001`–`V14003` with Platform and Catalog migrations and rendered the module-owned pages.
- Current `erp-app` Flyway locations omit Manufacturing; the architecture doc lists registered module migrations through `V22001`, above Manufacturing's reserved `V14001`–`V14999`. Existing-database upgrade handling is unresolved; do not enable out-of-order discovery, rewrite migrations, baseline or repair as a workaround.
- Live MRP integration is also blocked: `InventoryBalance` has no quarantine disposition, and `PurchaseOrder`/`PurchaseOrderLine` expose no supplier-confirmed availability date. `SupplierCatalogItem.leadDays` is an estimate, not dated confirmed supply; Manufacturing only supports pure caller-supplied snapshots.
- After local master sync `2b436ee` (including `origin/master` `141217c` and the existing owner merge of Manufacturing), standalone verification passed on the updated feature branch; the app registration gap remains.

## Blockers and next actions

1. Core: register `erp-manufacturing` in root/app POMs, app `module-info.java`, composition, Flyway paths and startup boundary check; add canonical navigation to `/manufacturing/work-orders` and verify root-app CSRF/role behavior. No Core-owned files were changed here.
2. Core/Integration: publish a deterministic migration discovery and upgrade plan for `V14001`–`V14003` against the existing database head; verify both fresh and prior-revision upgrades without enabling `outOfOrder`, baseline, repair or rewriting applied migrations.
3. Inventory/Quality/Logistics and Procurement: publish accepted usable-stock snapshots that prove quarantine/expiry exclusion and entity-scoped outstanding PO lines with supplier-confirmed availability dates. Define reservation/issue/rollback ownership before production effects; `docs/agents/manufacturing/contracts.md` records exact MRP data gaps and required tests.
4. Continue Manufacturing: draft work orders persist with immutable BOM lineage, and module-owned list/detail pages support draft creation/cancellation. Canonical app registration/navigation and release/start/completion remain unfinished. BOM-to-MRP, cost variance and schedule previews still use caller-supplied supply, policy, actual-cost and capacity snapshots. Logistics/Workflow acceptance is needed before component reservation/issue, WIP and finished receipt; Inventory/Accounting own physical and ledger posting.
5. Quality: pure sample-finding rules are implemented; owners must provide receipt/production/shipment genealogy and a general entity-scoped quarantine/release boundary that atomically excludes held stock. Keep Fulfillment's existing returned-goods inspection separate; do not claim general incoming/in-process/final inspection, CAPA or recall without the contracts.
6. Service: pure warranty/SLA rules are implemented; request serial-to-shipment lineage, an approved warranty term/date basis, and partial parts reserve/consume/rollback contracts before persisting installed equipment/tickets. Resolve Sales order accounts through CRM's public API; chargeable billing remains Finance/Workflow-owned.