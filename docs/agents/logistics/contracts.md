<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Logistics contracts for owner review

AI-generated educational example. Not production software.

Status: PROPOSED handoff, pending Core/Finance/Manufacturing/Quality/Integration acceptance.
Baseline implementation exists at 16edff5a74faaed8de5af7254879f4acc808d6e3.
This document describes actual APIs, including limitations; it does not certify
specs 06, 07 or 10 complete.

## Inventory calls

All names below belong to `org.kitchensink.erp.inventory.api.InventoryService`.
The interface source is the authoritative full parameter list.

| Operation | Existing signature | Result and boundary |
|---|---|---|
| Reserve | `long reserve(Actor, long entityId, String reference, long skuId, BigDecimal quantity, String unitCode, LocalDate date, String lotCode, String serialCode)` | ACTIVE reservation ID; exact base-unit allocations; FEFO dated lots then FIFO |
| Release | `void releaseReservation(Actor, long entityId, long reservationId, String reason)` | ACTIVE to RELEASED; same-reason terminal retry has no further effect |
| Consume (legacy) | `long fulfillReservation(Actor, long entityId, long reservationId)` | ACTIVE to FULFILLED; whole allocations; movement and serial dates remain `reservedOn`; terminal retry returns original movement ID |
| Consume (dated) | `long fulfillReservation(Actor, long entityId, long reservationId, LocalDate movementDate)` | ACTIVE to FULFILLED; whole allocations; required physical date is stored on the movement and serial state; exact-date retry returns original ID, changed-date retry rejects |
| Receive draft | `long createReceipt(Actor, long entityId, String reference, long binId, LocalDate date, String description, List<StockItemRequest> lines)` | DRAFT ID; no quantity effect |
| Receive effect | `long postReceipt(Actor, long entityId, long receiptId)` | POSTED receipt and movement ID; retry fix in this branch returns original ID |
| Transfer | `long dispatchTransfer(Actor, long entityId, long transferId)` / `long receiveTransfer(Actor, long entityId, long transferId)` | DRAFT to DISPATCHED to RECEIVED; all lines; successful stage retries return original IDs |
| Read | `reservation`, `receipt`, `transfer`, `searchStock`, `searchMovements`, `searchLots`, `searchSerials`, `valuation` | Entity-scoped immutable record snapshots; search page is zero based, size 1–100 |

Writes require local ADMIN; reads validate Platform entity access. Missing references,
invalid transitions and quantity failures throw IllegalArgumentException; access
failures throw SecurityException. Commands use Spring REQUIRED transactions and
serialize on the entity row. A workflow must call the proxied service in its shared
transaction, allowing failures to propagate and roll back every coupled write.
No inventory call writes journals. No REQUIRES_NEW is used for physical effects.

Quantities persist to six decimals in the Catalog SKU base unit; input conversions
use Catalog. Unit cost has six decimals, layer/movement value two decimals,
HALF_UP. Partial FIFO value is remaining layer value × take / remaining quantity,
rounded to cents; final depletion takes the exact remaining value. EUR example:
10 × 40 received = 400; consume 3 = 120; remaining 7 = 280.

`InventoryBalance.onHand` is physically present, `reserved` active allocations,
`available` is onHand minus reserved (a physical balance, NOT a promise that expired
lots or inactive bins are pickable), and `inTransit` is dispatched quantity assigned
to the destination bin but not yet on hand. Allocation excludes expired lots at the
command date. Consumers must call reserve rather than rely on a prior read to
prevent oversell. New allocation excludes inactive bins and warehouses.

Stable event identity is `(entityId, InventoryMovement.id)` with lineNumber for
line references; IDs are opaque database IDs, not generated again on retry.
Movement sourceType/sourceReference identify the originating document (RECEIPT
uses receipt ID; RESERVATION uses reservation ID). Quantities on movement lines
are positive magnitudes: fromBinId means outward, toBinId inward. Transfers use
separate outbound and inbound events; do not infer two financial postings.
Currency is the legal entity functional currency, not carried on movement DTOs;
workflow must snapshot it explicitly. This branch adds an authorized exact movement-ID lookup, described below;
searchMovements remains the paginated history search.

## Open integration requests

- Core: agree immutable sales order/line identity and reservation ownership. Current
  inventory reservations store a reference, not a typed sales-line owner. Do not
  treat arbitrary caller-supplied reservation IDs as shipment authorization.
- Finance/Integration: orchestrate physical receipt/accrual, shipment/COGS, returns,
  fiscal-period guard and journal idempotency in one transaction. Inventory event
  POSTED means physical posting only. No end-to-end posting verification performed.
- Manufacturing: consume currently means the entire reservation; agree partial
  consume/release command and idempotency contract before dependent implementation.
- Procurement receipts/returns currently record purchasing quantities only, with
  no inventory or journal effect (see docs/financial-postings.md). Integration must
  link receipt line snapshots to stock movement and AP matching IDs atomically.
- Transfers/release/consume need terminal retry review. Issue retry identity is
  tightened in this branch; see the additional contracts below.

Migration reservations: Inventory V06001–V06999, Procurement V07001–V07999,
Fulfillment V10001–V10999. Existing module registration is present; this checkpoint
requires no root wiring or migration. No cross-owner shared files were changed.

## Inventory-owned quality hold/release proposal (KS-REC-011)

**Status: PROPOSED for Inventory, Quality and Integration review.** This is a
design handoff, not a callable API, migration, or current availability guarantee.
The reconciliation audit was at `a2e13184e51acdba656fe682c559585e868d0d1e`;
the reviewed source is `origin/master` at `772bd1a4362bd20c0939d1e8b13c287d708f0564`.
That source has no Inventory quality-hold command: `InventoryBalance.available`
and `allocateAvailable` use `on_hand - reserved`. Quality's sample result is not
a stock release. Issue #160 remains blocked on #362 and #376 as well as acceptance
of an Inventory enforcement contract.

### Ownership and proposed public surface

Inventory must own the authoritative held quantity, availability calculation,
hold/release history and audit. Quality owns inspection evidence and decisions;
it may retain an Inventory hold ID, but must not keep a second held-quantity or
availability ledger, write Inventory tables, or infer release from
`SAMPLE_ACCEPTABLE`. Inventory continues to require its existing authorized
writer and same-entity Platform access; this proposal creates no Quality-role
bypass.

Candidate `InventoryService` operations (names and DTO remain subject to review):

```java
InventoryQualityHold placeQualityHold(Actor actor, long entityId, String holdReference,
                                      long skuId, long binId, String batchCode,
                                      BigDecimal quantity, String unitCode,
                                      String sourceReference, String reason);
InventoryQualityHold releaseQualityHold(Actor actor, long entityId, long holdId,
                                        String releaseReference, BigDecimal quantity,
                                        String unitCode, String sourceReference, String reason);
InventoryQualityHold qualityHold(Actor actor, long entityId, long holdId);
```

The immutable read snapshot should expose the entity and physical stock identity,
original, released and remaining base quantities, state, source/reason and
append-only hold/release events (actor and event time). Resolve the target only
within `(entityId, binId, skuId, batchCode)`: the batch code is the stored lot
code for LOT, the serial for SERIAL (exactly one base unit), and `@BULK` for
BULK, which is an aggregate and must not be presented as lot traceability. Use
Catalog conversion and existing six-decimal base-unit precision. A required
source reference identifies the originating Quality inspection/result line; it
is opaque to Inventory, not a cross-module foreign key. Holds and releases do
not create movements, change on-hand or FIFO cost, or post currency/journals.

### Availability, atomicity and retries

The accepted Inventory read model must expose held quantity separately (for
example, `InventoryBalance.qualityHeld`) and calculate `available = onHand -
reserved - held`; `onHand` remains physical stock and transit remains separate.
The balance invariant is `0 <= reserved + held <= onHand`. A hold can claim only
existing, same-entity, unreserved and unheld stock; insufficient quantity,
foreign/missing bin, SKU or batch, invalid unit/quantity, or an already-reserved
serial rejects without pre-empting reservations. New reservations, direct
issues, transfer dispatches and other operations that consume available stock
must use the same held-aware check. Existing reservations remain fulfillable
because a valid hold cannot overlap their allocations. Counts or adjustments
that would violate the balance invariant must fail or use a separately accepted
Inventory disposition operation.

Inspection-required stock must be held before its first commit as available. For
receipt/output inspection, the caller must invoke Inventory posting and hold
creation inside one shared REQUIRED transaction, before commit; a committed
receipt followed by a later hold has a reservation race and is not quarantine.
Quality inspection state/history and Inventory hold/release events plus Platform
audit must likewise commit or roll back together. No `REQUIRES_NEW`, direct SQL,
or Quality-owned quantity ledger is allowed. A failed or damaged item stays held;
do not release it into availability and then scrap it in a separate transaction.
Scrap/disposal requires a separately accepted Inventory-owned physical command.

`holdReference` is the entity-scoped idempotency key: exact normalized retries
return the original hold without another held quantity, event or audit; changed
stock identity, quantity/unit, source or reason under that key rejects. The
line-level `sourceReference` is also unique per entity and stock identity, so a
changed request key cannot create a duplicate hold for the same Quality finding.
Each partial release uses a distinct entity/hold-scoped `releaseReference`; an exact
retry returns the prior result, changed payload rejects, and cumulative releases
cannot exceed remaining held quantity. A new reference is required for another
partial release. All hold, release, reservation and stock-consumption writes
serialize on Inventory's entity lock and affected balance row; quantity, event
history and audit are one transaction. A failure leaves every side effect
unchanged.

Worked partial case (base units): `onHand=10, reserved=2, held=0` gives
`available=8`. Holding 5 gives `held=5, available=3`; reserving 4 fails.
Releasing 2 gives `held=3, available=5`; reserving 4 then succeeds, leaving
`reserved=6, held=3, available=1`. No existing reservation was moved, and
`reserved + held` never exceeds 10.

Worked concurrent case: from `onHand=10, reserved=2, held=5, available=3`, a
reservation for 4 races a release of 2. If reservation acquires the entity lock
first it fails and release leaves `held=3, available=5`; if release wins first,
the reservation succeeds and leaves `reserved=6, held=3, available=1`. Both
serial orders preserve the balance invariant; neither can spend the same held
units twice.

### Review gates and evidence

The direct Quality-to-Inventory public API edge is allowed by `specs/15-quality.md`,
but Quality's current standalone POM/module descriptor does not declare it and
Quality is outside the root reactor. Add that edge only after acceptance; never
reverse the dependency or access Inventory internals. This proposal changes no
source, tests, module graph or migration. Review evidence is source inspection
at the SHA above: Inventory locks its entity row for reservation/release and
currently subtracts only reservations; Quality documents the missing gate and
has no Inventory dependency. No application tests were run for this documentation
proposal. After acceptance, a separately assigned implementation must test the
entity/lot/serial/bin and unit boundaries, quantity and retry failures, concurrent
reserve/release ordering, rollback and persisted reads.

## Additional verified contracts and limitations

Issue retry selection now normalizes repeated SKU lines and compares lot, serial,
bin, base quantity, date, description and memo. Input units may differ when Catalog
conversion gives the same base quantity. Input issue cost/expiry do not control
FIFO selection or cost. New allocation excludes inactive bins and warehouses;
existing reservations remain held until released or consumed.

Procurement API: `org.kitchensink.erp.procurement.api.ProcurementService`:
`recordReceipt(Actor, long entityId, long purchaseOrderId, String sourceKey,
String reference, LocalDate receivedOn, List<PurchaseReceiptLineRequest>) -> long`.
Receipt reads return `PurchaseReceipt` with stable id, PO id, sourceKey and lines
(orderLineNumber, SKU snapshot, quantity/unit, lot and supplier serial).
`purchaseOrder(Actor, long entityId, long purchaseOrderId)` returns supplier/currency
and current amended price plus ordered/received/returned/cancelled line snapshots.
It does not prove receipt-time price; see procurement-matching-snapshot-gap.md.
Receipt-time valuation persistence/API is pending owner/Finance agreement.
A sourceKey retry must match normalized payload, PO, date and reference. Receipt
quantities update under the entity lock; failed validation rolls the document and
line updates back. No AP invoice or physical receipt is implied by RECORDED.

Fulfillment already validates Sales reservation membership in the selected order,
SKU, quantity and Inventory ACTIVE state. Review the existing SalesReservation
and immutable order/line references with Core rather than introducing a competing
ownership implementation. Its existing partial shipment operates by selecting a
subset of whole reservations; splitting one reservation is still unavailable.
`org.kitchensink.erp.fulfillment.api.FulfillmentService` provides `shipment`,
`returnDocument`, `searchShipments`, `searchReturns` snapshots and stock-affecting
confirmation/disposition commands. Shipment/return pages now explicitly label
physical effects with pending accounting. Finance must agree cost/event read
requirements before these snapshots are described as accounting-ready.

Return cost clarification (INV-COST-01): restockable returns allocate the difference
between cumulative original issue value fractions rounded HALF_UP to cents before
and after the return. Scrapped quantities count toward the cumulative fraction but
restore zero layer value. Original issue extended cost, not its rounded six-place
unit cost, is authoritative. Example: original three units / EUR 0.02; returns of
one unit each restore 0.01, 0.00, 0.01. Accounting still needs an agreed scrap-cost
result contract; no journal is written by this correction.

Additive read proposal (PROPOSED until owner merge):
`org.kitchensink.erp.inventory.api.InventoryService.movement(Actor actor,
long entityId, long movementId) -> InventoryMovement`. Authorized entity-scoped
lookup by stable ID; no mutation or journal side effect; missing/wrong-entity ID
raises IllegalArgumentException, denied entity raises SecurityException. Existing
callers need no change. Consumers should snapshot entity functional currency with
the returned movement and preserve its ID/lineNumber rather than search reference
text. No migration or root registration needed. Database test must cover exact
snapshot equality, missing ID, denied entity and same ID under a different entity.

Stock pagination correction proposal (INV-READ-02/03, no signature change):
`InventoryService.searchStock` returns one ordered stream of physical balance rows
and synthetic zero-quantity reorder rows. A bin/SKU gets a synthetic row only when
it has no visible on-hand, reserved or in-transit balance row. Text, warehouse and
bin filters apply to both kinds before paging. Order remains SKU code, warehouse
code, bin code, batch code. LIMIT size+1 determines hasNext for the combined
stream, including empty-only pages; no extra unpaged rows are appended. Transit
stock retains its real batch row and does not gain an empty reorder duplicate.
No migration, journal, registration or consumer signature change is required.

Terminal retry checkpoint: see [terminal-retry-proposal.md](terminal-retry-proposal.md)
for intentional changed terminal error behavior, authorization, exact release reason,
transaction/idempotency and tests. No dependent production consumer is changed.

## Posting eligibility and derived reference completion

External status: PROPOSED pending owner review; implementation commits 1aa65aa and
a8f96ac on feature/logistics. InventoryService signatures and DTO shapes unchanged.

New receipt posting revalidates active destination storage and ACTIVE Catalog SKUs
under the entity lock before writing physical effects. Failed receipt remains DRAFT;
reactivation permits retry, while permanently discontinued items require cancellation/
replacement. Transfer dispatch revalidates both endpoints; transfer receipt requires
active destination storage but may finish already-dispatched, retired-SKU stock from
an inactive source. Failure preserves transit/captured cost and serial state.
Historical successful posting/dispatch/receipt retries still return the original
movement ID before current eligibility checks, and actor/entity checks remain first.
No journal, migration, consumer signature or module edge changes.

Accepted public document/reservation reference limit remains 20 normalized ASCII
business-code characters. Derived movement references may include RSV- prefixes or
-OUT/-IN/-REV/-VAR suffixes and fit the existing 40-character event column. Maximum
business refs no longer create unpostable reservations/transfers/counts. Text and
source identities are unchanged; no truncation/re-keying/backfill. Financial source
identity remains entity + movement ID (+ line), not parsing these human references.

Focused Inventory verify/Javadoc passes at both commits: 64 and 68 tests, zero
failures/errors/skips. The combined immutable full verification at a8f96ac passed 370 tests with zero
failures/errors/skips, including 13 packaged DistributionIT tests. See status for
exact source, archive, logs and remaining coverage/financial-integration limits.

## Serialized base quantity validation

External status: PROPOSED pending owner review; implementation bbb83d6 on
feature/logistics. Inventory signatures, units and return DTOs are unchanged.
Receipt/issue/transfer, reservation and adjustment validate exact converted base
quantity against supplied serial count using BigDecimal comparison, without integer
narrowing. Non-whole/mismatched quantities, including values outside int range,
reject with IllegalArgumentException before persisted effects. A fractional package
input remains valid when conversion yields whole base units (0.5 PAIR = 1 EA).
No new rounding, input precision, source identity, schema or journal path.

Real service/form tests verify failure/recovery, stock/cost/retry preservation and
public boundary/isolation matrices. Combined exact bbb83d6 clean verify passed
386 tests with zero failures/errors/skips, DistributionIT 13. Inventory service
coverage 95.41% lines/85.79% branches; whole financial integration remains pending.

## Scalar and parcel persistence bounds

External status: PROPOSED pending owner review. Local implementation
053806cf391ac1943bd7f5c4cf637ca4081d1b5c (Inventory) and
52c44340a5621ab53ca4995e2f303e117b31f650 (Fulfillment). Signatures, DTO shapes,
entity scope, role checks and REQUIRED transaction ownership are unchanged.
See inventory-numeric-range-proposal.md and parcel-numeric-range-proposal.md.

Inventory input/converted quantities and nonnegative base-unit costs have maximum
9999999999999.999999 at existing six-place precision; rounded captured line/layer
value maximum 99999999999999999.99 at existing HALF_UP cents. An oversized derived
value rolls the entire posting back, including previous lines. Aggregate valuation
is not limited to one captured line. Existing cumulative bin-capacity constraints
and rollback remain. Stable movement/line and reservation IDs are unchanged;
no journal or new idempotency key semantics.

FulfillmentService.createParcel retains positive exact measurements: weight maximum
999999999.999 kg (three places), each dimension maximum 9999999999.99 cm (two).
Invalid fields raise IllegalArgumentException before parcel/audit effects; exact
maxima remain valid. Failed references remain reusable; successful duplicate parcel
references retain their existing rejection behavior. No rounding, stock movement,
carrier network call, schema expansion or registration required. Later derived
values/rates must independently fit their own result representation.

Combined immutable Java 25 clean verify at 52c4434 passed 406/0/0/0, including
13 packaged acceptance tests. Service/form maximum, one-past, positivity/precision,
transaction rollback/recovery and unchanged physical evidence are verified. No
external acceptance, full scope completion or coupled financial E2E is claimed.

## Procurement catalog collision and dated approval FX

External status: PROPOSED pending owner review. Local implementations
42ea2f1043de141267f0457da2c7896ef72a8e05 (catalog collision) and
1dae9e745e208985c3983924dfc47d39aedc495e (dated FX). No public signature/DTO,
module edge, transaction ownership or schema changes.

`org.kitchensink.erp.procurement.api.ProcurementService.setSupplierCatalogItem`
retains the supplier/SKU ID on replacement. A normalized item-code collision with
another SKU under the same entity/supplier raises IllegalArgumentException on
both insert and update; either failure preserves snapshots and audit. The same
item code under another supplier remains valid. No idempotency is added to catalog
creation beyond the existing replaceable supplier/SKU identity.

`ProcurementService.submitRequisition(Actor,long,long)` and
`submitPurchaseOrder(Actor,long,long)` select the latest explicit source/functional
FX rate on/before submission date or PO order date, respectively, across Pricing's
supported public pages. At USD 100, rates 0.90000000 / 0.80000000 capture EUR 90.00 /
80.00. Missing dated FX preserves drafts; explicit observations permit recovery.
Subsequent observations do not recalculate approval snapshots. Existing requisition
rounding is preserved; the README / PC-005 discrepancy is recorded for owner
resolution in handoff. Pricing page ceiling still applies; a targeted as-of read
for larger histories requires its owner, not private table access. No journals.

## Fulfillment return input and exact paging

External status: PROPOSED pending owner review. Local implementations
ee83b24b7e9892e7e0ffb0ec84c94e5db80767d4 (return input) and
347bfde769a0e015809d40cd817005127c21c3a7 (paging/read matrix). Existing signatures,
entity/role checks, REQUIRED transactions, source IDs and physical policies remain.

`org.kitchensink.erp.fulfillment.api.FulfillmentService.receiveReturn(Actor,long,
String,long,List<ReturnLineRequest>) -> long` rejects null list/line as
IllegalArgumentException before receipt/quarantine/history/audit/stock effects.
The failed reference remains available for a corrected approved partial receipt;
exact normalized retries retain the original ID. Quarantine does not add available
stock. Inventory remains the physical disposition owner; no journal is written.

`FulfillmentService.searchPickWaves`, `searchShipments`, `searchReturns` and
`searchExceptions` retain existing nonnegative page/size validation (size 1–100,
page × size at most signed-int max). hasNext uses `(page + 1L) × size < total`;
maximum accepted offset returns an empty page with hasNext=false. Search text,
ordering, lifecycle filtering and read permissions are unchanged. No migration,
registration, new retry identity or consumer update is required.

Public real database/service/form tests cover failure/recovery, no changed effects,
source genealogy, all search families and cross-entity immutable reads. Inventory,
Procurement and Fulfillment measured service/module coverage floors are met in the
combined 347bfde pin. Coverage does not establish financial integration or external
contract acceptance. Coupled receipt/COGS/return journal E2E remains Integration's
pending workflow, with Core reservation and Finance receipt-value contracts needed.

## Append-only correction: Inventory quality-hold receipt boundary (#506)

**Status: CORRECTED PROPOSAL, pending affected-owner acceptance.** This addendum
preserves the original #412 proposal unchanged. It corrects the exact reviewed
proposal blob `8a1d61cf56ea990e6276af23cfe82dbe995c6f5c` at audit baseline
`3a77b5b2c754cdfad08219c9b207a9f0065ed41f`, following Integration's #468
**REVISE**. Source/spec review of the current integrated baseline was performed at
`cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2`; this is not evidence that the proposed
commands exist or are accepted.

### Current module and behavior boundary

The direct Quality-to-Inventory edge is allowed by `specs/00-architecture.md` and
exists in both `erp-quality/pom.xml` and Quality's JPMS descriptor at the reviewed
baseline. Inventory has no reverse Quality dependency. Quality is still outside
the root Maven reactor and canonical application composition, and has no integrated
HTTP route. The existing Quality receipt-plan service accepts only posted receipt
lines and records findings; it neither holds nor releases stock. Inventory's
`postReceipt` and `/inventory/receipts/{id}/post` path post physical stock without
an inspection gate or hold. No public hold, release, or disposition API is
currently available. Earlier statements in this proposal that Quality lacks the
Inventory module edge describe the older `772bd1a` baseline only and are superseded
by this correction.

### Inspection-required receipt entrypoint and atomicity

For a future implementation, the public orchestration owner is Quality, which
already depends on Inventory. Add a `QualityReceiptInspectionService` operation
such as `postReceiptForInspection(Actor actor, long entityId, long receiptId,
List<QualityInspectionPlanRequest> plans)`. It is the only application entrypoint
for an inspection-required receipt. The receipt must carry an immutable
inspection-required marker while still a draft; the requirement cannot be inferred
after posting or supplied only by the HTTP form. Under one outer Spring
`REQUIRED` transaction, the operation validates entity, receipt, bin and complete
line coverage, then calls a new Inventory-owned
`postReceiptWithQualityHolds(...)` command. That command posts the receipt and
places holds for every required line before returning. Quality then opens the
finding-only plan(s) against the uncommitted `POSTED` receipt through
`QualityInspectionPlanService.openPlan`; the plan records the same receipt and
line identities. The hold's opaque `sourceReference` identifies the immutable
Inventory receipt ID and line number, not a plan line that does not exist when the
first hold is created. Resolve the bin from the Inventory receipt header and use
the receipt line's stored SKU, lot/serial identity and base quantity; do not accept
caller-substituted physical identity.

The ordinary `InventoryService.postReceipt` service and
`POST /inventory/receipts/{id}/post` route must reject a draft marked
inspection-required, including when called without the Quality orchestration;
the guard belongs in the Inventory service as well as the route. The specialized
Inventory command is not exposed as a direct HTTP posting route. Exact retries
must return the original movement, plan and hold results only when the complete
original payload and all holds match. Any posting, hold, plan, audit or validation
failure rolls the receipt status, movement, on-hand quantity, holds, plan history
and audit back together. No `REQUIRES_NEW`, after-commit hold, direct SQL or
committed-then-quarantined interval is permitted. This remains a proposed contract;
the existing direct post behavior is unchanged until a separately assigned,
accepted implementation and application wiring land.

When implemented, Inventory alone owns held quantity and computes
`available = onHand - reserved - held`, preserving
`0 <= reserved + held <= onHand`; all receipt, hold and availability checks are
entity-scoped and serialize with reservations and stock consumption. A hold does
not alter physical on-hand or FIFO cost.

### Disposition, serial fan-out and other inspected inflows

`SAMPLE_ACCEPTABLE` remains a finding only. A separate persisted, entity-scoped
Quality disposition command/event must identify its authorized actor, evidence,
plan/receipt line and exact positive base quantity. Only an explicit authorized
`RELEASE` disposition may invoke Inventory's release command; it does so in the
same `REQUIRED` transaction and under Inventory's entity/balance serialization.
An exact disposition retry returns its original immutable event and result even
after later partial releases; changed payload under the same reference rejects.
Unaccepted, rejected or damaged quantity stays held. A `SCRAP` disposition uses a
separate Inventory-owned physical disposal command that removes the held quantity
without making it available first; release-then-issue/adjust is not an allowed
substitute.

For a receipt line containing multiple SERIAL items, expand the stored serials in
Inventory's canonical serial order and create one one-base-unit hold per serial.
Use a stable composite idempotency identity `(entityId, receiptId, lineNumber,
canonicalSerial)` for each hold, not a display reference that can be truncated or
reordered. Create every hold for the receipt in the same posting transaction; a
duplicate, invalid or failed serial aborts the whole receipt, all holds and all
plans. A disposition covering multiple serials uses the same canonical ordering,
with a stable per-serial release identity derived from the disposition event. Its
exact retry returns each original release result, not a later aggregate hold
snapshot; changed serial set, quantity, evidence or disposition rejects. The
composite identities and immutable per-event results must be persisted so replay
remains deterministic after subsequent releases.

This receipt contract does not silently cover customer returns. Today
`InventoryService.receiveReturn(restockable=true)` adds returned stock to
availability. If a restockable return requires inspection, it needs a separate
return-specific pre-commit hold path and a guard against direct available posting
before it can be described as quarantined. No Quality finding alone changes that
behavior. Inventory remains the sole owner of held quantity, availability,
physical stock and cost; holds do not alter on-hand or FIFO value or create a
journal. Issues #376 and #160 remain blocked pending affected-owner acceptance and
actual implementation/integration; this corrected proposal grants no API or
application behavior.

## Follow-up correction: source for inspection-required receipt marker (#506)

**Status: owner decision requested; not accepted.** This append-only follow-up
responds to Manufacturing/Quality's #467 **REVISE** on the corrected proposal
blob `710256b2fe94a0d134761768b7f08bb5ae381842`. The integrated source reviewed
for this correction is `79da33b94326902f81ed86ed0e7817e370f85fd3`. It preserves
the earlier proposal and records the remaining policy choice without selecting
an owner or granting an API.

### Current integrated boundary and evidence

At the reviewed source, Quality is in the root Maven reactor (`pom.xml`), is a
dependency of `erp-app`, is required by the app's JPMS descriptor, and its
configuration is imported by `KitchenSinkApplication`; the app also discovers
Quality migrations through its Flyway locations. Quality has the allowed
direct Inventory dependency. It still has no Quality-owned HTTP controller.
This supersedes the earlier statement in the preceding addendum that Quality
was outside the root reactor and canonical application composition; it does
not change the remaining receipt-posting boundary.

The current `InventoryService.createReceipt`/`postReceipt` contract has no
inspection-required field or trusted-policy result. `InventoryController`'s
`POST /inventory/receipts/{id}/post` calls `InventoryService.postReceipt`
directly. `QualityInspectionPlanService.openPlan` accepts an already-posted
receipt line and persists findings only. `specs/07-procurement.md` defines
receipt rules but no inspection trigger; `specs/15-quality.md` requires
inspection and quarantine workflows but does not define the authority that
selects an inbound receipt for inspection. Therefore a UI flag, an omitted
marker, or opening a plan after posting cannot establish the trusted decision.
The direct-post bypass identified by #467 remains possible today.

### Trusted-source alternatives for affected-owner decision

No current integrated contract identifies whether the inspection requirement
comes from the purchase commitment, a Quality policy, or an entity-wide
receiving rule. The following are alternatives for the affected owners to
accept, revise or replace; none is selected by this proposal:

1. **Procurement-owned source snapshot:** Procurement determines the requirement
   from an accepted, versioned supplier/contract or purchase-order-line rule and
   snapshots its source and result onto the receipt before inventory posting.
   This fits Procurement's ownership of supplier contracts, purchase orders and
   receipt records, but no such inspection rule or snapshot currently exists.
2. **Quality-owned policy decision:** Quality owns a versioned, entity-scoped
   inspection policy and evaluates the trusted receipt context before posting;
   the result is persisted with the draft and passed through the approved
   Quality orchestration. The existing finding-only `openPlan` is not that
   policy service and cannot determine the requirement after posting.
3. **Entity receiving policy:** the owners designate an entity-level policy
   owner and decide whether inspection is required by default, including who
   may authorize documented exceptions. The default and exception authority
   must be explicit; neither is implied by current specifications.

The affected owners must identify the authoritative inputs, policy owner and
revision/effective date, where the decision is persisted, and who may correct
or override it before posting. Inventory remains the owner of physical stock
and must not silently become the owner of Quality policy.

### Enforcement invariants required under any selected source

- Every draft must have an authoritative, entity-scoped decision of
  `REQUIRED` or `NOT_REQUIRED` before it can be posted. Absence, lookup failure
  or an unrecognized source is not equivalent to `NOT_REQUIRED`; it must fail
  closed. A caller-supplied boolean, form value, or mutable request field is
  not authority.
- The decision and its source/revision are stored immutably with the draft.
  No direct Inventory API or HTTP caller may omit, clear or downgrade a
  `REQUIRED` decision. Any permitted correction before posting must use the
  designated source owner, retain an audit trail, and re-evaluate the gate.
- Both `InventoryService.postReceipt` and
  `POST /inventory/receipts/{id}/post` must enforce the same trusted decision.
  A `REQUIRED` receipt can post only through the accepted Quality-owned
  orchestration that creates its plan and Inventory holds before commit; a
  `NOT_REQUIRED` receipt may use the ordinary path only after the authoritative
  decision is verified. Posting, holds, plans and audit remain one
  `REQUIRED` transaction as specified above.

Inventory, Procurement, Quality and Integration owners: please record
**ACCEPT** or **REVISE** against this exact source/document revision and name
the selected policy owner/source, including any exceptions and enforcement
mechanism. Until that acceptance and the real producer/gate APIs are available,
this remains a proposal only; issues #376 and #160 remain blocked. No
application behavior or public API is changed by this correction.

## Append-only owner-decision correction: trusted inspection policy (#506)

**Status: CORRECTED PROPOSAL, pending exact-revision affected-owner acceptance.**
This addendum records the owner decision in #506 comment `7815979737` against the
integrated source `245ab3ab90f11316fc06f56b472faa12124c22c3` and preceding
document blob `8f5da517cac24c9c8aae44a6c9dfff2fb316a362`. It preserves both earlier
addenda, does not convert the proposal into an accepted API, and does not change
application behavior.

### Selected source and immutable receipt snapshot

Quality owns the effective-dated inspection-required policy. Its lookup is scoped
by legal entity and item, with supplier as an optional policy key, and evaluates
the policy in effect on the receipt date. In a future accepted implementation,
Inventory obtains the authoritative `REQUIRED` or `NOT_REQUIRED` result when it
creates a receipt draft and persists the decision with its policy identity/revision
as an immutable snapshot. A later policy change does not recalculate an existing
receipt's snapshot. A caller, request body, or HTTP form cannot set, omit,
downgrade, or replace this decision.

If the verifier is unavailable, the policy result is absent or unrecognized, or
the source cannot establish an authoritative decision, receipt creation/posting
fails closed; none of those conditions means `NOT_REQUIRED`. This selected source
replaces the preceding addendum's unselected Procurement-owned snapshot and
entity-wide receiving-policy alternatives. Policy precedence when both
supplier-specific and item-only rules match, and treatment of a receipt-date
amendment or pre-existing draft without a snapshot, remain unresolved and require
affected-owner agreement before implementation.

### Dependency direction and posting enforcement

At source `245ab3ab`, the integrated `erp-quality/pom.xml` depends on Inventory,
`erp-app` imports `QualityConfiguration`, and `specs/00-architecture.md` permits
`quality → inventory` but no reverse edge. The current `InventoryController` route
calls `InventoryService.postReceipt` directly, while the current
`QualityInspectionPlanService.openPlan` accepts an already-posted receipt and
records findings only; neither supplies the selected policy or marker. These are
current-state facts, not an implemented inspection gate.

The future Inventory API defines a small public verifier contract; Quality
implements it, and application composition supplies that implementation. Inventory
must not depend on Quality or read Quality-owned tables. If the verifier cannot
return an authoritative result, Inventory fails closed.

The future implementation must make both `InventoryService.postReceipt` and
`POST /inventory/receipts/{id}/post` enforce the persisted snapshot, so neither the
direct service call nor HTTP route can bypass inspection. Only the future accepted
Quality orchestration may post a `REQUIRED` receipt while creating its inspection
plan and Inventory holds in the same `REQUIRED` transaction. An ordinary post is
available only for a receipt with a verified `NOT_REQUIRED` snapshot. The existing
atomicity, entity-scope, exact-retry, held-availability and rollback requirements
in the preceding proposal remain unchanged.

### Quality-only exceptions and review gate

Only a Quality-authorized operation may override or waive a `REQUIRED` decision;
it must record the authorized actor, a reason and an audit event. Procurement and
Inventory cannot clear or downgrade the decision. The original source snapshot
remains immutable; an override is a separate auditable decision, not an edit to
the captured policy result. Exact authorization rules and which circumstances
permit an override remain subject to affected-owner review.

Inventory, Procurement, Quality and Integration owners: record **ACCEPT** or
**REVISE** against the exact corrected document revision, including any resolution
of the remaining policy questions above. The owner's source selection is not
affected-owner acceptance. Until those reviews and the actual producer/verifier
gate are accepted and integrated, this remains a proposal only; issues #376 and
#160 stay blocked. No interface signature, schema, service, route or implementation
is authorized by this addendum.

## Append-only correction: receipt context, Workflow ownership, and acceptance gates (#506)

**Status: CORRECTED PROPOSAL; pending exact-revision affected-owner acceptance.**
This addendum responds to the Manufacturing/Quality **REVISE** on #675 and
Integration **REVISE** on #676 for proposal blob
`423de8d4c88555ad604f8dc957e2dd7c31af8130` (comments `7839932068` and
`7842871330`). It preserves the earlier proposal history and the owner-selected
Quality policy from #506 comment `7815979737`; that owner selection is not
affected-owner acceptance. This correction supersedes the earlier proposal of
Quality as the public receipt-posting orchestrator and the assumption that
`InventoryService.createReceipt` alone can resolve every supplier-keyed policy.
It does not authorize an API, migration, route, or application behavior.

### Trusted receipt context and policy resolution

Quality remains the proposed owner of the effective-dated inspection-required
policy, scoped at least by entity and item, with supplier as an optional key.
Affected owners still must select deterministic behavior when item-only and
supplier-specific policies both match (for example, explicit supplier override
or a defined restrictive combination), and define how ties and missing matches
are handled. Until that rule is accepted, an ambiguous or unresolved result is
not `NOT_REQUIRED` and cannot pass the posting gate.

The current `InventoryService.createReceipt` receives no supplier identity.
`PurchaseReceipt` stores its `purchaseOrderId`, and the entity-scoped
`ProcurementService.purchaseOrder` result contains the supplier identity. A
candidate trusted path is for Workflow to resolve the persisted Procurement
receipt and its same-entity purchase order, validate their line relationship,
and supply that canonical supplier context to Quality. A request parameter,
HTTP form, memo, or caller-selected supplier ID is not proof. For a standalone
Inventory draft without a trusted Procurement source, supplier-specific policy
cannot be inferred; it may proceed only if an accepted policy explicitly
supports supplierless evaluation. Otherwise it remains unclassified and fails
closed. The exact source link and supplierless rule require Procurement,
Quality, Inventory, and Workflow acceptance.

The policy decision, source identity, policy revision, effective date, and
trusted context must be immutably captured with the Inventory draft before it
can be posted. The earlier wording that this always happens inside the current
`createReceipt` call is withdrawn: that API has neither the supplier context nor
a trusted Procurement link. A future Workflow-created or Workflow-associated
draft must establish the authoritative decision before posting; an unclassified
draft cannot be treated as non-required. A later policy edit does not silently
rewrite an already captured decision.

### Amendments, legacy drafts, cancellation, and migrations

If a future draft amendment changes the item, trusted supplier, or receipt date,
it must invalidate the posting eligibility of the old decision and require a
newly authorized decision snapshot before posting. The entity association is
immutable; a cross-entity correction requires cancellation and recreation under
the correct entity. The prior decision and any inspection plan remain auditable
history; no caller may edit or clear the snapshot. Owners must still decide
whether the new effective-date lookup is based on the original or amended receipt
date, how a linked plan is invalidated, and how a purchase-order amendment
affects an already recorded Procurement receipt. Until then, affected
amendments fail closed rather than silently retaining or recalculating a
decision.

A legacy Inventory draft without an authoritative snapshot is not implicitly
`NOT_REQUIRED`. Candidate safe handling is either (a) an explicit, audited
re-evaluation from a trusted source under the accepted policy, or (b) cancellation
and recreation through the accepted Workflow path. The owners must choose and
test the rule; bulk backfill must not guess. Any required persistence change
uses a new append-only migration in the owning module's reserved version block;
applied migrations, including the licensed baseline, remain immutable. The
Inventory migration must not manufacture a negative policy decision for old rows.

Cancelling an unposted required draft must not clear its source or policy history.
If a Quality plan or Workflow link exists, cancellation must be coordinated by
Workflow with the owning Quality and Inventory operations in one transaction;
it creates no stock or journal effect. A posted/held receipt cannot be cancelled
to free stock: it requires an explicitly authorized compensating Workflow path.
Demo-data and other seeding paths must use the same verified policy and
orchestration contracts, or omit the required receipt; they may not inject a
marker, default an absent verifier to `NOT_REQUIRED`, or bypass the gate.

### Workflow-owned pre-commit receipt entrypoint

The public application orchestration belongs to Workflow, consistent with
`specs/00-architecture.md` and the persisted `PurchaseReceipt` contract that
defers Inventory posting to Workflow. The earlier candidate
`QualityReceiptInspectionService.postReceiptForInspection(...)` is superseded
as the public entrypoint. A candidate Workflow operation is
`ReceiptPostingWorkflowService.postReceiptForInspection(...)`. This is the
proposed name; no method signature or DTO is accepted. The operation must bind
the canonical Procurement source, trusted supplier, Inventory draft, and exact
same-entity line mapping. It cannot trust caller-supplied lines or policy flags
as authorization.

For a `REQUIRED` receipt, the Workflow operation is the only proposed posting
entrypoint. Under one outer Spring `REQUIRED` transaction it validates the
Procurement and Inventory source identities; obtains Quality's decision for the
trusted context; persists that decision with the Inventory draft; asks Inventory
to post the physical receipt and create every required hold before commit; opens
the Quality inspection plan against the uncommitted receipt; records the
Workflow source link; and posts the configured Accounting receipt journal in
that same transaction. Accounting alone owns the journal, and Inventory's
physical posting command writes no journal. No `REQUIRES_NEW`, after-commit
hold, direct table write, or interval with required stock available is allowed.
The already-recorded Procurement receipt remains pending if this later posting
transaction rolls back; its source event is not deleted or rewritten.

The candidate Inventory held-post command is always physically fail-closed: it
places required quantity on hold, never accepts a caller-set marker, and cannot
release or make the quantity available. It is not a second HTTP endpoint or a
complete financial posting path. The ordinary `InventoryService.postReceipt`
and `POST /inventory/receipts/{id}/post` must reject required or unclassified
receipts; the route must delegate to the Workflow entrypoint or visibly reject,
never call ordinary posting as a fallback. An ordinary Inventory-only post
continues to have no journal and cannot represent a completed procurement
receipt. Any separate non-financial, verified `NOT_REQUIRED` path remains
subject to owner acceptance and must not bypass Workflow for coupled financial
effects.

Any failure in policy verification, Inventory posting/holds, Quality plan
creation, Workflow linkage, Accounting journal, or audit rolls back the writes
in that outer transaction. Exact retries return the same complete source,
decision, movement, hold, plan, and journal result; changed or untrusted source
payloads reject before effects. The prior canonical serial fan-out, per-serial
idempotency, explicit `RELEASE` versus finding-only `SAMPLE_ACCEPTABLE`, and
held-availability invariants remain proposed requirements, not implemented
behavior.

### Verifier wiring, authorization, and paths outside this proposal

Inventory must define the public verifier boundary; Quality may implement it
using Quality-owned policy data, and the application composition root must wire
it. The verifier must not query another module's tables or call back into
`InventoryService`. A missing verifier, failed lookup, unrecognized result, or
foreign-entity context does not establish `NOT_REQUIRED`; the operation fails
closed before mutation. Inventory-only tests need an explicit deterministic
verifier rather than a production fallback. The demo-data path must also be
covered. Current `InventoryConfiguration` constructs Inventory without a
verifier, and current Workflow has no receipt-posting service for this flow;
its required Quality, Inventory, and Procurement wiring remains unimplemented.
The permitted direction is Workflow to Quality, Inventory, Procurement, and
Accounting, with Quality to Inventory; Inventory must not depend on Quality.
At current integrated `origin/master` `58fadf44`, Quality is registered in the
root Maven reactor and app imports `QualityConfiguration`; Quality's POM and
JPMS descriptor require Inventory and Procurement, while Inventory has no
Quality dependency. Workflow already depends on Accounting but currently has
no receipt-posting service or direct Maven/JPMS dependencies on Quality,
Inventory, or Procurement. The allowed dependency map permits those future
Workflow edges; composition and runtime wiring remain unimplemented.

The current Platform actor model has only `ADMIN` and `VIEWER`, and
`PlatformService.recordAuditEvent` is an audit facility, not a
quality-override permission. Before any exception to `REQUIRED` is available,
Quality and Platform must define a named authorization capability, permitted
circumstances and timing, any distinct approver/separation-of-duties rule, and
the evidence required. An administrator role or audit record alone is not
authorization. The original policy snapshot remains immutable; any approved
override is a separate Quality-owned decision, authorized and audited in the
same transaction. Until that rule exists, no override or waiver is available.

This receipt proposal does not protect all inbound stock writers. In particular,
current `receiveReturn(restockable=true)` adds returned stock to availability;
it needs a separately accepted return-specific policy, hold path, and direct
service/HTTP guard before any global no-bypass claim. The ordinary receipt
cancellation route and every demo-data posting path likewise require the rules
above. These paths are not made safe by a receipt-only verifier.

### Required future regressions and remaining owner decisions

Before implementation can be presented as complete, public service, Workflow,
HTTP, database, and integrated tests must cover: policy precedence and effective
dates; missing, ambiguous, foreign, or forged supplier context; item-only
standalone receipt behavior; receipt-date and trusted-source amendments; legacy
draft handling and append-only migration; absent/failing verifier; direct
service and HTTP rejection of required/unclassified drafts; exact retry and
changed retry; cancellation; all-serial atomic holds; `SAMPLE_ACCEPTABLE` not
releasing stock; the named override permission and unauthorized attempts; and
failure injection/rollback across Inventory, Quality, Workflow, Accounting, and
audit. Demo seeding must exercise a verified path. Restockable returns require
their own acceptance/tests and remain outside this receipt contract. These are
future requirements; no application tests or posting implementation are
claimed by this documentation correction.

Quality must accept policy precedence, amendment/legacy rules, release and
override authority; Procurement with Inventory must accept supplier provenance,
receipt source/line linkage, and snapshot migration; Workflow/Integration must
accept the sole application entrypoint, service/HTTP guards, transaction and
module wiring; Finance/Accounting must accept the journal mapping; Core must
accept composition; and Logistics/Quality must assign and resolve the
return-specific gate. Until the affected owners accept this exact revision and
the real producer, verifier, and posting integration are available, this
proposal remains **PROPOSED**. Issues #376 and #160 remain blocked. No
API, schema, migration, permission, or runtime behavior is available from this
document.

## Append-only status: Inventory quality-hold/release implementation (#376)

**Status: Inventory side AVAILABLE once this change is merged; receipt gate still PROPOSED.**
`InventoryService.placeQualityHold`, `releaseQualityHold` and `qualityHold`, with
`InventoryBalance.qualityHeld` and migration `V06002__inventory_quality_hold.sql`, implement the
availability, reservation/consumption enforcement, partial release, idempotency and source/history
rules of the #412 proposal as written (signatures as in that proposal; `InventoryQualityHold` and
`InventoryQualityHoldEvent` are the public snapshots). Not implemented and not claimed: the
inspection-required receipt marker/verifier, `postReceiptWithQualityHolds`, the guard on ordinary
`postReceipt`, Workflow/Quality orchestration, override or scrap disposition, and restockable returns.
Issue #160 and those pieces remain blocked on their own owners. Until the pre-commit held receipt
command exists, a caller that posts a receipt and then places a hold still has the reservation race
described above; this change does not make that sequence quarantine.
