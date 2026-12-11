# Treasury

AI-generated educational example. Not production software.

`erp-treasury` owns **simulated** bank accounts, CSV statement import, reconciliation
matching, bank charges, transfers (including educational FX differences), illustrative
cash forecasts and payment-batch settlement references. It never connects to a real
bank. All imports are local CSV paste/upload of simulated statements.

GL cash uses Accounting `AccountRole.CASH`. Bank charges post Dr `EXPENSE` / Cr `CASH`.
Receivables and Payables own customer/supplier payment journals; treasury matches
statement lines to those payments by reference/amount and does **not** re-post AP/AR
payments.

## Statement import and CSV preview

CSV header (required):

`bookingDate,valueDate,amount,currency,counterparty,reference,externalId`

Amounts are signed (positive inflow, negative outflow). Validation:

1. Duplicate `externalId` within the entity is rejected
2. Duplicate statement `sourceKey` is rejected
3. `opening + sum(amounts) == closing` at scale 2 (HALF_UP display; exact scale-2 inputs)

Status after import: `IMPORTED`.

`previewStatementCsv` performs the same parse/balance/duplicate checks **without writing**.
VIEWER may preview. Operator flow: POST `/treasury/statements/preview` →
`treasury/statement-preview.html` → Confirm import posts to `/treasury/statements`.

## Matching

Suggestions use exact amount+currency and value date within ±3 days, plus reference
text contains. One statement line may split across multiple targets when amounts sum
exactly; many lines may match one target when remainders sum exactly. `unmatch`
requires a reason and reopens lines via an audit trail.

Sign policy: inflows match `RECEIVABLE_PAYMENT` / `TRANSFER_IN`; outflows match
`PAYABLE_PAYMENT` / `TRANSFER_OUT` / `BANK_CHARGE`.

## Transfers and FX

Same-currency transfers require equal bank and functional amounts and update treasury
book balances only (no GL — cash remains in the company). Cross-currency or unequal
functional amounts post the difference only:

- Loss (`functionalFrom > functionalTo`): Dr EXPENSE / Cr CASH
- Gain (`functionalTo > functionalFrom`): Dr CASH / Cr REVENUE

### Worked FX example

EUR 100.00 out, USD 110.00 in, functional from 100.00 / functional to 95.00 → FX
difference **5.00** loss journal; EUR book −100.00; USD book +110.00.

`fxDifferenceTransfers` lists transfers where `fxDifference.signum() != 0`.
Screen: `/treasury/fx-differences` (from/to amounts, functional amounts, difference,
journal link).

## Forecast

Bank reconciliation uses a **signed** mapped-CASH book balance
(`trialBalance.debitBalance − creditBalance`). A credit cash balance
(overdraft) is therefore negative and contributes to the statement−book
difference (QA-0001).

Illustrative only: opening from latest statement closings (else mapped CASH trial
balance debit) plus open posted AR invoices and open posted AP invoices due in the
window, read from public Receivables/Payables APIs.

## Operator screens

`/treasury` — bank accounts and CSV import/preview  
`/treasury/statements/preview` — non-persisting CSV preview (POST)  
`/treasury/charges` — bank charge list + create; `/treasury/charges/{id}` detail  
`/treasury/batches` — payment batch list + create; `/treasury/batches/{id}` detail  
`/treasury/statements/{id}` — lines and match  
`/treasury/transfers` — same-currency and FX transfers  
`/treasury/fx-differences` — exchange differences report  
`/treasury/forecast` — illustrative cash forecast  
`/treasury/reconcile` — statement vs book  

ADMIN writes only; VIEWER reads (including CSV preview). CSRF hidden fields on forms.
