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
| Payables module SHA | `6ee17ee55d4e96449c1c5f2c5f4d529891970ed9` |
| Payables wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Treasury module SHA | `199e5e3e15910d708ec8c047ed0631d81b93dfc3` |
| Treasury wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Risk module SHA | `493cfc5046a55e6b67fc016b4fdd69ce8b7f746d` |
| Risk wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Overall finance | **READY_FOR_REVIEW** |
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE | Chart, journals, postBalanced, AccountRole mappings V05002, reports. Focused tests **10 passed**. |
| receivables (11) | **AVAILABLE** | Gap-fill vs `specs/11-receivables.md`: write-offs, debit notes, dunning simulations, statement UI, invoice print, draft posting preview. Prior slice: sales/manual invoices, credits, payments/allocation/refund, aging, collections. GL via AccountRole. Migration `V11002`. |
| payables (12) | **AVAILABLE** | Supplier invoices, three-way match, tolerances, approval, credits, payments/allocation, schedules, aging. GL via AccountRole. Procurement owns receipts. Disputes / remaining AP polish left as optional follow-up (not blocking READY_FOR_REVIEW). |
| treasury (13) | **AVAILABLE** | Simulated banks, CSV import, match/unmatch, bank charges, FX transfers, forecast, reconcile, payment batches. Never connects to a real bank. |
| risk (22) | **AVAILABLE** | Register, credit exposure (no double-count), concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations, stress snapshots. Live public APIs only. |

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

## Current slice

1. ~~Publish accounting account mappings~~ DONE (`6d36376`).
2. ~~Implement `erp-receivables`~~ DONE.
3. ~~Root/app wiring for receivables~~ DONE (`ecb2fcc`).
4. ~~Implement `erp-payables`~~ DONE.
5. ~~Root/app wiring for payables~~ DONE (`47258fc`).
6. ~~Implement `erp-treasury`~~ DONE.
7. ~~Root/app wiring for treasury~~ DONE (`9071e95`).
8. ~~Implement `erp-risk`~~ DONE (`493cfc5`).
9. ~~Root/app wiring for risk~~ DONE (`7109676`).
10. ~~Receivables gap-fill (write-off, debit, dunning, statement UI, print, preview)~~ DONE (this commit).
11. Finance-owned modules **READY_FOR_REVIEW**. Remaining outside finance: Integration orchestration / e2e acceptance; Workflow owns receipt accrual+stock coupling.

## Commands run

- Accounting focused: **10 passed** (`AccountingServiceTest` 9 + `AccountingWebTest` 1).
- Receivables focused (after gap-fill): **13 passed**.
- Payables focused: **9 passed**.
- Treasury focused: **6 passed**.
- Risk focused: **8 passed**.
- Packaged named-module launch on `127.0.0.1:8083` with worktree DB `data/finance-8083/`: all finance modules named; Flyway through `V22001` (receivables gap-fill adds `V11002` on next migrate).
- HTTP smoke (curl, no interactive browser tooling available): home links; `/accounting` (mappings), `/receivables`, `/payables`, `/treasury`, `/risk`, aging/forecast/reports all **200**; admin POST `/receivables/settings/terms` → 302 and terms **45** persisted; admin POST `/treasury/accounts` created **MAIN**; risk band rendered **LOW**. Server stopped after smoke.

## Next action

None for finance-owned modules after gap-fill commit. Core reviews wiring commits. Integration owns e2e; Workflow owns cross-module receipt accrual+stock coupling. Browser DevTools MCP was unavailable; UI verified via curl + module WebTests.
