<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Implementation status

AI-generated educational example. Not production software.

## Walking-skeleton checkpoint

The local skeleton has named foundation, platform, app and acceptance-test
modules, with a flat distribution assembled under `erp-app/target/distribution`.
It provides a fictional organization, registered viewer/admin session persona selection,
an administrator-only organization rename, append-only-through-the-service
audit history, CSRF protection, a Flyway migration, H2 and a Thymeleaf page
with local Bootstrap. Prompt 01 is in progress: administrator audit search,
basic legal entity creation, renaming, selection, paged search and per-viewer membership; persona search, selection and paged administration; a local
entity/persona-scoped notification inbox with search; entity display time zones and page sizes,
organization units, locations, fiscal periods and number series with paged management and search,
synchronous configuration snapshots, readiness checks, monitored job failure history and local database-backed attachments with
optional location assignments, plus an optional repeatable platform sample. This
is not a production security boundary or an ERP feature baseline.

| Module | Current scope and test status |
| --- | --- |
| foundation | Actor, entity ID, exact money and quantity, bounded page, and audit contracts. Four focused contract tests pass. Existing module signatures retain their established primitive IDs and paging DTOs. |
| platform | Prompt 01 remains PARTIAL. The local identity, entity, audit, hierarchy, notification, location, fiscal calendar, number series, configuration snapshot/readiness, monitored job-history and attachment workflows are implemented and covered by database/MVC and packaged restart checks. Remaining staff, stock and financial orchestration stays at owning-module boundaries; background scheduling and other job types are not implemented. |
| crm | Prompt 02 local workflow slice: entity-scoped accounts, contacts, addresses, duplicate review/merge, leads and idempotent conversion, opportunity pipeline/amendments, activities/follow-ups, territories, consent-gated campaign snapshots and append-only notes. Service/database, MVC, concurrent duplicate-merge, packaged module-path and restart checks pass; CRM coverage gate met. Downstream sales/workflow conversion is safely deferred to prompt 23. |
| catalog | Prompt 03 product master: entity-scoped families, categories, attributes, units/conversion, products/SKUs/variants, packaging/barcodes, lifecycle history, relationships, bounded local images, channel publications, eligibility search with family/category facets before pagination, comparison and atomic CSV dry-run/import. Eleven service/database and two MVC tests plus packaged module-path/restart coverage; `JdbcCatalogService` coverage is 698/727 lines (96.0%) and 304/356 branches (85.4%). Pricing, inventory and sales effects are deferred to their owning modules and prompt 23. |
| pricing | Prompt 04 pricing workbench: entity-scoped price books and volume tiers, contract prices, promotion/coupon lifecycle, tax rules, FX observations, shipping estimates and transient quote simulation. Twelve service/database and one MVC test plus packaged module-path/restart acceptance; `JdbcPricingService` coverage is 695/712 lines (97.6%) and 281/324 branches (86.7%), meeting the 90%/85% gate. Quotes do not persist or post; bundle SKUs require explicit standalone pricing. |
| crm | Prompt 02 local workflow slice: entity-scoped accounts, contacts, addresses, duplicate review/merge, leads and idempotent conversion, opportunity pipeline/amendments, activities/follow-ups, territories, consent-gated campaign snapshots and append-only notes. Service/database, MVC, concurrency, packaged module-path and restart checks pass; CRM coverage gate met. Downstream sales/workflow conversion is safely deferred to prompt 23. |
| catalog | Prompt 03 product master: entity-scoped families, categories, attributes, units/conversion, products/SKUs/variants, packaging/barcodes, lifecycle history, relationships, bounded local images, channel publications, eligibility search with family/category facets before pagination, comparison and atomic CSV dry-run/import. Twelve service/database tests, one cross-entity QA test and two MVC tests plus packaged module-path/restart coverage; `JdbcCatalogService` coverage is 698/727 lines (96.0%) and 304/356 branches (85.4%). Pricing, inventory and sales effects are deferred to their owning modules and prompt 23. |
| pricing | Prompt 04 pricing workbench: entity-scoped price books and volume tiers, contract prices, promotion/coupon lifecycle, tax rules, FX observations, shipping estimates and transient quote simulation. Eight service/database and one MVC test plus packaged module-path/restart acceptance; `JdbcPricingService` coverage is 693/710 lines (97.6%) and 278/322 branches (86.3%), meeting the 90%/85% gate. Quotes do not persist or post; bundle SKUs require explicit standalone pricing. |
| accounting | PARTIAL: entity-scoped chart/dimensions, balanced drafts and source-idempotent posting, immutable reversals, atomic idempotent multi-journal posting batches, trial balance/P&amp;L/balance sheet, fiscal close overlay, recurring accrual drafts and non-posting multi-entity consolidation. Issue #81 adds read-only CSV exports over the existing reports, exact totals and spreadsheet-safe text, plus the explicit balance-check label. PR #324 merged the class-level `@Transactional` correction in `AccountingWebTest`; five focused Accounting tests, 36 full Accounting module tests and 18 packaged `DistributionIT` tests passed. No migration or alternate posting/query path was added. Cross-module posting/reconciliation remains pending Workflow; see Finance handoff for coverage and test evidence. |
| inventory | Prompt 06 stock control: entity-scoped warehouses/bins, unit conversion, receipt/issue, FIFO layers and valuation, lots/serials, FEFO reservations, atomic transfers, counts, adjustments, returns, reorder thresholds and searchable document/movement history. Six service/database and two MVC tests plus packaged module-path/restart acceptance. `JdbcInventoryService` coverage is 941/1088 lines (86.5%) and 263/459 branches (57.3%); no coverage gate is defined. Financial and commercial orchestration remains deferred to prompt 23. |
| manufacturing | PARTIAL: the standalone module provides deterministic multilevel BOM explosion with inclusive effectivity, cycle validation and yield/scrap quantity calculations, plus entity-scoped persisted BOM revisions and MRP input/result snapshots with `PLANNED` suggestions through V14004. `BomExplosionCalculatorTest` and `BomRevisionServiceTest` cover BOM boundaries, cycles and rollback; `MrpPlanServiceTest` covers exact quantity netting, input reload, idempotent/concurrent retries, Catalog/entity/role checks, date paging and transaction rollback (5 focused tests pass). Java 25 standalone `./mvnw -B -f erp-manufacturing/pom.xml clean verify javadoc:javadoc` passes all 76 tests and generates Javadoc. The module remains outside the root reactor and canonical app; live Inventory/Procurement integration, WIP and accounting effects remain deferred to their owning modules. |
| app | Composition, session, security, dashboard and controls for implemented platform and Subscriptions features; tested via HTTP. Issue #545 adds real-filter-chain coverage for all Procurement detail submit/decision routes, including CSRF, role and entity boundaries. |
| acceptance-tests | Named test module; packaged-JVM HTTP/restart and notification delivery-boundary tests, plus overall, platform, CRM, Catalog, Pricing, Accounting, Inventory, Procurement, Quotations, Sales and Subscriptions integration coverage |
| distribution | Flat jar directory and Unix/Windows launch/reset scripts; Unix launch and reset guard checked |
| procurement | PARTIAL: supplier controls/contracts/catalog, requisitions, RFQs and bid comparisons, sourcing decisions, purchase orders, amendments, acknowledgments, partial receipts, returns, landed-cost estimates, ratings, lifecycle history and audit are implemented. Purchasing receipts/returns still do not create Inventory or Accounting effects; see Logistics handoff for current tests and coverage. |
| quotations | Prompt 08 complete: entity-scoped quotes/revisions, alternatives and optional lines, Pricing snapshots, CRM credit review, discount/margin overrides, approval inbox, revision diff, local HTML proposals, acceptance snapshots and partial conversion eligibility; seven service/database tests, two MVC tests and one revision/replay HTTP+service regression, plus packaged module-path/restart acceptance. `JdbcQuotationService` coverage is 454/491 lines (92.5%) and 157/224 branches (70.1%); no numeric gate is defined. Sales order, stock reservation and financial effects are safely deferred to Workflow prompt 23. |
| sales | Prompt 09 baseline: entity-scoped direct and accepted-quote multi-line orders, Pricing/customer/SKU snapshots, credit holds, amendments, negotiated pricing, quantity reconciliation, Inventory reservations/partial shipments/cancellations, return authorization, commission estimates and shipped-quantity billing allocation. Issue #484 adds versioned checkout-source order persistence without Storefront or Workflow dependencies. The pre-#484 `JdbcSalesService` coverage was 736/803 lines (91.7%) and 249/384 branches (64.8%); no module-specific coverage gate is defined. Receivables invoices, return receipts/refunds, payroll commissions and ledger postings remain deferred to their owners and Workflow prompt 23. |
| quotations | Prompt 08 complete: entity-scoped quotes/revisions, alternatives and optional lines, Pricing snapshots, CRM credit review, discount/margin overrides, approval inbox, revision diff, local HTML proposals, acceptance snapshots and partial conversion eligibility; five service/database and two MVC tests, plus packaged module-path/restart acceptance. `JdbcQuotationService` coverage is 453/491 lines (92.3%) and 153/224 branches (68.3%); no numeric gate is defined. Sales order, stock reservation and financial effects are safely deferred to Workflow prompt 23. |
| sales | Prompt 09 complete: entity-scoped direct and accepted-quote multi-line orders, Pricing/customer/SKU snapshots, credit holds, amendments, negotiated pricing, quantity reconciliation, Inventory reservations/partial shipments/cancellations, return authorization, commission estimates and shipped-quantity billing allocation. Seven service/database tests, three concurrency tests, one MVC test and packaged module-path/restart acceptance; billing failure recovery verifies rejected allocations leave source keys reusable and exact retries create no duplicate history or audit. `JdbcSalesService` coverage is 746/803 lines (92.9%) and 258/384 branches (67.2%), with no module-specific coverage gate. Receivables invoices, return receipts/refunds, payroll commissions and ledger postings remain explicitly deferred to owning modules and Workflow prompt 23. |
| fulfillment | PARTIAL: registered module, V10001 migration, public service, implementation and screens are present. Physical shipment/return reads and service/MVC behavior are tested; accounting orchestration and the complete owner acceptance remain open. |
| receivables | PARTIAL: invoice/credit/debit, payment/allocation/refund, aging, collections, dunning, pro forma, posting preview and print are implemented. Issue #127 adds exact-reference invoice/credit replay and rollback/recovery coverage; issue #130 verifies reference-bound payment retries, entity-scoped CASH/AR posting, Viewer denial and late-audit rollback/recovery without changing stored hashes or migrations. Receivables module verification passes 31 tests; JaCoCo is 84.4% line / 81.2% branch for the module and 95.7% / 86.8% for `internal`. Shared Workflow and Treasury statement reconciliation remain open; see Finance handoff. |
| payables | PARTIAL: invoice/match/approval, credit/payment/allocation, disputes, proposals, expenses and statements are implemented. Issue #138 adds regression coverage for source-linked invoice and credit journals, exact debit/credit amounts, persisted Accounting reversal links, Viewer/entity boundaries, and the AP subledger correction boundary. Issue #569 adds a fail-closed functional-currency check for new invoice and payment journals while retaining foreign draft visibility and exact payment retries; all 46 selected Payables tests and the module package pass. No FX conversion is implemented, historical foreign-currency corrections remain separate, and no Payables-specific packaged/restart test exists; see Finance handoff. |
| receivables | PARTIAL: invoice/credit/debit, payment/allocation/refund, aging, collections, dunning, pro forma, posting preview and print are implemented. Issue #127 adds exact-reference invoice/credit replay and rollback/recovery coverage; issue #130 verifies reference-bound payment retries, entity-scoped CASH/AR posting, Viewer denial and late-audit rollback/recovery without changing stored hashes or migrations. Issue #557 rejects new invoice/payment journals outside the entity's functional currency while preserving drafts and exact retries; all 44 Receivables tests and the targeted packaged Sales restart pass. Risk FX tests use explicit legacy-record fixtures; no Risk production code changed. JaCoCo baseline remains 84.4% line / 81.2% branch for the module and 95.7% / 86.8% for `internal`. No FX conversion or historical correction was added; shared Workflow and Treasury statement reconciliation remain open. |
| payables | PARTIAL: invoice/match/approval, credit/payment/allocation, disputes, proposals, expenses and statements are implemented. Issue #138 adds regression coverage for source-linked invoice and credit journals, exact debit/credit amounts, persisted Accounting reversal links, Viewer/entity boundaries, and the AP subledger correction boundary; all 35 Payables tests pass. Generic Accounting reversals remain ledger-only; supplier credit notes adjust the AP subledger. Receipt-accrual/stock coupling and Workflow-level arbitrary-reversal orchestration remain open. No Payables-specific packaged/restart test exists; see Finance handoff. |
| treasury | PARTIAL: simulated bank accounts, CSV preview/import, matching, charges, FX transfers, forecast, reconciliation and payment batches are implemented. Issue #144 adds an additive Treasury-owned executable payment-batch lifecycle through V13003 while preserving legacy immediate-`SETTLED` reference batches; Payables continues to own reservation/payment/reversal effects and Workflow owns orchestration. Issue #146 verifies date-bounded open charge/transfer reconciliation targets, partial-match remainders, entity isolation, and packaged statement/match persistence across restart. Cross-module settlement and full financial acceptance remain open; see Finance and QA handoffs. |
| risk | PARTIAL: entity-scoped risk register, exposure, concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations and stress snapshots consume public APIs. Issue #199 adds complete CRM paging, stable missing-input reasons and persisted input assessments through V22002. Issue #200 excludes lifetime billed PO quantities from pending supplier commitments, including settled invoices, and verifies customer/supplier retry, credit, settlement and reload behavior. 24 Risk tests pass; module coverage is 83.16% line / 83.61% branch; internal is 95.32% / 85.51%. Full integration acceptance remains open. See Finance handoff. |
| treasury | PARTIAL: simulated bank accounts, CSV preview/import, matching, charges, FX transfers, forecast, reconciliation and payment batches are implemented. QA-0001 is VERIFIED after the Treasury fix; end-to-end financial acceptance remains open. See Finance and QA handoffs. |
| risk | PARTIAL: entity-scoped risk register, exposure, concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations and stress snapshots consume public APIs. Issue #199 adds complete CRM paging, stable missing-input reasons and persisted input assessments through V22002. Issue #200 excludes lifetime billed PO quantities from pending supplier commitments, including settled invoices, and verifies customer/supplier retry, credit, settlement and reload behavior. Issue #201 adds opt-in mitigation approval history and ordered, idempotent scenario comparison history through V22003; 27 focused Risk tests, file-backed restart, and all 19 packaged `DistributionIT` tests pass. Prior coverage baseline: 83.16% line / 83.61% branch; internal 95.32% / 85.51%. Full integration acceptance remains open. See Finance handoff. |
| risk | PARTIAL: entity-scoped risk register, exposure, concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations and stress snapshots consume public APIs. Issue #199 adds complete CRM paging, stable missing-input reasons and persisted input assessments through V22002. Issue #200 excludes lifetime billed PO quantities from pending supplier commitments, including settled invoices. Issue #202 pages through FX observations to select the newest eligible direct rate before inverse fallback; 28 focused Risk tests and 20 packaged `DistributionIT` tests pass, including file and process restart checks. Prior coverage baseline: 83.16% line / 83.61% branch; internal 95.32% / 85.51%. Full integration acceptance remains open. See Finance handoff. |
| projects | PARTIAL: registered project/task management, dependencies, milestone acceptance and billing previews plus approved Workforce cost snapshots are present. Resource allocations and baseline change requests are implemented through V17005. Accepted upstream integrations, migration-upgrade and packaged acceptance remain open. |
| workforce | PARTIAL: registered workforce operations include teams/employees, shift/rest rules, leave, time and expense approval, submitted-time correction, employee lifecycle changes, a cancellable/reopenable non-posting payroll preview, approved-time reversal and monthly approved-claim reimbursement previews through V18005. Downstream reversal/reimbursement integration, migration-upgrade and packaged acceptance remain open; V18002–V18005 arrived after the prior integrated V25001. |
| assets | PARTIAL: registered asset register, depreciation methods/previews, impairment, transfers, maintenance references, register close and a current-assignment cost-center report are present. Workflow now posts demo acquisition capitalization, monthly depreciation and impairment for issue #1330, with mapped-ledger reconciliation; broader asset lifecycle, disposal and packaged acceptance remain open. |
| manufacturing, quality | PARTIAL / NOT REGISTERED: standalone modules remain outside the root reactor and canonical app composition; no integrated runtime or acceptance claim is made. Manufacturing includes persisted BOM/routings, draft work orders, and caller-snapshot MRP runs with `PLANNED` suggestions, using V14001–V14004 below the prior integrated V25001. Quality retains pure sample/recall previews, issue #335's persisted nonconformance/CAPA/supplier history through V15001–V15002, and issue #362's receipt-linked finding-only inspection plans/results through V15003–V15004; all 31 Quality tests pass, and findings do not release or quarantine stock. |
| service | PARTIAL: registered in the root reactor and canonical app through V16001–V16007. Includes delivered-shipment installed assets, tickets/SLA, maintenance, RMA/candidate history, Inventory-backed ticket-part links, and issue #544's entity-scoped RMA workbench. All 82 Service tests pass; canonical app RMA route and CSRF behavior pass focused web tests. Inventory remains the sole physical/FIFO-cost owner; previous-`V25001` upgrade verification remains a Core/Integration gate under the configured out-of-order policy. |
| subscriptions | Prompt 20 implemented: immutable entity-scoped plans/contracts/rate snapshots, usage, lifecycle history and catch-up renewal previews. Inclusive cancellation boundaries and exact-renewal catch-up are covered, including cancellation at a cycle boundary and retry-safe notice/history behavior. Five service/database tests cover concurrent exact plan/contract retries and rejection of conflicting concurrent plan terms, alongside packaged module-path/restart acceptance. `JdbcSubscriptionService` coverage is 399/401 lines (99.5%) and 157/176 branches (89.2%); the packaged suite enforces 90%/85%. Preview records do not post invoices or journals. Remaining integrations belong to Workflow and Receivables. |
| storefront | Prompt 21 partial: B2C catalog with Catalog-owned family/category facets, persona-scoped cart/wish list, current Pricing quote and tax/shipping/coupon/FX preview, checkout simulation/history and B2B basket rebuild. Seven module tests cover current price/availability refresh, including stale-stock rejection and recovery, plus one packaged checkout/restart acceptance scenario. Approved simulations remain pending Workflow; no Sales order, payment posting or stock reservation. The [corrected checkout handoff](agents/core/checkout-financial-handoff.md) is proposed pending exact Finance/Integration acceptance; no consumer API is available and the full #381/#406 paid/refund acceptance remains blocked. |
| demo-data | PARTIAL: registered as `erp-demo-data` with an explicit opt-in seed loader. The `loader-engine-v22` recipe adds profile-counted fixed assets plus CRM-backed Subscription plans/contracts/usage, Workflow-posted invoices and separately counted Receivables payments; Small/Medium settle Subscription invoices before Treasury supplier settlement while TINY retains open billing examples. `V25005`/`V25006` add immutable manifest counters without rewriting old runs. Public Asset, AR/AP and Subscription tests cover TINY, Small and Medium. Historical plan changes/cancellations remain unavailable because the owner API forbids backdating; current-end-date seed examples are included. Other standard-profile performance and larger business histories remain open; see `docs/agents/demo-data/status.md`. |
| workflow, reporting | Workflow is registered in the root reactor and canonical app, with cross-module shipment, receipt, checkout, customer-return, fixed-asset and subscription posting slices; broader end-to-end coverage remains partial. Reporting is registered as a read-only public-owner consumer. Issue #1328 adds the accepted-quote conversion summary, paged order drilldown, print and safe CSV without new persistence. |
| demo-data | PARTIAL: registered as `erp-demo-data` with V25001 and an explicit opt-in seed loader. The SMALL profile creates repeatable fictional master data, storefront publications, stock and purchasing scenarios through public APIs in one transaction. One module/database/MVC test passes; module coverage is 97.63% line / 89.71% branch. Named-module load, HTTP role/CSRF checks and same-profile restart idempotency were verified in the owning worktree. Standard-profile performance and the larger business histories, financial events and Workflow-coupled scenarios remain unimplemented; see `docs/agents/demo-data/status.md`. |
| workflow, reporting | Workflow is registered in the root reactor and canonical app, with public coordination for shipment COGS, checkout settlement, customer returns, fixed-asset charges and approved source handoffs. Issue #1294 adds `SupplierReturnPostingWorkflowService` and additive `V23016` for one posted PO return-linked credit; return reversals remain unsupported. Reporting is registered with read-only public-owner queries; issue #1305 adds administrator-only Procurement document spend with separately labeled current pipeline and receipt evidence. |

## Verified results

### Quote conversion report — issue #1328 — 2026-12-22

Reporting now renders an administrator-only accepted-quotation conversion
summary from the complete bounded Quotations cohort and Sales-owned
conversion evidence. The denominator is limited to accepted quotes whose
30-day observation window has elapsed at the explicit UTC `asOf` cutoff;
immature rows remain visible but are excluded, and a zero matured denominator
returns `NO_DATA` with no rate. Quote amounts remain in their original currency
and are never combined. A separate bounded Sales-order detail snapshot exposes
current order status without changing the historical conversion count.

HTML, standalone print, quote CSV, order-detail page, and order CSV preserve the
same UTC filters and selected page; no migration or Reporting persistence was
added. `ReportingQuoteConversionTest` and
`ReportingNavigationContributorTest` passed 9 tests. The canonical app
navigation/registration selection passed 21 tests and packaged
`ModuleResourceCollisionIT` passed 1 test. `scripts/check-licenses.sh` inspected
2,263 files with 0 errors; `git diff --check` passed.

Root `./mvnw -B clean verify` ran 7:29 and stopped in the unmodified Service
module: 179 Workflow tests reported 6 failures and 6 errors from Spring AOP
reflection into `org.kitchensink.erp.service.internal` across JPMS. The app and
acceptance-test modules were skipped by that root run. Focused app verification
passed, but full distribution startup and coverage measurement remain unverified.

### Fixed-asset demo history — issue #1330 — 2026-12-22

`FixedAssetHistoryPart` seeds the profile's deterministic asset target after
supplier settlement. It registers active Catalog equipment as Assets, creates
approved Payables expense invoices, and uses Workflow to post capitalization,
monthly straight-line depreciation, and one impairment per entity. Acquisition
dates fall inside the selected history window; depreciation ends at the last
complete month not after `endDate`. The part does not create Inventory movements
and verifies Assets-to-Accounting control balances before its transaction commits.
`loader-engine-v22` records fixed-asset and Subscription contract/invoice/payment
counts through additive migrations `V25005` and `V25006`; earlier manifests are not rewritten.

`DemoDataTinyTest` passed 3 tests and `DemoDataTinyPageTest` passed 1 after the
manifest label correction. The selected TINY seed-safety, COGS and purchase-history
tests passed, and the slow Small seed-service, replay/recovery and Medium-profile
selection passed 5 tests with no failures, errors or skips. The target app run
passed 21 module-registration/navigation tests plus the packaged
`ModuleResourceCollisionIT`; all 28 modules built and Flyway reached `V25005`.
`scripts/check-licenses.sh` inspected 2,245 files with 0 errors; `git diff --check`
passed.

Two verification issues remain. The slow `DemoDataDeterminismTest` reported one
Small-profile purchase-history ratio failure at `2025-11-30`: Manufacturing had
4.4815 months of stock and 8.3053 weeks of open purchases, above the existing
2–4 and 4–8 limits. The fixed-asset part does not call Procurement or Inventory;
the baseline failure has not been independently reproduced, so it remains
reported and the assertion stays enabled. Root `./mvnw -B verify` stopped in
`erp-workflow` after 179 tests with 6 failures and 6 errors: reflective AOP could
not access a Service internal method across its JPMS boundary. `erp-demo-data`,
`erp-app`, and acceptance tests were skipped by that root run; `ModuleResourceCollisionIT`
passed in the focused app verification. Full distribution startup and coverage
measurement remain unverified.

### Procurement spend report — issue #1305 — 2026-12-22

Reporting now exposes an administrator-only, entity-scoped Procurement spend
query that composes bounded Payables posted PO invoice/credit aggregates with
current Procurement pipeline and date-range receipt evidence in one read-only
`REPEATABLE_READ` snapshot. The primary total is functional-currency invoice
net less posted PO credit net on their own inclusive document dates; pipeline
and receipt values remain separate in their source currencies. HTML, print and
formula-safe CSV expose source availability, held/legacy receipt values, and
supplier-return/reversal identity without claiming ledger reconciliation.

`ReportingProcurementSpendTest` and `ReportingNavigationContributorTest` passed
8 tests with 0 failures, errors or skips. `scripts/check-licenses.sh` inspected
2,231 files with 0 errors. Root `./mvnw -B clean verify` reached 27 successful
modules, then failed in the pre-existing
`WorkflowServiceRegistrationTest.canonicalApplicationRegistersWorkflowAndItsMigration`:
its expected migration set omits `V23012__checkout_settlement.sql` and
`V23015__customer_return_disposition_posting.sql`, both present in
`origin/master`; 167 of 168 app tests passed and `erp-acceptance-tests` was
skipped. No Workflow test or migration was changed. Distribution smoke and
coverage measurement could not run after the reactor failure.

### Subscription demo billing history — issue #1331 — 2026-12-22

`SubscriptionHistoryPart` runs after fixed assets and before supplier settlement.
It uses public CRM/Subscriptions APIs to create three deterministic plans,
profile-counted customer contracts and metered readings, previews the complete
due history, and posts each invoice through Workflow. Small/Medium then settle
these invoices through Receivables before the supplier Treasury statement is
opened; TINY leaves the Subscription invoices open. `V25006` and
`loader-engine-v22` persist contract, invoice and payment counters without
rewriting prior manifests.

The public Subscriptions API rejects backdated plan changes/cancellations.
Historical end-date runs therefore keep their initial plan and active state;
when `endDate` is the current Subscription-clock date, the recipe demonstrates
a current-boundary plan change and same-day cancellation. The focused TINY,
Small, Medium and seed-replay selection passed 14 tests with 0 failures, errors,
or skips across the 25-module reactor; the full root verification remains
blocked by the unrelated Service JPMS reflection failure noted in this checkout.

### Supplier return and linked Payables credit — issue #1294 — 2026-12-22

Workflow now atomically coordinates one recorded Procurement return with its
single-line posted PO credit. It requires a same-entity posted invoice, available
nonzero original receipt valuation, current receipt/AP source journals, and open
return/credit periods; Inventory removes only the original FIFO layer value,
Payables retains its own credit date/tax and open-balance rules, and the durable
Workflow map records the source bin, receipt/invoice, movement, exact layer
allocations and all journal identities. A source receipt with no accrual journal,
held/legacy source values, reversed source journals and closed periods fail
closed. Cent-rounded zero-cost partial returns remain physical/credit events but
do not manufacture zero-value return journals. Posted-return reversals, FX,
landed-cost allocation and payment/refund orchestration remain unsupported.

`PurchaseReceiptPostingWorkflowTest` passed 26 tests with 0 failures, errors or
skips. `WorkflowServiceRegistrationTest` and
`ModuleRegistrationConsistencyTest` passed 10 tests; the canonical app applies
`V23016` and registers the service. `scripts/check-licenses.sh` inspected 2,251
files with 0 errors; `git diff --check` passed.

Root `./mvnw -B verify` remains blocked in `erp-workflow`: 187 tests reported 6
failures and 6 errors because Spring AOP reflectively invokes
`ServiceTicketAsOfOperations.validateAsOfBusinessDate` across the unexported
`org.kitchensink.erp.service.internal` package. All earlier modules passed;
`erp-demo-data`, `erp-app` and acceptance tests were skipped. The focused app
registration tests passed separately; full distribution startup and coverage
measurement remain unverified.

### Treasury executable payment-batch lifecycle — issue #144 — 2026-12-17

Treasury now persists an additive executable-batch lifecycle, immutable proposal
and invoice snapshots, entity-scoped source keys, transition history, and verified
payment/reversal result identifiers through `V13003`. Drafts require matching
Payables reservations; Treasury does not reserve proposals or create Payables or
Accounting effects. Workflow retains transaction ownership for reservation and
execution/reversal orchestration. The legacy immediate-`SETTLED` reference-batch
API remains unchanged.

`./mvnw -B -pl erp-treasury -am -Dtest=TreasuryServiceTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed 21 tests with 0 failures,
errors, or skips. `scripts/check-licenses.sh` inspected 1,634 files with 0 errors;
`git diff --check` passed. Packaged `DistributionIT` ran all 23 tests, including
`treasuryPartialTransferReconciliationPersistsAcrossPackagedRestart`, with no
behavioral assertion failures; its `@AfterAll` coverage check failed at 79.83%
line coverage against the 80% floor because only Treasury unit tests were selected.
A standard reactor run stopped earlier in untouched `erp-app` tests:
`ModuleRegistrationConsistencyTest` found an undocumented `erp-reporting` →
`erp-risk` dependency, and `ServiceFlywayRegistrationTest` found migration
`V16008` beyond its expected range. No passing full packaged coverage result is
claimed.

### Payables functional-currency posting guard — issue #569 — 2026-12-16

New invoice and payment postings now require the currency to match the owning
entity's Platform functional currency. Foreign expense and PO invoices remain
available as drafts through approval but cannot post; a new foreign payment
rejects before writing the payment, journal or success audit. Exact payment
source-key retries resolve before the new-posting currency check, preserving
existing idempotency. Payment-proposal execution uses the same guarded payment
path and a rejected legacy foreign-currency proposal remains DRAFT with no
payment, allocation, journal or success audit effect.

`PayablesQaFunctionalCurrencyGuardTest` verifies the USD-draft refusals in a
EUR entity, USD payment success and EUR refusal in a USD entity, matching-EUR
payment replay and changed-payload conflict, and no-effect proposal rollback
against a previously posted legacy invoice. The existing credit-note correction
path is unchanged; historical foreign-currency credits and FX support remain
separate work, and no supplier-refund API was added.

`./mvnw -B -pl erp-payables -am -Dtest='*Payables*Test'
-Dsurefire.failIfNoSpecifiedTests=false package` passed all 46 selected Payables
tests and packaged the module. The focused four-case regression passed after
failing on the unmodified baseline. `scripts/check-licenses.sh` inspected 1,581
files with 0 errors. No distribution restart test or foreign-currency
conversion was performed.

### Quality receipt-line inspection plans and findings — issue #362 — 2026-12-15

`QualityInspectionPlanService` opens receipt-line sampling plans and appends
evidence-backed cumulative results using the existing pure sample calculator.
It reads only actual posted Inventory receipts through `InventoryService`;
Quality persists plan/policy/result evidence under `V15003`–`V15004`, but does not
change Inventory availability. `SAMPLE_ACCEPTABLE` is not release and
`SAMPLE_REJECTED` is not quarantine. The service is a module API with no
Quality HTTP route.

Java 25 `./mvnw -B -Dstyle.color=never
-Dmaven.repo.local=/tmp/junie-session-261215-163942-lgv7/maven-repo
-f erp-quality/pom.xml verify javadoc:javadoc` passed all 31 Quality tests
(0 failures, errors or skips), generated the standalone JAR/Javadocs, and
applied the Platform/Catalog/Inventory/Quality migrations through `V15004` in
temporary databases. `QualityInspectionPlanServiceTest` verifies actual receipt
ownership, partial/accepted/rejected results, evidence, retries, role/entity
checks, audit rollback/recovery, concurrency, paging, stock invariance and
file-backed restart. The app still lacks Quality composition and an explicit
Flyway location; Core must register and verify fresh and prior-`V25001` schema
equivalence under the configured out-of-order policy.

`scripts/check-licenses.sh` inspected 1,473 files with 0 errors. All new
Quality files carry SPDX/provenance headers.

### Service RMA and covered-charge candidates — issue #169 — 2026-12-15

`ServiceRmaService` adds entity-scoped RMA creation, detail/search and
authorization/decline/receipt/close history linked to immutable Service ticket
snapshots. Estimates use exact input amounts and preserve labor/part
conservation; warranty/customer allocations remain provisional review
candidates. Catalog parts are validated through the public Catalog API. No
Fulfillment, Inventory, Sales, billing or Accounting tables are written.

Java 25 `./mvnw -B -Dstyle.color=never
-Dmaven.repo.local=/tmp/junie-session-261215-163942-lgv7/maven-repo
-f erp-service/pom.xml verify javadoc:javadoc` passed all 69 Service tests
(0 failures, errors or skips), generated the standalone JAR/Javadocs, and
validated/applied 30 Platform/Service migrations through `V16005`, including
file-backed restart coverage. `scripts/check-licenses.sh` inspected 1,426
files with 0 errors. Root app startup, HTTP/CSRF behavior and upgrade from the
integrated `V25001` revision were not run because Service is unregistered and
the required deterministic migration plan is not approved.
### Service ticket part consumption — issue #170 / PR #382 — 2026-12-15
`ServicePartConsumptionService.consumeParts` now delegates physical quantity
issues and FIFO valuation to `InventoryService.issue`, then stores a
ticket/entity-scoped request fingerprint and movement link. Successful issues
start or resume the Service ticket in the same transaction as the Service
link and Platform audit. Exact retries read the existing movement; changed
payloads, invalid roles/entities, inactive SKUs, terminal tickets or
insufficient stock do not create another movement. `V16006` owns the link and
`V16007` provides compact Inventory-safe issue references; Inventory remains
the stock and cost owner.
Java 25 `./mvnw -B -Dstyle.color=never
-Dmaven.repo.local=/tmp/junie-session-261215-163942-lgv7/maven-repo
-f erp-service/pom.xml verify javadoc:javadoc` passed all 77 Service tests
(0 failures, errors or skips), generated the standalone JAR/Javadocs, and
applied all 34 Platform/Catalog/Inventory/Service migrations through
`V16007`. `ServicePartConsumptionServiceTest` provides eight focused
integration regressions for FIFO, explicit lot/serial, shortage/audit rollback,
retry, permissions, concurrency and file-backed shutdown/reopen. The full
module suite also passes existing SLA and preventive-maintenance history
tests. Root app startup, HTTP/CSRF, and upgrade from the prior integrated
`V25001` revision remain unverified because Service is unregistered and Core/
Integration have not approved the required migration plan.
`scripts/check-licenses.sh` inspected 1,451 files but exited 1 for the
pre-existing missing SPDX header in unchanged `scripts/look-for-issues.sh`
(reported once for the working tree and once for the staged index); see issue
#337. All new Service files carry the required license/provenance headers.
### Service ticket lifecycle and technician scheduling — issue #168 — 2026-12-19

Verification checkpoint for KS-16-002 at `origin/master` `186f0d89`. The Service
ticket lifecycle is implemented, and actual technician scheduling is now
available through Workflow: `ServiceAppointmentWorkflowService` (#398, PR #758)
books and cancels real Workforce appointments (#397) for same-entity tickets
using their resolved skill snapshots. Service's optional transition guard blocks
commands that would make a booked ticket unbookable. No Service-to-Workforce
edge, duplicate calendar or visit-proposal substitute was added. Documentation
only; no application code changed.

`./mvnw -B -pl erp-workflow -am test -Dtest='org.kitchensink.erp.service.**.*Test,*Appointment*Test,ServiceBillingWorkflowTest' -Dsurefire.failIfNoSpecifiedTests=false -Djacoco.skip=true`
passed: Service 100/100 (including `ServiceTicketLifecycleTest` and
`ServiceTicketTransitionConflictWebTest`), Workforce 14/14
(`WorkforceServiceAppointmentTest`, `WorkforceAppointmentMigrationUpgradeTest`),
and Workflow 21/21 (`ServiceAppointmentWorkflowTest` 9, `ServiceBillingWorkflowTest` 12).
No booking UI is claimed.

### Service RMA workbench — issue #544 — 2026-12-16

`ServiceRmaController` and the `service/rmas` templates now provide
entity-scoped literal/status search and paging, source-ticket detail, immutable
warranty/estimate/candidate displays, and append-only RMA history. Administrators
can open an RMA from a non-cancelled same-entity ticket and submit only the
transition allowed by its current state; viewers remain read-only. The existing
Service, Catalog and Platform contracts own validation, lifecycle, evidence and
audit. RMA actions do not create stock, repair scheduling, billing or accounting
effects.

Java 25 `./mvnw -pl erp-service -am test` passed all 82 Service tests (0
failures, errors or skips). `./mvnw -pl erp-app -am
-Dtest=UiWebTest,PlatformAdministrationReachabilityWebTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed 12 tests across 26
reactor projects, including canonical app RMA rendering and CSRF rejection of a
tokenless POST. Previous-`V25001` upgrade verification remains a Core/Integration
gate; this issue adds no migration.

### Service billable-work source contract — issue #399 — 2026-12-15

Service inspection confirms that tickets, part-consumption movements and
covered-charge estimates exist, but none is an approved billable-work source.
The proposed contract in `docs/agents/manufacturing/service-ticket-contract.md`
defines immutable completion evidence, actual labor/part links, coverage and
zero-charge outcomes, customer/currency/tax evidence, source-key retries and
corrections. `ReceivableInvoiceSourceType` remains `SALES`/`MANUAL`; no Service
invoice, direct Receivables edge or journal path is implemented. Finance and
Integration acceptance remains pending; #168 stays blocked on #398 actual
Workforce/Workflow appointment booking, and the cited reconciliation file was
not present at the audited source SHA. No build/tests were run for this
documentation-only decision; `git diff --check` and license verification are
recorded in the Manufacturing status checkpoint.

### Quality nonconformance, CAPA and supplier complaint history — issue #161 — 2026-12-15

Quality adds module-owned persisted records and append-only lifecycle history
through `QualityService`, using `V15001`–`V15002` and the public Procurement
supplier lookup. The history slice validates same-entity CAPA/supplier
references, exact create/transition retries, entity and role access, and
transactional Platform audit; it creates no stock, quarantine or monetary
effects. The migration resources remain outside canonical app Flyway discovery
pending the Core/Integration upgrade plan for databases already at `V25001`.

Java 25 `./mvnw -B -Dstyle.color=never
-Dmaven.repo.local=/tmp/junie-session-261215-163942-lgv7/maven-repo
-f erp-quality/pom.xml verify javadoc:javadoc` passed all 22 Quality tests
(0 failures, errors or skips), generated the standalone JAR/Javadocs, and
applied the Platform and Quality migrations in temporary file-backed H2
contexts, including restart reload. Prerequisite install
`./mvnw -B -Dstyle.color=never
-Dmaven.repo.local=/tmp/junie-session-261215-163942-lgv7/maven-repo
-pl erp-procurement -am install` succeeded across 8 projects; Procurement's
30 tests passed. `scripts/check-licenses.sh` inspected 1,425 files with 0
errors. Root packaged-app startup and existing-`V25001` upgrade checks were not
run because the modules are not registered and no deterministic migration path
is approved.

### Treasury reconciliation and packaged restart — issue #146 — 2026-12-14

`JdbcTreasuryService.reconcileReport` now includes open bank charges and transfer
legs in the selected entity, bank account and currency. It bounds candidates by
charge/transfer date, subtracts active match amounts, and leaves statement and
mapped-CASH balance calculations unchanged. No migration or public API signature
changed.

`TreasuryServiceTest` covers signed inflow/outflow matching, partial remainders,
pre-date exclusion, exact and conflicting source-key retries, invalid-target
recovery, entity isolation, and Viewer denial. Java 25
`./mvnw -B -pl erp-treasury -am -Dtest=TreasuryServiceTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed all 16 tests. The packaged
`DistributionIT#treasuryPartialTransferReconciliationPersistsAcrossPackagedRestart`
scenario imported and partially matched a transfer statement, then verified the
remaining transfer target and match after an application restart; its test
passed in the 24-module reactor. This is targeted restart evidence, not a full
`DistributionIT` suite run. An initial packaged attempt exposed an incorrect
assumption that a duplicate statement source key replays; the existing contract
rejects duplicates, and the final scenario instead verifies invalid-match
recovery without changing that contract.
### Risk mitigation approvals and scenario comparison history — issue #201 — 2026-12-14

V22003 adds an opt-in mitigation approval lifecycle with append-only request,
decision and resubmission events. Existing mitigations upgrade to
`NOT_REQUESTED`, preserving their direct-completion behavior. Approval changes,
risk-item history and audit entries share the service transaction. Ordered
scenario comparisons persist references to saved snapshots; repeated ordered
pairs reuse the existing record and exact four-decimal differences are computed
as compared minus baseline. No existing public API signature or scenario
snapshot data was changed.

Java 25 `./mvnw -B -pl erp-risk -am
-Dtest=RiskServiceTest,RiskWebTest,RiskSnapshotPersistenceTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed all 27 selected Risk tests
with no failures, errors or skips. This includes migration of a pre-V22003
mitigation, permission/entity/transition boundaries, rollback/retry, MVC routes,
and file-backed restart. The first MVC run exposed an accidentally truncated
`risk/item.html`; the full template was restored and the targeted and combined
focused reruns passed. The packaged `./mvnw -B -pl erp-acceptance-tests -am
-Dit.test=DistributionIT verify` run also passed all 19 tests across 24 modules;
the packaged app applied all 67 migrations through V25001, including V22003.
`DistributionIT` does not exercise this new Risk workflow across restart; the
Risk-specific file-backed reload is covered by `RiskSnapshotPersistenceTest`.
### Risk currency normalization — issue #202 — 2026-12-14

`JdbcRiskService` now scans Pricing's newest-first pages until it finds the most
recent quote on or before `asOf`. It prefers an eligible direct pair, tries the
inverse pair only if none exists, uses `DECIMAL64` for inverse division and
rounds converted amounts HALF_UP to two decimals. Exposure and FX sensitivity
remain read-only; there are no schema or public signature changes.

The focused command `./mvnw -B -pl erp-risk -am
-Dtest=RiskServiceTest,RiskWebTest,RiskSnapshotPersistenceTest,RiskCurrencyNormalizationTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed all 28 selected tests with
no failures, errors or skips. This covers more than 100 future quotes ahead of
the eligible direct and inverse observations, direct-pair precedence, exact
boundaries, missing-rate reporting, entity/permission/replay behavior, failed
source recovery, and file-backed exposure/snapshot reload. The first
reproduction showed an incorrect EUR 111.11 result from an older inverse quote;
the corrected direct conversion for USD 120 at USD→EUR 0.8 is EUR 96.00.

Packaged verification `./mvnw -B -pl erp-acceptance-tests -am
-Dit.test=DistributionIT verify` passed all 20 packaged tests across the
24-module reactor. The added `riskScenarioPersistsAcrossPackagedRestart` case
reloaded the exact saved scores from the real app process after restart.

### AGPL licensing migration — issue #304 — in progress

The project license election and direct SPDX headers have been added, including
the one-time comment-only change to all 72 tracked Flyway SQL migrations.
Removing the new comment reproduced each original migration byte for byte.
The instructor-only project specification is included under the owner's
clarification; separately developed course materials are outside the repository.

The license checker has eighteen passing isolated regression cases. The owner
confirmed that the three UI reference PNGs are project-owned and authorized
for AGPL-3.0-or-later; they have external licensing metadata, and the
repository checker reports zero errors. The Maven
dependency tree reported 100 distinct third-party artifacts in the reactor
through `erp-acceptance-tests`; 15 of the 97 through `erp-app` lacked a direct
declaration in their local POMs, with
parent declarations found for 14. The upstream H2 2.5.252 license document
also identifies dual MPL-2.0/EPL-1.0 terms. These are not compatibility
determinations. The preliminary application inventory records all 100 observed
artifacts, and a root effective-POM plugin resolution produced an inventory of
34 plugins and 534 distinct plugin artifacts, including managed plugins not
necessarily executed. Nineteen plugin artifacts lacked a locally resolved
POM declaration. Neither inventory is a compatibility or attribution review.
The third-party audit remains incomplete. External metadata identifies project
licenses without asserting unknown copyright ownership; it has not been
verified as complete REUSE compliance. The checker now verifies the complete
Git index independently of the working tree when there are staged changes,
including external metadata, exceptions and project-wide declarations.
The distribution now includes additional verbatim third-party license texts
and a Thymeleaf notice, checked by hash; a source-archive helper excludes
tracked IDE files and Python bytecode. The outstanding binary publication
blockers in `THIRD-PARTY-NOTICES.md` remain unresolved, including
version-specific compatibility and attribution, so this is not a
redistribution-compliance claim. The owner separated these from the
project-owned source licensing baseline; no specific repository-source
publication incompatibility has been established, and any identified issue
must be escalated separately. Integration follow-ups #307–#311 cover the
remaining work and final release verification.
Java 25 `./mvnw -B clean verify` passed after the additional texts were
packaged, including 18 packaged integration tests that initialize and restart
against temporary file-based H2 databases. The built distribution's license
and added third-party texts matched the source files byte for byte.
Subsequent audit work fingerprinted all 100 reactor artifacts and inventoried
their embedded notice filenames. The Bootstrap WebJar was found to include
Popper 2.11.8 and vendored RFS and Normalize sources; upstream MIT notices
are now supplied. H2's LZF source header also contains a separate BSD-style
attribution and disclaimer, now preserved in the distribution. The H2 MPL option, Logback LGPL option, Jakarta conditional
secondary licensing and separately licensed Tomcat schemas are documented
with version-specific evidence and explicit remaining uncertainties. This
does not complete the full transitive or build-tool legal review.
An additional runtime-source header scan found the QOS.ch MIT notice in
Micrometer's copied logging code, now preserved verbatim, and identified
prefixed Jackson FastDoubleParser and Schubfach notices in the shipped JAR.
Spring source-header review also identified separate BCrypt and cglib ASM
notices; exact copies are included alongside the original Spring license.
The 107 candidate dependencies for executed build plugins were also scanned
in their source JARs; this exposed JavaParser's Apache/LGPL choice and
MIT-licensed Plexus compiler sources not apparent from inherited metadata.
The scan does not complete their upstream, compatibility or attribution review.
Historical H2 upstream documents show a former modified MPL 1.1-based H2
license and a 2014 transition to MPL 2.0/EPL 1.0; their effect on secondary
licensing for the current artifact remains a question for legal review.

The focused `UiWebTest` passed after fixing license-resource copying and
content negotiation. The first attempt failed while another Maven build was
running in the same worktree; a subsequent clean test found and exposed the
resource issues. Java 25 `./mvnw -B clean verify` passed with 18 packaged
integration tests and both new app test classes. The new named-module test
checked the complete license and configured source link before and after a
restart against a temporary file database. The distribution contains the
GNU license, incomplete notice and preliminary inventories, matching their
repository copies. The app JAR includes the exact license text. The packaged
Unix launch and reset scripts retain executable permissions. Release readiness
still depends on the outstanding third-party attribution and compatibility
review and independent reviews.

### Pricing promotion/coupon boundaries — issue #71 — 2026-12-13

The test-first exact-tie case exposed an inaccurate quote trace: the non-stackable
promotion correctly won, but the result claimed the coupon was smaller. The
service now reports a tie separately; promotion and coupon amounts and winner
selection are unchanged. New regressions verify that priority outranks a lower
code and larger discount, inclusive date endpoints, ignored out-of-period
automatic promotions, rejection of out-of-range coupons, fixed EUR 1.00
allocation as EUR 0.33 / 0.33 / 0.34, and promotion retention for an exact
EUR 2.00 non-stackable tie. Updated the `PricingService` Javadoc, Pricing README
and PR-004/PR-005 evidence. No schema,
migration or public method signature changed.

Before the trace correction,
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am
-Dtest=PricingServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` ran 11
tests with the expected single tie-trace failure. After the correction, the
same command passed all 11 tests. Full
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am
verify` passed; the Pricing module had 13 tests, 0 failures, errors or skips.
The packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
erp-acceptance-tests -am
-Dit.test=DistributionIT#pricingQuotePersistsAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed the 24-module reactor
and passed the selected restart test (1/1). Javadoc generation with
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am
javadoc:javadoc` succeeded with 100 existing missing-parameter warnings across
API records.

At that revision, the repository-wide `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B
clean verify` failed on the unrelated
`DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
failure at `DistributionIT.java:392` (16 acceptance tests, 1 failure, 0 errors
or skips). All other 23 reactor modules, including Pricing, succeeded; that
Pricing change did not modify Platform or acceptance-test code.

After merging master at `e577a621` on 2026-12-14, the Java 25 targeted
`PricingServiceTest,PricingFxObservationReplayTest` run passed 12 tests.
Root `./mvnw -B clean verify` passed Pricing but failed in
`SubscriptionServiceTest.plansContractsSearchAndOwnership` at line 127
(24 Subscription tests, 1 failure); subsequent reactor modules and packaged
acceptance were skipped. This PR does not change Subscription files.
### CRM duplicate-merge concurrency — issue #56 — 2026-12-13

`JdbcCrmService.mergeAccounts` already locks the legal entity and both selected
accounts, making a same-target replay a no-op and rejecting a competing target
after another merge commits. Two service regressions now exercise simultaneous
same-target retries and competing targets, verifying one relationship transfer,
one history entry and one audit event; no production logic or API signature
changed. `CrmService` Javadoc and the CRM README document these observable rules.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-crm -am
-Dtest=CrmServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` passed all
8 selected service tests. `JAVA_HOME="$(/usr/libexec/java_home -v 25)"
./mvnw -B -pl erp-crm -am verify` passed all 19 CRM tests and 4 Foundation
tests, with no failures, errors or skips. The packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
erp-acceptance-tests -am
-Dit.test=DistributionIT#crmAccountsMergeAndPersistAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed the 24-module reactor;
the selected restart test passed 1/1 and `erp-app` passed 61 tests, with no
failures, errors or skips.
### Catalog CSV late-failure rollback — issue #64 — 2026-12-13

`JdbcCatalogService.importCsv` already performs each import in one transaction.
The new CAT-012 regression imports a valid first row, then triggers the
entity-wide packaging-barcode constraint on a later row after product, SKU and
attribute writes have begun. It verifies products, SKUs, packaging, attributes,
lifecycle history and audit events all return to their pre-import state while
the pre-existing barcode record remains intact. A corrected retry with the
same SKU references succeeds, and the entity-scope service test rejects an
import that references another entity's family/category without creating a
SKU. No runtime logic, API signature or migration changed; the service
Javadoc, Catalog README and business-rule evidence now document the verified
rollback guarantee.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-catalog -am verify`
passed all 15 Catalog tests (12 service, 1 cross-entity QA and 2 MVC), with no
failures, errors or skips; the four-module reactor completed successfully.
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
erp-acceptance-tests -am
-Dit.test=DistributionIT#catalogPublicationPersistsAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed the 24-module
reactor; the packaged Catalog restart test passed 1/1 and `erp-app` passed 61
tests. The new rollback regression also passed independently (1/1).

The repository-required `JAVA_HOME="$(/usr/libexec/java_home -v 25)"
./mvnw -B clean verify` completed 23 modules but failed in the unrelated
`DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
acceptance test (16 tests, 1 failure, 0 errors or skips). Its assertion at
`DistributionIT.java:392` expects a viewer whose entity-two access was revoked
to fall back to `KitchenSink Europe Ltd. (EUR)`, but the rendered workspace
still selects `QA Entity Two`. The same failure reproduces when that single
Failsafe test is selected. No Platform or acceptance-test files changed for
issue #64; route this out-of-scope Platform defect separately.

### DistributionIT entity-isolation regression — issue #302 — 2026-12-14

The assigned branch starts from `dc844b8`, where master already restored the
missing closing brace in `DistributionIT.assertReturnedQuantity`; no duplicate
brace change was needed. Updated
`platformEntityIsolationPersistsAcrossRetryAndRestart` to assert PL-022's
viewer auto-grant, explicitly revoke access before denial checks, verify the
entity-scoped location search before and after restoring access, and check the
selected entity after restart without confusing the accessible-entity chooser
with the active scope. No production code, platform rule, or database test
changed.

The focused `erp-acceptance-tests` verification passed the revised
`DistributionIT` scenario and `DatabaseTest.viewerMembershipControlsEntityScope`
(1 test each). `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean
verify` passed all 504 tests (0 failures, errors, or skips); all 17
`DistributionIT` scenarios passed.

### Sales amendment and billing edge verification — issue #111 — 2026-12-13

Added `SalesServiceTest.amendmentAndBillingBoundariesReconcile` for the
reserved-plus-shipped amendment floor, equality, invalid lower quantities,
quote acceptance limits, exact shipped/invoiced remainder, retry recovery,
entity scope and Viewer denial. Expanded
`SalesConcurrencyTest.concurrentFulfillmentAndInvoiceRetriesPreserveQuantityLimits`
to race distinct invoice keys against one shipped quantity and verify concurrent
exact fulfillment and invoice retries do not duplicate side effects. Javadocs, the Sales README,
SA-001/004/010/011 evidence and the module status row now describe these
boundaries. The first quote-bound test draft used initial partial-conversion
quantity; it was corrected to assert the documented accepted-quote limit. No
Sales runtime logic, public signature or migration changed.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-sales -am
-Dtest=SalesServiceTest,SalesConcurrencyTest -Dsurefire.failIfNoSpecifiedTests=false test`
passed 10 tests. Full
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-sales -am verify`
passed all nine reactor modules and all 11 Sales tests (7 service, 3
concurrency, 1 MVC), with no failures, errors or skips. JaCoCo reports
`JdbcSalesService` at 746/803 lines (92.9%) and 258/384 branches (67.2%). The
packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am
-Dit.test=DistributionIT#salesOrderPersistsAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed all 24 modules;
the Sales restart test passed 1/1 and `erp-app` passed 61 tests. Scoped
`javadoc:javadoc` also succeeded across the nine Sales reactor modules, with
existing missing-documentation warnings.

Root `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify`
passed the first 23 modules but the packaged suite had 15/16 tests pass; the
sole failure was `DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
at `DistributionIT.java:392`. This is tracked in issue #50: the test creates
entity two, which initially grants Viewer access under PL-022, but expects
fallback without revoking that access. It does not establish a Platform
behavior defect; no Platform or acceptance-test files changed.

### Receivables functional-currency posting boundary — issue #557 — 2026-12-16

`JdbcReceivablesService.postInvoice` now compares invoice currency to the
entity's Platform functional currency before Accounting or Sales writes.
`recordPayment` applies the same guard to new payments after checking the
existing entity/source-key retry, preserving exact replay and changed-payload
conflict behavior. No FX conversion is inferred. Foreign manual and Sales
drafts remain visible, but rejection leaves invoice status, history, journal,
audit and Sales billed quantity unchanged; matching-currency invoices and
payments continue to post, including USD when the entity is USD.

Regression coverage includes entity isolation, Viewer denial, matching and
mismatched currency, exact retries, conflicting retries, zero-effect rejection,
Sales billed-quantity preservation, and an unchanged legacy posted invoice.
`ReceivablesPaymentAllocationReferenceTest` and the Risk FX normalization,
inverse-quote, missing-rate and file-restart fixtures now model foreign
currency as already-posted data: they post using the entity currency, then set
the stored document currency to the historical foreign currency. Their
business assertions remain unchanged; no Risk production code or historical
record is migrated. Existing credit, debit, write-off and refund posting paths
remain unchanged; correcting historical foreign-currency records requires a
separate accepted owner policy.

`./mvnw -B -pl erp-receivables -am
-Dtest=ReceivablesAgingDunningEdgeTest,ReceivablesDunningRecoveryTest,ReceivablesPaymentAllocationReferenceTest,ReceivablesQaStatementLeapDayRangeTest,ReceivablesReplayBoundaryTest,ReceivablesServiceTest,ReceivablesWebTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed all 44 Receivables tests.
`./mvnw -B -pl erp-risk -am
-Dtest=RiskCurrencyNormalizationTest,RiskQaInverseFxConversionTest,RiskServiceTest,RiskSnapshotPersistenceTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed 31 focused Risk tests.
`scripts/check-licenses.sh` inspected 1,580 files with 0 errors. Packaged verification
`./mvnw -B -pl erp-acceptance-tests -am
-Dit.test=DistributionIT#salesOrderPersistsAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` passed its restart acceptance
(1/1) across all 28 reactor modules. No migration or FX conversion was added.

### Receivables-to-cash payment handoff — issue #130 — 2026-12-14

`recordPayment` now requires a replay to match the stored normalized payment
reference as well as the existing entity/source-key and customer/currency/date/
amount payload hash. Reference comparison is separate from the persisted hash,
so stored hashes and migration history remain unchanged. Exact retry returns the
original payment and journal; a changed reference rejects before another posting.
Receipt posting remains one balanced Dr CASH / Cr AR journal; allocation changes
the subledger only. No public signature or migration changed.

`ReceivablesServiceTest` verifies exact/conflicting retries, Viewer write denial,
EUR 252.00 receipt and invoice settlement totals, and same-key isolation between
legal entities with separate CASH balances. `ReceivablesReplayBoundaryTest`
injects a late audit failure and verifies rollback of payment, history, journal,
journal lines and audit entries, then committed reload and exactly-once retry.
Java 25 `./mvnw -B -pl erp-receivables -am verify` passed all 12 reactor modules
and all **31 Receivables tests**, with no failures, errors or skips. JaCoCo
reports 84.4% line / 81.2% branch for the module and 95.7% / 86.8% for
`internal`. `scripts/check-licenses.sh` inspected 1,396 files with zero errors.
There is no Receivables-specific packaged restart scenario in `DistributionIT`;
the committed database reload is covered at the service boundary. Workflow and
Treasury bank-statement reconciliation remain outside this issue's scope.

### Receivables invoice/credit replay boundaries — issue #127 — 2026-12-13

On `issue/127-ks-11-001-complete-invoice-and-credit-replay-rollback-boundaries`,
based on `origin/master` at `59503df0821c4013e55b0d3502b9f872593cf0b9`,
invoice and credit source-key retries now also require the original document
reference. Reference comparison is separate from the persisted payload hash,
so existing hashes and migration history remain unchanged. No public method
signature changed.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-receivables -am verify`
passed all **25 Receivables tests**, with 0 failures, errors or skips.
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am -Dtest=ReceivablesReplayBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false verify`
passed the selected replay suite and all **14 packaged `DistributionIT` tests**.
The new tests verify committed reloads, exact EUR 300.00 net / EUR 60.00 VAT /
EUR 360.00 invoice totals, EUR 120.00 credit totals, entity and Viewer
boundaries, and rollback/retry of document, history, audit and ledger effects.

The initial `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B`
on the original base stopped in untouched `erp-subscriptions` at
`SubscriptionBillingRangeTest.overflowingFullChargeAndProratedChargeFailBeforePreviewInsert`
(23 tests, 0 failures, 1 error). After merging verified master commit
`2ad233f` (including PR #283's fix for that test), the same command passed on
`341974b0b39becd63830b8d1aac2706398e3476f`: **464 Surefire tests and 14
Failsafe tests**, 0 failures, errors or skips. Current focused JaCoCo
measurement is **84.2% line / 80.3% branch** for Receivables and **95.5% /
85.9%** for `internal`; both scopes meet the applicable line/branch targets.
The verified work is submitted in [PR #284](https://github.com/kabutz/kitchensink/pull/284),
linked to issue #127. It was initially marked `status:review`, then reactivated
after a PR review requested Sales-sourced invoice posting rollback coverage.

The review regression now drives a real Sales order through shipped, draft
invoice and failed final-audit posting. On failure it proves the invoice/journal
and Sales billing quantity/history/audit effects all roll back; a successful
retry records the Sales allocation once, and replaying its source key changes
neither quantity nor history. The updated `ReceivablesReplayBoundaryTest` passes
4/4. Java 25 `./mvnw clean verify -B` passes **479 Surefire + 14 Failsafe
tests**, with no failures, errors or skips. JaCoCo reports 84.2% line / 80.3%
branch for Receivables and 95.5% / 85.9% for `internal`. The correction is
committed as `b82066f` and pushed to PR #284; status evidence is recorded in
the Finance handoff. Issue #127 has been returned to `status:review`.

### Accounting source-batch replay and rollback — issue #79 — 2026-12-13

The Finance issue branch was created from `570aa58594d96fae84fe41213b2bc33c3bcbe3ed`.
Issue #79 implementation commit `1473b54cc9bf952cfa3a1af1c18e4dfa58b46d6e`
contains the verified source/test tree. On that source, the focused
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -pl erp-accounting -am verify -B`
passed 29 Accounting tests and 4 Foundation tests, with no failures, errors,
or skips. `AccountingPostingBatchTest` passed all 8 tests, including exact
normalized replay, conflicting payload/order rejection, atomic rollback and
source recovery, closed-period rejection, 1/100 batch boundaries, entity
isolation, concurrent replay, invalid amounts, and viewer authorization.
The packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -pl erp-acceptance-tests -am verify -B`
passed all 13 `DistributionIT` tests.

The required
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B`
also passed: **437 Surefire tests and 13 Failsafe tests**, 0 failures, errors,
or skips. The packaged fresh-database scenario applied 45 registered
migrations through V25001. This verifies the issue branch snapshot only; it
does not change the accounting module's **PARTIAL** status or make its proposed
batch consumer contract available. At verification, the branch was 8 commits
behind `origin/master` (`152056036abd471bf5231df28bdcd1a4af021001`); its
unrelated changes did not require synchronization for this bounded issue.
Coverage was not re-measured for this issue.

### Payroll concurrent replay fix — 2026-12-13

On `feature/workforce-payroll-idempotency`, `generatePayrollPreview` acquires
the entity/month period lock before looking up the replay key. Concurrent
identical submissions therefore return the same committed snapshot, while
different keys and keys reused for another period retain their existing
rejections. No schema, public API, or financial-posting behavior changed.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -q -pl erp-workforce -am -Dtest=WorkforceQaConcurrentPayrollIdempotencyTest,WorkforceServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`
passed both selected suites (23 Workforce tests). The subsequent
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` passed
423 Surefire tests and 13 packaged Failsafe tests, with zero failures,
errors, or skips. QA-0003 is fixed in this branch; independent QA review
and owner integration remain pending.

### Latest integrated clean verification — f238226

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify` was run
from exact source revision `f2382269aadcb5656a9a85ef3f14d1228908b425` on
`feature/core`. The root reactor and packaged named-module acceptance run
passed: **384 Surefire tests and 13 Failsafe tests**, 0 failures, errors or
skips. All 13 packaged distribution tests passed, including the fresh database
scenario, which applied 63 registered migrations through V25001; Accounting
V05003 and Workforce V18002–V18005 were included. This does not verify upgrades
from an integrated database that already applied V25001 before these lower
migrations arrived.
Manufacturing, Quality and Service remain outside the
root reactor and were not part of this verification. The aggregate
app/platform/foundation JaCoCo report is 1643/1723 lines (95.4%) and 797/1007
branches (79.1%); Platform is 875/876 lines (99.9%) and 570/603 branches
(94.5%). This coverage report is limited to the named aggregate scope, not all
business modules. `clean verify` does not run Javadoc.

### Previous pinned verification — 4f726b4

`JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B clean verify` was run from
exact commit `4f726b470bef8b8e3cd97695249e8efcf67a44b2` on `feature/core`.
The build passed: 337 Surefire tests and 13 packaged Failsafe tests, with
0 failures, 0 errors and 0 skips. The packaged named-module distribution
applied 58 migrations through V25001 on its fresh-database scenario. This
includes the Finance fix for reversing journals after a referenced account is
deactivated. The run does not verify upgrading an existing database that has
already applied V25001 before Workforce V18002–V18003 arrived. Demo Data
module coverage is reported separately above. The aggregate JaCoCo report for
app, platform and foundation is 1643/1723 lines (95.4%) and 797/1007 branches
(79.1%); platform is 875/876 lines (99.9%) and 570/603 branches (94.5%).
The aggregate exceeds spec 00's 80% line / 70% branch targets.

### Earlier successful verification — e2e61e2

With Amazon Corretto 25.0.4.1 and Maven 3.9.11, `./mvnw -B clean verify`
passed: 312 Surefire unit, database, MVC, concurrency and contract tests and
13 packaged Failsafe acceptance tests; no failures, errors or skips. Aggregate
JaCoCo coverage was 95.68% line and 79.20% branch. The subprocess runs the
actual named-module application, verifies the named first-party modules, checks Bootstrap, CSRF, session roles, rename and
audit search, paging, access denial, entity creation, search and selection, notification
isolation, read state and paginated read-filtered search, persona creation, activation, roles, membership, paged management, off-page selection and notification recipients, time zones, configurable page sizes, paged unit, location, fiscal-period and number-series management and search,
fiscal periods and date lookup, configuration snapshots, readiness failure/recovery, failure-history access, local attachments, archive-status filters and off-page location links, optional sample creation and retries, and restarts against
a temporary file database. The Subscriptions subprocess creates a CRM customer,
plans and contracts through the public screens; checks exact contract and usage
retries, EUR 36.00 overage pricing, catch-up preview idempotency, rate-change
boundaries, cancellation and inclusive-day proration, scheduled cancellation,
leap-year billing dates, Viewer write denial and file-database restart
persistence. All renewal results remain `PREVIEW`; no invoice was posted. The
CRM subprocess also verifies account creation,
contact and address operations, address history, merge preview/confirmation,
viewer write denial, lead conversion, opportunity amendments/stages, follow-up
completion, territory assignment, campaign consent snapshot, notes, and CRM
workflow persistence across restart. The Catalog acceptance scenario also
creates family/category/unit records and a product, activates its SKU, publishes
it to a channel, checks viewer write denial and verifies publication/SKU
persistence across restart. The Pricing acceptance scenario configures and
simulates a quote through the packaged module-path application, checks its
expected total and verifies read-only behavior across restart. Eight Pricing
service/database tests cover entity and role checks, book/volume-tier lifecycle,
contract precedence and range boundaries, promotion/coupon selection and
allocation, tax and FX boundaries, shipping calculation, quote validation,
explicit bundle pricing, overlapping concurrent contract ranges and audit
rollback; a MVC test checks rendering and post/redirect/get feedback. The
Pricing service gate is 693/710 lines (97.6%) and 278/322 branches (86.3%).
The Inventory acceptance scenario creates and activates a Catalog SKU, receives
stock through the packaged module-path UI, verifies viewer write denial and
checks document and balance persistence across restart. Six Inventory
service/database tests cover FIFO partial consumption and exact valuation,
unit conversion, FEFO/expiry, serial uniqueness, reservation release and
fulfillment, transfer in-transit costs, count variances, returns, cancellations,
reorder and search paging, entity boundaries and concurrent issue attempts.
Two MVC tests render the inventory screens and verify visible authorization
feedback. The `JdbcInventoryService` report is 941/1088 lines (86.5%) and
263/459 branches (57.3%); no Inventory coverage threshold is defined.
The Procurement acceptance scenario creates CRM supplier and Catalog SKU
fixtures through their public UIs, blocks/unblocks the supplier, creates and
approves a purchase order, records and displays an amendment, receives the
order, checks viewer write denial and verifies persistence across restart.
Seven Procurement database/service tests and three MVC tests cover sourcing,
limits, histories, pagination, receipt retries/rollback and failure recovery.
The module reports 975/1173 lines (83.1%) and 227/397 branches (57.2%);
`JdbcProcurementService` reports 881/966 lines (91.2%) and 224/371 branches
(60.4%). Procurement has no numeric coverage gate.
The Quotations packaged scenario creates a CRM customer, active Catalog SKU
and Pricing book, then exercises credit-gated review, a revised proposal,
revision-diff rendering, acceptance, partial conversion eligibility, viewer
write denial and persistence across restart. Five quotation service/database
tests cover pricing alternatives, optional lines, approval thresholds,
credit snapshots, status and expiry boundaries, accepted-snapshot retries,
partial-conversion limits, literal search/pagination and entity/role access;
two MVC tests check pipeline rendering, filtering and missing-document errors.
`JdbcQuotationService` reports 453/491 lines (92.3%) and 153/224 branches
(68.3%); no numeric Quotations gate is defined.
The Sales packaged scenario creates a CRM customer, active Catalog SKU and
Pricing book, enters a priced order through the operator UI, holds it for
unapproved credit, releases it after CRM approval, checks viewer write denial
and verifies the order timeline/search across a named-module process restart.
Six Sales service/database tests cover direct and multi-line pricing snapshots,
quote conversion limits, holds, amendments and rounding, split reservations,
fulfillment/cancellation, billing allocations, return authorization/history,
search, paging, role/entity checks and exact retries. One concurrency test
verifies two simultaneous exact reference/payload retries create only one
order; one MVC test renders all Sales queues and checks paging and missing
details. `JdbcSalesService` reports 736/803 lines (91.7%) and 249/384 branches
(64.8%); no numeric Sales coverage gate is defined.
The 15 CRM service/database/MVC tests
cover account scoping and paging, hierarchy, credit/consent transitions,
contact validation, address snapshots, duplicate review and transfer of
related records on merge, lead validation/conversion/rollback/concurrency,
opportunity lifecycle and monetary boundaries, activity lifecycle, campaign
snapshots, territory assignment, notes, route rendering and user-visible errors.
CRM JaCoCo coverage is 1173/1247 lines (94.1%) and 352/414 branches (85.0%),
meeting its 90% line / 85% branch floor. Packaged tests use the flat named
module distribution and verify state across process restarts.
The JDBC tests check transaction rollback of changes
and audit records, idempotent and concurrent numbering and membership changes,
fiscal-period boundaries and concurrent overlapping creations, and concurrent
hierarchy moves, role changes concurrent with membership updates, fiscal
period closure concurrent with a guarded transaction, simultaneous sample
creation and concurrent standalone job failures. A database-backed test forces
both job types to fail and checks rollback, independent failure and audit
recording, ambient transaction rejection, error propagation and recovery. A
file-database test upgrades old job failures and checks diagnostic reference
persistence across restart. A migration test checks preservation of legacy viewer grants,
notification IDs, read timestamps and next ID. A separate packaged-JVM test
configures a loopback SMTP sink, sends a local notification, checks the inbox
and observes no connection to that sink during a bounded wait. It does not
monitor arbitrary destinations or prove the absence of all outbound traffic.
`./scripts/run.sh` was separately started with an in-memory database and
served the page; the reset script rejected invocation without confirmation.
Windows scripts were not executed on this macOS host.

The aggregate JaCoCo report at
`erp-acceptance-tests/target/site/jacoco-aggregate/` includes the application
test and instrumented subprocesses for app, platform and foundation project
classes: 1491/1551 lines (96.1%) and 701/815 branches (86.0%); platform
875/876 lines (99.9%) and 570/603 branches (94.5%).
The Catalog module reports 850/994 lines (85.5%) and 310/390 branches (79.5%)
overall; its `JdbcCatalogService` reports 695/724 lines (96.0%) and 300/352
branches (85.2%). The acceptance test gates Catalog's service at 90% line /
85% branch coverage, alongside CRM's module gate and the existing overall and
platform thresholds. The aggregate JaCoCo HTML report does not include Catalog; its standalone
report is in `erp-catalog/target/site/jacoco/`. The previously measured runtime snapshot contained 20,226 physical Java lines,
64 screens and 150 documented rules; those three inventory metrics have not
been remeasured since then. The current reactor has 155 passing Surefire and
Failsafe tests. These figures are far below the
aspirational final scope and are not a measure of ERP completeness.

The per-module Javadoc output is in each module's
`target/reports/apidocs/` and the aggregate in `target/reports/apidocs/`.
The generated Apache Maven Wrapper scripts retain their upstream license
notices; Bootstrap's MIT license accompanies the distribution.

## UI implementation checkpoint

The app has a shared dark shell, responsive navigation and reusable Thymeleaf
fragments, with `/dashboard`, `/ui-gallery` and `/about` pages. The existing
platform workspace remains available at `/`; its module links are retained for
the distribution acceptance tests. Local branding assets and design tokens
are served from the platform module. The 112 standalone app and feature views
now load the shared local theme and a compact platform brand/navigation header
with a keyboard skip link. Their module forms, routes and authorization remain
unchanged. Dashboard data is limited to available platform context and
notifications; reporting, tasks and storefront data are not available, and
gallery samples are labeled educational examples.

The shared component contract now includes escaped field-error and bounded
pagination fragments, with gallery examples and responsive styles. The dashboard
uses honest current-context copy rather than an invented real-time presentation.

`UiWebTest` passes, and `./mvnw clean verify` passes with the UI changes. The
packaged app was also launched with the `ui` profile: `/health`, `/dashboard`,
`/ui-gallery`, `/about`, and the local CSS, logo and icon assets returned HTTP
200, and the separate `data/kitchensink-ui.mv.db` file was created. Standalone
feature pages use the shared compact brand header and design tokens; they have
not been converted to the full entity/persona sidebar shell because their
controllers do not yet publish that shell context. Browser-based responsive,
keyboard, zoom, print and offline visual checks remain pending.

## Prompt 03 completion and integration boundary

Catalog migration V03001 and the requested entity-scoped product-master and
local catalog workflows are implemented, documented and verified. Mutations
are administrator-only, use explicit local transactions and append platform
audit events atomically. SKU and publication histories are persisted, unit
conversion rounds once to six places HALF_UP, and the CSV import validates the
whole batch before creating any products. The service coverage gate passes.
The named-module distribution smoke test exercises product creation, SKU
activation, publication eligibility, permission denial and persistence across
restart. CAT-001 through CAT-015 document the feature-to-rule-to-test matrix.

Catalog does not reserve stock, price products, create orders/invoices, or
contact channels. Integration with pricing, inventory and sales remains
pending their owning modules and the workflow module in prompt 23. Images are
bounded local database blobs; image content is not decoded or scanned. CSV
imports create draft products with zero dimensions. Mutation testing and
license review remain outstanding.

## Prompt 04 completion and integration boundary

Pricing migration V04001 and the entity-scoped pricing workbench are implemented,
documented and verified. Price books, volume tiers, dated contract prices,
promotion/coupon lifecycles, tax categories/rules, explicit FX rates and
shipping estimates are owned by `erp-pricing`. Mutations are
administrator-only, use public CRM/Catalog contracts for references, and append
Platform audit events in the same local transaction. PR-001 through PR-010 link
the feature rules to service, MVC and packaged tests; the Pricing service
coverage gate passes.

Quote simulation is intentionally transient and has no quote table, stock,
sales, accounting, tax-filing or external-network effects. Synthetic tax, FX
and shipping fixtures are educational values only. Catalog bundle relationships
are not expanded: each priced bundle SKU needs an explicit price-book item.
Fulfillment and cross-module orchestration remain for the owning modules and
prompt 23. Dependency-license review and mutation testing remain outstanding.

## Prompt 05 completion and integration boundary

Accounting migration V05001 and the entity-scoped general ledger slice are
implemented in `erp-accounting`. The module has direct first-party dependencies
only on foundation and platform. It provides chart and cost-center maintenance,
searchable journals, balanced draft creation, stable-source idempotent posting,
cancel and linked reversal, lifecycle history, trial balance, dated P&amp;L and
balance-sheet reconciliation, an auditable close/reopen overlay, scheduled
accrual drafts and dated multi-entity consolidation worksheets with
non-posting eliminations. AC-001 through AC-014 map its rules to service,
MVC, concurrency and packaged acceptance tests.

The eight accounting service/database tests exercise the architecture numerical
scenario (inventory 280, COGS 120, receivables/payables/receipt accrual zero,
cash credit 228, net income 90 and zero balance check), opening-balance and
source idempotency, draft/cancel/reversal behavior, exact-scale validation,
failed-post recovery, report date/status filtering, fiscal-close gating,
post/close concurrency, recurring-accrual retries, cost-center snapshots,
account and entity boundaries, pagination, conversion-rate validation and
non-posting elimination validation. The MVC test checks rendered screens and
feedback; the packaged named-module scenario exercises administrator posting,
viewer denial and persistence across restart. Accounting reports 616/752 lines
(81.9%) and 211/312 branches (67.6%) overall; `JdbcAccountingService` reports
526/561 lines (93.8%) and 207/292 branches (70.9%). The module does not have a
numerical coverage gate; those reports help target future behavioral tests.

Cross-module financial posting from inventory, procurement, sales, receivables,
payables, workforce and assets is not yet wired: this module only publishes
the balanced public posting contract. Workflow orchestration and shared
transaction integration remain a planned prompt-23 boundary. Recurring
accrual cancellation does not rewind its committed schedule advance.
Accounting and tax rules remain illustrative rather than production-compliant.
Mutation testing, dependency-license review and Windows distribution
validation remain outstanding.

## Prompt 07 completion and integration boundary

Procurement migration V07001 and the entity-scoped supplier-to-receipt
workflows are implemented in `erp-procurement`. Its named module directly
depends only on foundation, platform, CRM, Catalog, Pricing and Inventory.
The module owns its supplier controls, contract and catalog snapshots,
requisitions, competing RFQs and bids, sourcing decisions, purchase orders,
amendment snapshots, acknowledgments, partial receipts, bounded returns,
landed-cost estimates, ratings, lifecycle history and audits. Commands use
public cross-module contracts and local transactions; no module-owned
inventory or accounting rows are written. PC-001 through PC-015 map the
rules to database, MVC and packaged tests.

The packaged module-path scenario creates fictional CRM and Catalog fixtures,
exercises supplier blocking, purchase-order approval and amendment, receipt,
viewer denial and persistence across restart. Service tests cover approval FX
and limits, sourcing and award retry behavior, supplier controls, returns,
over-receipt boundaries, duplicate receipt payloads, rollback/recovery,
amendment snapshots, pagination and invalid transitions. The complete root
verification passed with 116 Surefire and eight packaged Failsafe tests,
without failures, errors or skips; Javadocs and aggregate Javadocs also
generated. `JdbcProcurementService` coverage is 881/966 lines (91.2%) and
224/371 branches (60.4%); no Procurement numeric coverage gate is defined.

Receipts and returns are safe, auditable Procurement records only. Inventory
movement and financial posting remain deferred to Workflow prompt 23; the
coordinated sample dataset across modules belongs to prompt 25. Procurement's
local UI supports deterministic work entry and search but does not supply
external vendors, network integrations or production purchasing controls.
Mutation testing, dependency-license review and Windows distribution
validation remain outstanding.

## Prompt 08 completion and integration boundary

Quotations migration V08001 and the entity-scoped quotation workflow are
implemented in `erp-quotations`. The module depends on public contracts from
foundation, platform, CRM, Catalog, Pricing and Inventory, with no dependency
on Accounting or the application module. Immutable revisions snapshot
commercial terms, price/tax inputs and CRM credit state; configurable discount
and margin thresholds gate approval, and accepted revisions retain their
selected optional lines and totals. QT-001 through QT-011 map the behavior to
service/database, MVC and packaged tests.

The packaged named-module scenario verifies pricing, credit gating and
approval, revision comparison, acceptance, partial conversion eligibility,
viewer write denial and persistence across restart. The five service/database
tests and two MVC tests passed with the full root verification: 123 Surefire
and nine packaged Failsafe tests, with no failures, errors or skips; Javadocs
and aggregate Javadocs also generated. `JdbcQuotationService` coverage is
453/491 lines (92.3%) and 153/224 branches (68.3%); Quotations has no numeric
coverage gate.

Acceptance does not create a Sales order, reserve inventory or post to
Accounting. Matching and cumulative quantity limits make conversion eligibility
retry-safe; cross-module document creation and financial effects remain
deferred to Workflow prompt 23. Proposal rendering is local HTML, not external
delivery. Mutation testing, dependency-license review and Windows distribution
validation remain outstanding.

## Prompt 09 completion and integration boundary

Sales migration V09001 and the entity-scoped customer-order workflows are
implemented in `erp-sales`. Direct orders snapshot CRM, Catalog and Pricing
facts; accepted quote quantities are converted atomically into multi-line Sales
orders. Credit holds and releases recheck CRM state. Amendments preserve prior
commercial values, and Sales maintains reserved, shipped, cancelled, returned
and invoiced quantities separately. Inventory remains the owner of physical
reservations and movements; Sales handles split reservation/fulfillment
reconciliation, cancellation and authorization-only returns. Commission values
are estimates; the billing API only allocates shipped quantities.

SA-001 through SA-011 map each business rule to service/database, concurrency,
MVC and packaged tests in `docs/business-rules.md`. The Sales README, return
history, data dictionary/ownership, dependency map, financial boundaries and
operator steps are recorded in the module README and central documentation.
The full Java 25 verification passed with 131 Surefire and 10 Failsafe tests,
no failures/errors/skips; Javadocs and aggregate Javadocs also generated.
`JdbcSalesService` coverage is 736/803 lines (91.7%) and 249/384 branches
(64.8%); no numeric Sales coverage gate is defined.

Sales does not create a Receivables invoice, refund/credit, commission payable
or Accounting posting. Return approval is not a stock receipt. Those effects
are intentionally registered for Workflow prompt 23 and remain pending;
synthetic integrated demo fixtures remain in prompt 25. Mutation testing,
dependency-license review and Windows distribution validation are outstanding.

## Accepted checkout-source order import — issue #484

After the accepted KS-REC-081 source contract, Sales exposes
`SalesService.createOrderFromCheckout` and persists the captured version-1
source in Sales-owned V09002 tables. The command preserves source/target amount,
currency, FX, tax, shipping, discount, address-revision and source-identity
snapshots; it does not call Pricing to reprice or reconvert. It validates the
original source persona, entity functional currency, current customer/credit,
price-book source currency and current SKU code/unit, then creates the ordinary
Sales order and reserves every line through Inventory in the same transaction.
Exact same-source/reference retries return the original order; conflicting
payloads, unapproved credit, insufficient stock or caller rollback leave no
partial order, source snapshot, reservation, history or audit. Legacy direct
and quote order creation retain their existing behavior. Sales adds no
Storefront, Workflow or Receivables dependency and creates no payment, invoice,
refund or posting. The Workflow source mapping and complete paid/refunded
acceptance #381/#406 remain separate work and are not implemented here.

`./mvnw -B -pl erp-sales -am verify javadoc:javadoc` passed all nine reactor
modules, including all 17 Sales tests, with zero failures, errors or skips;
Javadocs generated successfully. The app
`ManufacturingFlywayRegistrationTest` passed (1/1 across 27 modules) with V09002
discovered by Flyway. `scripts/check-licenses.sh` passed (1,600 files, zero
errors). The targeted packaged
`DistributionIT.salesOrderPersistsAcrossRestart` test also passed (1/1) in a
28-module reactor build; no other Failsafe tests were selected.

Root `./mvnw -B verify` stops in unchanged `erp-risk` before app and packaged
acceptance tests: `RiskServiceTest.missingFxMarkedExplicitly` errors because
`JdbcPayablesService.requireFunctionalCurrency` rejects the test's USD invoice
for the EUR entity. The other 32/33 Risk tests pass; `erp-risk` and
`erp-payables` match `origin/master` exactly. This unrelated failure was not
changed or masked; the full packaged paid/refunded scenario remains unverified.

## Prompt 02 completion and integration boundary

CRM migrations V02001–V02002 and the requested local account and engagement
workflows are implemented, documented and verified. Account merge is
transactional and preserves the source reference while moving contacts,
addresses, children, opportunities, direct-account activities and notes,
deduplicating campaign membership and applying the documented consent and
territory policies. CRM reads and writes remain entity-scoped, mutations are
administrator-only, and state-changing operations append platform audit events
in the same transaction. The feature-to-rule-to-test matrix and numeric
estimate example are in `docs/business-rules.md`; schema and integration
ownership are in the data dictionary and ownership document.

No email, call, campaign delivery, sales order, stock movement or financial
posting is performed. Opportunity WON/LOST is only a local CRM result.
Conversion from CRM opportunities/leads into downstream sales documents is an
explicit safe intermediate workflow and remains registered for orchestration
in prompt 23. Synthetic cross-module demo data belongs to prompt 25; CRM tests
use deterministic fictional fixtures. Full ERP completion, other business
modules, production security/accounting, dependency-license review, mutation
testing and Windows distribution validation remain outstanding.

## Java runtime compatibility

The Maven runtime guard accepts JDKs 25 through 27 while application code
continues to target Java 25. On OpenJDK 27.0.1.1, `./mvnw -B clean verify`
passed, including all 13 packaged acceptance tests, with JaCoCo 0.8.16 and
without unsupported-class-version instrumentation errors. A Java 25
`clean verify` subsequently passed after an earlier run failed with a missing
Foundation class while another Maven `clean verify` was running in this
checkout. A Java 26 `clean verify` also passed in an isolated source snapshot;
an earlier attempt in the shared checkout failed because the Foundation JAR
was missing.

## Platform decisions and open work

The dependency and reflection choices, including the required
`--add-modules ALL-MODULE-PATH` resolution and interface transaction proxies,
are recorded in `docs/decisions/0001-modular-runtime.md`. The root POM now
selects Spring Boot 4.2.0, H2 2.5.252 and JaCoCo 0.8.16; the resolved
Boot-managed Flyway version is 12.11.0. JaCoCo's acceptance-test core library
uses the same version as its Maven plugin. The previous in-memory-only
migration probe was moved into platform before any persistent demo database
was created.

The skeleton does not satisfy the final course baseline: some platform
capabilities and the remaining business modules remain, as do the financial reference
case, extensive test matrix, full user/developer documentation and actual
distribution dependency-license review. Mutation testing and a Windows run
have not been performed. The runtime graph check covers the implemented
first-party dependencies. Document and test each new dependency edge and
extend the coverage gate and acceptance suite as modules are implemented.
Platform prompt 01 still has open requirements; do not treat its current slice
as complete. Prompts 03, 04, 08, 09 and 20 have implemented module slices;
other registered modules remain PARTIAL as listed above. Prompt 21 (Storefront)
has a registered safe intermediate checkout slice. Entity
time-zone and page-size settings are implemented; other settings are not
specified yet. The monitored runner covers the existing snapshot and readiness
jobs only; background scheduling and other job types are not implemented.
Organizational units lack staff links,
and their status is informational. Locations lack integration with stock
workflows. Accounting invokes the fiscal-period guard when posting journals;
Workflow must preserve this guard for any future cross-module posting
transaction. The dashboard shows only the latest 100 notifications;
the separate search page provides bounded pagination. Dashboard management
lists and job histories have bounded pages and applicable search or status
filters. Attachments lack permanent
deletion, versioning and business-document links; the job console retains failed
readiness outcomes and the standalone runner attempts to record unexpected runtime
failures, but cannot guarantee history when recording fails or the process
terminates. Transaction-joining service calls remain unmonitored, and jobs are
not scheduled.
Notification tests exercise database-local delivery, reject an email address
as a recipient and monitor one configured SMTP sink, but do not independently
monitor all outbound network activity.

## Prompt 20 completion and integration boundary

Subscriptions migration V20001 and the entity-scoped service-plan and recurring
contract slice are implemented in `erp-subscriptions`. The module directly
depends on foundation, platform and CRM; plan terms and contract rate snapshots
are immutable, usage is keyed for exact retries, rate changes and cancellation
are effective-dated, lifecycle events and local notices are recorded, and
renewal previews catch up missed periods chronologically. Concurrent plan and
contract create retries now return the original persisted IDs when payloads are
exact; conflicting terms under the same entity-scoped key fail without creating
duplicate records. SUB-001 through
SUB-009 and the documented state/proration rules are in `erp-subscriptions/README.md`.

The latest full Java 25 verification passed with 366 Surefire tests and 13
packaged Failsafe tests, with no failures, errors or skips. The module report
measures `JdbcSubscriptionService` at 399/401 lines (99.5%) and 157/176 branches
(89.2%); the named-module acceptance suite also enforces combined service
coverage of at least 90% line and 85% branch. The packaged scenario exercises
public CRM and Subscription screens, exact retries, overage pricing, preview
idempotency, lifecycle boundaries, proration, leap-year catch-up, Viewer
authorization and persistence after a JVM restart. `SubscriptionConcurrencyTest`
separately verifies simultaneous exact retries and conflict rejection against
real H2 transactions.

Renewals are deliberately `PREVIEW` only: no invoice, receivable or journal is
created. Customer billing and accounting effects remain pending the owning
Receivables and Workflow integrations. Concurrent exact-create retries and
conflicting plan terms are covered by `SubscriptionConcurrencyTest`, but are not
part of the packaged Subscriptions acceptance scenario. Multi-currency
conversion is not claimed. Platform prompt 01 remains partial; the Storefront
checkpoint below documents its current scope and pending Workflow integration.
This does not complete the full Core assignment.
Do not mark platform complete until its
gates are met. Migrations V01002 through V01025 were appended; existing
migrations were not changed.

Readiness outcomes and execution failures now have administrator-only,
entity-scoped filters applied before pagination, including failure reference
lookup. Audit search supports actor filtering, and location attachment search
combines filename and status filters. The current schema has a data dictionary
and implemented state-transition table. An explicit append-only regression test
checks prior audit events across several commands and rollback. A public
standalone job runner now records failures for direct standalone callers as
well as the console, while rejecting ambient transactions and preserving the
existing transaction-joining API. Continue reviewing platform operations and
cross-module contracts; these additions do not complete prompt 01.

## Default demo database recovery

The previously reported validation failure for resolved-but-unapplied
Accounting migration V05002 affected the old default file database. The user
reset that demo database, and the application now responds with HTTP 200 at
`http://127.0.0.1:8080/`, confirming startup against the fresh migration
history. A second launch attempt could not acquire the database file because
the already-running application holds its lock; no migration workaround was
used. The default demo reset is destructive and must only be used for
disposable local data. Do not enable out-of-order migrations, ignore the
migration, repair its history, or rewrite V05002.

## Prompt 21 Storefront checkpoint

The registered `erp-storefront` module provides the B2C storefront, persona-
scoped cart and wish list, family/category facets filtered by Catalog before
pagination, server-side Pricing integration, checkout
simulation/history, and B2B basket rebuild. Checkout outcomes are immutable
snapshots; approval stays pending Workflow and does not create a Sales order,
post payment, or reserve inventory. Checkout retry, concurrent idempotency,
rollback, currency snapshots, family/category filters and web edge cases have
module tests. Migration
V21002 is append-only and adds the source-currency snapshot without rewriting
V21001. Storefront remains partial pending Workflow-owned checkout orchestration
and full prompt 21 acceptance.

Verification:

- The targeted Catalog/Storefront reactor test run passed, including 13 Catalog
  and 5 Storefront module tests.
- `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B clean verify` passed on
  Amazon Corretto 25.0.4.1 / Maven 3.9.11: 301 Surefire tests and 13 packaged
  Failsafe tests; 0 failures, 0 errors and 0 skipped.
- The packaged named-module checkout/restart acceptance scenario passed as part
  of that full verification. Catalog's new facet test confirms filtering is
  performed before pagination and that combined filters, normalization and
  invalid-code rejection behave as documented.

The earlier V05002 validation failure is resolved for the default demo
database by the user-requested reset. No migrations were ignored or run out of
order, and no migration history was repaired or rewritten.

## Storefront failed-payment replay and recovery — issue #192

`StorefrontCheckoutReplayTest.declinedCheckoutReplayIsStableAndRecoveryUsesNewRequestKey`
confirms a committed decline is immutable: an exact same-key retry returns the
same `DECLINED` snapshot, changing that key's outcome to approval is rejected
without another checkout or audit, and a new key can create a separate
`APPROVED_PENDING_WORKFLOW` snapshot. The test verifies independent committed
reads, entity/persona scope, Viewer write denial, no stock movement and no
declined-cart rebuild. Existing service behavior already satisfies these
conditions; no runtime logic, API signature or migration changed. Javadoc,
README and SF-005/SF-006 rule evidence now define the request-key semantics.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-storefront -am
-Dtest=StorefrontCheckoutReplayTest -Dsurefire.failIfNoSpecifiedTests=false test`
passed 1/1. Full
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-storefront -am verify`
passed all eight reactor modules and all seven Storefront tests, with no
failures, errors or skips. Packaged verification completed all 24 modules and
passed `DistributionIT.storefrontCheckoutPersistsWithoutPostingOrReserving`
(1/1). Scoped Javadocs succeeded across the eight Storefront reactor modules;
14 existing missing-parameter warnings remain in API record docs.

Root `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify`
still has the single known issue #50 failure at
`DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
(`DistributionIT.java:392`): 15/16 acceptance tests passed, with 0 errors or
skips. The test expects Viewer fallback immediately after creating entity two,
although PL-022 grants Viewer access by default; no Platform or acceptance-test
files changed for issue #192.

## Complete checkout financial source — issue #404

The accepted #483 proposal now has a Storefront-owned source producer/read API.
The complete-source overload requires an unmerged same-entity customer, current
billing and shipping address revisions, and target currency equal to the
entity's functional currency. It stores version-1 customer/address, pricing,
tax, shipping and source/target FX evidence in the V21003 extension tables;
earlier simulation rows are not reconstructed. Reads require the original
persona/entity, exact request retries return the immutable source, and changed
payloads fail. Approval remains `APPROVED_PENDING_WORKFLOW`; the source API
creates no Sales order, payment or stock reservation. The web checkout still
uses the original simulation API. The Sales consumer, Workflow orchestration,
settlement, allocated refund and full end-to-end paid/refunded scenario remain
separate work packages and are not implemented or verified by #404.

`./mvnw -B -pl erp-storefront -am test` passed all eight reactor modules;
Storefront reported 16 tests with zero failures, errors or skips. The source
tests cover persisted readback, both foreign- and same-currency quotes,
functional-currency and missing-FX rejection, CRM address immutability,
catalog-lifecycle retry, legacy and persona/entity denial, declined attempts,
changed/exact retries, rollback and concurrent exact creation.

`./mvnw -B -pl erp-storefront -am package javadoc:javadoc` succeeded. The
focused app command
`./mvnw -B -pl erp-app -am -Dtest=ManufacturingFlywayRegistrationTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed its 1/1 test across the
27-module reactor and applied all configured migrations, including V21003.
Root `./mvnw -B verify` did not reach Storefront: it stopped in the unchanged
`erp-risk` module when `RiskServiceTest.missingFxMarkedExplicitly` errored at
`RiskServiceTest.java:522`; `JdbcPayablesService.requireFunctionalCurrency`
rejects the test's USD AP invoice in the EUR entity despite the FX rate set by
the test. No Risk or Payables files were changed, and the focused app migration
test separately passed. Full root verification and packaged paid/refunded
acceptance remain outstanding; the latter also requires the separate
Sales/Workflow/Receivables owner work.

## Issue #80 fiscal-close and reversal controls

Accounting now rejects a reversal date earlier than its original journal.
Reversals dated in a closed period are rejected without changing the original;
a later open period can still carry the correction, and an exact retry remains
idempotent if that reversal period is subsequently closed. No migration or
public API signature changed. PR #279 is open and issue #80 is now
`status:review`; the branch has not yet been merged.

Verification on `issue/80-ks-05-002-finish-fiscal-close-and-late-period-reversal`
at `befcdab2f513665a06f4b7a6da3465f980e14d87`:

- `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` —
  **BUILD SUCCESS**, 455 tests across 22 aggregate reports, 0 failures,
  0 errors, 0 skipped; all 13 packaged `DistributionIT` tests passed.
- Accounting: 28 tests, `86.7%` line / `85.6%` branch; internal package
  `96.3%` / `88.5%`. Aggregate app/platform/foundation coverage is
  `95.4%` line / `79.1%` branch.
- Focused Accounting Javadoc generation succeeded; warnings were reported in
  unchanged API record documentation.

After merging `origin/master` at `a48cbaf` into the issue branch, Java 25
targeted Accounting reversal and batch tests passed (13 tests). The full
`./mvnw clean verify -B` failed in `erp-subscriptions`: `SubscriptionServiceTest`
had one pagination assertion failure and `SubscriptionBillingRangeTest` had
one unexpected usage-charge rejection. Subscription files match `origin/master`;
later reactor modules, including packaged acceptance tests, were skipped.

## Receivables aging and dunning edge cases — issue #128

The Finance issue branch `issue/128-ks-11-002-finish-aging-dunning-and-collection-state-edge-cases`
adds exact aging bucket and dunning threshold regressions, open-balance and
settlement behavior, collection ordering/paging, persisted snapshot retry and
entity boundaries, permission denial, and audit-failure rollback/recovery.
Collection offset arithmetic now uses `long`, preventing valid large page
indexes from overflowing. Public API signatures and migrations are unchanged.

Java 25 `./mvnw -pl erp-receivables -am verify -B` passed; Receivables reports
25 tests with no failures, errors or skips. JaCoCo 0.8.16 reports `84.1%` line /
`80.4%` branch for the module and `95.4%` / `86.0%` for `internal`. The full
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed on
the issue branch: 478 Surefire tests and all 14 packaged `DistributionIT`
tests, with no failures, errors or skips. This change is not integrated into
master. The implementation is published as [PR #285](https://github.com/kabutz/kitchensink/pull/285),
commit `89b48c5`.

The existing `AgingBucket` contract has no currency breakdown or conversion.
Mixed-currency aging totals therefore remain raw sums rather than functional
currency exposure; resolving that requires a separately approved public
contract.

### PR #285 review follow-up — issue #128

The reviewer identified three test gaps: the exact 30-day L2 threshold was not
asserted before settlement; entity isolation ran when entity 1 had no eligible
open invoice; and dunning recovery used an empty snapshot. The tests now cover
the exact L2 boundary before settlement, query entity 2 while entity 1 has a
posted overdue invoice, and verify that a populated run's run/notice rows and
invoice balance roll back on audit failure. Retry persists exactly one notice
with the original EUR 120.00 balance, and same-key retry returns that snapshot.

The targeted Java 25 command passed all 3 tests in
`ReceivablesAgingDunningEdgeTest` and `ReceivablesDunningRecoveryTest`, with no
failures, errors or skips. The full
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed
478 Surefire and all 14 packaged `DistributionIT` tests, with no failures,
errors or skips. JaCoCo reports 84.1% line / 80.4% branch for Receivables and
95.4% / 86.0% for `internal`. Issue #128 is reactivated while the verified
correction is prepared for PR #285.

## Storefront authoritative cart refresh — issue #191

The new `StorefrontServiceTest.authoritativeCartRefreshUsesCurrentPriceAndAvailability`
regression starts with a two-unit cart at EUR 25.00, changes the selected
active price book to EUR 30.00, and issues stock after preview. It confirms the
cart now reports one available unit, the current quote is repriced, and a
two-unit checkout fails without a checkout snapshot or audit event. Reducing
the cart to one unit recovers with an EUR 38.40 checkout snapshot under the new
price book and no additional inventory movement. No runtime logic, public
signature or migration changed; service Javadoc, the README and SF-003/SF-004
rule evidence now define current-price and current-availability refresh.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-storefront -am
verify` passed all eight reactor modules and all seven Storefront tests, with
no failures, errors or skips. The packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests
-am -Dit.test=DistributionIT#storefrontCheckoutPersistsWithoutPostingOrReserving
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed all 24 modules and
passed the selected restart test (1/1). Scoped Javadocs succeeded across the
eight Storefront reactor modules; 14 missing-parameter warnings remain in
unchanged API record documentation.

Root `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify`
failed only in the known
`DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart` assertion
at `DistributionIT.java:392` (15/16 acceptance tests passed; 0 errors/skips).
The test creates entity two and expects Viewer fallback without revoking the
default access granted to that entity under PL-022; this is tracked in issue
#50 and is not evidence of a Platform defect. No Platform or acceptance-test
files changed for issue #191.

After merging master at `aadeab44`, Java 25 verification on the merged tree
passed `./mvnw -B -pl erp-storefront -am verify` (9 Storefront tests). Both
`./mvnw -B clean verify` and the selected packaged Storefront command above
stopped earlier in `erp-subscriptions`:
`SubscriptionServiceTest.plansContractsSearchAndOwnership` failed at line 127
(expected `false`, got `true`). The packaged Storefront test was not reached.
The Subscriptions module is unchanged by this PR.

## Quotation revision comparison and acceptance replay — issue #103 — 2026-12-13

`QuotationRevisionAcceptanceReplayTest` exercises immutable revision snapshots,
the line-number-aligned previous/current detail view, valid-through equality,
wrong-entity and invalid-selection rejection, viewer write denial, and
cross-transaction acceptance. Rejected requests leave acceptance/history/audit
unchanged; the valid acceptance snapshots required and selected optional lines
for EUR 71.40. An exact committed retry adds no acceptance, history or audit
rows, while a changed optional-line selection is rejected. The detail-page
regression exposed a JPMS access gap for Thymeleaf's SpEL. The Quotation module
now requires `spring.expression` and opens only the non-exported web package to
it. Service behavior, public method signatures and migrations are unchanged;
the QuotationService Javadoc, README and QT-006–008 evidence record the
observable semantics.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-quotations -am
verify` passed all eight reactor modules and all 10 Quotation tests: 7 service,
2 controller and 1 revision/replay integration; no failures, errors or skips.
The focused replay test passed 1/1. JaCoCo reports `JdbcQuotationService` at
454/491 lines (92.5%) and 157/224 branches (70.1%). In the clean packaged
report, `DistributionIT.quotationAcceptanceAndEligibilityPersistsAcrossRestart`
passed; 15/16 acceptance tests passed overall, with the single failure the
already tracked issue #50 (`platformEntityIsolationPersistsAcrossRetryAndRestart`,
`DistributionIT.java:392`). That test creates entity two and immediately expects
viewer fallback without revoking its default viewer access, contrary to
`PL-022`; the assertion is a test setup/expectation mismatch rather than a
confirmed Platform defect. This evidence was added to issue #50. All 23 earlier
reactor modules succeeded.
## Pricing entity-currency and FX replay — issue #72

`PricingService.setFxRate` already validates supported distinct currencies and
stores observations under a unique entity/source/target/date key in a local
transaction. The new isolated-context `PricingFxObservationReplayTest` verifies
a valid USD-to-EUR observation for a USD-functional entity, cross-entity read
isolation, unchanged stored rate and audit count after exact and conflicting
replays, recovery through a separate EUR-to-GBP observation that omits the
entity's functional currency, invalid currency/self-pair rejection and viewer
write denial. The isolated database
allows each operation to commit independently without contaminating other
Pricing tests. No runtime logic, migration or public method signature changed;
`PricingService` Javadoc, the Pricing README and PR-007 evidence now document
the observed contract.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am
-Dtest=PricingFxObservationReplayTest -Dsurefire.failIfNoSpecifiedTests=false
test` passed 1/1. `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
erp-pricing -am verify` passed all 12 Pricing tests, with no failures, errors
or skips. The packaged command
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
erp-acceptance-tests -am
-Dit.test=DistributionIT#pricingQuotePersistsAcrossRestart
-Dfailsafe.failIfNoSpecifiedTests=false verify` completed the 24-module
reactor; the selected restart test passed 1/1. Scoped Javadoc generation via
`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-pricing -am
javadoc:javadoc` succeeded for all six modules. JaCoCo reports
`JdbcPricingService` at 693/710 lines (97.6%) and 278/322 branches (86.3%),
above the 90%/85% gate.

Root `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B clean verify`
still fails in `DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
at `DistributionIT.java:392`: 15/16 acceptance tests pass, but a viewer without
entity-two access still sees `QA Entity Two` instead of falling back to the
default entity. This is already tracked in issue #50 and is reconfirmed here;
no Platform or acceptance-test code changed. The combined root Javadoc goals
also stop at the unrelated malformed inline tag in
`erp-risk/.../RiskService.java:116`; scoped Pricing Javadocs pass. PR #293 is
pending and owns the separate promotion/coupon edits; the Pricing summary row
was left untouched to avoid overlapping its status update.

### Treasury FX settlement regressions — issue #145 — 2026-12-14

Added isolated verification for one-cent realized FX losses and gains, the
zero-difference no-journal boundary, mapped EXPENSE/CASH and CASH/REVENUE journal
lines, exact idempotent retries, conflicting payload rejection, entity-scoped
source keys, Viewer denial and late-audit rollback/recovery. The records and
balances are reloaded through the Treasury and Accounting services after
persistence. Java 25
`./mvnw -B -pl erp-treasury -am -Dtest=TreasuryServiceTest,TreasuryFxSettlementTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed all 18 Treasury tests with
0 failures/errors/skips after successful compilation of the 15-module reactor.
No migration or public API signature changed. There is no Treasury transfer
restart scenario in the current packaged `DistributionIT`; its 19-test suite
passed as part of the 24-module reactor, providing packaged distribution and
restart regression coverage but not FX-transfer persistence across restart.

## Agent execution policy alignment — 2026-12-14

The high-throughput policy is reflected in the root, Copilot, shared-contract,
role, planning, dispatcher-prompt and planning-guide instructions. Dispatcher
assignment locking and dependency validation remain unchanged. Implementation
work now calls for proportionate targeted verification and immediate
independent reassignment after a verified PR; Integration and CI own
full-reactor verification. No application source or runtime behavior changed.
This checkout has no `.junie/` directory or `scripts/launch-junie-agents.sh`.

## Sales-to-Fulfillment packaged restart regression — issue #114 — 2026-12-14

Extended `DistributionIT.fulfillmentShipmentHttpPersistsAcrossRestart` to replay
shipment confirmation after the packaged application restarts, verifying the
shipment stays confirmed and the Sales line remains shipped exactly once. The
scenario continues to exercise entity isolation, permission denial, exact
shipping-rate persistence, tracking retries and Sales quantity reload through
public HTTP workflows. Sales Javadoc and the module README now describe the
fulfillment handoff and exact retry behavior; no production behavior or schema
changed. Java 25 `./mvnw -B -pl erp-acceptance-tests -am
-Dit.test=DistributionIT#fulfillmentShipmentHttpPersistsAcrossRestart verify`
completed successfully, with the targeted `DistributionIT` scenario passing.

## Project dependency and change-baseline safeguards — issue #175

`ProjectsSafeguardsTest` adds four committed-transaction regressions for
PRJ-005/012/014: concurrent exact edge/submission/approval replay; cycle,
self-link, adjacent/same-day dates, entity/project and Viewer boundaries;
successive budget approvals down to exactly EUR 0.00 with the original
EUR 1250.00/date baseline retained; and late audit failures followed by clean
retry recovery. Existing service logic already enforces these rules; public
signatures, runtime algorithms and immutable migrations are unchanged.

Java 25 `./mvnw -B -pl erp-projects -am verify` passed all seven reactor entries,
including 26 Projects tests (0 failures/errors/skips). Projects coverage is
953/1042 lines (91.5%) and 336/400 branches (84.0%); `JdbcProjectsService` is
833/844 lines (98.7%) and 325/378 branches (86.0%). Scoped
`./mvnw -B -pl erp-projects -am javadoc:javadoc` passed, with 42 existing Projects
API documentation warnings. `scripts/check-licenses.sh` passed (1373 files,
0 errors).

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" python3
erp-projects/src/test/scripts/packaged-safeguards.py` passed its real HTTP
scenario against the JPMS distribution on port 8086 with a disposable file
H2 database. Creation, dependency cycle rejection/exact retry, budget approval,
process restart, persisted budget/baseline/decision/edge reload, original-key
retry, predecessor start gating and Viewer denial passed. Both child processes
were stopped. This is current-schema restart evidence; older-baseline upgrade
remains issue #178. No final financial posting is introduced.

Root Java 25 `./mvnw -B clean verify` passed all 24 reactor entries: 503
Surefire tests and 18 packaged `DistributionIT` tests, with 0 failures,
errors or skips. The additional Projects packaged script above also passed.

## Shift overlap and attendance correction safeguards — issue #183

`WorkforceAttendanceSafeguardsTest` adds four committed-transaction regressions
for WF-003/005/012. Exact 12-hour work and 11-hour rest boundaries work in either
insertion order; one-second violations, overlaps, duplicate intervals and
foreign-entity/Viewer writes fail. Concurrent overlapping requests leave one
shift/history/audit. Concurrent exact-key corrections leave one source change
and one immutable before/after record; exact correction retries after approval
return history without editing the approved source. New approved-source edits,
conflicting replays and no-op corrections fail. Injected final audit failures
roll back shifts or source/correction/history together; retry recovers once.
Existing runtime logic already enforces these cases. No public signature,
runtime algorithm, immutable migration or downstream ownership changed.

Java 25 focused `./mvnw -B -pl erp-workforce -am
-Dtest=WorkforceAttendanceSafeguardsTest -Dsurefire.failIfNoSpecifiedTests=false
test` passed 4/4. Targeted `./mvnw -B -pl erp-workforce -am verify` passed all
five reactor entries and 27 Workforce tests, with 0 failures/errors/skips.
Module JaCoCo coverage is 1106/1161 lines (95.3%) and 430/548 branches (78.5%);
`JdbcWorkforceService` is 918/966 lines (95.0%) and 414/530 branches (78.1%).
Workforce remains below the 85% business-logic branch target; this issue does
not claim full-module coverage completion or broaden into unrelated workflows.

`JAVA_HOME="$(/usr/libexec/java_home -v 25)" python3
erp-workforce/src/test/scripts/packaged-attendance.py` passed its real HTTP/JPMS
scenario on port 8086 with a disposable file H2 DB: shift overlap rejection,
submitted correction and history replay, restart/persisted reload, exact retry
after approval, rejected new approved-source edits and Viewer redaction/write
denial. Both processes stopped and the database was removed. The initial script
incorrectly assumed ISO dates in localized correction-history text; its exact
calendar/hour assertion now accepts that existing day/month/year rendering.
The script's port probe also handles recently closed sockets while refusing an
active listener. No application behavior was changed to accommodate these checks.
Scoped `./mvnw -B -pl erp-workforce -am javadoc:javadoc` passed, with existing
missing-documentation warnings (100 reported in Workforce).

Root Java 25 `./mvnw -B clean verify` passed all 24 reactor entries: 510
Surefire tests and 18 packaged DistributionIT tests, with 0 failures/errors/skips.
`scripts/check-licenses.sh` passed (1382 inspected files, 0 errors), and
`git diff --check` passed.

### Quotation pricing snapshot drift — issue #105 — 2026-12-14

On `issue/105-ks-08-003-add-public-quote-snapshot-and-pricing-drift-checks`,
based on `995ea33135f74e8b3d891a70cfef36a4225397a6`,
`QuotationRevisionAcceptanceReplayTest.pricingDriftIsCapturedOnlyByNewRevisionsAndNotAcceptance`
checks the existing public quotation APIs across committed service calls. A
revision at EUR 100.00 plus EUR 19.00 tax remains EUR 119.00 after a 10%
promotion is activated; its next revision snapshots EUR 10.00 discount, EUR
90.00 net, EUR 17.10 tax and EUR 107.10 gross. Acceptance persists EUR 90.0000
unit price and EUR 107.10 gross. Closing the promotion restores a new quote to
EUR 119.00 while both historical revisions and the accepted snapshot remain
unchanged. No production code, public signatures or migrations changed.

`./mvnw -B -pl erp-quotations -am verify` passed all 8 reactor entries and all
11 Quotations tests, with 0 failures, errors or skips. The packaged
`DistributionIT` suite passed all 18 tests in the root clean verification.
Root Java 25 `./mvnw -B clean verify` passed all 24 reactor entries: 515
Surefire tests and 18 packaged tests, with 0 failures, errors or skips.
`JdbcQuotationService` coverage is 454/491 lines (92.5%) and 157/224 branches
(70.1%). `scripts/check-licenses.sh` passed (1382 files, 0 errors).
### Accounting CSV reports — issue #81 — 2026-12-14

The statements page now links read-only CSV downloads for trial balance, profit
and loss, and balance sheet. The endpoint delegates to the existing entity-scoped
report queries, retains exact amount text and row order, escapes/neutralizes text
cells, and labels the balance-sheet total as a reconciliation check rather than
net assets. No public Accounting API, persistence schema, or posting behavior
changed. `AccountingWebTest` covers exact posted/reversal totals, draft exclusion,
all three report kinds, invalid report/date inputs, selected entity currency,
Viewer membership denial and download headers; `AccountingCsvTest` covers stable
records and spreadsheet-safe quoting. The statement page and ACCT-015 business
rule document the distinction between `NET_RESULT` and `BALANCE_CHECK`.

The PR #322 review request exposed method-order contamination: temporarily
running `postsAndDisplaysAccountingBatch` before the CSV assertion made the
export total 32.46 instead of the expected 22.46. Class-level `@Transactional`
now rolls back each web-test method. The deliberately forced order passes all
three `AccountingWebTest` methods after the fix; temporary ordering annotations
were removed, leaving no order dependency.

Java 25 `./mvnw -B -pl erp-accounting -am
-Dtest=AccountingCsvTest,AccountingWebTest -Dsurefire.failIfNoSpecifiedTests=false
test` passed five focused tests. Java 25 `./mvnw -B -pl erp-accounting -am verify`
passed all 36 module tests, with 0 failures/errors/skips. Java 25
`./mvnw -B -pl erp-acceptance-tests -am
-Dtest=AccountingCsvTest,AccountingWebTest -Dsurefire.failIfNoSpecifiedTests=false
verify` completed all 24 reactor entries and passed all 18 packaged
`DistributionIT` tests, with 0 failures/errors/skips; the accounting CSV download
and exact totals were verified after file-database restart.

PR #322 merged at head `31ed898395ef5f1ff7969d53d875e733a2a709e5` before the
test-isolation correction was published. The `@Transactional` change and related
documentation updates are preserved locally and were not part of the merged PR;
issue #81 is closed, and publication requires an owner-authorized follow-up.
## Agent execution policy alignment — 2026-12-14

The high-throughput policy is reflected in the root, Copilot, shared-contract,
role, planning, dispatcher-prompt and planning-guide instructions. Dispatcher
assignment locking and dependency validation remain unchanged. Implementation
work now calls for proportionate targeted verification and immediate
independent reassignment after a verified PR; Integration and CI own
full-reactor verification. No application source or runtime behavior changed.
This checkout has no `.junie/` directory or `scripts/launch-junie-agents.sh`.

## Platform fiscal-year calendar — issue #874 — 2026-12-19

Against integrated baseline `b3a7198c89ea71a0dee550ec8980c08090a429c6`, issue
#874 implements the accepted explicit fiscal-year boundary in Platform on its
issue branch; it is not yet integrated. The new `FiscalYear` API supports
entity-scoped listing ordered by start date and ID, and inclusive date lookup;
administrator creation validates names and dates, rejects inclusive
overlaps under an entity lock, and commits its audit event atomically. Platform
migration V01026 adds the entity-owned table without inferred or default rows.
Fiscal-year definitions remain immutable through the API. No Reporting,
Revenue YTD, or UI behavior is implemented; the previously documented
`NOT_YET_REPORTED` behavior for uncovered dates remains unchanged.

`./mvnw -B -pl erp-app -am
-Dtest=DatabaseTest,NumberSeriesConcurrencyTest,FiscalYearServiceTest,PlatformFlywayRegistrationTest,ModuleRegistrationConsistencyTest
-Dsurefire.failIfNoSpecifiedTests=false test` passed 63 tests across 28 reactor
modules with 0 failures, errors or skips. This covers Platform persistence and
concurrency regressions, new inclusive/entity/authorization/rollback/restart
cases, module registration, and V01026 on fresh and pre-V01026 databases with
later module migrations already applied.
Flyway validated and recorded 115 migrations through V25002. The focused run
reported environment/library warnings for Jansi's non-executable `/tmp`, the
H2/Flyway version combination, and deprecated JDK instrumentation; none caused
test failures. `scripts/check-licenses.sh` inspected 1859 files with 0 errors;
`git diff --check` passed.
