# Finance agent handoff

AI-generated educational example. Not production software.

## Contract proposals

### Accounting account mappings — AVAILABLE

| Item | Detail |
| --- | --- |
| API | `AccountRole`, `AccountMapping`, `mapAccount` / `requireMappedAccount` / `accountMappings` |
| SHA | `6d3637693501071b6a5d90844419b0bf2c6fea34` |
| Migration | `V05002__accounting_account_mappings.sql` |

### Receivables public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-receivables` / `org.kitchensink.erp.receivables` |
| Depends (module-info) | foundation, platform, crm, catalog, pricing, accounting, sales, fulfillment |
| Migration | `V11001__receivables_ar.sql` (range V11001–V11999) |
| SHA | `19b52286675f05e287a3005f150cd5065e50bf7a` |
| Wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` (root/app; Core review) |
| Tests | `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B` → **9 passed** |
| Posting | On invoice/credit/payment post, `AccountingService.postBalanced` with role-mapped accounts. Documented single-module posting until Workflow owns orchestration. |
| Sales | Bills `billingCandidates` quantities; on post `recordInvoicedQuantity` with `INV-{invoiceId}-{lineNumber}`. |
| Fulfillment | Optional shipment reference check; does not invent shipped qty. |
| States | Invoice DRAFT → POSTED / CANCELLED; payments UNALLOCATED → PARTIALLY_ALLOCATED / ALLOCATED / REFUNDED; immutable after post. |

### Payables contract — PROPOSED (not started coding)

| Item | Detail |
| --- | --- |
| Module | `erp-payables` / `org.kitchensink.erp.payables` |
| Depends | foundation, platform, crm, pricing, accounting, procurement |
| Migration | V12001–V12999 |
| Three-way match | PO line + receipt quantity + supplier invoice quantity/price; tolerances from entity settings |
| Posting | On approve/post: clear RECEIPT_ACCRUAL, Dr INPUT_VAT, Cr AP; variance to EXPENSE for educational simplicity |
| Ownership | Procurement owns receipt quantities; Payables owns AP subledger and GL via Accounting |

### Root / app wiring — REQUESTED from Core

Register `erp-receivables` in parent POM modules, `erp-app` dependency, `module-info`, `KitchenSinkApplication` import/verify, Flyway location, home navigation. Prepared as a **separate commit** with only those wiring edits.

### Global docs

- Do **not** edit `docs/implementation-status.md` / `docs/financial-postings.md` from this agent (Core/Integration owners). Module README + `docs/agents/finance/` carry local evidence.

## Proposed posting source keys (for Integration)

| Event | sourceType | sourceReference pattern | Lines (roles) |
| --- | --- | --- | --- |
| Customer invoice | `CUSTOMER-INVOICE` | invoice business reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Customer payment | `CUSTOMER-PAYMENT` | payment business reference | Dr CASH / Cr AR |
| Credit note | `CUSTOMER-CREDIT` | credit note reference | Dr REVENUE / Dr OUTPUT_VAT / Cr AR |
| Customer refund | `CUSTOMER-REFUND` | payment business reference | Dr AR / Cr CASH |
| Supplier invoice | `SUPPLIER-INVOICE` | AP invoice reference | Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / Cr AP (+ variance) |
| Supplier payment | `SUPPLIER-PAYMENT` | AP payment reference | Dr AP / Cr CASH |

## Review / merge order

1. Accounting V05002 mappings (finance-owned) — **committed** `6d36376`.
2. `erp-receivables` module (finance-owned) — **AVAILABLE** `19b5228`.
3. Root/app wiring commit (Core) — `ecb2fcc` (ready for review).
4. `erp-payables` → treasury → risk.
