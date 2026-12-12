# Agent 06 — Manufacturing, Quality and Service handoff

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/manufacturing` / `/Users/heinz/git/kitchensink-manufacturing`.
- Branch HEAD before this implementation checkpoint: `55e3af6e62ff05b9c7a47625e1f142493a5d3cd4`.
- Persisted BOM implementation commit: `f70e919`.
- Implementation commit: `e519393` (`feat(manufacturing): add pure BOM explosion`).
- MRP contract proposal commit: `5c94567`; verified MRP implementation commit: `50c510e`.
- Capacity schedule contract proposal commit: `ee3ff6e`; verified implementation commit: `e9dafbd`.
- Quality/Service pure-rule contract proposal commit: `5114d12`; verified implementation commit: `11ef323`.
- Work-order transition rule proposal commit: `3a62f3a`; verified implementation commit: `548154b`.
- Production cost preview implementation and proposed contract commit: `5b3f476`.
- Before this checkpoint, `feature/manufacturing` was 1 commit ahead of `origin/feature/manufacturing`; no synchronization with `master` has been performed.
- `docs/agents/manufacturing/contracts.md` is a PROPOSED contract, not an accepted or merged cross-module API.
- Module migration range reserved by spec 14: `V14001`–`V14999`; this checkpoint uses `V14001__manufacturing_bom_revisions.sql`.

## Available and requested contracts

- Manufacturing retains the pure, side-effect-free BOM calculator and now also exposes an entity-scoped persisted BOM service. The adapter uses Catalog public SKU/unit reads and Platform entity/audit APIs, owns only manufacturing BOM tables, and is implemented locally but remains PROPOSED for cross-module consumption until reviewed and registered.
- The implemented `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan` consumes explicit caller-built snapshots and creates deterministic preview suggestions only; its cross-module contract remains PROPOSED pending owner review.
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
- `MFG-COST-01` good/scrap/unreported output conservation, category cost comparison, currency checks and exact favorable/unfavorable variance are mapped to `ProductionCostCalculatorTest`.
- `MFG-BOM-INT-001` persistence/retry/audit/entity ownership, `MFG-BOM-INT-002` Catalog-backed multilevel explosion/cycle, `MFG-BOM-PERSIST-03` Catalog/unit/search/effectivity validation, and `MFG-BOM-PERSIST-04` partial-write transaction rollback are mapped to `BomRevisionServiceTest`.
- `QLT-SAMPLE-01` effective sample/full census, `QLT-SAMPLE-02` partial/acceptance state and `QLT-SAMPLE-03` rejection/input validation are mapped to Quality tests and README.
- `SRV-WARRANTY-01` inclusive coverage/expiry, `SRV-WARRANTY-02` exclusions/ownership, `SRV-SLA-01` business calendar arithmetic and `SRV-SLA-02` exact boundary are mapped to Service tests and README.
- Local parent, Foundation, Platform and Catalog prerequisites were installed to `target/manufacturing-m2repo`; `./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc -Dmaven.repo.local=target/manufacturing-m2repo` passed: 37 tests, 0 failures/errors/skips; 873/888 lines (98.3%) and 430/504 branches (85.3%); Javadocs generated without warnings. JaCoCo logged unsupported class-file major 71 while instrumenting JDK classes, but generated a report. Foundation prerequisite installation passed 4 tests; Platform and Catalog installs succeeded.

## Remaining work and owners

- Manufacturing: effective-dated BOM persistence and Catalog-backed explosion are implemented with audit, idempotency, entity isolation and rollback tests; MRP, routing/capacity, work-order transitions and cost variance remain pure previews. Core must register the module and add the canonical-app composition/page before end-to-end use. Logistics/Workflow acceptance is required before component reservation/issue, WIP, finished receipt or cost posting; rework allocation and posting remain Inventory/Accounting/Workflow concerns.
- Quality: pure sampling is implemented. Needs actual Inventory receipt, manufacturing batch/serial and Fulfillment shipment lineage before persistent quarantine, release, CAPA and recall behavior can be implemented safely. Own migration range is `V15001`–`V15999`.
- Service: pure warranty/SLA rules are implemented. Needs approved CRM, Fulfillment and Inventory references/reservation-consumption behavior, plus receivables or Workflow billing contract; no competing invoice generator will be created. Own migration range is `V16001`–`V16999`.
- Do not claim the multilevel scenario as full end-to-end production: BOM revisions persist in isolated module tests, but there is no registered-app page, real stock movement/cost posting, Quality trace, Service lifecycle or canonical-app launch for this new module.

## Persisted BOM revision checkpoint

- `BomRevisionService` now persists effective-dated headers and component rows in `V14001`, through `JdbcBomRevisionService` and explicit Spring configuration. It validates Catalog ownership/lifecycle/base units, requires administrator writes, supports exact idempotent retries and bounded searches, and appends Platform audit history transactionally.
- `BomRevisionServiceTest` verifies persisted reload, changed retry rejection, inclusive selection/overlap, Catalog-backed nested explosion and cycles, entity/role access, literal search and database-failure rollback after a prior line write. Full module verification: 37/37 tests passed; the API Javadocs are complete.
- `V14001` remains in the reserved `V14001`–`V14999` range. Core/Integration must coordinate migration discovery/order and verify both a clean integration database and upgrade from the previous integration revision; this isolated test only applies Platform, Catalog and Manufacturing migrations together.
- Core handoff remains necessary for reactor/app/JPMS registration, startup boundary verification, and navigation before any live page or canonical-app claim. Logistics/Workflow acceptance is still required before component reservation, issue, WIP, finished receipt, or cost posting.