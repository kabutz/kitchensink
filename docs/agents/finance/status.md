# Finance agent status

AI-generated educational example. Not production software.

## Checkpoint

| Field | Value |
| --- | --- |
| Branch | `feature/finance` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Base SHA | `6d3637693501071b6a5d90844419b0bf2c6fea34` (account mappings) |
| Receivables module SHA | `19b52286675f05e287a3005f150cd5065e50bf7a` |
| Receivables wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| Payables module SHA | `6ee17ee55d4e96449c1c5f2c5f4d529891970ed9` |
| Payables wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Treasury module SHA | `199e5e3e15910d708ec8c047ed0631d81b93dfc3` |
| Treasury wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE | Chart, journals, postBalanced, AccountRole mappings V05002, reports. Focused tests **9 passed**. |
| receivables (11) | **AVAILABLE** | Full vertical slice: sales/manual invoices, credits, payments/allocation/refund, aging, collections. GL via AccountRole. Sales billing on post. |
| payables (12) | **AVAILABLE** | Supplier invoices, three-way match, tolerances, approval, credits, payments/allocation, schedules, aging. GL via AccountRole. Procurement owns receipts. |
| treasury (13) | **AVAILABLE** | Simulated banks, CSV import, match/unmatch, bank charges, FX transfers, forecast, reconcile, payment batches. Never connects to a real bank. |
| risk (22) | NEXT | Needs AR/AP/treasury (all available after wiring). |

## Treasury evidence

- Command: `./mvnw -pl erp-treasury -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **6 tests, 0 failures** (`TreasuryServiceTest` 5 + `TreasuryWebTest` 1)
- Worked FX example: EUR 100 → USD 110 with functional 100/95 → FX loss **5.00** (Dr EXPENSE / Cr CASH); book balances −100 / +110
- Migration: `V13001__treasury.sql`
- Public API: `org.kitchensink.erp.treasury.api.TreasuryService`

## Current slice

1. ~~Publish accounting account mappings~~ DONE (`6d36376`).
2. ~~Implement `erp-receivables`~~ DONE.
3. ~~Root/app wiring for receivables~~ DONE (`ecb2fcc`).
4. ~~Implement `erp-payables`~~ DONE.
5. ~~Root/app wiring for payables~~ DONE (`47258fc`).
6. ~~Implement `erp-treasury`~~ DONE (module + focused tests).
7. ~~Root/app wiring for treasury~~ DONE (`9071e95`).
8. Next: `erp-risk`.

## Commands run

- Focused treasury reactor tests: **6 passed** (see above).

## Next action

Begin `erp-risk` (AR/AP/treasury prerequisites available).
