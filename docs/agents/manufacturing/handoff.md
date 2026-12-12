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
- Latest master-sync merge commit: `1206b6d`, second parent `origin/master` `4326cf6`.
- Latest Manufacturing verification used Amazon Corretto `25.0.4.1`, not the active Java 27 default.
- `feature/manufacturing` is the assigned worktree branch. The current master sync included Logistics/Integration documentation and Fulfillment/Procurement changes only; no Manufacturing source files changed. The earlier routing checkpoint was pushed with local HEAD matching its remote tip.
- `docs/agents/manufacturing/contracts.md` is a PROPOSED contract, not an accepted or merged cross-module API.
- Module migration range reserved by spec 14: `V14001`–`V14999`; `V14001__manufacturing_bom_revisions.sql` and `V14002__manufacturing_routings_and_work_centers.sql` are implemented.

## Available and requested contracts

- Manufacturing retains the pure, side-effect-free BOM calculator and now also exposes an entity-scoped persisted BOM service. The adapter uses Catalog public SKU/unit reads and Platform entity/audit APIs, owns only manufacturing BOM tables, and is implemented locally but remains PROPOSED for cross-module consumption until reviewed and registered.
- `RoutingService` now persists entity-scoped work centers and effective-dated routing revisions, validates active Catalog SKUs and same-entity centers, writes Platform audit events transactionally, and resolves routes for a non-reserving schedule preview. Its cross-module proposal remains PROPOSED until owner review and Core registration; capacity and commitment snapshots are still caller inputs.
- The implemented `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan` consumes explicit caller-built snapshots and creates deterministic preview suggestions only. `BomMrpPlanner.plan(BomMrpPlanRequest) -> BomMrpPlan` now explodes planned finished output and nets all level component requirements using the same snapshots and MRP policies; both pure API proposals remain PROPOSED pending owner review.
- `CapacityScheduler.schedule(CapacityPlanRequest) -> CapacityPlan` is implemented as a date-level preview against the proposed contract; no capacity reservation or work-order persistence occurs.
- The pure `WorkOrderLifecycle.transition(WorkOrderState, WorkOrderCommand) -> WorkOrderState` rule is proposed in `contracts.md`; it does not reserve, issue, receive or post stock.
- `ProductionCostCalculator.calculate(ProductionCostRequest) -> ProductionCostReport` is an additional pure, non-posting proposal in `contracts.md`; it reconciles reported good/scrap/planned quantity and exact material/labor/overhead standard variance using Foundation `Money`/`Quantity`. Actual cost snapshots remain caller-supplied and rework/WIP allocation is not included.
- `erp-quality` and `erp-service` implement the proposed sample-finding, warranty-eligibility and business-time SLA rules as isolated modules. They do not claim quarantine/release, traceability, ticket persistence, parts consumption or billing.
- Catalog is already registered and exposes `CatalogService.sku(Actor, long, long)`, `unit(Actor, long, String)` and `convertQuantity(Actor, long, BigDecimal, String, String)`. Conversion rounds to six decimal places `HALF_UP`. BOM persistence validates active same-entity SKUs and base units through those APIs; no Catalog tables are queried directly.
- Inventory owns quantities, reservations and FIFO cost layers. Its `fulfillReservation` consumes a whole reservation; it does not provide the accepted partial work-order issue and rollback boundary. Request Logistics to publish/accept that contract before Manufacturing stock effects are implemented.
- Procurement's `recordReceipt` records supplier receipt documents but does not post Inventory stock. MRP output must remain a preview until a separately accepted orchestration flow exists.
- Request Core registration of the new module in root `pom.xml`, `erp-app/pom.xml`, app `module-info.java`, application composition/navigation and named-module startup boundary verification. No Core-owned file was changed.

## Rule and test trace

- `MFG-BOM-01` revision selection/effectivity, `MFG-BOM-02` nested explosion and path totals, `MFG-BOM-03` cycle rejection, `MFG-BOM-04` supplied-unit validation and immutable inputs, and `MFG-BOM-05` scrap precision/purchased leaves are mapped to named tests in `erp-manufacturing/README.md`.
- A two-unit finished-good example was verified: 4 intermediate assemblies, 10 KG raw material and 6 fasteners, with path lineage and gross-up for 25% expected scrap.
- `MFG-ROUTE-01` setup/run load, `MFG-ROUTE-02` date-level precedence, `MFG-ROUTE-03` capacity conflicts/rollback, and `MFG-ROUTE-04` route/calendar validation are mapped to tests in the module README.
- `MFG-WO-01` allowed/terminal work-order state transitions and duplicate-completion rejection are mapped to `WorkOrderLifecycleTest`.
- `MFG-MRP-BOM-01` multilevel BOM explosion feeding dated MRP demand, lot netting, source-reference stability, cycle/date/policy rejection and reproducibility are mapped to `BomMrpPlannerTest`.
- `MFG-COST-01` good/scrap/unreported output conservation, category cost comparison, currency checks and exact favorable/unfavorable variance are mapped to `ProductionCostCalculatorTest`.
- `MFG-BOM-INT-001` persistence/retry/audit/entity ownership, `MFG-BOM-INT-002` Catalog-backed multilevel explosion/cycle, `MFG-BOM-PERSIST-03` Catalog/unit/search/effectivity validation, and `MFG-BOM-PERSIST-04` partial-write transaction rollback are mapped to `BomRevisionServiceTest`.
- `MFG-ROUTE-PERSIST-01` work-center/routing persistence and inclusive effectivity, `MFG-ROUTE-PERSIST-02` exact retry/duplicate/overlap, `MFG-ROUTE-PERSIST-03` Catalog/center ownership and bounded search, `MFG-ROUTE-PERSIST-04` persisted-route scheduling preview, `MFG-ROUTE-ROLLBACK-01` transaction rollback, and `MFG-ROUTE-CONTRACT-01` value-object validation are mapped to `RoutingServiceTest` and `RoutingContractsTest`.
- `QLT-SAMPLE-01` effective sample/full census, `QLT-SAMPLE-02` partial/acceptance state and `QLT-SAMPLE-03` rejection/input validation are mapped to Quality tests and README.
- `SRV-WARRANTY-01` inclusive coverage/expiry, `SRV-WARRANTY-02` exclusions/ownership, `SRV-SLA-01` business calendar arithmetic and `SRV-SLA-02` exact boundary are mapped to Service tests and README.
- After merge commit `4d82279`, local parent, Foundation, Platform and Catalog prerequisites were installed to `target/manufacturing-m2repo`; `./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed: 45 tests, 0 failures/errors/skips; 1190/1215 lines (97.9%) and 593/692 branches (85.7%); Javadocs generated without warnings. JaCoCo 0.8.14 logged unsupported class-file major 71 for JDK classes but generated the module report; Maven also warned about Unsafe/reflection and a missing template directory. Foundation prerequisite installation passed 4 tests; Platform and Catalog installs succeeded.
- Post-sync standalone Java 25 verification after merge `1206b6d` and installation of the parent, Foundation, Platform and Catalog into `target/manufacturing-m2repo`: `export JAVA_HOME=$(/usr/libexec/java_home -v 25); export PATH="$JAVA_HOME/bin:$PATH"; ./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed 49 tests, 0 failures/errors/skips; JaCoCo 0.8.14 analyzed 58 classes with 1262/1289 lines (97.9%) and 617/722 branches (85.5%), and no unsupported-class errors. JAR and Javadocs were generated. Maven logged Unsafe/reflection, missing-template-directory and Mockito/Byte Buddy agent-attachment warnings. The six-file IntelliJ build passed; lint could not analyze these paths outside project content roots. Root reactor, canonical app and end-to-end integrations remain unverified because Manufacturing is unregistered.

## Remaining work and owners

- Manufacturing: effective-dated BOM/routing persistence and Catalog-backed BOM explosion are implemented with audit, idempotency, entity isolation and rollback tests. The new BOM-to-MRP pipeline remains pure and caller-supplied; routing capacity/calendar snapshots are also caller inputs. There is no persisted work order, live page, or stock/accounting effect. Core must register the module before canonical-app use. Logistics/Workflow acceptance is required before component reservation/issue, WIP, finished receipt or cost posting; rework allocation and posting remain Inventory/Accounting/Workflow concerns.
- Quality: pure sampling is implemented. Needs actual Inventory receipt, manufacturing batch/serial and Fulfillment shipment lineage before persistent quarantine, release, CAPA and recall behavior can be implemented safely. Own migration range is `V15001`–`V15999`.
- Service: pure warranty/SLA rules are implemented. Needs approved CRM, Fulfillment and Inventory references/reservation-consumption behavior, plus receivables or Workflow billing contract; no competing invoice generator will be created. Own migration range is `V16001`–`V16999`.
- Do not claim the multilevel scenario as full end-to-end production: BOM revisions persist in isolated module tests, but there is no registered-app page, real stock movement/cost posting, Quality trace, Service lifecycle or canonical-app launch for this new module.

## Persisted BOM revision checkpoint

- `BomRevisionService` now persists effective-dated headers and component rows in `V14001`, through `JdbcBomRevisionService` and explicit Spring configuration. It validates Catalog ownership/lifecycle/base units, requires administrator writes, supports exact idempotent retries and bounded searches, and appends Platform audit history transactionally.
- `BomRevisionServiceTest` verifies persisted reload, changed retry rejection, inclusive selection/overlap, Catalog-backed nested explosion and cycles, entity/role access, literal search and database-failure rollback after a prior line write. Full module verification: 37/37 tests passed; the API Javadocs are complete.
- `V14001` remains in the reserved `V14001`–`V14999` range. Core/Integration must coordinate migration discovery/order and verify both a clean integration database and upgrade from the previous integration revision; this isolated test only applies Platform, Catalog and Manufacturing migrations together.
- Core handoff remains necessary for reactor/app/JPMS registration, startup boundary verification, and navigation before any live page or canonical-app claim. Logistics/Workflow acceptance is still required before component reservation, issue, WIP, finished receipt, or cost posting.

## Persisted routing and work-center checkpoint

- `RoutingService` and `JdbcRoutingService` persist entity-owned work centers and append-only effective-dated route revisions in `V14002`; Catalog base units and active SKU references are resolved through public Catalog APIs, and center ownership is verified before writes or scheduling.
- Exact request-key retries return the stored route only for identical content. Duplicate route codes, overlapping inclusive date ranges, invalid Catalog/center references, cross-entity reads and unauthorized mutations fail. Audit events share the write transaction.
- `RoutingService.previewSchedule` selects the route on the caller's explicit date and delegates to `CapacityScheduler` using supplied capacity/commitment snapshots; it writes neither schedules nor reservations. The five integration and three contract tests pass, including deterministic two-stage scheduling and rollback when the second operation insert fails.
- Full isolated-module verification after merge commit `4d82279`: 45 tests passed; 97.9% line and 85.7% branch coverage; Javadocs clean. JaCoCo logs Java class-file compatibility errors for JDK classes, and root reactor/canonical-app migration ordering remains unverified.
- The synchronized master commits changed no Manufacturing code; the full clean verify/Javadoc command was rerun after the merge.

## Combined BOM-to-MRP preview checkpoint

- `BomMrpPlanner.plan(BomMrpPlanRequest) -> BomMrpPlan` is implemented in commit `6fa37e9`. It preserves a breakdown for each stable production reference, explodes effective BOM snapshots on the explicit component-required date, and feeds SKU-sorted totals into the existing MRP planner with deterministic `<production reference>/SKU-<sku id>` source references.
- Intermediate MAKE assemblies and their descendants both remain dated MRP demands; MRP policies, caller-filtered supply snapshots and lot-size rules determine the preview. The API creates no work orders or purchase orders, queries/reserves stock, schedules capacity, or posts effects.
- `MFG-MRP-BOM-01` tests verify the two-level BOM/scrap case (4 subassemblies, 6 fasteners, 10 KG raw), usable-on-hand netting, MAKE/BUY suggestions, shared-SKU source references, repeated-run determinism, cycles, missing policies, dates and defensive copies.
- Corretto 25.0.4.1 standalone `clean verify javadoc:javadoc` after merge `1206b6d`: 49 tests passed; line coverage 97.9%, branch coverage 85.5%; no JaCoCo unsupported class warnings. The contract is PROPOSED and module remains unregistered; no E2E or UI claim is made.