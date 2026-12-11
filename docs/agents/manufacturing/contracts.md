# Manufacturing contracts for owner review

AI-generated educational example. Not production software.

Status: PROPOSED; pending Core, Catalog, Logistics and Integration review. No dependent production adapter is implemented.

## Pure BOM calculation API

Package: `org.kitchensink.erp.manufacturing.api` in named module `org.kitchensink.erp.manufacturing`.

The current additive pure API is `BomExplosionCalculator.explode(BomExplosionRequest) -> BomExplosion`. It has no persistence, authorization, external calls, inventory effects or journal effects. It consumes immutable snapshots:

- `BomRevision(id, parentSkuId, revisionCode, outputUnitCode, effectiveFrom, effectiveThrough, components)`; a null end date is open-ended and both supplied endpoints are inclusive.
- `BomComponent(lineNumber, skuId, unitCode, quantityPer, expectedScrapFraction)`; quantity is per one parent base unit and is expected from the caller in the component SKU's Catalog base unit. Scrap is a fraction in `[0, 1)`.
- `BomExplosionRequest(rootSkuId, rootUnitCode, requiredQuantity, requiredOn, revisions)`; quantity and date are exact caller inputs.
- `BomExplosion` returns deterministic path-level `ExplodedComponent` rows and SKU-sorted `ComponentTotal` gross requirements. IDs are opaque Catalog SKU/revision identifiers; errors for invalid snapshots, ambiguity, unit mismatch, missing effective subassembly revision or cycle are `IllegalArgumentException`.

For each BOM line, gross quantity is `parent requirement × quantity per ÷ (1 - expected scrap fraction)`. A nonzero scrap fraction rounds that line to 12 decimal places `HALF_UP`; zero-scrap multiplication and aggregation remain exact. No currency or cost is represented. The standalone calculator does not itself validate or convert Catalog units or enforce legal-entity authorization; a future persisted adapter must validate every referenced SKU and BOM in the same entity.

## Proposed pure MRP netting API

Status: PROPOSED; the pure calculator is implemented on this branch, but no consumer adapter exists.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

The proposed entry point is `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan`, consuming immutable caller-built snapshots:

- `MrpPlanRequest(LocalDate asOf, LocalDate through, List<MrpDemand> demands, List<MrpSupply> supplies, List<MrpPolicy> policies)` uses an inclusive planning horizon.
- `MrpDemand(long skuId, String unitCode, BigDecimal quantity, LocalDate requiredOn, String sourceReference)` is a positive, unit-tagged gross requirement due within the horizon.
- `MrpSupply(long skuId, String unitCode, BigDecimal quantity, LocalDate availableOn, MrpSupplyType type, String sourceReference)` represents usable stock or a future confirmed supply. `MrpSupplyType` is `ON_HAND`, `CONFIRMED_PURCHASE` or `FIRM_WORK_ORDER`; on-hand must be dated on/before `asOf`, while open confirmed purchase/work-order supply must be dated after `asOf` (overdue promises are rejected).
- `MrpPolicy(long skuId, String unitCode, MrpSourcingMethod sourcingMethod, int leadTimeDays, BigDecimal safetyStock, BigDecimal minimumOrderQuantity, BigDecimal orderMultiple)` provides one `MAKE`/`BUY` method and lot-sizing policy per referenced SKU.
- `MrpPlan` returns SKU-sorted `MrpSkuPlan` rows (`openingAvailable`, confirmed horizon supply, gross demand, projected ending balance and suggestions). `MrpOrderSuggestion` includes SKU/unit, sourcing method, quantity, shortage before the suggestion, need/release dates, expedite flag and sorted source references.

For each date in order, confirmed supply is added before demand is subtracted. If projected balance falls below safety stock, shortage is `safety stock - projected balance`; suggested quantity is the smallest positive multiple of `orderMultiple` at least `max(shortage, minimumOrderQuantity)`. Suggestions enter the projected balance for later dates but are not persisted. Release date is need date minus calendar `leadTimeDays`; it is expedited when earlier than `asOf`. All arithmetic is exact `BigDecimal` arithmetic with no quantity rounding; there is no currency or cost.

Input must have one policy and one base unit per referenced SKU, unique source references per SKU and date-bounded demands/supplies. Missing policies, duplicate source references, inconsistent units and invalid horizons are errors. Callers are responsible for supplying only truly available quantities, excluding reservations, quarantine, expiry and other blocks, and for enforcing entity ownership. Identical input snapshots produce identical sorted plans; the calculator creates no purchase orders, work orders, inventory movements or journal entries. Connecting MRP to BOM, Inventory and Procurement remains blocked pending accepted owner/workflow contracts.

## Upstream contracts and integration gates

- Catalog is present at this base. `CatalogService.sku(Actor, long entityId, long skuId)` returns an entity-scoped `CatalogSku` including SKU code and `unitCode`; `unit` and `convertQuantity` provide entity-owned conversions rounded once to six places `HALF_UP`. A future BOM editor must validate active Catalog SKUs, snapshot SKU identity and convert user quantities to base units at the documented boundary. No Catalog implementation is copied here.
- Inventory is present, but component reservations/issues must remain blocked pending Logistics acceptance of the required whole/partial work-order issue and rollback contract. `InventoryService` owns stock; no manufacturing method may duplicate inventory tables, movement writes, or cost layers. Existing `fulfillReservation` consumes a whole reservation, so it is not silently treated as a partial work-order issue API.
- Procurement exposes entity-scoped purchase-order and receipt snapshots; receipts are purchasing records only and do not imply physical stock or accounting effects. MRP suggestions must not create supplier commitments until a separately accepted orchestration flow exists.
- No root/app/module-path registration, database schema, work-order lifecycle, production page or Quality/Integration publication is included in this contract. Core owns the minimal reactor/app registration. Workflow owns coupled production stock/accounting effects.

## Expected verification when expanded

Pure calculation tests cover dated revisions, multi-level paths, scrap, unit mismatches and cycle rejection. Future adapters require entity isolation, persistence reload, idempotency, transaction rollback, audit/history, and named-module launch tests before they can be described as ready.