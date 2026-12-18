<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Financial postings

AI-generated educational example. Not production software.

Accounting and tax effects are not inferred from inventory movements.
`erp-inventory` maintains physical quantities, FIFO cost layers and valuation,
but does not post receipt accrual, COGS, tax or other ledger entries. The
required integration contract and mandatory numerical reference case are in
`specs/00-architecture.md`; cross-module source effects remain deferred to
Workflow prompt 23.

Platform exposes `PlatformService.requireOpenFiscalPeriodForPosting`, an
administrator-only guard that must run inside the same transaction as the
posting effects. It locks the matching inclusive period until commit or
rollback and rejects missing or closed periods. Future accounting and
workflow orchestration must integrate the guard rather than rely on the
informational date lookup. `JdbcAccountingService.postDraft` invokes this
guard in its posting transaction. Future cross-module Workflow operations must
preserve that same transaction boundary; the current statement does not imply
that all stock and financial effects are already orchestrated together.

Inventory receipt, issue, transfer, count, adjustment and return transactions
are local physical-stock events only. The inventory dashboard displays
non-posting valuation from remaining FIFO-layer quantities and values. Any
future posting must coordinate inventory and Accounting inside one local
transaction, invoke the fiscal-period guard, and avoid duplicate journal
effects on retries.

Procurement purchase orders, acknowledgments, landed-cost estimates, receipts
and vendor returns are purchasing records only. A receipt retry is idempotent
within Procurement but does not create an Inventory movement or an Accounting
journal; a vendor return likewise does not reverse stock or post a credit.
Workflow prompt 23 must coordinate receipt stock, accrual, invoice/payment and
return reversals in one local transaction using stable source keys before any
of those effects are enabled.

## Proposed Procurement receipt and vendor-return handoff — KS-07-004

**Status: PROPOSED; limited source metadata accepted by Finance and
Integration.** The original handoff was reviewed against `origin/master` at
`8532fe172531cb61cbc5079e4691a8e99114764e`. Integration accepted only the
proposed source identity/date evidence on PR #440 head
`1f0e679d905ad379794635d66a2843a720d4eb7a`; Finance requested corrected
source-type names for Accounting's code limit. Finance and Integration
accepted only the corrected entity-scoped receipt/return identities,
candidate source types/references, and `receivedOn`/`returnedOn` source-event
dates on PR #586 head `5a8ca391ece1edde9bba08a56867d4faea713393`, merged as
`8ff1940ee3f53309bcd2a7e986bfd99082fd3909`. These dates are not approved
Accounting journal dates. The acceptance adds no posting API, account/tax
assignment, Inventory or journal effect, or claim that Procurement data is
financially available.

### Existing immutable purchasing evidence

| Source | Current public evidence | Boundary |
| --- | --- | --- |
| Purchase order | `ProcurementService.purchaseOrder(actor, entityId, id)` returns entity/order/supplier identity, order reference/date/status, header currency/total and line numbers, SKU, ordered/received/returned/cancelled quantities, unit, current unit price and landed-cost estimate. `purchaseOrderAmendments` returns before/after quantity and price plus recorded actor/time/reason. | Currency is the PO currency. The current line price is mutable through amendment; a receipt line does not identify which amendment snapshot applied. The read DTO has no functional amount, approval FX rate/source/date or landed-cost estimate basis. |
| Supplier receipt | `recordReceipt(...)` returns a stable receipt ID. `receipt(...)` exposes the entity-scoped receipt ID, PO ID, business reference, request `sourceKey`, `receivedOn`, `RECORDED` status and immutable lines: receipt line number, PO line number, SKU ID/code, actual quantity/unit, lot and supplier serial. | Receipt lines contain no unit price, currency, FX, functional amount, tax, actual landed-cost allocation or Inventory movement ID. `sourceKey` is the command retry key, not an accepted Accounting source key. `receivedOn` is a `LocalDate`, not a timestamp. |
| Vendor return | `returnToSupplier(...)` returns a stable return ID; `searchSupplierReturns(...)` exposes return ID/reference, receipt ID/line number, quantity, `returnedOn`, reason and `RECORDED`/`REVERSED` state. The receipt line supplies the unit and SKU identity. | The return has no unit, price, currency, FX, functional amount, tax, supplier-credit or Inventory reversal snapshot. `returnedOn` is a `LocalDate`. `reverseSupplierReturn(...)` returns a reversal ID, but no public read DTO exposes its reference, business date or reason; history records the reversal state/note and recorded time only. |

### Candidate source identities and dates

Accounting's existing posting idempotency key is entity + `sourceType` +
`sourceReference`. For a future Workflow consumer, the proposed physical source
identity is `(entityId, receiptId, receiptLineNumber)` for each receipt line,
and `(entityId, supplierReturnId)` for each one-line vendor-return event. A
candidate mapping is:

| Event | Candidate `sourceType` | Candidate `sourceReference` | Source date/quantity |
| --- | --- | --- | --- |
| Supplier receipt line | `PROC-RECEIPT-LINE` | `<receiptId>:<receiptLineNumber>` | `PurchaseReceipt.receivedOn`; actual receipt-line quantity in its recorded `unitCode` |
| Supplier return | `PROC-SUPPLIER-RETURN` | `<supplierReturnId>` | `SupplierReturn.returnedOn`; actual returned quantity for its linked receipt line/unit |
| Return reversal | `PROC-RETURN-REVERSAL` | `<reversalId>` (only after a public reversal read snapshot exists) | Original return quantity and a separately recorded reversal date; never edit the original return source |

These are proposals, not available posting contracts. The numeric event/line IDs
are preferable to user-entered references for replay identity; Procurement's
receipt `sourceKey` and receipt/return business references remain useful
diagnostic and command-idempotency fields but are not themselves accepted
financial source keys. `PurchaseOrderLine.returnedQuantity` is a mutable
aggregate; consumers must use the immutable `SupplierReturn` event, not infer
individual returns from that total. Any eventual financial reversal must have
its own stable source reference and must not overwrite the original return source.

### Review correction: Accounting-valid source types

Finance's review of PR #440 found that its original candidate source-type values
exceeded Accounting's 20-character limit. The replacement values above each
match Accounting's `[A-Z0-9][A-Z0-9_-]{0,19}` rule: `PROC-RECEIPT-LINE` (17
characters), `PROC-SUPPLIER-RETURN` (20), and `PROC-RETURN-REVERSAL` (20).
They remain proposed identifiers, not authorization to post. Integration's
acceptance covers only the entity-scoped receipt/return identities and the
`receivedOn`/`returnedOn` source event dates; those dates are not approved journal
posting dates. Finance's limited acceptance likewise does not establish a
posting-date or closed-period policy, receipt/return valuation, functional
currency amount, FX, tax, landed-cost allocation, account mapping, or reversal
read contract. Finance and Integration accepted only the bounded metadata
described above; it is not an available posting contract for dependent
implementation.

### Price, FX and valuation gaps

`PurchaseOrderLine.unitPrice` and `PurchaseOrder.total` are available in the
order's header currency, and `landedCostEstimate` is explicitly an estimate.
At submission Procurement chooses dated FX for the approval calculation, but
the public `PurchaseOrder` snapshot exposes neither the persisted functional
approval amount nor the FX rate, rate source or effective date. Receipts and
returns do not carry that approval FX or any receipt/return-time monetary
snapshot. A public consumer must not read Procurement tables to obtain those
internal fields.

For example, an order for 10 EA at EUR 40 may receive 4 EA before the outstanding
6 are amended to EUR 45. The receipt records 4 EA and its order-line identity;
the current PO line now reports EUR 45. Multiplying the old receipt by that
current price gives EUR 180, while EUR 160 from the old price is only a
hypothesis unless a receipt-time price snapshot is available. A later return
of 2 EA is quantity evidence, not proof of an EUR 80 supplier credit. Neither
amount is available as an immutable receipt/return valuation today.

Missing receipt/return-level source values include the effective unit-price
revision, an immutable per-line amount, an invoice/receipt-specific currency
(the linked PO does expose its order currency), functional currency/amount and
rounding, FX rate/source/date tied to the receipt, actual freight/duty
allocation, landed-cost basis/amount, tax treatment, and AP invoice/credit/payment
references. The `receiptMatchingSnapshot` in
`docs/agents/logistics/procurement-matching-snapshot-gap.md` is a separate
PROPOSED persistence/API addition for these fields; it remains unaccepted and
is not implied by this handoff. The FX-history note in
`docs/agents/logistics/procurement-fx-history-proposal.md` is also PROPOSED; it
does not make the receipt/return rate available to consumers.

The event granularity and source-date evidence are accepted only at the limited
proposal level described above. Finance and Integration accepted the corrected
receipt/return source types, references and entity-scoped identities; the
reversal source remains conditional on a public immutable reversal read
snapshot. The still-open accounting-date, amount/currency/FX and
return/reversal semantics must be decided before implementation. Until then,
Procurement remains purchasing evidence only; no journal call, stock effect,
accrual, supplier credit or functional valuation may be inferred from these
records. Procurement and Accounting source observations were reviewed at
`c4435eb4b1ffea34e70cc31bc8e0b92781dfc75d` and those module files are unchanged
through current `origin/master` `d92763d7e98984f38ae4ea18319c0a3adfdfd70b`.
This documentation-only correction ran no application tests.

Quotations snapshots Pricing amounts and customer-credit state for review.
Accepted quotes and their conversion-eligibility previews are not Sales orders:
they do not reserve Inventory, create receivables or post Accounting entries.
The eventual Sales/Workflow integration must preserve the accepted snapshot,
use stable source references, and coordinate stock and financial effects in
the owning modules.

Sales snapshots quote/Pricing amounts and customer-credit state, records
estimated representative commissions, and allocates already-shipped quantity
to a future billing source. None of these operations creates an invoice,
receivable, commission payable, tax journal or other Accounting entry. Sales
reservation and fulfillment call Inventory, the sole owner of physical stock
and issue movements. Return authorization only reserves the permitted return
quantity against shipped units; approval does not receive stock, refund cash
or post a credit. Workflow prompt 23 is the integration boundary for Sales
returns, Receivables invoicing and coordinated financial/stock effects.

## Accepted payroll and employee reimbursement account roles — KS-REC-148

The following Accounting roles identify accounts for approved payroll and
employee reimbursement snapshots; they do not themselves authorize or create
journals:

| Role | Account type | Payroll run | Reimbursement run |
| --- | --- | --- | --- |
| `PAYROLL_EXPENSE` | `EXPENSE` | Debit gross payroll. | — |
| `ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE` | `LIABILITY` | Credit illustrative withholding; this is not a tax determination. | — |
| `NET_PAYROLL_PAYABLE` | `LIABILITY` | Credit net payroll. | — |
| `EMPLOYEE_REIMBURSEMENT_EXPENSE` | `EXPENSE` | — | Debit the approved reimbursement total. |
| `EMPLOYEE_REIMBURSEMENT_PAYABLE` | `LIABILITY` | — | Credit the same total. |

Each entity must explicitly map these roles through `AccountingService.mapAccount`;
they are not inferred from generic `EXPENSE`, trade `ACCOUNTS_PAYABLE` or
`CASH` accounts, and an unmapped role fails closed. The demo chart seeds
dedicated accounts for entity 1 only; those accounts are not automatically
mapped. Journal posting, tax, employer contributions and cash settlement remain
outside this mapping contract.
