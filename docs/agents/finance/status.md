# Finance agent status

AI-generated educational example. Not production software.

## Checkpoint

| Field | Value |
| --- | --- |
| Branch | `feature/finance` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Base SHA | `6d3637693501071b6a5d90844419b0bf2c6fea34` (account mappings) |
| Module SHA | `19b52286675f05e287a3005f150cd5065e50bf7a` (erp-receivables) |
| Wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` (root/app; Core review) |
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE | Chart, journals, postBalanced, AccountRole mappings V05002, reports. Focused tests **9 passed**. |
| receivables (11) | **AVAILABLE** | Full vertical slice: sales/manual invoices, credits, payments/allocation/refund, aging, collections, statements. GL via AccountRole. Sales billing on post. |
| payables (12) | NOT STARTED | Procurement + Accounting available. |
| treasury (13) | BLOCKED | Needs receivables + payables. |
| risk (22) | BLOCKED | Needs AR/AP/treasury (+ listed read APIs). |

## Receivables evidence

- Command: `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Result: **9 tests, 0 failures** (`ReceivablesServiceTest` 8 + `ReceivablesWebTest` 1)
- Worked example: 3 × 70.00 @ 20% exclusive VAT → net 210.00 / tax 42.00 / gross **252.00**; payments 100+152 clear AR; trial balance 1100 zero.
- Migration: `V11001__receivables_ar.sql`
- Public API: `org.kitchensink.erp.receivables.api.ReceivablesService`

## Current slice

1. ~~Publish accounting account mappings~~ DONE (`6d36376`).
2. ~~Implement `erp-receivables`~~ DONE (module + focused tests).
3. Root/app wiring commit for Core review (separate).
4. Next: `erp-payables`.

## Commands run

- Focused receivables reactor tests: **9 passed** (see above).

## Next action

Land root/app wiring commit for Core; begin `erp-payables`.
