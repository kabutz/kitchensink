<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory

AI-generated educational example. Not production software.

`erp-inventory` owns entity-scoped warehouses, bins, balances, FIFO layers,
receipts, reservations, transfers, counts, returns, adjustments, reorder points
and immutable movement history. Its direct first-party dependencies are
foundation, platform and Catalog. It does not depend on Accounting or write any
other module's tables.

## Operating policy

All stored quantities use the SKU base unit at six decimal places. A submitted
quantity is converted through Catalog's public unit contract and rounded once
to six places using `HALF_UP`. Unit cost is per base unit; a layer's value is
rounded to cents using `HALF_UP`. For example, receiving 2 PACK at 6 base units
per PACK and EUR 2.00 per base unit creates 12 units and EUR 24.00 of stock.

Issues consume eligible FIFO layers in received order; partial consumption
apportions the layer's remaining value and retains the exact remainder for
later picks. A quantity of 10 at EUR 4.00 followed by a receipt of 5 at EUR
6.00, then an issue of 12, costs EUR 52.00 and leaves 3 units valued at EUR
18.00. Available quantity is `on_hand - reserved`; in-transit quantity is
reported separately and is not available at the destination before receipt.

Lot allocation uses FEFO by expiry and then FIFO, and rejects expired stock at
the requested movement date. Serial receipt creates one unit and one batch
per serial; a serial already posted for that SKU cannot be received again.
Transfers move allocated FIFO costs into transit at dispatch and create
destination layers at receipt. Both steps are local transactions. A return
references an issued movement line and cannot exceed its remaining unreturned
quantity; a restockable return restores the captured issue cost. Ordinary
returns require a verified-unlinked source line; linked and unknown lines are
rejected before even an exact return retry. Counts snapshot expected balances
when opened and post only recorded variances.

WIP-linked production allocations and unused-material returns share the
source line's cumulative base quantity and allocated cents. For an original
issue quantity `Q` and value `V`, each event receives
`round(V × cumulative quantity / Q, 2, HALF_UP) − previously allocated value`,
so event order cannot change total source cost. With five units valued at EUR
50.00, production of four units and a one-unit return allocate EUR 40.00 and
EUR 10.00 in either order. A non-restockable WIP return records its source
cost in the event but creates a zero-value physical movement; zero-cent
dispositions are persisted as well.

## WIP source-line provenance

Each new `ISSUE` and fulfilled `RESERVATION` movement line has one Inventory-owned
source-state row. New lines start `VERIFIED_UNLINKED`; `establishWipSourceLink`
uses the optional `InventoryWipSourceVerifier` port to validate and persist the
exact Workflow event and work-order/run/material-line identifiers. The source
line lock serializes linking with ordinary returns, and a link is rejected if
any ordinary return has already committed.

An older issue line without a source-state row is `UNKNOWN`, not implicitly
unlinked. `V06003` does not backfill legacy lines, and ordinary `receiveReturn`
and `/inventory/returns` reject `LINKED` and `UNKNOWN` lines before saved-result
lookup. `recordWipProductionDisposition` and `receiveWipLinkedReturn` require
an exact Workflow authorization from the optional verifier, append durable
source-line events, and update the shared cumulative totals atomically. The
canonical app does not yet provide a Workflow disposition adapter, so these
commands fail closed when no verifier is configured; they create no
finished-goods movements or accounting journals.

Document transitions:

| Document | Allowed transitions | Effect |
| --- | --- | --- |
| Receipt | DRAFT → POSTED or CANCELLED | Posting adds stock, FIFO layers and a movement atomically. |
| Transfer | DRAFT → DISPATCHED → RECEIVED; DRAFT → CANCELLED | Dispatch consumes source stock and records transit; receipt is the compensating destination event. |
| Reservation | ACTIVE → RELEASED or FULFILLED | Release frees availability; fulfillment issues the reserved allocations. |
| Count | DRAFT → POSTED or CANCELLED | Posting applies recorded variances and records movement/history atomically. |
| Movement | Immutable after posting | Correct an issue with a bounded return or compensating adjustment/transfer; no posted movement is edited or deleted. |

Receipt, transfer and count detail pages show a revision-ordered status timeline
from `inventory_document_history`, including the stored actor, event time rendered
in the entity timezone and reason. `InventoryService.documentHistory(actor, entityId, documentType,
documentId)` checks entity access and document ownership and returns only these
three document types; reservation history is not exposed by this query. The
timeline is lifecycle history, not a new approval gate or a per-field audit of
draft count-line edits.

Only administrators mutate inventory. Read access is checked through Platform
for every entity-scoped operation, and each mutation plus its Platform audit
event shares a local transaction. Entity-row locking serializes balance
mutations, including concurrent issue attempts. These local personas are a
teaching convenience, not production authentication.

The module migrations are `V06001__inventory_stock_control.sql`, the append-only
`V06002__inventory_quality_hold.sql` (quality holds, see below),
`V06003__inventory_wip_disposition_state.sql`, and
`V06004__inventory_wip_disposition_events.sql`. See
`docs/business-rules.md` for rule-to-test evidence,
`docs/data-dictionary.md` for schema ownership,
`docs/data-ownership.md` for transaction and integration boundaries, and
`docs/user-guide.md` for operator steps. Physical movements do not create
accounting entries. Receipt/accrual, shipment/COGS, procurement, sales and
other cross-module effects are deferred to Workflow in prompt 23.

## Retry and allocation checkpoint

See [contract handoff](../docs/agents/logistics/contracts.md) for owner review.

## Receipt and reservation workflow

1. Select the intended legal entity and administrator persona. Open Inventory.
2. Create an active warehouse and bin. Choose an active Catalog SKU and supported
   unit. Receive stock through a draft receipt; review its date, quantity, lot or
   serial identifiers and base-unit cost before posting.
3. Post the receipt. Physical stock, FIFO layers, history and audit commit together.
   Repeating post for the same receipt returns the original movement identifier;
   a cancelled receipt remains forbidden. A posting failure rolls back the effect.
4. Reserve a quantity with a unique reference. New allocations use active storage,
   exclude lots expired at the reservation date, and cannot exceed unreserved stock.
   Dated lots use FEFO and undated stock FIFO. A read before reserving does not
   guarantee availability; the reservation command performs the synchronized check.
5. Release an ACTIVE reservation if demand is cancelled, or fulfill it to consume
   its exact allocations. Current consumption is whole-reservation only. Neither
   action posts COGS. Successful terminal retries reuse the original result; release
   retries must keep the original normalized reason.

Inactive bins and warehouses retain visible physical stock and valuation. Their
stock cannot satisfy new reservations. Disabling storage does not cancel existing
reservations. Transfers proceed DRAFT → DISPATCHED → RECEIVED; dispatched units
are reported in transit at the destination and are unavailable until receipt.
Counts and adjustments have irreversible physical effects; use documented
compensating operations rather than editing posted movement rows.

## Quantities and cost

On-hand is physical quantity in a bin. Reserved is the part held by ACTIVE
reservations. The dashboard's available balance is on-hand minus reserved;
allocation applies additional expiration and storage-activity eligibility checks.
In-transit is separate from on-hand. Never sum available and reserved as separate
physical assets. All persisted quantities are base units with six decimals.

FIFO partial value = remaining layer value × issued quantity / remaining layer
quantity, HALF_UP to cents; final depletion takes the exact remaining layer value.
For EUR 400.00 over 10 units, consuming 3 costs EUR 120.00 and leaves 7 / EUR 280.00.
A two-cent layer over three units consumes one cent, then one cent, then zero,
conserving the original two cents. Costs are entity-functional-currency amounts.

`InventoryService.valuationByCategory(actor, entityId, warehouseId)` groups the
same remaining FIFO value by current Catalog category. Category values add exactly
to the filtered valuation total; `valueShare` is the category/total ratio rounded
to four decimals HALF_UP, not a percent or quantity share. Unassigned SKUs use
`UNCATEGORIZED`; a zero total returns an empty list. This is a read-only,
entity-scoped view and creates no stock or journal effects.

Issue references are entity scoped. Retrying an issue must match date,
description, source bin, SKU/base quantities, lot/serial and line memo. Repeated
identical SKU selections may be regrouped: 2 + 3 base units is equivalent to 5.
Changed selections under the same key fail without creating another movement.

## Rule and test trace

| Rule | Observable regression |
|---|---|
| INV-IDEM-01 | InventoryServiceTest.concurrentReceiptPostingReturnsOriginalMovement: concurrent/sequential retry, one movement/layer, ten units, 400.00, viewer denied |
| INV-IDEM-02 | InventoryServiceTest.issueRetryChecksSelectionsAndAggregatesRepeatedSkuLines: grouped quantity retry, changed date/bin/lot/serial rejected |
| INV-ALLOC-01 | InventoryServiceTest.inactiveStorageCannotSatisfyReservationsAndFailureLeavesNoAllocation: disabled bin/warehouse, no failed reservation, recovery |
| INV-ALLOC-02 | InventoryServiceTest.concurrentReservationsRejectOversell: synchronized competing requests, one succeeds, exact reserved/available balances |
| INV-DOC-HISTORY-01 | InventoryServiceTest.documentHistoryReturnsRevisionOrderedReceiptTransferAndCountEvents and documentHistoryRejectsMissingForeignAndInaccessibleDocuments; InventoryWebTest.receiptTransferAndCountDetailsRenderStatusHistory |
| INV-VAL-CATEGORY-01 | InventoryCategoryValuationTest.categoryValuesReconcileAndSharesUseRoundedValueRatios: exact reconciliation, 4-place value shares, warehouse/entity isolation and viewer reads |
| INV-VAL-CATEGORY-02 | InventoryCategoryValuationTest.missingCatalogCategoryUsesUncategorizedGroupWithoutForeignTableWrites and zeroFifoValueReturnsNoCategoryRows: explicit unassigned group and empty zero-total result |

Existing tests also cover FIFO partial depletion, conversion, lot expiry, serial
uniqueness, transfers, counts, adjustments, returns, permission/entity checks and
concurrent issues. This is not a claim that the full specification or coverage
target is satisfied. See [status](../docs/agents/logistics/status.md) for actual
commands, measured coverage and unresolved work.

INV-COST-01: partial return value now uses cumulative original-line allocation:
`round(original issue value × total returned after / original quantity, 2)` minus
`round(original issue value × total returned before / original quantity, 2)`.
Scrapped quantities participate in this allocation but restore zero stock value.
For an issue of three units / EUR 0.02, three single-unit resalable returns restore
EUR 0.01, 0.00 and 0.01. If the first unit is scrapped and the other two restocked,
only EUR 0.01 returns to inventory. No independent per-unit rounding can create an
extra cent. The database test checks valuation after each return and reissue.

INV-READ-01: `InventoryService.movement(actor, entityId, movementId)` reads a stable
physical event directly, including its original quantity and cost lines. It checks
entity access first; a movement from different books is treated as missing.
The regression verifies exact snapshot equality, functional-currency cost 120.00,
missing ID, cross-entity lookup and denied viewer access. Amounts are in entity
functional currency, which consumers must snapshot separately.

INV-READ-02/03: stock pagination includes never-stocked and depleted bin/SKU
reorder points in the same filtered order as physical and in-transit rows. Empty
reorder rows use zero quantities and no batch/serial; a visible batch in that
bin/SKU suppresses the empty row. Page size and hasNext cover the entire result,
including searches containing only reorder points. The database regressions check
mixed pages, filters, depletion and transit/receipt without duplicates. The MVC
regression checks that 21 reorder-only bins yield 20 rows plus a reachable final
one-row page in the real dashboard. Setting a threshold captures the Catalog SKU
snapshot even if the SKU has never been received.

## Return a dispatched transfer to source

Open a DISPATCHED transfer. Only after all dispatched goods are physically back in
the original source bin, enter a return date on/after dispatch and a reason, then
confirm. The source bin and warehouse must be active. This restores exact captured
quantities and extended costs, preserves batch/lot expiry and serial identities,
clears transit and changes the transfer to CANCELLED in one transaction. Existing
reservations are unchanged. The dispatch event remains immutable and a new
TRANSFER_REVERSAL event references the transfer ID. This is physical-only: no
journal or accounting reversal is posted.

The public command is `InventoryService.reverseDispatchedTransfer(actor, entityId,
transferId, returnedOn, reason)`. Exact date/reason retries return the same movement
ID without a second effect; changed retries fail. Drafts still use Cancel draft.
Received transfers cannot use this action: transfer their stock separately if
necessary. A reversal event reference collision fails visibly and changes no stock;
use the normal receive/new-transfer workflow rather than editing posted history.
New source FIFO layers retain captured extended values, including residual cents;
they are not reconstructed by multiplying rounded per-unit cost.

| Rule | Transfer regression |
|---|---|
| INV-TRANSFER-01 | FIFO cent/lot/serial conservation, reservations, immutable dispatch, retry payload, invalid state/date/storage, actor and entity checks |
| INV-TRANSFER-02 | a late DECIMAL source-balance overflow rolls back event, layers and status; freeing capacity permits retry |
| INV-TRANSFER-03 | synchronized destination receipt versus reversal: one winner, unchanged total quantity and cost, no transit left |
| INV-TRANSFER-04 | real form, viewer denial, date error, POST/redirect and hidden form after cancellation |
| INV-TRANSFER-05 | unrelated existing movement reference prevents reversal without changing transit or FIFO layers |
| INV-TRANSFER-06 | failed second line rolls back earlier dispatch allocations, movement, history and audit; replenishment permits one complete retry for 6 EA / USD 24.00 |
| INV-TRANSFER-07 | destination DECIMAL capacity failure on a later receipt line preserves DISPATCHED state, transit, history and audit; freeing capacity allows an exact retry |
| INV-TRANSFER-08 | synchronized 3-of-5 transfer dispatch versus a 3-unit issue has one winner and one audit event, leaving 2 EA / USD 8.00 on hand and USD 12.00 in the winning event |

`InventoryServiceTest.failedMultiLineTransferDispatchRollsBackEarlierAllocationAndRecovers`,
`failedMultiLineTransferReceiptRollsBackEarlierLineAndRecovers`, and
`concurrentTransferDispatchAndIssueConsumeSourceOnce` cover the multi-line
transaction and competing-command boundaries. The dispatch and receipt failures
leave no partial movement or balance changes; recovery uses the same transfer
document. Existing reversal tests continue to cover role/entity denial, retry
payloads, and transfer-return history.

INV-IDEM-03/04/05: terminal reservation and transfer retries reuse their original
physical event IDs. Fulfillment of FULFILLED stock returns the original issue;
release of RELEASED stock accepts only the original normalized reason and appends
no history. Dispatch retries in DISPATCHED/RECEIVED and receipt retries in RECEIVED
return the original outward/inward event. This intentionally replaces the previous
repeated-transfer-receipt error. CANCELLED transfers still reject dispatch/receipt;
RELEASED reservations cannot be consumed and FULFILLED ones cannot be released.
Authorization is checked even for retries. Concurrent duplicates and competing
release/fulfillment are tested against persisted quantities, cost, serial state,
layer/event/history counts. Missing historical evidence is an invariant failure,
not fabricated success. No journal is posted and whole-reservation semantics remain.

INV-LOT-02/03: reservation and negative-adjustment lot selectors use the same
uppercase 1–60-character grammar as receipts, including periods. Bulk and serial
reservations reject lot selectors; the selected serial remains a separate field.
INV-IDEM-06: adjustment retries bind base quantity, direction/bin/SKU, date, reason,
lot/serial set and addition cost/lot expiry. Equivalent converted units and serial
order are accepted; changed effective snapshots fail without another movement.
INV-ADJ-01: a 240-character adjustment reason fits both memo and movement description;
new descriptions store the reason directly. Existing history is not rewritten.

INV-IDEM-07/08: count posting and physical returns now return their original event
on exact retries. Historical retries do not replay variance, FIFO restoration or
serial availability, even after stock has moved or a returned serial is reissued.
Return keys bind original issue/line, quantity, bin, date, restock/scrap and reason.
A new return cannot predate issue; a 240-character reason fits without truncation.

INV-COUNT-02: posting checks the opening on-hand snapshot, including newly stocked
batches. If stock changed, cancel the stale sheet, open a new reference and recount;
changing only the counted number does not refresh its opening snapshot. Reservation
changes alone do not stale physical stock, but negative variance cannot consume
reserved units. A posted count retry is historical and does not repeat those checks.

INV-SERIAL-02: a counted serial is exactly zero or one. A positive adjustment may
add a new serial or recover one marked MISSING with zero on-hand across all bins.
It cannot duplicate an available, reserved, issued, scrapped or in-transit serial.
Use the original bounded return/transfer workflow for issued or moving serials.
Tests cover duplicate/fractional rejection, missing/found recovery, in-transit
protection, stale-count recovery and concurrent returns/counts with exact costs.

INV-TRACE-01/02: `traceBatch(actor, entityId, skuId, batchCode, page, size)` exposes
exact physical line history, including depleted or retired SKUs and scrapped/issued
serials. Use canonical batch/serial codes (case preserved); the SKU is part of the
identity, so another SKU's identical code cannot enter the trace. Each entry keeps
the original event/line/source, bins, units, quantity, captured cost/currency,
immutable expiry and return restock/scrap flag. It is not a recalculated running
balance; reservations and zero-variance count headers are not physical lines.

Click a lot/serial code on the inventory lists, or a batch in movement history, to
open `/inventory/trace`. Paging preserves the exact identity. Known history remains
after on-hand reaches zero; use movement history to find depleted lots. The page
shows actual posted line snapshots, not current Catalog cost, and rejects foreign
identities. Trace data has no stock, audit or journal side effect. Tests cover a
receipt/issue/transfer reversal/return/depletion chain, identical codes across SKUs,
retirement, line paging, restock versus scrap, bulk @BULK and rendered links/errors.

## Stable snapshot trace API

The legacy `traceBatch(actor, entityId, skuId, batchCode, page, size)` remains
for the interactive trace page. Multi-page evidence consumers open
`openTraceSnapshot(actor, entityId, asOf)` and pass the returned token to the
snapshot overload for every page. The token binds the entity, inclusive persisted
`inventory_movement.created_at` cutoff and highest committed movement ID captured
while holding the entity lock. Every movement writer takes that lock before
inserting, so later movements cannot shift offsets or change the total in an
existing snapshot. Membership uses the recorded timestamp and movement-ID
watermark, never the user-entered movement date; rows retain the legacy stable
order of movement date descending, movement ID descending and line number
ascending. Each page rechecks entity access and returns the exact movement-line
total, `hasNext`, token, `asOf`, watermark and completeness status. The token is
a cursor, not an authorization credential, and no schema or migration is needed.

`COMPLETE` means all matching rows fit within pages 0–1000 at the requested size;
follow `hasNext` to exhaust the set. `INCOMPLETE` means the exact total exceeds
that cap, even when `hasNext` is false at the final permitted page. `UNAVAILABLE`
means the batch identity exists but has no movement lines at the requested
cutoff. Missing/foreign identities, malformed or foreign-entity tokens and
invalid page bounds fail explicitly. A return line missing its persisted
disposition throws rather than being represented as a complete trace. Bulk
`@BULK` evidence remains an aggregate and is not lot/serial traceability.

| Rule | Snapshot regression evidence |
| --- | --- |
| INV-TRACE-SNAPSHOT-01 | `snapshotPagesRemainStableWhenNewMovementArrivesBetweenPages`: concurrent backdated business-date insertion, unchanged totals/pages, then visible in a later watermark |
| INV-TRACE-SNAPSHOT-02 | `snapshotUsesRecordedTimeAndRejectsMissingOrForeignEvidence`: depleted/returned movement lines, as-of cutoff, missing evidence, malformed/foreign token and entity access |
| INV-TRACE-SNAPSHOT-03 | `snapshotReportsIncompleteWhenThePageBoundCannotReachAllEvidence`: explicit cap status at page 1000 and complete traversal with a larger page size |

INV-SERIAL-03: two synchronized, distinct receipt documents for the same SKU and
serial in different bins have exactly one posting winner. The losing receipt
stays DRAFT with no movement or FIFO layer; it can be cancelled for supplier
correction. The winner's bin, quantity and unit cost determine the single stock
balance and valuation. Retrying the winner returns its event, and retrying the
loser remains rejected. `competingSerialReceiptsHaveOneWinnerWithoutLosingEffects`
checks these facts through public reads and the owned FIFO table; it accepts
either scheduler winner and uses bounded synchronization without sleeps.

INV-SERIAL-04: serial uniqueness spans the entire receipt, not just each line.
`createReceipt` rejects repeated normalized SKU/serial identities before saving
anything. `postReceipt` independently checks saved lines before stock effects,
so an existing duplicate draft cannot create two units for one serial. A rejected
saved receipt stays DRAFT and may be cancelled and recreated with corrected serials;
the receipt page explains that recovery. No posted history is rewritten.

Identity remains entity + SKU + serial: separate SKUs can use the same serial text.
Repeated SKU lines with distinct serials retain each line's captured cost. Tests
`receiptRejectsSerialRepeatedAcrossLinesBeforeCreatingDraft`,
`postingLegacyDuplicateSerialDraftHasNoEffectsAndCanRecover`, and
`receiptSerialIdentityIsSkuScopedAndRepeatedSkuLinesRetainCost` cover early rejection,
legacy posting with no quantity/layer/event/audit effect, cancellation/recovery,
11.00 + 17.00 + 23.00 = 51.00 valuation and stable retry identity. The real receipt
POST/render regression verifies actionable feedback and an unchanged DRAFT.

INV-ELIG-01/02: saving a draft does not freeze eligibility. A new receipt posting
requires active destination bin/warehouse and ACTIVE Catalog SKUs, checked before
any physical effect. New transfer dispatch requires active source and destination
storage; transfer receipt rechecks active destination storage. A failed operation
preserves its DRAFT/DISPATCHED state, quantities, costs and serial/transit evidence.
Reactivate eligible records and retry, or cancel/recreate a draft for replacement
SKUs. A permanently discontinued SKU cannot receive new stock from an old draft.

Historical successful retries remain valid after storage/SKU retirement and return
original event IDs. Receiving already dispatched stock may finish after source
storage or the SKU retires: that operation relocates captured stock, not a new
Catalog acquisition. INV-ELIG-03 checks destination deactivation versus receipt
under synchronized competing transactions; either serialized outcome must preserve
quantity/cost and permit reactivation/recovery. The receipt form shows guidance and
its real POST regression verifies error feedback, recovery and no duplicate effect.

INV-REF-01: caller document/reservation references remain normalized 1–20-character
business codes. Inventory's derived event references use their own 1–40-character
bound, matching the existing movement/serial history columns. A 20-character
reservation therefore issues as `RSV-<reference>` (24 characters); transfer events
use `<reference>-OUT/-IN/-REV`, and counts use `<reference>-VAR`. Generated text,
source identities and retry IDs are unchanged; nothing is truncated or re-keyed.
No external reference/code limit or applied migration changes.

The maximum-reference service regressions verify reservation fulfillment/serial
history, transfer dispatch/receipt/reversal, count variance, captured 11.00 serial
cost and 4.00 count variance, original retry IDs and no extra effects. Separate
21-character caller inputs for receipt, reservation, transfer and count still
reject before persistence. Existing collision and rollback regressions remain.

## Public validation and read boundary matrix

INV-VALID-01 compares exact converted base quantity with the supplied serial count.
Fractional base units and quantities outside integer range reject with the normal
business validation error, without leaking integer-conversion exceptions. This
applies to receipt/issue/transfer, reservation and both adjustment directions.
Fractional package inputs remain valid: 0.5 PAIR × 2 EA/PAIR = 1 serialized EA.
The real receipt form rejects 0.5 EA and 2147483648 EA, then accepts corrected input
under the same reference. Existing quantity precision, costs and retry IDs remain.

| Rule | Public regression evidence |
| --- | --- |
| INV-VALID-01 | mismatched serial quantities reject without document/stock/layer/audit effects; exact package conversion survives receive/transfer/issue/adjustment |
| INV-VALID-02 | missing/empty/oversized/null-line receipt payloads; invalid quantity/cost precision, unit dimensions, tracking fields and memo; valid 100-line recovery gives 100 EA / 400.00 and one stable event |
| INV-VALID-03 | active same-entity Platform location links, foreign/inactive rejection, scoped code uniqueness, invalid metadata, activation no-op audit behavior |
| INV-VALID-04 | invalid adjustment/count/reorder values preserve valued stock and count snapshots; threshold clearing and valid bulk recovery |
| INV-STATE-01 | posted/cancelled receipt/count documents reject edits or cancellation without changing physical evidence |
| INV-READ-04 | eight paged search families enforce text/page/size bounds and membership; valid extremes and statuses read without mutation |
| INV-READ-05 | receipt/reservation/transfer/count/movement IDs cannot cross entities; denied reads retain original snapshots and valuation |

These tests use real public services, disposable migrated databases and MVC, not
alternate production implementations. Test counts refer to test methods; each
matrix asserts multiple named business boundaries. No new schema or journal path.

INV-RANGE-01/02: scalar quantities (including converted base/count/reorder values)
and base-unit costs fit the existing six-decimal columns: maximum
9,999,999,999,999.999999. Captured layer/movement-line values after the existing
HALF_UP cent rounding fit at most 99,999,999,999,999,999.99. Out-of-range values
produce business validation errors rather than SQL overflow; exact maxima remain
valid when derived values also fit. Nothing is truncated or re-keyed. Aggregate
valuation may exceed one line's bound. Existing cumulative bin-capacity protection
and transactional rollback remain; no schema or rounding change.

Tests exercise one-past scalar bounds, converted overflow, maximum zero-cost stock,
count/reorder/reservation/issue paths, later-line posting failure with no earlier
stock/layer/event/audit residue, and correction/retry. Numeric example: 10,000 EA ×
9,999,999,999,999.999999 = 99,999,999,999,999,999.99, exactly the maximum captured
value; full depletion conserves that value. At 10,001 EA the captured value does
not fit and the entire posting rejects. The real receipt form tests scalar and
posting overflow feedback with an unchanged DRAFT and no physical effects.

## KS-06-002: inventory operations beyond the first page

INV-UI-01: use **Operation SKU choices** on Inventory to search active Catalog
items or page through groups of 100. The selection applies to the receipt, issue,
reservation, transfer and adjustment forms. `skuText`/`skuPage` use Catalog's public
search and bounds; ordinary Inventory stock/document searches remain independent.
No item after the first page is silently omitted from the operator workflow.

INV-UI-02: **Search all reservations and history** opens `/inventory/reservations`.
Search reference/SKU/product, filter All/ACTIVE/RELEASED/FULFILLED and page by ten.
Open a row to inspect allocations and use existing release/fulfil commands. Reads
require selected-entity access; writes retain their administrator checks and exact
retry behavior. Releasing one of twelve reserved units leaves on-hand 20 / reserved
11; fulfilling another leaves on-hand 19 / reserved 10 / available 9.

INV-UI-03: **Record return** on an ISSUE/RESERVATION movement line, including later
history pages, selects its stable movement/line on the existing return form.
The read rejects foreign/missing/non-issued sources, invalid lines and incomplete
source pairs. Enter quantity, date, destination, disposition and reason; posting
rechecks the remaining allowance. Manual source entry and all existing POSTs remain.
For 30 units at EUR 4.00, 21 one-unit issues leave 9 units / EUR 36.00. Returning
0.5 resalable units restores EUR 2.00, leaving 9.5 / EUR 38.00; an exact retry
adds nothing, while changed retries, overreturns and viewer writes reject.

`InventoryOffPageWebTest` verifies all three rules against real public APIs,
committed transactions and isolated Flyway/H2 databases: >100 SKUs, >10 reservations,
>20 issues, filters/limits, source scope, role denial, escaping, correction/retries
and exact stock/FIFO values. No lifecycle, service signature, migration, journal,
accounting eligibility or shared presentation change is introduced.

## File-backed restart and migration-upgrade evidence

`InventoryFileRestartTest.fileDatabaseReopenPreservesInventoryEvidenceWithoutNewMigrations`
creates a disposable file-H2 database with the current migration set, writes
representative Platform, Catalog and Inventory data through public services,
closes the context, then reopens the same file. It compares source/target
`flyway_schema_history` rows (rank, version, description, type, script, checksum
and success) and verifies there are no pending migrations, so reopening is a no-op.
`InventoryQualityHoldUpgradeTest` separately builds a file database at the licensed
`V06001` baseline, upgrades it to `V06002`, and proves existing balances gain zero
held quantity and that holds and partial releases survive a reopen.

The restart assertions preserve entity/SKU/warehouse/bin and document IDs,
posted receipt state and `DRAFT → POSTED` history, active reservation allocation,
issue movement lines, on-hand/reserved/available `9/2/7`, receipt/issue values
`45.00/4.50` and FIFO valuation `40.50`. Exact receipt, reservation and issue
retries return their original IDs; changed and insufficient issue retries leave
stock/history untouched. Viewer writes and foreign-entity reads remain denied.

## Historical daily FIFO on-hand valuation

`InventoryService.valuationByDay(actor, entityId, startsOn, endsOn)` returns an
inclusive entity-wide series of at most 366 physical dates in the legal entity's
functional currency. Each day's value is the cumulative signed extended cost of
its immutable posted movement lines: inbound stock and restockable returns add
their captured FIFO value, while issues and supplier returns remove it on their
physical dates. Dispatch removes stock from on-hand value until the transfer is
received; reservations and quality holds do not remove carrying value. Dates with
no movement carry forward the prior end-of-day value.

`COMPLETE` means signed movement quantities reconcile with current on-hand
balances, movement costs reconcile with current remaining FIFO-layer value, and
the dated stock history never becomes negative. `INCOMPLETE` returns no daily
amounts; it is used when legacy/missing movement evidence or inconsistent source
state prevents proving the series, never as a reason to substitute today's
valuation. Reads use one `REPEATABLE_READ` snapshot and do not persist report
snapshots or add a migration. `InventoryHistoricalValuationTest` covers FIFO
issues, no-movement dates, receipts, adjustments, counts, transfer transit,
customer and supplier returns, incomplete legacy evidence and range/entity
authorization. WIP restock valuation is covered by
`InventoryWipDispositionTest.dailyValuationIncludesRestockedWipReturnOnItsPhysicalDate`;
`InventoryFileRestartTest` verifies the series reloads unchanged after reopening
file-backed H2.

## Quality holds (#376)

Inventory alone owns held quantity. `placeQualityHold`, `releaseQualityHold` and
`qualityHold` implement the Inventory side of the accepted `docs/agents/logistics/contracts.md`
hold/release boundary (KS-REC-011, #506). Availability is `onHand - reserved - qualityHeld`
and `0 <= reserved + qualityHeld <= onHand` (also a database check constraint).
Reservations, issues, transfer dispatch, negative adjustments and negative count
variances all use the held-aware check, so held stock cannot be spent; holds and
releases never change on-hand quantity, FIFO layers or cost and post no journal.

* A hold targets one `(entity, bin, SKU, batch)`: the lot code (LOT), the serial (SERIAL, exactly
  one base unit) or `@BULK`. Quantity is converted to SKU base units through Catalog.
* `holdReference` is the entity-scoped idempotency key. An exact retry returns the original hold
  with no new event or audit; any changed payload is rejected. The line-level `sourceReference` is
  unique per entity and stock identity, so a new key cannot duplicate a finding.
* Each partial release has a hold-scoped `releaseReference` with the same retry rules, and
  cumulative releases cannot exceed the remaining held quantity. Events are append-only
  (`inventory_quality_hold_event`) with actor and time. Writes are ADMIN-only and entity-scoped,
  serialize on the entity lock and the balance row, and join the caller's transaction.

Out of scope here (still proposed or owned elsewhere): the inspection-required receipt marker and
verifier, the pre-commit held receipt post, Workflow/Quality orchestration, any override or scrap
disposition, and restockable returns. No Inventory-to-Quality dependency exists.
Tests: `InventoryQualityHoldTest` (availability, retries, serial/lot, authorization, rollback,
concurrent reserve/release) and `InventoryQualityHoldUpgradeTest` (file-H2 upgrade and restart).
