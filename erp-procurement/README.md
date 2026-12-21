<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement

AI-generated educational example. Not production software.

`erp-procurement` owns entity-scoped supplier controls and contracts, supplier
catalog snapshots, requisitions, RFQs and bids, sourcing decisions, purchase
orders, acknowledgments, amendments, receipts, returns, landed-cost estimates,
supplier ratings, lifecycle history and audit events. Direct first-party
dependencies are foundation, platform, CRM, Catalog, Pricing and Inventory;
the module does not write another module's tables. Inventory posting and
accounting effects are deferred to Workflow in prompt 23.

## Operating policy

Only active, unmerged CRM accounts with a supplier identifier are eligible.
An entity-scoped Procurement block prevents new contracts, supplier catalog
entries, RFQ invitations, bids and purchase-order commitments. It does not
erase existing documents or prevent receiving an already acknowledged order,
recording a return, or rating the supplier. Each block/unblock transition
requires a reason and is audited with its history.

Requisition lines and purchase-order lines capture Catalog SKU, code,
description, quantity, unit, currency, and price snapshots. Quantities are
positive and stored at six decimal places; prices are nonnegative and stored
at four places. A unit must convert through Catalog to the SKU's base unit.
The estimated requisition total is the sum of each `quantity × estimated unit
price`, each line rounded to cents HALF_UP. Submission snapshots the functional
currency amount using the latest explicit Pricing FX rate on or before the
document date; same-currency conversion uses 1.00000000. For example, 10 EA
at EUR 10.00 totals EUR 100.00. At USD 10.00 per unit and an explicit
USD→EUR rate of 0.90000000, the approval amount is EUR 90.00.

Requisitions must be approved within the entity's configured approval limit
before an RFQ can be created. RFQs invite 2–20 distinct eligible suppliers.
Each invited supplier may submit one bid in requisition currency, quoting
every line at the exact requested quantity and unit. Bid totals sum line
amounts rounded to cents HALF_UP. Bids are shown in total-price order; an
administrator makes and records the sourcing decision with a rationale rather
than the application automatically awarding the lowest bid.

Purchase-order submission snapshots its FX rate and functional amount.
Approval is denied above the configured limit. An acknowledged order may be
amended only if the new ordered quantity is at least received plus cancelled,
and the amended functional total remains within the limit. Each amendment
stores the old and new quantity/price. Open-quantity cancellation records the
unfulfilled remainder; it does not delete the order.

Receipts are accepted only for acknowledged open orders. An entity-scoped
source key makes retries idempotent only when the order, reference, date and
line payload match exactly. Over-receipt is bounded per order line by
`ordered quantity × (1 + tolerance / 100)`. The default tolerance is 5%; an
order of 10 permits at most 10.500000 units. Receipt headers, lines, order
quantities, history and audit share one transaction. Returns are capped by
the unreturned quantity on the specific receipt line and increment the
order-line returned quantity; gross received quantity remains historical, and
returned quantity does not reopen a cancelled or fulfilled commitment. A
recorded return may be reversed once using a separate entity-scoped reference.
The immutable reversal event must be dated on or after the original return;
exact retries return its original ID, while changed retries or a second
reversal are rejected. Reversal atomically subtracts the original quantity
from net returned quantity and allows a replacement return against the receipt
line. It does not undo physical stock or write journals; those remain with
Workflow.

## Receipt-time matching evidence

New receipts snapshot each PO line's source unit price and currency, then store
`sourceExtension = quantity × sourceUnitPrice` rounded to cents HALF_UP. A line
is `AVAILABLE` only when its PO currency matches the entity functional currency;
foreign-currency evidence is `HELD` with no FX conversion. Pre-`V07003` receipts
remain `UNAVAILABLE` with null amounts and are never backfilled. The
administrator-only `receiptMatchingSnapshot` reads those immutable values even
after PO amendments, closure or SKU retirement. This purchasing evidence is not
an Inventory cost or a posting authorization.

Landed cost is a dated explanatory estimate per order line, not a supplier
price or ledger posting. Supplier ratings use
`delivery × 0.40 + quality × 0.40 + service × 0.20`, rounded to two decimal
places HALF_UP, with each input in 1–5. Scores 4, 5 and 3 produce 4.20.
Supplier summaries average each captured score and weighted total across all
observations; they do not imply an external performance feed.

## Document transitions

| Document | Allowed transitions | Effect |
| --- | --- | --- |
| Supplier control | ACTIVE ↔ BLOCKED | Requires a reason; changes history and audit. A block prevents new commitments but does not erase existing work. |
| Contract | DRAFT → ACTIVE or CLOSED; ACTIVE → CLOSED | CLOSED is terminal; status changes are historical and audited. |
| Requisition | DRAFT → SUBMITTED → APPROVED or REJECTED; DRAFT/SUBMITTED → CANCELLED | Submission snapshots the estimate and FX; approval is limited by entity policy. |
| RFQ | DRAFT → OPEN → AWARDED; DRAFT/OPEN → CLOSED | At least two distinct suppliers are invited; closing an open RFQ marks remaining submitted bids not selected. |
| Bid | SUBMITTED → SELECTED or NOT_SELECTED; SUBMITTED → WITHDRAWN | One bid per invited supplier/RFQ; selected values are immutable snapshots. Closing without award resolves submitted bids as not selected. |
| Purchase order | DRAFT → SUBMITTED → APPROVED or REJECTED → ACKNOWLEDGED → PARTIALLY_RECEIVED → RECEIVED | Order creation and supplier acknowledgment do not post stock or finance. |
| Open order quantity | ACKNOWLEDGED/PARTIALLY_RECEIVED → RECEIVED or CANCELLED | Cancellation records the outstanding remainder; RECEIVED means all quantity is received or cancelled. |
| Receipt | Recorded once; no edit/delete transition | Source-key retries must match the initial payload. Inventory posting is deferred to Workflow. |
| Supplier return | Recorded once; no edit/delete transition; at most one separate reversal event | Reversal preserves the original, records its own unique entity reference and history, and restores net returned quantity once; physical stock and journal effects remain deferred to Workflow. |

Requisition and purchase-order detail pages expose submit controls for DRAFT
documents and decision controls for SUBMITTED documents to administrators,
including records reached from later list pages. Viewer detail pages remain
read-only; service authorization and approval limits remain authoritative, and
the packaged application retains its standard CSRF protection for POST forms.
The independent app-level `ProcurementCsrfFilterChainWebTest` exercises all
four detail writes through that real security filter chain, including missing
and malformed tokens, viewer and entity isolation, valid administrator
transitions, unchanged history on rejection, and the purchase-order approval
limit.

Only administrators mutate Procurement. Reads require access to the selected
legal entity. Every mutation uses a local transaction and appends its Platform
audit record in that transaction. Local personas are a teaching convenience,
not production authentication.

The schema is in `V07001__procurement_sourcing_and_orders.sql`,
`V07002__supplier_return_reversals.sql` and
`V07003__receipt_matching_price_snapshots.sql`. The feature-to-rule-to-test matrix is `PC-001` through `PC-018` in
`docs/business-rules.md`; see `docs/data-dictionary.md`,
`docs/data-ownership.md`, `docs/module-dependencies.md`, and
`docs/financial-postings.md` for ownership and integration boundaries.

The packaged acceptance scenario creates deterministic fictional CRM supplier
and Catalog SKU fixtures, then exercises blocking, an approved and amended
purchase order, receipt, supplier-return reversal, viewer denial and restored
return allowance across restart. The coordinated sample dataset shared by
business modules is part of prompt 25.

Vendor returns use entity/reference as a durable retry key (PROC-IDEM-02). An exact
normalized receipt/line/quantity/date/reason retry returns the original record ID,
even when all received quantity has already been returned. Changed payload under
the same reference fails without another quantity/history/audit effect. New return
dates cannot precede receipt; exact historical retries do not create new eligibility
checks or effects. The 240-character reason is stored verbatim in return history.
PROC-RETURN-01 covers date/reason boundaries, rollback and recovery; concurrent
whole-receipt returns, access/entity checks and cumulative reconciliation are tested
against real Flyway/H2 data. Returns remain RECORDED purchasing records: stock,
supplier credit notes and journals await Workflow; no physical reversal is implied.

PROC-RETURN-REV-01/02: a Procurement-only reversal references one existing
return, is limited to one reversal per return, and has an entity-scoped unique
reference. Exact reference/return/date/reason retries return the same reversal
ID without additional history, audit or quantity effects. Changed payloads,
second reversals, dates before the original return, invalid reasons, missing or
cross-entity returns, and non-administrator writes reject without partial
effects. The search view reports the original record as `REVERSED` and matches
the reversal reference/reason; replacement returns use the restored net
receipt-line allowance. `ProcurementServiceTest.supplierReturnReversalRestoresAllowanceAndPreservesOriginalRecord`
and `concurrentSupplierReturnReversalRetriesPreserveOneEventAndQuantity` cover
ordinary and concurrent retries and verify no Inventory movement.
`DistributionIT.procurementReceiptPersistsAcrossRestart` exercises the HTTP
route and verifies the reversal and replacement allowance after packaged restart.

PROC-IDEM-03: exact receipt source-key replay compares the original normalized
order/reference/date/line snapshots even after Catalog retirement or PO closure.
It returns the original ID without adding purchasing quantities, history, stock
or journals. New keys still require an active Catalog SKU and an acknowledged open
order. Changed lot, serial, quantity, unit or other request fields remain rejected.
PROC-AMEND-02: the accepted amendment reason (up to 240 characters) is retained
verbatim in amendment history; the immutable amendment record supplies line number
and before/after quantity and unit-price snapshots.

## Sourcing note boundaries

PROC-SOURCE-02: RFQ closure reasons and sourcing rationales accept 1–240 normalized
characters. RFQ and affected bid histories retain the accepted text verbatim;
structured document/status fields identify the action. Closing an RFQ marks its
still-submitted bids NOT_SELECTED atomically. Awarding retains selected/losing
statuses, the full rationale and original quoted amounts. A 241-character note
rejects with no decision/state effects. No note is truncated and existing history
is not rewritten. Existing closure retries and award state eligibility remain.

Database tests `maximumRfqClosureReasonPreservesBidHistoryAndRejectsOverflow` and
`maximumAwardRationalePreservesDecisionAndPurchaseOrderEvidence` cover both bounds,
all affected histories, one selected award, 10 EA at 10.0000 = 100.00 transferred
to the PO, closure retries and zero stock movements. No financial posting is added.

## Supplier catalog code correction

PROC-CAT-01 / PC-004: supplier-item codes are unique within each entity/supplier.
Insertion and replacement both reject a code belonging to another SKU with the
same friendly validation message. Rejected changes preserve every existing item
snapshot and audit history. Correcting the code updates the same supplier/SKU ID;
the same code for a different supplier remains valid. No stock or journal changes.
Service and actual form tests cover collision, unchanged state and correction.

## Public boundary verification

The database-backed `ProcurementServiceTest` matrix supplements PC-001–018:

| Rules | Public behavior | Test |
| --- | --- | --- |
| PC-002/003 | Block/unblock no-ops, required reasons, contract dates and terminal transitions preserve history | supplierControlAndContractBoundariesPreserveHistory |
| PC-001/004 | Supplier/catalog eligibility, compatible units, exact price precision, currency and lead-time bounds preserve live snapshots | supplierCatalogEligibilityAndInputBoundariesAreAtomic |
| PC-005/014 | Policy/rating limits reject atomically; 1/1/1 and 5/5/5 observations average to 3.00 | settingsAndSupplierRatingBoundariesPreservePriorValues |
| PC-005/006/010 | Malformed line sets leave no document/history; 100 lines are accepted; cancelled requisitions remain terminal | requisitionAndOrderInputBoundariesLeaveNoPartialDocuments |
| PC-007/008/009 | Invitation counts, expired opening, complete matching bids, withdrawal and closed RFQ eligibility | rfqAndBidEligibilityPreserveUnchangedSnapshotsOnRejection |
| PC-001/015 | All seven search families validate input/page bounds, literal text and entity access; immutable detail/history reads preserve quantities | publicSearchAndDocumentReadsPreserveEntityScopeAndImmutableSnapshots |
| PC-014/016 | Return reversal boundaries, exact/concurrent retries, restored allowance, history/audit and no-stock effects | supplierReturnReversalRestoresAllowanceAndPreservesOriginalRecord, concurrentSupplierReturnReversalRetriesPreserveOneEventAndQuantity |
| PC-017 | Paged requisition/order detail submit and decision actions, viewer denial, and amount-limit enforcement | offPageRequisitionAndPurchaseOrderActionsRemainAdminAndLimitBound |
| PC-018 | Receipt-time PO source price/currency/extension snapshots, safe source-key replay, currency hold, legacy unavailability, access isolation and rollback | receiptMatchingSnapshotKeepsPriceForEachPartialReceiptAndRetry, foreignCurrencyReceiptMatchingSnapshotIsHeldWithoutPostingEffects, receiptMatchingSnapshotEnforcesViewerAndEntityBoundaries, failedMultiLineReceiptRollsBackItsSnapshotsAndOrderQuantities, ProcurementReceiptSnapshotUpgradeTest |

The service-matrix tests use real public CRM/Catalog/Pricing/Platform fixtures and
service transactions against a disposable Flyway/H2 database. The legacy-upgrade
test separately creates a temporary file-backed V07002 database and restarts the
context after V07003. No developer data or foreign-table writes are used to
manufacture eligibility. Viewer denial first revokes the default new-entity
membership through Platform's public API. A partial receipt/return read scenario
retains gross received 2 and returned 1, with no Inventory movement or journal.

## Dated approval FX history

PC-005/010 / PROC-FX-01: approval FX selection reads all supported pages from the
public Pricing API, rather than only the newest 100 observations. It selects the
latest source/functional-currency observation on or before requisition submission
date or PO order date. At USD 100, a captured rate 0.90000000 yields EUR 90.00;
a PO dated earlier at 0.80000000 captures EUR 80.00. Adding later observations
does not recompute either approval snapshot. No inverse or default rate is invented.

Tests create 101 newer observations ahead of eligible historical dates; exact-date
selection, missing-rate rejection, unchanged draft/history/audit and explicit-rate
recovery are verified through real Pricing APIs. Existing requisition/PO rounding
is preserved. Pricing's public page ceiling still applies; an unbounded targeted
as-of read for histories beyond that ceiling requires a Pricing owner contract.
There is no direct Pricing table access or financial posting.
