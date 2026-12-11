# QA Progress

AI-generated QA checkpoint maintained by Junie Lite. Last updated: 2026-12-11.

## Review snapshot

- Application revision reviewed: `6c8680e3776b35ea2ff59ea6b056aecb6e276217` on branch `feature/junie-qa`.
- Initial project guidance, README, architecture/business specifications, implementation status and module availability were reviewed; detailed module review is still in progress.
- No confirmed or suspected behavioral defects in the four sampled modules; specification ambiguities have not yet been cataloged.

## Modules

- Initial behavioral review and targeted test additions: Accounting, Pricing, Catalog and Inventory. These reviews are partial, not claims of exhaustive module verification.
- Foundation and Platform were read for dependency/integration context but still need focused specification-to-test review.
- Awaiting focused review: CRM, Procurement, Quotations, Sales, application/acceptance coverage, remaining modules and cross-module workflows. Further review also remains for the four modules already sampled.

## Regression tests and execution

- Added passing tests: `AccountingServiceTest.journalAmountsRespectMaximumDecimalPrecision`, `PricingServiceTest.exclusiveTaxRoundsHalfCentUp`, `CatalogServiceTest.masterDataAndUnitConversion`, and `InventoryServiceTest.partialFifoIssuesConserveRoundedLayerValue`.
- Focused service results: Accounting 9, Pricing 9, Catalog 10 and Inventory 7 tests; 35 total, with 0 failures, 0 errors and 0 skips.
- `./mvnw -B -q verify`: passed; 136 total Surefire/Failsafe tests, including 10 packaged acceptance tests, with 0 failures and 0 skips.

## Coverage checkpoint

Latest module JaCoCo service-class reports after `verify`:

| Module | Line coverage | Branch coverage | Target status |
| --- | ---: | ---: | --- |
| Accounting | 527/561 (93.9%) | 208/292 (71.2%) | Line meets 90%; branch below 85% |
| Pricing | 693/710 (97.6%) | 278/322 (86.3%) | Meets both targets |
| Catalog | 693/722 (96.0%) | 300/352 (85.2%) | Meets both targets |
| Inventory | 941/1088 (86.5%) | 263/459 (57.3%) | Below both targets |

These are module service-class results, not a whole-project aggregate. The
aggregate report at `erp-acceptance-tests/target/site/jacoco-aggregate/`
contains app, Platform and Foundation project classes but not all functional
modules; their standalone module reports were used above. Maven ran on local
Java `27.0.1.1`, not the project Java 25 target. JaCoCo `0.8.14` logged class
instrumentation errors for Java 27 JDK classes; tests and verification still
passed, but coverage should be rechecked under Java 25 before using it as a
release measurement.

## Findings and assistance

- Confirmed defects: 0. Suspected defects: 0. No failing regression tests remain.
- No developer fix is currently required. A Java 25 runtime is needed to remove the JaCoCo/runtime mismatch and validate comparable coverage results.

## Next task

Complete focused Foundation and Platform reviews, then continue Accounting branch coverage and proceed to CRM in the requested module priority order. Keep passing improvements and any future known-failing defect regressions in separate commits.