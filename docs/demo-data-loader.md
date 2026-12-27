<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Demo-data loader engine

AI-generated educational example. Not production software. Implements issue #822
(REQ-0002-R1 to R4), with master-data parts from #889 and fiscal-opening parts from
#826, B2B Sales/Receivables parts from #828, Retail history from #829, purchase history
from #830, and Workflow purchase-receipt posting from #1149. Risk and pending-approval
content comes from #831; receipt-matched supplier invoices and payments come from
#1150 (REQ-0002-R13 stage 2). Dated Service ticket history is added for #1448
(REQ-0002-R14 stage 3).

## Sizes and end date

| Size | Loadable | Core product target | Customers | Suppliers | Employees | Fixed assets |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Small (default) | yes | 1,200 | 800 | 60 | 30 | 50 |
| Medium | yes | 4,000 | 2,500 | 200 | 100 | 250 |
| Big | owner-gated; disabled by default | 12,000 | 8,000 | 600 | 300 | 1,000 |
| Huge | owner-gated; disabled by default | 60,000 | 40,000 | 3,000 | 1,500 | 5,000 |

`DemoProfile.targets()` holds the core volume targets from the REQ-0002 table (totals
over the three companies; `DemoTargets.share` splits them). The order-420 Manufacturing
recipe-supply part adds three active SKUs to each load, so actual catalog totals are
69 Tiny, 1,203 Small and 4,003 Medium. Standard and Large no longer exist.
Loading stays an explicit action. Size and end date come from the page or from
`--erp.demo.profile` and `--erp.demo.end-date`. The end date defaults to the clock's
current day, may be any earlier day and never the future. History covers the 24 months
up to and including it (`DemoRun.historyStartsOn()` to `DemoRun.endDate()`).

### Big/Huge target allocation and availability gate

Big and Huge content parts use the same domain recipes as the smaller profiles and
derive their base record volumes from `DemoProfile.targets()`. They remain
`available=false` by default; tests verify their definitions, bounded samples and
computed plans, but never seed either dataset. A manual full-size run requires the
owner-authorized `kitchensink.demo.allow-large-profile-run=true` setting and an
explicit Big or Huge profile selection. This temporary run gate does not change
`DemoProfile.available()` or enable either profile for ordinary loads.
For a page-driven run, launch with the gate enabled but without `erp.demo.profile`,
then explicitly select Big or Huge on the administrator page. The startup path still
does nothing unless `erp.demo.profile` is also explicitly supplied.

| Target | Big | Huge |
| --- | ---: | ---: |
| Core products (three companies) | 12,000 | 60,000 |
| Customers / suppliers / employees | 8,000 / 600 / 300 | 40,000 / 3,000 / 1,500 |
| Sales orders (Manufacturing / Wholesale / Retail) | 4,500 / 12,000 / 13,500 | 22,500 / 60,000 / 67,500 |
| Purchase orders | 6,000 | 30,000 |
| DEMO-MFG production orders | 1,200 | 6,000 |
| Service tickets / projects | 2,000 / 300 | 10,000 / 1,500 |
| Subscriptions / fixed assets | 1,000 / 1,000 | 5,000 / 5,000 |

Other evenly assigned targets use `DemoTargets.share`, so company counts sum to the
profile total and differ by at most one. The three Manufacturing recipe SKUs are
additional to the core product target; each other part records its actual documented
story records without padding any profile target. The production part
distributes its fixed 15.000 supplied assembly units over the target order count at
three-decimal precision; the first order retains an exact 80% partial output and the
remainder is apportioned deterministically. Small and Medium quantities are
unchanged. Big/Huge Retail uses a shared 65% unit-cost rate in Sales and purchase
planning, giving a modeled 35% gross margin within R9; Tiny/Small/Medium retain the
existing 48% cost rate. Loader version `loader-engine-v34` records these recipe
changes; use a fresh database for that version.

Fast scaling tests verify target definitions, company allocations, the 1–3-week
open-sales and six-week open-purchase projections, 20% overdue targets, the
profile-dependent Retail gross-margin calculation, source-cost budget ratios,
deterministic small content samples, unique production/Retail open-order keys, and
the scale-3 production quantity plan without loading a Big or Huge dataset. These
formula checks do not establish actual full-size gross margin, stock
coverage, receivable days/aging, or reconciliation. Actual record counts, R9 ranges,
R11 stories, R13 reconciliation, elapsed time, per-order cost, database size and
required heap are **not yet measured**.
No bounded sub-partitions were added: the #1568 measurement reports whole-load time
and closed database size, not evidence that any single part is unsafe. Existing
per-domain transaction boundaries and rollback behavior remain unchanged.

#### Owner-triggered full-size run

These commands are operational instructions only, not a test recipe. Run them only
after the owner explicitly requests a Big or Huge run. The gate defaults to false;
set `--kitchensink.demo.allow-large-profile-run=true` only for that authorized run,
and also select `--erp.demo.profile=BIG` or `HUGE` explicitly. Without the gate, both
profiles are rejected by the service and omitted from the operator page; without an
explicit profile, application startup does not seed data. No test profile sets this
gate. The profile remains `available=false` until the owner records the manual
validation. Use one fresh file-backed database per size, Java 25, and the same
two-CPU file-H2 environment used for the Medium baseline.
On the measured Linux host, apply the same CPU affinity with `taskset -c 0,1`;
record the actual Java version, visible processor count and maximum heap for each run.

Package the named-module distribution from the repository root:

```bash
./mvnw -B -pl erp-app -am package
```

Big, with a dedicated database path:

```bash
mkdir -p "$PWD/target/demo-volume-big"
taskset -c 0,1 java --add-modules ALL-MODULE-PATH --module-path erp-app/target/distribution/lib \
  --module org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication \
  --server.port=8087 \
  --spring.datasource.url="jdbc:h2:file:$PWD/target/demo-volume-big/kitchensink" \
  --kitchensink.demo.allow-large-profile-run=true --erp.demo.profile=BIG --erp.demo.end-date=2026-01-01
```

Stop the Big run cleanly, preserve its database for inspection, then launch Huge
separately with its own path:
```bash
mkdir -p "$PWD/target/demo-volume-huge"
taskset -c 0,1 java --add-modules ALL-MODULE-PATH --module-path erp-app/target/distribution/lib \
  --module org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication \
  --server.port=8087 \
  --spring.datasource.url="jdbc:h2:file:$PWD/target/demo-volume-huge/kitchensink" \
  --kitchensink.demo.allow-large-profile-run=true --erp.demo.profile=HUGE --erp.demo.end-date=2026-01-01
```

Do not reuse the Big database. The application should print `DEMO_DATA_READY` with the
requested profile, `skus` equal to the core product target plus the three recipe
SKUs (12,003 Big; 60,003 Huge), the customer and supplier target counts, a positive
movement count, and a fingerprint. `/demo-data` should show a completed manifest,
the profile's production-order target (1,200 or 6,000), the actual full counts and
40 guided scenarios. Manually reconcile all three entities through their existing
public read views/services: balanced trial balances, AR/AP controls, Treasury
statement and cash ledger, Inventory/receipt accrual/COGS, accepted production
output and WIP. Capture the exact manifest counts and confirm R9 ranges and R11
story links before reporting success; targets are not a substitute for observed counts.

The run must remain within the owner-approved 2-hour Big and 10-hour Huge time
budgets. Compare `(seed seconds / actual manifest Sales orders)` with the Medium
file-backed reference `(553.908 seconds / 7,525 Sales orders)`; Big/Huge must not
exceed 1.5 times that per-order figure. Disk size is report-only. Record heap
requirements and environment details; process RSS is not a substitute for a JVM
peak-heap measurement. Leave all Big/Huge timing, disk and heap fields marked
**not yet measured** until the owner-triggered run is completed.

## Parts, status and recovery

A load is the ordered list of `DemoPart` beans (`@Order`). Convention: one class per
business area, registered as one bean, so packages do not edit the same file. Parts use
only public module operations. Each part runs in its own transaction together with its
status row in `demo_load_part` (migration `V25002`); `demo_load` holds the load state.
The manifest (`demo_seed_run`) is written only after every part has committed.

* A failed part rolls back completely; the failure is recorded and the load is `FAILED`.
* Repeating the call with the same size and end date skips committed parts and runs the
  rest, so nothing is duplicated. Another size or date on an unfinished or completed load
  is rejected; use a fresh database.
* Repeating a completed load returns the manifest and runs no part.
* Calls are serialized with an in-process lock (single-process file-H2 deployment).

`DemoDataService.progress(actor)` returns state, current part, parts completed, part
count, records loaded and the completed fraction; it is committed independently, so it can
be read while a part is running.

## Fiscal periods, opening balances, sales and purchase history

The three `MasterDataPart` beans run at orders 100–102; `FiscalOpeningPart` runs at
orders 200–202, after all three demo entities exist. For each entity it creates one
inclusive calendar-month Platform period for every month intersecting
`DemoRun.historyStartsOn()` through `DemoRun.endDate()`. The first and last periods
are clipped to the history bounds, and all periods remain open for later demo parts.

The part creates `1000 Cash in hand`, `1200 Inventory`, `2300 Receipt accrual` and
`3000 Opening equity`. It maps the Inventory and receipt-accrual roles for later
Workflow postings, then calls `AccountingService.postOpeningBalances` once per
entity for 100,000.00 in the entity's functional currency, dated on the first day
of history. This balanced `OPENING` source is idempotent and contributes no revenue
or expense. It is a ledger-only cash-in-hand opening, not a Treasury bank account
or transaction; it asserts no bank balance. The same part posts each of its 20
posted Inventory opening receipts separately to Inventory and opening equity using
the public movement value and original receipt date. B2B and Retail supplemental
stock receipts use the same date-matched opening-balance operation. Purchase-history
receipts later post their receipt-time Inventory value against receipt accrual.
Shipment movement lines reduce mapped Inventory through Workflow COGS journals;
on-hand FIFO value plus dispatched in-transit value reconciles to the Inventory
account.

`B2BSalesHistoryPart` runs at orders 300–301 for Manufacturing and Wholesale only.
It uses existing approved B2B customers (excluding the separate master-data held
customer), the active `DEMO-TRADE` book and public CRM, Inventory, Sales,
Fulfillment, Workflow, Receivables and Accounting operations.
It receives planned quantities for up to twelve new active bulk trade SKUs into
the main warehouse, posts each supplemental receipt's Inventory value to opening
equity through `DemoOpeningStockPosting`, creates the profile's B2B Sales-order
allocation, fulfills completed orders and posts one Receivables invoice per
completed shipment. Loadable Small/Medium runs leave posted balances in all five standard AR aging buckets, with
20% of open receivables overdue. Tiny pays its invoices in full for the normal-build
determinism fixture. Workflow confirms each shipment and posts `SHIPMENT_COGS` for
every nonzero inventory-movement line, using its physical stock-value change and the
entity's mapped COGS (`5000`) and Inventory (`1200`) accounts. Manufacturing's
supplemental stock target is two months of planned shipments; Wholesale's remains
three months.

`RetailSalesHistoryPart` runs at order 302. It uses published, priced and stocked
B2C products through Storefront's public catalog, cart and non-posting quote
operations; completed orders are then created through the public Sales API with
the active `DEMO-RETAIL` B2C price book and fulfilled through Fulfillment. This
does not convert a pending Storefront checkout simulation into a Sales order;
Workflow owns that checkout handoff. Retail's 45% allocation is spread across the
history months, includes weekend dates and gives December a visible pre-Christmas
peak. It posts one Receivables invoice per completed shipment, reconciles the
subledger to account `1100`, and leaves loadable Small/Medium profiles with
balances in all five aging buckets and 20% overdue for the original B2C history. Tiny pays its invoices in full.
Stock receipts cover planned Retail demand and a three-month reserve; each receipt
has a separate dated Inventory opening balance. Retail shipment costs are posted through the same
Workflow movement-line COGS path as B2B. Supplier invoices are recorded later for
posted purchase-history and late-delivery receipts.

`RiskContentPart` runs at orders 350–352 after Sales history and before purchase
history. Per company it creates two open risk items, two OPEN incidents with severity
values 2 and 4, two PENDING_APPROVAL unposted Payables expense invoices, two
SUBMITTED purchase orders, and one ON_HOLD Sales order. These approval-queue examples
use the public Risk, Payables, Procurement and Sales operations; they create no
payable journals, purchase receipts or Sales reservations. Their purchase value is
included in the following purchase-history coverage target.

`PurchaseHistoryPart` runs at orders 400–402 after Sales and risk history. Per entity it
creates the profile's target count of approved, supplier-acknowledged orders from
active bulk SKUs in all six categories. The 12-month Sales-invoice history estimates
cost of sales using the seeded product-cost rates (65% for B2B, 48% for Retail); the
outstanding order value targets six weeks of that estimate, including the original
partially received example. One fifth of newly created orders are partly received
through Procurement and posted through `PurchaseReceiptPostingWorkflowService`,
which creates matching Inventory movements and receipt-accrual journals from
immutable receipt valuations. The Small and
Medium integration tests report each company's stock-month and open-purchase-week
ratios and verify two-to-four months of stock and four-to-eight weeks outstanding.
These receipts are invoiced in the following supplier-payables part; Inventory
debits and receipt-accrual credits are relieved by the matched invoices.

`RetailSupplyChainHistoryPart` runs at order 403 after purchase history. It
registers one existing Retail supplier's item with a 14-day lead time, creates
three dated purchase orders, and receives one unit 1, 8 and 15 days after each
order-date-plus-lead-time promise. A deterministic priced bulk SKU with no prior
movements is selected. Three Sales orders wait unreserved until each Procurement
receipt posts through Workflow; each is then reserved, picked, shipped with COGS,
invoiced and paid through the owning APIs. The SKU returns to zero available after
each cycle, and a final open backorder remains visible against reorder point 2.
The three late receipts are included in the following PO-matched supplier-payables
settlement and in the per-profile record counts.

`ManufacturingRecipeSupplyPart` runs at order 420 after the order-410 Quality
inspection example and before supplier settlement. It creates three active
lot-tracked sink SKUs, a two-component BOM revision, two work centers with effective
rates, and a two-operation routing. It purchases 30–32 basins and 15–16 bracket sets
on one deterministic MFG purchase order, records the receipt on `endDate`, and posts
both lots through Workflow to Inventory. The available stock supports 15–16 sink
assemblies; this slice starts no production run and leaves the separate Quality
inspection hold intact. The order-480 supplier-payables part includes the recipe PO
in receipt matching and posts its invoice; payment continues to follow the existing
oldest-half rule.

`SupplierPayablesHistoryPart` runs at orders 480–482, after purchase-history
receipts, fixed assets and Subscription billing. It invoices `DEMO-PO-HIST-*`
receipts, the Retail `DEMO-PO-LATE-RTL-*` story receipts, and the MFG
`DEMO-PO-REC-MFG-*` recipe receipt, using each
Procurement matching snapshot's immutable receipt-line and base-quantity
allocations through `PayablesService`. Matched invoices are approved and posted
through Payables; the oldest half by invoice date is grouped into payment
proposals, executed through Workflow's Treasury-owned batch lifecycle, and
matched to signed supplier-payment lines in one simulated bank statement per
entity. The statement opening balance is the Cash ledger balance before the
payments; its closing balance reconciles to the resulting Cash ledger, and AP
aging reconciles to the mapped AP control account. TINY has one purchase-history
receipt per entity and settles those invoices; Manufacturing contributes its
separate recipe receipt to the MFG invoice pool. Small and Medium leave half
their purchase invoices open. The part adds actual PO-invoice and payment counts
to the manifest and progress summary.

`FixedAssetHistoryPart` runs at orders 460–462, after purchase receipts and
Risk content, and before Subscription and supplier settlement. Each company receives its deterministic share of the
profile's fixed-asset target. The part registers and activates fictional assets
against the existing Catalog equipment SKU; each asset's approved Payables
expense invoice is capitalized by `FixedAssetPostingWorkflowService`, which
posts both the AP invoice and fixed-asset reclassification atomically. No
Inventory movement or stock cost is created by an asset acquisition.

Acquisition dates are spread over complete calendar months in the selected
24-month history window. Each asset uses straight-line depreciation over 60
months with a 10% residual value. Every complete in-service month through the
last complete month at or before `endDate` receives an approved Assets preview
and a Workflow journal posting. The first asset per entity also receives one
mid-history impairment preview/posting. The part checks zero variance between
posted asset evidence and the mapped cost, accumulated depreciation, impairment,
and net carrying-value accounts before committing. Its acquisition, depreciation
and impairment operations use stable entity-scoped references and are replayed
only as one transactionally committed part.

`SubscriptionHistoryPart` runs at orders 470–472 after fixed assets and before
supplier settlement at orders 480–482. Each company
gets three stable fictional plans and its profile share of CRM-backed contracts.
Contract start dates are spread deterministically across the history window; one
contract per company uses a metered plan with a stable usage reading. The part
first creates catch-up renewal previews through `endDate`, then posts every due
preview through `SubscriptionBillingWorkflowService`, preserving the source key,
invoice date, tax category and posted Receivables journal. Subscription invoices
remain in Receivables; Small/Medium settle them through the public Receivables
payment/allocation APIs before supplier settlement, while TINY leaves them open.
The run manifest counts Subscription payments separately from Sales payments.

The public Subscriptions API rejects backdated plan changes and cancellations.
Historical end dates therefore retain the initial active plan/state. When
`endDate` is the current date, Manufacturing's first contract receives one
current-boundary rate change and Wholesale's first contract receives a same-day
cancellation; a second catch-up preview captures that cancellation's partial
period. The loader does not edit Subscriptions tables or backdate API commands.

`WholesaleStoppedPayingHistoryPart` runs at order 479, after Subscription billing
and before Treasury settlement. It selects a deterministically ordered existing
Wholesale customer outside the B2B/subscription cohorts with no prior payments,
posts two older manual invoices and fully allocates their payments, then posts four
later manual invoices left fully open 15, 45, 75 and 120 days past due at `endDate`.
The customer is placed on CRM credit hold. These Receivables invoices use the
normal dated Pricing tax rules and are counted separately from Sales-origin invoices.

`SerialSalesAssetHistoryPart` runs at order 490 after supplier settlement. It
reuses the existing active serial SKU and an approved buyer in all three companies;
Manufacturing and Wholesale use the trade book, while Retail uses its active B2C
book. Wholesale uses a different buyer from the stopped-paying story. Tiny seeds
one, Small three and Medium six serial orders per company without changing Retail's
existing bulk-order target.
Each order reserves a serial from a posted opening receipt, completes picking and
shipment, posts movement-line COGS through Workflow, records dated delivery proof,
posts a Sales invoice, fully allocates its customer payment and matches that payment
to a deterministic Treasury statement line. Each delivered serial is registered as
one installed asset from shipment evidence, with a two-year warranty and stable
exclusion codes. The part reconciles customer receipts to the Cash ledger and adds
no service tickets or new producer APIs.

`ServiceTicketHistoryPart` runs at order 491 after all three companies have their
delivered serial assets. It opens tickets and records lifecycle changes only through
the restricted `ServiceTicketLoaderService`, using each entity's time zone, a stored
business-hours calendar, and explicit dates no later than the selected `endDate`.
The recipe creates four Tiny tickets, 100 Small tickets, and 400 Medium tickets,
distributed with `DemoTargets.share`; Small and Medium include OPEN, IN_PROGRESS,
WAITING_FOR_PARTS, and COMPLETED_NO_PARTS examples in every company. Tiny uses one
ticket in each company plus one completed Manufacturing ticket so the normal build
exercises every lifecycle outcome. COMPLETED_NO_PARTS represents closed work; the
part creates no Service part consumption, billing evidence, invoice, stock movement,
or ledger posting. Request keys and business dates are deterministic, while Service
retains actual audit timestamps. The part registers four scenario links to persisted
tickets and remains independently transactional and restartable.

`ProjectHistoryPart` runs at order 415 after the master projects, fictional
employees and serial history exist. Per company it adds one dated `ACTIVE`
customer-linked project with two tasks and an accepted milestone. In each
calendar month intersecting the history window, it selects one deterministic
weekday, records four Workforce hours against a task, approves the time entry,
and records one Projects cost snapshot linked to that exact Workforce source and
the employee's seeded hourly rate. The cost summary is checked through
`ProjectsService`.

Project budgets vary by company: Manufacturing starts at 2,500.00 EUR, Wholesale
at 5,000.00 GBP and Retail at 7,500.00 USD. Manufacturing receives one approved
1,800.00 EUR budget reduction to 700.00 EUR after approved time cost has exceeded
the reduced budget. The project is linked from the R11 over-budget scenario.
The project-history operations themselves create no billing preview, invoice,
expense reimbursement or journal. They do not add project producer APIs or write
owner tables.

`ManufacturingSourceCostPart` runs at order 425 after recipe/supply setup and
before production output history. It reuses the approved project entry in each
covered month, adds deterministic non-project time only when needed to meet that
month's planned labor budget, and approves it before the monthly Workforce
preview locks the period. Workforce payroll is posted through Workflow on each of
24 complete month-ends; the journal debits gross payroll expense and credits the
mapped illustrative withholding and net-pay liabilities, without paying cash.
For each month with planned production it also creates and posts one ordinary
non-PO workshop invoice through Payables. The net expense line is sized above the
planned overhead allocation, while VAT and AP remain in their normal balances.
Both source paths use stable entity/period keys, owner APIs, and one part
transaction; business dates stay inside the history window, and an incomplete
final month is not posted. This source history does not create production output
or alter Workflow's recognized-expense guard.

`QuotationHistoryPart` runs at orders 320–322 after B2B/Retail Sales history and before
Risk content. It creates five stable references per company: a DRAFT quote, a
SUBMITTED quote, an APPROVED then ACCEPTED quote, an APPROVED then EXPIRED quote,
and a REJECTED quote. Creation, submission, approval, acceptance, and rejection use
`QuotationLoaderService` with dates derived from `endDate`; expiry uses the normal
`QuotationService.expireRevision` operation after the revision's valid-through date.
One accepted quote receives a conversion-eligibility record through
`QuotationService.recordConversion`, which does not create an order or reserve stock.
All lifecycle business dates are within the 24-month window and no later than
`endDate`; audit timestamps remain actual operation times. Each company part is
transactional and independently checkpointed for safe resume.

`RiskContentPart` runs at orders 350–352 after B2B/Retail Sales history and before
purchase history. Per company it creates two open risk items, two OPEN incidents
with severity values 2 and 4, two PENDING_APPROVAL unposted Payables expense
invoices, two SUBMITTED purchase orders, and one ON_HOLD Sales order. These five
approval-queue examples use public Risk, Payables, Procurement and Sales operations;
they create no payable journals, purchase receipts or Sales reservations. The two
approval purchase orders are additional to the profile's purchase-history target
and are included in totals.
| Seeded transactional records | Tiny | Small | Medium |
| --- | ---: | ---: | ---: |
| Sales orders across all three entities | 55 | 1,516 | 7,525 |
| Posted non-subscription customer invoices | 43 | 1,489 | 7,402 |
| Allocated customer payments | 43 | date-dependent | date-dependent |
| Posted PO-matched supplier invoices | 7 | 64 | 304 |
| Executed supplier payments | 3 | 3 | 3 |
| Service tickets (open / in progress / waiting / completed) | 4 | 100 | 400 |
| Registered/capitalized fixed assets | 3 | 50 | 250 |
| Serial sales orders / installed assets | 3 / 3 | 9 / 9 | 18 / 18 |
| Historical quotations | 15 | 15 | 15 |
| Subscription contracts | 3 | 50 | 250 |
| Posted Subscription invoices | date-dependent | date-dependent | date-dependent |
| Allocated Subscription payments | 0 | date-dependent | date-dependent |
| Simulated Treasury settlement accounts / statements | 3 / 5 | 3 / 5 | 3 / 5 |
| Purchase orders (all statuses) | 20 | 311 | 1,511 |
| Physical inventory movement rows | 123 | 1,684 | 8,101 |
| Manufacturing recipe SKUs / work centers / BOMs / routing operations | 3 / 2 / 1 / 2 | 3 / 2 / 1 / 2 | 3 / 2 / 1 / 2 |
| Projects / tasks after seeding | 6 / 12 | 33 / 66 | 103 / 206 |
| Approved project time entries / project cost snapshots | 72 / 72 | 75 / 75 | 75 / 75 |
| DEMO-MFG posted monthly payroll runs | 24 | 24 | 24 |
| DEMO-MFG posted workshop-overhead invoices | 3 | 24 | 24 |
| DEMO-MFG production orders with output reports | 3 | 60 | 300 |
| Accepted milestones / task links | 3 / 6 | 3 / 6 | 3 / 6 |
| Approved project budget reductions | 1 | 1 | 1 |
| Discoverable guided scenarios | 39 | 40 | 40 |

Project time/cost counts above use the profile regression end dates: Tiny
2025-11-30 (24 intersecting months) and Small/Medium 2026-01-01 (25 months).
For other dates, the project part records one entry and snapshot per intersecting
month. Supplemental source-cost Workforce entries are separate, non-project time
records whose count depends on employee rates and the monthly production budget;
the payroll part posts only 24 complete months and excludes an incomplete final
month.

Small/Medium customer payment totals vary with the chosen end date because current
and overdue balances are intentionally retained; Subscription invoices are
separately paid through Receivables. Supplier invoices are deterministic per
receipt, with half paid through one or more batch payments per company. PO-matched
supplier invoices remain separate from MFG non-PO overhead invoices.
`loader-engine-v23` adds 15 date-bounded historical quotations across the three entities,
covering draft, submitted, accepted-and-converted, expired, and rejected states.
`loader-engine-v24` adds deterministic Retail/Wholesale customer returns, physical
dispositions and allocated-payment refunds with separate manifest counts.
`loader-engine-v25` adds three delayed Retail replenishments with repeated stockout
cycles and a Wholesale paid-then-stopped customer with four aged open invoices. The
recipe preserves fixed-asset depreciation/impairment and contract/usage history with
Workflow-posted Subscription invoices.
`loader-engine-v26` adds bounded Manufacturing and Wholesale serial sales, full
customer-receipt reconciliation through Treasury, and source-linked installed assets.
It also retains #1442's correction to Manufacturing's supplemental stock target
and inclusion of pending approval purchase orders in purchase-history coverage.
`loader-engine-v27` adds date-bounded project/workforce history, exact approved-time
cost snapshots, accepted milestones, varied budgets, and the MFG budget-overrun story.
`loader-engine-v28` extends the serial-sales history to Retail using its existing serial
SKU and B2C price book.
`loader-engine-v29` adds deterministic Service ticket histories for delivered serial
assets in all three companies, with date-bounded lifecycle events and no stock or
ledger side effects. Migrations `V25005`–`V25008` add fixed-asset, Subscription,
return, and Service-ticket manifest counts.
`loader-engine-v30` adds order-410 Manufacturing receipt-inspection samples and a
Quality nonconformance/Inventory hold on a separate component lot. The rejected
sample remains open in `ACTION_REQUIRED`; no production run is created.
`loader-engine-v31` adds the order-420 sink recipe, effective BOM/routing/rates,
and a keyed Workflow-posted 15–16-assembly component receipt matched by supplier
payables. Earlier recipe rows are not upgraded or reseeded in place. Use a fresh
database for the current recipe.
`loader-engine-v32` moves project history to order 415 so approved project time
exists before monthly payroll locks. Order 420 remains the recipe/supply part;
order 425 posts date-bounded DEMO-MFG payroll through Workforce and Workflow and
one unpaid non-PO overhead invoice for each month containing planned production.
Payroll uses mapped expense/liability roles without making employee payments;
Payables keeps net Expense, VAT, and open AP in their usual ledgers. The source
budgets carry a 25% margin over planned allocations, while future production must
still use actual persisted allocations and the unchanged Workflow guard. No
production run is created by this part.
`loader-engine-v33` adds order-430 production history after that recognized cost
source. It creates the profile target (3 Tiny, 60 Small, 300 Medium) of routed,
date-released work orders across the complete payroll months, issues the purchased
lot-tracked components through Workflow, confirms both effective-rate operations,
and posts good, scrap, rework, and residual-WIP allocations through Workflow.
Good output receives distinct traceable lots; only good output reaches stock, and
the production order remains in progress. The component receipt is dated on or
before the first monthly production posting and is committed earlier in part order.
Migration `V25009` records production-order counts in the load progress and
completed manifest. Use a fresh database for this loader version.
`loader-engine-v34` keeps the same 15.000-unit component supply while distributing
it at scale-3 precision across the configured 1,200 Big or 6,000 Huge production
orders. The first partial order has an exact 80% output allocation. Tiny, Small and
Medium per-order production quantities are unchanged; Big and Huge remain disabled
pending the owner-triggered verification described above.

## Determinism

`DemoLoadContext.random(partKey)` returns a `SplittableRandom` seeded from a stable
content-seed version, size, end date and part key. A loader-recipe version bump for
accounting or persistence changes does not reshuffle otherwise unchanged fictional
content; the content-seed version changes only when an approved data-content change
intentionally alters those deterministic streams. Parts must not read the wall clock;
they use `endDate` and the controlled `Clock`.

## Measured load time

Measured on Java 25 in the agent container (2 CPUs, in-memory H2), values vary by machine:

| Measurement | Result |
| --- | --- |
| Small load, framework with one trivial part (`DemoLoadTimingTest`) | 1 ms |
| Small full-load exercise (`DemoDataServiceTest`, including concurrent retry and page assertions) | 103.3 s |
| Small determinism check (`DemoDataDeterminismTest`, two fresh-database loads) | 214.5 s total |
| Medium full-load exercise (`DemoDataMediumProfileTest`, including manifest and production checks) | 532.4 s |

The original figures above are in-memory H2 exercises on the Java 25, two-CPU
agent container. They include their stated assertions and are not isolated
seed-only timings. The REQ-0002 planning document's 615.345 s Medium figure is a
separate pre-production in-memory baseline; neither in-memory result is directly
comparable to the following file-backed measurement.

### Post-stage-4 Medium file-backed baseline (issue #1568)

The fixed-date `MEDIUM` profile was loaded into a fresh file-backed H2 database
with `loader-engine-v33`. The test ran on 2026-12-27 using Temurin Java
25.0.5.1+2-LTS on Linux `5.4.0-216-generic` (`amd64`), with CPU affinity pinned
to CPUs 0–1 (two processors visible to the JVM; 12 online on the host). The
default JVM maximum heap estimate was 1.50 GiB. The test collects heap-pool
high-water counters, but Surefire did not retain that reporter entry, so no
verified peak-used-heap value is recorded here.

| Measurement | Result |
| --- | --- |
| Fixed end date | 2026-01-01 |
| Seed interval (`demo_load` start to completion) | 553.908 s |
| Surefire test method (including assertions) | 565.335 s |
| Surefire test suite | 572.666 s |
| Closed `.mv.db` size | 466,112,512 bytes (444.52 MiB) |
| Test result | 1 passed; 0 failures, errors, or skips |
| Reconciliation | All three entities passed balanced trial-balance, AR/AP-control, Treasury statement/Cash-ledger, and Inventory/receipt-accrual/COGS checks; DEMO-MFG production output and WIP assertions passed |

The completed manifest reported 3 entities, 4,003 SKUs, 2,500 customers,
200 suppliers, 6 warehouses, 4 stores, 8,128 Inventory movements, 1,511
purchase orders, 7,525 Sales orders, 7,402 Receivables invoices and 5,400
Receivables payments, 304 Payables invoices and 3 Payables payments, 250
subscriptions with 2,911 invoices and 2,911 payments, 250 fixed assets, 28
Sales returns, 28 Fulfillment return receipts, 26 return dispositions, 26
Receivables credits, 26 refunds, 400 Service tickets, 300 production orders,
and 40 guided scenarios.

The file-backed Surefire method took 32.935 s longer than the existing 532.4 s
post-production in-memory exercise. It is 50.010 s lower than the 615.345 s
pre-production in-memory figure as a raw number, but that is not evidence of a
speedup: the content versions and storage modes differ. These are observed
comparisons, not equal-conditions benchmarks. The result is below the approved
20-minute Medium budget and is reported to the owner rather than addressed by
cutting content; Big and Huge remain unavailable and were not run.
