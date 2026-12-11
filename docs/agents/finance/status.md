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
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE | Chart, journals, postBalanced, AccountRole mappings V05002, reports. Focused tests **9 passed**. |
| receivables (11) | **AVAILABLE** | Full vertical slice: sales/manual invoices, credits, payments/allocation/refund, aging, collections. GL via AccountRole. Sales billing on post. |
| payables (12) | **AVAILABLE** | Supplier invoices, three-way match, tolerances, approval, credits, payments/allocation, schedules, aging. GL via AccountRole. Procurement owns receipts. |
| treasury (13) | NEXT | Needs receivables + payables (both available). |
| risk (22) | BLOCKED | Needs AR/AP/treasury (+ listed read APIs). |

## Payables evidence

- Command: `./mvnw -pl erp-payables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **9 tests, 0 failures** (`PayablesServiceTest` 8 + `PayablesWebTest` 1)
- Worked example: PO/receipt 10 @ 40 + 20% exclusive VAT → net 400.00 / tax 80.00 / gross **480.00**; prior accrual Dr INVENTORY / Cr RECEIPT_ACCRUAL 400; match/post/pay 480 clears AP and accrual; trial balance 2000 and 2100 zero.
- Migration: `V12001__payables_ap.sql`
- Public API: `org.kitchensink.erp.payables.api.PayablesService`

## Current slice

1. ~~Publish accounting account mappings~~ DONE (`6d36376`).
2. ~~Implement `erp-receivables`~~ DONE (module + focused tests).
3. ~~Root/app wiring for receivables~~ DONE (`ecb2fcc`).
4. ~~Implement `erp-payables`~~ DONE (module + focused tests).
5. Root/app wiring commit for payables (Core review).
6. Next: `erp-treasury`.

## Commands run

- Focused payables reactor tests: **9 passed** (see above).

## Next action

Land root/app wiring commit for Core; begin `erp-treasury`.
