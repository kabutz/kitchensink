<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fictional company demo data

AI-generated educational example. Not production software.

Use the administrator persona and visit `/demo-data`, choose a size (Small is the
default) and an end date (default: today, never in the future), then **Load
fictional demo data**. Alternatively launch the named-module distribution with
`--erp.demo.profile=SMALL` or `--erp.demo.profile=MEDIUM` and optionally
`--erp.demo.end-date=2026-01-01`. Normal startup never seeds.
After loading, select DEMO-MFG, DEMO-WHOLESALE or DEMO-RETAIL in the entity switcher.
Existing entities and records are preserved. Repeating the same recipe, size and end
date returns the original manifest and changes nothing. Different parameters fail;
use a separate database for another size or date. No automatic reset is available.
Sizes, parts, progress, determinism and the load-time measurement are described in
[`docs/demo-data-loader.md`](../docs/demo-data-loader.md).

## Tests: normal build equals TINY, slow tests on demand

The default build loads only the test-only `TINY` size (66 products, 30 customers, 6 suppliers; every kind of record the
parts create). The service rejects it unless `kitchensink.demo.allow-tiny=true` (set only by tests); the page and
`--erp.demo.profile` never offer it. Everything that seeds Small or Medium is tagged `slow` and excluded by default; run it
with `-Pslow` (the nightly run does). Tiny tests: `DemoDataTinyTest` (determinism, end date, 26 scenarios, rejection without the
property), `DemoDataSeedSafetyTinyTest` (audit-failure retry, conflicts, restart, concurrency), `DemoDataTinyPageTest` (page flow).
Slow: `DemoDataServiceTest`, `DemoDataSeedSafetyTest` (same checks at Small, via `AbstractSeedSafetyTest`),
`DemoDataMediumProfileTest`, `DemoDataDeterminismTest`, `DemoLoadTimingTest`. Content packages must test their part at TINY.

## Resetting the local default database

The demo page has no reset endpoint and does not delete database files. To reset
the default local database, stop the application and, from the repository root
after packaging, run [`scripts/reset-demo.sh`](../scripts/reset-demo.sh) with
`--confirm`. On Windows use [`scripts/reset-demo.cmd`](../scripts/reset-demo.cmd)
with the same flag. The guarded scripts remove only `kitchensink.mv.db` and its
trace file from the resolved default data root; they do not reset a separately
configured datasource. Back up data you need to keep and follow the
[operator backup/reset guide](../docs/operator-guide.md#back-up-and-restore-local-data).

The first usable spec 25 slice includes:

| Created records | Small | Medium |
| --- | ---: | ---: |
| New fictional legal entities (EUR / GBP / USD) | 3 | 3 |
| Warehouses / showroom locations | 6 / 4 | 6 / 4 |
| SKUs (total / active in channels) | 1,200 / 1,200 | 4,000 / 1,200 |
| Customer accounts / with contact and address | 800 / 800 | 2,500 / 300 |
| Supplier accounts / with contact | 60 / 60 | 200 / 60 |
| Active trade / retail books | 3 / 3 | 3 / 3 |
| Active B2C catalog publications | 3 | 3 |
| Physical stock movement documents | 66 | 66 |
| Partially received purchase orders | 3 | 3 |
| Open monthly fiscal periods | 24–25 per entity | 24–25 per entity |
| Opening ledger accounts | 6 | 6 |
| Opening-balance journals | 3 | 3 |
| Customer quotations (draft / submitted for review) | 3 / 3 | 3 / 3 |
| Direct customer sales orders (DRAFT / ON_HOLD) | 3 / 3 | 3 / 3 |
| Customer projects / planned tasks | 30 / 60 | 100 / 200 |
| Fictional employees / teams | 30 / 3 | 100 / 3 |
| Discoverable guided scenarios | 26 | 26 |

Master-data volume follows spec 25; transactional history is curated, not the full
full-volume history. Medium scales master data while
keeping the same curated transaction/scenario set. Each entity has one non-posting
two-sink draft and one one-sink quote submitted for administrator review. Submission
records quotation lifecycle history only; neither quote creates an order, reservation,
or journal.
Each entity also has two separate one-sink direct Sales orders with current Pricing
and tax snapshots. `DEMO-SO-001` remains a `DRAFT`; `DEMO-SO-CREDIT-001` is submitted
against the customer's `UNASSESSED` CRM credit state and becomes `ON_HOLD` with
append-only Sales history. The held order has no reservation, shipment, invoice, or
journal. Both quote valid-through dates are at least 30 days after the quotation
service's current UTC date so the quotes remain actionable even when the selected
historical seed date is in the past; other scenario dates still derive from the
requested reference date.
Small seeds 10 and Medium 33 `ACTIVE` customer-linked projects per
entity (30 / 100 total), each with two `PLANNED` tasks (60 / 200
total). Project start dates use a deterministic offset of zero to 29 days after the
end date; each has a 1,500.00
functional-currency budget ceiling. Task hours are plans, not attendance; no work,
approved costs, billing preview, invoice, or journal is recorded.
Small seeds 10 and Medium 33 or 34 fictional employees per entity
(30 / 100 total), assigned to one entity-owned operations team. Their display
labels and illustrative hourly rates contain no real personal, banking, or tax
details. The directory is available at `/workforce`; no time entries, expenses,
payroll run, or journal is created.
Only the three opening-balance journals are posted. No sales or purchase invoices,
payment journals, stock-cost journals, assets, subscriptions, production orders or
service tickets are seeded. Required Workflow, Quality, Service and Reporting
orchestration is absent. This is not completion of spec 25.
Spare/assembly categories identify catalog records, not fabricated manufacturing.
All names/identities are invented; emails use example.invalid; no external call.
The content so far needs no random numbers: versioned integer sequences fix
references, names, units, prices and distribution. The loader still provides one
seeded generator per part (`DemoLoadContext.random`) for later packages; it depends
only on version, size, end date and part key, never on the wall clock. The SHA-256
fingerprint identifies recipe version, size and end date (not generated DB IDs). A
changed recipe requires a new version.
Medium keeps all target SKU and customer accounts, while keeping only 400 (+ up to two)
channel-ready SKUs and detailed contact/address records for the first 100 customers
per entity; supplier contacts cover the first 20 suppliers per entity. Medium's 4,000
SKUs include 669 spare parts and 169 manufactured assemblies, following the same
category proportions as Small.
Recipe `loader-engine-v11` does not upgrade or reseed a database containing an earlier
recipe; preserve that run and use a separate fresh database to load the updated recipe.

## Fiscal periods and opening balances

Each new entity receives open, inclusive calendar-month posting periods covering the
24-month history window. The first and last periods are clipped to the selected
history dates; periods remain open for later demo parts. Platform creates every
period through its public API.

Accounting creates `1000 Cash in hand` and `3000 Opening equity` and posts one
balanced, idempotent `OPENING` journal per entity on the first history date. Each entry is
100,000.00 in that entity's functional currency and uses
`AccountingService.postOpeningBalances`. This is a general-ledger opening only,
for physical cash-in-hand rather than a Treasury bank account or business
transaction. No receivable, payable or stock-cost balances are fabricated in
this part; it asserts no bank balance.

## Physical and purchasing examples

Each entity has opening stock for 20 SKUs, two serialized units, one dated lot,
five reserved sink units, four valve cartridges in transit, a partial FIFO issue,
an open count and an unstocked reorder shortage. Twenty-six named scenarios link real
records, including both quotation states, a Sales draft, a credit-held Sales order,
a planned customer project, and the fictional employee directory. Their initial-state
text does not claim that later operator changes are reflected. Follow the scenario's
entity context before opening the link.

Per entity opening layer value is 7,584.00. Issue 3 seal kits at 14 = 42.00;
transfer 4 valve cartridges at 13 = 52.00. Remaining on-hand value = 7,490.00,
with 52.00 in transit. Reserved sink stock is 20 on hand / 5 reserved / 15 available.
The PO has 10 ordered at 40, 4 purchasing-received, 6 outstanding. Its receipt does
not also receive stock. These examples are physical/purchasing only, pending
transactional accounting. The separate opening-balance entry is not derived from
these stock or PO examples; no transaction journals or invoice results are fabricated
to hit volume targets.
Illustrative pricing tax is 20%; it is not statutory advice or a posted tax result.

## Transactions, recovery and migration

DEMO-01: seed-control row lock plus one REQUIRED transaction serializes concurrent
attempts. A database lock timeout is retried in fresh transactions with bounded
backoff for up to ten minutes, allowing an identical concurrent request to observe
the completed manifest. All business writes call public services and participate in
the same transaction; metadata is inserted only with success. Failure rolls back the
entire load. Retry after correction is safe. DEMO-02: exact completed retries return their
immutable manifest; changed profile/date rejects. DEMO-03: registered ADMIN only,
including metadata reads, standard session/CSRF on the composed application's page.
No foreign-table writes or new reverse dependencies. V25001 owns only the control,
manifest and scenario tables; never change applied lower migrations or enable
outOfOrder to conceal upgrade ordering problems. Lower-numbered modules arriving
later still require Core/Integration migration coordination.

`DemoDataServiceTest` verifies a real database fresh seed, simultaneous retry
under a one-second database lock timeout, exact counts/quantities/valuation, draft
and submitted quotation lifecycle, Sales draft and credit-hold states without
reservation, planned project/task records without cost or billing previews,
fictional employee records without payroll, storefront publication, permission
failures, changed parameters, rendered GET/POST routes and the size and end-date
form. `DemoDataMediumProfileTest` checks the Medium size's configured scale.
`DemoLoadEngineTest` uses test parts to verify sizes, the end-date rules,
persisted progress, resume without duplicates, repeat-is-a-no-op and
deterministic randomness; `DemoDataDeterminismTest` loads Small into two fresh
databases and compares counts, manifest and part statuses and checks that nothing is
dated after the end date; `DemoLoadTimingTest` measures the engine with one trivial
part. `DemoDataSeedSafetyTest` (file H2) covers a failed completion audit followed
by an exact retry, conflicting size/date requests, restart persistence and
concurrent identical requests. Timings are environment-dependent; see
[`docs/demo-data-loader.md`](../docs/demo-data-loader.md).
