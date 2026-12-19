<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Receivables

AI-generated educational example. Not production software.

`erp-receivables` owns customer invoices, credit notes, debit notes, write-offs,
payment receipts, allocation, aging, collections, customer statements and
non-posting dunning simulations. It bills Sales billable quantities
(`shipped − invoiced`), optionally validates Fulfillment shipment references,
and posts to the general ledger through Accounting `AccountRole` mappings
(`ACCOUNTS_RECEIVABLE`, `REVENUE`, `OUTPUT_VAT`, `CASH`, `EXPENSE`). It does not
invent shipped quantities and does not write tables owned by Sales, Fulfillment
or Accounting.

## Invoice lifecycle

Sales-sourced drafts snapshot customer, SKU, unit price and tax from the Sales
order line and reject quantities above the current billable amount. Manual
drafts resolve tax through Pricing and require a CRM customer identifier.
Subscription-sourced drafts use `ReceivablesService.createSubscriptionInvoice`;
they require an exclusive Pricing rule effective on the supplied invoice date
and snapshot the supplied country code without treating Pricing rules as
country-specific. They remain ordinary Receivables drafts; no Subscription or
Workflow consumption is performed by this operation.
Invoice retries are idempotent only when the entity, source key, document
reference and normalized invoice payload all match; reusing a source key with a
different reference or payload is rejected. Reference matching is checked
separately from the persisted payload hash, preserving existing stored hashes.
**Pro forma** drafts use the same manual args with `pro_forma=true`;
`postInvoice` rejects them until `convertProForma` clears the flag (history
note; still DRAFT). Drafts are editable/cancellable; posting is irreversible.
Draft detail shows a **posting preview** of role-mapped GL lines without posting.
Migration: `V11003__receivables_pro_forma.sql`.

On post:

1. GL journal `CUSTOMER-INVOICE` / invoice reference —
   Dr AR / Cr REVENUE / Cr OUTPUT_VAT (role-mapped accounts).
2. Sales `recordInvoicedQuantity` with source key `INV-{invoiceId}-{lineNumber}`.
3. Due date = invoice date + entity payment terms (0–120 net days).
4. Open balance starts at gross.

Print layout: `/receivables/invoices/{id}/print` (read-only, print CSS).
Operator: Create pro forma on `/receivables`; detail badge + Convert; Post hidden
while pro forma.

## Service-source invoices

`ReceivablesService.createServiceInvoice` creates a manual-form invoice draft
with the distinct `SERVICE` source type and the stable `SERVICE:<workId>` key.
Workflow is responsible for validating the completed Service source, approved
charge lines, same-entity customer, and Service-owned source-to-invoice link;
Receivables owns invoice identity, tax calculation, posting, open balance and
the accounting journal. Receivables has no dependency on Service and does not
read Service tables.

The invoice date selects the current effective Pricing tax rule for each
explicit Service tax category. `ReceivableInvoiceLine.taxRuleId` snapshots the
resolved rule ID alongside category, rate, inclusive treatment, net, tax and
gross values. Service-source retries remain idempotent on entity/source key and
the normalized invoice payload. These changes do not infer a rate, customer,
bill-to address or source key in Receivables.

| Rule | Test evidence |
| --- | --- |
| AR-SERVICE-01 distinct `SERVICE` type/key and exact retry | `ReceivablesServiceTest.createsServiceInvoiceWithStableSourceAndEffectiveTaxRuleId` |
| AR-SERVICE-02 invoice-date tax-rule ID and amount snapshot | `ReceivablesServiceTest.createsServiceInvoiceWithStableSourceAndEffectiveTaxRuleId`; Workflow `ServiceBillingWorkflowTest.postsOneInvoiceForMixedWorkAndReturnsThePersistedLinkOnRetry` |
| AR-SERVICE-03 posting remains owned by Receivables and Accounting | Workflow `ServiceBillingWorkflowTest.postsOneInvoiceForMixedWorkAndReturnsThePersistedLinkOnRetry` |

## Functional-currency posting boundary

New invoice postings and payment receipts must use the legal entity's
`PlatformService` functional currency. `postInvoice` rejects a foreign-currency
manual, subscription or Sales draft before ledger or Sales side effects; a
Sales rejection does not advance billed quantity. Foreign drafts remain readable, and
converting a pro forma does not bypass the currency check. Posting previews
remain non-posting views and do not imply FX conversion. Payables does not
provide an exchange-rate conversion or an immutable functional-currency
snapshot for Receivables, so no conversion is inferred.

`recordPayment` applies the same check only to a new payment, after resolving
the existing entity/source-key retry. Exact retries still return the stored
payment and journal; a rejected foreign request leaves its key available for a
valid functional-currency request.

Historical invoices and payments are not rewritten or migrated. The existing
credit-note, debit-note, write-off and refund correction paths are deliberately
unchanged and continue using their stored amounts; a legacy foreign-currency
correction may therefore still flow to Accounting without conversion. This is
an unresolved owner-policy boundary, not FX support, and should not be blocked
without an accepted correction contract.

## Credit notes

Credit notes against posted invoices cannot exceed remaining line capacity
(`quantity − credited_quantity`, including draft reservations). Posting
`CUSTOMER-CREDIT` reverses revenue/VAT proportions and reduces open balance.
Credit-note retries likewise require the original entity, source key, reference
and normalized credit payload. Failed invoice or credit creation/posting
transactions leave their documents, histories, audit events and ledger effects
unchanged, so a corrected retry can proceed.

## Debit notes

Debit notes are the opposite of credits: additional charges against a posted
invoice (for example underbilling). Lines reference invoice line numbers and
reuse the line unit price / tax snapshot. Draft → post:

- GL `CUSTOMER-DEBIT`: Dr AR / Cr REVENUE / Cr OUTPUT_VAT
- Invoice `open_balance` increases by debit gross (may exceed original gross)
- Invoice history records the increase; status stays `POSTED`

## Write-offs

`writeOffInvoice` posts a partial or full reduction of open balance on a
`POSTED` invoice with `open_balance > 0` (`0 < amount ≤ open_balance`):

- GL `CUSTOMER-WRITEOFF`: Dr EXPENSE / Cr AR (`sourceReference` = business reference)
- Idempotent on `sourceKey` (payload hash includes invoice, reference, date, amount, reason)
- Status remains `POSTED` even when open balance reaches zero
- Invoice history records the write-off

## Payments

Payments `recordPayment` create and post atomically (`CUSTOMER-PAYMENT`:
Dr CASH / Cr AR), then allocate to open invoices. `amount` remains the original
receipt; `refundedAmount` tracks cumulative refunds. The invariant is
`allocatedAmount + remainingAmount + refundedAmount = amount`. Unallocated
remaining can be refunded (`CUSTOMER-REFUND`: Dr AR / Cr CASH), including after
partial allocation; the payment screen displays original, refunded and remaining
amounts separately. The existing `allocatePayment` overload without an
allocation reference remains intentionally additive: every valid call applies
its amount again. The separate overload with an `allocationReference` trims
and uppercases the key, stores an immutable entity-scoped allocation event,
and treats only an exact payment/invoice/amount/currency retry as a no-op.
Reusing that key for a changed payload rejects; different keys remain additive
even when their amounts are equal. A replay remains a no-op after later
allocations change the current balances. Historical aggregate allocation rows
are not backfilled with invented references. An exact `recordPayment` retry is
scoped by entity and `sourceKey` and must match its reference, customer,
currency, date and amount;
reusing the key with a changed reference or payload rejects. Reference matching
is checked separately from the persisted payload hash, preserving existing hash
formats. A successful retry returns the original payment and journal without
adding another CASH posting. Allocation only changes the receivable subledger;
it does not post a second journal. Each refund has an entity-unique
`refundReference`; an identical retry is a no-op, while reuse with a changed
amount or reason rejects.

## Aging and collections

`aging(asOf)` considers only POSTED invoices with a positive open balance.
An invoice due on or after `asOf` is CURRENT; overdue days are measured as
whole calendar days from the due date to `asOf`. Buckets are 1–30, 31–60,
61–90 and over 90 days. Amounts use the current open balance after allocations,
credits, debits and write-offs; a fully settled invoice contributes neither an
amount nor an invoice count.
The current `AgingBucket` contract does not group or convert currencies, so
mixed-currency totals are not a functional-currency exposure report; currency
conversion requires a separate approved contract.

`collectionsQueue` includes all POSTED invoices with a positive open balance,
including invoices not yet due. It searches literal, case-insensitive invoice
references and customer names, and orders by due date ascending then invoice ID.
Pages are zero-based, with sizes from 1 to 100. Very large page indexes produce
an empty page rather than overflowing the SQL offset.

## Dunning simulation

Non-posting, local only — no outbound email. For each posted invoice with
`open_balance > 0` and `dueDate < asOf`:

| Level | Days overdue |
| --- | --- |
| L1 | ≥ 1 |
| L2 | ≥ 30 |
| L3 | ≥ 60 |

`simulateDunning` returns notices without persisting.
`runDunningSimulation` persists an auditable snapshot in
`receivables_dunning_run` + `receivables_dunning_notice` (idempotent on
entity + `sourceKey` for the same as-of date; reusing the key with a different
date is rejected). The saved snapshot is unchanged by later payments or other
open-balance changes. Screen: `/receivables/dunning`.

## Customer statement

`customerStatement` builds opening/closing balances and activity lines for an
inclusive date range. Activity includes INVOICE / DEBIT (debits), CREDIT /
PAYMENT / WRITEOFF (credits). Screen: `/receivables/statements`.

Opening balance formula:

`invoices_before + debits_before − credits_before − allocations_before − writeoffs_before`

## Calculations

Money uses two decimal places and HALF_UP. Quantities use six decimals.

Tax-exclusive (example used in tests):

- `net = round(quantity × unitPrice, 2)`
- `tax = round(net × rate / 100, 2)`
- `gross = net + tax`

Tax-inclusive:

- `gross = round(quantity × unitPrice, 2)`
- `net = round(gross / (1 + rate / 100), 2)`
- `tax = gross − net`

### Worked example

3 units at EUR 70.00 with 20% exclusive VAT:

- net = round(3 × 70.00, 2) = **210.00**
- tax = round(210.00 × 0.20, 2) = **42.00**
- gross = **252.00**

Payment 100.00 then 152.00 posts EUR 252.00 total to mapped CASH and credits AR
for the same amount; allocating both receipts clears the invoice and AR trial
balance (1100) to 0.00. Exact retries do not duplicate the CASH debit. This
verifies the Receivables-to-Accounting ledger handoff only; it is not a bank
statement match or the still-pending Workflow-level cash reconciliation.

Write-off 100.00 then 152.00 also clears open balance via Dr 6000 / Cr 1100.
Debit note of 1 unit (84.00 gross) raises open balance from 252.00 to 336.00.

## Operator screens

`/receivables` — invoice list, payment terms, sales billing create, manual draft  
`/receivables/invoices/{id}` — detail, posting preview, post/cancel, credit/debit/write-off  
`/receivables/invoices/{id}/print` — printable layout  
`/receivables/credits/{id}` / `/receivables/debits/{id}` — credit/debit post  
`/receivables/payments` — record and allocate  
`/receivables/aging` — aging buckets  
`/receivables/collections` — open posted invoices, overdue first  
`/receivables/statements` — customer statement  
`/receivables/dunning` — dunning simulation  

ADMIN writes only; VIEWER reads. CSRF hidden fields on forms. Personas are
local teaching identities, not production authentication.

## Migrations

- `V11001__receivables_ar.sql` — invoices, credits, payments
- `V11002__receivables_writeoff_dunning_debit.sql` — write-offs, debit notes, dunning runs;
  relaxes open-balance ≤ gross so debit notes can increase AR
- `V11003__receivables_pro_forma.sql` — pro forma invoice drafts
- `V11004__receivables_payment_refunds.sql` — cumulative refund amount and payment balance constraints
- `V11005__receivables_refund_idempotency.sql` — entity-unique refund references and retry payloads
- `V11006__receivables_payment_allocation_references.sql` — entity-unique payment allocation events
- `V11007__receivables_allocated_payment_refunds.sql` — refund references retain exact allocation evidence
- `V11008__receivables_subscription_invoice_source.sql` — additive `SUBSCRIPTION` invoice source type
- `V11009__receivables_service_source.sql` — add the Service invoice source type without removing `SUBSCRIPTION`
- `V11010__receivables_tax_rule_snapshot.sql` — preserve Pricing rule IDs on invoice lines
- `V11011__receivables_asset_disposal_source.sql` — `ASSET_DISPOSAL` invoice source and immutable buyer-obligation assertion per confirmed disposal
