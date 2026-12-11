# Finance agent status

AI-generated educational example. Not production software.

## Checkpoint

| Field | Value |
| --- | --- |
| Branch | `feature/finance` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Verified source SHA | `3da0aa868738ce79c277a22fc58042896c70fd42` (accounting coverage checkpoint) |
| Receivables module SHA | `9be2babde05d37797f69366587c16b4146f9ddef` |
| Receivables wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| Payables module SHA | `e21e53087a85d86e87acd01029681fd9d3c9b632` (includes dispute/proposal/expense gap-fill) |
| Payables wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Treasury module SHA | `199e5e3e15910d708ec8c047ed0631d81b93dfc3` |
| Treasury wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Risk module SHA | `493cfc5046a55e6b67fc016b4fdd69ce8b7f746d` |
| Risk wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Operator UI polish SHA | `cd206c3e82451fc069103018e3221b36a0a2c0ce` |
| QA-0001 fix SHA | e7e49503fb8ec7b38ae6a941d893989da7f09125 |
| Branch sync | `feature/finance` is 4 commits behind `origin/master`; no fetch/merge performed pending owner authorization |
| Overall finance | **PARTIAL / NOT READY_FOR_REVIEW** — accounting coverage gates pass; receivables, payables, treasury and risk coverage plus the cross-module financial acceptance scenario remain open |
| HTTP port | `8083` assigned; no standalone server launched during this continuation (distribution tests use ephemeral ports) |
| DB path | Default is `jdbc:h2:file:./data/kitchensink` relative to launch working directory; acceptance tests used temporary databases; standalone path resolution was not rechecked |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | **PARTIAL** | Chart, journals, mappings, reports, periods, reversals, recurring accruals and consolidation are implemented. 15 module tests pass; module coverage `85.1%` line / `86.3%` branch; internal package `96.8%` / `90.4%`. Coverage floors pass; overall finance acceptance remains blocked on other modules and cross-module verification. |
| receivables (11) | **PARTIAL** | Invoice/credit/debit/write-off, payment/allocation/refund, aging, collections, statements, dunning, pro forma, posting preview and print are implemented. 14 tests pass; module coverage `72.7%` / `52.5%`; internal `81.1%` / `55.4%`. Migrations through `V11003`. |
| payables (12) | **PARTIAL** | Supplier invoices, three-way match, tolerances, approval, credits, payments/allocation, schedules, aging, disputes, proposals, expenses and statements are implemented. 13 tests pass; module coverage `61.4%` / `42.2%`; internal `65.4%` / `44.5%`. |
| treasury (13) | **PARTIAL** | Simulated banks, CSV preview/import, match/unmatch, charges, FX transfers, forecast, reconcile and payment batches are implemented. 8 tests pass; module coverage `63.2%` / `41.5%`; internal `69.4%` / `43.4%`. **QA-0001 fixed**; QA re-verification remains requested. |
| risk (22) | **PARTIAL** | Register, credit exposure, concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations and stress snapshots use public APIs. 8 tests pass; module coverage `67.1%` / `52.3%`; internal `74.9%` / `53.0%`. |

## Receivables gap-fill evidence

- Command: `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result at the earlier gap-fill checkpoint: **13 tests, 0 failures**; current module total is **14** after pro forma coverage.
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
- Result at the earlier UI checkpoint: treasury **6 passed**; current module total is **8** after QA-0001 and CSV-preview coverage. Risk **8 passed** (`RiskServiceTest` 7 + `RiskWebTest` 1).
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
14. Finance-owned feature slices are implemented, but remain **PARTIAL / NOT READY_FOR_REVIEW** until coverage targets are met and the Integration-owned financial acceptance scenario is delivered.

## Payables gap-fill evidence

- Command: `./mvnw -pl erp-payables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **13 tests, 0 failures** (`PayablesServiceTest` 12 + `PayablesWebTest` 1)
- Migration: `V12002__payables_dispute_proposal_expense.sql`
- Dispute blocks payment allocation until resolved; expense invoices post Dr EXPENSE / Dr INPUT_VAT / Cr AP (no receipt accrual); payment proposal execute = payment + allocations

## Latest verification and coverage

- Runtime: Amazon Corretto `25.0.4.1`; Maven `3.9.11`; Spring Boot `4.0.9`.
- Accounting checkpoint: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-accounting -am verify -B` → **BUILD SUCCESS**, 19 reactor tests, 0 failures, 0 errors, 0 skipped; 15 tests in `erp-accounting`.
- Accounting JaCoCo `0.8.14`: module `85.1%` line / `86.3%` branch; `internal` package `96.8%` / `90.4%`.
- Focused finance reactor: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-accounting,erp-receivables,erp-payables,erp-treasury,erp-risk -am verify -B` → **BUILD SUCCESS**, **148 tests across 33 class reports**, 0 failures, 0 errors, 0 skipped. Assigned module counts: accounting 12, receivables 14, payables 13, treasury 8, risk 8.
- Packaged distribution: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-acceptance-tests -am verify -B` → **BUILD SUCCESS**, **220 tests across 42 class reports**, 0 failures, 0 errors, 0 skipped; all **12** `DistributionIT` tests passed on the named-module distribution.
- JaCoCo `0.8.14` module coverage (line / branch):

  | Module | Module total | `internal` package |
  | --- | --- | --- |
  | accounting | `85.1% / 86.3%` | `96.8% / 90.4%` |
  | receivables | `72.7% / 52.5%` | `81.1% / 55.4%` |
  | payables | `61.4% / 42.2%` | `65.4% / 44.5%` |
  | treasury | `63.2% / 41.5%` | `69.4% / 43.4%` |
  | risk | `67.1% / 52.3%` | `74.9% / 53.0%` |

- Required floors are `90%` line / `85%` branch for business logic and `80%` / `70%` overall. Accounting now meets both applicable floors; receivables, payables, treasury and risk remain below one or both floors.
- `AccountingServiceTest.referenceScenarioReconcilesSubledgerControlAccounts` checks the EUR 10 × 40 receipt, 3 × 70 shipment/invoice at 20% VAT, payments `100 + 152`, balanced trial balance, `AR=0`, `AP=0`, inventory `280`, COGS `120`, and P&L `90`. This is a manual ledger replay, **not** an end-to-end exercise of the Inventory, Procurement, Receivables and Payables public APIs.
- `DistributionIT` passes but contains no receivables/payables reference-flow routes. Integration still owns the real cross-module acceptance flow and Workflow owns coordinated receipt accrual/stock/return effects.
- `./mvnw clean verify` on a clean Integration checkout was not run; this work stayed in the assigned finance worktree. The Integration worktree is at `ccc574e`, and this finance branch is 4 commits behind `origin/master`; no merge was authorized or attempted.
- No standalone app was launched in this continuation; HTTP `8083` was not exercised. Acceptance tests used their own temporary databases and ephemeral ports.

## QA-0001 fix evidence

- Defect: `reconcileReport` / forecast opening omitted credit CASH balances (reported 0 instead of signed debit−credit).
- Fix: `JdbcTreasuryService.cashBookBalance` returns `debitBalance − creditBalance`.
- Command: `./mvnw -pl erp-treasury -am test -Dtest=TreasuryQaCashBookBalanceTest,TreasuryServiceTest,TreasuryWebTest -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **7 passed**.
- Request: QA re-verify and close `QA-0001` in `docs/qa-findings.md` (QA-owned file).

## Next action

1. Continue coverage work in assignment order with receivables, then payables, treasury and risk; do not mark modules ready until applicable JaCoCo floors pass.
2. Request Integration/Workflow to add and verify the real-API numerical receipt-to-cash/return flow, including AR/AP control reconciliation and retry/credit cases.
3. Request the owner of `docs/financial-postings.md` to reconcile its statement that no posting path invokes the platform period guard with `JdbcAccountingService.postDraft` calling that guard.
4. Core reviews registered wiring and authorizes any sync from `origin/master`; QA re-verifies and closes `QA-0001`.
