<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Financial postings

AI-generated educational example. Not production software.

Accounting and tax effects are not inferred from physical inventory movements.
`erp-inventory` owns physical quantities, FIFO cost layers, valuation and
movements; Inventory itself does not post receipt accrual, COGS, tax or other
ledger entries. Workflow prompt 23 is the cross-module integration boundary.
Selected Procurement-receipt, shipment-COGS, and production WIP/output/scrap
paths are integrated, but other financial effects remain partial or deferred.
The required integration contract and mandatory numerical reference case are
in `specs/00-architecture.md`.

Platform exposes `PlatformService.requireOpenFiscalPeriodForPosting`, an
administrator-only guard that must run inside the same transaction as the
posting effects. It locks the matching inclusive period until commit or
rollback and rejects missing or closed periods. Future accounting and
workflow orchestration must integrate the guard rather than rely on the
informational date lookup. `JdbcAccountingService.postDraft` invokes this
guard in its posting transaction. Future cross-module Workflow operations must
preserve that same transaction boundary; the current statement does not imply
that all stock and financial effects are already orchestrated together.

Direct Inventory receipt, issue, transfer, count, adjustment and return
operations remain local physical-stock events only. The inventory dashboard
displays non-posting valuation from remaining FIFO-layer quantities and values.
Workflow services may coordinate specific cross-module posting paths through
public APIs; they do not change direct Inventory semantics. Other postings must
coordinate Inventory and Accounting inside one local transaction, invoke the
fiscal-period guard, and avoid duplicate journal effects on retries.

Procurement purchase orders, acknowledgments, landed-cost estimates, recorded
receipts and vendor returns are purchasing evidence. Direct
`ProcurementService.recordReceipt` remains non-posting; a separate Workflow
operation posts eligible recorded receipts as described below. Vendor returns
remain record-only and do not reverse stock or post supplier credits. Workflow
prompt 23 must coordinate remaining invoice/payment and return effects in one
local transaction using stable source keys.

## Current integrated receipt and shipment posting boundaries

Verified against `origin/master` `a91dc1ac821d8912ec63ac2577ce8bcd72e7cc2c`.
These are narrow workflows, not a complete source set for cash conversion:

- **Receipt valuation:** `ProcurementService.receiptMatchingSnapshot` exposes
  immutable receipt-time PO source unit price, extension, source currency and
  valuation status. `AVAILABLE` is usable only when the source currency matches
  the entity functional currency; `HELD` indicates foreign currency and
  `UNAVAILABLE` indicates legacy receipts without recoverable price evidence.
  The snapshot provides neither FX conversion nor landed cost.
- **Receipt posting:** `PurchaseReceiptPostingWorkflowService.postReceipt`
  accepts recorded receipts with available functional-currency valuation,
  creates one Inventory receipt/movement in one destination bin, and posts a
  `RECEIPT_ACCRUAL` journal for each nonzero line using `receivedOn`. Its durable
  result links Procurement, Inventory and Accounting records; exact retries do
  not repeat effects. Direct `recordReceipt` remains record-only.
- **Shipment COGS:**
  `ShipmentPostingWorkflowService.confirmShipmentAndPostCogs` posts nonzero
  Inventory movement-line costs for shipment-issue lines in a newly confirmed
  shipment. It does not post COGS or stock/credit reversals for returns.
- **Inventory history:** `InventoryService.valuation` is current FIFO value.
  `openTraceSnapshot` and `traceBatch` provide recorded-time, exact-identity
  movement evidence with bounded paging, not an entity-wide posting-date
  inventory balance.

## Procurement receipt and vendor-return handoff — KS-07-004

**Status: PARTIALLY INTEGRATED.** Earlier Finance and Integration reviews
accepted bounded source identity/date metadata. Receipt-time matching evidence,
same-functional-currency receipt posting, and the bounded Workflow linked-return
credit path are integrated (see the current boundaries above); posted-return
reversal and broader FX/landed-cost support remain **PROPOSED**. The original handoff was reviewed
against `origin/master` at `8532fe172531cb61cbc5079e4691a8e99114764e`.
Integration accepted the proposed source identity/date evidence on PR #440 head
`1f0e679d905ad379794635d66a2843a720d4eb7a`; Finance requested corrected
source-type names for Accounting's code limit. Finance and Integration
accepted the corrected entity-scoped receipt/return identities, candidate
source types/references, and `receivedOn`/`returnedOn` source-event dates on
PR #586 head `5a8ca391ece1edde9bba08a56867d4faea713393`, merged as
`8ff1940ee3f53309bcd2a7e986bfd99082fd3909`. That metadata acceptance did not
itself add posting effects or approve a general journal-date policy; the
integrated receipt operation separately uses `receivedOn` for its posting date.

### Existing immutable purchasing evidence

| Source | Current public evidence | Boundary |
| --- | --- | --- |
| Purchase order | `ProcurementService.purchaseOrder(actor, entityId, id)` returns entity/order/supplier identity, order reference/date/status, header currency/total and line numbers, SKU, ordered/received/returned/cancelled quantities, unit, current unit price and landed-cost estimate. `purchaseOrderAmendments` returns before/after quantity and price plus recorded actor/time/reason. | Currency is the PO currency. The current line price is mutable through amendment; the current PO read alone does not establish a receipt's historical price. `receiptMatchingSnapshot` below preserves that source-price evidence. The PO read has no functional approval amount, FX rate/source/date or landed-cost estimate basis. |
| Supplier receipt | `recordReceipt(...)` returns a stable receipt ID. `receipt(...)` exposes the entity-scoped receipt ID, PO ID, business reference, request `sourceKey`, `receivedOn`, `RECORDED` status and immutable lines: receipt line number, PO line number, SKU ID/code, actual quantity/unit, lot and supplier serial. `receiptMatchingSnapshot(...)` separately exposes immutable receipt-time source unit price, source extension, source currency and valuation status. | Direct `recordReceipt` remains non-posting. Matching evidence is PO source-price evidence, not FX-converted functional value, tax, or actual landed cost. `sourceKey` is the command retry key, not the Workflow posting identity. The separate Workflow mapping carries Inventory movement and journal links. |
| Vendor return | `returnToSupplier(...)` records entity/receipt-line identity, quantity, `returnedOn`, reason and `RECORDED`/`REVERSED` state. For one recorded return linked to one posted PO invoice line, `SupplierReturnPostingWorkflowService` coordinates an exact original-layer Inventory issue and a draft one-line Payables return credit, then persists the receipt, invoice, movement, allocation, credit and journal mapping. | Direct Procurement return commands remain non-posting. Workflow rejects missing/held/zero receipt source journals, mismatched source layers, changed source journals and closed return/credit periods; it does not infer FX or landed costs. Procurement's reversal identity still lacks an accepted read snapshot and has no Workflow financial reversal path. |

### Integrated one-line return/credit posting and reversal gap

Accounting's existing posting idempotency key remains entity + `sourceType` +
`sourceReference`. For the implemented return operation, Workflow uses
`PROC-SUPPLIER-RETURN` with the numeric `supplierReturnId`; its journal date is
the event's `returnedOn`. The linked Payables credit journal retains Payables'
`SUPPLIER-CREDIT` source type, credit reference and independent `creditDate`.
The immutable Workflow mapping records the return, credit, posted PO invoice,
Procurement receipt line, Inventory receipt/source bin/movement, original receipt-accrual
and AP invoice journals, return/credit journals, canonical hash, and exact
Inventory FIFO layer IDs/values. Exact retries return that mapping; a second
credit for the same return is rejected.

| Event | `sourceType` / `sourceReference` | Posting date and scope |
| --- | --- | --- |
| Supplier return | `PROC-SUPPLIER-RETURN` / numeric `supplierReturnId` | `SupplierReturn.returnedOn`; one recorded return and one single-line return-linked credit for a posted PO invoice |
| Payables credit | `SUPPLIER-CREDIT` / Payables credit reference | The credit's own `creditDate`; Payables retains invoice-line, tax, open-balance and source-journal validation |
| Return reversal | Candidate `PROC-RETURN-REVERSAL` / reversal ID | Not implemented: Procurement has no public immutable reversal read snapshot for Workflow |

`PurchaseOrderLine.returnedQuantity` remains a mutable aggregate; Workflow uses
the immutable `SupplierReturn` event, not that total, as the source identity.
Direct Procurement return/reversal commands remain non-posting. FX conversion,
landed-cost allocation, standalone credits, payments/refunds and a posted-return
reversal are outside this first Workflow slice.

### Historical review correction: Accounting-valid source types

Finance's review of PR #440 found that its original candidate source-type values
exceeded Accounting's 20-character limit. The integrated return source type
`PROC-SUPPLIER-RETURN` (20) matches Accounting's
`[A-Z0-9][A-Z0-9_-]{0,19}` rule; `PROC-RETURN-REVERSAL` (20) remains a candidate
only. The earlier `PROC-RECEIPT-LINE` candidate is superseded by the integrated
receipt workflow's `PROCUREMENT-RECEIPT` source type. `returnedOn` is used as the
date for this specific return operation and does not establish a general journal-
date policy for other source events.

### Receipt source price, FX and remaining valuation gaps

`PurchaseOrderLine.unitPrice` and `PurchaseOrder.total` are available in the
order's header currency, and `landedCostEstimate` is explicitly an estimate.
The integrated `receiptMatchingSnapshot` preserves each receipt line's source
unit price, source extension (quantity times price, rounded to cents), PO
currency and valuation status. `AVAILABLE` means that source currency matches
the entity's functional currency; `HELD` identifies foreign-currency source
values, while legacy receipts without recoverable price evidence are
`UNAVAILABLE`. The snapshot does not translate currency or include landed cost.
Procurement's dated FX used for order approval is not exposed as receipt FX, and
the receipt-posting workflow does not infer a rate from it.

For example, an order for 10 EA at EUR 40 may receive 4 EA before the remaining
6 are amended to EUR 45. The receipt snapshot preserves the EUR 40 source price
and EUR 160 source extension; the current PO line's EUR 45 price does not
rewrite it. For an EUR-functional entity, the Workflow receipt path can post
that available source value to Inventory and receipt accrual. For a different
functional currency the source is held and the workflow does not invent an FX
conversion. A later return of 2 EA remains quantity evidence unless it is
consumed by the narrow linked-credit Workflow operation above, which requires
the exact original source-layer value to match the Payables credit allocation.
It does not infer a supplier credit amount from quantity or current PO price.

Remaining receipt/return gaps include FX rate/source/date and converted
functional value for foreign-currency receipts, actual freight/duty allocation,
and landed-cost basis/amount. Workflow only consumes an existing same-currency
Payables credit and does not create payments, refunds or standalone credits. The
public Procurement reversal read remains incomplete, so no posted-return
reversal workflow exists. The earlier
`procurement-matching-snapshot-gap.md` design is superseded for the receipt-time
source-price API, which is now integrated; the separate FX-history note in
`docs/agents/logistics/procurement-fx-history-proposal.md` remains PROPOSED and
does not supply receipt/return FX to consumers.

The earlier Finance and Integration metadata acceptance remains limited to
entity-scoped identities and source dates. The integrated receipt uses
`receivedOn`; the linked return journal uses `returnedOn`, and the Payables
credit journal retains its own `creditDate`. These operation-specific dates do
not establish a general journal-date policy. Direct Procurement receipt/return
commands remain non-posting; FX and return-reversal effects remain unsupported.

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

## Production WIP, output and scrap postings — KS-REC-311

`ProductionRunWorkflowService.issueComponents` records each accepted Inventory
issue movement once as `MFG-WIP-MATERIAL` / `MOVEMENT:<movementId>`; a positive
cost posts a journal debiting `WORK_IN_PROGRESS` and crediting `INVENTORY` by
the movement's authoritative FIFO cost. `OutputReportWorkflowService`
capitalizes each consumed labor or overhead allocation by debiting WIP and
crediting the mapped expense account, only when that account has sufficient
previously recognized debit balance. It does not create a second expense
debit or invent an offset.

Each positive accepted output report has its own `MFG-WIP-OUTPUT` /
`OUTPUT-REPORT:<outputReportId>` journal. It debits `INVENTORY` for accepted
good output and `PRODUCTION_SCRAP_EXPENSE` for accepted scrap, then credits WIP
for those exact values. Rework, unreported output and residual cost remain in
WIP.

`WipMaterialReturnWorkflowService.returnWipMaterial` records an explicit
physical return against one exact Workflow-linked Inventory issue line. Its
entity-unique return reference and reason are trimmed (the reference is also
uppercased); the request hash uses the fixed-order UTF-8/hex preimage described
by the Workflow contract: schema version, event kind, entity, UTF-8-hex
reference, issue movement, issue line, destination bin, normalized quantity,
return date, restockable decision, and UTF-8-hex reason, each in a fixed order
with a trailing newline. Caller-provided unit costs are not accepted. Inventory
allocates the return's source value from the same ordered cumulative quantity
and cent stream used by production dispositions, and Workflow subtracts prior
returns when checking remaining WIP before a later posting.

Each positive returned source value posts `MFG-WIP-MAT-RETURN` /
`RETURN-MOVEMENT:<inventoryMovementId>`: restockable material debits
`INVENTORY`; material that cannot be restocked debits
`PRODUCTION_SCRAP_EXPENSE`; both credit `WORK_IN_PROGRESS` by Inventory's
allocated source value. A proven zero-cent return persists an immutable
no-journal result. Return request and posting events, the Inventory movement,
the journal or no-journal result, and the audit record share one transaction.
Exact canonical retries reuse persisted evidence even after period close;
changed payload reuse conflicts. The operation does not edit an output report,
reverse previously received finished goods, or turn direct Inventory return
commands into financial postings.

For example, issuing 5 EA at EUR 10 creates EUR 50 of WIP. An output report
first allocates 2 EA to good output and consumes EUR 20. A later one-unit
restockable return receives EUR 10 and debits Inventory; a separate
non-restockable one-unit return receives EUR 10 and debits production scrap
expense. Both returns credit WIP, leaving the final 1 EA and EUR 10 in WIP.
The source quantity and value reconcile as `2 + 1 + 1 + 1 = 5 EA` and
`20 + 10 + 10 + 10 = EUR 50`; Workflow infers no return for the remainder.
Workflow migration `V23022` owns the immutable return authorization and WIP
posting evidence.

Workflow posting rows, source-owner writes, the output-report link when
applicable, and Accounting journals share the owning transaction.
`workflow_wip_accounting_posting` and
`workflow_wip_material_return_posting` store each event's canonical payload
hash and journal or durable no-journal result. Exact retries reuse the saved
event/journal, including after fiscal period close; changed payloads conflict.
The recorded WIP and applicable Inventory account IDs prevent mid-work-order
remapping from splitting the same control balance across different accounts.
New positive journals require explicit same-entity role mappings and an open
business-date period in Platform and Accounting; material issues, restockable
returns and good output require distinct WIP and Inventory accounts. A proven
zero-cent event is recorded without an empty journal; missing or unavailable
cost evidence fails closed. Workflow migrations `V23021` and `V23022` own the
production posting and return event/posting evidence, respectively.
