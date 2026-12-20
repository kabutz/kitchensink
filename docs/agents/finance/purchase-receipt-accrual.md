<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Purchase receipt accrual across partial deliveries and price amendments

AI-generated educational example. Not production software.

- **Work package:** KS-REC-246 / issue #897.
- **Status:** **PROPOSED.** Finance recommendations only; no receipt-accrual producer, paired goods-receipt posting, or accepted amount/FX/date contract is available.
- **Source baseline:** `origin/master` at `93d7d3d4cafcf3fcb94ed60c3f4abacd49cd1df2`; the Payables behavior cited in the issue is integrated.

## Proposed Finance rule

Accrue only accepted physical receipt quantities, at the immutable purchase-price amount applicable when those quantities were accepted, in the legal entity's functional currency. A later amendment changes only outstanding quantities under Procurement's current contract; it must not silently reprice an already recorded receipt. The posted Inventory receipt value and the receipt-accrual amount must reconcile, with any separately identified freight or landed-cost component handled under an accepted mapping rather than inferred from an estimate.

At supplier-invoice posting, clear only the accrued amount attributable to the invoice's matched receipt quantities. Do not clear unreceived or otherwise unmatched quantities merely because they appear on an invoice or fall within a Payables tolerance. The difference between the invoice's taxable net amount and the matched receipt accrual is a price variance; the existing Payables implementation maps that variance to `EXPENSE`, but its final classification (expense, inventory, or cost of goods sold) remains an owner decision. This recommendation is not an accepted accounting-policy change and is not implementable until Procurement and Inventory expose sufficient immutable evidence.

## Worked example — EUR, partial delivery, prospective amendment

Assume one entity whose functional and PO currency is EUR, no FX or additional landed cost, and 20% illustrative input VAT on the supplier invoice. The PO is for ten units at EUR 10. Four are received before an amendment changes the price for the remaining six units to EUR 12. A later supplier invoice charges EUR 12 for all ten.

| Event | Proposed entry (debits / credits) | Receipt-accrual balance |
| --- | --- | ---: |
| Receive 4 at EUR 10 | Dr `INVENTORY` 40 / Cr `RECEIPT_ACCRUAL` 40 | Cr 40 |
| Amend only the remaining 6 to EUR 12 | No entry for the amendment itself | Cr 40 |
| Receive the remaining 6 at EUR 12 | Dr `INVENTORY` 72 / Cr `RECEIPT_ACCRUAL` 72 | Cr 112 |
| Post invoice: net 120, tax 24, gross/AP 144 | Dr `RECEIPT_ACCRUAL` 112; Dr `INPUT_VAT` 24; Dr `EXPENSE` 8 / Cr `ACCOUNTS_PAYABLE` 144 | 0 |

For the first four units, clearing EUR 40 follows the original receipt amount. Clearing EUR 48 instead assumes the amendment retroactively increased those units by EUR 8. The remaining six contribute EUR 72 either way. Thus `40 + 72 = 112` is the proposed clearing amount; `48 + 72 = 120` is valid only if an explicit EUR 8 revaluation of the first receipt has also been accepted and posted. Without that revaluation, the current Payables calculation would clear EUR 120 against EUR 112 accrued and leave an EUR 8 debit balance in `RECEIPT_ACCRUAL` while reporting no invoice variance.

The EUR 8 variance in the proposed invoice entry uses the current Payables `EXPENSE` mapping to make the example reconcile. It does not decide whether an accepted implementation must allocate variance to remaining inventory, previously issued stock/COGS, or expense. VAT is recorded only from the supplier invoice in this example; no VAT is inferred from the physical receipt.

### Partial supplier invoices

If the supplier invoices the first four units separately at EUR 12, the proposed entry is Dr `RECEIPT_ACCRUAL` 40, Dr `EXPENSE` 8, Dr `INPUT_VAT` 9.60 / Cr `ACCOUNTS_PAYABLE` 57.60. The six later units retain EUR 72 of accrual; their EUR 72 net invoice, EUR 14.40 tax, and EUR 86.40 gross clears that amount without variance. The same totals result when the invoice covers all ten units at once. An invoice quantity above the receipt quantity must not create additional receipt-accrual clearing; hold it for an explicit exception or separately approved non-stock charge treatment.

## Returns and supplier credits

The physical return and the supplier credit are distinct evidence and accounting events. For one of the four original units returned after the invoice, assume the supplier issues a credit at the invoiced EUR 12 price and reverses the illustrative EUR 2.40 VAT. The proposed physical return entry at its original receipt cost is Dr `RECEIPT_ACCRUAL` 10 / Cr `INVENTORY` 10. The linked supplier-credit entry is Dr `ACCOUNTS_PAYABLE` 14.40 / Cr `RECEIPT_ACCRUAL` 10, Cr `INPUT_VAT` 2.40, Cr `EXPENSE` 2.00 (reversing the original per-unit price variance). Both entries balance; the net receipt-accrual balance is zero, inventory is EUR 102, the remaining AP is EUR 129.60, and the remaining price variance is EUR 6.00. These results assume a returnable item, an actual credit for the invoice price, and variance initially expensed; different credit terms or variance classification require corresponding explicit amounts, not a quantity-only inference.

If the return precedes invoicing, reverse only the returned quantity at its original receipt amount and match the later invoice to the remaining received units. A return without a supplier credit, a supplier credit without a physical return, a non-restockable return, and a return after partial invoice/payment each need their own source and account treatment. Do not infer the credit amount or tax from returned quantity. A credit must identify the invoice line and the returned receipt evidence it compensates; otherwise the implementation cannot determine whether it clears a return-related debit balance, reverses a price variance, or records a separate commercial allowance.

Current Payables credit notes link to an invoice line and quantity, then restore `RECEIPT_ACCRUAL` using the invoice line's captured PO price. They do not identify a Procurement return. The proposed receipt-cost basis therefore requires an explicit matching/reversal rule before credit-note posting can safely reconcile an amended, partially received line.

## Partial allocations, currency, dates, and replay

- **Quantity and rounding:** use one immutable rounded functional-currency amount per receipt line, with quantities expressed in the same base unit as Inventory. For repeated partial invoice allocations, a proposed cent-conserving split is `allocatedTo(c) = HALF_UP(receiptAmount × cumulativeMatchedBaseQuantity / receiptBaseQuantity, 2)`; the next allocation is the difference from the amount previously allocated. The last eligible allocation absorbs any cent residue. Never multiply a mutable PO unit price by cumulative invoice quantity to reconstruct a prior receipt amount. Returns and credits must reverse the exact source amount they compensate and must not allocate the same receipt value twice.
- **Currency:** Payables currently rejects posting an invoice whose currency differs from the entity's functional currency and does not convert it. A non-functional-currency PO therefore remains blocked for this posting path until an owner accepts immutable receipt-time FX rate, source, effective date, functional amount, and rounding evidence; approval FX alone is not receipt valuation. Do not use current FX to reconstruct a historical receipt.
- **Dates and closed periods:** Procurement's `receivedOn` is physical source evidence, not an approved Accounting journal date. Choose explicitly whether the journal date is the receipt date (reject a new posting in a closed period) or a separately approved open-period adjustment date that preserves the original receipt date. A new posting rejected by the fiscal-period guard must leave no partial Inventory/Accounting effect; the guard belongs in the same transaction. An exact retry of a previously committed source should return the existing journal without a duplicate, even if its period has since closed; changed payloads must conflict.
- **Replay and rollback:** use a stable entity-scoped receipt-line source identity and compare the complete immutable amount/date/quantity payload. Procurement's `sourceKey` is a receipt-command retry key, not an Accounting source key. Exact retries must not add another stock movement, journal, AP effect, or history event; the same source with changed payload must fail. Receipt stock, accrual, invoice/credit effects that must reconcile, and their source links must commit or roll back together in the owning Workflow transaction, without `REQUIRES_NEW`. No direct demo journal is a substitute.

## Evidence required from owning modules (no schema prescribed)

**Procurement** must provide entity-scoped, immutable receipt and receipt-line identity; PO/order-line and supplier identity; accepted quantity and unit; receipt business date; the approved unit price and currency effective for that receipt; amendment history/effective scope; and stable return/reversal identity, quantity, dates, and disposition. It must distinguish a receipt event from its user-supplied retry key and mutable PO totals. The supplier invoice/credit source must retain its actual line amounts, tax basis/rate, currency, and linkage to the relevant receipt or return. Existing `PurchaseReceipt` lines provide quantity and SKU but no price, currency, FX, or amount; `PurchaseOrderLine.unitPrice` is current and amendable.

**Inventory** must provide the same-entity posted movement and line tied to the Procurement receipt, SKU and base quantity, unit cost, extended cost, functional currency, movement date, and any actual landed-cost component. Return evidence must identify the original cost layer and whether value leaves inventory or follows a non-restockable disposition. A movement cost is physical valuation evidence, not an Accounting journal. Procurement and Inventory must not be joined through private tables or current aggregate quantity alone.

**Accounting** must retain a stable source key and immutable journal lines using mapped `INVENTORY`, `RECEIPT_ACCRUAL`, `INPUT_VAT`, `ACCOUNTS_PAYABLE`, and the approved variance role. Its journal/source reads can verify the journal and exact source key but do not by themselves prove the associated receipt, amendment, invoice match, or Inventory movement. The previous proposed source identity `(entityId, receiptId, receiptLineNumber)` and candidate type/reference in `docs/financial-postings.md` remain bounded proposals, not a posting contract or permission to post.

## Existing behavior and source citations

All code observations below were checked against `origin/master` at the baseline SHA above.

| Source | Integrated fact relevant to this proposal |
| --- | --- |
| `specs/00-architecture.md` § Financial integration contracts and mandatory reference case | Accounting alone owns journals; Workflow coordinates coupled effects; receipt mapping is Inventory / receipt accrual; partial receipts, price variance, returns, FX, and rounding require explicit examples/tests. |
| `erp-procurement/.../ProcurementService.java` (`amendPurchaseOrderLine`, `recordReceipt`, `receipt`, `returnToSupplier`, `reverseSupplierReturn`); `PurchaseOrderLine`, `PurchaseOrderAmendment`, `PurchaseReceipt`, `PurchaseReceiptLine` | Amendments affect only outstanding quantity and retain before/after price. Receipt/return DTOs contain quantities and dates, not receipt-time price, functional value, or Inventory movement identity. |
| `erp-inventory/.../InventoryService.java` (`postReceipt`, `movement`); `InventoryMovement`, `InventoryMovementLine` | Posting a receipt creates FIFO layers and a stable movement atomically but writes no journal; movement lines contain immutable quantity/cost values, expressed in the entity's functional currency. |
| `erp-payables/.../PayablesService.java` (`matchInvoice`, `postInvoice`, `postCreditNote`) and `JdbcPayablesService.java` (`createSupplierInvoice`, `matchInvoice`, `postInvoice`, `postCreditNote`) | Invoice creation snapshots the then-current PO unit price. Matching uses order-line aggregate received quantity and compares invoice price with that snapshot. Posting clears `quantity × poUnitPrice`, applies invoice-date tax, and routes the difference to `EXPENSE`; credits likewise use the invoice's PO-price snapshot. |
| `erp-accounting/.../AccountRole.java`; `AccountingService.java`; `JournalEntry.java`; `FinancialSourceDrilldown.java` | Roles include `INVENTORY`, `RECEIPT_ACCRUAL`, `INPUT_VAT`, and `ACCOUNTS_PAYABLE`. `postBalanced` is idempotent by entity/source type/source reference and rejects changed payloads. `sourceJournals` returns journal records only; the current drilldown does not provide owner-module evidence. |
| `docs/financial-postings.md` §§ Procurement receipt handoff, candidate source identities, price/FX gaps | Receipt source IDs/dates have only bounded proposal status; amount, currency/FX, valuation, tax, landed cost, journal date, and return/reversal semantics remain open. No current Procurement receipt creates stock or a journal. |

## Required regression evidence before implementation

These are proposed observable tests for the future producer/Workflow/Payables integration, not tests run by this documentation issue:

1. Reproduce the worked 4-at-10 / 6-at-12 case and assert receipt journals of EUR 40 and EUR 72, invoice clearing EUR 112, tax EUR 24, variance EUR 8, AP EUR 144, zero ending accrual, and balanced entries. Assert the EUR 48 alternative fails unless a separate EUR 8 revaluation is present.
2. Invoice the two receipt portions separately and together; verify each clears only its matched source amount and all routes end with identical totals. A tolerated excess invoice quantity must not clear more accrual than was received.
3. Return one original EUR 10 unit before and after invoicing; test linked supplier credit, its EUR 12 net / EUR 2.40 tax / EUR 14.40 gross, variance reversal, remaining inventory EUR 102, remaining AP EUR 129.60, and zero ending accrual. Test missing/mismatched return or credit evidence as a rejection or explicit exception.
4. Split a rounded receipt-line amount across partial invoices (for example, three base units carrying EUR 1.00); verify allocations of EUR 0.33, EUR 0.34, and EUR 0.33, totaling exactly EUR 1.00. Verify tax rounding per invoice line and explicit treatment of any residual.
5. Verify non-functional currency has no implicit conversion; a closed-period new posting creates no partial stock/journal effect; an exact committed retry returns the same journal after close; and a changed retry conflicts.
6. Inject a failure after the physical movement and after journal creation; verify the owning transaction rolls back stock, accrual, journal, audit, and source-link effects together. Verify exact retry after successful commit creates no duplicate movement or financial effect.

## Decisions requiring owner acceptance

1. Confirm prospective-only amendments for already received quantities, or authorize an explicit revaluation event and decide its Inventory/COGS allocation.
2. Accept receipt-time amount basis and the relationship between supplier price, Inventory FIFO cost, actual freight/landed cost, and estimate-only amounts.
3. Define variance allocation (`EXPENSE` as today, or inventory/COGS by remaining/disposed stock) and treatment of invoice quantities not supported by receipts.
4. Define invoice/receipt FX evidence and functional-currency conversion, or keep foreign-currency receipt posting unavailable.
5. Choose the Accounting date and closed-period policy; preserve `receivedOn` separately if a later open-period adjustment is allowed.
6. Define the financial effect of supplier returns, non-restockable disposition, credit timing, credit without return, return without credit, and the tax/variance reversal basis.
7. Accept partial-allocation and cent-residue rules, stable source identity, and replay/rollback ownership across Procurement, Inventory, Payables, Accounting, and Workflow.

Until these boundaries are accepted and the required owner evidence is available, this document is a proposal only. It adds no API, schema, journal, or change to accepted accounting policy; the documentation-only issue ran no application tests, and the future regression tests above remain specifications rather than implemented tests.