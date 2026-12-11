# Finance agent status

AI-generated educational example. Not production software.

## Checkpoint

| Field | Value |
| --- | --- |
| Branch | `feature/finance` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Base SHA | `6d3637693501071b6a5d90844419b0bf2c6fea34` (account mappings) |
| Receivables module SHA | `9be2babde05d37797f69366587c16b4146f9ddef` |
| Receivables wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| Payables module SHA | `e21e53087a85d86e87acd01029681fd9d3c9b632` (includes dispute/proposal/expense gap-fill) |
| Payables wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Treasury module SHA | `199e5e3e15910d708ec8c047ed0631d81b93dfc3` |
| Treasury wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Risk module SHA | `493cfc5046a55e6b67fc016b4fdd69ce8b7f746d` |
| Risk wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Operator UI polish SHA | `cd206c3e82451fc069103018e3221b36a0a2c0ce` |
| QA-0001 fix SHA | pending commit (signed CASH book balance in reconcile/forecast) |
| Overall finance | **READY_FOR_REVIEW** |
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE | Chart, journals, postBalanced, AccountRole mappings V05002, reports. Focused tests **10 passed**. |
| receivables (11) | **AVAILABLE** | Gap-fill vs `specs/11-receivables.md`: write-offs, debit notes, dunning simulations, statement UI, invoice print, draft posting preview. Prior slice: sales/manual invoices, credits, payments/allocation/refund, aging, collections. GL via AccountRole. Migration `V11002`. |
| payables (12) | **AVAILABLE** | Supplier invoices, three-way match, tolerances, approval, credits, payments/allocation, schedules, aging, **disputes**, **payment proposals**, **non-PO expenses**, **supplier statements**. GL via AccountRole. Procurement owns receipts. Migration `V12002`. |
| treasury (13) | **AVAILABLE** | Simulated banks, CSV import, match/unmatch, bank charges, FX transfers, forecast, reconcile, payment batches. Operator screens for charges + batches. **QA-0001 fixed**: reconcile/forecast use signed CASH book balance (debit−credit). Never connects to a real bank. |
| risk (22) | **AVAILABLE** | Register, credit exposure (no double-count), concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations, stress snapshots. Operator screens for FX + obsolete inventory. Live public APIs only. |

## Receivables gap-fill evidence

- Command: `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **13 tests, 0 failures** (`ReceivablesServiceTest` 11 + `ReceivablesWebTest` 2)
- Migration: `V11002__receivables_writeoff_dunning_debit.sql`
- Write-off: Dr EXPENSE / Cr AR, `CUSTOMER-WRITEOFF`, idempotent `sourceKey`
- Debit note: Dr AR / Cr REVENUE / Cr OUTPUT_VAT, `CUSTOMER-DEBIT`, increases open balance
- Dunning: L1≥1 / L2≥30 / L3≥60 days overdue; persist run snapshot; non-posting
- Screens: `/receivables/statements`, `/receivables/dunning`, `/receivables/invoices/{id}/print`, posting preview on draft detail
- Nav links from receivables index only (no erp-app wiring in this commit)

## Risk evidence

- Command: `./mvnw -pl erp-risk -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **8 tests, 0 failures** (`RiskServiceTest` 7 + `RiskWebTest` 1)
- Exposure policy: `openAR + uninvoicedOrderNet` (ordered−cancelled−invoiced)×unitPrice; worked partial bill 4/10 → AR 48 + uninvoiced 60 = 108
- Migration: `V22001__risk.sql`
- Public API: `org.kitchensink.erp.risk.api.RiskService`
- Score bands: LOW &lt; 30, MEDIUM &lt; 60, HIGH &lt; 80, CRITICAL ≥ 80 (illustrative)
- Operator screens: `/risk/fx`, `/risk/obsolete` (VIEWER read)

## Treasury / risk operator UI polish evidence

- Command: `./mvnw -pl erp-treasury,erp-risk -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: treasury **6 passed** (`TreasuryServiceTest` 5 + `TreasuryWebTest` 1); risk **8 passed** (`RiskServiceTest` 7 + `RiskWebTest` 1)
- Treasury: `searchBankCharges` / `searchPaymentBatches`; screens `/treasury/charges`, `/treasury/batches` (+ detail); nav Charges · Batches · Transfers · Forecast · Reconcile
- Risk: screens `/risk/fx?asOf=&shockPercent=`, `/risk/obsolete?asOf=&daysSinceReceipt=`; nav FX sensitivity · Obsolete inventory
- ADMIN-only writes for charge/batch create; CSRF on posts; empty states OK

## Current slice

1. ~~Publish accounting account mappings~~ DONE (pending`).
2. ~~Implement `erp-receivables`~~ DONE.
3. ~~Root/app wiring for receivables~~ DONE (`ecb2fcc`).
4. ~~Implement `erp-payables`~~ DONE.
5. ~~Root/app wiring for payables~~ DONE (`47258fc`).
6. ~~Implement `erp-treasury`~~ DONE.
7. ~~Root/app wiring for treasury~~ DONE (`9071e95`).
8. ~~Implement `erp-risk`~~ DONE (`493cfc5`).
9. ~~Root/app wiring for risk~~ DONE (`7109676`).
10. ~~Receivables gap-fill (write-off, debit, dunning, statement UI, print, preview)~~ DONE (`9be2bab`).
11. ~~Payables gap-fill (disputes, proposals, expenses, supplier statements)~~ DONE (`e21e530`).
12. Merged `origin/master` into `feature/finance` (`e3b6258`).
13. ~~Operator UI polish (treasury charges/batches + risk FX/obsolete)~~ DONE (`cd206c3`).
14. Finance-owned modules **READY_FOR_REVIEW**. Remaining outside finance: Integration orchestration / e2e acceptance; Workflow owns receipt accrual+stock coupling.

## Payables gap-fill evidence

- Command: `./mvnw -pl erp-payables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **13 tests, 0 failures** (`PayablesServiceTest` 12 + `PayablesWebTest` 1)
- Migration: `V12002__payables_dispute_proposal_expense.sql`
- Dispute blocks payment allocation until resolved; expense invoices post Dr EXPENSE / Dr INPUT_VAT / Cr AP (no receipt accrual); payment proposal execute = payment + allocations

## Commands run

- Accounting focused: **10 passed**.
- Receivables focused (after gap-fill): **13 passed**.
- Payables focused (after gap-fill): **13 passed** (combined re-verify with receivables also green).
- Treasury focused (after operator UI polish + QA-0001): **7 passed** (`TreasuryQaCashBookBalanceTest` + `TreasuryServiceTest` + `TreasuryWebTest`).
- Risk focused (after operator UI polish): **8 passed**.
- Packaged named-module launch earlier on `127.0.0.1:8083`; Flyway now includes `V11002` and `V12002` on next migrate.
- HTTP smoke (curl): home + finance screens **200**; admin terms/bank create verified; server stopped.

## QA-0001 fix evidence

- Defect: `reconcileReport` / forecast opening omitted credit CASH balances (reported 0 instead of signed debit−credit).
- Fix: `JdbcTreasuryService.cashBookBalance` returns `debitBalance − creditBalance`.
- Command: `./mvnw -pl erp-treasury -am test -Dtest=TreasuryQaCashBookBalanceTest,TreasuryServiceTest,TreasuryWebTest -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **7 passed**.
- Request: QA re-verify and close `QA-0001` in `docs/qa-findings.md` (QA-owned file).

## Next action

None remaining in finance-owned queue after UI polish + QA-0001 fix. Core reviews wiring. QA re-verifies QA-0001. Integration owns e2e / global financial-postings. Workflow owns receipt accrual+stock coupling.
