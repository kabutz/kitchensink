# Agent 06 — Manufacturing, Quality and Service handoff

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/manufacturing` / `/Users/heinz/git/kitchensink-manufacturing`.
- Routing contract proposal checkpoint: `8f6e792`.
- Persisted routing implementation commit: `b25bc2a`.
- Persisted BOM implementation commit: `f70e919`.
- Implementation commit: `e519393` (`feat(manufacturing): add pure BOM explosion`).
- MRP contract proposal commit: `5c94567`; verified MRP implementation commit: `50c510e`.
- Capacity schedule contract proposal commit: `ee3ff6e`; verified implementation commit: `e9dafbd`.
- Quality/Service pure-rule contract proposal commit: `5114d12`; verified implementation commit: `11ef323`.
- Work-order transition rule proposal commit: `3a62f3a`; verified implementation commit: `548154b`.
- Production cost preview implementation and proposed contract commit: `5b3f476`.
- BOM-to-MRP continuation base: `695ebfe`; implementation commit: `6fa37e9`.
- Draft-work-order proposal base: `5f66701`; persisted implementation commit: `ae37fc8`; page implementation commit: `a8347ac`.
- Latest master synchronization: merge commit `2b436ee`, second parent `e2cf95d` (local `master`, containing `origin/master` `141217c`); no commits behind `origin/master`.
- Latest Manufacturing verification used Amazon Corretto `25.0.4.1`, not the active Java 27 default.
- `feature/manufacturing` is the assigned worktree branch. Publish changes only to `origin/feature/manufacturing`, never master. The earlier routing checkpoint was pushed with local HEAD matching its remote tip.
- `docs/agents/manufacturing/contracts.md` is a PROPOSED contract, not an accepted or merged cross-module API.
- Module migration range reserved by spec 14: `V14001`–`V14999`; `V14001__manufacturing_bom_revisions.sql`, `V14002__manufacturing_routings_and_work_centers.sql` and `V14003__manufacturing_draft_work_orders.sql` are implemented.

## Available and requested contracts

- Manufacturing retains the pure, side-effect-free BOM calculator and now also exposes an entity-scoped persisted BOM service. The adapter uses Catalog public SKU/unit reads and Platform entity/audit APIs, owns only manufacturing BOM tables, and is implemented locally but remains PROPOSED for cross-module consumption until reviewed and registered.
- `RoutingService` now persists entity-scoped work centers and effective-dated routing revisions, validates active Catalog SKUs and same-entity centers, writes Platform audit events transactionally, and resolves routes for a non-reserving schedule preview. Its cross-module proposal remains PROPOSED until owner review and Core registration; capacity and commitment snapshots are still caller inputs.
- The implemented `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan` consumes explicit caller-built snapshots and creates deterministic preview suggestions only. `BomMrpPlanner.plan(BomMrpPlanRequest) -> BomMrpPlan` now explodes planned finished output and nets all level component requirements using the same snapshots and MRP policies; both pure API proposals remain PROPOSED pending owner review.
- `CapacityScheduler.schedule(CapacityPlanRequest) -> CapacityPlan` is implemented as a date-level preview against the proposed contract; no capacity reservation or work-order persistence occurs.
- The pure `WorkOrderLifecycle.transition(WorkOrderState, WorkOrderCommand) -> WorkOrderState` rule is proposed in `contracts.md`; it does not reserve, issue, receive or post stock.
- `ProductionCostCalculator.calculate(ProductionCostRequest) -> ProductionCostReport` is an additional pure, non-posting proposal in `contracts.md`; it reconciles reported good/scrap/planned quantity and exact material/labor/overhead standard variance using Foundation `Money`/`Quantity`. Actual cost snapshots remain caller-supplied and rework/WIP allocation is not included.
- `WorkOrderService` persists entity-scoped drafts from active Catalog SKUs and effective BOM revisions, snapshots path-level material lineage, supports exact idempotent creation retries and draft cancellation, and writes append-only state/audit history. The module-owned list/detail pages and draft/cancel routes are implemented and tested; its contract remains PROPOSED pending owner review/Core registration. Release/start/completion and stock effects are not implemented.
- `erp-quality` and `erp-service` implement the proposed sample-finding, warranty-eligibility and business-time SLA rules as isolated modules. They do not claim quarantine/release, traceability, ticket persistence, parts consumption or billing.
- Catalog is already registered and exposes `CatalogService.sku(Actor, long, long)`, `unit(Actor, long, String)` and `convertQuantity(Actor, long, BigDecimal, String, String)`. Conversion rounds to six decimal places `HALF_UP`. BOM persistence validates active same-entity SKUs and base units through those APIs; no Catalog tables are queried directly.
- Inventory owns quantities, reservations and FIFO cost layers. Its `fulfillReservation` consumes a whole reservation; it does not provide the accepted partial work-order issue and rollback boundary. Request Logistics to publish/accept that contract before Manufacturing stock effects are implemented.
- Procurement's `recordReceipt` records supplier receipt documents but does not post Inventory stock. MRP output must remain a preview until a separately accepted orchestration flow exists.
- Request Core registration of `erp-manufacturing` in root `pom.xml`, `erp-app/pom.xml`, app `module-info.java`, application composition, `spring.flyway.locations` and named-module startup boundary verification; add canonical navigation to `/manufacturing/work-orders` and verify the app's role/CSRF behavior. No Core-owned file was changed.
- Migration blocker: the merged app's explicit Flyway location list omits Manufacturing, while `docs/module-dependencies.md` lists registered migrations through `V22001`; Manufacturing's reserved `V14001`–`V14999` versions are earlier. Core/Integration must coordinate deterministic discovery and verify fresh and prior-revision upgrades; do not enable out-of-order discovery, rewrite applied migrations, baseline or repair to hide the ordering gap.
- Live MRP snapshot blocker: `InventoryService.searchStock` returns `InventoryBalance.available` without an inspection/quarantine disposition; `PurchaseOrder` and `PurchaseOrderLine` expose no supplier-confirmed availability date. `SupplierCatalogItem.leadDays` is only an estimate. Request public owner contracts for quarantine/expiry-safe available quantities and dated outstanding confirmed PO lines before adding an MRP adapter; details and required tests are in `contracts.md`.

## Rule and test trace

- `MFG-BOM-01` revision selection/effectivity, `MFG-BOM-02` nested explosion and path totals, `MFG-BOM-03` cycle rejection, `MFG-BOM-04` supplied-unit validation and immutable inputs, and `MFG-BOM-05` scrap precision/purchased leaves are mapped to named tests in `erp-manufacturing/README.md`.
- A two-unit finished-good example was verified: 4 intermediate assemblies, 10 KG raw material and 6 fasteners, with path lineage and gross-up for 25% expected scrap.
- `MFG-ROUTE-01` setup/run load, `MFG-ROUTE-02` date-level precedence, `MFG-ROUTE-03` capacity conflicts/rollback, and `MFG-ROUTE-04` route/calendar validation are mapped to tests in the module README.
- `MFG-WO-01` allowed/terminal work-order state transitions and duplicate-completion rejection are mapped to `WorkOrderLifecycleTest`.
- `MFG-WO-PERSIST-01`–`04` and `MFG-WO-CONTRACT-01` cover multilevel persisted lineage, idempotency/conflicts, cancellation, entity/role scope, literal paging, deterministic timestamps, overflow rejection, rollback, and public immutable-value validation in `WorkOrderServiceTest` and `WorkOrderContractsTest`.
- `MFG-WO-UI-01`–`02` verify module list/detail rendering, viewer/admin controls, route errors, persisted draft submission, cancellation and blank-reason rejection in `ManufacturingControllerTest`.
- `MFG-MRP-BOM-01` multilevel BOM explosion feeding dated MRP demand, lot netting, source-reference stability, cycle/date/policy rejection and reproducibility are mapped to `BomMrpPlannerTest`.
- `MFG-COST-01` good/scrap/unreported output conservation, category cost comparison, currency checks and exact favorable/unfavorable variance are mapped to `ProductionCostCalculatorTest`.
- `MFG-BOM-INT-001` persistence/retry/audit/entity ownership, `MFG-BOM-INT-002` Catalog-backed multilevel explosion/cycle, `MFG-BOM-PERSIST-03` Catalog/unit/search/effectivity validation, and `MFG-BOM-PERSIST-04` partial-write transaction rollback are mapped to `BomRevisionServiceTest`.
- `MFG-ROUTE-PERSIST-01` work-center/routing persistence and inclusive effectivity, `MFG-ROUTE-PERSIST-02` exact retry/duplicate/overlap, `MFG-ROUTE-PERSIST-03` Catalog/center ownership and bounded search, `MFG-ROUTE-PERSIST-04` persisted-route scheduling preview, `MFG-ROUTE-ROLLBACK-01` transaction rollback, and `MFG-ROUTE-CONTRACT-01` value-object validation are mapped to `RoutingServiceTest` and `RoutingContractsTest`.
- `QLT-SAMPLE-01` effective sample/full census, `QLT-SAMPLE-02` partial/acceptance state and `QLT-SAMPLE-03` rejection/input validation are mapped to Quality tests and README.
- `SRV-WARRANTY-01` inclusive coverage/expiry, `SRV-WARRANTY-02` exclusions/ownership, `SRV-SLA-01` business calendar arithmetic and `SRV-SLA-02` exact boundary are mapped to Service tests and README.
- After merge commit `4d82279`, local parent, Foundation, Platform and Catalog prerequisites were installed to `target/manufacturing-m2repo`; `./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed: 45 tests, 0 failures/errors/skips; 1190/1215 lines (97.9%) and 593/692 branches (85.7%); Javadocs generated without warnings. JaCoCo 0.8.14 logged unsupported class-file major 71 for JDK classes but generated the module report; Maven also warned about Unsafe/reflection and a missing template directory. Foundation prerequisite installation passed 4 tests; Platform and Catalog installs succeeded.
- Latest Corretto 25 standalone verification after master sync `2b436ee`, using the isolated repository `target/manufacturing-m2repo`: `export JAVA_HOME=$(/usr/libexec/java_home -v 25); export PATH="$JAVA_HOME/bin:$PATH"; ./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed 62 tests, 0 failures/errors/skips; JaCoCo 0.8.14 reports 68 class rows with 1575/1616 lines (97.5%) and 797/922 branches (86.4%). JAR and Javadocs were generated; all 29 migrations applied in Spring tests. Maven logged Unsafe/reflection, missing-template-directory and Mockito/Byte Buddy agent-attachment warnings. The targeted IntelliJ build passed with no problems. Root reactor, canonical-app navigation/security and end-to-end production/inventory integrations remain unverified because Manufacturing is unregistered.

## Remaining work and owners

- Manufacturing: effective-dated BOM/routing and draft work-order persistence are implemented with Catalog/Platform APIs, audit, idempotency, entity isolation and rollback tests. Module-owned work-order list/detail pages are implemented; Core must register the module, expose its Flyway path, add canonical navigation and verify root-app roles/CSRF before app use. Work-order release/start/completion and production effects are not implemented. BOM-to-MRP and cost/capacity previews still consume caller-supplied snapshots; Inventory quarantine disposition and Procurement's supplier-confirmed delivery dates are missing from current read APIs. Logistics/Workflow acceptance is required before component reservation/issue, WIP, finished receipt or cost posting; rework allocation and posting remain Inventory/Accounting/Workflow concerns.
- Quality: pure sampling is implemented. Needs actual Inventory receipt, manufacturing batch/serial and Fulfillment shipment lineage before persistent quarantine, release, CAPA and recall behavior can be implemented safely. Own migration range is `V15001`–`V15999`.
- Service: pure warranty/SLA rules are implemented. Needs approved CRM, Fulfillment and Inventory references/reservation-consumption behavior, plus receivables or Workflow billing contract; no competing invoice generator will be created. Own migration range is `V16001`–`V16999`.
- Do not claim the multilevel scenario as full end-to-end production: BOM revisions and draft work-order lineage persist in isolated module tests and module-owned pages render, but there is no canonical-app route/navigation, real stock movement/cost posting, Quality trace, Service lifecycle or canonical-app launch for this module.

## Persisted BOM revision checkpoint

- `BomRevisionService` now persists effective-dated headers and component rows in `V14001`, through `JdbcBomRevisionService` and explicit Spring configuration. It validates Catalog ownership/lifecycle/base units, requires administrator writes, supports exact idempotent retries and bounded searches, and appends Platform audit history transactionally.
- `BomRevisionServiceTest` verifies persisted reload, changed retry rejection, inclusive selection/overlap, Catalog-backed nested explosion and cycles, entity/role access, literal search and database-failure rollback after a prior line write. Full module verification: 37/37 tests passed; the API Javadocs are complete.
- `V14001`–`V14003` remain in the reserved `V14001`–`V14999` range. Core/Integration must coordinate migration discovery/order and verify both a clean integration database and upgrade from the previous integration revision; this isolated test only applies Platform, Catalog and Manufacturing migrations together.
- Core handoff remains necessary for reactor/app/JPMS/Flyway registration, migration ordering, startup boundary verification, canonical navigation and security/CSRF validation before any integrated-app claim. Logistics/Workflow acceptance is still required before component reservation, issue, WIP, finished receipt, or cost posting.

## Persisted routing and work-center checkpoint

- `RoutingService` and `JdbcRoutingService` persist entity-owned work centers and append-only effective-dated route revisions in `V14002`; Catalog base units and active SKU references are resolved through public Catalog APIs, and center ownership is verified before writes or scheduling.
- Exact request-key retries return the stored route only for identical content. Duplicate route codes, overlapping inclusive date ranges, invalid Catalog/center references, cross-entity reads and unauthorized mutations fail. Audit events share the write transaction.
- `RoutingService.previewSchedule` selects the route on the caller's explicit date and delegates to `CapacityScheduler` using supplied capacity/commitment snapshots; it writes neither schedules nor reservations. The five integration and three contract tests pass, including deterministic two-stage scheduling and rollback when the second operation insert fails.
- Full isolated-module verification after merge commit `4d82279`: 45 tests passed; 97.9% line and 85.7% branch coverage; Javadocs clean. JaCoCo logs Java class-file compatibility errors for JDK classes, and root reactor/canonical-app migration ordering remains unverified.
- The owner merge `141217c` added Manufacturing source to master, but root/app dependencies, JPMS and Flyway locations remain absent. The local master sync `2b436ee` was followed by a full clean verify/Javadoc run; the integrated app remains unverified.

## Combined BOM-to-MRP preview checkpoint

- `BomMrpPlanner.plan(BomMrpPlanRequest) -> BomMrpPlan` is implemented in commit `6fa37e9`. It preserves a breakdown for each stable production reference, explodes effective BOM snapshots on the explicit component-required date, and feeds SKU-sorted totals into the existing MRP planner with deterministic `<production reference>/SKU-<sku id>` source references.
- Intermediate MAKE assemblies and their descendants both remain dated MRP demands; MRP policies, caller-filtered supply snapshots and lot-size rules determine the preview. The API creates no work orders or purchase orders, queries/reserves stock, schedules capacity, or posts effects.
- `MFG-MRP-BOM-01` tests verify the two-level BOM/scrap case (4 subassemblies, 6 fasteners, 10 KG raw), usable-on-hand netting, MAKE/BUY suggestions, shared-SKU source references, repeated-run determinism, cycles, missing policies, dates and defensive copies.
- Corretto 25.0.4.1 standalone `clean verify javadoc:javadoc` after merge `1206b6d`: 49 tests passed; line coverage 97.9%, branch coverage 85.5%; no JaCoCo unsupported class warnings. The contract is PROPOSED and module remains unregistered; no canonical-app or end-to-end claim is made.