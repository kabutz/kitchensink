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
| Consume | `long fulfillReservation(Actor, long entityId, long reservationId)` | ACTIVE to FULFILLED; whole allocations; terminal retry returns original movement ID |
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
