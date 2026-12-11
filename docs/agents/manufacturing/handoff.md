# Agent 06 — Manufacturing, Quality and Service handoff

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/manufacturing` / `/Users/heinz/git/kitchensink-manufacturing`.
- Base commit: `ccc574e6d41cd924357aff7666d1fe26145f0355`.
- Implementation commit: `e519393` (`feat(manufacturing): add pure BOM explosion`).
- MRP contract proposal commit: `5c94567`; verified MRP implementation commit: `50c510e`.
- Capacity schedule contract proposal commit: `ee3ff6e`; verified implementation commit: `e9dafbd`.
- Quality/Service pure-rule contract proposal commit: `5114d12`; verified implementation commit: `11ef323`.
- Work-order transition rule proposal commit: `3a62f3a`; verified implementation commit: `548154b`.
- `docs/agents/manufacturing/contracts.md` is a PROPOSED contract, not an accepted or merged cross-module API.
- Module migration range reserved by spec 14: `V14001`–`V14999`; no Manufacturing migration has been created.

## Available and requested contracts

- Manufacturing's current public contract is a standalone, side-effect-free BOM explosion over caller-supplied Catalog SKU/base-unit and revision snapshots. Its API and exact semantics are documented in `contracts.md`; no persistence or Catalog adapter is implemented.
- The implemented `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan` consumes explicit caller-built snapshots and creates deterministic preview suggestions only; its cross-module contract remains PROPOSED pending owner review.
- `CapacityScheduler.schedule(CapacityPlanRequest) -> CapacityPlan` is implemented as a date-level preview against the proposed contract; no capacity reservation or work-order persistence occurs.
- The pure `WorkOrderLifecycle.transition(WorkOrderState, WorkOrderCommand) -> WorkOrderState` rule is proposed in `contracts.md`; it does not reserve, issue, receive or post stock.
- `erp-quality` and `erp-service` implement the proposed sample-finding, warranty-eligibility and business-time SLA rules as isolated modules. They do not claim quarantine/release, traceability, ticket persistence, parts consumption or billing.
- Catalog is already registered and exposes `CatalogService.sku(Actor, long, long)`, `unit(Actor, long, String)` and `convertQuantity(Actor, long, BigDecimal, String, String)`. Conversion rounds to six decimal places `HALF_UP`. A BOM persistence/editor slice must validate entity ownership and active Catalog SKUs through those APIs.
- Inventory owns quantities, reservations and FIFO cost layers. Its `fulfillReservation` consumes a whole reservation; it does not provide the accepted partial work-order issue and rollback boundary. Request Logistics to publish/accept that contract before Manufacturing stock effects are implemented.
- Procurement's `recordReceipt` records supplier receipt documents but does not post Inventory stock. MRP output must remain a preview until a separately accepted orchestration flow exists.
- Request Core registration of the new module in root `pom.xml`, `erp-app/pom.xml`, app `module-info.java`, application composition/navigation and named-module startup boundary verification. No Core-owned file was changed.

## Rule and test trace

- `MFG-BOM-01` revision selection/effectivity, `MFG-BOM-02` nested explosion and path totals, `MFG-BOM-03` cycle rejection, `MFG-BOM-04` supplied-unit validation and immutable inputs, and `MFG-BOM-05` scrap precision/purchased leaves are mapped to named tests in `erp-manufacturing/README.md`.
- A two-unit finished-good example was verified: 4 intermediate assemblies, 10 KG raw material and 6 fasteners, with path lineage and gross-up for 25% expected scrap.
- `MFG-ROUTE-01` setup/run load, `MFG-ROUTE-02` date-level precedence, `MFG-ROUTE-03` capacity conflicts/rollback, and `MFG-ROUTE-04` route/calendar validation are mapped to tests in the module README.
- `MFG-WO-01` allowed/terminal work-order state transitions and duplicate-completion rejection are mapped to `WorkOrderLifecycleTest`.
- `QLT-SAMPLE-01` effective sample/full census, `QLT-SAMPLE-02` partial/acceptance state and `QLT-SAMPLE-03` rejection/input validation are mapped to Quality tests and README.
- `SRV-WARRANTY-01` inclusive coverage/expiry, `SRV-WARRANTY-02` exclusions/ownership, `SRV-SLA-01` business calendar arithmetic and `SRV-SLA-02` exact boundary are mapped to Service tests and README.
- `./mvnw -f erp-manufacturing/pom.xml clean verify javadoc:javadoc` passed: 23 tests, 0 failures/errors/skips; 568/572 lines (99.3%) and 290/316 branches (91.8%); Javadoc generated without warnings.

## Remaining work and owners

- Manufacturing: BOM, MRP, routing/capacity and descriptive work-order transition rules are deterministic calculations. Next work is effective BOM/routing persistence and a real page/work-order lifecycle after Core registration and accepted Catalog/Logistics/Workflow contracts. Integrate stock only after Logistics/Workflow acceptance; cost, WIP and finished-goods posting remain with Inventory/Accounting/Workflow ownership.
- Quality: pure sampling is implemented. Needs actual Inventory receipt, manufacturing batch/serial and Fulfillment shipment lineage before persistent quarantine, release, CAPA and recall behavior can be implemented safely. Own migration range is `V15001`–`V15999`.
- Service: pure warranty/SLA rules are implemented. Needs approved CRM, Fulfillment and Inventory references/reservation-consumption behavior, plus receivables or Workflow billing contract; no competing invoice generator will be created. Own migration range is `V16001`–`V16999`.
- Do not claim the multilevel scenario as full end-to-end production: there is no persistence, UI, real stock movement/cost posting, Quality trace, Service lifecycle, or registered-app launch for this new module.