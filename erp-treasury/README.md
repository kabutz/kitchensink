<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Treasury

AI-generated educational example. Not production software.

`erp-treasury` owns **simulated** bank accounts, CSV statement import, reconciliation
matching, bank charges, transfers (including educational FX differences), illustrative
cash forecasts, payment-batch settlement references and executable payment batches. It
never connects to a real bank. All imports are local CSV paste/upload of simulated
statements.

GL cash uses Accounting `AccountRole.CASH`. Bank charges post Dr `EXPENSE` / Cr `CASH`.
Receivables and Payables own customer/supplier payment journals; treasury matches
statement lines to those payments by reference/amount and does **not** re-post AP/AR
payments.

## Statement import and CSV preview

CSV header (required):

`bookingDate,valueDate,amount,currency,counterparty,reference,externalId`

Amounts are signed (positive inflow, negative outflow). Validation:

1. Duplicate `externalId` within one CSV or anywhere else in the entity is rejected
2. Duplicate statement `sourceKey` or statement reference is rejected
3. `opening + sum(amounts) == closing` at scale 2 (HALF_UP display; exact scale-2 inputs)

Status after import: `IMPORTED`. Parsing, duplicate and balance validation precede header/line
inserts. A rejected duplicate-line import leaves no statement rows or consumed reference/key, so a
corrected CSV can be retried with the same metadata. A successfully imported source key or reference
remains entity-unique.

`previewStatementCsv` performs the same parse/balance/duplicate checks **without writing**.
VIEWER may preview. Operator flow: POST `/treasury/statements/preview` →
`treasury/statement-preview.html` → Confirm import posts to `/treasury/statements`.

## Transaction source keys

Bank charges, transfers, and payment batches bind each entity-scoped `sourceKey`
to the canonical request payload. An identical retry returns the original record;
reusing the key with a changed payload rejects. `V13002` stores the payload hashes
and lazily reconstructs them for existing rows on exact retries.

## Executable payment batches

The legacy `createPaymentBatch` API remains a reference-only `SETTLED` record for
already-posted Payables payments. The additive executable-batch API persists a
Treasury-owned `DRAFT` → `APPROVED` → `EXECUTED` lifecycle, with cancellation before
execution and reversal after execution. It snapshots reserved proposal and invoice
membership, tracks state history, and scopes references and idempotency keys to the
legal entity.

Draft creation verifies public Payables proposal and reservation data but does not
reserve proposals or create payment/accounting effects. The reservation reference is
`TREASURY-PB-<sourceKey>`. Workflow owns the transaction that creates/releases
reservations and executes or reverses Payables effects. Treasury only records a
complete set of execution or reversal results after verifying them through public
Payables and Accounting APIs. Reversal is rejected while a generated payment has an
active statement match.

## Matching

Suggestions use exact amount+currency and value date within ±3 days, plus reference
text contains. A statement line may be partially matched to one or more targets up
to its remaining amount; many lines may match one target when their remainders sum
exactly to the target's open amount. `unmatch` requires a reason and reopens lines
by reversing only the linked amounts with an audit trail.

Sign policy: inflows match `RECEIVABLE_PAYMENT` / `TRANSFER_IN`; outflows match
`PAYABLE_PAYMENT` / `TRANSFER_OUT` / `BANK_CHARGE`.

Reconciliation suggestions include date-bounded open AR/AP payments and, for the
selected bank account, open charges and transfer legs in its currency. Partial
statement matches reduce a Treasury item's suggested amount; items after the
report's `asOf` date are excluded.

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

The signed difference is `functionalFrom - functionalTo`: positive means a loss,
negative means a gain, and zero does not create an FX journal. For example,
functional amounts 50.00 / 50.01 post a one-cent gain (Dr CASH 0.01 / Cr REVENUE
0.01). An exact entity/source-key retry returns the saved transfer without
changing balances or creating another journal; a retry with a changed payload
rejects.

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

## Migrations

- `V13001__treasury.sql` — simulated bank accounts, statements, matching, charges, transfers and batches
- `V13002__treasury_transaction_payload_hashes.sql` — source-key payload hashes for charges, transfers and payment batches
- `V13003__treasury_executable_payment_batches.sql` — entity-scoped executable batch snapshots, lifecycle history and verified result identifiers
