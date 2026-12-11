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
| Migration | `V11001__receivables_ar.sql` + `V11002__receivables_writeoff_dunning_debit.sql` (range V11001–V11999) |
| SHA | `9be2babde05d37797f69366587c16b4146f9ddef` |
| Wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` (root/app; Core review) |
| Tests | `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B` → **13 passed** |
| Posting | On invoice/credit/debit/write-off/payment post, `AccountingService.postBalanced` with role-mapped accounts. Documented single-module posting until Workflow owns orchestration. |
| Sales | Bills `billingCandidates` quantities; on post `recordInvoicedQuantity` with `INV-{invoiceId}-{lineNumber}`. |
| Fulfillment | Optional shipment reference check; does not invent shipped qty. |
| Gap-fill | Write-offs (`CUSTOMER-WRITEOFF`), debit notes (`CUSTOMER-DEBIT`), dunning L1/L2/L3 simulation + persisted run, statement UI, invoice print, draft posting preview. |
| States | Invoice DRAFT → POSTED / CANCELLED; debit/credit DRAFT → POSTED / CANCELLED; payments UNALLOCATED → PARTIALLY_ALLOCATED / ALLOCATED / REFUNDED; immutable after post; write-off leaves invoice POSTED. |

### Payables public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-payables` / `org.kitchensink.erp.payables` |
| Depends (module-info) | foundation, platform, crm, pricing, accounting, procurement |
| Migration | `V12001` + `V12002__payables_dispute_proposal_expense.sql` (range V12001–V12999) |
| SHA | `e21e53087a85d86e87acd01029681fd9d3c9b632` |
| Wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Tests | `./mvnw -pl erp-payables -am test -Dsurefire.failIfNoSpecifiedTests=false -B` → **13 passed** |
| Three-way match | PO line + unmatched received qty + invoice qty/price; tolerances from entity settings; auto-APPROVED when gross ≤ approvalLimit |
| Posting | PO invoice: Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / variance EXPENSE / Cr AP. Expense invoice: Dr EXPENSE / Dr INPUT_VAT / Cr AP. Paired receipt accrual creation remains Workflow's job. |
| Gap-fill | Disputes (block allocation), payment proposals (execute → payment+allocate), non-PO expenses, supplier statements |
| Ownership | Procurement owns receipt quantities; Payables owns AP subledger and GL via Accounting |
| States | DRAFT → MATCHED / EXCEPTION → PENDING_APPROVAL → APPROVED → POSTED / CANCELLED; disputed flag independent |

### Treasury public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-treasury` / `org.kitchensink.erp.treasury` |
| Depends (module-info) | foundation, platform, accounting, receivables, payables |
| Migration | `V13001__treasury.sql` (range V13001–V13999) |
| SHA | `199e5e3e15910d708ec8c047ed0631d81b93dfc3` |
| Wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Operator UI polish | charges/batches screens + `searchBankCharges` / `searchPaymentBatches` (`cd206c3`) |
| Tests | `./mvnw -pl erp-treasury -am test -Dsurefire.failIfNoSpecifiedTests=false -B` → **6 passed** |
| Bank policy | Simulated accounts and CSV paste/upload only; **never** connects to a real bank |
| Matching | Exact amount+currency, ±3 day value date, reference contains; one-to-many and many-to-one; unmatch with audit |
| FX policy | Same-currency: book only, no GL. Unequal functional amounts: loss Dr EXPENSE/Cr CASH or gain Dr CASH/Cr REVENUE |
| Forecast | Illustrative opening + open AR/AP due from public APIs |
| Payment batch | Settlement references to existing AP payment IDs; no GL re-post |
| Screens | `/treasury`, `/treasury/charges`, `/treasury/batches`, transfers, forecast, reconcile |

### Risk public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-risk` / `org.kitchensink.erp.risk` |
| Depends (module-info) | foundation, platform, crm, accounting, inventory, procurement, sales, receivables, payables, treasury, pricing |
| Migration | `V22001__risk.sql` (range V22001–V22999) |
| SHA | `493cfc5046a55e6b67fc016b4fdd69ce8b7f746d` |
| Wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Operator UI polish | `/risk/fx` + `/risk/obsolete` screens (`cd206c3`) |
| Tests | `./mvnw -pl erp-risk -am test -Dsurefire.failIfNoSpecifiedTests=false -B` → **8 passed** |
| Exposure | `openAR + uninvoicedOrderNet`; never double-count order+invoice; FX via Pricing; missing rates → `missingFx` |
| Scoring | Weighted components 0–100; bands LOW/MEDIUM/HIGH/CRITICAL; illustrative only |
| Stress | Persisted scenario snapshots with haircuts |
| Screens | `/risk`, `/risk/fx`, `/risk/obsolete`, exposure, concentration, overdue, incidents, scenarios |

### Root / app wiring — AVAILABLE for Core review

Registered finance modules in parent POM / `erp-app` (dependency, `module-info`, `KitchenSinkApplication` import/verify, Flyway, home nav):

| Module | Wiring SHA |
| --- | --- |
| receivables | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| payables | `47258fc873c9a6956d734e50462c44324dc95706` |
| treasury | `9071e95f7596574848e8262be9a93ead96698a23` |
| risk | `7109676964b1296d041fefececa06f43a5346aa6` |

Finance-owned modules are **READY_FOR_REVIEW**. Workflow still owns cross-module receipt accrual+stock coupling. Integration owns e2e orchestration acceptance.

### Global docs

- Do **not** edit `docs/implementation-status.md` / `docs/financial-postings.md` from this agent (Core/Integration owners). Module README + `docs/agents/finance/` carry local evidence.

## Proposed posting source keys (for Integration)

| Event | sourceType | sourceReference pattern | Lines (roles) |
| --- | --- | --- | --- |
| Customer invoice | `CUSTOMER-INVOICE` | invoice business reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Customer payment | `CUSTOMER-PAYMENT` | payment business reference | Dr CASH / Cr AR |
| Credit note | `CUSTOMER-CREDIT` | credit note reference | Dr REVENUE / Dr OUTPUT_VAT / Cr AR |
| Debit note | `CUSTOMER-DEBIT` | debit note reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Write-off | `CUSTOMER-WRITEOFF` | write-off business reference | Dr EXPENSE / Cr AR |
| Customer refund | `CUSTOMER-REFUND` | payment business reference | Dr AR / Cr CASH |
| Supplier invoice | `SUPPLIER-INVOICE` | AP invoice reference | Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / Cr AP (+ variance EXPENSE) |
| Supplier expense invoice | `SUPPLIER-INVOICE` | expense invoice reference | Dr EXPENSE / Dr INPUT_VAT / Cr AP (no receipt accrual) |
| Supplier credit | `SUPPLIER-CREDIT` | AP credit reference | Dr AP / Cr RECEIPT_ACCRUAL / Cr INPUT_VAT (+ variance) |
| Supplier payment | `SUPPLIER-PAYMENT` | AP payment reference | Dr AP / Cr CASH |
| Bank charge | `BANK-CHARGE` | charge reference | Dr EXPENSE / Cr CASH |
| FX transfer difference | `FX-TRANSFER` | transfer reference | loss Dr EXPENSE/Cr CASH; gain Dr CASH/Cr REVENUE |

## Review / merge order

1. Accounting V05002 mappings (finance-owned) — **committed** `6d36376`.
2. `erp-receivables` module (finance-owned) — **AVAILABLE** `19b5228`.
3. Root/app wiring for receivables (Core) — `ecb2fcc`.
4. `erp-payables` module (finance-owned) — **AVAILABLE** `6ee17ee`.
5. Root/app wiring for payables (Core) — `47258fc`.
6. `erp-treasury` module (finance-owned) — **AVAILABLE** `199e5e3`.
7. Root/app wiring for treasury (Core) — `9071e95`.
8. `erp-risk` module (finance-owned) — **AVAILABLE** `493cfc5`.
9. Root/app wiring for risk (Core) — `7109676`.
10. Operator UI polish (treasury charges/batches; risk FX/obsolete) — `cd206c3`.
11. **QA-0001** treasury signed CASH book balance — fixed on this branch; QA please re-verify and close finding.
12. Finance queue **READY_FOR_REVIEW** except Integration orchestration / e2e acceptance ownership. Workflow owns receipt accrual+stock coupling.
