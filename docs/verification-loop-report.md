<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Verification loop: measurements (KS-INFRA-004, issue #836)

AI-generated educational example. Not production software.

Measured at master `8da8e2ab`, Java 25, offline Maven 3.9.11, one agent container (12 visible CPUs,
JVM limited to 2 processors), no other builds running. Command:
`./mvnw -o -B verify` with timestamped logging. Numbers are environment-dependent.

## Full `verify`

Total **16:06 min** (wall). Result: **BUILD FAILURE** at `erp-acceptance-tests`: 1133 tests in 209 classes run, 1 failure,
`DistributionIT.assetImpairmentApprovalAndDisposalRequireCsrfAndExplicitConfirmation` (line 2653 asserts the disposal
review text "does not post to the ledger", which the page no longer shows). Pre-existing at master; unrelated to
this issue and not changed here.

| Phase (sum over all modules) | Seconds |
| --- | ---: |
| surefire `test` | 555 |
| failsafe `integration-test` | 382 (of which `DistributionIT` 338) |
| `compile` + `testCompile` | 20 |
| jar, JaCoCo report/prepare, enforcer, resources, dependency copy | about 4 |
| javadoc | not part of `verify` |

Per module (seconds, whole module): foundation 2, platform 1.5, crm 10, catalog 10, manufacturing 19, inventory 18,
pricing 10, procurement 17, quality 18, projects 13, accounting 14, quotations 12, sales 10, fulfillment 18,
receivables 18, payables 15, treasury 14, risk 16, reporting 10, workforce 15, assets 14, service 27,
subscriptions 11, workflow 23, storefront 14, **demo-data 195**, app 34, **acceptance-tests 383**.
Almost all of a module's time is surefire; compile is 0.3 to 1.7 s per module.

Slowest test classes (seconds, tests): DistributionIT 338 (22); DemoDataSeedSafetyTest 95 (3); DemoDataLargeProfileTest 38 (1);
DemoDataServiceTest 38 (1); LateMigrationPolicyIT 27 (1); DemoDataStandardProfileTest 22 (1); FulfillmentServiceTest 15 (29);
ServicePartConsumptionServiceTest 11 (15); ExecutablePaymentBatchWorkflowIT 8.6; ProductionRunWorkflowTest 8.1;
ProcurementServiceTest 8.1; InventoryOffPageWebTest 7.8; FinancialDashboardExportWebTest 7.5; QualityServiceTest 6.8;
RiskWebTest 6.4; TreasuryWebTest 6.3; WorkOrderProductionServiceTest 6.2; ReceivablesWebTest 6.1;
QuotationRevisionAcceptanceReplayTest 6.0; SalesControllerTest 5.8; StorefrontWebTest 5.7; PayablesWebTest 5.7;
ManufacturingControllerTest 5.6; ServiceTicketRmaFileAcceptanceTest 5.6; AccountingWebTest 5.4.

Spring contexts started: **178** (per module: crm 4, catalog 3, manufacturing 6, inventory 8, pricing 3, procurement 20,
quality 3, projects 4, accounting 9, quotations 3, sales 3, fulfillment 19, receivables 8, payables 8, treasury 5, risk 4,
reporting 4, workforce 7, assets 8, service 4, subscriptions 9, workflow 9, storefront 7, demo-data 2, app 18).
Flyway ran 232 times, **29.3 s in total, 126 ms on average** (3 % of the run); the application's 53-migration schema
applies in about 0.15 s.

## What the numbers say

* Two tests dominate: `DistributionIT` (36 % of the reactor) and the demo-data module (21 %). Neither is context or
  migration cost; both load or drive a whole application. Demo-data shrinks with PR #837 (Large/Standard loads removed).
* Migration time is about 3 % of the run, and context startup is cheap in-memory; step 3 of the issue (shared contexts,
  `@DirtiesContext` removal, in-memory H2) is **not proven by the measurements** and was not done.
* JaCoCo's agent adds no measurable time to a focused run (10.3 s with, 10.6 s without, erp-assets).
* The saving for focused work is the upstream rebuild and upstream tests of `-am`.

## Focused run for a leaf module (erp-assets, `AssetsServiceTest`, 16 tests)

| Command | Wall time |
| --- | ---: |
| `./mvnw -pl erp-assets -am verify javadoc:javadoc` (45 tests, 6 modules) | 55.9 s |
| `./mvnw -pl erp-assets -am test -Dtest=AssetsServiceTest` | 15.4 s |
| `scripts/test-module.sh erp-assets AssetsServiceTest` (upstream already prepared) | 10.0 s |
| `scripts/test-module.sh --prepare erp-assets AssetsServiceTest` (first run, installs 4 upstream modules) | 12.7 s |

The script is 5.6 times faster than the first command and 1.5 times faster than the focused `-am` command (the
remaining time is Maven startup plus the test itself). It never refuses wrongly: after a change to an upstream
`module-info.java` it exits 3 with instructions, and passes again once the change is reverted.

Parallel reactor builds (`-T`) were not attempted: the 232 Flyway runs and file-H2 test databases have not been checked
for unique names and ports, and the full run is dominated by two serial classes, so `-T` could not shorten it much.

## Option, not implemented

GitHub Actions: a full `./mvnw -B verify` on merges to master, and nightly, would take about 16 minutes of a two-processor
runner per run. This is an owner decision.
