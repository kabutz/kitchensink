<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Payables

AI-generated educational example. Not production software.

`erp-payables` owns supplier invoices, three-way matching (PO / receipt / invoice),
tolerances, disputes, approval, non-PO expenses, supplier credits, AP
payments/allocation, payment proposals, payment schedules, aging and supplier
statements. It reads Procurement purchase-order and receipt quantities and posts
to the general ledger through Accounting `AccountRole` mappings
(`ACCOUNTS_PAYABLE`, `RECEIPT_ACCRUAL`, `INPUT_VAT`, `EXPENSE`, `CASH`). It does
not post inventory stock and does not invent receipt quantities.

Paired receipt-accrual creation (Dr INVENTORY / Cr RECEIPT_ACCRUAL) remains
Workflow's job. This module always posts the AP clearing side on PO invoice post;
tests seed a prior accrual journal so trial balance stays educationally sensible.
Expense invoices skip accrual and post Dr EXPENSE / Dr INPUT_VAT / Cr AP.

## Invoice lifecycle

Drafts snapshot supplier, PO line SKU/description/unit/PO unit price and compute
exclusive tax via Pricing. Match status starts `UNMATCHED`. Duplicate supplier
invoice numbers per entity+supplier are rejected. `sourceKey` is idempotent.
Supplier PO invoices, expense invoices and credit notes compare the complete normalized request,
including the document reference: an exact retry returns the original document ID, while reusing
the entity-scoped key with a changed reference or other payload value is rejected. Invoice and
credit posting accept only their eligible states, so repeating a completed post cannot add another
journal or subledger movement.

`matchInvoice` compares invoice quantity to remaining unmatched received quantity
(plus quantity-tolerance overage of PO ordered) and invoice unit price to PO unit
price (price-tolerance %). Clean match → `MATCHED`, auto-`APPROVED` when gross ≤
approval limit. Outside tolerance → `EXCEPTION`.

Invoice lines may reference one receipt line or provide explicit
`PayableInvoiceReceiptAllocationRequest` rows to span receipts. A reference to
one available receipt line is captured as an allocation automatically. Each
allocation must match the invoice order and PO line; `HELD` foreign-currency
values are rejected, and `UNAVAILABLE` legacy lines retain PO-price clearing.
Matched base quantity is bounded cumulatively by the receipt-line snapshot.
Allocation amounts use the immutable source extension and cumulative
`HALF_UP` cent rounding, and are returned on `PayableInvoiceLine`. The invoice
screen displays those receipt IDs, lines, base quantities and source amounts.

For lines with available allocations, invoice quantity above allocated receipt
quantity is an exception, and posting clears only the persisted allocation
amount. Invoice net less allocated receipt amount is posted to `EXPENSE`; the
existing PO-price match tolerance remains unchanged. Lines without available
allocations use the existing quantity × PO unit price clearing behavior.

Expense invoices (`invoice_kind=EXPENSE`) are created already `MATCHED` with no
PO; they follow submit / approve / post without three-way match.

Submit / approve / reject / post / cancel follow the documented transitions.
Payables invoice posting is irreversible in this subledger. Accounting's generic
journal reversal records a ledger reversal but does not update the AP invoice,
open balance or credited quantities. Open disputes set `disputed=true` and block
payment allocation until all disputes on the invoice are resolved.

An explicit exception override records its reason, changes the accepted header
and lines to `MATCHED`, then submits for approval; the approval step is still
required before posting.

On PO post (`SUPPLIER-INVOICE`):

1. Dr `RECEIPT_ACCRUAL` for Σ(persisted receipt-source amounts), or Σ(qty × PO unit price) for legacy/unallocated lines
2. Dr `INPUT_VAT` for tax
3. Dr/Cr `EXPENSE` for unfavorable/favorable net vs accrual variance
4. Cr `ACCOUNTS_PAYABLE` for gross
5. Due date = invoice date + 30 days (educational default)
6. Open balance starts at gross

On expense post (`SUPPLIER-EXPENSE`): Dr EXPENSE (net) / Dr INPUT_VAT / Cr AP.

Invoice and credit journals retain their source type and document reference
(`SUPPLIER-INVOICE`, `SUPPLIER-EXPENSE`, `SUPPLIER-CREDIT`), and the Payables
document stores the posted journal ID. Accounting's generic `reverseJournal`
creates a linked `REVERSAL` journal (`JOURNAL-<journal-id>` source reference) but
does not adjust the AP subledger. Use a posted supplier credit note for an AP
correction; Workflow-level orchestration for arbitrary ledger reversals remains
open.

Payments `recordPayment` post atomically (`SUPPLIER-PAYMENT`: Dr AP / Cr CASH)
then allocate to open non-disputed invoices. Payment proposals snapshot open
balances into a DRAFT batch and execute as payment(s) + allocations, grouped by
supplier. The entity-scoped `sourceKey` payload includes reference, supplier,
as-of date and the canonical invoice-ID set; exact retries return the existing
proposal, while changed payloads reject. Existing proposals without a stored
hash are checked against their saved header and lines on retry.

`reservePaymentProposalForBatch` gives one executable, single-supplier proposal
an exclusive entity-scoped reservation over its invoice balances. Repeating the
same reservation reference returns its saved state; a different active batch
cannot claim any reserved invoice. While reserved, direct proposal execution or
cancellation and ordinary payment allocation to its invoices are rejected.
`releasePaymentProposalReservation` records a reason and releases the hold;
`executeReservedPaymentProposal` revalidates the invoice balances and posts the
payment, allocations and reservation consumption atomically. Reservation history
keeps reserved, released and consumed events after an active hold is removed.

`reverseExecutedPaymentProposal` is restricted to that proposal's original
reserved execution. It asks Accounting to reverse the payment journal and stores
immutable reversal evidence for each allocation; it restores invoice open
balances without changing the original payment, its allocations or its journal.
The public proposal status is derived as `REVERSED` when that evidence exists;
the legacy stored proposal status remains `EXECUTED` to preserve its existing
database constraint. Exact reversal retries return the original evidence, while
retries with a different payload are rejected.

## Functional-currency posting boundary

Expense and purchase-order invoices may be drafted, matched and approved in
their transaction currency, but `postInvoice` rejects a currency different
from the legal entity's functional currency before creating a journal or
changing the AP invoice. New `recordPayment` postings enforce the same rule;
exact retries of an existing payment source key are resolved first and remain
idempotent. Payment proposal execution uses `recordPayment`, so a foreign-
currency proposal stays DRAFT and creates no payment, allocation, journal or
success audit event. Payables does not convert or re-denominate amounts.

This boundary does not rewrite historical invoices, payments or journals.
Supplier credits remain the existing correction path for posted invoices, and
there is no separate supplier-refund API. Posting a credit against a legacy
foreign-currency invoice is not converted or newly blocked by this change; an
accepted FX/correction policy for those records remains separate work.

## Calculations

Money uses two decimal places and HALF_UP. Quantities use six decimals.

Tax-exclusive:

- `net = round(quantity × invoiceUnitPrice, 2)`
- `tax = round(net × rate / 100, 2)`
- `gross = net + tax`

Expense lines supply exclusive net amount directly (quantity 1 × unit price).

### Worked example

10 units at EUR 40.00 with 20% exclusive VAT:

- net = round(10 × 40.00, 2) = **400.00**
- tax = round(400.00 × 0.20, 2) = **80.00**
- gross = **480.00**
- accrual clear = 10 × 40.00 PO price = **400.00**
- journal: Dr RECEIPT_ACCRUAL 400 / Dr INPUT_VAT 80 / Cr AP 480

Payment 480.00 clears open balance to 0.00; AP (2000) and receipt accrual (2100)
return to zero when the prior educational accrual journal is included.

For an amended order with 4 units received at EUR 10 and 6 later received at
EUR 12, an invoice for 10 units at EUR 12 has net EUR 120. Available receipt
snapshots allocate EUR 40 + EUR 72 = EUR 112 to `RECEIPT_ACCRUAL`; the EUR 8
net variance goes to `EXPENSE`, plus EUR 24 input VAT, for EUR 144 AP.

Expense EUR 100.00 + 20% VAT → Dr EXPENSE 100 / Dr INPUT_VAT 20 / Cr AP 120.

## Operator screens

`/payables` — invoice list, settings, PO capture, expense capture  
`/payables/invoices/{id}` — match / dispute / approve / post / schedule  
`/payables/payments` — record and allocate  
`/payables/proposals` — payment proposal draft / execute / cancel  
`/payables/aging` — aging buckets  
`/payables/statements?supplierId=&from=&to=` — supplier statement  

ADMIN writes only; VIEWER reads. CSRF hidden fields on forms. Personas are
local teaching identities, not production authentication.

## Migrations

- `V12001__payables_ap.sql` — supplier invoices, payments and settings
- `V12002__payables_dispute_proposal_expense.sql` — disputes, proposals, expenses and credit notes
- `V12003__payment_proposal_payload_hash.sql` — stable idempotency for proposal source payloads
- `V12004__payables_payment_proposal_reservations_and_reversals.sql` — durable proposal reservations and payment reversal evidence
- `V12005__payables_invoice_receipt_allocations.sql` — per-invoice-line receipt quantities and matched source amounts
