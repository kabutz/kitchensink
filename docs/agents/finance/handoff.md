# Finance agent handoff

AI-generated educational example. Not production software.

## Contract proposals

### Accounting account mappings — PROPOSED → implementing

| Item | Detail |
| --- | --- |
| API | `org.kitchensink.erp.accounting.api.AccountRole`, `AccountMapping`, methods on `AccountingService`: `mapAccount`, `clearAccountMapping`, `accountMappings`, `mappedAccount` / `requireMappedAccount` |
| Semantics | Per-entity role → active ledger account. Roles cover cash, AR, AP, inventory, receipt accrual, input/output VAT, revenue, COGS, expense. Consumers resolve accounts by role; no hardcoded account IDs. |
| Migration | `V05002__accounting_account_mappings.sql` in accounting Flyway path; seed entity 1 mappings to existing chart codes. |
| Tests | Map/resolve/reject inactive/wrong-type/missing; entity isolation; ADMIN write / VIEWER read. |

### Receivables public contract — PROPOSED

| Item | Detail |
| --- | --- |
| Module | `erp-receivables` / `org.kitchensink.erp.receivables` |
| Depends | foundation, platform, crm, pricing, accounting, sales, fulfillment |
| Migration range | V11001–V11999 |
| Posting | On invoice/credit/payment **post**, calls `AccountingService.postBalanced` with stable `sourceType`/`sourceReference` and accounts from `AccountRole`. Documented single-module posting path until Workflow owns cross-module orchestration; Integration must not double-post these sources. |
| Sales | Bills only `SalesService.billingCandidates` quantities; on post calls `recordInvoicedQuantity` with invoice source key. |
| Fulfillment | Optional shipment reference check for sales-sourced lines; does not invent shipped qty. |
| States | Invoice: DRAFT → POSTED → (credit/write-off paths); payments: OPEN → ALLOCATED/PARTIALLY_ALLOCATED; immutable after post. |

### Root / app wiring — REQUESTED from Core

Register `erp-receivables` (and later payables/treasury/risk) in parent POM modules, `erp-app` dependencies, `module-info`, `KitchenSinkApplication` import/verify, Flyway location, home navigation. Finance will prepare a **separate commit** with only those wiring edits for Core review.

### Global docs

- Do **not** edit `docs/implementation-status.md` / `docs/financial-postings.md` from this agent (Core/Integration owners). Module README + `docs/agents/finance/` carry local evidence; propose posting map updates here for Integration.

## Proposed posting source keys (for Integration)

| Event | sourceType | sourceReference pattern | Lines (roles) |
| --- | --- | --- | --- |
| Customer invoice | `CUSTOMER-INVOICE` | invoice business reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Customer payment | `CUSTOMER-PAYMENT` | payment business reference | Dr CASH / Cr AR |
| Credit note | `CUSTOMER-CREDIT` | credit note reference | Dr REVENUE / Dr OUTPUT_VAT / Cr AR (or allowance) |
| Supplier invoice | `SUPPLIER-INVOICE` | AP invoice reference | Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / Cr AP (+ variance) |
| Supplier payment | `SUPPLIER-PAYMENT` | AP payment reference | Dr AP / Cr CASH |

## Review / merge order

1. Accounting V05002 mappings (finance-owned).
2. `erp-receivables` module (finance-owned).
3. Root/app wiring commit (Core).
4. `erp-payables` → treasury → risk.
