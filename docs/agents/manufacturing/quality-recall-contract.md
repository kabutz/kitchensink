<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality recall-impact trace preview contract proposal

AI-generated educational example. Not production software.

Status: PROPOSED. This is a pure, non-persisting Quality calculation over caller-supplied same-entity snapshots. It does not expose a production recall workflow, prove real customer impact, or alter stock availability.

## Proposed API

Named module: `org.kitchensink.erp.quality`; package: `org.kitchensink.erp.quality.api`.

```java
QualityRecallTraceCalculator.trace(QualityRecallTraceRequest) -> QualityRecallTracePreview
```

`QualityRecallTraceRequest` contains an asserted `entityId`, target source-lot reference, bounded `QualityLotGenealogyLink` rows, and bounded `QualityRecallShipmentTrace` rows. A genealogy edge points from a contributing source lot to a derived output lot. A shipment trace identifies the shipped lot, shipment, shipment line, customer, and optional delivered serial. Request construction rejects snapshots whose declared entity IDs differ from the request entity; it does not authenticate the entity or verify that any reference exists or is owned by that entity.

The calculator includes the target and all transitively reachable derived lots, then filters the supplied shipment evidence to those lots. Lot references are sorted lexicographically; shipment rows are sorted by shipment, line, lot, serial, and customer. Identical repeated edges and shipment evidence do not duplicate output. A cycle reachable from the target fails with `IllegalArgumentException`; disconnected cycles are ignored. Input bounds are 10,000 genealogy edges and 50,000 shipment traces; opaque references are limited to 160 characters.

## Explicit effect and evidence boundary

The input rows are caller assertions, not APIs to Manufacturing, Fulfillment, CRM, Catalog, or Inventory. The result is neither a recall case nor a customer notice. It does not quarantine, release, reserve, block availability, create audit history, or change any other business state. `SAMPLE_ACCEPTABLE` from the existing sample calculator remains a finding only and is not a stock release.

Before a persisted recall workflow, owners must provide actual production genealogy and an Inventory-owned quarantine gate that atomically excludes held goods from usable availability. Fulfillment now exposes same-entity delivered shipment/serial evidence with a customer-account snapshot sourced through its existing Sales boundary; Quality may consume that public API but must not add a direct Sales/CRM dependency. Quality must not write foreign tables or bypass Inventory's availability boundary.

## Rule and test trace

- `QLT-TRACE-01`: multilevel source-to-derived genealogy, converging paths, duplicate edge suppression and unique customer shipment/serial evidence — `QualityRecallTraceCalculatorTest.tracesMultilevelGenealogyToDistinctCustomerShipments`.
- `QLT-TRACE-02`: reachable cycle rejected before any result is returned — `rejectsReachableCycles`.
- `QLT-TRACE-03`: disconnected cycles do not contaminate the target trace; target-lot shipments remain reportable — `ignoresDisconnectedCyclesAndIncludesTargetLotShipments`.
- `QLT-TRACE-CONTRACT-01`–`02`: references/entity claims, immutable snapshots, deduplicated and sorted output, and inconsistent public results — `rejectsInvalidTraceRequestsAndValues` and `defensivelyCopiesSnapshotsAndRejectsInconsistentResults`.

Standalone Java 25 verification at this checkpoint: 11 tests passed, 0 failures/errors/skips; 100% line and 90.4% branch coverage. No module dependencies, migrations, UI, or production adapters were added. Core registration, actual production genealogy, Inventory quarantine/release enforcement, Quality consumption of Fulfillment evidence, and integrated trace-to-customer behavior remain unverified and incomplete.

## Evidence-backed production genealogy and delivered-lot recall — issue #336

Status: **PROPOSED**. This issue records public contracts and owner follow-ups;
it adds no application code, module edge, migration, adapter, or authoritative
recall behavior. The caller-snapshot calculator above remains an educational
preview only. Quality PR #335 is integrated at `3f46f9e`; its record history
does not supply production or delivery evidence.

### Existing public evidence review

| Owner and public API | Evidence available now | Boundary or missing evidence |
| --- | --- | --- |
| Manufacturing: `org.kitchensink.erp.manufacturing.api.WorkOrderService.createDraft(Actor, long, WorkOrderDraftRequest)`, `workOrder(Actor, long, long)`, `searchWorkOrders(Actor, long, String, String, int, int)`, `cancelDraft(Actor, long, long, String)` | Entity-scoped draft and immutable planned `WorkOrderMaterial` BOM path snapshots. | Persisted states are only `DRAFT`/`CANCELLED`; planned BOM materials are not actual component issues or finished receipts. There is no production run, output-lot or genealogy read API. |
| Inventory: `org.kitchensink.erp.inventory.api.InventoryService.issue(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `createReceipt(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `postReceipt(Actor, long, long)`, `movement(Actor, long, long)`, legacy `traceBatch(Actor, long, long, String, int, int)`, `openTraceSnapshot(Actor, long, Instant)` and snapshot `traceBatch(Actor, long, long, String, String, int, int)` | Inventory returns immutable movement/line IDs and SKU, base-unit, batch, serial, quantity and cost snapshots. Both trace methods include depleted history and recorded return disposition; the snapshot overload returns exact total, completeness, as-of and movement high-water metadata. The issue implementation retries an identical entity/reference/physical payload and rejects changed reuse; receipt posting returns the original movement on retry. | The legacy `traceBatch` remains offset-paged; use the snapshot overload for stable multi-page reads. `receiveReturn` compensates a specified issue line, but there is no generic reversal of a finished-goods receipt or producer-owned genealogy state. Its `issue` retry semantics should also be stated in the public Javadoc. |
| Fulfillment: `org.kitchensink.erp.fulfillment.api.FulfillmentService.shipment(Actor, long, long)`, `shipmentStockEffects(Actor, long, long)`, `openDeliveredEvidenceSnapshot(Actor, long, Instant)` and `searchDeliveredEvidence(Actor, long, long, String, String, String, int, int)` | `searchDeliveredEvidence` joins exact SKU/batch/serial issue allocations to a current `DELIVERED` shipment and matching immutable proof/event, validates Inventory movement lines, and resolves Sales account identity/name through the public Sales API. It returns event ID/time/recorded time, recipient/proof, customer snapshot and stable snapshot-page metadata. | A `Shipment` alone has no stable customer-account ID; use the new query rather than recipient text or Sales-order reference. `CONFIRMED`/`IN_TRANSIT` without delivered proof is excluded. BULK is explicitly `UNTRACEABLE`; no Quality consumer or persisted recall report is wired yet. |
| Inventory: `org.kitchensink.erp.inventory.api.InventoryService.issue(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `createReceipt(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `postReceipt(Actor, long, long)`, `movement(Actor, long, long)`, legacy `traceBatch(Actor, long, long, String, int, int)`, and additive `openTraceSnapshot(Actor, long, Instant)` / `traceBatch(Actor, long, long, String, String, int, int)` from issue #373 | Inventory returns immutable movement/line IDs and SKU, base-unit, batch, serial, quantity and cost snapshots. Both trace methods include depleted history and return disposition; the new overload binds pages to an as-of/high-water snapshot. The issue implementation retries an identical entity/reference/physical payload and rejects changed reuse; receipt posting returns the original movement on retry. | The legacy `traceBatch` remains offset-paged and can shift as movements arrive; only the new token overload is stable. No Quality consumer is wired yet. `receiveReturn` compensates a specified issue line, but there is no generic reversal of a finished-goods receipt or producer-owned genealogy state. Its `issue` retry semantics should also be stated in the public Javadoc. |
| Fulfillment: `org.kitchensink.erp.fulfillment.api.FulfillmentService.shipment(Actor, long, long)` and `shipmentStockEffects(Actor, long, long)` | `Shipment` exposes its current status, Sales-order ID/reference, tracking events and immutable delivery recipient/proof fields. `DELIVERED` is a recorded proof state; `recordTrackingEvent` requires recipient and local proof reference for that milestone. `FulfillmentStockEffect` links a known shipment to actual Inventory movement/line, Sales line, SKU, base unit, batch/serial and source issue. | `shipmentStockEffects` requires a known shipment ID and has no batch/serial index; `searchShipments` does not search by those identities. `Shipment` has no stable customer-account ID. Quality is not allowed a direct Sales edge, so recipient text or Sales-order reference alone cannot prove customer-account ownership. An issue/confirmed shipment without a delivered proof event is not delivery evidence. |

### Proposed owner boundaries and API shapes

Manufacturing owns the immutable links from actual Inventory component-issue
lines to actual finished-receipt lines. A proposed
`org.kitchensink.erp.manufacturing.api.WorkOrderProductionService` adds:

```java
package org.kitchensink.erp.manufacturing.api;

import org.kitchensink.erp.foundation.api.Actor;

public interface WorkOrderProductionService {
    ProductionRun recordProductionRun(Actor actor, long entityId, long workOrderId,
                                      ProductionRunRequest request);
}
```

`ProductionRunRequest` carries an entity-local request key, stable run
reference, actual component issue selections (work-order material line, bin,
base-unit quantity and canonical lot/serial selections), finished-output
receipt lines, and explicit scrap/rework dispositions. It does not accept a
caller-asserted movement ID as proof. The command invokes Inventory's public
issue/receipt APIs, then persists the returned movement IDs and line numbers in
Manufacturing-owned run/genealogy rows. Each allocation records exact input
quantity and unit plus the produced output quantity and unit; multiple input
lots may converge on one output, and one issue line may be split only when
allocated quantities do not exceed its physical issue quantity. All quantities
are base-unit `BigDecimal` snapshots; no conversion, cost, or genealogy is
inferred from the draft BOM.

The additive `org.kitchensink.erp.manufacturing.api.ProductionGenealogyService`
read contract is:

```java
package org.kitchensink.erp.manufacturing.api;

import org.kitchensink.erp.foundation.api.Actor;

public interface ProductionGenealogyService {
    ProductionGenealogySnapshot beginForwardTrace(Actor actor, long entityId,
                                                  ProductionLotIdentity source, Instant asOf);
    ProductionGenealogyPage tracePage(Actor actor, long entityId,
                                      String snapshotToken, int page, int size);
}
```

`ProductionLotIdentity` is `(skuId, trackingPolicy, batchCode, serialCode)`
within the method's `entityId` scope. LOT identities require Inventory's exact
canonical `batchCode` and no serial; SERIAL identities require Inventory's
exact canonical `serialCode` and preserve the returned `batchCode` as well.
Do not case-fold or merge identities across SKUs. BULK / `@BULK` quantities
have no authoritative lot/serial trace and return `UNTRACEABLE`, not an empty
recall. `ProductionGenealogyLink` stores work-order/run IDs, input issue
movement/line, output receipt movement/line, both identities, allocated
input/output quantities and base units, plus immutable `recordedAt`.

`beginForwardTrace` binds the root, entity, capture time and committed
genealogy high-water mark into an opaque read-only snapshot token.
`ProductionGenealogyPage` carries its token, entries, `total`, `hasNext` and
evidence completeness; pages are stable, sorted by work-order/run/movement/line
IDs, bounded to 100 rows and at most 1,000 pages. `COMPLETE` with no links
means a verified empty trace; missing, unavailable, untraceable or truncated
evidence is `INCOMPLETE`/`UNAVAILABLE`, never an authoritative empty result.

Quality consumes that producer API and Inventory/Fulfillment public reads; it
does not read their tables. A proposed
`org.kitchensink.erp.quality.api.QualityRecallReportService` exposes:

```java
package org.kitchensink.erp.quality.api;

import org.kitchensink.erp.foundation.api.Actor;

public interface QualityRecallReportService {
    QualityRecallReport createReport(Actor actor, long entityId, String requestKey,
                                     QualityRecallRequest request);
    QualityRecallReport report(Actor actor, long entityId, long reportId);
    QualityRecallReportPage searchReports(Actor actor, long entityId, String text,
                                          int page, int size);
}
```

Creation requires an administrator; same-entity authorized Admin/Viewer reads
are proposed. An exact entity/request-key retry returns the original immutable
report, and conflicting reuse fails. `QualityRecallRequest` names one traced
lot/serial identity and a factual reason. Quality queries the root identity
and every distinct reachable output identity; no genealogy links still
requires checking delivery evidence for the root itself. `QualityRecallReport` snapshots its
entity/id/request key, source identity, `capturedAt`, producer/Inventory/
Fulfillment snapshot tokens and as-of values, evidence completeness, affected
output identities, source movement/line/work-order/run IDs, and delivered
shipment/movement/line/event/customer-account/recipient/proof evidence.
Report reads return that snapshot, not recomputed live source data. Later
returns or reversals append new events and do not rewrite an earlier report; a
new report captures the later state. `QualityRecallReportPage` carries bounded
0–1000 page metadata, size 1–100, total and `hasNext`.

Quality resolves every SKU through the public Catalog API and verifies the
entity and `TrackingPolicy`; the request cannot assert a more specific tracking
policy than Catalog. BULK / `@BULK`, inactive, missing or foreign SKUs fail with
an explicit evidence error rather than being promoted to lot/serial trace.

### Delivery, pagination and transaction requirements

For every candidate shipment, Quality must verify both the same-entity
`FulfillmentService.shipment(...)` snapshot (`ShipmentStatus.DELIVERED`) and a
`TrackingEventType.DELIVERED` event with nonblank `recipientName` and
`proofReference`; `shipmentStockEffects(...)` alone proves a physical issue,
not delivery. Those two existing calls work only after a shipment ID is known.
The new entity-scoped `searchDeliveredEvidence(...)` query indexes exact
SKU/batch/serial identity and returns the shipment line, Inventory movement/line,
Sales-line reference, customer-account ID/name, delivered status, event ID,
recipient and proof reference. It obtains customer identity from the Sales order
snapshot through Fulfillment's existing Sales edge; Quality must not add a
Sales/CRM reverse dependency or treat recipient text as an account identifier.

`openDeliveredEvidenceSnapshot(Actor, long entityId, Instant asOf)` now binds
the entity, inclusive persisted/carrier event cutoff and highest visible
tracking-event ID under the entity lock. Each page rechecks entity access and
uses the token, event high-water mark, `created_at` and carrier `occurred_at`;
user-entered Inventory movement dates do not define evidence membership.
Inventory `openTraceSnapshot` likewise binds `asOf` and its movement high-water
mark. Manufacturing `beginForwardTrace` remains proposed; every page request
must use its corresponding token.

Inventory's new snapshot overload of `traceBatch` and Fulfillment's
`searchDeliveredEvidence` expose exact totals and explicit completeness; their
tokens keep later backdated events from shifting earlier pages. The Quality
report runs all producer, Inventory and
Fulfillment reads and its own snapshot write in one documented database
transaction/snapshot; pages are fully exhausted before a report is labeled
complete. Existing limits remain explicit: 10,000 genealogy links and 50,000
shipment evidences; the report fails with an incomplete/limit error rather than
returning a partial “complete” trace. Stable ordering and deduplication use
entity/SKU/canonical lot-or-serial and physical movement/line IDs, preserving
all distinct genealogy paths while listing each affected output and delivered
shipment/serial once.
Logistics/Fulfillment must propose an entity-scoped page query by exact SKU and
batch/serial identity returning the shipment line, Inventory movement/line,
Sales-line reference, customer-account ID/reference, delivered status, event ID,
recipient and proof reference. The account ID must be an immutable Fulfillment
snapshot from its owning Sales boundary; Quality must not add a Sales/CRM
reverse dependency or treat recipient text as an account identifier.

Fulfillment still needs a snapshot-opening call at the same `capturedAt` used by
the other modules, for example
`openDeliveredEvidenceSnapshot(Actor, long entityId, Instant asOf)`. Its token
must bind the committed shipment/tracking-event high-water mark. Inventory adds
`openTraceSnapshot` and a token-aware `traceBatch` overload in issue #373; no
Quality consumer is wired yet.

`InventoryTraceSnapshot` binds the entity, inclusive persisted
`inventory_movement.created_at` cutoff and the highest committed movement ID
visible while holding the Inventory entity lock. All Inventory movement writers
use that lock before inserting, so later movement IDs cannot enter an existing
snapshot. The token is an opaque stateless cursor, not an authorization
credential; each page rechecks actor/entity access and rejects a malformed token
or one bound to another entity. The query also filters the immutable movement
creation timestamp, never the user-entered `movement_date`. It returns exact
`total`, `hasNext`, token, `asOf`, high-water mark and
`InventoryTraceCompleteness`: `COMPLETE` means all rows fit within the allowed
pages (follow `hasNext`); `INCOMPLETE` means the exact total exceeds that bound;
`UNAVAILABLE` means the batch exists but has no movement lines at the requested
cutoff. Missing/foreign SKU or batch identities and invalid bounds fail
explicitly; a matching RETURN without its recorded disposition throws rather
than yielding a complete page. Rows are ordered by movement date descending,
movement ID descending, then line number ascending. Existing
`traceBatch(actor, entityId, skuId, batchCode, page, size)` remains offset-based
for current UI behavior and must not be used for a multi-page recall snapshot.

Manufacturing `beginForwardTrace` also accepts `asOf` and binds its own
high-water mark; every page request uses its snapshot token. The Quality report
must fully exhaust producer, Inventory and Fulfillment pages before labeling the
aggregate complete. Existing limits remain explicit: 10,000 genealogy links
and 50,000 shipment evidences; the report fails with an incomplete/limit error
rather than returning a partial “complete” trace. Stable ordering and
deduplication use entity/SKU/canonical lot-or-serial and physical movement/line
IDs, preserving all distinct genealogy paths while listing each affected
output and delivered shipment/serial once.

Propagated `SecurityException` means actor/entity access was denied; it is not
an empty trace. `IllegalArgumentException` means malformed bounds or a
cross-entity/mismatched identity, and no report is written. Missing movement or
genealogy evidence, an untraceable SKU, an unavailable owner API, a stale page
token or a truncated traversal returns an explicit `INCOMPLETE`/
`UNAVAILABLE` error and no “complete” report. A complete trace with no derived
outputs may still have delivery evidence for the root identity. A complete
shipment query with no matching `DELIVERED` proof means no verified customer
delivery, not a confirmed shipment impact.

`WorkOrderProductionService` owns the outer production transaction and entity
lock. It joins Inventory issue and receipt commands, Manufacturing run/edge
rows, work-order state/history and Platform audit; a failure rolls all of them
back. Stable child references derive from the run key. The public Inventory
implementation already rejects changed issue retries and returns an identical
issue on replay, but that behavior needs an explicit API contract. `postReceipt`
already returns the original movement on receipt retry. `InventoryService`
has no generic finished-receipt reversal; `adjust` is not a substitute. Keep
source events immutable and require owner-approved compensating movement IDs
for production reversals. `receiveReturn` is valid only for a physical return
against its original issue line and must not rewrite producer genealogy.

Implemented Inventory and Fulfillment source snapshot signatures:
Remaining proposed Fulfillment read signatures (not approved contracts):

```java
// org.kitchensink.erp.fulfillment.api.FulfillmentService
FulfillmentDeliveryEvidenceSnapshot openDeliveredEvidenceSnapshot(Actor actor, long entityId, Instant asOf);
DeliveredShipmentEvidencePage searchDeliveredEvidence(
        Actor actor, long entityId, long skuId, String batchCode, String serialCode,
        String snapshotToken, int page, int size);
```

Both page records include immutable `asOf`/snapshot-token fields, zero-based
page, size, exact total, `hasNext`, stable ordering and explicit completeness.
`DeliveredShipmentEvidence` contains the shipment/line, Sales-line reference,
Sales account ID/name snapshot, source Inventory movement/line, exact lot and
serial values, delivered-event ID/time/recorded time, recipient and proof
reference. Recipient text is never used as customer identity. The Inventory
trace retains depleted movements and links return/reversal events to their
source; the delivery page remains historical delivery evidence if a later
return occurs. The stateless tokens are cursors, not authorization credentials;
each page rechecks entity access and rejects malformed/foreign-entity tokens.
Both APIs bound pages to 0–1000 and sizes to 1–100. `COMPLETE` means all rows
fit within that bound (follow `hasNext`); `INCOMPLETE` means exact total exceeds
it. A valid identity with no delivered matches is `COMPLETE` with total zero;
Inventory with no movement evidence is `UNAVAILABLE`, and BULK is `UNTRACEABLE`.
The legacy Inventory `traceBatch` remains offset-based and can shift; use its
snapshot overload for multi-page reports. Fulfillment still needs a
return/reversal lookup for a known production serial, and no Quality consumer
is wired yet.
`InventoryTracePage` provides the Inventory snapshot fields described above.
`DeliveredShipmentEvidencePage` must include immutable `asOf`/snapshot-token
fields, zero-based page, size, total, `hasNext`, ordered rows and an explicit
completeness value. A delivered-evidence row includes the
shipment/line, Sales-line reference, customer-account ID/reference snapshotted
by Fulfillment through its Sales edge, source Inventory movement/line, delivered
event ID/time, `recipientName` and `proofReference`. The Inventory trace keeps
depleted movements and links return/reversal events to their source; rows expose
the exact lot and serial values without deriving one from the other. Both
searches reject cross-entity references and invalid bounds; Fulfillment must
define stale/unknown-token behavior. Logistics owns review of the remaining
Fulfillment signature and the semantics for unfinished shipments, returns,
serials with batch metadata, and customer proof.

### Partial production and worked trace

Each production run is an immutable request-keyed event; a work order may have
multiple partial runs. Every run links actual issue lines to actual output
receipt lines; cumulative good plus scrap output may not exceed planned output,
and the order stays `IN_PROGRESS` until its accepted completion rule is met.
Unused issues must be explicitly held as WIP, returned through an accepted
Inventory compensation, or assigned to a scrap/rework disposition. Finished
receipt unit cost must come from an accepted Inventory/Finance costing contract;
do not post zero-cost receipts or turn `ProductionCostCalculator` previews into
authoritative stock costs.

Worked case: work order `WO-SUB-01` plans four `SUB-1` EA. Two runs consume
`RAW-LOT-A` (3.00 KG then 9.00 KG) and receive `SUB-LOT-B` (1 EA) and
`SUB-LOT-C` (3 EA). A later run consumes one EA from each sublot and receives
finished serial `FG-SERIAL-1`. The expected genealogy from `RAW-LOT-A` includes
both sublots and two distinct paths to `FG-SERIAL-1`, while the affected output
serial appears once. If a delivered shipment carries that serial, its report
includes the exact shipment movement/line and delivered proof. If Fulfillment
cannot resolve the customer account ID or the shipment is only `CONFIRMED`/
`IN_TRANSIT`, the report is incomplete/not-delivered, not a claimed customer
impact. Depleted `RAW-LOT-A` remains traceable from movement history; current
on-hand quantity is not a trace prerequisite.

### Follow-up ownership and migration gate

| Owner | Required follow-up before implementation |
| --- | --- |
| Manufacturing | Bounded production-run execution and immutable partial-run genealogy writer/query, including line allocations, audit, idempotency, reversal and source completeness. `WorkOrderMaterial` remains planning data. |
| Logistics / Inventory | Explicit production issue retry contract; accepted compensation for finished-receipt corrections; functional-currency/WIP cost input contract. Stable trace snapshots are implemented by issue #373. |
| Logistics / Fulfillment | Return/reversal lookup for a known production serial; Quality consumer wiring. Delivered shipment/serial evidence, customer snapshot, proof and stable pagination are implemented by issue #374. |
| Quality | Persisted immutable report reader/writer, bounded evidence aggregation, role/entity checks, complete-vs-incomplete errors, retry and historical report retention. |
| Core / Integration | Register module APIs only after review; verify explicit paths on fresh and populated previous-`V25001` databases under the configured out-of-order policy. Recheck candidate Manufacturing `V14005` and Quality `V15005` at implementation time. |
| Planning | Split #154 into independent producer execution, genealogy and cost leaves if its agreed production scope exceeds 1,000 production LOC; attach all merged producer/evidence/migration prerequisites to #162 before marking it Ready. |

Rule IDs proposed for future leaves: `MFG-GENEALOGY-01` actual movement linkage;
`MFG-GENEALOGY-02` partial-run quantity allocation; `MFG-GENEALOGY-03` retry,
reversal and entity rules; `QLT-RECALL-EVIDENCE-01` verified customer delivery;
`QLT-RECALL-EVIDENCE-02` complete/incomplete evidence and page bounds;
`QLT-RECALL-EVIDENCE-03` immutable as-of reports after return/reversal. Issue
#336 did not implement Quality report behavior; source snapshot APIs are covered
by Inventory issue #373 and Fulfillment issue #374, with no Quality consumer
claimed here.