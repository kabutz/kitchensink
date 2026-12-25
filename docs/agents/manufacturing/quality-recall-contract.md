<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality recall evidence and report contract

AI-generated educational example. Not production software.

## Current evidence audit — issue #1546

**Audit baseline:** `origin/master` `bfa4b936d8c3b2f3ccd47d4b8bffb3a42b93e766`;
Workflow genealogy PR #1545 merged as `b263af75567ef654acaf0491e4407c1650e321ee`.
Inventory snapshot pages (#373) and delivered-evidence pages (#374) are also
integrated. This is a documentation audit only: Quality still has no persisted
recall-report consumer, and issue #162 remains blocked until Planning publishes
and resolves the bounded slices below.

The current #162 evidence summary still describes #380 as unavailable and
lists it as a prerequisite; Planning should reconcile that stale text after
this proposal merges, without removing #162's blocked status prematurely.

This section is authoritative for current source availability and module
boundaries. The older #336, #720 and #732 sections remain below as historical
design context; their claims that production genealogy is unavailable, their
proposed duplicate producer APIs, and their module/migration status are
superseded by this audit.

### Integrated public evidence sources

**Workflow — `ProductionGenealogyService`**

- Public reads: `beginForwardTrace(Actor, long, ProductionLotIdentity, Instant)` and
  `tracePage(Actor, long, String, int, int)`.
- The durable entity-bound trace composes actual Manufacturing runs/output
  reports and Inventory movement lines. Its snapshot records the exact source
  identity, `asOf`, `capturedAt`, token, total and completeness; stable sorted
  pages are bounded to 100 rows and 1,000 pages. Links include work-order/run,
  source/output movement-line IDs, exact lot/serial identities, quantities,
  units and recorded times.
- Use this API, not planned BOM materials or caller-asserted edges.
  `UNAVAILABLE`, `UNTRACEABLE` and `INCOMPLETE` are not empty complete traces.
  The visited-identity traversal deduplicates reachable links and terminates,
  but exposes no cycle-specific completeness state. The Quality evidence
  adapter must reject a reachable cycle before persisting a complete report.
  `OutputReportWorkflowServiceTest.tracesActualMultiLevelLotGenealogyWithStableBoundedPages`
  covers multilevel lineage, depletion, paging and restart, not cycles. Output
  allocations that cannot map unambiguously to receipt lines already make the
  producer result incomplete.

**Inventory — stable exact-identity movement snapshots**

- Public reads: `InventoryService.openTraceSnapshot(Actor, long, Instant)` and
  `traceBatch(Actor, long, long, String, String, int, int)`.
- Pages include physical movement lines for exact identities, including
  depleted lots, return disposition and original issue links. Tokens bind an
  inclusive recorded-time cutoff and movement high-water mark; pages expose
  exact totals and `COMPLETE`, `INCOMPLETE` or `UNAVAILABLE`.
- Use the snapshot overload for every page, follow `hasNext`, and retain its
  token/cutoff/watermark. The legacy offset-only overload is not stable across
  multi-page reads. Movement business dates are not the evidence-time cutoff.
  Inventory remains the owner of physical quantity and cost evidence.

**Fulfillment — delivered shipment evidence**

- Public reads: `FulfillmentService.openDeliveredEvidenceSnapshot(Actor, long, Instant)`
  and `searchDeliveredEvidence(Actor, long, long, String, String, String, int, int)`.
- Evidence exists only when an exact SKU/batch/serial shipment line has an
  Inventory issue link and matching persisted `DELIVERED` event/proof. Results
  carry Inventory movement/line, Sales order and customer-account snapshot,
  recipient/proof, event IDs and times; pages expose exact totals and
  `COMPLETE`, `INCOMPLETE`, `UNAVAILABLE` or `UNTRACEABLE`.
- Confirmed/in-transit status is not delivery proof. Customer identity comes
  from the Sales order snapshot; recipient text is proof detail, not the
  customer. Capture and exhaust a stable token for each identity, including the
  root when no production output links exist.

These are independent owner snapshots, not one cross-module database cut. A
Quality report must retain each token, cutoff/high-water mark, capture time and
completeness, and describe the evidence as a composition of separately
captured sources. It must not claim global snapshot consistency. It must not
turn missing, denied, truncated, `UNAVAILABLE` or `UNTRACEABLE` evidence into
a complete report or a verified no-impact result.
These APIs establish physical identity and movement/delivery evidence, not
authoritative production cost or variance. Cost authority and unrelated
cost-variance work remain outside #162.

### Quality boundary and dependency direction

The existing `QualityRecallTraceCalculator` remains a pure calculation over
caller-supplied preview snapshots. It is not production evidence, a persisted
report, or an authorization to change stock. A future report request should
contain only the entity-scoped source identity, factual reason and request key;
the caller must not provide the genealogy or shipment rows that are treated as
authoritative.

`specs/00-architecture.md` says lower modules do not depend on Workflow and
its allowed graph includes `workflow → quality`; `specs/15-quality.md` does not
allow a Quality → Workflow edge. The current `docs/module-dependencies.md`,
Quality POM and JPMS descriptor likewise have no Quality → Workflow edge. Keep
that direction: Quality should declare its own `QualityRecallEvidenceProvider`
port and Quality-owned evidence DTOs, and its report service should call that
port with a root identity. Workflow implements the port using its public
`ProductionGenealogyService` plus the already-public Inventory and Fulfillment
snapshot APIs. This avoids a Quality → Workflow Maven/JPMS dependency and
prevents the user from submitting a caller-asserted evidence graph. Future
implementation must add only the allowed Workflow → Quality Maven/JPMS edge,
update the `workflow` row in `docs/module-dependencies.md`, and run
`ModuleRegistrationConsistencyTest`; it needs no direct Quality → Fulfillment
edge. No edge or application wiring is changed by this documentation issue.

As of this audit, Quality migration files run through `V15005`.
`V15006` is a candidate for the first Quality-owned report migration, not an
authorized or created migration; recheck the integrated baseline and migration
ordering when Planning publishes an implementation issue. No migration or
fresh/upgrade test was run for this documentation change.

### Proposed bounded split for #162

The estimates separate production code from tests and documentation. Both
implementation slices remain unassigned until Planning publishes them; #162
stays blocked until both are integrated and its full acceptance is verified.

#### 1. Quality-owned persisted report core — Quality

- **Scope and acceptance:** Add the report service, Quality-owned provider
  port/DTOs, immutable report/evidence persistence and authorized detail/search
  reads. The request contains a source identity and reason only. Exact request
  retries return the unchanged report; changed reuse fails without partial
  rows/audit; incomplete evidence can never be labeled complete. Cover
  entity/permission checks, rollback, file-backed reload and history
  immutability. Use a test provider until Workflow implements the port; the
  caller-snapshot preview cannot satisfy the report.
- **Migration:** Candidate `V15006` for Quality-owned report/evidence rows;
  additive only, with fresh and previous-integrated upgrade verification.
- **Estimate:** 400–550 production LOC, 400–550 test LOC, 35–50 documentation LOC.

#### 2. Workflow evidence adapter — Integration (Workflow), with Quality

- **Scope and acceptance:** Implement the Quality port in Workflow from actual
  Workflow genealogy, stable Inventory traces and delivered Fulfillment
  evidence. Exhaust every bounded page; preserve independent cutoff/token/
  completeness; deduplicate converging paths and deliveries; reject reachable
  cycles; distinguish shipment confirmation from delivered proof; retain root
  delivery evidence and depleted-lot history. Add Workflow → Quality wiring
  and the module-map edge. Test real cross-module entity/denial behavior,
  incomplete sources, partial production, persistence/restart and each
  source boundary.
- **Migration:** None expected if slice 1 persists all returned evidence. If a
  distinct stored evidence shape is necessary, append a Quality migration
  (candidate `V15007`) only after rechecking the integrated baseline; never edit
  an applied migration.
- **Estimate:** 300–450 production LOC, 350–500 test LOC, 35–50 documentation LOC.

The current #162 scope covers the persisted public report and its source
evidence; it does not imply quarantine, stock/financial effects, customer
notices or a Quality web screen. The broader Quality recall-dashboard
requirement in spec 15 should be a separate follow-up if it remains desired.
The existing snapshot calculator's cycle tests remain useful for that pure
preview, but do not verify Workflow-backed reports.

### Historical proposal archive

The sections marked historical preserve earlier design context and test-rule
names. Their source-availability, dependency and migration statements describe
older baselines and do not override the current audit above.

## Existing caller-snapshot preview

Status: The existing calculation is pure and non-persisting over caller-supplied same-entity snapshots. It does not expose a production recall workflow, prove real customer impact, or alter stock availability.

### Preview calculation API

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

Standalone Java 25 verification at this earlier calculator-only checkpoint: 11 tests passed, 0 failures/errors/skips; 100% line and 90.4% branch coverage. The preview itself added no module dependencies, migrations, UI, or production adapters. This historical result is not verification of the current producer APIs or the proposed persisted report.

## Historical proposal — issue #336 (superseded by the current audit)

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

## Historical correction — issue #720 (superseded by the current audit)

Status: **PROPOSED; append-only and docs only.** This correction records the
owner decision of 2026-12-18 (#377, #720): **Workflow is the single
orchestrator of an actual production run.** Where earlier text in this
document conflicts with this section, this section governs. The main conflict
is the sentence under "Proposed owner boundaries and API shapes" saying "The
command invokes Inventory's public issue/receipt APIs". Manufacturing never
calls Inventory. No application code, module edge, migration or API is added
here, and every type and method below is a proposal, not an available API.
Baseline: `origin/master` `ec25af6c`.

This section does not edit the Finance proposal
(`docs/agents/finance/finished-receipt-cost-source-proposal.md`, blob
`5553c688…`). That proposal's "Proposed producer contract supplement" says
Manufacturing obtains movement IDs by calling Inventory. Under this decision,
Workflow calls Inventory and Manufacturing verifies the result (item 3 below).
Finance should confirm that this satisfies its "callers do not assert movement
IDs as proof" requirement.

### 1. Why the earlier text could not be implemented

At `ec25af6c` the integrated map is `manufacturing → foundation, platform,
catalog` and `workflow → foundation, platform, fulfillment, accounting,
pricing, receivables, service, workforce, subscriptions, payables, treasury`.
The earlier text had Manufacturing call Inventory itself, which needs an
unaccepted Manufacturing→Inventory edge, while "Transaction ownership" put
Workflow in charge. Persisted work orders also only reach `DRAFT`/`CANCELLED`.
`WorkOrderLifecycle` defines `RELEASE`/`START`/`COMPLETE`, but no persisted
command uses them.

### 2. Module edges (proposal for Core/Integration acceptance)

| Change | Maven `pom.xml` | JPMS `module-info.java` | `docs/module-dependencies.md` row |
| --- | --- | --- | --- |
| Workflow → Manufacturing | `erp-workflow` depends on `erp-manufacturing` | `requires org.kitchensink.erp.manufacturing;` | `workflow` gains `manufacturing` |
| Workflow → Inventory | `erp-workflow` depends on `erp-inventory` | `requires org.kitchensink.erp.inventory;` | `workflow` gains `inventory` |
| Manufacturing → Inventory | **none** | **none** | `manufacturing` row unchanged |

The resulting row would be `workflow | foundation, platform, fulfillment,
accounting, pricing, receivables, service, workforce, subscriptions, payables,
treasury, manufacturing, inventory`. Neither Manufacturing nor Inventory gains
a Workflow edge. `ModuleRegistrationConsistencyTest` must pass with the new
row. Core owns the POM/JPMS/map change and lands it in the Workflow slice
(1b), not in the Manufacturing slice.

### 3. Manufacturing public API that Workflow calls

All types are in `org.kitchensink.erp.manufacturing.api` and import no
Inventory type.

```java
public interface WorkOrderProductionService {
    WorkOrder release(Actor actor, long entityId, long workOrderId, String reason);
    ProductionRun recordComponentIssueRun(Actor actor, long entityId, long workOrderId,
                                          ComponentIssueRunRequest request);
    ProductionRun productionRun(Actor actor, long entityId, long productionRunId);
    ProductionRunPage searchProductionRuns(Actor actor, long entityId, long workOrderId,
                                           int page, int size);
}

/** Read-only port. Manufacturing declares it; the composition root supplies the implementation. */
public interface ProductionIssueEvidence {
    Optional<ProductionIssueSnapshot> issueMovement(Actor actor, long entityId, long movementId);
}
```

- **What Manufacturing persists.** `recordComponentIssueRun` stores an
  immutable `ProductionRun`: entity, work-order ID, run ID, entity-scoped
  request key, a run sequence per work order, business date, `recordedAt`,
  actor, and one row per issued component line. Each line row holds the
  planned `WorkOrderMaterial` line it consumes, the Inventory issue movement
  ID and line number, SKU, base unit, batch/serial and exact quantity, plus
  the `unitCost`/`extendedCost` snapshot as Inventory returned it. Cost is
  recorded as evidence only. Manufacturing does not value WIP or derive a
  finished cost from it. The first run moves the work order
  `RELEASED → IN_PROGRESS` and appends a work-order event. `release` persists
  `DRAFT → RELEASED` with an event. `COMPLETE` and finished output are out of
  scope until slice 2.
- **Verification without an Inventory edge.** `ComponentIssueRunRequest`
  carries the request key, the date, and selections of the form (material
  line, issue movement ID, line number). Manufacturing treats those IDs as
  claims to check, never as proof. It resolves each movement through
  `ProductionIssueEvidence`. The only implementation is a stateless Workflow
  bean that delegates to the public `InventoryService.movement(actor,
  entityId, movementId)` and copies the result into
  `ProductionIssueSnapshot` (movement ID, entity, reference, source type,
  status, date, and lines with SKU, units, bins, batch, serial, quantity and
  costs). Manufacturing then rejects the run unless all of these hold:
  - the movement exists in the same entity;
  - its source type is `ISSUE`;
  - its reference equals a deterministic run reference
    `"MFGI-" + requestKey + "-" + n`, where `n` is the 1-based bin ordinal
    (1–99) in the run's bins sorted by bin ID, and the request key is 1–30
    characters of `[A-Z0-9][A-Z0-9-]*`. That keeps the reference within
    Inventory's 40-character limit;
  - each selected line exists;
  - its SKU equals the work-order material line's SKU, in the same base unit;
  - no issue line is linked to a different run. This is enforced by a
    database unique constraint on (entity, movement, line).

  If no `ProductionIssueEvidence` bean exists, `recordComponentIssueRun`
  fails closed with `IllegalStateException` and writes nothing. The port reads
  committed or same-transaction Inventory state through Inventory's own public
  API, so the reference and line checks come from Inventory's record, not from
  the caller. A direct Manufacturing→Inventory read edge would be simpler but
  is **not** proposed. It contradicts this decision and remains an owner
  alternative only.
- **Entity scope and authorization.** Writes require `ADMIN` and
  `PlatformService.legalEntity` authorization. Reads require same-entity
  authorization. Every lookup is keyed by `(entityId, id)`, and a foreign
  work order, run or movement is reported as not found (`IllegalArgumentException`).
- **Idempotency.** Key: `(entityId, requestKey)`. An exact retry (same work
  order, date and selections) returns the stored run unchanged with no new
  event or audit. A changed payload under the same key throws
  `IllegalArgumentException`. Inventory already replays an identical
  `(entity, reference)` issue and rejects changed reuse. Workflow's retry of
  the whole command is therefore exact end to end.
- **Audit.** In the same transaction, Manufacturing writes one Platform audit
  record per new run and per release. The description holds the entity,
  work-order ID, run ID and line count, within the Platform description limit.
  Replays write no audit.
- **Rollback.** Every method joins the caller's transaction with
  `PROPAGATION_REQUIRED` and never commits on its own. Any exception rolls
  back the Inventory movement, run rows, work-order event and audit together.

### 4. Workflow coordinator and lock order

A proposed `org.kitchensink.erp.workflow.api.ProductionRunWorkflowService.issueComponents(Actor,
long entityId, long workOrderId, ProductionIssueCommand)` runs in one
`@Transactional` outer transaction. Steps, in this lock order:

1. Lock the shared `legal_entity` row (`SELECT … FOR UPDATE`, as Workflow and
   Inventory already do). This serializes all production commands for the
   entity.
2. Read the work order through `WorkOrderService.workOrder` and fail fast if
   it is not `RELEASED`/`IN_PROGRESS`. This check is advisory. The
   authoritative check happens in step 4.
3. Call `InventoryService.issue` once per bin, in ascending bin-ID order,
   with the deterministic reference from item 3. Inventory re-enters lock 1
   and takes its own stock-layer row locks.
4. Call `WorkOrderProductionService.recordComponentIssueRun`. Manufacturing
   locks the `manufacturing_work_order` row (`FOR UPDATE`), replays or
   validates, verifies through the port, persists, transitions and audits.

The lock order is therefore `legal_entity` → Inventory stock layers →
Manufacturing work-order row. Manufacturing never calls Inventory or Workflow,
and `WorkOrderService.cancelDraft` takes only the work-order row, so there is
no reverse order. Slice 1 posts no journal. The WIP material journal
(`MFG-WIP-MATERIAL`, Finance proposal) needs an Accounting-approved
`WORK_IN_PROGRESS` role and remains a separate Workflow/Accounting leaf. Until
then, an issued component appears only as an Inventory movement plus
Manufacturing genealogy, the same as any other integrated Inventory issue.

### 5. Split of #377

| Slice | Owner | Scope | Prerequisites | Estimate (production / tests) |
| --- | --- | --- | --- | --- |
| **1a** Manufacturing production-run persistence | Manufacturing | `release`; `recordComponentIssueRun`; reads; `ProductionIssueEvidence` port and snapshot types; next-unused Manufacturing migration (run, run-line, unique link); audit; Javadoc. Tests use a test double of the port: exact/changed retry, foreign entity, wrong reference/source type/SKU, duplicate link, missing port, rollback, partial runs, H2 reload. | This contract accepted | ~550–700 / ~450 |
| **1b** Workflow component-issue coordinator | Integration (Workflow), with Core for POM/JPMS/map | Two edges and map row; the port implementation over `InventoryService.movement`; `ProductionRunWorkflowService`; composition wiring. Tests: end-to-end issue + run in one transaction, rollback leaves no movement/run/audit, exact replay, changed reuse, lock-order concurrency, multi-bin. | 1a integrated | ~300–450 / ~400 |
| **2** Finished receipt and completion | Manufacturing + Workflow + Finance/Accounting | Output receipt, good/scrap/WIP allocation, `COMPLETE`, cost conservation per the Finance proposal | 1a, 1b **and** the accepted cost source below | Not estimated; Planning splits it once the source exists |

#377 should be replaced by (or re-scoped to) 1a. Its acceptance criterion
"accepted unit costs conserve" belongs to slice 2.

### 6. The missing finished-receipt cost source (owner decision required)

The accepted Finance proposal (blob `5553c688…`, rule 2) allows a finished
receipt only when **persisted, entity-scoped actual labor and overhead
allocations, accepted for the identified production run** exist. Each needs a
stable source ID, an exact amount and a currency. It forbids zero cost,
standard/BOM cost, `OperationAllocation.requiredMinutes` and
caller-supplied `ProductionCostInput.actualCost`. None of these sources exist:

| Missing source | What it must provide | Proposed owner (decision required) |
| --- | --- | --- |
| Actual operation time per run | Persisted, run-linked actual minutes per routing operation/work center, by whom and when | Manufacturing (run confirmations). Not implemented and not invented here. |
| Labor rate | An entity-scoped, effective-dated cost rate per hour for that time | **Undecided:** Workforce (employee/role cost rates) or Finance. Workforce has no cost-rate API today. |
| Overhead absorption | An accepted overhead rate or allocation basis per work center/period | **Undecided:** Finance/Accounting. No rate policy exists. |
| Acceptance of the allocation | The event that marks run labor/overhead "accepted" | Manufacturing proposes; Finance accepts the rule. |

Until the owner assigns these sources and a contract is accepted, slice 2
stays blocked. No zero, standard or preview cost may be substituted.

### 7. Review request

Exact-blob reviews of this section are requested from **Core** (edges, map,
port pattern, wiring), **Logistics** (Inventory `issue`/`movement` use,
references, lock order), **Finance** (Workflow-called Inventory with port
verification versus its producer supplement; cost-source table) and
**Integration** (Workflow coordinator, transaction, slice 1b). Record each
ACCEPT/REVISE on #377. Until they accept it, #377 and its successors stay
blocked and nothing here is `AVAILABLE`.

## Historical correction — issue #732 (superseded by the current audit)

Status: **PROPOSED; append-only and docs only.** This correction amends the
Workflow-orchestrated production-run proposal above, reviewed at blob
`99f229b35170b15118da0f0402f3670b23868603`. Where it conflicts with that
proposal, this section governs request-key/reference bounds, per-bin reference
ordinals and descriptions, complete movement-line selection, and optional
evidence-port wiring. It adds no application code, API, module edge, migration,
or posting behavior; all proposed APIs remain unavailable.

### 1. Caller reference bound

`InventoryService.issue` validates its caller-supplied reference through
`JdbcInventoryService.code()`. The implementation's `CODE` pattern,
`[A-Z0-9][A-Z0-9_-]{0,19}` (`erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java`,
`CODE` declaration), accepts 1–20 characters. The separate 1–40-character
`MOVEMENT_REFERENCE` pattern is for generated references and does not widen
this caller-reference limit.

Keep the deterministic reference format `MFGI-<requestKey>-<n>`, with `n` the
1-based ordinal of a bin sorted by bin ID. A run may issue to at most 99 bins;
its ordinals are the contiguous values `1..k`. Workflow rejects more than 99
bins before posting any movement. Restrict `requestKey` to 1–12 characters
matching `[A-Z0-9][A-Z0-9-]*`, and validate it in Workflow before the first
Inventory call. For `n <= 99`, the longest reference is
`5 + 12 + 1 + 2 = 20` characters. Reject a 13-character key before calling
Inventory rather than relying on Inventory to reject the generated reference.

### 2. Complete FIFO movement-line genealogy

Inventory FIFO may allocate one requested component from several batches,
creating several movement lines for that component. One Manufacturing material
line may therefore map to multiple Inventory movement lines. For every issue
movement created by the Workflow run, the selected `(material line, movement
ID, line number)` tuples must be a bijection with all lines in that
entity-scoped `InventoryService.movement` snapshot: every created movement is
represented, every movement line is selected exactly once, and every selection
resolves to exactly one line. Reject an omitted movement, missing or duplicate
line, extra selection, or foreign-entity selection. Continue validating the
material SKU and base unit, and retain the unique `(entity, movement, line)`
constraint as an additional duplicate-link safeguard.
Workflow retains every movement ID returned by its `issue` calls and ensures
the set of IDs represented by the selections equals that set before invoking
Manufacturing. Manufacturing verifies the complete lines for those IDs through
the evidence port below.

Workflow's stateless `ProductionIssueEvidence` adapter continues to delegate
to the public `InventoryService.movement(actor, entityId, movementId)` API and
to return the authoritative entity-scoped snapshot, not caller-asserted line
data. It may translate only the movement-not-found result to `Optional.empty()`.
Manufacturing receives this port as an optional Spring dependency (for example,
`ObjectProvider<ProductionIssueEvidence>`); if it is absent,
`recordComponentIssueRun` fails closed with `IllegalStateException` before
persisting. Under Workflow's outer transaction, any failure also rolls back
the previously issued movement.

### 3. Contiguous references and deterministic retries

For `k` bins, Workflow issues exactly once per bin in ascending bin-ID order
with the contiguous reference set `MFGI-<requestKey>-1` through
`MFGI-<requestKey>-k`; it must not skip or reuse an ordinal. Each call also
supplies a deterministic description derived from stable request data and the
bin ordinal. Inventory's exact-retry check includes the bin, date, description,
and items, so a retry of the same request must produce the same description
and items as well as the same reference. A changed payload under the same key
continues to fail rather than being treated as an exact retry.

### 4. Preserved boundaries and required future tests

The accepted design remains unchanged: Workflow is the sole orchestrator; the
proposed edges are Workflow → Manufacturing and Workflow → Inventory, with no
Manufacturing → Inventory edge; the Workflow coordinator remains stateless;
and lock order remains `legal_entity` → Inventory stock rows → Manufacturing
work-order row. The Finance-approved slice-2 gate is unchanged: finished
receipt and completion remain blocked until persisted, accepted actual labor
and overhead cost sources are defined. No zero, standard, or preview cost is
substituted.

The future slice 1a/1b behavioral tests must cover a 12-character request key
with ordinal 99 producing a 20-character reference, rejection of a 13-character
key, a FIFO split across at least two batch movement lines linked to one
material line, and rejection of incomplete and duplicate line selections.
Slice 1b also verifies every created movement is represented, contiguous
per-bin references, and an identical description on an exact retry. These
tests are requirements for the future implementations; this documentation-only
correction does not claim them as implemented or run application tests.

### 5. Review request

Request exact-blob re-reviews of this correction on #377 from **Integration**
(Workflow issue calls, retry descriptions and transaction) and **Logistics**
(Inventory reference bound and FIFO movement-line evidence). Request Core or
Finance re-review only if a later change affects their accepted areas. This
correction remains `PROPOSED`; #377 and its successor slices remain blocked
until the required decisions and dependencies are resolved.
