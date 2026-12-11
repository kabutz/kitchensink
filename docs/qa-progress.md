# QA Progress

AI-generated QA checkpoint maintained by Junie Lite. Last updated: 2026-12-11.

## Review snapshot

- Application source revision reviewed: `6c8680e3776b35ea2ff59ea6b056aecb6e276217`; subsequent commits in `feature/junie-qa` contain QA tests and documentation only, not implementation changes.
- Initial project guidance, README, architecture/business specifications, implementation status and module availability were reviewed; detailed module review is still in progress.
- Baseline at the reviewed revision: 132 Surefire/Failsafe tests. The aggregate JaCoCo report covers app, Platform and Foundation only (1403/1453 lines, 648/723 branches: 96.6%/89.6%); functional-module reports are tracked separately below and in `docs/implementation-status.md`.
- No confirmed or suspected behavioral defects in the nine sampled modules; one specification ambiguity (QT-010) is recorded below.

## Modules

- Initial behavioral review and targeted test additions: Accounting, Pricing, Catalog, Inventory, Platform, CRM, Procurement, Quotations and Sales. These reviews are partial, not claims of exhaustive module verification.
- Foundation's `Actor` contract was inspected; platform/application tests exercise its role values. No module-local Foundation tests exist, and no separate Foundation business behavior has been identified.
- Platform's 57 documented rules were mapped to application database, concurrency, web and packaged tests. The service is already above both coverage targets; focused review may still reveal additional gaps.
- CRM's 17 documented rules were mapped to service/database, workflow, MVC and packaged tests; the merge consent/credit invariant gained a complementary test case.
- Procurement's 15 documented rules were mapped to service/database, MVC and packaged tests. The approval-limit test now distinguishes latest effective FX from older/future rates and checks exactly-at-limit and one-cent-over order decisions.
- Quotations' 11 documented rules were mapped to service/database, MVC and packaged tests. Added explicit gross-allocation rounding and zero-net percentage boundaries; replaced the system-date fixture with a fixed test clock.
- Sales' 11 documented rules were mapped to service, concurrency, MVC and packaged tests. The service tests now reject over-invoicing through a new source key and check half-cent commission rounding.
- Awaiting focused review: app/acceptance integration coverage, remaining infrastructure behavior and cross-module workflows. Further review also remains for the nine modules already sampled.

## Regression tests and execution

- Coverage additions: new tests `AccountingServiceTest.journalAmountsRespectMaximumDecimalPrecision`, `PricingServiceTest.exclusiveTaxRoundsHalfCentUp`, `InventoryServiceTest.partialFifoIssuesConserveRoundedLayerValue`, `DatabaseTest.numberSeriesAllocatesFinalLegalValueBeforeExhaustion`, `CrmServiceTest.mergeUsesRestrictiveConsentAndPreservesTargetCredit`, `QuotationServiceTest.partialConversionGrossAmountsRoundHalfUpPerConversion`, `QuotationServiceTest.zeroNetAlternativeUsesDefinedPercentageBoundaries`, and `SalesConcurrencyTest.concurrentReservationsCannotExceedOrderOrAvailableStock`; `CatalogServiceTest.masterDataAndUnitConversion` gained a half-quantum rounding assertion, existing Procurement test `approvalLimitsFxAndAccessBoundaries` now covers FX-date and approval thresholds, and existing Sales tests `reservationFulfillmentBillingAndCancellationReconcile` and `negotiatedPriceAmendmentCommissionAndValidation` now cover fresh-key billable limits and half-cent commissions. Quotation date-sensitive service tests now use a fixed clock.
- Focused results: Accounting 9, Pricing 9, Catalog 10, Inventory 7, Platform boundary 1, CRM 16, Procurement 7 service and 3 controller, Quotations 7 service and 2 controller, Sales 6 service, 2 concurrency and 1 controller; all 80 module-specific executions passed with 0 failures, errors or skips. Initial Procurement and Quotation runs exposed test-fixture ordering/clock/book-state issues; those were corrected, with no known failing tests remaining.
- Final `./mvnw -B -q verify`: passed with 140 Surefire/Failsafe tests (130 Surefire and 10 packaged acceptance tests), 0 failures, 0 errors and 0 skips.

## Coverage checkpoint

Latest module JaCoCo service-class reports after `verify`:

| Module | Line coverage | Branch coverage | Target status |
| --- | ---: | ---: | --- |
| Accounting | 527/561 (93.9%) | 208/292 (71.2%) | Line meets 90%; branch below 85% |
| Pricing | 693/710 (97.6%) | 278/322 (86.3%) | Meets both targets |
| Catalog | 693/722 (96.0%) | 300/352 (85.2%) | Meets both targets |
| Inventory | 941/1088 (86.5%) | 263/459 (57.3%) | Below both targets |
| Platform | 764/765 (99.9%) | 568/601 (94.5%) | Meets both targets |
| CRM services combined | 879/899 (97.8%) | 334/378 (88.4%) | Meets both targets |
| Procurement service | 881/966 (91.2%) | 224/371 (60.4%) | Line meets 90%; branch below 85% |
| Quotations service | 453/491 (92.3%) | 153/224 (68.3%) | Line meets 90%; branch below 85% |
| Sales service | 736/803 (91.7%) | 249/384 (64.8%) | Line meets 90%; branch below 85% |

These are module service-class results, not a whole-project aggregate. The
aggregate report at `erp-acceptance-tests/target/site/jacoco-aggregate/`
contains app, Platform and Foundation project classes but not all functional
modules; their standalone module reports were used above. Maven ran on local
Java `27.0.1.1`, not the project Java 25 target. JaCoCo `0.8.14` logged class
instrumentation errors for Java 27 JDK classes; tests and verification still
passed, but coverage should be rechecked under Java 25 before using it as a
release measurement.

The packaged `DistributionIT.verifyCoverage` gate asserts 80% line/70% branch
overall, with 90%/85% checks for Platform, CRM, Catalog service and Pricing
service. Accounting and Sales are included only in the aggregate check; the
explicit analyzer omits Inventory, Procurement and Quotations. Consequently,
the packaged gate does not enforce the stated 90%/85% business-logic targets
across every functional module. This QA pass did not change the acceptance test
or Maven coverage configuration.

## Findings and assistance

- Confirmed defects: 0. Suspected defects: 0. No failing regression tests remain.
- Owner follow-up: provide a Java 25 runtime for a trustworthy coverage rerun and decide whether the packaged coverage gate should measure all business modules. QA did not change application code or build/coverage infrastructure.

## Outstanding specification ambiguity

- QT-010 rounds each proportional conversion allocation independently. For an accepted gross of EUR 1.00 split into three equal one-unit conversions, each allocation is EUR 0.33 and the cumulative preview is EUR 0.99; the specification does not say how the remaining cent should be handled. The regression test follows the stated per-conversion HALF_UP formula. Clarify whether the residual is intentionally left unallocated or assigned to a conversion; this is not filed as a defect because conversions are eligibility previews and the cumulative rule is unspecified.

## Next task

Continue strengthening Accounting, Inventory, Procurement, Quotations and Sales branch coverage; review remaining app/acceptance integration paths. Ask the owner to clarify QT-010, recheck coverage under Java 25, and coordinate any broader coverage-gate changes.