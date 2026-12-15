<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service installed-asset contract proposal

AI-generated educational example. Not production software.

Status: PROPOSED for owner review. The dependency APIs named below are present in the shared source at baseline `4f726b4`; this proposal defines their read-only use by Service and does not claim that broader Logistics/Finance workflows are accepted or complete.

## First usable slice

Persist an installed serialized asset only when the exact serial can be traced to a delivered Fulfillment shipment and the shipment's Sales order. The slice supports entity-scoped asset reads, literal search, and warranty eligibility evaluation using stored evidence. It does not create tickets, reserve or consume parts, create estimates, post financial effects, or change Inventory/Fulfillment state.

## Proposed public API

Named module: `org.kitchensink.erp.service`; package: `org.kitchensink.erp.service.api`.

```java
InstalledAssetService.registerFromDeliveredShipment(
    Actor actor, long entityId, InstalledAssetRegistrationRequest request) -> InstalledAsset
InstalledAssetService.installedAsset(Actor actor, long entityId, long assetId) -> InstalledAsset
InstalledAssetService.searchInstalledAssets(
    Actor actor, long entityId, String text, int page, int size) -> InstalledAssetPage
InstalledAssetService.evaluateWarranty(
    Actor actor, long entityId, long assetId, LocalDate ticketOpenedOn, String issueCode)
    -> WarrantyCoverageResult
```

`InstalledAssetRegistrationRequest` contains an entity-scoped idempotency key, source shipment ID, exact serial code, inclusive coverage start/end dates, excluded issue codes, and a required operator-entered warranty evidence reference. It deliberately contains no customer or SKU ID: Service derives those from verified source records. `InstalledAsset` returns the stable asset ID, immutable `InstalledAssetSnapshot`, customer account reference/name, SKU code/name, source order/shipment references, evidence reference, and deterministic UTC registration timestamp. These display/search fields are immutable snapshots. `InstalledAssetPage` is bounded (page 0–1000, size 1–100), performs literal search over serial, SKU/customer names and references, and orders by SKU code/serial/ID.

Writes require `ADMIN`; reads require successful entity access. Denied writes throw `SecurityException`; invalid request data, missing/foreign references, unsupported shipment state, mismatched source lineage, duplicate serials, and changed idempotency retries throw `IllegalArgumentException`. Inconsistent persisted/source evidence throws `IllegalStateException`. The request uses the Inventory serial identity verbatim after trimming; a serial-tracked movement must have quantity exactly one Catalog base unit. This workflow has no currency calculation. Service owns one local `READ_COMMITTED` transaction for the entity write-lock row, asset, initial immutable event, and Platform audit; concurrent registrations in one entity serialize before idempotency/source checks, while separate entities remain independent. Upstream calls are read-only and use only public API records. `Clock` is injected and timestamps are UTC instants.

## Source validation and lifecycle semantics

1. `PlatformService.legalEntity(Actor, long)` authorizes entity access; writes require `ADMIN` and append one Platform audit event in the same local transaction.
2. `FulfillmentService.shipment(Actor, long, long)` must return the entity-owned shipment in `DELIVERED` state. `FulfillmentService.shipmentStockEffects(Actor, long, long)` must include exactly one `SHIPMENT_ISSUE` row for the requested serial, with `returnId == null`, the same shipment ID, and quantity exactly one.
3. `SalesService.order(Actor, long, long)` resolves the shipment's Sales order. The effect's Sales line number and Catalog SKU must match one order line. `CrmService.account(Actor, long, long)` resolves the buyer; the customer account is derived, never caller-selected.
4. `CatalogService.sku(Actor, long, long)` must identify a `SERIAL`-tracked SKU. `InventoryService.traceBatch(Actor, long, long, String, int, int)` for that SKU and exact serial must show the matching shipment issue as the latest physical trace entry; a later return, transfer, or reissue prevents registration against stale ownership evidence.
5. The stable asset identity is `(entityId, skuId, exact serialCode)`. Exact request-key retries return the original persisted asset; changed payload retries fail. A different key cannot register an already registered serial. Asset source and warranty snapshots are immutable.
6. Warranty dates and excluded issue codes are entered by an administrator from the cited real warranty evidence. Catalog currently supplies no warranty term; Service must not calculate or imply a term that is absent from the source records. Eligibility remains the existing inclusive-date/exclusion calculation, not a billing decision.

The contract depends only on existing public APIs in Foundation, Platform, CRM, Catalog, Inventory, Sales, and Fulfillment; Service declares only the permitted direct edges to those APIs. No cross-module table writes, reverse dependency, reservation, inventory effect, journal, or external call is permitted. Persistence owns only Service tables; migration range is `V16001`–`V16999`, with `V16001` creating asset snapshots/history and `V16002` adding the entity-scoped write lock. Example: a delivered shipment `SHIP-40` has a confirmed issue effect for serial `UNIT-9`, SKU `91`, Sales line `2`, and Inventory movement `300`; the newest Inventory trace is that same movement/line. Service derives the order's CRM account and persists the source identifiers with the operator's cited warranty dates. Repeating the same request key and payload, including concurrently, returns the same immutable record without another audit event.

## Required verification

- Positive: delivered serialized shipment resolves the correct Sales customer, order line, Catalog SKU and current Inventory trace; values reload unchanged and warranty start/expiry are inclusive.
- Negative: undelivered shipment, missing/mismatched serial effect, wrong SKU/line, non-serial SKU, stale trace after return/reissue, foreign entity, viewer write, invalid dates, unknown customer, and duplicate serial.
- Idempotency/atomicity: exact sequential and concurrent retries have no duplicate row/audit; changed retry fails; an audit or persistence failure rolls back the Service write.
- Search: literal text, stable ordering, bounded pagination and entity isolation.

## Registration and known follow-ups

Core still owns root reactor/app registration, Flyway discovery, canonical navigation/security and module-path launch verification; this proposal does not authorize edits to those files. The Service module remains unregistered in the canonical app. Tickets/reopen history, technician scheduling, parts reservation rollback, repair/return outcomes, SLA monitoring in persisted tickets, charge estimates, and Finance/Workflow billing remain separate incomplete slices.