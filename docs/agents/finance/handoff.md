<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Finance agent handoff

AI-generated educational example. Not production software.

## Issue #81 post-merge review correction — 2026-12-14

- Assignment/status: PR #322 merged at head `31ed898395ef5f1ff7969d53d875e733a2a709e5` and issue #81 is closed; its GitHub labels still include `status:in-progress` and need owner/Planning reconciliation. Issue #129 is `status:blocked`, with no branch or implementation changes. No Finance issue is currently active.
- Scope: `GET /accounting/reports.csv` exports the existing trial-balance, P&amp;L and balance-sheet queries with their date defaults/filters and selected session entity. CSV is UTF-8/CRLF, preserves row order and exact amounts, quotes and neutralizes text, and uses distinct `TOTAL`, `NET_RESULT` and `BALANCE_CHECK` records. The reports page labels the balance-sheet residual “Balance check”; no public API, posting path or migration changed.
- Regressions: `AccountingCsvTest` and `AccountingWebTest` cover quoted/formula text, exact totals, reversal and source retry, draft exclusion, all report types, invalid report/date inputs, selected entity currency, Viewer membership denial and download headers. Each `AccountingWebTest` method now rolls back its database writes; `DistributionIT.accountingJournalPostsAndPersistsAcrossRestart` checks CSV download/totals across the file-backed restart.
- Review finding: Running `postsAndDisplaysAccountingBatch` before the export test reproduced total 32.46 instead of 22.46. Class-level `@Transactional` fixed the contamination; all three tests passed in that forced order, and the temporary order annotations were removed.
- Verification: Java 25 focused Accounting command passed five tests; `./mvnw -B -pl erp-accounting -am verify` passed 36 tests; the 24-module acceptance build passed all 18 packaged `DistributionIT` tests. All final runs had 0 failures/errors/skips.
- Documentation: `erp-accounting/README.md`, `docs/business-rules.md` (ACCT-015), and `docs/implementation-status.md` record the format, reconciliation semantics, scope and results.
- Publication: [PR #322](https://github.com/kabutz/kitchensink/pull/322) was merged before the test-isolation correction was published, and its remote issue branch is deleted. The correction and its documentation remain uncommitted on the preserved local issue branch; do not push, create a follow-up PR, or switch branches without an owner-authorized assignment. The issue #81 comment records the test evidence and requests a follow-up decision; issue #129 remains blocked pending reconciliation.

## Current issue #127 checkpoint

- Branch: `issue/127-ks-11-001-complete-invoice-and-credit-replay-rollback-boundaries`, based on `origin/master` at `59503df0821c4013e55b0d3502b9f872593cf0b9`, synchronized with `origin/master` at `2ad233f`; verified source is `341974b0b39becd63830b8d1aac2706398e3476f`.
- Scope: invoice and credit source-key retries require both the persisted payload hash and exact document reference to match. The reference comparison is separate from the hash to preserve compatibility with existing rows; no migration or public API signature changed.
- `ReceivablesReplayBoundaryTest` adds create/post failure and exact-retry recovery coverage for invoice and credit paths, including persisted document/history/audit/journal invariants, amount totals, entity separation and Viewer restrictions. `ReceivablesServiceTest` covers changed-reference conflict.
- Focused Java 25 verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-receivables -am verify` passed **25 Receivables tests**, 0 failures/errors/skips.
- Packaged verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am -Dtest=ReceivablesReplayBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed the selected test and **14 `DistributionIT` tests**.
- The initial full `clean verify` stopped before Receivables in untouched `erp-subscriptions`, at `SubscriptionBillingRangeTest.overflowingFullChargeAndProratedChargeFailBeforePreviewInsert` (23 tests, 0 failures, 1 error). After merging verified master commit `2ad233f` (PR #283 fixes that test), `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed: **464 Surefire + 14 Failsafe tests**, 0 failures/errors/skips.
- Current focused JaCoCo: Receivables **84.2% line / 80.3% branch**, `internal` **95.5% / 85.9%**. Both the module and business-logic coverage targets pass.
- Submitted as [PR #284](https://github.com/kabutz/kitchensink/pull/284), head `6c097def743cfe538a184acbf0191baef21d8cf3`; linked in issue #127 and transitioned to `status:review`. GitHub reported no PR checks at publication; the PR is mergeable.
- Reviewer requested a Sales-sourced invoice posting regression covering rollback of billing allocations, invoiced quantities, and Sales history on final audit failure, followed by exactly-once retry. Issue #127 was reactivated after #128 was submitted for review and no Finance issue remained in progress.
- Added the regression to `ReceivablesReplayBoundaryTest`; it verifies invoice/journal/history/audit rollback, unchanged Sales invoiced quantity and billing candidate on failure, and one Sales history/allocation effect after retry. The same Sales allocation key is replayed to verify no duplicate effect.
- Verification after the correction: targeted `ReceivablesReplayBoundaryTest` passed 4/4; Java 25 `./mvnw clean verify -B` passed **479 Surefire + 14 Failsafe tests**, 0 failures/errors/skips. JaCoCo remains 84.2% line / 80.3% branch for Receivables and 95.5% / 85.9% for `internal`.
- Review-correction commit: `b82066f`; status/handoff commits were pushed to PR #284's existing branch. The requested Sales-sourced rollback/retry regression passed; PR #284 merged as `7bb64062e2ccfcadcf5ef9be05841c3111e7a2b3` on 2026-12-13 and issue #127 is closed.

## Previous issue #80 checkpoint

- Branch: `issue/80-ks-05-002-finish-fiscal-close-and-late-period-reversal`, originally based on `origin/master` at `1520560`.
- Implementation commit: `befcdab2f513665a06f4b7a6da3465f980e14d87`; no migration or public API signature change.
- Published as PR #279 (`Closes #80`); issue #80 is `status:review`.
- Reversals dated before their original journal are rejected. New reversal effects must use an open period; later-open-period corrections and identical retries after a subsequent close remain supported.
- Java 25 `clean verify` passed: **455 tests across 22 aggregate reports, 0 failures, 0 errors, 0 skipped**, including all 13 packaged `DistributionIT` tests. Accounting is at `86.7%` line / `85.6%` branch and `internal` at `96.3%` / `88.5%`.
- Issue #79 was integrated via PR #272 and is closed.
- No standalone server was started on port `8083`; verification used acceptance-managed temporary databases and ephemeral ports.

## Prior issue checkpoint (2026-12-13) — #79

- Branch `issue/79-ks-05-001-complete-source-batch-posting-replay-and-rollback-boun`, created from `570aa58594d96fae84fe41213b2bc33c3bcbe3ed`; at verification it was eight commits behind `origin/master` at `1520560`.
- Source-batch regression and documentation work is committed at `1473b54cc9bf952cfa3a1af1c18e4dfa58b46d6e` and merged in [PR #272](https://github.com/kabutz/kitchensink/pull/272). The existing atomic implementation and V05003 migration were not changed.
- `AccountingPostingBatchTest`: 8/8 tests pass. Focused `erp-accounting -am verify`: 29 Accounting and 4 Foundation tests pass. Packaged verification: all 13 `DistributionIT` tests pass.
- Full `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B`: 437 Surefire and 13 Failsafe tests pass, with 0 failures, errors, or skips.
- The batch API remains **PROPOSED** for consumers until reviewed and merged. Accounting and overall Finance remain **PARTIAL**; this issue does not complete the cross-module financial acceptance flow.

## Previous integrated checkpoint (2026-12-12)

- Finance implementation commit `9bfc0dc` (`feat(accounting): add atomic posting batches`) and checkpoint commit `2b93791` are integrated in current source `f238226`; `feature/finance` is clean and equal to `origin/feature/finance` and `origin/master`.
- On `f238226`, `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed across all 23 reactor projects: **397 tests, 0 failures, 0 errors, 0 skipped**, including all 13 packaged `DistributionIT` tests. The named-module acceptance suite applied Accounting migration `V05003`.
- The final focused Accounting reactor passed **24 tests, 0 failures/errors/skips**. Accounting coverage after the batch addition is `86.2%` line / `84.3%` branch overall and `95.6%` / `87.2%` in `internal`.
- Finance status remains **PARTIAL / NOT READY_FOR_REVIEW**: all five assigned modules meet their coverage gates, but Integration/Workflow’s public-API financial flow remains absent. QA-0001 and QA-0002 are independently verified; the Accounting fix is `efcab89`.
- No standalone server was started on port `8083`; verification used acceptance-managed temporary databases and ephemeral ports.
- Integration/Workflow must add and verify the receipt-to-cash/returns acceptance case using public APIs; Finance does not own those tests or orchestration files. Workflow remains unregistered; its shipment posting proposal still requires Core/Logistics review and cross-module atomicity tests.

## Contract proposals

### Accounting account mappings — AVAILABLE

| Item | Detail |
| --- | --- |
| API | `AccountRole`, `AccountMapping`, `mapAccount` / `requireMappedAccount` / `accountMappings` |
| SHA | `6d3637693501071b6a5d90844419b0bf2c6fea34` |
| Migration | `V05002__accounting_account_mappings.sql` |

### Accounting posting and query contract — AVAILABLE

| Item | Detail |
| --- | --- |
| API | `org.kitchensink.erp.accounting.api.AccountingService` |
| Posting signature | `long postBalanced(Actor, long entityId, String reference, String sourceType, String sourceReference, LocalDate date, String description, List<JournalLineRequest> lines)` |
| Semantics | Entity-scoped; journal amount currency is the legal entity's functional currency. `entityId + sourceType + sourceReference` is the stable idempotency key: identical repeats return the original journal ID, conflicting payloads reject. Debits/credits must balance; posting and period close are transactional and entity-serialized. Posting checks accounting and platform periods. Posted entries are immutable; `reverseJournal` creates exact opposite lines and links the reversal. |
| Queries | `journal`, `searchJournals`, `journalHistory`, `trialBalance`, `profitAndLoss`, `balanceSheet`, `periodCloses`, `accountMappings`, `requireMappedAccount` |
| Mapping | Resolve `AccountRole` values (`CASH`, `ACCOUNTS_RECEIVABLE`, `ACCOUNTS_PAYABLE`, `INVENTORY`, `RECEIPT_ACCRUAL`, `INPUT_VAT`, `OUTPUT_VAT`, `REVENUE`, `COGS`, `EXPENSE`) to active same-entity accounts; consumers must not hard-code IDs/codes. |
| Period and data ownership | Accounting owns journal/ledger tables. `postDraft` calls the platform fiscal-period guard in the caller's transaction; entity access and write authorization are enforced. |
| Migration / tests | Mapping migration `V05002`; 15 accounting tests pass in the focused Java 25 reactor. Accounting internal coverage is `96.8%` line / `90.4%` branch; module total is `85.1%` / `86.3%`, meeting required floors. |

### Accounting posting batches — PROPOSED

| Item | Detail |
| --- | --- |
| API | `org.kitchensink.erp.accounting.api.AccountingService.postBalancedBatch(Actor, long, PostingBatchRequest)`; DTOs `PostingBatchRequest`, `JournalPostingRequest`, `PostingBatch` |
| Migration | `V05003__accounting_posting_batches.sql` (reserved Accounting range V05001–V05999) |
| Semantics | One entity and journal date per batch; 1–100 balanced journals. Entity + batch source type + source reference is the batch idempotency key and covers the canonical payload. Exact retries return the saved batch; changed payloads reject. Each child also has a distinct entity-scoped journal source key and reference. Any invalid or closed-period child rolls back the batch, earlier journals, links and audit effects. A posted journal can belong to at most one batch. |
| Queries / UI | `postingBatch`, `searchPostingBatches`; `/accounting` supports batch posting/search and `/accounting/batch/{id}` shows the linked immutable journals. |
| Verification | `AccountingPostingBatchTest` passes 8 tests covering normalized retry, changed payload/order, paging, duplicate child source, authorization, entity isolation, boundaries, concurrency, and child/period rollback with recovery; `AccountingWebTest` posts and renders a batch. Current Java 25 Accounting reactor: 29 tests pass (plus 4 Foundation tests). |
| Availability | Implemented and committed at `9bfc0dc`; remain **PROPOSED** for consumers until reviewed and merged. The required runtime wiring is Accounting-local; no new module edge. |

### Shipment COGS Workflow proposal — Finance review

- Finance conditionally approves the proposal in `docs/agents/integration/workflow-shipment-posting-contract.md`: post one balanced journal per nonzero `SHIPMENT_ISSUE` Inventory movement line, using source type `FULFILLMENT_SHIPMENT_COGS` and stable source reference `<inventoryMovementId>:<inventoryMovementLineNumber>`.
- Debit mapped `COGS` and credit mapped `INVENTORY` by the exact negated signed `stockValueChange`; do not re-round or convert currency. Use the movement date and entity functional currency. Zero-value lines remain visible as `NO_VALUE` and must not create zero journals.
- Missing account mappings or a closed accounting/platform period reject; no fallback date or hard-coded account IDs. `postBalanced` provides entity + source type + source reference idempotency and rejects conflicting payloads.
- This is Finance's conditional review, not global contract acceptance. Core must resolve Workflow graph/registration, Logistics must route shipment confirmation through Workflow, and Integration must verify a single transaction with failure rollback across stock, Sales shipped quantity, journals and successful-run records. Return accounting remains a separate follow-up contract.

### Receivables public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-receivables` / `org.kitchensink.erp.receivables` |
| Depends (module-info) | foundation, platform, crm, catalog, pricing, accounting, sales, fulfillment |
| Migration | Integrated: `V11001__receivables_ar.sql` through `V11006__receivables_payment_allocation_references.sql`; issue #485 adds `V11007__receivables_allocated_payment_refunds.sql` on its pending review branch (range V11001–V11999). |
| SHA | `8413ac5d47a9e73515d9c75dc096a95bcb4dc21b` (refund-reference idempotency) |
| Latest verified source | `8413ac5d47a9e73515d9c75dc096a95bcb4dc21b`; `erp-receivables -am verify` and packaged acceptance passed. |
| Wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` (root/app; Core review) |
| Tests / coverage | Issue #127 Java 25 `./mvnw -B -pl erp-receivables -am verify` → **25 passed**, 0 failures/errors/skips; current module `84.2%` line / `80.3%` branch; `internal` `95.5%` / `85.9%`. Coverage targets pass. |
| Posting | On invoice/credit/debit/write-off/payment post, `AccountingService.postBalanced` with role-mapped accounts. Documented single-module posting until Workflow owns orchestration. |
| Sales | Bills `billingCandidates` quantities; on post `recordInvoicedQuantity` with `INV-{invoiceId}-{lineNumber}`. |
| Fulfillment | Optional shipment reference check; does not invent shipped qty. |
| Gap-fill | Write-offs (`CUSTOMER-WRITEOFF`), debit notes (`CUSTOMER-DEBIT`), dunning L1/L2/L3 simulation + persisted run, statement UI, invoice print, draft posting preview, pro forma invoices. |
| Pro forma | `createProFormaInvoice(Actor, long, String, String, long, String, LocalDate, String, List<ManualInvoiceLineRequest>)` is idempotent on entity + `sourceKey` for identical payloads. `convertProForma(Actor, long, long)` changes a DRAFT pro forma to a normal DRAFT and records history; conversion is not posting, and posting is rejected until conversion. |
| States | Invoice DRAFT → POSTED / CANCELLED; debit/credit DRAFT → POSTED / CANCELLED; payments UNALLOCATED → PARTIALLY_ALLOCATED / ALLOCATED / REFUNDED; immutable after post; write-off leaves invoice POSTED. |
| Refund idempotency | `refundUnallocated(Actor, long, long, String refundReference, BigDecimal, String)` records an entity-unique refund reference; exact amount/reason retries are no-ops, changed payloads reject. Refunds preserve original `amount`; `allocatedAmount + remainingAmount + refundedAmount = amount`. `CUSTOMER-REFUND.sourceReference` is the refund reference. |
| Invoice/credit replay boundary | Entity + source key identifies the retry; both exact reference and the existing normalized payload hash must match. Reference is checked separately so existing persisted hash values remain compatible; changed references reject without a migration. |

### Issue #485 allocated-return refund extension — pending review

- `ReceivablesService.refundAllocatedPayment(...)` requires a posted Sales invoice,
  same-entity payment and exact `V11006` allocation reference, approved Sales
  return, inspected/posted Fulfillment receipt and invoice-line quantities. It
  resolves Sales and Fulfillment records through their public APIs only.
- Credit net/tax cents are allocated cumulatively from the posted Receivables
  invoice line's saved net/tax/gross snapshots; current Pricing is not queried.
  Unreconciled prior credits and draft or posted credits without allocated-return
  lineage for the same Sales line fail closed. Shipping is not represented by
  this command and is neither accepted nor prorated.
- One Receivables transaction posts the credit note and simulated `Dr AR / Cr
  CASH` refund, reduces only the selected referenced allocation, and records the
  return/allocation/credit/refund links. Exact retries return saved evidence;
  changed payloads reject. No external payment or Storefront/Workflow behavior
  is implemented.
- `V11007__receivables_allocated_payment_refunds.sql` adds the entity-scoped
  append-only link. `./mvnw -B -pl erp-receivables -am test` passed 49
  Receivables tests with no failures, errors or skips across 12 reactor modules.
  `./scripts/check-licenses.sh` inspected 1,598 files with 0 errors;
  `git diff --check` passed. `./mvnw -B -pl erp-receivables -am package javadoc:javadoc`
  succeeded with non-blocking documentation warnings.
- Submitted as [PR #620](https://github.com/kabutz/kitchensink/pull/620)
  targeting `master` with `Closes #485`; implementation commit is
  `750548f28d565fbb08ce6ddbe561def5ec91d578`. GitHub reported no PR checks at
  initial publication; review/owner merge are pending. The extension remains
  unavailable in the integrated baseline. Checkout settlement, shipping
  refund evidence and end-to-end acceptance #381/#406 remain gated.

### Payables public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-payables` / `org.kitchensink.erp.payables` |
| Depends (module-info) | foundation, platform, crm, pricing, accounting, procurement |
| Migration | `V12001__payables_ap.sql` + `V12002__payables_dispute_proposal_expense.sql` + `V12003__payment_proposal_payload_hash.sql` (range V12001–V12999) |
| SHA | `ebcf7240dff0e5d9911fae44f2ffb48f3c550a29` (override and proposal retry fix) |
| Wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Tests / coverage | Java 25 `./mvnw -pl erp-payables -am verify -B` → **32 passed**, 0 failures/errors/skips; module `86.6%` line / `79.8%` branch; internal `95.7%` / `85.4%`. |
| Three-way match | PO line + unmatched received qty + invoice qty/price; tolerances from entity settings; auto-APPROVED when gross ≤ approvalLimit. An explicit exception override records its reason, marks accepted lines/header `MATCHED`, then still requires approval before posting. |
| Posting | PO invoice: Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / variance EXPENSE / Cr AP. Expense invoice: Dr EXPENSE / Dr INPUT_VAT / Cr AP. Paired receipt accrual creation remains Workflow's job. |
| Gap-fill | Disputes (block allocation), payment proposals (execute → payment+allocate), non-PO expenses, supplier statements |
| Ownership | Procurement owns receipt quantities; Payables owns AP subledger and GL via Accounting |
| States | DRAFT → MATCHED / EXCEPTION → PENDING_APPROVAL → APPROVED → POSTED / CANCELLED; disputed flag independent |
| Proposal retries | Payload hash includes reference, optional supplier, as-of date, and canonical invoice-ID set. Exact entity-scoped `sourceKey` retries return the saved proposal; changed payloads reject. `V12003` lazily reconstructs hashes for legacy proposal rows. |

### Treasury public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-treasury` / `org.kitchensink.erp.treasury` |
| Depends (module-info) | foundation, platform, accounting, receivables, payables |
| Migration | `V13001__treasury.sql` + `V13002__treasury_transaction_payload_hashes.sql` (range V13001–V13999) |
| SHA | `2085f117e484e3f25102609451f8622287045dcf` (partial matching, retry hashes, forecast fallback) |
| Wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Operator UI polish | charges/batches screens + `searchBankCharges` / `searchPaymentBatches` (`cd206c3`) |
| Tests / coverage | Java 25 `./mvnw -pl erp-treasury -am verify -B` → **16 passed**, 0 failures/errors/skips; module `84.4%` line / `82.0%` branch; internal `96.7%` / `86.3%`. |
| Bank policy | Simulated accounts and CSV paste/upload only; **never** connects to a real bank |
| Source-key idempotency | Bank charges, transfers and payment batches hash reference plus canonical payload; exact entity-scoped retries return the saved record, conflicting payloads reject. `V13002` backfills legacy hashes on exact retry. |
| CSV preview | `StatementCsvPreview previewStatementCsv(Actor, long entityId, long bankAccountId, BigDecimal openingBalance, BigDecimal closingBalance, String csvContent)` validates header/rows, currency, duplicate `externalId` against existing entity lines and exact opening + line-sum = closing; VIEWER may call; no data is persisted. Result includes parsed line snapshots and validation problems. |
| Matching | Suggestions use exact amount+currency, ±3 day value date or reference; statement lines can be partially matched across targets, and many lines can match one target when remainders sum exactly. Unmatch reopens only linked amounts with reason/history. |
| FX policy | Same-currency: book only, no GL. Unequal functional amounts: loss Dr EXPENSE/Cr CASH or gain Dr CASH/Cr REVENUE |
| Forecast | Illustrative opening uses latest active-bank statement closings, or signed mapped-CASH trial balance when no statement history exists; includes open AR/AP due from public APIs in the horizon. |
| Payment batch | Settlement references to existing AP payment IDs; no GL re-post |
| Screens | `/treasury`, `/treasury/charges`, `/treasury/batches`, transfers, forecast, reconcile |

### Risk public contract — AVAILABLE

| Item | Detail |
| --- | --- |
| Module | `erp-risk` / `org.kitchensink.erp.risk` |
| Depends (module-info) | foundation, platform, crm, accounting, inventory, procurement, sales, receivables, payables, treasury, pricing |
| Migration | `V22001__risk.sql` (range V22001–V22999) |
| SHA | `f761a554ca09a64c2aa9c3e279d6755f0d2335af` (Risk validation and coverage) |
| Wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Operator UI polish | `/risk/fx` + `/risk/obsolete` screens (`cd206c3`) |
| Tests / coverage | Java 25 `./mvnw -pl erp-risk -am verify -B` → **16 passed**, 0 failures/errors/skips; module `81.8%` line / `83.1%` branch; internal `93.9%` / `85.2%`. |
| Exposure | `openAR + uninvoicedOrderNet`; settled invoices and DRAFT/CANCELLED orders do not count; credit limits and FX use public CRM/Pricing APIs; missing rates are exposed as `missingFx`. |
| Scoring | Weighted components clipped to 0–100; LOW `<30`, MEDIUM `<60`, HIGH `<80`, CRITICAL `≥80`; exact score boundaries and weight validation are tested. Illustrative only. |
| Stress | Persists named snapshots of live components and applied haircuts; validates date/percent inputs and supports paged search. |
| Screens | `/risk`, `/risk/fx`, `/risk/obsolete`, exposure, concentration, overdue, incidents, scenarios |

### Fixed-asset posting ownership decision — issue #29

- Finance proposal: `docs/agents/finance/fixed-asset-posting-decision.md` on
  `issue/29-ks-19-007-agree-the-fixed-asset-posting-map-and-ownership-of-acq`,
  based on audited `8dada80c9d0b5e0014827f9fc43a6dc02abe8700`.
- Published proposal commit `7d33fef`; draft
  [PR #266](https://github.com/kabutz/kitchensink/pull/266). Keep it draft;
  it references #29 without closing it.
- The proposal covers eligible same-entity AP expense-line capitalization,
  entity-mapped roles, source evidence, dimensions, periods, transaction
  ownership, disposal proceeds vs settlement, reversals, and independently
  balanced examples 008–014. It remains **PROPOSED**; no production API,
  migration, Workflow registration or global posting-document change was made.
- Finance accepts its own source/posting/accounting semantics; this is not
  cross-owner approval or implementation availability.
- Finance requested Operations, Integration and Core decisions in
  [issue #29](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7676242420).
  Until those owners accept or revise their portions, do not mark the contract
  `AVAILABLE` or merge it into `docs/financial-postings.md`.
- Issue #29 is `status:blocked` pending those decisions; see the
  [checkpoint comment](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7676258146).
- Proposed coordination only: Accounting `V05004`, Assets evidence/status
  API and possible `V19002`, Workflow source-consumption/result API and
  `V23001`, with Core responsible for registration and deterministic
  migration ordering. No version or API is committed/approved.
- Reversal example 014 exactly reverses example 009 before dependent asset
  events. The arithmetic checks and `git diff --check` passed; application
  tests were not run because this issue changes documentation only.

### Root / app wiring — AVAILABLE for Core review

Registered finance modules in parent POM / `erp-app` (dependency, `module-info`, `KitchenSinkApplication` import/verify, Flyway, home nav):

| Module | Wiring SHA |
| --- | --- |
| receivables | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| payables | `47258fc873c9a6956d734e50462c44324dc95706` |
| treasury | `9071e95f7596574848e8262be9a93ead96698a23` |
| risk | `7109676964b1296d041fefececa06f43a5346aa6` |

Finance-owned feature slices remain **PARTIAL / NOT READY_FOR_REVIEW** until Integration verifies the real cross-module financial acceptance flow. All five assigned module coverage gates pass, and QA-0001 and QA-0002 are independently verified/closed. Workflow still owns receipt accrual + stock + return coupling; Integration owns the end-to-end orchestration acceptance.

### Reporting ledger dashboard — Finance review

- Finance conditionally approves the read-only API shape in `docs/agents/integration/reporting-ledger-dashboard-contract.md`: public `PlatformService.legalEntity`, `AccountingService.profitAndLoss`, and `AccountingService.balanceSheet` results, scoped to one entity and its functional currency, with the supplied business dates preserved.
- For dashboard labels, P&L `FinancialStatement.total` is signed net income/(loss) over the inclusive requested range; it is not revenue. Balance-sheet `FinancialStatement.total` is the balance-check residual (expected zero), not total assets.
- The current Accounting implementation computes the `CURRENT-RESULT` row from P&L activity with no start date through `asOf`; do not label it as fiscal-year/current-period earnings unless Accounting adds a bounded-period result. The proposal correctly does not claim total assets or source-document drilldown.
- Keep the contract **PROPOSED** until Core accepts registration and repeatable-read transaction ownership, and the Reporting service, entity authorization, consistency, and named-module tests are implemented. Finance has not modified the Integration-owned proposal.

### Global docs

- `docs/financial-postings.md` remains Core/Integration-owned and is not edited by Finance. Issue #79 explicitly requires an implementation-status update, so `docs/implementation-status.md` received only a narrow verified-results entry; module README + `docs/agents/finance/` carry Finance-local evidence.
- Reviewed `docs/financial-postings.md` at `1c59f69`: its statement that `JdbcAccountingService.postDraft` invokes the platform fiscal-period guard inside the posting transaction is consistent with the Accounting implementation. No global-document correction is requested.

## Proposed posting source keys (for Integration)

| Event | sourceType | sourceReference pattern | Lines (roles) |
| --- | --- | --- | --- |
| Customer invoice | `CUSTOMER-INVOICE` | invoice business reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Customer payment | `CUSTOMER-PAYMENT` | payment business reference | Dr CASH / Cr AR |
| Credit note | `CUSTOMER-CREDIT` | credit note reference | Dr REVENUE / Dr OUTPUT_VAT / Cr AR |
| Debit note | `CUSTOMER-DEBIT` | debit note reference | Dr AR / Cr REVENUE / Cr OUTPUT_VAT |
| Write-off | `CUSTOMER-WRITEOFF` | write-off business reference | Dr EXPENSE / Cr AR |
| Customer refund | `CUSTOMER-REFUND` | refund reference | Dr AR / Cr CASH |
| Supplier invoice | `SUPPLIER-INVOICE` | AP invoice reference | Dr RECEIPT_ACCRUAL / Dr INPUT_VAT / Cr AP (+ variance EXPENSE) |
| Supplier expense invoice | `SUPPLIER-INVOICE` | expense invoice reference | Dr EXPENSE / Dr INPUT_VAT / Cr AP (no receipt accrual) |
| Supplier credit | `SUPPLIER-CREDIT` | AP credit reference | Dr AP / Cr RECEIPT_ACCRUAL / Cr INPUT_VAT (+ variance) |
| Supplier payment | `SUPPLIER-PAYMENT` | AP payment reference | Dr AP / Cr CASH |
| Bank charge | `BANK-CHARGE` | charge reference | Dr EXPENSE / Cr CASH |
| FX transfer difference | `FX-TRANSFER` | transfer reference | loss Dr EXPENSE/Cr CASH; gain Dr CASH/Cr REVENUE |

## Review / merge order

1. Accounting V05002 mappings (finance-owned) — **committed** `6d36376`.
2. `erp-receivables` module (finance-owned) — **AVAILABLE** `8413ac5` (refund-reference idempotency; current issue #127 adds exact-reference replay boundaries).
3. Root/app wiring for receivables (Core) — `ecb2fcc`.
4. `erp-payables` module (finance-owned) — **AVAILABLE** `ebcf724` (coverage floors pass; proposal payload hashes verified).
5. Root/app wiring for payables (Core) — `47258fc`.
6. `erp-treasury` module (finance-owned) — **AVAILABLE** `2085f11` (coverage floors pass; partial matching and retry hashes verified).
7. Root/app wiring for treasury (Core) — `9071e95`.
8. `erp-risk` module (finance-owned) — **AVAILABLE** `f761a55` (coverage floors pass; FX, exposure, lifecycle and scoring boundaries verified).
9. Root/app wiring for risk (Core) — `7109676`.
10. Operator UI polish (treasury charges/batches; risk FX/obsolete) — `cd206c3`.
11. **QA-0001** treasury signed CASH book balance — **VERIFIED** by QA as recorded in `docs/qa-findings.md`; regression passed at source `2d5349b`, after Finance's fix `e7e4950`.
12. QA-0002 — Finance fix `efcab89`; regression and Accounting reactor passed at Finance verification tip `fa56408`; QA independently marked it **VERIFIED** at `e61a34d` in `docs/qa-findings.md`.
13. Shipment COGS Workflow proposal — Finance conditionally approved the source, granularity, mappings and period behavior above; Core/Logistics review and implementation/atomicity acceptance remain outstanding.
14. Finance queue **PARTIAL / NOT READY_FOR_REVIEW**: `9bfc0dc` passes `./mvnw clean verify -B` across 24 reactor projects, with the V05003 named-module distribution test. Integration/Workflow still need to deliver and verify the public-API financial reference flow. The prior Demo Data lock timeout is not current; Workflow owns coupled receipt/stock/return effects.
15. Reporting dashboard — Finance conditionally approved the public statement fields and totals with the cumulative `CURRENT-RESULT` caveat; the proposal remains pending Core and Integration acceptance.
16. Accounting posting batches — implemented and committed at `9bfc0dc`, V05003; atomicity, payload retry, search/paging and operator form/detail verified. Contract stays **PROPOSED** pending consumer review and merge.

## Receivables issue #128 handoff

- **Branch/base:** `issue/128-ks-11-002-finish-aging-dunning-and-collection-state-edge-cases`, based on verified `origin/master` commit `2ad233f0454c94566705e9cd3e0dbb32c3842ccc`.
- **Publication:** [PR #285](https://github.com/kabutz/kitchensink/pull/285), initial implementation commit `89b48c5`; review corrections were made on the same branch.
- **Contract changes:** None. Public API signatures, module dependencies and Flyway history are unchanged. Javadocs and `erp-receivables/README.md` now define aging inclusivity, bucket boundaries, collection ordering/paging, and immutable dunning snapshot/retry behavior.
- **Behavior:** Aging and dunning tests cover day thresholds, exact amounts/counts, partial/full settlement, open-queue filtering, large page-offset arithmetic, entity scoping, source-key date conflicts, permission denial, persistence reload and late-audit rollback/recovery. Review follow-up adds the exact 30-day L2 boundary, eligible entity-1 data for cross-entity isolation, and populated snapshot notice/balance rollback plus same-key recovery.
- **Verification:** The targeted follow-up command passed 3 tests with no failures, errors or skips. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed 478 Surefire tests and all 14 packaged `DistributionIT` tests, with no failures, errors or skips.
- **Open limitation:** The `AgingBucket` API cannot distinguish or convert currencies. It currently sums raw invoice balances and is not a valid mixed-currency functional-currency report. No conversion or breaking API change was introduced; raise a separate currency-report contract issue.
- **Current status:** PR #285 merged as `c7bfd2c5fa4ba87ee2235343541e90e5052baf88` on 2026-12-13; issue #128 is closed.
