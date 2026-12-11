# QA Progress

AI-generated QA checkpoint maintained by Junie Lite. Last updated: 2026-12-11.

## Review snapshot

- Latest QA test baseline: `be318ad86e8436e3c22cfb86d0e01a62cb78bdf2`; Inventory service implementation: `8e6cb5969727557c05f04ee499968d0cfa90e5ff`. Earlier Accounting and Fulfillment implementation commits are `cb68ef9f2c96371269805aec4f92b89fb4fe245f` and `16edff5a74faaed8de5af7254879f4acc808d6e3`. QA changes remain test/report-only.
- Architecture, Accounting, Inventory, Fulfillment and end-to-end specifications, Copilot instructions, implementation status and module availability were reviewed; behavioral QA remains partial, not exhaustive.
- Pre-continuation clean Java 25 reactor baseline: 156 tests (145 Surefire, 11 Failsafe), 0 failures, 0 errors and 0 skips across 14 modules. Its aggregate JaCoCo report covers app, Platform and Foundation only (1433/1492 lines, 675/777 branches); functional-module service reports are tracked separately below.
- No confirmed or suspected behavioral defects in the reviewed modules; one specification ambiguity (QT-010) remains recorded below.

## Modules

- Foundation: PARTIAL — the `Actor` contract was inspected and exercised through app/platform tests; no module-local Foundation tests exist.
- Platform: PARTIAL — 57 documented rules were mapped to app database, concurrency, web and packaged tests; focused review may still reveal gaps.
- Accounting: PARTIAL — prior financial boundary tests plus the independent mixed-entity journal rejection test pass; broad ledger and multi-entity behavior review remains incomplete.
- Inventory: PARTIAL — prior FIFO, cost, concurrency and lifecycle coverage plus the independent multi-line issue rollback test pass; other boundary and cross-module cases remain unreviewed.
- Pricing, Catalog and CRM: PARTIAL — prior independent boundary tests and rule mapping remain useful; they are not exhaustive reviews.
- Procurement, Quotations and Sales: PARTIAL — service, MVC and packaged paths were reviewed and enhanced; broader cross-module verification remains.
- Fulfillment: PARTIAL — existing service/controller suite plus new split-parcel conservation test passed; broader lifecycle and cross-module review remains.
- App/acceptance: PARTIAL — clean reactor and all 11 `DistributionIT` tests passed; the independent spec-26 scenario audit is not complete.

## Regression tests and execution

- Coverage additions: new tests `AccountingServiceTest.journalAmountsRespectMaximumDecimalPrecision`, `AccountingQaEntityIsolationTest.journalCannotUseAnotherEntityAccount`, `InventoryQaIssueRollbackTest.failedMultiSkuIssueLeavesBalancesLayersAndMovementsUnchanged`, `PricingServiceTest.exclusiveTaxRoundsHalfCentUp`, `InventoryServiceTest.partialFifoIssuesConserveRoundedLayerValue`, `DatabaseTest.numberSeriesAllocatesFinalLegalValueBeforeExhaustion`, `CrmServiceTest.mergeUsesRestrictiveConsentAndPreservesTargetCredit`, `QuotationServiceTest.partialConversionGrossAmountsRoundHalfUpPerConversion`, `QuotationServiceTest.zeroNetAlternativeUsesDefinedPercentageBoundaries`, and `SalesConcurrencyTest.concurrentReservationsCannotExceedOrderOrAvailableStock`; `CatalogServiceTest.masterDataAndUnitConversion` gained a half-quantum rounding assertion, existing Procurement test `approvalLimitsFxAndAccessBoundaries` now covers FX-date and approval thresholds, and existing Sales tests `reservationFulfillmentBillingAndCancellationReconcile` and `negotiatedPriceAmendmentCommissionAndValidation` now cover fresh-key billable limits and half-cent commissions. Quotation date-sensitive service tests now use a fixed clock. Fulfillment adds the separately named `FulfillmentQaPackingBoundaryTest.splitParcelsCannotExceedPickedQuantityByOneMicroUnit`, which verifies split allocation, the one-micro-unit overage rejection reason, and persisted quantity after rejection. The Accounting QA test rejects a balanced journal with one account from a different legal entity and confirms no journal or line rows were persisted. The Inventory QA test proves a shortage on a later issue line leaves the earlier SKU's persisted balance, FIFO quantity/value and movement records unchanged.
- Prior focused results: Accounting 9, Pricing 9, Catalog 10, Inventory 7, Platform boundary 1, CRM 16, Procurement 7 service and 3 controller, Quotations 7 service and 2 controller, Sales 6 service, 2 concurrency and 1 controller; all 80 earlier module-specific executions passed with 0 failures, errors or skips. The additional Accounting QA test passed on its own and in the 11-test Accounting reactor verification. Initial Procurement and Quotation runs exposed test-fixture ordering/clock/book-state issues; those were corrected, with no known failing tests remaining.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-fulfillment -am -Dtest=FulfillmentQaPackingBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaEntityIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Accounting reactor verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` passed; 11 Accounting tests, 0 failures/errors/skips, with Foundation and Platform prerequisites built.
- Targeted test: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am -Dtest=InventoryQaIssueRollbackTest -Dsurefire.failIfNoSpecifiedTests=false test` passed (1 test, 0 failures/errors/skips).
- Inventory reactor verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am verify` passed across the parent, Foundation, Platform, Catalog and Inventory modules; 32 tests, 0 failures/errors/skips (4 Foundation, 12 Catalog, 16 Inventory).
- Pre-continuation clean full verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` passed across 14 modules with 145 Surefire and 11 Failsafe tests (156 total), 0 failures, 0 errors and 0 skips. It predates the new Accounting QA test; a new full-reactor run was not performed.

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

## Findings and assistance

- Confirmed defects: 0. Suspected defects: 0. No failing regression tests remain. Passing QA test commits `909de54`, `e09c425` and `d83b824` add Fulfillment parcel-boundary, Accounting entity-isolation and Inventory issue-rollback cases; report-only changes are pending separately.
- Owner follow-up: Integration should publish/maintain the spec-26 scenario-to-test matrix and reconcile the stale Fulfillment backlog entry in `docs/implementation-status.md`; QA did not edit either Integration-owned artifact. The packaged coverage gate still does not enforce the business-logic targets for every functional module.

## Outstanding specification ambiguity

- QT-010 rounds each proportional conversion allocation independently. For an accepted gross of EUR 1.00 split into three equal one-unit conversions, each allocation is EUR 0.33 and the cumulative preview is EUR 0.99; the specification does not say how the remaining cent should be handled. The regression test follows the stated per-conversion HALF_UP formula. Clarify whether the residual is intentionally left unallocated or assigned to a conversion; this is not filed as a defect because conversions are eligibility previews and the cumulative rule is unspecified.

## Next task

Continue high-risk boundary review, especially Accounting branch coverage; independently review spec-26 scenarios with Integration; ask the owner to clarify QT-010. Inventory remains PARTIAL and its service coverage checkpoint predates this test. No coverage-gate or implementation changes were made.