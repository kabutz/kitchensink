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

The default build loads only the test-only `TINY` size (69 SKUs, 30 customers, 6 suppliers, 55 Sales orders, 43
customer invoices, 43 customer payments, 7 posted PO-matched supplier invoices, 3 supplier payments, 3 open non-PO MFG
overhead invoices, 24 monthly payroll runs, 3 Manufacturing production orders, 4 Service tickets, 3 fixed assets and 3 subscriptions with catch-up billing).
TINY keeps Subscription invoices open for the normal-build billing example
and also includes four overdue Wholesale customer invoices. The service rejects TINY unless
`kitchensink.demo.allow-tiny=true` (set only by tests); the page and
`--erp.demo.profile` never offer it. Everything that seeds Small or Medium is tagged `slow` and excluded by default; run it
with `-Pslow` (the nightly run does). Tiny tests: `DemoDataTinyTest` (determinism, end date, 39 scenarios, rejection without the
property, project history, manufacturing source costs and production history),
`DemoProfileScalingTest` (Big/Huge target math, stable small samples and request keys;
no datasets are seeded), `ManufacturingSourceCostPlanTest` and
`ManufacturingSourceCostRollbackTest` (source budgets, date bounds, transactional rollback and retry),
`PurchaseHistoryBehaviorTest` (profile target, receipt allocations, AP/bank
reconciliation and ledger agreement),
`DemoDataSeedSafetyTinyTest` (audit-failure retry, conflicts, restart, concurrency), `DemoDataTinyPageTest` (page flow).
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
| SKUs (total / lifecycle ACTIVE) | 1,203 / 1,203 | 4,003 / 1,203 |
| Customer accounts / with contact and address | 800 / 800 | 2,500 / 300 |
| Supplier accounts / with contact | 60 / 60 | 200 / 60 |
| Active trade / retail books | 3 / 3 | 3 / 3 |
| Active B2C catalog publications | 3 | 3 |
| Physical inventory movement rows | 1,684 | 8,101 |
| Purchase orders (all statuses) | 311 | 1,511 |
| Sales orders (all statuses) | 1,516 | 7,525 |
| Posted non-subscription customer invoices | 1,489 | 7,402 |
| Allocated customer payments | date-dependent | date-dependent |
| Posted PO-matched supplier invoices | 64 | 304 |
| Manufacturing recipe SKUs / work centers / BOMs / routing operations | 3 / 2 / 1 / 2 | 3 / 2 / 1 / 2 |
| Executed supplier payments | 3 | 3 |
| Service tickets (open / in progress / waiting / completed) | 100 | 400 |
| Registered/capitalized fixed assets | 50 | 250 |
| Serial sales orders / installed assets | 9 / 9 | 18 / 18 |
| Subscription contracts | 50 | 250 |
| Posted Subscription invoices | date-dependent | date-dependent |
| Allocated Subscription payments | date-dependent | date-dependent |
| Simulated Treasury settlement accounts / statements | 3 / 5 | 3 / 5 |
| Open monthly fiscal periods | 24–25 per entity | 24–25 per entity |
| Opening cash/equity accounts | 6 | 6 |
| Sales receivables/VAT/revenue accounts | 9 | 9 |
| Payables control/input VAT/variance accounts | 9 | 9 |
| Cash/equity opening-balance journals | 3 | 3 |
| Customer quotations (draft / submitted for review) | 3 / 3 | 3 / 3 |
| Historical quotation lifecycle fixtures (five per entity) | 15 | 15 |
| Master-data Sales orders (DRAFT / ON_HOLD) | 3 / 3 | 3 / 3 |
| Open risks / incidents / pending invoices / submitted POs / credit holds | 6 / 6 / 6 / 6 / 3 | 6 / 6 / 6 / 6 / 3 |
| Customer projects / tasks after seeding | 33 / 66 | 103 / 206 |
| Approved project time entries / project cost snapshots | 75 / 75 | 75 / 75 |
| DEMO-MFG posted monthly payroll runs | 24 | 24 |
| DEMO-MFG posted workshop-overhead invoices | 24 | 24 |
| DEMO-MFG production orders with output reports | 60 | 300 |
| Additional DEMO-MFG source/WIP/scrap accounts | 5 | 5 |
| Accepted milestones / linked tasks | 3 / 6 | 3 / 6 |
| Approved project budget reductions | 1 | 1 |
| Fictional employees / teams | 30 / 3 | 100 / 3 |
| Discoverable guided scenarios | 40 | 40 |

Each profile's SKU target remains the core master-data volume; the order-420
Manufacturing recipe-supply part adds three active SKUs. Its keyed random stream
supplies 15–16 sink assemblies through one two-line component receipt for both
Small and Medium.

These project-history counts are from the fixed acceptance-test dates: Small and
Medium use 2026-01-01, which intersects 25 history months. At other end dates,
the part records one time entry and cost snapshot per intersecting month.
Supplemental source-cost time entries are separate Workforce records without
project/task links; their quantity depends on selected employee rates and the
monthly production budget. The source part posts only 24 complete payroll periods
and excludes a final partial month when its month-end exceeds `endDate`.

| Profile | Entity | Sales orders | Posted customer invoices | Allocated customer payments |
| --- | --- | ---: | ---: | ---: |
| Tiny | Manufacturing | 9 | 5 | 5 |
| Tiny | Wholesale | 20 | 16 | 16 |
| Tiny | Retail | 26 | 22 | 22 |
| Small | Manufacturing | 229 | 220 | 160 |
| Small | Wholesale | 604 | 590 | 484 |
| Small | Retail | 683 | 679 | date-dependent |
| Medium | Manufacturing | 1,132 | 1,097 | 818 |
| Medium | Wholesale | 3,007 | 2,923 | 2,419 |
| Medium | Retail | 3,386 | 3,382 | date-dependent |

Small and Medium have posted B2B and Retail invoices in each intersecting
calendar-month bucket; the inclusive 24-month date window intersects 24 or 25
calendar months depending on its boundary dates. Retail has a visible December
pre-Christmas sales peak, includes weekend order dates, and uses public Storefront
catalog/quote plus Sales operations. Receivables balances and monthly net revenue
are checked through the public services. Small/Medium Sales payment totals vary
with the selected end date because current and overdue Sales invoices intentionally
remain open; the generated totals are deterministic for a given end date. Small/Medium
Subscription invoices are paid through Receivables before supplier settlement; TINY
leaves its subscription invoices open as a billing example.

Master-data volume follows spec 25; transactional history is curated, not the full
full-volume history. Medium scales master data while
keeping the same curated transaction/scenario set. Each entity has one non-posting
two-sink draft and one one-sink quote submitted for administrator review. Submission
records quotation lifecycle history only; neither quote creates an order, reservation,
or journal.
TINY finishes with 6 projects / 12 tasks, 72 approved project time entries / 72 cost
snapshots, three accepted milestones, six milestone-task links and one approved
Manufacturing budget reduction; its 39 guided scenarios include accepted production
output and the over-budget project. At the Tiny regression end date (2025-11-30), its history intersects 24
calendar months. At the Small/Medium regression end date (2026-01-01), each has
75 monthly entries / snapshots across 25 months and 40 scenarios. For other end
dates, counts change with the number of intersecting months.

Each entity also has two separate one-sink master-data Sales orders with current Pricing
and tax snapshots. `DEMO-SO-001` remains a `DRAFT`; `DEMO-SO-CREDIT-001` is submitted
against the customer's `UNASSESSED` CRM credit state and becomes `ON_HOLD` with
append-only Sales history. The held order has no reservation, shipment, invoice, or
journal. Both quote valid-through dates are at least 30 days after the quotation
service's current UTC date so the quotes remain actionable even when the selected
historical seed date is in the past; other scenario dates still derive from the
requested reference date.
`QuotationHistoryPart` runs after Sales history and creates five additional dated
records per entity: an open draft, an open submitted revision, an accepted quote
with one conversion-eligibility record, an expired approved revision, and a rejected
revision. Creation and lifecycle business dates fall within the 24-month window and
never after the selected end date. Expiry uses the normal quotation service, and
the conversion record creates no Sales order, reservation, inventory movement, or
journal. These parts are committed independently, so retrying the same seed does
not duplicate completed quotation histories.
After Sales history and before purchase history, each company receives two open risk
items and two open incidents with severity values 2 and 4. Payables creates two
pending, unposted expense invoices; Procurement creates two submitted purchase
orders; Sales creates one additional credit-held order. These approval examples add
three Sales orders and six purchase orders to each profile. The pending expense
invoices remain unposted and create no payable journals or payments; submitted
purchase orders create no receipts or stock reservations. Purchase-history orders
retain the profile target count, while the six-week outstanding-value target includes
these submitted approval orders.
`MasterDataPart`'s planned projects remain separate from the new dated history.
`ProjectHistoryPart` adds one `ACTIVE` customer-linked project per entity, with
two 48-hour tasks, one accepted milestone and one approved Workforce time entry
on a working day in each intersecting month. Each four-hour entry is approved and
snapshotted in Projects at the employee's seeded hourly rate. The projects have
varied budgets: Manufacturing starts at 2,500.00 EUR, Wholesale at 5,000.00 GBP
and Retail at 7,500.00 USD. Manufacturing receives an approved 1,800.00 EUR
reduction to 700.00 EUR after its approved time cost exceeds the new budget. The
R11 overrun story links to that project. These records create no
project billing preview, invoice, expense reimbursement, payroll run or journal.
Small seeds 10 and Medium 33 or 34 fictional employees per entity
(30 / 100 total), assigned to one entity-owned operations team. Their display
labels and illustrative hourly rates contain no real personal, banking, or tax
details. The directory is available at `/workforce`; no expense reimbursements or
payroll payments are created.
`ManufacturingSourceCostPart` runs at order 425 after project history and the
order-420 recipe/supply part. It posts 24 complete DEMO-MFG monthly payroll runs
through Workforce and Workflow, using approved project time plus separate
non-project supplemental hours where needed. For each production month it also
posts one ordinary non-PO workshop-overhead invoice through Payables. The sources
have a 25% margin over planned labor and overhead, remain unpaid, and reconcile
with the Payroll liability and AP control accounts. `ManufacturingProductionHistoryPart`
runs at order 430 after these costs. It creates 3 Tiny, 60 Small or 300 Medium dated
work orders, issues recipe lots through Workflow, confirms both effective-rate
operations and reports good, scrap and rework output with explicit material/cost
allocations. Small/Medium accept one order in ten as good; Tiny includes all three
dispositions. A partial good report keeps residual material and cost in WIP; good
output receives a distinct lot and only good output reaches finished stock. Orders
remain in progress. This history uses actual persisted cost allocations and does
not change Workflow's recognized-expense guard; `DemoRun.payableInvoices` continues
to count PO-matched supplier invoices only.
The B2B history uses 15% of each profile's order target for Manufacturing and 40%
for Wholesale. Manufacturing plans two months of stock cover; Wholesale plans three.
Retail uses 45% for fulfilled B2C Sales orders, one posted invoice per
shipment and three months of planned stock; its public Storefront price previews do
not consume pending checkout simulations. A further three Retail orders await supplier
replenishment, receive one unit 1, 8 and 15 days after the 14-day lead-time promise,
and are fulfilled and invoiced through the owner APIs; after each cycle the SKU returns
to zero available stock against reorder point 2, with a final unreserved backorder.
Wholesale adds two older, fully allocated manual Receivables invoices and four later
unpaid invoices 15, 45, 75 and 120 days past due; the existing CRM account is placed on
credit hold. Both paid invoices are more than a year old, and the story is included in
Receivables aging without creating substitute Sales orders. Each B2B company has a two-week open-order
horizon, a small draft set and one posted invoice per completed shipment. Loadable
profiles leave posted customer invoice balances in all five AR aging buckets,
with 10–30% of open Receivables overdue. TINY pays its Sales invoices in full for the
normal-build determinism fixture; its Subscription invoices remain open.
Purchase orders extend the original partial supplier-delivery example to the profile
targets. They use active bulk SKUs across all six categories, date acknowledgments and
partial deliveries inside the history window. Purchase-history receipts go through
`PurchaseReceiptPostingWorkflowService`, which posts the Inventory movement and matching
`INVENTORY` / `RECEIPT_ACCRUAL` journal from the receipt-time valuation. Outstanding
purchase value targets six weeks of the company's modeled cost of sales from its preceding
twelve months; Small/Medium tests measure and verify the resulting four-to-eight-week
open-order and two-to-four-month stock coverage. After receipt posting, each purchase-history
receipt gets a PO-matched supplier invoice with explicit receipt-line allocations. The oldest
half of those invoices is paid (TINY pays its single invoice per company) through Payables
payment proposals and Workflow's executable Treasury batch; simulated statement lines are
matched to those payments. Small/Medium Subscription invoices are settled through public
Receivables payment/allocation commands before this supplier-settlement part; TINY leaves its
subscription invoices open. The Treasury statement opening balance therefore includes those
prior customer receipts. AP aging, the account control, statement and Cash ledger reconcile;
purchase-receipt Inventory/accrual remains matched. The six approval expense invoices remain
pending and unposted. B2B and Retail shipments post movement-line COGS
through Workflow, so cost of sales appears in profit. Each opening and Sales stock receipt
also has a dated, idempotent Inventory opening balance; on-hand plus dispatched in-transit
value reconciles to the Inventory account.
`FixedAssetHistoryPart` runs at orders 460–462 after purchase receipts. It creates
the profile-defined fixed-asset count (TINY 3, Small 50, Medium 250) as active,
fictional equipment. Each acquisition is recorded as an approved Payables expense
invoice, registered in Assets and capitalized only through Workflow; it does not
create an Inventory movement. Acquisition dates are spread deterministically across
complete months in the selected history window. Assets use 60-month straight-line
depreciation and a 10% residual value, with each complete in-service month posted
through Workflow; the first asset in each entity also receives one mid-history
impairment. Asset ledger evidence reconciles to mapped cost, depreciation and
impairment accounts at the inclusive end date. No pre-history asset value is fabricated;
the existing `FiscalOpeningPart` opening journals remain unchanged. This is not
completion of spec 25.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `DEMO-FA-01` | Create the target count with stable in-window acquisition/source references and manifest counts. | `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-FA-02` | Capitalize approved Payables expense lines through Workflow; do not create Inventory movements. | `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-FA-03` | Post every complete in-service month through the date cutoff and one mid-history impairment per entity. | `DemoDataTinyTest`; `DemoDataMediumProfileTest` |
| `DEMO-FA-04` | Keep each seed part transactional, restartable, and duplicate-free with immutable prior manifests. | `DemoDataSeedSafetyTinyTest`; `DemoDataSeedSafetyTest`; `DemoDataLegacyRecipeTest` |

`SubscriptionHistoryPart` runs at orders 470–472 after fixed assets and before
supplier settlement at orders 480–482. Each company
gets three stable fictional plans and its profile share of CRM-backed contracts.
One contract per company uses a metered plan with a deterministic usage reading;
`SubscriptionService.previewRenewals` creates missed monthly periods in
chronological order through `endDate`. Every resulting preview is posted through
`SubscriptionBillingWorkflowService`, using the existing `DEMO-STANDARD` tax
category, so posted Receivables invoices and Workflow source results remain linked
to the originating contract/period. Subscription invoices are left unpaid and
are counted separately from PO-matched supplier invoices.

The public Subscriptions API forbids retroactive plan changes and cancellations.
Historical end dates therefore keep the initial plan and active contract state;
the part records one plan change and one same-day cancellation only when the
selected `endDate` is the current date. It does not update Subscriptions tables
directly, rewrite posted periods, or backdate these events.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `DEMO-SUB-01` | Seed the profile target with stable entity-scoped contracts and rate snapshots against active DEMO customers. | `SubscriptionHistoryAssertions`; `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-SUB-02` | Record deterministic metered usage and chronological catch-up previews without future-dated invoices. | `SubscriptionHistoryAssertions`; `DemoDataTinyTest`; `DemoDataMediumProfileTest` |
| `DEMO-SUB-03` | Post every due preview through Workflow, count posted Subscription invoices separately, and retain them in AR. | `SubscriptionHistoryAssertions`; `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-SUB-04` | Keep historical plan/cancellation state unchanged when owner APIs reject backdating; apply current-boundary examples only. | `SubscriptionHistoryAssertions`; `DemoDataTinyPageTest` |
| `DEMO-SUB-05` | Preserve deterministic, transactional, replay-safe part execution and old manifests. | `DemoDataSeedSafetyTinyTest`; `DemoDataSeedSafetyTest`; `DemoDataLegacyRecipeTest` |

`SerialSalesAssetHistoryPart` runs after Treasury supplier settlement. It uses the
existing active serial SKU and an approved buyer in all three companies; Manufacturing
and Wholesale use the trade book, while Retail uses its active B2C book. It creates
one Tiny, three Small or six Medium serial orders per company without changing Retail's
existing bulk-order target. Wholesale uses a buyer outside the stopped-paying story. Every shipped
serial is picked from a posted opening receipt, issued through fulfillment,
delivered with proof, invoiced, fully paid and matched to a deterministic bank
statement line. Shipment COGS is posted through Workflow; the ending Cash ledger
and Treasury statement reconcile. Service registers one warranty-backed installed
asset per delivered serial from the shipment evidence; the part creates no tickets.
All business dates are bounded by the selected seed end date, and every write uses
the owning module's public API.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `DEMO-SS-01` | Reuse existing entity-owned serial Catalog/pricing/customer data and seed deterministic opening serial stock. | `SerialSalesHistoryAssertions`; `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-SS-02` | Complete each serial order through reservation, pick, shipment COGS, delivery evidence, posted invoice, allocated payment and Treasury match. | `SerialSalesHistoryAssertions`; `DemoShipmentCogsTest` |
| `DEMO-SS-03` | Register one source-linked warranty asset for every delivered serial, with stable coverage and exclusion evidence. | `SerialSalesHistoryAssertions`; `DemoDataTinyTest`; `DemoDataServiceTest`; `DemoDataMediumProfileTest` |
| `DEMO-SS-04` | Preserve bounded deterministic counts, Cash/statement reconciliation and idempotent resume. | `SupplierPayablesHistoryAssertions`; `AbstractSeedSafetyTest`; `DemoDataDeterminismTest` |

Spare/assembly categories identify catalog records, not fabricated manufacturing.
All names/identities are invented; emails use example.invalid; no external call.
Part-specific seeded generators (`DemoLoadContext.random`) determine B2B/Retail
customer, SKU and monthly quantity mixes repeatably; references use stable sequences. The
generator depends only on version, size, end date and part key, never on the wall
clock. The SHA-256
fingerprint identifies recipe version, size and end date (not generated DB IDs). A
changed recipe requires a new version.
Medium keeps all target SKU and customer accounts, while keeping only 400 (+ up to two)
channel-ready SKUs and detailed contact/address records for the first 100 customers
per entity; supplier contacts cover the first 20 suppliers per entity. Medium's 4,000 core
SKUs include 669 spare parts and 169 manufactured assemblies, following the same
category proportions as Small.
Recipe `loader-engine-v23` adds the date-bounded quotation lifecycle examples. Recipe
`loader-engine-v24` adds deterministic Retail/Wholesale customer returns, physical
dispositions and allocated-payment refunds with separate manifest counts. Recipe
`loader-engine-v25` adds three delayed Retail replenishments with repeated stockout cycles
and a Wholesale paid-then-stopped customer with four aged open invoices. Neither recipe
upgrades or reseeds a database containing an earlier completed recipe; preserve that run
and use a separate fresh database to load the updated recipe.
`loader-engine-v26` adds bounded serial-tracked Manufacturing and Wholesale sales with
reconciled customer receipts and shipment-backed installed assets.
`loader-engine-v27` adds date-bounded project/workforce history, approved-time cost
snapshots, accepted milestones and the Manufacturing budget-overrun story. Earlier
completed recipes remain immutable; use a fresh database for the current recipe.
`loader-engine-v28` extends the serial-sales history to Retail using its existing serial
SKU and B2C price book; use a fresh database for this recipe as well.
`loader-engine-v29` adds date-bounded Service ticket histories for delivered serial
assets across all three companies; use a fresh database for this recipe.
`loader-engine-v30` adds Manufacturing receiving-inspection plans and results for
eligible whole-unit posted Inventory receipt lines, including partial samples and a rejected
component line quarantined through Quality and Inventory. Its linked nonconformance
remains open in `ACTION_REQUIRED`; Quality events retain their actual loading time.
Use a fresh database for this recipe.
`loader-engine-v31` adds three active lot-tracked sink SKUs, a dated BOM and
routing, effective work-center rates, and a Workflow-posted two-line component
receipt. Its part-keyed random stream supplies 15–16 assemblies; the order-480
settlement matches and posts the receipt invoice while retaining the existing
oldest-half payment rule. Use a fresh database for the new manifest.
`loader-engine-v32` moves project history to order 415 so approved project time
exists before payroll period locks. Order 420 remains the recipe/supply part;
order 425 posts 24 date-bounded DEMO-MFG payroll periods through Workforce and
Workflow and one open non-PO workshop-overhead invoice for each month containing
planned production. These source records carry a 25% margin over planned labor
and overhead, use entity-local mapped accounts, and remain unpaid. Production
output still consumes actual persisted allocations under the unchanged Workflow
guard. Use a fresh database for this loader version.
`loader-engine-v33` adds order-430 date-bounded Manufacturing work orders, Workflow
component issues and accepted good/scrap/rework output reports. Good output is
received into traceable lot stock; partial output retains material and labor/overhead
cost in WIP. The source accounts include mapped WIP and scrap roles, and the run
manifest records production-order counts in migration `V25009`. Use a fresh database
for this loader version.
`loader-engine-v34` distributes the same 15.000 assembly units over Big's 1,200
or Huge's 6,000 production orders at the supported three-decimal precision, keeping
the first 80% partial output exact. Big/Huge Retail uses a shared 65% Sales and
purchase cost basis (modeled 35% gross margin); Tiny, Small and Medium retain the
existing 48% basis and production quantities. Big and Huge remain unavailable until
the owner-triggered full-size checks in
[`docs/demo-data-loader.md`](../docs/demo-data-loader.md) are completed; no test loads
either dataset. Use a fresh database for this loader version.

## Fiscal periods and opening balances

Each new entity receives open, inclusive calendar-month posting periods covering the
24-month history window. The first and last periods are clipped to the selected
history dates; periods remain open for later demo parts. Platform creates every
period through its public API.

Accounting creates `1000 Cash in hand`, `1200 Inventory`, `2300 Receipt accrual` and
`3000 Opening equity`, maps the Inventory and receipt-accrual roles, and posts one
balanced, idempotent `OPENING` journal per entity on the first history date. Each entry is
100,000.00 in that entity's functional currency and uses
`AccountingService.postOpeningBalances`. This is a general-ledger opening only,
for physical cash-in-hand rather than a Treasury bank account or business
transaction. The same part posts each of the 20 posted opening-stock receipts
separately to Inventory and opening equity, using the public Inventory movement
value and the original receipt date. B2B/Retail stock receipts use the same
per-receipt opening operation; no receivable, payable or bank balance is fabricated.

## Physical and purchasing examples

Each entity has opening stock for 20 SKUs, two serialized units, one dated lot,
five reserved sink units, four valve cartridges in transit, an open count and an
unstocked reorder shortage. Tiny has 39 named scenarios; Small and Medium have 40.
They link real records, including quotation states, a Sales draft, a credit-held
Sales order, a planned customer project, the employee directory, and the approved
project-overrun story. Their initial-state text does not claim that later operator
changes are reflected. Follow the scenario's entity context before opening the link.

At the end of the master-data part, per entity opening layer value is 673.00.
Four valve cartridges at 13 = 52.00 are in transit; 621.00 remains on hand.
Together the on-hand and in-transit values equal the Inventory ledger balance.
Reserved sink stock is 20 on hand / 5 reserved / 15 available.
The PO has 10 ordered at 40, 4 purchasing-received, 6 outstanding. Its receipt does
not also receive stock. The separate opening-balance entry is not derived from
these stock or PO examples. B2B shipments consume separately received trade SKUs;
Retail receives planned B2C stock and fulfills dated web orders. Purchase history
adds Workflow-posted purchase receipts across six categories without changing the
reserved sink, transfer valve or FIFO seal-kit examples. Sales invoices and payments post
through Receivables; supplier invoices and payments clear a selected share of those
receipt accruals through Payables and Treasury. Shipment COGS posts through Workflow;
opening and supplemental Sales stock receipts each post a separate Inventory opening
balance from their own movement value and receipt date. The three new Retail stockout
receipts are posted through the shared Procurement, Inventory and Workflow APIs, and
each depleted source SKU is sold before its delayed supplier arrival. Retail orders
remain open until receipt, then complete through reservation, pick, parcel, shipment COGS,
invoice and allocated payment. The final backorder remains unreserved at zero available
against its reorder point. The Wholesale stopped-payer story uses two older fully
allocated manual invoices and four later manual invoices with due dates 15, 45, 75 and
120 days before the selected end date; its existing CRM account is left on credit hold.
These manually entered invoice records are counted in customer receivables, not as
Sales-origin invoices.
Manufacturing receiving inspections use existing posted purchase-receipt lines
with discrete whole-unit quantities. Quality records sample findings through its public
contracts and places the failed component line on an Inventory-owned hold; the hold reduces
availability without changing on-hand quantity or FIFO value.
Illustrative pricing tax is 20%; it is not statutory advice or a posted tax result.

## Transactions, recovery and migration

DEMO-01: a seed-control row lock serializes concurrent attempts. A database lock
timeout is retried in fresh transactions with bounded backoff for up to ten minutes,
allowing an identical concurrent request to observe the completed manifest. Each
ordered part runs in its own REQUIRED transaction with its `demo_load_part` status;
business writes made through public owner APIs commit with that part only. A failed
part rolls back, while earlier completed parts remain and are skipped on retry. The
immutable manifest is inserted only after every part succeeds. DEMO-02: exact completed
retries return the manifest; changed profile/date rejects. DEMO-03: registered ADMIN
only, including metadata reads, with the composed application's standard session/CSRF
protection. No foreign-table writes or new reverse dependencies. V25001 owns the
control/manifest/scenario tables, V25002 owns per-part progress, V25003 adds actual
Sales-order/Receivables counts, V25004 adds Payables counts, and V25009 adds
Manufacturing production-order counts; never change applied
migrations or enable out-of-order migrations to conceal upgrade-ordering problems.

`DemoDataServiceTest` verifies a real database fresh seed, simultaneous retry
under a one-second database lock timeout, exact counts/quantities/valuation, draft
and submitted quotation lifecycle, Sales draft and credit-hold states without
reservation, approved project time/cost snapshots and the reduced-budget overrun
without billing or ledger effects, DEMO-MFG payroll and overhead source history,
storefront publication, B2B Sales and
Receivables counts/statuses, five AR-aging buckets, invoice/payment records and
monthly revenue coverage, permission failures, changed parameters, rendered GET/POST
routes and the size and end-date form. `DemoDataMediumProfileTest` checks the Medium size's configured scale.
`DemoLoadEngineTest` uses test parts to verify sizes, the end-date rules,
persisted progress, resume without duplicates, repeat-is-a-no-op and
deterministic randomness; `DemoDataDeterminismTest` loads Small into two fresh
databases and compares counts, manifest and part statuses and checks that nothing is
dated after the end date; `DemoLoadTimingTest` measures the engine with one trivial
part. `DemoDataSeedSafetyTest` (file H2) covers a failed completion audit followed
by an exact retry, conflicting size/date requests, restart persistence and
concurrent identical requests. Timings are environment-dependent; see
[`docs/demo-data-loader.md`](../docs/demo-data-loader.md).
