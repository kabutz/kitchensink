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

Standalone Java 25 verification at this earlier calculator-only checkpoint: 11 tests passed, 0 failures/errors/skips; 100% line and 90.4% branch coverage. No module dependencies, migrations, UI, or production adapters were added by that slice. Manufacturing and Quality are now registered in the root application; actual production genealogy, Inventory quarantine/release enforcement, Quality consumption of Fulfillment evidence, and integrated trace-to-customer behavior remain unavailable.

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
| Inventory: `org.kitchensink.erp.inventory.api.InventoryService.issue(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `createReceipt(Actor, long, String, long, LocalDate, String, List<StockItemRequest>)`, `postReceipt(Actor, long, long)`, `movement(Actor, long, long)`, legacy `traceBatch(Actor, long, long, String, int, int)`, and snapshot `openTraceSnapshot(Actor, long, Instant)` / `traceBatch(Actor, long, long, String, String, int, int)` from issue #373 | Inventory returns immutable movement/line IDs and SKU, base-unit, batch, serial, quantity and cost snapshots. Both trace methods include depleted history and return disposition; the snapshot overload returns exact totals/completeness and binds pages to an as-of/high-water snapshot. The issue implementation retries an identical entity/reference/physical payload and rejects changed reuse; receipt posting returns the original movement on retry. | The legacy `traceBatch` remains offset-paged; use the snapshot overload for stable multi-page reads. Logistics still needs to state exact-entity/reference retry and changed-payload behavior in `issue` Javadoc. `receiveReturn` compensates a specified issue line; there is no generic finished-goods receipt reversal or producer-owned genealogy state. |
| Fulfillment: `org.kitchensink.erp.fulfillment.api.FulfillmentService.shipment(Actor, long, long)`, `shipmentStockEffects(Actor, long, long)`, `openDeliveredEvidenceSnapshot(Actor, long, Instant)` and `searchDeliveredEvidence(Actor, long, long, String, String, String, int, int)` from issue #374 | `searchDeliveredEvidence` joins exact SKU/batch/serial issue allocations to a current `DELIVERED` shipment and matching immutable proof/event, validates Inventory movement lines, and resolves Sales account identity/name through the public Sales API. It returns event/time/recorded-time, recipient/proof, customer snapshot and stable snapshot-page metadata. | The implemented source API is available, but no Quality consumer or persisted recall report is wired. A `Shipment` alone has no stable customer-account ID; `CONFIRMED`/`IN_TRANSIT` without delivered proof is excluded and BULK is `UNTRACEABLE`. Logistics must retain regression coverage for exact totals and incomplete pages so truncated evidence is never mistaken for no impact; Fulfillment still lacks a return/reversal lookup by known production serial. |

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

### Delivery evidence, pagination and snapshot semantics

Fulfillment's implemented `searchDeliveredEvidence(...)` query (#374) is the
entity-scoped lookup for exact SKU/batch/serial identity. It joins the source
Inventory issue allocation to a `DELIVERED` shipment and matching recorded proof
event, and returns the Fulfillment-owned customer-account snapshot sourced
through Sales. Quality must use this public evidence rather than treating
recipient text, an order reference, or a physical issue alone as customer
delivery proof. There is no Quality consumer or persisted recall report yet.

Inventory's `openTraceSnapshot` and Fulfillment's
`openDeliveredEvidenceSnapshot` each capture an owner-scoped high-water mark
under that module's entity lock. Their tokens bind independent source snapshots;
each page rechecks entity access and uses its source token, cutoff and high-water
mark. A common requested `asOf` instant does not make the separately captured
tokens one cross-module snapshot or prove a common database transaction. The
proposed Quality report must retain each source token and its `asOf`/capture
metadata, and describe its evidence as a composition of separately identified
owner snapshots. It must not claim a globally consistent cut unless a future
cross-module transaction/isolation contract proves that each source read joins
the same transaction and a regression test demonstrates the guarantee.

The Manufacturing `beginForwardTrace` API is also proposed and would provide
its own token/high-water mark. Quality must exhaust each source's pages before
declaring that source complete. Existing bounds remain 10,000 genealogy links
and 50,000 shipment evidences; exceeding a bound, an unavailable source, a stale
token or untraceable evidence returns an explicit `INCOMPLETE`/`UNAVAILABLE`
result and never an authoritative empty trace. A complete empty delivery result
means no verified delivered impact, not that a confirmed/in-transit shipment
was delivered. Inventory's legacy `traceBatch` remains offset-paged and is not
stable for a multi-page recall snapshot.

### Transaction ownership and retry boundaries

`WorkOrderProductionService` remains a proposed Manufacturing-owned service
for persisting run/genealogy links; it does not own the cross-module production
transaction, entity lock or retry coordinator. Workflow must orchestrate the
coupled Inventory issue/receipt commands, Manufacturing genealogy persistence,
work-order transition and Platform audit under the approved outer transaction
and idempotency boundary. Inventory remains the owner of physical commands and
movements; Manufacturing owns its genealogy rows. The Workflow implementation
and these production APIs are not currently available, so no adapter or
cross-module transaction is claimed here.

Inventory currently retries an identical entity/reference/physical issue
payload and rejects changed reuse; `postReceipt` returns the original movement
on retry. Logistics must document the exact-entity/reference retry behavior in
the public `issue` Javadoc. `receiveReturn` compensates only a specified issue
line; there is no generic finished-receipt reversal, and `adjust` is not a
substitute. Preserve source events and require an owner-approved compensating
movement for production corrections. Returns must not rewrite Manufacturing
genealogy.

Future Quality report tests must include a source commit between opening its
Inventory and Fulfillment tokens and before report persistence, asserting each
recorded boundary without claiming a global snapshot. Also cover incomplete
source pages, report-write failure with no partial report, exact request-key
replay and conflicting payload reuse. These tests are future acceptance
criteria; issue #336 adds no implementation or test results.

### Registration, module edges and migration status

The current root Maven/JPMS application and Spring composition register
Manufacturing and Quality; the canonical Flyway locations include both modules.
`spring.flyway.out-of-order=true` and migration validation are configured. The
existing `ManufacturingFlywayRegistrationTest` and
`QualityFlywayRegistrationTest` verify their current migrations on fresh and
licensed prior-`V25001` databases and compare resulting schemas. Do not describe
out-of-order discovery as disabled or claim these tests were run for this
documentation correction.

The current Quality POM and JPMS descriptor have no direct Manufacturing or
Fulfillment edge. A future accepted Quality consumer requires corresponding
direct Maven and JPMS dependencies on both public APIs, recorded in the module
map and tested at registration; the current root app's registration is not
acceptance of that consumer contract. Current module migrations end at
Manufacturing `V14004` and Quality `V15004`; candidate `V14005` and `V15005`
files do not exist. Core/Integration must confirm exact migration ownership,
ordering and fresh/prior-`V25001` behavior when an implementation is assigned;
no migration or version claim is made by this proposal.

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
| Logistics / Inventory | Explicit production issue retry Javadoc; accepted compensation for finished-receipt corrections; functional-currency/WIP cost input contract. Stable trace snapshots are implemented by issue #373. |
| Logistics / Fulfillment | Return/reversal lookup for a known production serial and an incomplete-page regression. Delivered shipment/serial evidence, customer snapshot, proof and stable pagination are implemented by issue #374; no Quality consumer is wired. |
| Quality | Persisted immutable report reader/writer, bounded evidence aggregation, role/entity checks, complete-vs-incomplete errors, retry and historical report retention. |
| Workflow | Own cross-module production transaction/retry orchestration; call Inventory physical commands and Manufacturing-owned genealogy persistence through public APIs. This implementation is not currently available. |
| Core / Integration | Existing Manufacturing/Quality root and Flyway registration is integrated and covered by fresh/prior-`V25001` module tests. Review future Quality→Manufacturing/Fulfillment dependency edges and verify any migration actually assigned; candidates `V14005`/`V15005` do not exist. |
| Planning | Split #154 into independent producer execution, genealogy and cost leaves if its agreed production scope exceeds 1,000 production LOC; attach all merged producer/evidence/migration prerequisites to #162 before marking it Ready. |

Rule IDs proposed for future leaves: `MFG-GENEALOGY-01` actual movement linkage;
`MFG-GENEALOGY-02` partial-run quantity allocation; `MFG-GENEALOGY-03` retry,
reversal and entity rules; `QLT-RECALL-EVIDENCE-01` verified customer delivery;
`QLT-RECALL-EVIDENCE-02` complete/incomplete evidence and page bounds;
`QLT-RECALL-EVIDENCE-03` immutable as-of reports after return/reversal. Issue
#336 did not implement Quality report behavior; source snapshot APIs are covered
by Inventory issue #373 and Fulfillment issue #374, with no Quality consumer
claimed here.