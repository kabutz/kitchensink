<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Cross-module acceptance matrix

AI-generated educational example. Not production software.

## Evidence snapshot

This matrix maps `specs/26-end-to-end.md` scenarios to packaged tests in `erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java`. It distinguishes a passing test from completion of the full business scenario. `PARTIAL` means some component behavior is exercised but required cross-module effects or reconciliation are missing; `NOT EVIDENCED` means no corresponding packaged workflow was found. Proposed test names below are targets, not existing tests.

On application source revision `6b8f9d8`, the following Java 25 command passed all 13 packaged `DistributionIT` tests and 59 app tests with zero failures, errors, or skips. A later external master merge `6107031` added QA-owned tests and docs. Rerunning the command at that branch HEAD failed one Accounting QA test before downstream/packaged acceptance modules ran; the prior pass is not current green evidence:

```text
JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify
```

Current failure: `AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated` (19/20 Accounting tests passed). The test expects reversal of a posted journal to remain possible after account deactivation; Accounting currently rejects the inactive account while constructing the reversal. Finance/Accounting owns the behavior fix and QA owns the regression test. The acceptance modules were skipped after this failure.

This is not a full root `clean verify`, an upgrade-path test, or evidence that all scenarios below are complete. Existing tests launch the named-module distribution against temporary H2 files and exercise HTTP/session/CSRF behavior; test results do not imply missing workflows exist.

## Scenario traceability

| ID / spec-26 scenario | Current packaged evidence | Status and remaining executable acceptance |
| --- | --- | --- |
| `E2E-01` Lead-to-cash reconciliation | `crmAccountsMergeAndPersistAcrossRestart`, `quotationAcceptanceAndEligibilityPersistAcrossRestart`, and `salesOrderPersistsAcrossRestart` cover separate CRM, quotation, and order journeys. They do not form one customer-to-cash flow. | **PARTIAL.** Add a single real HTTP journey with lead qualification, two quote revisions, rejected and approved discount paths, acceptance, partial reservation/shipments/invoices, receipt allocations, and reconciliation after each step. Prove rejected approval and duplicate submissions leave document, stock, journal, AR, tax, and cash balances unchanged. Include the `specs/00-architecture.md` EUR/FIFO reference case and one-unit return/refund. |
| `E2E-02` Purchase-to-bank reconciliation | `procurementReceiptPersistsAcrossRestart` covers supplier blocking, purchase approval/amendment, receipt, authorization, and persistence. | **PARTIAL.** Join requisition/RFQ competing bids through approval, partial/quarantined receipt, three-way match failure and correction, AP/payment batch, bank import/reconciliation. Assert stock, receipt accrual, VAT, AP, variance, bank, and stable retry effects at each checkpoint. |
| `E2E-03` Manufacturing and recall | No packaged BOM/MRP/work-order, scrap/rework, genealogy, or recall acceptance journey found. | **NOT EVIDENCED.** Exercise multilevel BOM shortage, purchase/receipt, work order, component issue, scrap/rework, finished-good inspection/receipt, shipment and lot/serial recall to customer. Assert physical quantities, WIP and cost rollup and rollback/retry behavior. |
| `E2E-04` Storefront and refund | `storefrontCheckoutPersistsWithoutPostingOrReserving` covers B2C catalog publication, price review, idempotent checkout, history and restart. It asserts the approved checkout remains pending workflow and does not post or reserve. | **PARTIAL.** Add cart discount, failed simulated payment and retry, successful order/stock reservation, return authorization, damaged quarantine, partial credit and refund. Assert no secrets, oversell, duplicate order/refund, or incorrect tax/ledger effects. |
| `E2E-05` Warranty service | No packaged installed-asset, warranty claim, dispatch, parts-consumption, service completion, or service-invoice journey found. | **NOT EVIDENCED.** Add covered and chargeable work, warranty-expiry and SLA boundary checks, parts stock/cost effects, invoice and retry/rollback assertions. |
| `E2E-06` Projects and subscriptions | `subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices` covers subscription pricing, usage retry, catch-up renewals and preview persistence; it verifies no invoice posting. No packaged project-budget/timesheet/milestone/payment flow was found. | **PARTIAL.** Add project budget, approved time, milestone acceptance, partial billing/payment, and subscription month-end usage, mid-cycle upgrade/proration, renewal, cancellation and retry. Assert exact dates, amounts and no duplicate billing. |
| `E2E-07` Fixed assets and payroll | No packaged asset capitalization/depreciation/disposal or workforce expense/payroll posting journey found. | **NOT EVIDENCED.** Add acquisition, capitalization, depreciation, transfer, impairment, disposal, expense/payroll approval and posting; reconcile ledger balances and reject retries/invalid transitions without side effects. |
| `E2E-08` FX, intercompany and close | `accountingJournalPostsAndPersistsAcrossRestart` exercises a basic balanced journal and report. | **PARTIAL.** Add FX settlement at changed rate, realized gain/loss, intercompany transaction/elimination, close-period rejection and reversal into an open period. Assert entity/currency boundaries and original-journal immutability. |
| `E2E-09` Concurrency and atomic rollback | Packaged tests cover individual module flows, but no multi-module last-stock race, concurrent invoice/job retry, or injected failure between inventory and journal writes was found. QA reports focused stock concurrency and issue rollback at service level. | **PARTIAL.** Use barriers/latches (not sleeps) for competing last-stock operations and duplicate invoice/job requests. Inject failure between physical and ledger effects; assert complete rollback or explicitly documented compensation, with persisted source IDs and all control totals unchanged. |
| `E2E-10` Demo data and browser-like runtime | Multiple `DistributionIT` journeys use temporary file-backed H2, HTTP cookies/CSRF and restart persistence. No standard/large demo profile, repeat-seed, seed recovery, or report/stock reconciliation check exists in the packaged suite. | **PARTIAL.** Add fresh/repeated seed, process restart, interrupted seed recovery, report-to-ledger/stock reconciliation, expected profile counts, progress and duration. Verify actual local assets, routes, labels, validation, CSRF and browser-like session flows. Record launcher checks only for platforms actually run. |

### Related current tests

Other packaged tests include `fulfillmentWorkbenchRunsFromNamedModuleDistribution`, `localWorkflowPersistsAcrossRestart`, `catalogPublicationPersistsAcrossRestart`, `pricingQuotePersistsAcrossRestart`, `inventoryReceiptPersistsAcrossRestart`, and `notificationDoesNotContactConfiguredMailServer`. They verify useful module-path, persistence, security, and local-only behaviors, but do not close a full spec-26 scenario by themselves.

The QA progress note describes storefront checkout as not evidenced; the current source contains `storefrontCheckoutPersistsWithoutPostingOrReserving`. This matrix records that narrower checkout evidence as partial while preserving the refund/integration gap.

## Cross-cutting completion gate

A scenario is complete only when its named acceptance test verifies observable HTTP/API behavior and persisted results on the actual named-module distribution using isolated, disposable data. Each test must cover applicable invalid transitions, idempotency, entity scope, persistence reload, transaction rollback, deterministic dates, and exact quantities/money—not just route success. Compare financial outputs with Accounting and AR/AP subledgers and compare quantities/value with Inventory through public APIs. Do not query or update another module's tables to manufacture a pass.

Release remains blocked until all ten scenarios have executable evidence or explicitly approved, documented blockers; fresh-database and previous-integrated-revision migration checks pass; and the full release gates in `specs/26-end-to-end.md` and `specs/27-documentation-and-freeze.md` are recorded with actual results.
