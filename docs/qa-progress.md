<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA Progress

AI-generated QA checkpoint maintained by Junie Lite. Last updated: 2026-12-12.

## Review snapshot

- Latest reviewed source baseline for the original Treasury finding: `cfb790c5c021e6d06169b5b7dafe52e522794b13`; its regression is test commit `1b70af4`, and the Treasury fix `e7e49503fb8ec7b38ae6a941d893989da7f09125` was independently verified at source revision `2d5349b1458bb19999437ee6910712109b8a9ba7`. The latest passing Accounting regressions are test commits `78fe12d`, `d232f12` and `3a978fc`. Inventory implementation: `8e6cb5969727557c05f04ee499968d0cfa90e5ff`; earlier Accounting and Fulfillment implementation commits are `cb68ef9f2c96371269805aec4f92b89fb4fe245f` and `16edff5a74faaed8de5af7254879f4acc808d6e3`. QA changes remain test/report-only.
- Latest passing QA test: `StorefrontQaCrossEntityCustomerIsolationTest` was added against source snapshot `42d70cf7935059f734d07a1c6eee4fc7e9f66684` in test-only commit `4561a40a5a1f5d75e052f77da323ab614e08d9f1`. The intentional failing Workforce reproduction remains separate in commit `5b6b87fa4b75a567d5f002c769c0d5fd929bd4d2`.
- Architecture, Accounting, Treasury, Inventory, Catalog, CRM, Payables, Receivables, Assets, Risk, Subscriptions, Quality, Projects, Workforce, Storefront, Fulfillment, Procurement and end-to-end specifications, Copilot instructions, implementation status and module availability were reviewed; behavioral QA remains partial, not exhaustive.
- Pre-continuation clean Java 25 reactor baseline: 156 tests (145 Surefire, 11 Failsafe), 0 failures, 0 errors and 0 skips across 14 modules. Its aggregate JaCoCo report covers app, Platform and Foundation only (1433/1492 lines, 675/777 branches); functional-module service reports are tracked separately below.
- Four confirmed behavioral findings are recorded: `QA-0001` (Treasury) and `QA-0002` (Accounting) are VERIFIED; `QA-0003` (Workforce) and `QA-0004` (Platform) are OPEN. No suspected defects. QT-010 remains a separate specification ambiguity below.

## Modules

- Foundation: PARTIAL — the `Actor` contract was inspected and exercised through app/platform tests; no module-local Foundation tests exist.
- Platform: PARTIAL — 57 documented rules were mapped to app database, concurrency, web and packaged tests. The KS-QA-001 packaged audit found `QA-0004`: creating a legal entity automatically inserts Viewer membership, bypassing the intended grant boundary.
- Accounting: PARTIAL — prior financial boundary tests plus independent mixed-entity journal rejection, closed-period reversal rollback, inactive-account reversal (`QA-0002`), consolidation half-cent rounding and scale-equivalent idempotent retry tests pass; broad ledger and multi-entity behavior review remains incomplete.
- Treasury: PARTIAL — the independent cash-credit reconciliation regression verified Treasury fix `e7e4950`; same-currency transfer book-balance conservation and retry behavior now have independent coverage, while broader bank, matching and transfer behavior remains unreviewed.
- Inventory: PARTIAL — prior FIFO, cost, concurrency and lifecycle coverage plus the independent multi-line issue rollback test pass; other boundary and cross-module cases remain unreviewed.
- Pricing: PARTIAL — prior independent boundary tests and rule mapping remain useful; they are not exhaustive reviews.
- Catalog: PARTIAL — prior lifecycle, conversion and relationship-graph coverage plus the new cross-entity SKU reference test pass; broader product-master review remains incomplete.
- CRM: PARTIAL — prior rule coverage plus the new cross-entity merge rejection test verifies source relationships, merge history and audit remain unchanged; broader workflow review remains incomplete.
- Procurement: PARTIAL — `ProcurementQaEntityIsolationTest` independently verifies purchase-order rejection of a foreign-entity supplier and SKU without persisting an order, lines or order history; broader sourcing and cross-module verification remains.
- Payables: PARTIAL — `PayablesQaProposalExecutionRetryTest` verifies a repeated execution of an already executed payment proposal is rejected without another payment or ledger movement; broader matching, credits, expenses, aging and statement behavior remain under review.
- Receivables: PARTIAL — `ReceivablesQaStatementLeapDayRangeTest` independently checks an inclusive leap-day customer statement against the accounting ledger; broader invoices, credits, allocations, dunning, and customer exposure remain under review.
- Assets: PARTIAL — `AssetsQaConcurrentDepreciationIdempotencyTest` checks simultaneous identical monthly depreciation preview requests produce a single persisted preview and history event; broader depreciation, impairment, disposal and reporting paths remain under review.
- Risk: PARTIAL — `RiskQaInverseFxConversionTest` independently verifies as-of inverse-rate normalization for receivables exposure and FX sensitivity; broader scoring inputs, exposure variations and persisted workflows remain under review.
- Subscriptions: PARTIAL — `SubscriptionsQaLeapYearBillingAnchorTest` checks January-31 billing anchors across leap February and a repeated catch-up request; broader proration, cancellation and plan-change paths remain under review.
- Quality: PARTIAL — `QualityQaSingleUnitCensusBoundaryTest` confirms one-unit full census clamps acceptance to zero and rejects the first observed defect; recall tracing has pure tests, while inventory quarantine and manufacturing genealogy adapters remain explicitly blocked.
- Projects: PARTIAL — `ProjectsQaCrossEntityCustomerIsolationTest` checks foreign-customer rejection and verifies no project or audit write; broader lifecycle and integration coverage remains.
- Workforce: PARTIAL — registered and passed the full root reactor before the new regression; its existing 20-test suite passes, but `QA-0003` confirms concurrent same-key payroll preview retries can be rejected. Broader lifecycle, concurrency and cross-module behavior remain to review.
- Storefront: PARTIAL — `StorefrontQaCrossEntityCustomerIsolationTest` confirms a foreign CRM customer is rejected without creating a checkout or changing cart, stock or audit; focused Storefront verification passed six tests. The last full root run predates the deliberate Workforce reproducer.
- Demo Data and App: PARTIAL — registered modules passed the prior full root reactor; the 13 packaged `DistributionIT` tests and 61 `erp-app` tests passed. Individual business/workflow requirements are not exhaustively reviewed.
- Manufacturing: PARTIAL — standalone verification passed 71 tests using current dependencies installed in an isolated module repository; the module is not registered in the root POM, and inventory/procurement/genealogy integrations remain documented blockers.
- Service: PARTIAL — standalone verification passed 41 tests using current dependencies installed in an isolated module repository; the module is not registered in the root POM or canonical application, and parts/billing/dispatch integrations remain documented blockers.
- Quotations and Sales: PARTIAL — service, MVC and packaged paths were reviewed and enhanced; broader cross-module verification remains.
- Fulfillment: PARTIAL — existing service/controller suite plus new split-parcel conservation test passed; broader lifecycle and cross-module review remains.
- App/acceptance: PARTIAL — full root verification passed all 13 `DistributionIT` tests and 61 `erp-app` tests. The independent QA audits now add passing packaged Accounting source-key replay and Inventory reservation/release/restart coverage; the broader spec-26 audit still finds only partial or no evidence for several scenarios.
- App/acceptance: PARTIAL — full root verification passed all 13 `DistributionIT` tests and 61 `erp-app` tests; the independent spec-26 audit still finds only partial or no packaged evidence for the ten required scenarios.
- App/acceptance: PARTIAL — packaged replay audit now includes Accounting posting-batch source keys: exact retries return the same batch, conflicting payloads are rejected, invalid later journals roll back, and persisted batches survive restart. Broader spec-26 scenarios remain partial or not evidenced.

## Spec-26 acceptance audit

The audit compares each numbered scenario in `specs/26-end-to-end.md` with the
packaged HTTP/module-path flows in `DistributionIT`. The current class has 13
`@Test` methods; full root verification passed all 13. This table describes
acceptance evidence only, not behavioral defects or implementation status.

| Scenario | Evidence and assessment |
| --- | --- |
| 1. CRM to cash reconciliation | PARTIAL — separate methods cover CRM lead qualification/opportunity work, quotation revision-2 approval/acceptance and a direct sales order. No distinct discount-approval step is tested; the quotation test explicitly verifies no order or reservation is created, and shipments, invoices, receipt allocation and final cash reconciliation are not joined into one flow. |
| 2. Procurement to bank reconciliation | PARTIAL — `procurementReceiptPersistsAcrossRestart` covers supplier blocking, purchase approval/amendment and receipt. RFQ/competing bids, inspection/quarantine, three-way invoice match, supplier payment and bank reconciliation are not covered in that journey. |
| 3. Manufacturing and recall | NOT EVIDENCED — no packaged BOM/MRP/work-order, scrap/rework, genealogy or recall flow was found. |
| 4. Storefront and refund | PARTIAL — `storefrontCheckoutPersistsWithoutPostingOrReserving` covers B2C catalog publication, stock setup, review, idempotent checkout and history across restart; the test explicitly avoids posting or reserving. Simulated payment retry, return authorization, credit and refund remain untested. |
| 5. Warranty service | NOT EVIDENCED — no packaged installed-asset, warranty claim, technician dispatch, parts consumption or service invoice flow was found. |
| 6. Project and subscription billing | PARTIAL — subscription usage retry and renewal preview/cancellation scheduling are exercised, with the test asserting no invoice is posted. Project budget/timesheet/milestone/payment and complete month-end/proration billing are not joined in an acceptance flow. |
| 7. Fixed assets and payroll | NOT EVIDENCED — no packaged asset depreciation/disposal or workforce expense/payroll flow was found. |
| 8. FX, intercompany and close | PARTIAL — `accountingJournalPostsAndPersistsAcrossRestart` posts a simple balanced journal and checks a report. FX settlement, intercompany elimination, late-posting close rejection and reversal are not represented in that flow. |
| 9. Concurrency and atomic rollback | PARTIAL — separate Inventory and Sales service tests cover stock concurrency, but no packaged multi-module race, simultaneous invoice/job retry, or injected inventory-to-journal rollback scenario was found. |
| 10. Seed, restart and operator experience | PARTIAL — packaged HTTP flows use CSRF/session cookies, temporary file H2, named-module launch and restarts, and check a Bootstrap CSS asset. `platformEntityIsolationPersistsAcrossRetryAndRestart` adds a failing packaged entity-membership, notification/location and restart-persistence reproducer (`QA-0004`). No explicit normal/large seed-repeat reconciliation, accessibility assertion or Windows/Unix launcher verification was found. |

These are gaps in packaged spec-26 acceptance evidence; they do not assign
defects or imply that unavailable functionality has been implemented. Integration
owns `docs/acceptance-matrix.md` and release acceptance; QA's crosswalk is
independent review input.

## Packaged restart and migration checkpoint — 2026-12-13

- Rule and contract: `specs/26-end-to-end.md` scenario 10 requires repeatable
  restart/persistence evidence from the packaged application with a temporary
  file H2 database.
- Reproduction:
  `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
  erp-acceptance-tests -am
  -Dit.test=DistributionIT#localWorkflowPersistsAcrossRestart verify`.
- Verified behavior: the named-module distribution starts with the temporary
  file database, applies its migrations, persists organization/persona/entity,
  audit, notification and configuration workflows, stops and restarts the JVM,
  then reads persisted data through the HTTP application.
- Exact baseline: `152056036abd471bf5231df28bdcd1a4af021001`.
- Result: 1 test, 0 failures, 0 errors, 0 skips; the dependency-reactor
  acceptance run passed. No migration defect or application-change requirement
  was observed.

## Cross-module Procurement, Sales and Fulfillment concurrency checkpoint — 2026-12-13

- Rule and contract: `specs/26-end-to-end.md` scenario 9 requires concurrent
  stock competition, duplicate posting/retry and injected rollback evidence.
  Procurement, Sales and Fulfillment own their separate transaction and retry
  boundaries; this review verifies existing module tests rather than changing
  application logic.
- Evidence:
  - Procurement `ProcurementServiceTest.concurrentPartialReceiptRetriesPreserveOrderedReceivedReturnedQuantities`
    passed 1/1.
  - Sales `SalesConcurrencyTest` passed 2/2.
  - Fulfillment
    `FulfillmentServiceTest.shipmentConfirmationRollsBackWhenALaterReservationIsNoLongerActive`
    passed 1/1.
- Tested baseline: master
  `152056036abd471bf5231df28bdcd1a4af021001`.
- Commands used the Java 25 Maven reactor with each target module and an exact
  test selector. The runs were sequential after stale parallel build targets
  were removed by clean rebuilds.
- Result: no Procurement, Sales or Fulfillment concurrency defect was observed
  in these targeted paths. The broader scenario 9 cross-module race and
  inventory-to-journal failure injection remain not evidenced in packaged
  acceptance.
## Inventory reservation and release checkpoint — 2026-12-13

- Rule and contract: `specs/06-inventory.md` requires no overselling, atomic
  reservation/release behavior and persisted replay boundaries.
  `InventoryService.reserve` returns an exact repeated active reservation,
  while release retries preserve one terminal state and released reservations
  cannot be fulfilled.
- Packaged test:
  `DistributionIT.inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart`.
- Baseline: master `152056036abd471bf5231df28bdcd1a4af021001`.
- Verified behavior: receipt of 4 bulk units, rejection of a 5-unit
  reservation, recovery through an exact 1-unit reservation, exact reservation
  retry, identical release retry, release-to-fulfill rejection and restart
  persistence of the `RELEASED` state.
- Verification: isolated named-module acceptance rerun passed 1/1 with 0
  failures, errors or skips.
- Result: no Inventory reservation or release defect was observed.
## Accounting batch source-key replay checkpoint — 2026-12-13

- Rule and contract: `specs/05-accounting.md` requires duplicate source
  idempotency, period/entity segregation and atomic rollback.
  `AccountingService.postBalancedBatch` and `PostingBatchRequest` require an
  identical source key to return the persisted batch and reject changed content.
- Packaged test:
  `DistributionIT.accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart`.
- Baseline: master `570aa58594d96fae84fe41213b2bc33c3bcbe3ed`.
- Verified behavior: the first batch submission returns a batch location; an
  identical HTTP retry returns the same location and persisted journal set;
  changing the description under the same source key displays the conflict
  message; a later invalid journal leaves no batch or journal rows; the exact
  replay returns the original batch after server restart.
- Verification: the targeted named-module acceptance command passed 1/1 with
  0 failures, errors or skips.
- Result: no Accounting source-key replay defect was observed. This test
  complements the existing service-level batch idempotency and rollback suite.

## Procurement detail CSRF checkpoint — issue #545 — 2026-12-16

- Tested source SHA: `487d1b8d9d3f1db76bfc4e367532106e1bc3111e`. The independent
  app-level `ProcurementCsrfFilterChainWebTest` establishes entities, persona,
  supplier, SKU and documents through public services, then exercises all four
  Procurement detail write routes through MockMvc and the application's real
  Spring Security filter chain.
- Missing and malformed tokens return 403 and preserve document status/history
  for requisition and purchase-order submit/decision. An entity-authorized
  viewer with a valid session token cannot mutate either document; a valid-token
  administrator submission in the wrong entity is rejected for the requisition.
  Valid administrator tokens permit the requisition submit/approval and
  purchase-order submit/rejection flows. A valid-token purchase-order approval
  above the configured limit is rejected without history or status changes.
  No product defect was observed. This is limited to #545 and does not
  claim full Procurement coverage or complete verification of issue #97.
- Focused command:
  `./mvnw -pl erp-app -am -Dtest=ProcurementCsrfFilterChainWebTest
  -Dsurefire.failIfNoSpecifiedTests=false test` passed 1 test with 0 failures,
  errors or skips; all 26 reactor modules succeeded.
- Packaged command:
  `./mvnw -pl erp-app -am -Dtest=ProcurementCsrfFilterChainWebTest
  -Dsurefire.failIfNoSpecifiedTests=false package` passed the same test and all
  26 modules at the same tested SHA. `scripts/check-licenses.sh` inspected
  1,572 files with 0 errors; `git diff --check` passed.

## Regression tests and execution

- Coverage additions: new tests `AccountingServiceTest.journalAmountsRespectMaximumDecimalPrecision`, `AccountingQaEntityIsolationTest.journalCannotUseAnotherEntityAccount`, `AccountingQaReversalClosedPeriodTest.rejectedClosedPeriodReversalLeavesOriginalPostedAndUnchanged`, `InventoryQaIssueRollbackTest.failedMultiSkuIssueLeavesBalancesLayersAndMovementsUnchanged`, `PricingServiceTest.exclusiveTaxRoundsHalfCentUp`, `InventoryServiceTest.partialFifoIssuesConserveRoundedLayerValue`, `DatabaseTest.numberSeriesAllocatesFinalLegalValueBeforeExhaustion`, `CrmServiceTest.mergeUsesRestrictiveConsentAndPreservesTargetCredit`, `QuotationServiceTest.partialConversionGrossAmountsRoundHalfUpPerConversion`, `QuotationServiceTest.zeroNetAlternativeUsesDefinedPercentageBoundaries`, and `SalesConcurrencyTest.concurrentReservationsCannotExceedOrderOrAvailableStock`; `CatalogServiceTest.masterDataAndUnitConversion` gained a half-quantum rounding assertion, existing Procurement test `approvalLimitsFxAndAccessBoundaries` now covers FX-date and approval thresholds, and existing Sales tests `reservationFulfillmentBillingAndCancellationReconcile` and `negotiatedPriceAmendmentCommissionAndValidation` now cover fresh-key billable limits and half-cent commissions. Quotation date-sensitive service tests now use a fixed clock. Fulfillment adds the separately named `FulfillmentQaPackingBoundaryTest.splitParcelsCannotExceedPickedQuantityByOneMicroUnit`, which verifies split allocation, the one-micro-unit overage rejection reason, and persisted quantity after rejection. The Accounting entity-isolation test rejects a balanced journal with one account from a different legal entity and confirms no journal or line rows were persisted; the new closed-period reversal test verifies rejection leaves the original posted journal unlinked, creates no reversal journal, and preserves cash trial-balance totals. The Inventory QA test proves a shortage on a later issue line leaves the earlier SKU's persisted balance, FIFO quantity/value and movement records unchanged.
- The new `AccountingQaConsolidationRoundingTest.foreignCurrencyHalfCentBalancesRoundUpAndRemainBalanced` independently checks GBP 0.01 translated at 0.5 rounds to EUR 0.01 debit and credit per the documented per-account `HALF_UP` rule.
- The new `AccountingQaIdempotencyScaleTest.equivalentAmountScalesRemainIdempotentAfterPosting` retries a posted stable source with amounts `10.00`, `10.0` and `10`, confirming the same journal ID, exactly two persisted lines and unchanged 10.00 trial-balance totals. Its first run stopped before the assertions because the isolated fixture lacked a 2030 fiscal period; adding that public-service prerequisite resolved the setup error.
- Treasury regression: `TreasuryQaCashBookBalanceTest.reconciliationReportsCashOverdraftAsNegativeBookBalance` posts an expense debit and mapped CASH credit of 50.00, verifies the trial balance, and imports a statement closing at 50.00. It failed as expected against the original baseline (book balance 0 instead of −50.00) and passes against fix `e7e49503fb8ec7b38ae6a941d893989da7f09125` at tested revision `2d5349b1458bb19999437ee6910712109b8a9ba7`.
- Prior focused results: Accounting 9, Pricing 9, Catalog 10, Inventory 7, Platform boundary 1, CRM 16, Procurement 7 service and 3 controller, Quotations 7 service and 2 controller, Sales 6 service, 2 concurrency and 1 controller; all 80 earlier module-specific executions passed with 0 failures, errors or skips. The four independent Accounting QA tests each passed individually; the latest Accounting reactor verification passed 22 tests total (4 Foundation, 18 Accounting). Initial Procurement and Quotation runs exposed test-fixture ordering/clock/book-state issues; those were corrected, with no remaining failures in those specific suites.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-fulfillment -am -Dtest=FulfillmentQaPackingBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaEntityIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalClosedPeriodTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips); IntelliJ compilation check passed with no problems.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaConsolidationRoundingTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips); IDE compilation succeeded, with only weak suggestions to use inferred local types.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaIdempotencyScaleTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips) after adding its missing 2030 fiscal-period fixture; IDE compilation succeeded with no problems.
- Accounting reactor verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` passed 22 tests total (4 Foundation, 18 Accounting), 0 failures/errors/skips.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am -Dtest=InventoryQaIssueRollbackTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Inventory reactor verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am verify` passed across the parent, Foundation, Platform, Catalog and Inventory modules; 32 tests, 0 failures/errors/skips (4 Foundation, 12 Catalog, 16 Inventory).
- Earlier acceptance reactor verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify` passed across 19 modules; all 12 then-present `DistributionIT` tests passed, with 0 failures/errors/skips. This was not a clean full-reactor verification; the latest 13-test result is recorded below.
- Treasury baseline reproduction: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-treasury -am -Dtest=TreasuryQaCashBookBalanceTest -Dsurefire.failIfNoSpecifiedTests=false test` failed as expected on `bookBalance` against the original baseline (expected −50.00, actual 0; 1 failure, 0 errors/skips).
- Treasury fix verification: the same targeted regression command passed 1/1 against tested revision `2d5349b1458bb19999437ee6910712109b8a9ba7`, which includes fix `e7e49503fb8ec7b38ae6a941d893989da7f09125`. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-treasury -am verify` passed the reactor; `erp-treasury` passed all 16 tests with 0 failures/errors/skips.
- Pre-continuation clean full verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` passed across 14 modules with 145 Surefire and 11 Failsafe tests (156 total), 0 failures, 0 errors and 0 skips. It predates the recent Accounting QA additions; a new full-reactor run was not performed.

## Coverage checkpoint

Module JaCoCo service-class reports from the pre-continuation clean Java 25 `verify`:

| Module | Line coverage | Branch coverage | Target status |
| --- | ---: | ---: | --- |
| Accounting | 527/561 (93.9%) | 208/292 (71.2%) | Line meets 90%; branch below 85% |
| Pricing | 693/710 (97.6%) | 278/322 (86.3%) | Meets both targets |
| Catalog | 693/722 (96.0%) | 300/352 (85.2%) | Meets both targets |
| Inventory | 941/1088 (86.5%) | 263/459 (57.3%) | Below both targets |
| Platform | 764/765 (99.9%) | 568/601 (94.5%) | Meets both targets |
| CRM services combined | 879/899 (97.8%) | 334/378 (88.4%) | Meets both targets |
| Procurement service | 882/966 (91.3%) | 226/371 (60.9%) | Line meets 90%; branch below 85% |
| Quotations service | 453/491 (92.3%) | 155/224 (69.2%) | Line meets 90%; branch below 85% |
| Sales service | 738/803 (91.9%) | 251/384 (65.4%) | Line meets 90%; branch below 85% |
| Fulfillment service | 690/784 (88.0%) | 190/294 (64.6%) | Below both targets |

These are module service-class results, not a whole-project aggregate. The
clean Java 25 report at `erp-acceptance-tests/target/site/jacoco-aggregate/`
contains app (554/612 lines, 105/174 branches), Platform (875/876 lines,
570/603 branches) and Foundation (4/4 lines, no branches), totaling 1433/1492
lines (96.0%) and 675/777 branches (86.9%). It excludes functional-module
classes; their standalone reports were used above. JaCoCo `0.8.14` completed
without the Java 27 class-instrumentation warnings seen in the earlier run.

The packaged `DistributionIT.verifyCoverage` gate asserts 80% line/70% branch
overall, with 90%/85% checks for Platform, CRM, Catalog service and Pricing
service. Accounting and Sales are included only in the aggregate check; the
explicit analyzer omits Inventory, Procurement and Quotations. Consequently,
the packaged gate does not enforce the stated 90%/85% business-logic targets
across every functional module. This QA pass did not change the acceptance test
or Maven coverage configuration.

## Focused Pricing boundary checkpoint — 2026-12-12

- Reviewed committed source baseline `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`; passing test-only commit `eca20df` adds `PricingQaVolumeTierBoundaryTest.volumePriceChangesAtEachInclusiveMinimumQuantity`.
- Rule and contract: `specs/04-pricing.md` § Business invariants and mandatory tests requires tier-boundary coverage; `PricingVolumeTier.minimumQuantity` and `PricingService.setVolumeTier` document an inclusive minimum. Through public `PricingService.simulate`, the test expects EUR base unit prices 100.0000 at quantity 4.999999, 80.0000 at 5, 80.0000 at 9.999999, and 60.0000 at 10 for configured minimum tiers 5 and 10.
- The first focused attempt errored because the fixture omitted a required B2B/DE/EUR shipping rule. Adding an explicit zero-cost rule fixed the fixture; the test then passed 1/1, and no product defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am -Dtest=PricingQaVolumeTierBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am verify` passed 44 Surefire tests (Foundation 4, Platform 0, CRM 16, Catalog 13, Pricing 11), with 0 failures, errors or skips. This focused reactor did not run packaged `DistributionIT`/Failsafe tests.
- Module-wide JaCoCo results (all included module classes, including API/web): Foundation 48/53 lines (90.6%), 17/20 branches (85.0%); CRM 1173/1247 (94.1%), 352/414 (85.0%); Catalog 855/999 (85.6%), 313/394 (79.4%); Pricing 827/960 (86.1%), 286/356 (80.3%). `erp-platform` had no JaCoCo report in this run. These all-class totals are not the business-service gate; the `JdbcPricingService` CSV row is 693/710 lines (97.6%) and 278/322 branches (86.3%), meeting its 90%/85% target. No aggregate coverage report was generated by this focused reactor.
- No defect was confirmed, so no new QA ID or owner fix request was created. Broader Pricing review and all modules outside this dependency reactor remain PARTIAL/not reverified in this checkpoint.

## Accounting inactive-account reversal checkpoint — 2026-12-12

- Reviewed Accounting source snapshot `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`; test-only commit `00743fd` adds `AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated`.
- Rule and contract: `specs/05-accounting.md` § Business invariants and mandatory tests requires immutable posted journals and reversal links; `AccountingService.reverseJournal` documents exact opposite lines, and `erp-accounting/README.md` § Journal rules explicitly says reversal writes an exact opposite posted journal linked to the original.
- Reproduction uses the public service to create a 2030 period, post a balanced EUR 42.00 journal against an asset account, deactivate that account, and reverse the journal. Expected: the linked exact-opposite journal posts and the account's debit/credit balances return to zero. Actual: `JdbcAccountingService.validateLines` rejects the copied historical account with `Inactive accounts cannot be used for new journals.`; original posting remains.
- Baseline verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalInactiveAccountTest -Dsurefire.failIfNoSpecifiedTests=false test` reached the assertion after migrations and setup completed: 1 test, 1 expected assertion failure, 0 errors and 0 skips. Foundation and Platform prerequisites passed; Accounting failed for the reproduced behavior. This was an intentionally failing QA reproduction against the unfixed baseline.
- Existing-suite check: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingServiceTest,AccountingWebTest,AccountingQaEntityIsolationTest,AccountingQaReversalClosedPeriodTest,AccountingQaConsolidationRoundingTest,AccountingQaIdempotencyScaleTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed all 18 selected tests with 0 failures, errors or skips. The four-module dependency reactor built successfully; the intentional reproduction was excluded from this green check.
- Independent fix verification: Finance fix `efcab894f217bad39ddce577cf30a2545729f506` changes `JdbcAccountingService.createJournal`/`validateLines` to allow inactive account and cost-center references only for reversals. In an isolated detached worktree at source revision `e61a34dfb7c98ec43986397cac3313c0c63e1b5d`, the targeted command above passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` passed 24 tests (4 Foundation, 20 Accounting), 0 failures, errors or skips. The existing test confirms reversal linkage, opposite journal lines and zero debit/credit totals for the deactivated account.
- Finding `QA-0002` remains confirmed, High severity, Accounting / Finance owner; status is VERIFIED after OPEN → FIXED_PENDING_VERIFICATION → VERIFIED. Fix SHA: `efcab894f217bad39ddce577cf30a2545729f506`; QA verification snapshot: `e61a34dfb7c98ec43986397cac3313c0c63e1b5d`. QA changed no Accounting implementation.

## Accounting leap-day reporting checkpoint — 2026-12-12

- Reviewed source snapshot `9e4148a30c97406e70dc082764faad89c808e0cb`; passing test-only commit `e93b7b6` adds `AccountingQaLeapDayReportingTest.trialBalanceAndProfitAndLossUseInclusiveLeapDayBounds`.
- Rule and contract: the QA assignment calls for date/leap-year boundaries; `specs/05-accounting.md` § Business invariants and mandatory tests includes historical reports and asks for positive, negative and boundary cases. `erp-accounting/README.md` § Reports and worked example explicitly defines an inclusive trial-balance report date and inclusive P&L date bounds. The test posts independently balanced entries on 2032-02-28 (EUR 50.00 cash debit / revenue credit), 2032-02-29 (EUR 20.00 expense debit / cash credit), and 2032-03-01 (EUR 30.00 cash debit / revenue credit).
- Expected and observed: cash trial-balance debit/credit totals are EUR 50.00/0.00 on February 28, EUR 50.00/20.00 on February 29, and EUR 80.00/20.00 on March 1. A P&L range beginning and ending February 29 reports only the leap-day EUR 20.00 expense (net −EUR 20.00), confirming the one-day range is inclusive. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaLeapDayReportingTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1 test, 0 failures, errors or skips. Focused `verify` with `AccountingServiceTest`, `AccountingWebTest` and five passing QA classes (including the new leap-day test) passed all 19 selected tests, 0 failures, errors or skips. IDE compilation reported no problems. The intentionally failing `QA-0002` reproduction was excluded; this was not full-reactor or packaged acceptance verification.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed.

## Procurement entity-isolation checkpoint — 2026-12-12

- Reviewed source snapshot `1f73bc2fcc90573011e73e54708218ec50d102b2`; passing test-only commit `90d2fb0` adds `ProcurementQaEntityIsolationTest.purchaseOrderRejectsSupplierAndSkuFromAnotherEntityWithoutPersistence`.
- Rule and contract: `specs/07-procurement.md` § Business invariants and mandatory tests requires entity isolation and checking persisted side effects; `docs/business-rules.md` PC-001 requires selected-entity access and PC-002 requires same-entity supplier eligibility. The test creates separate legal entities with real CRM suppliers and active Catalog SKUs, then tries a foreign supplier with a local SKU and a foreign SKU with a local supplier.
- Expected and observed: both invalid purchase-order commands throw `IllegalArgumentException`; entity 1 purchase-order, purchase-order-line and ORDER-history counts remain unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-procurement -am -Dtest=ProcurementQaEntityIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1 test with 0 failures, errors or skips. IDE compilation reported no problems. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-procurement -am verify` completed successfully across eight modules; the output reported 18 Procurement tests and 4 Foundation tests with no failures or errors, while intermediate module test totals were truncated. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Procurement remains PARTIAL.

## Treasury same-currency transfer checkpoint — 2026-12-12

- Reviewed source snapshot `cdfbef63b319c4534b5c09179186686308833931`; test-only commit `8afebe9b1b289005af7ff0c00ca071dde4ddda89` adds `TreasuryQaSameCurrencyTransferTest.sameCurrencyTransferConservesBalancesAcrossIdenticalAndConflictingRetries`.
- Rule and contract: `specs/13-treasury.md` § Transfers and `TreasuryService.createTransfer` state that same-currency transfers require equal amounts and equal functional amounts, move the bank book balances, and do not post to the GL.
- The public-service test seeds EUR 125.40 and EUR 40.10 bank balances, transfers EUR 25.25, and independently expects EUR 100.15 and EUR 65.35 afterward with the combined EUR 165.50 conserved. An identical source-key retry returns the original transfer ID; a conflicting amount is rejected. The reloaded transfer has no FX journal and the public trial balance is unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-treasury -am -Dtest=TreasuryQaSameCurrencyTransferTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-treasury -am verify` passed the 15-module focused dependency reactor; Treasury reported 17 tests, 0 failures/errors/skips. This was not a clean full-reactor or packaged acceptance run. The first targeted attempt stopped in setup because the test used unrecognized persona IDs; switching to the established `admin`/`viewer` fixture resolved it before assertions, with no product failure.
- QA added only a separate test class; no Treasury implementation, schema, API, POM or coverage gate changed. Treasury review remains PARTIAL.

## CRM cross-entity merge checkpoint — 2026-12-12

- Reviewed committed CRM source snapshot `6103a86f6edfef7fd644a348447f4799b7d84a4b`; test-only commit `6b4d144fdc013072bd84dd29184638fee76cadea` adds `CrmQaCrossEntityMergeIsolationTest.crossEntityMergeRejectsWithoutMovingReferencesOrWritingHistory`.
- Rule and contract: `specs/02-crm.md` § Business invariants requires merge of same-entity accounts and preservation of references. The regression creates distinct source and target entities, attaches a child, contact, address, opportunity, activity and note to the source, then attempts a merge to the foreign target.
- Expected and observed: the merge is rejected with `IllegalArgumentException`; neither account is marked merged, the source child and related records remain attached, no merge history is added, and the platform audit count is unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-crm -am -Dtest=CrmQaCrossEntityMergeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-crm -am verify` passed all four reactor modules and 21 tests (17 CRM, 4 Foundation), with 0 failures, errors or skips. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. CRM remains PARTIAL.

## Catalog cross-entity relationship checkpoint — 2026-12-12

- Reviewed committed Catalog source snapshot `1d0bc86363dca0880dd4a5a0d9ca6b8219f03d18`; test-only commit `932c0c61b4f62cfb88c0ca1b6880f339a070fee1` adds `CatalogQaCrossEntityRelationshipIsolationTest.crossEntitySkuReferencesAreRejectedWithoutRelationshipOrAuditWrites`.
- Rule and contract: `docs/business-rules.md` CAT-001 requires entity-scoped reads and writes, CAT-008 requires same-entity relationship SKUs, and CAT-013 requires rejection of cross-entity detail references. The test creates valid SKUs in separate legal entities, then tries to read and compare the foreign SKU and add a local-to-foreign bundle relationship.
- Expected and observed: each cross-entity operation throws `IllegalArgumentException`; neither entity has a relationship afterward, and the audit count is unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-catalog -am -Dtest=CatalogQaCrossEntityRelationshipIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-catalog -am verify` passed 18 tests across four reactor modules (4 Foundation, 0 Platform, 14 Catalog), with 0 failures, errors or skips. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Catalog remains PARTIAL.

## Payables proposal retry checkpoint — 2026-12-12

- Reviewed source snapshot `f2382269aadcb5656a9a85ef3f14d1228908b425`; test-only commit `28103e1f46ad0c8bc934e91363c082278c3afce7` adds `PayablesQaProposalExecutionRetryTest.executingTheSameProposalTwiceDoesNotDuplicatePaymentOrPosting`.
- Rule and contract: `specs/12-payables.md` § Business invariants and mandatory tests requires that repeated batch execution does not create duplicate postings. The test creates a posted EUR 48.00 invoice from a received EUR 40.00 purchase order with 20% VAT, executes its payment proposal, and then retries the same proposal and payment keys.
- Expected and observed: the second execution is rejected with `IllegalArgumentException`; exactly one payment remains, the invoice and supplier balances remain EUR 0.00, the proposal stays EXECUTED, and the trial balance is identical to its post-first-execution snapshot. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-payables -am -Dtest=PayablesQaProposalExecutionRetryTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-payables -am verify` passed all 10 reactor modules and 33 Payables tests, with 0 failures, errors or skips. IDE compilation reported no problems. The first targeted attempt stopped in fixture setup because its accrual journal reference exceeded Accounting's 20-character limit; the test reference was corrected before the successful run, so no product failure was observed.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Payables remains PARTIAL; matching, credits, expenses, aging, statements and broader cross-module behavior remain to review.

## Receivables leap-day statement checkpoint — 2026-12-12

- Reviewed committed source snapshot `abae6a79c093a78b5019d7199740f0482eafa8b3`; test-only commit `8f6ca92ea7ba61e060abe16bcc4185eff9da895f` adds `ReceivablesQaStatementLeapDayRangeTest.statementUsesInclusiveLeapDayBoundsAndIndependentRunningBalances`.
- Rule and contract: `specs/11-receivables.md` lists customer statements as a functional requirement and requires exact monetary outputs and boundary tests. The test posts a EUR 120.00 invoice on February 28, 2032, a second EUR 120.00 invoice on March 1, and allocates EUR 70.00 on February 29; it queries a statement whose start and end are both leap day.
- Expected and observed: opening balance EUR 120.00, one in-range EUR 70.00 payment credit, running/closing balance EUR 50.00; the March 1 invoice is excluded. The as-of leap-day Accounts Receivable trial balance also reports EUR 50.00. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-receivables -am -Dtest=ReceivablesQaStatementLeapDayRangeTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-receivables -am verify` passed all 12 reactor modules and 22 Receivables tests with 0 failures, errors or skips. IDE compilation and `git diff --check` passed. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Receivables remains PARTIAL pending broader module and cross-module review.

## Assets concurrent depreciation retry checkpoint — 2026-12-12

- Reviewed committed source snapshot `a4522f24de91efedbef827c8bf6d9c8636b3cb45`; test-only commit `a50e458f7652c7a4749fe5551b10fdb051317493` adds `AssetsQaConcurrentDepreciationIdempotencyTest.concurrentSameKeyRequestsReturnOnePreviewWithoutDuplicateHistory`.
- Rule and contract: `specs/19-assets.md` § Business invariants and mandatory tests requires duplicate run prevention; `erp-assets/README.md` AST-003 specifies idempotency by exact key/asset/period. Two workers release together and request the same asset's January 2028 depreciation preview using the same key.
- Expected and observed: both callers receive the same persisted preview ID and values; the full-month straight-line calculation independently expects EUR 75.00 depreciation and EUR 925.00 closing carrying value. Exactly one depreciation preview and one `DEPRECIATION_PREVIEW_CREATED` history row persist. No defect was observed. Fixed-asset ledger posting remains an explicitly documented unavailable workflow, not a QA finding.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-assets -am -Dtest=AssetsQaConcurrentDepreciationIdempotencyTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-assets -am verify` passed all six reactor modules and all 9 Assets tests, with 0 failures, errors or skips. IDE compilation and `git diff --check` passed. `JdbcAssetService` coverage from the focused report was 668/688 lines (97.1%) and 327/376 branches (87.0%), meeting both 90%/85% service targets. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Assets remains PARTIAL pending broader module and cross-module review.

## Risk inverse-FX conversion checkpoint — 2026-12-12

- Reviewed committed source snapshot `0a671bb385a04d6299a65eb0fcf15bc221c6f6d6`; test-only commit `c10ec150a8e46ee2a60e7b5680e1731caa07598b` adds `RiskQaInverseFxConversionTest.usesLatestEligibleInverseQuoteForExposureAndFxSensitivity`.
- Rule and contract: `specs/22-risk.md` requires currency normalization and explicit handling of missing inputs; `erp-risk/README.md` documents pricing FX observations as-of `<= date`, with inverse fallback. The test posts a USD 120.00 receivable in EUR-functional entity 1 and publishes only inverse quotes eligible for the requested 2023-06-01 as-of, plus a future quote one day later.
- Expected and observed: EUR/USD 0.800000 means USD 120.00 converts by reciprocal to EUR 150.00; the future 0.500000 quote is ignored. A 10% shock produces EUR 15.00 sensitivity. Both public exposure and sensitivity reads report no missing FX. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am -Dtest=RiskQaInverseFxConversionTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am verify` passed all 16 reactor modules and 17 Risk tests, with 0 failures, errors or skips. IDE compilation reported no problems. `JdbcRiskService` measured 750/799 lines (93.9%) and 283/330 branches (85.8%); the module service exceeds the 90%/85% targets. This was not a full-reactor or packaged acceptance run.
- QA added only the separate test class using public Pricing, Receivables and Risk APIs; no application implementation, schema, shared API, POM or coverage gate changed. Risk remains PARTIAL pending broader scenario and integration review.

## Subscriptions leap-year billing checkpoint — 2026-12-12

- Reviewed committed source snapshot `690631722b54810744e162b7b7f0777fc0dc87b9`; test-only commit `be8a9efc939949b1f760b73d0517f5a856b3aa62` adds `SubscriptionsQaLeapYearBillingAnchorTest.januaryEndContractClampsLeapMonthThenResumesOriginalBillingDay`.
- Rule and contract: `specs/21-subscriptions.md` and the `SubscriptionService` billing-cycle contract require month-end clamping while retaining the original billing-day anchor. The test starts an annual calendar fixture at January 31, 2024 and advances a fixed clock through May 31.
- Expected and observed: four monthly EUR 31.00 previews cover January 31–February 28 (due February 29), February 29–March 30 (due March 31), March 31–April 29 (due April 30), and April 30–May 30 (due May 31); the next date advances to June 30. Repeating catch-up through May 31 returns zero and retains the same four preview IDs. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-subscriptions -am -Dtest=SubscriptionsQaLeapYearBillingAnchorTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-subscriptions -am verify` passed all five reactor modules and 27 tests (Foundation 4, CRM 17, Subscriptions 6; Platform had no tests), with 0 failures, errors or skips. IDE compilation reported no problems. `JdbcSubscriptionService` coverage was 401/403 lines (99.5%) and 158/176 branches (89.8%). This was not a full-reactor or packaged acceptance run.
- A packaged subscription acceptance attempt using `DistributionIT.subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices` earlier failed before its application assertions because the server process exited before its HTTP readiness check. Three retries had the same outcome, and temporary server logs were not retained; the cause remains unclassified. The subsequent full root `verify` passed all 13 packaged tests, including this scenario, so this filtered-run anomaly is superseded and is not an active blocker.
- QA added only the separate test class; no application implementation, schema, shared API, POM or coverage gate changed. Subscriptions remains PARTIAL pending broader module and cross-module review; packaged acceptance passed in the full root run.

## Quality single-unit census checkpoint — 2026-12-12

- Reviewed committed source snapshot `efcf4dfe5f4949a19d86970394b6af3e6f3537f9`; test-only commit `e6bf04480f345313982289b4ae0a48b3ceddad66` adds `QualityQaSingleUnitCensusBoundaryTest.oneUnitLotTightensAcceptanceToZeroAndRejectsFirstDefect`.
- Rule and contract: `specs/15-quality.md` and `erp-quality/README.md` QLT-SAMPLE-01–03 require effective sample size `min(lot, policy)`, acceptance `min(policy acceptance, effective sample - 1)` for full-census lots, and rejection when the effective rejection threshold is reached. The new separate test uses a one-unit lot and policy `(5, 1, 3)`.
- Expected and observed: effective sample size is one; zero defects at completion are acceptable, while the first defect reaches the clamped rejection threshold and rejects. A zero-observation input remains IN_PROGRESS. No defect was observed. The test only covers the documented sample calculation; `SAMPLE_ACCEPTABLE` does not release inventory.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -f erp-quality/pom.xml -Dtest=QualityQaSingleUnitCensusBoundaryTest test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -f erp-quality/pom.xml verify` passed 12 tests with 0 failures, errors or skips. IDE compilation reported no problems. JaCoCo measured 168/168 lines (100%) and 135/146 branches (92.5%). The root-reactor attempt `./mvnw -B -pl erp-quality -am ... test` could not select the module because `erp-quality` is not registered in the root POM; standalone verification is not reactor validation.
- QA added only the separate test class; no root POM, app wiring, application implementation, schema, API or coverage gate changed. Quality remains PARTIAL; missing quarantine/release and genealogy integrations are documented blockers, not QA findings.

## Full reactor and unregistered-module verification — 2026-12-12

- On branch source revision `367b80c8ed5c0364bbb3985cf71852d9214c6e18`, `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B verify` passed the full 24-project root reactor. All registered modules succeeded; packaged acceptance reported 13/13 `DistributionIT` tests and `erp-app` reported 61/61 tests, with no failures or errors. This was `verify`, not a clean build.
- The root reactor includes Foundation, Platform, CRM, Catalog, Pricing, Projects, Accounting, Workforce, Assets, Inventory, Procurement, Quotations, Sales, Fulfillment, Subscriptions, Receivables, Payables, Treasury, Risk, Storefront, Demo Data, App and Acceptance Tests.
- The three additional module directories excluded from the root POM were verified separately against isolated module-local Maven repositories. `erp-quality/pom.xml verify` passed 12 tests; `erp-service/pom.xml verify` passed 41 tests after installing its current 10-module dependency reactor into `erp-service/target/qa-m2-repo`; `erp-manufacturing/pom.xml verify` passed 71 tests after installing the current Foundation/Platform/Catalog dependencies into `erp-manufacturing/target/qa-m2-repo`. All three builds exited successfully; standalone results are not root-reactor validation.
- A prior filtered packaged attempt at `DistributionIT.subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices` failed before assertions when the app process exited before HTTP readiness. The complete root `verify` subsequently passed all 13 `DistributionIT` tests, including the subscription flow; the filtered-run cause is unknown and is no longer an acceptance blocker. Temporary startup logs were not retained.
- QA did not change root POM registration or application wiring. Core owns registering Manufacturing, Service and Quality if they are intended to participate in the canonical reactor/application.

## Projects cross-entity customer checkpoint — 2026-12-12

- Reviewed source snapshot `6e60f0ba6a68d037d288b69ea890c6657d565719`; passing test-only commit `21d67aea1a969aed0f0ffb0e006dfb355c1aba64` adds `ProjectsQaCrossEntityCustomerIsolationTest.projectCannotBeCreatedWithCustomerFromAnotherEntity`.
- Rule and contract: `specs/17-projects.md` § Business invariants and mandatory tests requires entity isolation and persisted-side-effect checks. The test creates a customer in a second legal entity, attempts to create a project under the first entity using that customer, and checks both project searches and Platform audit history.
- Expected and observed: project creation is rejected with `IllegalArgumentException`; neither entity can find a project with the attempted reference, and the audit count is unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-projects -am -Dtest=ProjectsQaCrossEntityCustomerIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1. Focused `erp-projects -am verify` passed all seven modules and 22 Projects tests with 0 failures, errors or skips. Full `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B verify` passed all 24 reactor projects, 13/13 packaged `DistributionIT` tests and 61/61 App tests; the new Projects test was included in this full run. This was not a clean build.
- QA added only the separate test class; no Projects implementation, schema, shared API, POM or coverage gate changed. Projects remains PARTIAL pending broader module and cross-module review.

## Workforce concurrent payroll retry checkpoint — 2026-12-12

- Reviewed Workforce source snapshot `b02e155a558e03b9f4ad651ef953cffc0f4c0db8`; deliberate failing test-only commit `5b6b87fa4b75a567d5f002c769c0d5fd929bd4d2` adds `WorkforceQaConcurrentPayrollIdempotencyTest.concurrentRequestsWithSameKeyReturnTheSamePayrollRun`.
- Rule and contract: `specs/00-architecture.md` § Common contracts requires idempotent repeated commands and concurrent request tests; `WorkforceService.generatePayrollPreview` documents an exact period replay key, and `erp-workforce/README.md` WF-007 allows one active preview per entity/period. Eight entity-period pairs receive two identical requests released concurrently.
- Expected and observed: both callers for each pair should return the same `WorkforcePayrollRun`. In two targeted runs, 4/8 and 2/8 pairs respectively had one caller rejected with `IllegalStateException: A payroll preview already locks this entity pay period.` Each pair retained exactly one draft run and one line; audit/history effects remained one-run-only, so no duplicate payroll was produced. The defect is in retry reliability, not duplicate financial effects.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-workforce -am -Dtest=WorkforceQaConcurrentPayrollIdempotencyTest -Dsurefire.failIfNoSpecifiedTests=false test` failed twice for the expected retry assertion (each run: 1 test, 1 failure, 0 errors/skips); failures were recorded after valid fixtures and successful first preview creation. Existing `WorkforceServiceTest` passed all 20 tests in focused `erp-workforce -am verify` with 0 failures, errors or skips. The full root `verify` had passed before this test-only commit; the QA branch is deliberately non-green until the owner fix is verified.
- Confirmed finding `QA-0003`: Medium severity, Workforce owner, OPEN. `JdbcWorkforceService.generatePayrollPreview` checks the key before `lockPayrollPeriod`; when a concurrent request owns the lock, it throws instead of rechecking the key and returning the run. No application code was changed. The simulated preview does not create a journal or payment.

## Storefront cross-entity checkout checkpoint — 2026-12-12

- Reviewed source snapshot `42d70cf7935059f734d07a1c6eee4fc7e9f66684`; passing test-only commit `4561a40a5a1f5d75e052f77da323ab614e08d9f1` adds `StorefrontQaCrossEntityCustomerIsolationTest.checkoutRejectsForeignCustomerWithoutPersistingOrChangingCartAndStock`.
- Rule and contract: `specs/21-storefront.md` § Business invariants and mandatory tests requires customer ownership, entity isolation, and checking persisted side effects. The test prepares a valid published B2C SKU, active EUR price book, tax/shipping rules, and three units of stock, then attempts checkout in one entity using a CRM customer owned by another.
- Expected and observed: checkout is rejected with `IllegalArgumentException`; no checkout appears in entity-scoped search, the cart retains quantity 2, available stock remains 3, and Platform audit count is unchanged. No defect was observed.
- Verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-storefront -am -Dtest=StorefrontQaCrossEntityCustomerIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-storefront -am verify` passed all eight reactor modules and six Storefront tests with 0 failures, errors or skips. IDE compilation and `git diff --check` passed. This was focused verification only; the most recent full root run predates the deliberate failing Workforce reproduction.
- QA added only the separate Storefront test; no application implementation, schema, shared API, POM or coverage gate changed. Storefront remains PARTIAL; packaged spec-26 coverage gaps remain recorded separately.

## Findings and assistance

- Confirmed findings: 4 (`QA-0001` Treasury VERIFIED, `QA-0002` Accounting VERIFIED, `QA-0003` Workforce OPEN, `QA-0004` Platform OPEN); suspected defects: 0. Passing QA test commits `909de54`, `e09c425`, `d83b824`, `78fe12d`, `d232f12`, `3a978fc`, `eca20df`, `e93b7b6`, `90d2fb0`, `8afebe9`, `6b4d144`, `932c0c6`, `28103e1`, `8f6ca92`, `a50e458`, `c10ec15`, `be8a9ef`, `e6bf044`, `21d67ae` and `4561a40` add Fulfillment parcel-boundary, Accounting entity-isolation, Inventory issue-rollback, Accounting closed-period reversal rollback, consolidation half-cent rounding, scale-equivalent idempotency, Pricing volume-tier boundary, Accounting leap-day reporting, Procurement entity-isolation, Treasury same-currency conservation/retry, CRM cross-entity merge isolation, Catalog cross-entity relationship isolation, Payables duplicate-proposal-execution, Receivables leap-day statement, Assets concurrent-depreciation idempotency, Risk inverse-FX conversion, Subscriptions leap-year billing, Quality one-unit census, Projects customer entity isolation and Storefront customer entity isolation coverage. Intentional failing reproduction commits `5b6b87f` and `35cc305` contain only the Workforce and Platform entity-isolation reproductions; preserve them with or after owner fixes, not as green release candidates. Treasury and Accounting regression commits `1b70af4` and `00743fd` each failed against their original baseline and now pass with fixes at `2d5349b` and `e61a34d`.
- Owner follow-up: Treasury fix and independent verification are complete. Integration should publish/maintain `docs/acceptance-matrix.md` using the independent crosswalk above and reconcile the stale Fulfillment backlog entry in `docs/implementation-status.md`; QA did not edit either Integration-owned artifact. The packaged coverage gate still does not enforce the business-logic targets for every functional module.

## Outstanding specification ambiguity

- QT-010 rounds each proportional conversion allocation independently. For an accepted gross of EUR 1.00 split into three equal one-unit conversions, each allocation is EUR 0.33 and the cumulative preview is EUR 0.99; the specification does not say how the remaining cent should be handled. The regression test follows the stated per-conversion HALF_UP formula. Clarify whether the residual is intentionally left unallocated or assigned to a conversion; this is not filed as a defect because conversions are eligibility previews and the cumulative rule is unspecified.

## Next task

Notify the Workforce owner of `QA-0003` and independently rerun the reproduction and Workforce suite against the fix SHA. Full root verification was green before the deliberate failure commit; this QA branch is not a green release candidate until `QA-0003` is fixed and verified. Continue broad review in other ready modules, coordinate the spec-26 crosswalk with Integration, and ask the owner to clarify QT-010. Manufacturing, Service and Quality remain outside root-reactor verification; no implementation or coverage-gate changes were made.