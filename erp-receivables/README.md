# Receivables

AI-generated educational example. Not production software.

`erp-receivables` owns customer invoices, credit notes, payment receipts,
allocation, aging and collections. It bills Sales billable quantities
(`shipped − invoiced`), optionally validates Fulfillment shipment references,
and posts to the general ledger through Accounting `AccountRole` mappings
(`ACCOUNTS_RECEIVABLE`, `REVENUE`, `OUTPUT_VAT`, `CASH`). It does not invent
shipped quantities and does not write tables owned by Sales, Fulfillment or
Accounting.

## Invoice lifecycle

Sales-sourced drafts snapshot customer, SKU, unit price and tax from the Sales
order line and reject quantities above the current billable amount. Manual
drafts resolve tax through Pricing and require a CRM customer identifier.
Drafts are editable/cancellable; posting is irreversible.

On post:

1. GL journal `CUSTOMER-INVOICE` / invoice reference —
   Dr AR / Cr REVENUE / Cr OUTPUT_VAT (role-mapped accounts).
2. Sales `recordInvoicedQuantity` with source key `INV-{invoiceId}-{lineNumber}`.
3. Due date = invoice date + entity payment terms (0–120 net days).
4. Open balance starts at gross.

Credit notes against posted invoices cannot exceed remaining line capacity
(`quantity − credited_quantity`, including draft reservations). Posting
`CUSTOMER-CREDIT` reverses revenue/VAT proportions and reduces open balance.

Payments `recordPayment` create and post atomically (`CUSTOMER-PAYMENT`:
Dr CASH / Cr AR), then allocate to open invoices. Unallocated remaining can be
refunded (`CUSTOMER-REFUND`: Dr AR / Cr CASH).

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

Payment 100.00 then 152.00 clears open balance to 0.00; trial balance AR (1100)
returns to zero when no other open activity remains.

## Operator screens

`/receivables` — invoice list, payment terms, sales billing create, manual draft  
`/receivables/invoices/{id}` — detail, post/cancel, credit create  
`/receivables/payments` — record and allocate  
`/receivables/aging` — aging buckets  
`/receivables/collections` — open posted invoices, overdue first  

ADMIN writes only; VIEWER reads. CSRF hidden fields on forms. Personas are
local teaching identities, not production authentication.
