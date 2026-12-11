# Agent 06 — Manufacturing, Quality and Service handoff

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/manufacturing` / `/Users/heinz/git/kitchensink-manufacturing`.
- Base commit: `ccc574e6d41cd924357aff7666d1fe26145f0355`.
- Implementation commit: `e519393` (`feat(manufacturing): add pure BOM explosion`).
- MRP contract proposal commit: `5c94567`; verified MRP implementation commit: `50c510e`.
- `docs/agents/manufacturing/contracts.md` is a PROPOSED contract, not an accepted or merged cross-module API.
- Module migration range reserved by spec 14: `V14001`–`V14999`; no Manufacturing migration has been created.

## Available and requested contracts

- Manufacturing's current public contract is a standalone, side-effect-free BOM explosion over caller-supplied Catalog SKU/base-unit and revision snapshots. Its API and exact semantics are documented in `contracts.md`; no persistence or Catalog adapter is implemented.
- The implemented `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan` consumes explicit caller-built snapshots and creates deterministic preview suggestions only; its cross-module contract remains PROPOSED pending owner review.
- The proposed independent calculation is `CapacityScheduler.schedule(CapacityPlanRequest) -> CapacityPlan`; implementation remains unstarted and will only create a capacity preview.
- Catalog is already registered and exposes `CatalogService.sku(Actor, long, long)`, `unit(Actor, long, String)` and `convertQuantity(Actor, long, BigDecimal, String, String)`. Conversion rounds to six decimal places `HALF_UP`. A BOM persistence/editor slice must validate entity ownership and active Catalog SKUs through those APIs.
- Inventory owns quantities, reservations and FIFO cost layers. Its `fulfillReservation` consumes a whole reservation; it does not provide the accepted partial work-order issue and rollback boundary. Request Logistics to publish/accept that contract before Manufacturing stock effects are implemented.
- Procurement's `recordReceipt` records supplier receipt documents but does not post Inventory stock. MRP output must remain a preview until a separately accepted orchestration flow exists.
- Request Core registration of the new module in root `pom.xml`, `erp-app/pom.xml`, app `module-info.java`, application composition/navigation and named-module startup boundary verification. No Core-owned file was changed.

## Rule and test trace

- `MFG-BOM-01` revision selection/effectivity, `MFG-BOM-02` nested explosion and path totals, `MFG-BOM-03` cycle rejection, `MFG-BOM-04` supplied-unit validation and immutable inputs, and `MFG-BOM-05` scrap precision/purchased leaves are mapped to named tests in `erp-manufacturing/README.md`.
- A two-unit finished-good example was verified: 4 intermediate assemblies, 10 KG raw material and 6 fasteners, with path lineage and gross-up for 25% expected scrap.
- `./mvnw -f erp-manufacturing/pom.xml clean verify javadoc:javadoc` passed: 8 tests, 0 failures/errors/skips; 154/155 lines (99.4%) and 75/80 branches (93.8%); Javadoc generated without warnings.

## Remaining work and owners

- Manufacturing: MRP netting is implemented as a deterministic preview; next propose and implement routing/work-center capacity scheduling as a pure calculation, then persist effective BOMs against Catalog and build draft work orders/pages. Integrate stock only after Logistics/Workflow acceptance; cost, WIP and finished-goods posting remain with Inventory/Accounting/Workflow ownership.
- Quality: not started. Needs actual Inventory receipt, manufacturing batch/serial and Fulfillment shipment lineage before persistent quarantine, release, CAPA and recall behavior can be implemented safely. Own migration range is `V15001`–`V15999`.
- Service: not started. Needs approved CRM, Fulfillment and Inventory references/reservation-consumption behavior, plus receivables or Workflow billing contract; no competing invoice generator will be created. Own migration range is `V16001`–`V16999`.
- Do not claim the multilevel scenario as full end-to-end production: there is no persistence, UI, real stock movement/cost posting, Quality trace, Service lifecycle, or registered-app launch for this new module.