# Fictional company demo data

AI-generated educational example. Not production software.

Use the administrator persona and visit `/demo-data`, choose Small and the default
2026-01-01 reference date, then **Load fictional demo data**. Alternatively launch
the named-module distribution with `--erp.demo.profile=SMALL` (or STANDARD) and
optionally `--erp.demo.reference-date=2026-01-01`. Normal startup never seeds.
After loading, select DEMO-MFG, DEMO-WHOLESALE or DEMO-RETAIL in the entity switcher.
Existing entities and records are preserved. Repeating the same recipe/date/profile
returns the original manifest without recreating stock. Different parameters fail;
use a separate database for another profile. No automatic reset or deletion exists.

The first usable spec 25 slice includes:

| Created records | Small | Standard |
| --- | ---: | ---: |
| New fictional legal entities (EUR / GBP / USD) | 3 | 3 |
| Warehouses / showroom locations | 6 / 4 | 6 / 4 |
| SKUs (total / active in channels) | 1,200 / 1,200 | 12,000 / 1,206 |
| Customer accounts / with contact and address | 800 / 800 | 8,000 / 300 |
| Supplier accounts / with contact | 60 / 60 | 600 / 60 |
| Active trade / retail books | 3 / 3 | 3 / 3 |
| Active B2C catalog publications | 3 | 3 |
| Physical stock movement documents | 66 | 66 |
| Partially received purchase orders | 3 | 3 |
| Customer quotations (draft / submitted for review) | 3 / 3 | 3 / 3 |
| Direct customer sales orders (DRAFT / ON_HOLD) | 3 / 3 | 3 / 3 |
| Customer projects / planned tasks | 30 / 60 | 300 / 600 |
| Fictional employees / teams | 30 / 3 | 300 / 3 |
| Discoverable guided scenarios | 26 | 26 |

Master-data volume follows spec 25; transactional history is curated, not the full
standard-volume history. Each entity has one non-posting two-sink draft and one
one-sink quote submitted for administrator review. Submission records quotation
lifecycle history only; neither quote creates an order, reservation, or journal.
Each entity also has two separate one-sink direct Sales orders with current Pricing
and tax snapshots. `DEMO-SO-001` remains a `DRAFT`; `DEMO-SO-CREDIT-001` is submitted
against the customer's `UNASSESSED` CRM credit state and becomes `ON_HOLD` with
append-only Sales history. The held order has no reservation, shipment, invoice, or
journal. Both quote valid-through dates are at least 30 days after the quotation
service's current UTC date so the quotes remain actionable even when the selected
historical seed date is in the past; other scenario dates still derive from the
requested reference date.
Small seeds 10 and Standard 100 `ACTIVE` customer-linked projects per entity (30 / 300
total), each with two `PLANNED` tasks (60 / 600 total). Project start dates use a
deterministic offset of zero to 29 days after the reference date; each has a 1,500.00
functional-currency budget ceiling. Task hours are plans, not attendance; no work,
approved costs, billing preview, invoice, or journal is recorded.
Small seeds 10 and Standard 100 fictional employees per entity (30 / 300 total),
assigned to one entity-owned operations team. Their display labels and illustrative
hourly rates contain no real personal, banking, or tax details. The directory is
available at `/workforce`; no time entries, expenses, payroll run, or journal is created.
No invoices/journals, assets, subscriptions,
production orders or service tickets are seeded. Required Workflow, Quality,
Service and Reporting orchestration is absent. This is not completion of spec 25.
Spare/assembly categories identify catalog records, not fabricated manufacturing.
All names/identities are invented; emails use example.invalid; no external call.
No random generator is needed: versioned integer sequences fix references/names,
units/prices and distribution. The SHA-256 fingerprint identifies recipe version,
profile and date (not generated DB IDs). A changed recipe requires a new version.
Standard retains all target SKU and customer accounts, while keeping only 402
channel-ready SKUs and detailed contact/address records for the first 100 customers
per entity; supplier contacts cover the first 20 suppliers per entity. This keeps the
large profile navigable without repeating small-profile detail for every master row.
Its 12,000 SKUs include 2,010 spare parts and 510 manufactured assemblies, close to
spec 25's approximate category targets.
Recipe v9 does not upgrade or reseed a database containing an earlier recipe; preserve
that run and use a separate fresh database to load the updated recipe.

## Physical and purchasing examples

Each entity has opening stock for 20 SKUs, two serialized units, one dated lot,
five reserved sink units, four valve cartridges in transit, a partial FIFO issue,
an open count and an unstocked reorder shortage. Twenty-five named scenarios link real
records, including both quotation states, a Sales draft, a credit-held Sales order,
a planned customer project, and the fictional employee directory. Their initial-state text does not claim
that later operator changes are reflected. Follow the scenario's entity context
before opening the link.

Per entity opening layer value is 7,584.00. Issue 3 seal kits at 14 = 42.00;
transfer 4 valve cartridges at 13 = 52.00. Remaining on-hand value = 7,490.00,
with 52.00 in transit. Reserved sink stock is 20 on hand / 5 reserved / 15 available.
The PO has 10 ordered at 40, 4 purchasing-received, 6 outstanding. Its receipt does
not also receive stock. These examples are physical/purchasing only, pending
accounting. No journals or invoice results are fabricated to hit volume targets.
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

`DemoDataServiceTest` verifies real database fresh seed, forced outer rollback,
recovery, simultaneous retry under a one-second database lock timeout, exact
counts/quantities/valuation, draft and submitted quotation lifecycle, Sales draft and
credit-hold states without reservation, planned project/task records without cost or
billing previews, fictional employee records without payroll, storefront publication,
permission failures, changed parameters
and rendered GET/POST routes.
Its dataset lives in isolated in-memory H2; application data uses the configured
file DB. Tests for unrelated modules do not load this dataset. Large optional
stress profile and whole-company journal reconciliation remain pending.
